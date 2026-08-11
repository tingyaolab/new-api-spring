package com.tingyao.ai.newapi.domain.task.adapter.sora;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证 Sora JSON 协议和未实现 multipart 边界。 */
class SoraTaskAdapterTest {

    private final SoraTaskAdapter adapter = new SoraTaskAdapter(new ObjectMapper());

    @Test
    void validatesJsonRequestAndCalculatesRatios() {
        TaskSubmitRequest request = request("{\"prompt\":\"make video\",\"model\":\"sora-2-pro\",\"seconds\":\"8\",\"size\":\"1792x1024\"}");

        adapter.validateRequestAndSetAction(request);

        assertThat(request.getAction()).isEqualTo("textGenerate");
        assertThat(adapter.estimateBilling(request)).containsEntry("seconds", 8D).containsEntry("size", 1.666667D);
    }

    @Test
    void rejectsMultipartUntilFormRewriteIsImplemented() {
        TaskSubmitRequest request = request("{}");
        request.setHeaders(Map.of("Content-Type", "multipart/form-data; boundary=demo"));

        assertThatThrownBy(() -> adapter.validateRequestAndSetAction(request)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("multipart");
    }

    @Test
    void parsesCompletedStatusAndConvertsPublicVideoId() {
        TaskInfo info = adapter.parseTaskResult("{\"id\":\"upstream\",\"status\":\"completed\",\"progress\":100}".getBytes(StandardCharsets.UTF_8));
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_public");
        task.setData("{\"id\":\"upstream\",\"status\":\"completed\"}");

        assertThat(info.getStatus()).isEqualTo(TaskStatus.SUCCESS);
        assertThat(new String(adapter.convertToOpenAiVideo(task), StandardCharsets.UTF_8)).contains("task_public");
    }

    private TaskSubmitRequest request(String body) {
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setBodyBytes(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
