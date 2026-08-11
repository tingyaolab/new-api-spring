package com.tingyao.ai.newapi.infrastructure.persistence.channel.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelSearchCriteria;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.mapper.ChannelMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
public class ChannelRepository {

    private final ObjectProvider<ChannelMapper> channelMapperProvider;

    public ChannelRepository(ObjectProvider<ChannelMapper> channelMapperProvider) {
        this.channelMapperProvider = channelMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return channelMapperProvider.getIfAvailable() != null;
    }

    public Set<Integer> listEnabledChannelIds(Collection<Integer> channelIds) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelIds == null || channelIds.isEmpty()) {
            return Set.of();
        }

        LambdaQueryWrapper<ChannelEntity> queryWrapper = new LambdaQueryWrapper<ChannelEntity>()
                .in(ChannelEntity::getId, channelIds)
                .eq(ChannelEntity::getStatus, ChannelConstants.STATUS_ENABLED);
        List<ChannelEntity> channels = channelMapper.selectList(queryWrapper);
        return channels.stream()
                .map(ChannelEntity::getId)
                .collect(Collectors.toSet());
    }

    public Map<Integer, ChannelEntity> mapEnabledChannelsByIds(Collection<Integer> channelIds) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelIds == null || channelIds.isEmpty()) {
            return Map.of();
        }

        LambdaQueryWrapper<ChannelEntity> queryWrapper = new LambdaQueryWrapper<ChannelEntity>()
                .in(ChannelEntity::getId, channelIds)
                .eq(ChannelEntity::getStatus, ChannelConstants.STATUS_ENABLED);
        return channelMapper.selectList(queryWrapper).stream()
                .collect(Collectors.toMap(ChannelEntity::getId, channel -> channel, (left, right) -> left, LinkedHashMap::new));
    }

    public Optional<ChannelEntity> findById(Integer id) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(channelMapper.selectById(id));
    }

    public List<ChannelEntity> listByIds(Collection<Integer> ids) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || ids == null || ids.isEmpty()) {
            return List.of();
        }
        return channelMapper.selectList(new LambdaQueryWrapper<ChannelEntity>()
                .in(ChannelEntity::getId, new LinkedHashSet<>(ids)));
    }

    public List<ChannelEntity> listByTag(String tag) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || tag == null || tag.isBlank()) {
            return List.of();
        }
        return channelMapper.selectList(new LambdaQueryWrapper<ChannelEntity>()
                .eq(ChannelEntity::getTag, tag));
    }

    public List<ChannelEntity> listAll() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        return channelMapper.selectList(new LambdaQueryWrapper<ChannelEntity>()
                .orderByAsc(ChannelEntity::getId));
    }

    public int updateStatusByTag(String tag, Integer status) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || tag == null || tag.isBlank() || status == null) {
            return 0;
        }
        return channelMapper.update(null, new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getTag, tag)
                .set(ChannelEntity::getStatus, status));
    }

    public int updateTagByIds(Collection<Integer> ids, String tag) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || ids == null || ids.isEmpty()) {
            return 0;
        }
        return channelMapper.update(null, new LambdaUpdateWrapper<ChannelEntity>()
                .in(ChannelEntity::getId, new LinkedHashSet<>(ids))
                .set(ChannelEntity::getTag, tag));
    }

    public List<ChannelEntity> listSystemTestChannels() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        LambdaQueryWrapper<ChannelEntity> queryWrapper = new LambdaQueryWrapper<ChannelEntity>()
                .ne(ChannelEntity::getStatus, ChannelConstants.STATUS_MANUAL_DISABLED)
                .orderByAsc(ChannelEntity::getId);
        return channelMapper.selectList(queryWrapper);
    }

    public boolean updateResponseTime(Integer id, long responseTimeMillis, long testTimeSeconds) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null) {
            return false;
        }
        LambdaUpdateWrapper<ChannelEntity> updateWrapper = new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, id)
                .set(ChannelEntity::getResponseTime, (int) Math.max(0L, Math.min(Integer.MAX_VALUE, responseTimeMillis)))
                .set(ChannelEntity::getTestTime, testTimeSeconds);
        return channelMapper.update(null, updateWrapper) > 0;
    }

    public List<ChannelEntity> listEnabledChannels() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        LambdaQueryWrapper<ChannelEntity> queryWrapper = new LambdaQueryWrapper<ChannelEntity>()
                .eq(ChannelEntity::getStatus, ChannelConstants.STATUS_ENABLED)
                .orderByAsc(ChannelEntity::getId);
        return channelMapper.selectList(queryWrapper);
    }

    public List<ChannelEntity> listAllChannels() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        return channelMapper.selectList(new LambdaQueryWrapper<ChannelEntity>()
                .orderByAsc(ChannelEntity::getId));
    }

    /** 分页读取需要参与 Codex 凭证维护的启用及自动禁用渠道。 */
    public List<ChannelEntity> listCodexCredentialRefreshCandidates(Integer afterId, int limit) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || limit <= 0) {
            return List.of();
        }
        LambdaQueryWrapper<ChannelEntity> queryWrapper = new LambdaQueryWrapper<ChannelEntity>()
                .eq(ChannelEntity::getType, ChannelConstants.TYPE_CODEX)
                .in(ChannelEntity::getStatus, List.of(
                        ChannelConstants.STATUS_ENABLED,
                        ChannelConstants.STATUS_AUTO_DISABLED))
                .gt(afterId != null && afterId > 0, ChannelEntity::getId, afterId)
                .orderByAsc(ChannelEntity::getId)
                .last("LIMIT " + Math.min(limit, 1000));
        return channelMapper.selectList(queryWrapper);
    }

    /** 仅更新余额及其采集时间，避免覆盖渠道运行时其他配置。 */
    public boolean updateBalance(Integer id, BigDecimal balance, long balanceUpdatedTime) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null || balance == null) {
            return false;
        }
        LambdaUpdateWrapper<ChannelEntity> updateWrapper = new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, id)
                .set(ChannelEntity::getBalance, balance)
                .set(ChannelEntity::getBalanceUpdatedTime, balanceUpdatedTime);
        return channelMapper.update(null, updateWrapper) > 0;
    }

    /** 仅写回刷新后的渠道密钥，避免覆盖管理员刚更新的其他字段。 */
    public boolean updateKey(ChannelEntity channelEntity) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelEntity == null || channelEntity.getId() == null) {
            return false;
        }
        return channelMapper.update(null, new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, channelEntity.getId())
                .set(ChannelEntity::getKeyCiphertext, channelEntity.getKeyCiphertext())
                .set(ChannelEntity::getKeyNonce, channelEntity.getKeyNonce())
                .set(ChannelEntity::getKeyVersion, channelEntity.getKeyVersion())) > 0;
    }

    public boolean updateUpstreamModelSettings(Integer id, String settings, String models) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null) {
            return false;
        }
        LambdaUpdateWrapper<ChannelEntity> updateWrapper = new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, id)
                .set(ChannelEntity::getSettings, settings);
        if (models != null) {
            updateWrapper.set(ChannelEntity::getModels, models);
        }
        return channelMapper.update(null, updateWrapper) > 0;
    }

    public long countChannels(ChannelSearchCriteria criteria) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return 0;
        }
        return channelMapper.countChannels(criteria);
    }

    public List<ChannelEntity> searchChannels(ChannelSearchCriteria criteria, int page, int pageSize) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        Page<ChannelEntity> channelPage = Page.of(page, pageSize, false);
        return channelMapper.selectChannelPage(channelPage, criteria).getRecords();
    }

    public Map<Integer, Long> countByType() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return Map.of();
        }
        Map<Integer, Long> typeCounts = new LinkedHashMap<>();
        for (Map<String, Object> row : channelMapper.countByType()) {
            Integer type = toInteger(row.get("type"));
            Long count = toLong(row.get("channel_count"));
            if (type != null && count != null) {
                typeCounts.put(type, count);
            }
        }
        return typeCounts;
    }

    public void insert(ChannelEntity channelEntity) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelEntity == null) {
            return;
        }
        channelMapper.insert(channelEntity);
    }

    public void update(ChannelEntity channelEntity) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelEntity == null || channelEntity.getId() == null) {
            return;
        }
        LambdaUpdateWrapper<ChannelEntity> updateWrapper = new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, channelEntity.getId())
                .set(ChannelEntity::getType, channelEntity.getType())
                .set(ChannelEntity::getKeyCiphertext, channelEntity.getKeyCiphertext())
                .set(ChannelEntity::getKeyNonce, channelEntity.getKeyNonce())
                .set(ChannelEntity::getKeyVersion, channelEntity.getKeyVersion())
                .set(ChannelEntity::getOpenaiOrganization, channelEntity.getOpenaiOrganization())
                .set(ChannelEntity::getTestModel, channelEntity.getTestModel())
                .set(ChannelEntity::getName, channelEntity.getName())
                .set(ChannelEntity::getWeight, channelEntity.getWeight())
                .set(ChannelEntity::getPriority, channelEntity.getPriority())
                .set(ChannelEntity::getAutoBan, channelEntity.getAutoBan())
                .set(ChannelEntity::getBaseUrl, channelEntity.getBaseUrl())
                .set(ChannelEntity::getOther, channelEntity.getOther())
                .set(ChannelEntity::getModels, channelEntity.getModels())
                .set(ChannelEntity::getModelMapping, channelEntity.getModelMapping())
                .set(ChannelEntity::getStatusCodeMapping, channelEntity.getStatusCodeMapping())
                .set(ChannelEntity::getChannelGroup, channelEntity.getChannelGroup())
                .set(ChannelEntity::getTag, channelEntity.getTag())
                .set(ChannelEntity::getSetting, channelEntity.getSetting())
                .set(ChannelEntity::getParamOverride, channelEntity.getParamOverride())
                .set(ChannelEntity::getHeaderOverride, channelEntity.getHeaderOverride())
                .set(ChannelEntity::getSettings, channelEntity.getSettings())
                .set(ChannelEntity::getRemark, channelEntity.getRemark())
                .set(ChannelEntity::getChannelInfo, channelEntity.getChannelInfo())
                .set(ChannelEntity::getOtherInfo, channelEntity.getOtherInfo());
        channelMapper.update(null, updateWrapper);
    }

    public boolean updateStatus(Integer id, Integer status) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null || status == null) {
            return false;
        }
        ChannelEntity current = channelMapper.selectById(id);
        if (current == null || status.equals(current.getStatus())) {
            return false;
        }
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(id);
        channelEntity.setStatus(status);
        channelMapper.updateById(channelEntity);
        return true;
    }

    /**
     * 自动禁用专用窄字段更新
     * 仅更新 status + otherInfo，避免与全字段 update 混用
     * 对齐 Go model/channel.go SaveWithoutKey 场景
     */
    public boolean updateStatusAndOtherInfo(Integer id, Integer status, String otherInfo) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null || status == null) {
            return false;
        }
        LambdaUpdateWrapper<ChannelEntity> updateWrapper = new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, id)
                .set(ChannelEntity::getStatus, status)
                .set(ChannelEntity::getOtherInfo, otherInfo);
        return channelMapper.update(null, updateWrapper) > 0;
    }

    public boolean updateChannelInfo(Integer id, String channelInfo) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null) {
            return false;
        }
        return channelMapper.update(null, new LambdaUpdateWrapper<ChannelEntity>()
                .eq(ChannelEntity::getId, id)
                .set(ChannelEntity::getChannelInfo, channelInfo)) > 0;
    }

    public boolean increaseUsedQuota(Integer channelId, long quota) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || channelId == null || quota <= 0) {
            return false;
        }
        return channelMapper.increaseUsedQuota(channelId, quota) > 0;
    }

    public void deleteById(Integer id) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || id == null) {
            return;
        }
        channelMapper.deleteById(id);
    }

    public void deleteByIds(Collection<Integer> ids) {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null || ids == null || ids.isEmpty()) {
            return;
        }
        channelMapper.deleteBatchIds(new LinkedHashSet<>(ids));
    }

    public List<Integer> deleteDisabledChannels() {
        ChannelMapper channelMapper = channelMapperProvider.getIfAvailable();
        if (channelMapper == null) {
            return List.of();
        }
        List<Integer> ids = channelMapper.selectList(new LambdaQueryWrapper<ChannelEntity>()
                        .select(ChannelEntity::getId)
                        .in(ChannelEntity::getStatus, List.of(
                                ChannelConstants.STATUS_MANUAL_DISABLED,
                                ChannelConstants.STATUS_AUTO_DISABLED
                        )))
                .stream()
                .map(ChannelEntity::getId)
                .toList();
        deleteByIds(ids);
        return ids;
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null || Objects.toString(value).isBlank()) {
            return null;
        }
        return Integer.parseInt(Objects.toString(value));
    }

    private Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null || Objects.toString(value).isBlank()) {
            return null;
        }
        return Long.parseLong(Objects.toString(value));
    }
}
