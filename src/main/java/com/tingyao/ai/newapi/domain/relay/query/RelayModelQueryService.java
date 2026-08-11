package com.tingyao.ai.newapi.domain.relay.query;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ModelListMetadataService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class RelayModelQueryService {

    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;
    private final ModelRepository modelRepository;
    private final ModelListGroupResolver modelListGroupResolver;
    private final ModelListVisibilityService modelListVisibilityService;
    private final ModelListMetadataService modelListMetadataService;
    private final UserRepository userRepository;

    public RelayModelQueryService(AbilityRepository abilityRepository,
                                  ChannelRepository channelRepository,
                                  ModelRepository modelRepository,
                                  ModelListGroupResolver modelListGroupResolver,
                                  ModelListVisibilityService modelListVisibilityService,
                                  ModelListMetadataService modelListMetadataService,
                                  UserRepository userRepository) {
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
        this.modelRepository = modelRepository;
        this.modelListGroupResolver = modelListGroupResolver;
        this.modelListVisibilityService = modelListVisibilityService;
        this.modelListMetadataService = modelListMetadataService;
        this.userRepository = userRepository;
    }

    public List<OpenAiModelView> listModelViews(TokenContext tokenContext) {
        ModelListData modelListData = loadModelListData(tokenContext);
        return modelListMetadataService.buildModelViews(
                modelListData.getModelNames(),
                modelListData.getOwnerGroups()
        );
    }

    private Set<Integer> loadEnabledChannelIds(String effectiveGroup) {
        List<Integer> relatedChannelIds = abilityRepository.listEnabledByGroup(effectiveGroup).stream()
                .map(ability -> ability.getChannelId())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        // Model list should only expose channels that are still enabled at runtime.
        return channelRepository.listEnabledChannelIds(relatedChannelIds);
    }

    private ModelListData loadModelListData(TokenContext tokenContext) {
        ensurePersistenceAvailable();

        List<String> ownerGroups = modelListGroupResolver.resolveOwnerGroups(tokenContext);
        List<String> groupModelNames = tokenContext.isModelLimitsEnabled()
                ? List.of()
                : loadModelNames(ownerGroups);
        List<String> modelNames = modelListVisibilityService.filterVisibleModels(tokenContext, groupModelNames);

        return new ModelListData(modelNames, ownerGroups);
    }

    private List<String> loadModelNames(List<String> ownerGroups) {
        Set<String> modelNames = new LinkedHashSet<>();
        for (String ownerGroup : ownerGroups) {
            Set<Integer> enabledChannelIds = loadEnabledChannelIds(ownerGroup);
            modelNames.addAll(abilityRepository.listDistinctModelsByGroupAndChannelIds(ownerGroup, enabledChannelIds));
        }
        return List.copyOf(modelNames);
    }

    private void ensurePersistenceAvailable() {
        if (!abilityRepository.isPersistenceAvailable()
                || !channelRepository.isPersistenceAvailable()
                || !modelRepository.isPersistenceAvailable()
                || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay model persistence is not available");
        }
    }

    private static class ModelListData {

        private final List<String> modelNames;
        private final List<String> ownerGroups;

        private ModelListData(List<String> modelNames,
                              List<String> ownerGroups) {
            this.modelNames = modelNames;
            this.ownerGroups = ownerGroups;
        }

        public List<String> getModelNames() {
            return modelNames;
        }

        public List<String> getOwnerGroups() {
            return ownerGroups;
        }
    }
}
