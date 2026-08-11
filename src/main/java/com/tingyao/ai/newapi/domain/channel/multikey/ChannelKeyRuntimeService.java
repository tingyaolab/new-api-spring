package com.tingyao.ai.newapi.domain.channel.multikey;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;

/** 多 Key 的解码、选择和 key 级状态变更，语义对齐 Go Channel.GetNextEnabledKey。 */
@Service
public class ChannelKeyRuntimeService {

    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelRepository channelRepository;
    private final ObjectMapper objectMapper;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final Map<Integer, ReentrantLock> channelLocks = new ConcurrentHashMap<>();

    public ChannelKeyRuntimeService(ChannelKeyCodec channelKeyCodec,
                                    ChannelRepository channelRepository,
                                    ObjectMapper objectMapper,
                                    ChannelCacheRefreshService channelCacheRefreshService) {
        this.channelKeyCodec = channelKeyCodec;
        this.channelRepository = channelRepository;
        this.objectMapper = objectMapper;
        this.channelCacheRefreshService = channelCacheRefreshService;
    }

    public ChannelKeySelection select(ChannelEntity channel) {
        // 先统一解密，避免多 key 与单 key 走出不同的密钥边界。
        String decodedKey = channelKeyCodec.decode(channel);
        Map<String, Object> channelInfo = readChannelInfo(channel.getChannelInfo());
        if (!Boolean.TRUE.equals(channelInfo.get("is_multi_key"))) {
            return new ChannelKeySelection(decodedKey, 0, false);
        }
        List<String> keys = splitKeys(decodedKey);
        if (keys.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "No keys available for multi-key channel");
        }
        ReentrantLock lock = lockFor(channel.getId());
        lock.lock();
        try {
            List<Integer> enabledIndexes = enabledIndexes(keys.size(), channelInfo);
            if (enabledIndexes.isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "No enabled keys available for multi-key channel");
            }
            int keyIndex = selectIndex(keys.size(), enabledIndexes, channelInfo);
            // Go 仅在 polling 模式前移游标；random 模式不写无意义状态。
            if ("polling".equals(channelInfo.get("multi_key_mode"))) {
                channelInfo.put("multi_key_polling_index", (keyIndex + 1) % keys.size());
                persistChannelInfo(channel, channelInfo);
            }
            return new ChannelKeySelection(keys.get(keyIndex), keyIndex, true);
        } finally {
            lock.unlock();
        }
    }

    public boolean disableSelectedKey(ChannelEntity channel, String usingKey, String reason) {
        return updateSelectedKeyStatus(channel, usingKey, ChannelConstants.STATUS_AUTO_DISABLED, reason);
    }

    public boolean enableSelectedKeyWhenChannelAutoDisabled(ChannelEntity channel, String usingKey) {
        // 严格复刻 Go：渠道仍为 enabled 时，测试成功不恢复单个已禁用 key。
        if (!Integer.valueOf(ChannelConstants.STATUS_AUTO_DISABLED).equals(channel.getStatus())) {
            return false;
        }
        return updateSelectedKeyStatus(channel, usingKey, ChannelConstants.STATUS_ENABLED, "");
    }

    public boolean hasEnabledKey(ChannelEntity channel) {
        List<String> keys = splitKeys(channelKeyCodec.decode(channel));
        return !enabledIndexes(keys.size(), readChannelInfo(channel.getChannelInfo())).isEmpty();
    }

    /** 按 Go ManageMultiKeys 语义维护多 Key 的人工状态与删除操作。 */
    @Transactional
    public ChannelMultiKeyManageResult manage(Integer channelId,
                                               String action,
                                               Integer keyIndex,
                                               Integer requestedPage,
                                               Integer requestedPageSize,
                                               Integer statusFilter) {
        ChannelEntity channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            return ChannelMultiKeyManageResult.failure("渠道不存在");
        }
        ReentrantLock lock = lockFor(channel.getId());
        lock.lock();
        try {
            Map<String, Object> channelInfo = readChannelInfo(channel.getChannelInfo());
            if (!Boolean.TRUE.equals(channelInfo.get("is_multi_key"))) {
                return ChannelMultiKeyManageResult.failure("该渠道不是多密钥模式");
            }
            List<String> keys = splitKeys(channelKeyCodec.decode(channel));
            return switch (action == null ? "" : action) {
                case "get_key_status" -> ChannelMultiKeyManageResult.success(
                        buildStatusPage(keys, channelInfo, requestedPage, requestedPageSize, statusFilter));
                case "disable_key" -> disableKey(channel, channelInfo, keys, keyIndex);
                case "enable_key" -> enableKey(channel, channelInfo, keys, keyIndex);
                case "enable_all_keys" -> enableAllKeys(channel, channelInfo);
                case "disable_all_keys" -> disableAllKeys(channel, channelInfo, keys);
                case "delete_key" -> deleteKey(channel, channelInfo, keys, keyIndex);
                case "delete_disabled_keys" -> deleteAutoDisabledKeys(channel, channelInfo, keys);
                default -> ChannelMultiKeyManageResult.failure("不支持的操作");
            };
        } finally {
            lock.unlock();
        }
    }

    private boolean updateSelectedKeyStatus(ChannelEntity channel, String usingKey, int status, String reason) {
        List<String> keys = splitKeys(channelKeyCodec.decode(channel));
        int keyIndex = keys.indexOf(usingKey);
        if (keyIndex < 0) {
            // usingKey 丢失时不可猜测索引，避免误禁用其他凭据。
            return false;
        }
        ReentrantLock lock = lockFor(channel.getId());
        lock.lock();
        try {
            Map<String, Object> channelInfo = readChannelInfo(channel.getChannelInfo());
            Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
            Map<String, Object> reasons = objectMap(channelInfo, "multi_key_disabled_reason");
            Map<String, Object> times = objectMap(channelInfo, "multi_key_disabled_time");
            String index = String.valueOf(keyIndex);
            if (status == ChannelConstants.STATUS_ENABLED) {
                statuses.remove(index);
                reasons.remove(index);
                times.remove(index);
            } else {
                // 缺失状态默认启用，禁用时才显式落库。
                statuses.put(index, status);
                reasons.put(index, reason == null ? "" : reason);
                times.put(index, System.currentTimeMillis() / 1000L);
            }
            channelInfo.put("multi_key_status_list", statuses);
            channelInfo.put("multi_key_disabled_reason", reasons);
            channelInfo.put("multi_key_disabled_time", times);
            channelInfo.put("multi_key_size", keys.size());
            persistChannelInfo(channel, channelInfo);
            return true;
        } finally {
            lock.unlock();
        }
    }

    private int selectIndex(int keyCount, List<Integer> enabledIndexes, Map<String, Object> channelInfo) {
        if (!"polling".equals(channelInfo.get("multi_key_mode"))) {
            return enabledIndexes.get(ThreadLocalRandom.current().nextInt(enabledIndexes.size()));
        }
        int start = intValue(channelInfo.get("multi_key_polling_index"), 0);
        // 从保存的位置环形扫描，跳过人工和自动禁用的 key。
        for (int offset = 0; offset < keyCount; offset++) {
            int index = (Math.max(0, start) + offset) % keyCount;
            if (enabledIndexes.contains(index)) {
                return index;
            }
        }
        return enabledIndexes.getFirst();
    }

    private List<Integer> enabledIndexes(int keyCount, Map<String, Object> channelInfo) {
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        List<Integer> indexes = new ArrayList<>();
        for (int index = 0; index < keyCount; index++) {
            if (intValue(statuses.get(String.valueOf(index)), ChannelConstants.STATUS_ENABLED) == ChannelConstants.STATUS_ENABLED) {
                indexes.add(index);
            }
        }
        return indexes;
    }

    private void persistChannelInfo(ChannelEntity channel, Map<String, Object> channelInfo) {
        try {
            String serialized = objectMapper.writeValueAsString(channelInfo);
            channel.setChannelInfo(serialized);
            // 同步当前实体，确保同一请求中的后续禁用判定读取新状态。
            channelRepository.updateChannelInfo(channel.getId(), serialized);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to persist multi-key channel state");
        }
    }

    private ChannelMultiKeyManageResult disableKey(ChannelEntity channel,
                                                    Map<String, Object> channelInfo,
                                                    List<String> keys,
                                                    Integer keyIndex) {
        String validationMessage = validateKeyIndex(keys, keyIndex, "未指定要禁用的密钥索引");
        if (validationMessage != null) {
            return ChannelMultiKeyManageResult.failure(validationMessage);
        }
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        statuses.put(String.valueOf(keyIndex), ChannelConstants.STATUS_MANUAL_DISABLED);
        channelInfo.put("multi_key_status_list", statuses);
        persistManualStatus(channel, channelInfo);
        return ChannelMultiKeyManageResult.success("密钥已禁用");
    }

    private ChannelMultiKeyManageResult enableKey(ChannelEntity channel,
                                                   Map<String, Object> channelInfo,
                                                   List<String> keys,
                                                   Integer keyIndex) {
        String validationMessage = validateKeyIndex(keys, keyIndex, "未指定要启用的密钥索引");
        if (validationMessage != null) {
            return ChannelMultiKeyManageResult.failure(validationMessage);
        }
        String index = String.valueOf(keyIndex);
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        Map<String, Object> times = objectMap(channelInfo, "multi_key_disabled_time");
        Map<String, Object> reasons = objectMap(channelInfo, "multi_key_disabled_reason");
        statuses.remove(index);
        times.remove(index);
        reasons.remove(index);
        channelInfo.put("multi_key_status_list", statuses);
        channelInfo.put("multi_key_disabled_time", times);
        channelInfo.put("multi_key_disabled_reason", reasons);
        persistManualStatus(channel, channelInfo);
        return ChannelMultiKeyManageResult.success("密钥已启用");
    }

    private ChannelMultiKeyManageResult enableAllKeys(ChannelEntity channel, Map<String, Object> channelInfo) {
        int enabledCount = objectMap(channelInfo, "multi_key_status_list").size();
        channelInfo.put("multi_key_status_list", new LinkedHashMap<>());
        channelInfo.put("multi_key_disabled_time", new LinkedHashMap<>());
        channelInfo.put("multi_key_disabled_reason", new LinkedHashMap<>());
        persistManualStatus(channel, channelInfo);
        return ChannelMultiKeyManageResult.success("已启用 " + enabledCount + " 个密钥");
    }

    private ChannelMultiKeyManageResult disableAllKeys(ChannelEntity channel,
                                                        Map<String, Object> channelInfo,
                                                        List<String> keys) {
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        int disabledCount = 0;
        for (int index = 0; index < keys.size(); index++) {
            String key = String.valueOf(index);
            if (intValue(statuses.get(key), ChannelConstants.STATUS_ENABLED) == ChannelConstants.STATUS_ENABLED) {
                statuses.put(key, ChannelConstants.STATUS_MANUAL_DISABLED);
                disabledCount++;
            }
        }
        if (disabledCount == 0) {
            return ChannelMultiKeyManageResult.failure("没有可禁用的密钥");
        }
        channelInfo.put("multi_key_status_list", statuses);
        persistManualStatus(channel, channelInfo);
        return ChannelMultiKeyManageResult.success("已禁用 " + disabledCount + " 个密钥");
    }

    private ChannelMultiKeyManageResult deleteKey(ChannelEntity channel,
                                                   Map<String, Object> channelInfo,
                                                   List<String> keys,
                                                   Integer keyIndex) {
        String validationMessage = validateKeyIndex(keys, keyIndex, "未指定要删除的密钥索引");
        if (validationMessage != null) {
            return ChannelMultiKeyManageResult.failure(validationMessage);
        }
        if (keys.size() == 1) {
            return ChannelMultiKeyManageResult.failure("不能删除最后一个密钥");
        }
        List<String> remainingKeys = new ArrayList<>(keys);
        remainingKeys.remove(keyIndex.intValue());
        persistDeletedKeys(channel, channelInfo, keys, remainingKeys, index -> index.equals(keyIndex));
        return ChannelMultiKeyManageResult.success("密钥已删除");
    }

    private ChannelMultiKeyManageResult deleteAutoDisabledKeys(ChannelEntity channel,
                                                                Map<String, Object> channelInfo,
                                                                List<String> keys) {
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        List<String> remainingKeys = new ArrayList<>();
        int deletedCount = 0;
        for (int index = 0; index < keys.size(); index++) {
            if (intValue(statuses.get(String.valueOf(index)), ChannelConstants.STATUS_ENABLED)
                    == ChannelConstants.STATUS_AUTO_DISABLED) {
                deletedCount++;
            } else {
                remainingKeys.add(keys.get(index));
            }
        }
        if (deletedCount == 0) {
            return ChannelMultiKeyManageResult.failure("没有需要删除的自动禁用密钥");
        }
        persistDeletedKeys(channel, channelInfo, keys, remainingKeys,
                index -> intValue(statuses.get(String.valueOf(index)), ChannelConstants.STATUS_ENABLED)
                        == ChannelConstants.STATUS_AUTO_DISABLED);
        return ChannelMultiKeyManageResult.deleted(deletedCount);
    }

    private void persistManualStatus(ChannelEntity channel, Map<String, Object> channelInfo) {
        channelInfo.put("multi_key_size", splitKeys(channelKeyCodec.decode(channel)).size());
        persistChannelInfo(channel, channelInfo);
        channelCacheRefreshService.refresh();
    }

    private void persistDeletedKeys(ChannelEntity channel,
                                    Map<String, Object> channelInfo,
                                    List<String> originalKeys,
                                    List<String> remainingKeys,
                                    java.util.function.Predicate<Integer> removed) {
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        Map<String, Object> times = objectMap(channelInfo, "multi_key_disabled_time");
        Map<String, Object> reasons = objectMap(channelInfo, "multi_key_disabled_reason");
        Map<String, Object> remappedStatuses = new LinkedHashMap<>();
        Map<String, Object> remappedTimes = new LinkedHashMap<>();
        Map<String, Object> remappedReasons = new LinkedHashMap<>();
        int targetIndex = 0;
        for (int index = 0; index < originalKeys.size(); index++) {
            if (removed.test(index)) {
                continue;
            }
            String sourceIndex = String.valueOf(index);
            String target = String.valueOf(targetIndex++);
            copyDisabledState(statuses, remappedStatuses, sourceIndex, target);
            copyDisabledState(times, remappedTimes, sourceIndex, target);
            copyDisabledState(reasons, remappedReasons, sourceIndex, target);
        }
        channelInfo.put("multi_key_size", remainingKeys.size());
        channelInfo.put("multi_key_status_list", remappedStatuses);
        channelInfo.put("multi_key_disabled_time", remappedTimes);
        channelInfo.put("multi_key_disabled_reason", remappedReasons);
        channelKeyCodec.replace(channel, String.join("\n", remainingKeys));
        try {
            channel.setChannelInfo(objectMapper.writeValueAsString(channelInfo));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to persist multi-key channel state");
        }
        channelRepository.update(channel);
        channelCacheRefreshService.refresh();
    }

    private void copyDisabledState(Map<String, Object> source,
                                   Map<String, Object> target,
                                   String sourceIndex,
                                   String targetIndex) {
        Object value = source.get(sourceIndex);
        if (value != null) {
            target.put(targetIndex, value);
        }
    }

    private String validateKeyIndex(List<String> keys, Integer keyIndex, String absentMessage) {
        if (keyIndex == null) {
            return absentMessage;
        }
        if (keyIndex < 0 || keyIndex >= keys.size()) {
            return "密钥索引超出范围";
        }
        return null;
    }

    private ChannelMultiKeyStatusPage buildStatusPage(List<String> keys,
                                                       Map<String, Object> channelInfo,
                                                       Integer requestedPage,
                                                       Integer requestedPageSize,
                                                       Integer statusFilter) {
        Map<String, Object> statuses = objectMap(channelInfo, "multi_key_status_list");
        Map<String, Object> times = objectMap(channelInfo, "multi_key_disabled_time");
        Map<String, Object> reasons = objectMap(channelInfo, "multi_key_disabled_reason");
        List<ChannelMultiKeyStatusItem> allItems = new ArrayList<>();
        int enabledCount = 0;
        int manualDisabledCount = 0;
        int autoDisabledCount = 0;
        for (int index = 0; index < keys.size(); index++) {
            String key = String.valueOf(index);
            int status = intValue(statuses.get(key), ChannelConstants.STATUS_ENABLED);
            if (status == ChannelConstants.STATUS_ENABLED) {
                enabledCount++;
            } else if (status == ChannelConstants.STATUS_MANUAL_DISABLED) {
                manualDisabledCount++;
            } else if (status == ChannelConstants.STATUS_AUTO_DISABLED) {
                autoDisabledCount++;
            }
            Long disabledTime = status == ChannelConstants.STATUS_ENABLED ? null : longValue(times.get(key));
            String reason = status == ChannelConstants.STATUS_ENABLED ? null : stringValue(reasons.get(key));
            allItems.add(new ChannelMultiKeyStatusItem(index, status, disabledTime, reason, keyPreview(keys.get(index))));
        }
        List<ChannelMultiKeyStatusItem> filteredItems = new ArrayList<>();
        for (ChannelMultiKeyStatusItem item : allItems) {
            if (statusFilter == null || statusFilter == item.getStatus()) {
                filteredItems.add(item);
            }
        }
        int pageSize = requestedPageSize == null || requestedPageSize <= 0 ? 50 : requestedPageSize;
        int total = filteredItems.size();
        int totalPages = Math.max(1, (total + pageSize - 1) / pageSize);
        int page = requestedPage == null || requestedPage <= 0 ? 1 : Math.min(requestedPage, totalPages);
        int start = (page - 1) * pageSize;
        int end = Math.min(start + pageSize, total);
        List<ChannelMultiKeyStatusItem> pageItems = start >= total ? List.of() : filteredItems.subList(start, end);
        return new ChannelMultiKeyStatusPage(pageItems, total, page, pageSize, totalPages,
                enabledCount, manualDisabledCount, autoDisabledCount);
    }

    private Map<String, Object> readChannelInfo(String value) {
        try {
            if (value != null && !value.isBlank()) {
                Map<String, Object> result = objectMapper.readValue(value, new TypeReference<>() {});
                return result == null ? new LinkedHashMap<>() : new LinkedHashMap<>(result);
            }
        } catch (Exception ignored) {
            // 非法历史 JSON 按空信息处理，后续选择会回退为单 key。
        }
        return new LinkedHashMap<>();
    }

    private Map<String, Object> objectMap(Map<String, Object> source, String key) {
        Object value = source.get(key);
        Map<String, Object> result = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> map) {
            map.forEach((mapKey, mapValue) -> result.put(String.valueOf(mapKey), mapValue));
        }
        return result;
    }

    private List<String> splitKeys(String decodedKey) {
        String normalizedKey = decodedKey == null ? "" : decodedKey.trim();
        if (normalizedKey.startsWith("[")) {
            try {
                JsonNode rootNode = objectMapper.readTree(normalizedKey);
                if (rootNode.isArray()) {
                    List<String> keys = new ArrayList<>();
                    for (JsonNode item : rootNode) {
                        keys.add(item.toString());
                    }
                    return keys;
                }
            } catch (Exception ignored) {
                // JSON 解析失败时保持换行拆分，兼容历史数据。
            }
        }
        List<String> keys = new ArrayList<>();
        for (String item : decodedKey.split("\\R")) {
            if (!item.isBlank()) { keys.add(item.trim()); }
        }
        return keys;
    }

    private int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String keyPreview(String key) {
        return key.length() > 10 ? key.substring(0, 10) + "..." : key;
    }

    private ReentrantLock lockFor(Integer channelId) {
        return channelLocks.computeIfAbsent(channelId == null ? 0 : channelId, ignored -> new ReentrantLock());
    }
}
