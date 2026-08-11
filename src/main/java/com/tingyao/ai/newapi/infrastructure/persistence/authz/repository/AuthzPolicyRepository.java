package com.tingyao.ai.newapi.infrastructure.persistence.authz.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.AuthzRoleEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.entity.CasbinRuleEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.mapper.AuthzRoleMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.authz.mapper.CasbinRuleMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public class AuthzPolicyRepository {

    private final ObjectProvider<AuthzRoleMapper> authzRoleMapperProvider;
    private final ObjectProvider<CasbinRuleMapper> casbinRuleMapperProvider;

    public AuthzPolicyRepository(ObjectProvider<AuthzRoleMapper> authzRoleMapperProvider,
                                 ObjectProvider<CasbinRuleMapper> casbinRuleMapperProvider) {
        this.authzRoleMapperProvider = authzRoleMapperProvider;
        this.casbinRuleMapperProvider = casbinRuleMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return authzRoleMapperProvider.getIfAvailable() != null
                && casbinRuleMapperProvider.getIfAvailable() != null;
    }

    public List<CasbinRuleEntity> listRules() {
        CasbinRuleMapper mapper = requireRuleMapper();
        // Go adapter 按 id 升序加载策略
        LambdaQueryWrapper<CasbinRuleEntity> query = new LambdaQueryWrapper<CasbinRuleEntity>()
                .orderByAsc(CasbinRuleEntity::getId);
        return mapper.selectList(query);
    }

    public void upsertRole(AuthzRoleEntity entity) {
        AuthzRoleMapper mapper = requireRoleMapper();
        LambdaQueryWrapper<AuthzRoleEntity> query = new LambdaQueryWrapper<AuthzRoleEntity>()
                .eq(AuthzRoleEntity::getKey, entity.getKey())
                .last("LIMIT 1");
        AuthzRoleEntity existing = mapper.selectOne(query);
        if (existing == null) {
            mapper.insert(entity);
            return;
        }
        entity.setId(existing.getId());
        mapper.updateById(entity);
    }

    public void replaceRolePolicies(Collection<String> subjects, List<CasbinRuleEntity> rules) {
        CasbinRuleMapper mapper = requireRuleMapper();
        if (subjects == null || subjects.isEmpty()) {
            return;
        }
        // 内置角色策略每次启动按目录重置
        LambdaUpdateWrapper<CasbinRuleEntity> delete = new LambdaUpdateWrapper<CasbinRuleEntity>()
                .eq(CasbinRuleEntity::getPtype, "p")
                .in(CasbinRuleEntity::getV0, subjects);
        mapper.delete(delete);
        insertRules(rules);
    }

    public void replaceUserPolicies(String subject, String resource, List<CasbinRuleEntity> rules) {
        CasbinRuleMapper mapper = requireRuleMapper();
        // 用户覆盖按资源整体替换
        LambdaUpdateWrapper<CasbinRuleEntity> delete = new LambdaUpdateWrapper<CasbinRuleEntity>()
                .eq(CasbinRuleEntity::getPtype, "p")
                .eq(CasbinRuleEntity::getV0, subject)
                .eq(CasbinRuleEntity::getV1, resource);
        mapper.delete(delete);
        insertRules(rules);
    }

    public void clearUserPolicies(String subject) {
        CasbinRuleMapper mapper = requireRuleMapper();
        // Go ClearUserAuthorization 按 subject 清空
        LambdaUpdateWrapper<CasbinRuleEntity> delete = new LambdaUpdateWrapper<CasbinRuleEntity>()
                .eq(CasbinRuleEntity::getPtype, "p")
                .eq(CasbinRuleEntity::getV0, subject);
        mapper.delete(delete);
    }

    private void insertRules(List<CasbinRuleEntity> rules) {
        if (rules == null || rules.isEmpty()) {
            return;
        }
        CasbinRuleMapper mapper = requireRuleMapper();
        for (CasbinRuleEntity rule : rules) {
            // 兼容无 upsert 的测试数据库
            if (!existsRule(mapper, rule)) {
                mapper.insert(rule);
            }
        }
    }

    private boolean existsRule(CasbinRuleMapper mapper, CasbinRuleEntity rule) {
        // 唯一索引字段全量参与匹配
        LambdaQueryWrapper<CasbinRuleEntity> query = new LambdaQueryWrapper<CasbinRuleEntity>()
                .eq(CasbinRuleEntity::getPtype, normalize(rule.getPtype()))
                .eq(CasbinRuleEntity::getV0, normalize(rule.getV0()))
                .eq(CasbinRuleEntity::getV1, normalize(rule.getV1()))
                .eq(CasbinRuleEntity::getV2, normalize(rule.getV2()))
                .eq(CasbinRuleEntity::getV3, normalize(rule.getV3()))
                .eq(CasbinRuleEntity::getV4, normalize(rule.getV4()))
                .eq(CasbinRuleEntity::getV5, normalize(rule.getV5()));
        return mapper.selectCount(query) > 0;
    }

    private AuthzRoleMapper requireRoleMapper() {
        AuthzRoleMapper mapper = authzRoleMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Authz role persistence is unavailable");
        }
        return mapper;
    }

    private CasbinRuleMapper requireRuleMapper() {
        CasbinRuleMapper mapper = casbinRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Authz rule persistence is unavailable");
        }
        return mapper;
    }

    private String normalize(String value) {
        return value == null ? "" : value;
    }
}
