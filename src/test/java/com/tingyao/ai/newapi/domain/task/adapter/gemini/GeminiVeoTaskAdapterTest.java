package com.tingyao.ai.newapi.domain.task.adapter.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiVeoTaskAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GeminiVeoTaskAdapter adapter = new GeminiVeoTaskAdapter(objectMapper, new VeoMultipartRequestParser(objectMapper));

    @Test
    void buildsVeoPayloadAndUsesMetadataForBilling() {
        TaskSubmitRequest request = request("""
                {
                  "model":"veo-3.1-fast-generate-preview",
                  "prompt":"A lantern floating over a lake",
                  "size":"3840x2160",
                  "duration":6,
                  "images":["data:image/png;base64,iVBORw0KGgo="],
                  "metadata":{"durationSeconds":12,"resolution":"4k","generateAudio":true}
                }
                """);

        JsonNode payload = adapter.buildVeoRequestPayload(request);
        Map<String, Double> ratios = adapter.estimateBilling(request);

        assertThat(payload.at("/instances/0/prompt").asText()).isEqualTo("A lantern floating over a lake");
        assertThat(payload.at("/instances/0/image/bytesBase64Encoded").asText()).isEqualTo("iVBORw0KGgo=");
        assertThat(payload.at("/instances/0/image/mimeType").asText()).isEqualTo("image/png");
        assertThat(payload.at("/parameters/durationSeconds").asInt()).isEqualTo(12);
        assertThat(payload.at("/parameters/resolution").asText()).isEqualTo("4k");
        assertThat(payload.at("/parameters/sampleCount").asInt()).isEqualTo(1);
        assertThat(ratios).containsEntry("seconds", 12D).containsEntry("resolution", 2.333333D);
    }

    @Test
    void ignoresRemoteImageUrlAndUsesGoDefaultParameters() {
        TaskSubmitRequest request = request("""
                {"model":"veo-3.0-generate-001","prompt":"A cloud","image":"https://example.com/image.png"}
                """);

        JsonNode payload = adapter.buildVeoRequestPayload(request);
        Map<String, Double> ratios = adapter.estimateBilling(request);

        assertThat(payload.at("/instances/0/image").isMissingNode()).isTrue();
        assertThat(payload.at("/parameters/sampleCount").asInt()).isEqualTo(1);
        assertThat(ratios).containsEntry("seconds", 8D).containsEntry("resolution", 1D);
    }

    @Test
    void rejectsMissingPromptAndBuildsDefaultVersionUrl() {
        TaskSubmitRequest invalidRequest = request("{" + "\"model\":\"veo-3.0-generate-001\"}");

        assertThatThrownBy(() -> adapter.validateRequestAndSetAction(invalidRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("prompt");
        assertThat(adapter.buildSubmitUrl(new TaskUpstreamContext(
                "https://generativelanguage.googleapis.com/", "key", "veo-3.0-generate-001", null)))
                .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/veo-3.0-generate-001:predictLongRunning");
    }

    @Test
    void buildsOperationQueryAndExtractsGeneratedVideoUrl() {
        TaskFetchRequest request = new TaskFetchRequest();
        request.setBaseUrl("https://generativelanguage.googleapis.com/");
        request.setKey("key");
        request.setBody(Map.of("task_id", "bW9kZWxzL3Zlby9vcGVyYXRpb25zLzEyMw"));

        assertThat(adapter.buildFetchUrl(request))
                .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/veo/operations/123");
        assertThat(adapter.parseTaskResult("""
                {"done":true,"response":{"generateVideoResponse":{"generatedVideos":[{"video":{"uri":"https://media.example/video.mp4"}}]}}}
                """.getBytes(StandardCharsets.UTF_8)))
                .extracting(taskInfo -> taskInfo.getStatus())
                .isEqualTo(TaskStatus.SUCCESS);
        assertThat(adapter.parseTaskResult("""
                {"done":true,"response":{"generateVideoResponse":{"generatedVideos":[{"video":{"uri":"https://media.example/video.mp4"}}]}}}
                """.getBytes(StandardCharsets.UTF_8)).getResultUrl())
                .isEqualTo("https://media.example/video.mp4");
    }

    @Test
    void convertsMultipartInputReferenceToVeoImage() {
        String boundary = "task-boundary";
        TaskSubmitRequest request = request(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"model\"\r\n\r\nveo-3.0-generate-001\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"prompt\"\r\n\r\nA river\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"input_reference\"; filename=\"image.png\"\r\n"
                + "Content-Type: image/png\r\n\r\nPNG\r\n--" + boundary + "--\r\n"));
        request.setHeaders(Map.of("Content-Type", "multipart/form-data; boundary=" + boundary));

        JsonNode payload = adapter.buildVeoRequestPayload(request);

        assertThat(payload.at("/instances/0/prompt").asText()).isEqualTo("A river");
        assertThat(payload.at("/instances/0/image/mimeType").asText()).isEqualTo("image/png");
        assertThat(payload.at("/instances/0/image/bytesBase64Encoded").asText()).isEqualTo("UE5H");
    }

    @Test
    void convertsOpenAiVideoFromUpstreamOperationName() throws Exception {
        TaskEntity task = task("task_public",
                "projects/demo/locations/us-central1/publishers/google/models/veo-3.1-generate-preview/operations/123");
        task.setStatus(TaskStatus.SUCCESS.name());
        task.setProgress("75%");
        task.setFinishTime(2000L);
        task.setUpdatedAt(2500L);
        task.setProperties("{\"origin_model_name\":\"wrong-model\"}");

        JsonNode response = objectMapper.readTree(adapter.convertToOpenAiVideo(task));

        assertThat(response.path("id").asText()).isEqualTo("task_public");
        assertThat(response.has("task_id")).isFalse();
        assertThat(response.path("model").asText()).isEqualTo("veo-3.1-generate-preview");
        assertThat(response.path("status").asText()).isEqualTo("completed");
        assertThat(response.path("progress").asInt()).isEqualTo(75);
        assertThat(response.path("completed_at").asLong()).isEqualTo(2000L);
    }

    @Test
    void fallsBackToUpdatedAtWhenFinishTimeIsMissing() throws Exception {
        TaskEntity task = task("task_public",
                "models/veo-3.0-fast-generate-001/operations/456");
        task.setStatus(TaskStatus.IN_PROGRESS.name());
        task.setProgress("not-a-percent");
        task.setFinishTime(0L);
        task.setUpdatedAt(3000L);

        JsonNode response = objectMapper.readTree(adapter.convertToOpenAiVideo(task));

        assertThat(response.path("model").asText()).isEqualTo("veo-3.0-fast-generate-001");
        assertThat(response.path("status").asText()).isEqualTo("in_progress");
        assertThat(response.path("progress").asInt()).isZero();
        assertThat(response.path("completed_at").asLong()).isEqualTo(3000L);
    }

    private TaskSubmitRequest request(String body) {
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setBodyBytes(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private TaskEntity task(String publicTaskId, String operationName) {
        TaskEntity task = new TaskEntity();
        task.setTaskId(publicTaskId);
        task.setStatus(TaskStatus.QUEUED.name());
        task.setProgress("0%");
        task.setCreatedAt(1000L);
        task.setUpdatedAt(0L);
        task.setFinishTime(0L);
        task.setPrivateData("{\"upstream_task_id\":\"" + encode(operationName) + "\"}");
        task.setProperties("{}");
        task.setData("{}");
        return task;
    }

    private String encode(String operationName) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(operationName.getBytes(StandardCharsets.UTF_8));
    }
}
