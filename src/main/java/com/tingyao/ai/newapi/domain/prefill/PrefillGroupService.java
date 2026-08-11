package com.tingyao.ai.newapi.domain.prefill;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.entity.PrefillGroupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.repository.PrefillGroupRepository;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupCreateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupUpdateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class PrefillGroupService {

    private final PrefillGroupRepository prefillGroupRepository;
    private final ObjectMapper objectMapper;

    public PrefillGroupService(PrefillGroupRepository prefillGroupRepository, ObjectMapper objectMapper) {
        this.prefillGroupRepository = prefillGroupRepository;
        this.objectMapper = objectMapper;
    }

    /** type 为空时返回全部模板。 */
    public List<PrefillGroupView> list(String groupType) {
        ensurePersistenceAvailable();
        List<PrefillGroupView> views = new ArrayList<>();
        for (PrefillGroupEntity prefillGroupEntity : prefillGroupRepository.list(groupType)) {
            views.add(toView(prefillGroupEntity));
        }
        return views;
    }

    /** 创建前仅校验名称和类型，与 Go 控制器一致。 */
    public PrefillGroupView create(PrefillGroupCreateRequest request) {
        ensurePersistenceAvailable();
        if (request.getName() == null || request.getName().isEmpty()
                || request.getType() == null || request.getType().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "组名称和类型不能为空");
        }
        ensureNameAvailable(request.getName(), null);

        long now = Instant.now().getEpochSecond();
        PrefillGroupEntity prefillGroupEntity = new PrefillGroupEntity();
        prefillGroupEntity.setName(request.getName());
        prefillGroupEntity.setType(request.getType());
        prefillGroupEntity.setItems(serializeItems(request.getItems()));
        prefillGroupEntity.setDescription(request.getDescription());
        prefillGroupEntity.setCreatedTime(now);
        prefillGroupEntity.setUpdatedTime(now);
        prefillGroupRepository.insert(prefillGroupEntity);
        return toView(prefillGroupEntity);
    }

    /** 更新请求保留 Go 对缺省字段写入零值的行为。 */
    public PrefillGroupView update(PrefillGroupUpdateRequest request) {
        ensurePersistenceAvailable();
        if (request.getId() == null || request.getId() == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "缺少组 ID");
        }
        String name = defaultEmpty(request.getName());
        ensureNameAvailable(name, request.getId());

        PrefillGroupEntity prefillGroupEntity = new PrefillGroupEntity();
        prefillGroupEntity.setId(request.getId());
        prefillGroupEntity.setName(name);
        prefillGroupEntity.setType(defaultEmpty(request.getType()));
        prefillGroupEntity.setItems(serializeItems(request.getItems()));
        prefillGroupEntity.setDescription(defaultEmpty(request.getDescription()));
        // Go 的 DB.Save 会保存请求绑定后的零值，因此这里保留相同的全量更新语义。
        prefillGroupEntity.setCreatedTime(0L);
        prefillGroupEntity.setUpdatedTime(Instant.now().getEpochSecond());
        prefillGroupRepository.update(prefillGroupEntity);
        return toView(prefillGroupEntity);
    }

    /** Go 删除接口不校验记录是否存在。 */
    public void delete(Integer id) {
        ensurePersistenceAvailable();
        prefillGroupRepository.softDelete(id, LocalDateTime.now());
    }

    private void ensureNameAvailable(String name, Integer excludeId) {
        if (prefillGroupRepository.existsByName(name, excludeId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "组名称已存在");
        }
    }

    /** 数据库存储 JSON 字符串，对外恢复为 JSON 值。 */
    private String serializeItems(JsonNode items) {
        if (items == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(items);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "items 不是有效的 JSON 数据");
        }
    }

    private PrefillGroupView toView(PrefillGroupEntity prefillGroupEntity) {
        return new PrefillGroupView(
                prefillGroupEntity.getId(),
                prefillGroupEntity.getName(),
                prefillGroupEntity.getType(),
                deserializeItems(prefillGroupEntity.getItems()),
                emptyToNull(prefillGroupEntity.getDescription()),
                prefillGroupEntity.getCreatedTime(),
                prefillGroupEntity.getUpdatedTime()
        );
    }

    /** 读取异常表示历史数据已经不符合 PrefillGroup 模型。 */
    private JsonNode deserializeItems(String items) {
        if (items == null) {
            return null;
        }
        try {
            return objectMapper.readTree(items);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Prefill group items are invalid JSON");
        }
    }

    private String defaultEmpty(String value) {
        return value == null ? "" : value;
    }

    private String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    private void ensurePersistenceAvailable() {
        if (!prefillGroupRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Prefill group persistence is unavailable");
        }
    }
}
