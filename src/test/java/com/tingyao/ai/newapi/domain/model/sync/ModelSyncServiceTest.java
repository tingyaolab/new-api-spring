package com.tingyao.ai.newapi.domain.model.sync;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.model.MissingModelQueryService;
import com.tingyao.ai.newapi.domain.model.PricingMetadataService;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.web.dto.model.sync.ModelSyncOverwriteRequest;
import com.tingyao.ai.newapi.web.dto.model.sync.ModelSyncRequest;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelSyncServiceTest {

    private final ModelSyncExecutor executor = new ModelSyncExecutor();

    @AfterEach
    void shutdownExecutor() {
        executor.shutdown();
    }

    @Test
    void previewUsesDefaultUrlForZhCnAndReturnsFieldConflicts() throws Exception {
        ModelRepository modelRepository = mock(ModelRepository.class);
        VendorRepository vendorRepository = mock(VendorRepository.class);
        ModelEntity local = new ModelEntity();
        local.setModelName("model-a");
        local.setDescription("local description");
        local.setStatus(1);
        local.setSyncOfficial(1);
        when(modelRepository.listMetadata()).thenReturn(List.of(local));
        when(vendorRepository.listMetadata()).thenReturn(List.of());
        ModelSyncService service = service(modelRepository, vendorRepository, List.of(),
                "[{\"model_name\":\"model-a\",\"description\":\"upstream description\",\"status\":1}]", "[]");

        ModelSyncPreviewResult result = service.preview("zh-CN", "official");

        assertThat(result.getSource().getModelsUrl()).endsWith("/api/newapi/models.json");
        assertThat(result.getConflicts()).hasSize(1);
        assertThat(result.getConflicts().get(0).getFields()).extracting(ModelSyncConflictField::getField)
                .contains("description");
    }

    @Test
    void syncCreatesMissingModelAndVendor() throws Exception {
        ModelRepository modelRepository = mock(ModelRepository.class);
        VendorRepository vendorRepository = mock(VendorRepository.class);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(vendorRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelRepository.findByModelName(anyString())).thenReturn(Optional.empty());
        when(vendorRepository.findByName(anyString())).thenReturn(Optional.empty());
        ModelSyncService service = service(modelRepository, vendorRepository, List.of("model-a"),
                "[{\"model_name\":\"model-a\",\"description\":\"new\",\"vendor_name\":\"Vendor A\",\"status\":1}]",
                "[{\"name\":\"Vendor A\",\"description\":\"vendor\",\"status\":1}]");

        ModelSyncResult result = service.sync(new ModelSyncRequest());

        ArgumentCaptor<ModelEntity> modelCaptor = ArgumentCaptor.forClass(ModelEntity.class);
        verify(modelRepository).insert(modelCaptor.capture());
        verify(vendorRepository).insert(any());
        assertThat(result.getCreatedModels()).isEqualTo(1);
        assertThat(result.getCreatedVendors()).isEqualTo(1);
        assertThat(modelCaptor.getValue().getModelName()).isEqualTo("model-a");
    }

    @Test
    void syncDoesNotOverwriteModelWithOfficialSyncDisabled() throws Exception {
        ModelRepository modelRepository = mock(ModelRepository.class);
        VendorRepository vendorRepository = mock(VendorRepository.class);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(vendorRepository.isPersistenceAvailable()).thenReturn(true);
        ModelEntity local = new ModelEntity();
        local.setModelName("model-a");
        local.setSyncOfficial(0);
        when(modelRepository.findByModelName("model-a")).thenReturn(Optional.of(local));
        ModelSyncService service = service(modelRepository, vendorRepository, List.of(),
                "[{\"model_name\":\"model-a\",\"description\":\"upstream\"}]", "[]");
        ModelSyncRequest request = new ModelSyncRequest();
        ModelSyncOverwriteRequest overwrite = new ModelSyncOverwriteRequest();
        overwrite.setModelName("model-a");
        overwrite.setFields(List.of("description"));
        request.setOverwrite(List.of(overwrite));

        ModelSyncResult result = service.sync(request);

        assertThat(result.getUpdatedModels()).isZero();
        verify(modelRepository, never()).update(any());
    }

    @Test
    void syncContinuesWhenVendorRequestFails() throws Exception {
        ModelRepository modelRepository = mock(ModelRepository.class);
        VendorRepository vendorRepository = mock(VendorRepository.class);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(vendorRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelRepository.findByModelName(anyString())).thenReturn(Optional.empty());
        when(vendorRepository.findByName(anyString())).thenReturn(Optional.empty());
        MissingModelQueryService missing = mock(MissingModelQueryService.class);
        when(missing.listMissingModels()).thenReturn(List.of("model-a"));
        SsrfProtectedRemoteContentClient client = mock(SsrfProtectedRemoteContentClient.class);
        when(client.get(anyString(), anyMap(), any(Duration.class))).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.contains("vendors") ? response(500, "")
                    : response(200, "[{\"model_name\":\"model-a\",\"vendor_name\":\"Vendor A\"}]");
        });
        ModelSyncService service = new ModelSyncService(missing, modelRepository, vendorRepository,
                mock(PricingMetadataService.class), client, executor, new ObjectMapper());

        ModelSyncResult result = service.sync(new ModelSyncRequest());

        assertThat(result.getCreatedModels()).isEqualTo(1);
        assertThat(result.getCreatedVendors()).isEqualTo(1);
    }

    private ModelSyncService service(ModelRepository modelRepository, VendorRepository vendorRepository,
                                     List<String> missingModels, String modelsBody, String vendorsBody) throws Exception {
        MissingModelQueryService missing = mock(MissingModelQueryService.class);
        when(missing.listMissingModels()).thenReturn(missingModels);
        SsrfProtectedRemoteContentClient client = mock(SsrfProtectedRemoteContentClient.class);
        when(client.get(anyString(), anyMap(), any(Duration.class))).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.contains("vendors") ? response(200, vendorsBody) : response(200, modelsBody);
        });
        return new ModelSyncService(missing, modelRepository, vendorRepository,
                mock(PricingMetadataService.class), client, executor, new ObjectMapper());
    }

    private RemoteContentResponse response(int status, String body) throws Exception {
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(response.getStatusCode()).thenReturn(status);
        when(response.getBody()).thenReturn(new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
        return response;
    }
}
