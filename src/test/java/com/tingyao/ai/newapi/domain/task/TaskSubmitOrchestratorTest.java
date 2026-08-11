package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.origin.TaskOriginResolver;
import com.tingyao.ai.newapi.domain.task.submission.VeoTaskSubmissionService;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TaskSubmitOrchestratorTest {

    @Test
    void submitRejectsMissingTokenContext() {
        TaskSubmitOrchestrator orchestrator = orchestrator(List.of());

        assertThatThrownBy(() -> orchestrator.submit(null, new TaskSubmitRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void submitReturnsClearPlaceholderWhenNoAdapterExists() {
        TaskSubmitOrchestrator orchestrator = orchestrator(List.of());
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setPlatform("missing");

        assertThatThrownBy(() -> orchestrator.submit(tokenContext(), request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_IMPLEMENTED));
    }

    @Test
    void submitDelegatesToResolvedAdapter() {
        CapturingTaskAdapter adapter = new CapturingTaskAdapter();
        TaskSubmitOrchestrator orchestrator = orchestrator(List.of(adapter));
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setPlatform("demo");

        TaskSubmitResult result = orchestrator.submit(tokenContext(), request);

        assertThat(adapter.validated).isTrue();
        assertThat(result.getPublicTaskId()).isEqualTo("task_demo");
        assertThat(request.getAction()).isEqualTo("generate");
    }

    @Test
    void submitRejectsRemixBeforeGenericGeminiRouting() {
        TaskOriginResolver taskOriginResolver = mock(TaskOriginResolver.class);
        TaskSubmitOrchestrator orchestrator = orchestrator(List.of(), taskOriginResolver);
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setOriginTaskId("task_origin");
        request.setAction("remixGenerate");
        TokenContext tokenContext = tokenContext();

        assertThatThrownBy(() -> orchestrator.submit(tokenContext, request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_IMPLEMENTED));
        verify(taskOriginResolver).resolve(tokenContext, "task_origin");
    }

    private TokenContext tokenContext() {
        return new TokenContext(
                1,
                7,
                "test-token",
                100,
                0,
                false,
                false,
                "",
                "default",
                "",
                false,
                null,
                -1L,
                false);
    }

    private TaskSubmitOrchestrator orchestrator(List<TaskAdapter> adapters) {
        return orchestrator(adapters, mock(TaskOriginResolver.class));
    }

    private TaskSubmitOrchestrator orchestrator(List<TaskAdapter> adapters, TaskOriginResolver taskOriginResolver) {
        return new TaskSubmitOrchestrator(new TaskAdapterRegistry(adapters), mock(VeoTaskSubmissionService.class),
                taskOriginResolver);
    }

    private static class CapturingTaskAdapter implements TaskAdapter {

        private boolean validated;

        @Override
        public String platform() {
            return "demo";
        }

        @Override
        public void validateRequestAndSetAction(TaskSubmitRequest request) {
            validated = true;
        }

        @Override
        public TaskSubmitResult submit(TaskSubmitRequest request) {
            TaskSubmitResult result = new TaskSubmitResult();
            result.setPublicTaskId("task_demo");
            result.setPlatform(platform());
            return result;
        }
    }
}
