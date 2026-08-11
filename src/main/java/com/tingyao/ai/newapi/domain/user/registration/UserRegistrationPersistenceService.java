package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateCodeGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** 在独立事务中持久化注册用户，保证后置奖励仅在提交后执行。 */
@Service
public class UserRegistrationPersistenceService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AffiliateCodeGenerator affiliateCodeGenerator;
    private final Clock clock;

    public UserRegistrationPersistenceService(UserRepository userRepository,
                                              PasswordEncoder passwordEncoder,
                                              AffiliateCodeGenerator affiliateCodeGenerator,
                                              Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.affiliateCodeGenerator = affiliateCodeGenerator;
        this.clock = clock;
    }

    /** 仅写入用户本身，邀请码奖励由事务提交后的服务处理。 */
    @Transactional
    public UserEntity createUser(String username,
                                 String password,
                                 String email,
                                 int inviterId,
                                 int quotaForNewUser) {
        // 预检查用于返回明确错误，数据库唯一约束仍负责并发场景。
        if (userRepository.existsByUsernameOrEmailIncludingDeleted(username, email)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "User already exists");
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setUsername(username);
        userEntity.setPassword(passwordEncoder.encode(password));
        userEntity.setDisplayName(username);
        userEntity.setEmail(email);
        userEntity.setRole(AuthConstants.ROLE_COMMON_USER);
        userEntity.setStatus(AuthConstants.USER_STATUS_ENABLED);
        userEntity.setQuota(quotaForNewUser);
        userEntity.setUsedQuota(0);
        userEntity.setRequestCount(0);
        // Group 固定为 Go User 的数据库默认值，而非后台创建用户的可配置分组。
        userEntity.setUserGroup("default");
        userEntity.setAffCode(affiliateCodeGenerator.generate());
        userEntity.setAffCount(0);
        userEntity.setAffQuota(0);
        userEntity.setAffHistory(0);
        userEntity.setInviterId(inviterId);
        userEntity.setSetting("{}");
        userEntity.setCreatedAt(Instant.now(clock).getEpochSecond());

        try {
            userRepository.insert(userEntity);
        } catch (DuplicateKeyException exception) {
            // 用户名或极低概率的邀请码冲突均按注册已存在处理。
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "User already exists");
        }
        return userEntity;
    }
}
