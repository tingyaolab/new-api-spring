package com.tingyao.ai.newapi.domain.task.adapter.vertex;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiCredentials;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.task.adapter.gemini.GeminiVeoTaskAdapter;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class VertexVeoTaskAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final VertexVeoTaskAdapter adapter = new VertexVeoTaskAdapter(
            objectMapper, mock(VertexAiAccessTokenService.class), mock(GeminiVeoTaskAdapter.class),
            new VertexAiSettingsResolver(objectMapper), HttpClient.newHttpClient());

    @Test
    void buildsFetchPredictOperationUrlFromOperationName() {
        String operationName = "projects/demo-project/locations/us-central1/publishers/google/models/veo-3.0-generate-001/operations/123";

        assertThat(adapter.buildFetchUrl("https://vertex.example.com/", operationName)).isEqualTo(
                "https://vertex.example.com/v1/projects/demo-project/locations/us-central1/"
                        + "publishers/google/models/veo-3.0-generate-001:fetchPredictOperation");
    }

    @Test
    void buildsPredictLongRunningUrlFromServiceAccountChannel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(41);
        channel.setType(41);
        channel.setOther("us-central1");
        VertexAiCredentials credentials = new VertexAiCredentials();
        credentials.setProjectId("demo-project");
        TaskUpstreamContext context = new TaskUpstreamContext("https://vertex.example.com/", "credentials",
                "veo-3.0-generate-001", null, channel);

        assertThat(adapter.buildSubmitUrl(context, new VertexAiServiceAccountToken(credentials, "token"))).isEqualTo(
                "https://vertex.example.com/v1/projects/demo-project/locations/us-central1/"
                        + "publishers/google/models/veo-3.0-generate-001:predictLongRunning");
    }

    @Test
    void parsesBase64VideoIntoDataUrl() {
        assertThat(adapter.parseTaskResult("""
                {"done":true,"response":{"videos":[{"mimeType":"video/webm","bytesBase64Encoded":"dmlkZW8="}]}}
                """.getBytes()).getStatus()).isEqualTo(TaskStatus.SUCCESS);
        assertThat(adapter.parseTaskResult("""
                {"done":true,"response":{"videos":[{"mimeType":"video/webm","bytesBase64Encoded":"dmlkZW8="}]}}
                """.getBytes()).getResultUrl()).isEqualTo("data:video/webm;base64,dmlkZW8=");
    }

    @Test
    void marksUnfinishedAndFailedResponses() {
        assertThat(adapter.parseTaskResult("{\"done\":false}".getBytes()).getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(adapter.parseTaskResult("{\"error\":{\"message\":\"upstream failed\"}}".getBytes()).getStatus())
                .isEqualTo(TaskStatus.FAILURE);
    }

    @Test
    void convertsOpenAiVideoWithDataUriMetadata() throws Exception {
        TaskEntity task = task("task_public",
                "projects/demo/locations/global/publishers/google/models/veo-3.1-fast-generate-preview/operations/123");
        task.setStatus(TaskStatus.SUCCESS.name());
        task.setProgress("100%");
        task.setUpdatedAt(2600L);
        task.setFinishTime(2000L);
        task.setPrivateData("{\"upstream_task_id\":\"" + encode(
                "projects/demo/locations/global/publishers/google/models/veo-3.1-fast-generate-preview/operations/123")
                + "\",\"result_url\":\"data:video/mp4;base64,dmlkZW8=\"}");

        com.fasterxml.jackson.databind.JsonNode response = objectMapper.readTree(adapter.convertToOpenAiVideo(task));

        assertThat(response.path("id").asText()).isEqualTo("task_public");
        assertThat(response.has("task_id")).isFalse();
        assertThat(response.path("model").asText()).isEqualTo("veo-3.1-fast-generate-preview");
        assertThat(response.path("status").asText()).isEqualTo("completed");
        assertThat(response.path("progress").asInt()).isEqualTo(100);
        assertThat(response.path("completed_at").asLong()).isEqualTo(2600L);
        assertThat(response.at("/metadata/url").asText()).isEqualTo("data:video/mp4;base64,dmlkZW8=");
    }

    @Test
    void omitsMetadataForRemoteResultUrlAndMapsNotStartToUnknown() throws Exception {
        TaskEntity task = task("task_public", "models/veo-3.0-generate-001/operations/456");
        task.setStatus(TaskStatus.NOT_START.name());
        task.setPrivateData("{\"upstream_task_id\":\"" + encode("models/veo-3.0-generate-001/operations/456")
                + "\",\"result_url\":\"https://video.example.com/result.mp4\"}");

        com.fasterxml.jackson.databind.JsonNode response = objectMapper.readTree(adapter.convertToOpenAiVideo(task));

        assertThat(response.path("model").asText()).isEqualTo("veo-3.0-generate-001");
        assertThat(response.path("status").asText()).isEqualTo("unknown");
        assertThat(response.has("metadata")).isFalse();
    }

    private TaskEntity task(String publicTaskId, String operationName) {
        TaskEntity task = new TaskEntity();
        task.setTaskId(publicTaskId);
        task.setStatus(TaskStatus.QUEUED.name());
        task.setProgress("0%");
        task.setCreatedAt(1000L);
        task.setUpdatedAt(0L);
        task.setFinishTime(0L);
        task.setProperties("{\"origin_model_name\":\"wrong-model\"}");
        task.setPrivateData("{\"upstream_task_id\":\"" + encode(operationName) + "\"}");
        task.setData("{}");
        return task;
    }

    private String encode(String operationName) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(operationName.getBytes(StandardCharsets.UTF_8));
    }
}
