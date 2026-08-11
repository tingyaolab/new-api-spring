package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionCreationResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository.RedemptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 处理管理员对兑换码的创建、修改和软删除。 */
@Service
public class RedemptionManagementService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedemptionManagementService.class);
    private static final int DEFAULT_QUOTA = 100;
    private static final int MAX_CREATE_COUNT = 100;

    private final PaymentComplianceService paymentComplianceService;
    private final RedemptionRepository redemptionRepository;

    public RedemptionManagementService(PaymentComplianceService paymentComplianceService,
                                       RedemptionRepository redemptionRepository) {
        this.paymentComplianceService = paymentComplianceService;
        this.redemptionRepository = redemptionRepository;
    }

    public RedemptionCreationResult create(Integer administratorId,
                                            String name,
                                            Integer quota,
                                            Integer count,
                                            Long expiredTime) {
        paymentComplianceService.requireConfirmed();
        ensurePersistenceAvailable();
        validateCreateRequest(name, count, expiredTime);
        if (administratorId == null || administratorId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Administrator authentication required");
        }

        int normalizedQuota = quota == null || quota == 0 ? DEFAULT_QUOTA : quota;
        int normalizedCount = count;
        long normalizedExpiredTime = expiredTime == null ? 0L : expiredTime;
        List<String> keys = new ArrayList<>(normalizedCount);
        // 不包裹批量事务，插入失败时返回已落库的部分密钥，保持 Go 行为。
        for (int index = 0; index < normalizedCount; index++) {
            String key = UUID.randomUUID().toString().replace("-", "");
            RedemptionEntity redemptionEntity = buildRedemption(
                    administratorId, name, key, normalizedQuota, normalizedExpiredTime);
            try {
                if (!redemptionRepository.insert(redemptionEntity)) {
                    LOGGER.error("Failed to insert redemption code, administratorId={}, createdCount={}",
                            administratorId, keys.size());
                    return new RedemptionCreationResult(false, keys);
                }
            } catch (RuntimeException exception) {
                LOGGER.error("Failed to insert redemption code, administratorId={}, createdCount={}",
                        administratorId, keys.size(), exception);
                return new RedemptionCreationResult(false, keys);
            }
            keys.add(key);
        }
        return new RedemptionCreationResult(true, keys);
    }

    public RedemptionEntity update(Integer id,
                                   String name,
                                   Integer quota,
                                   Integer status,
                                   Long expiredTime,
                                   boolean statusOnly) {
        ensurePersistenceAvailable();
        RedemptionEntity redemptionEntity = findRequired(id);
        if (statusOnly) {
            // Go 对任意非空 status_only 都只写状态，已使用状态也允许被管理员改回。
            redemptionEntity.setStatus(status == null ? 0 : status);
        } else {
            long normalizedExpiredTime = expiredTime == null ? 0L : expiredTime;
            validateExpiredTime(normalizedExpiredTime);
            redemptionEntity.setName(name == null ? "" : name);
            redemptionEntity.setQuota(quota == null ? 0 : quota);
            redemptionEntity.setExpiredTime(normalizedExpiredTime);
        }
        if (!redemptionRepository.updateAdministrative(redemptionEntity)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Redemption code was not found");
        }
        return redemptionEntity;
    }

    public void delete(Integer id) {
        ensurePersistenceAvailable();
        findRequired(id);
        if (!redemptionRepository.softDeleteById(id, LocalDateTime.now(ZoneOffset.UTC))) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Redemption code was not found");
        }
    }

    public int deleteInvalid() {
        ensurePersistenceAvailable();
        long now = Instant.now().getEpochSecond();
        return redemptionRepository.softDeleteInvalid(now, LocalDateTime.now(ZoneOffset.UTC));
    }

    private RedemptionEntity buildRedemption(Integer administratorId,
                                             String name,
                                             String key,
                                             int quota,
                                             long expiredTime) {
        RedemptionEntity redemptionEntity = new RedemptionEntity();
        redemptionEntity.setUserId(administratorId);
        redemptionEntity.setName(name);
        redemptionEntity.setKey(key);
        redemptionEntity.setStatus(RedemptionStatus.ENABLED);
        redemptionEntity.setQuota(quota);
        redemptionEntity.setCreatedTime(Instant.now().getEpochSecond());
        redemptionEntity.setRedeemedTime(0L);
        redemptionEntity.setUsedUserId(0);
        redemptionEntity.setExpiredTime(expiredTime);
        return redemptionEntity;
    }

    private void validateCreateRequest(String name, Integer count, Long expiredTime) {
        int nameLength = name == null ? 0 : name.codePointCount(0, name.length());
        if (nameLength == 0 || nameLength > 20) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Redemption code name length must be between 1-20");
        }
        if (count == null || count <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Redemption code count must be greater than 0");
        }
        if (count > MAX_CREATE_COUNT) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Maximum 100 redemption codes can be generated at once");
        }
        validateExpiredTime(expiredTime == null ? 0L : expiredTime);
    }

    private void validateExpiredTime(long expiredTime) {
        if (expiredTime != 0L && expiredTime < Instant.now().getEpochSecond()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Expiration time cannot be earlier than current time");
        }
    }

    private RedemptionEntity findRequired(Integer id) {
        if (id == null || id == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Redemption code id must not be zero");
        }
        return redemptionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Redemption code was not found"));
    }

    private void ensurePersistenceAvailable() {
        if (!redemptionRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Redemption persistence is not available");
        }
    }
}
