package com.tingyao.ai.newapi.domain.task.content;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证 OpenAI/Sora 内容地址必须使用渠道凭据和上游任务标识。 */
class TaskContentRemoteRequestResolverTest {

    @Test
    void resolvesOpenAiContentEndpointWithChannelAuthorization() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(9);
        channel.setType(ChannelConstants.TYPE_OPENAI);
        channel.setBaseUrl("https://gateway.example.com/");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(9)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("channel-key");

        TaskEntity task = task(9);
        TaskPrivateData privateData = new TaskPrivateData();
        privateData.setUpstreamTaskId("video_upstream");
        TaskContentRemoteRequest request = new TaskContentRemoteRequestResolver(channelRepository, channelKeyCodec, new ObjectMapper())
                .resolve(task, privateData);

        assertThat(request.getUrl()).isEqualTo("https://gateway.example.com/v1/videos/video_upstream/content");
        assertThat(request.getHeaders()).containsEntry("Authorization", "Bearer channel-key");
    }

    @Test
    void usesGoOpenAiDefaultBaseUrlForSoraChannel() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(10);
        channel.setType(ChannelConstants.TYPE_SORA);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(10)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("sora-key");

        TaskContentRemoteRequest request = new TaskContentRemoteRequestResolver(channelRepository, channelKeyCodec, new ObjectMapper())
                .resolve(task(10), new TaskPrivateData());

        assertThat(request.getUrl()).isEqualTo("https://api.openai.com/v1/videos/task_public/content");
        assertThat(request.getHeaders()).containsEntry("Authorization", "Bearer sora-key");
    }

    @Test
    void resolvesGeminiContentUrlFromStoredOperationResponse() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(11);
        channel.setType(ChannelConstants.TYPE_GEMINI);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(11)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("gemini-key");
        TaskEntity task = task(11);
        task.setData("""
                {"response":{"generateVideoResponse":{"generatedVideos":[{"video":{"uri":"https://media.example/video.mp4"}}]}}}
                """);

        TaskContentRemoteRequest request = new TaskContentRemoteRequestResolver(channelRepository, channelKeyCodec, new ObjectMapper())
                .resolve(task, new TaskPrivateData());

        assertThat(request.getUrl()).isEqualTo("https://media.example/video.mp4?key=gemini-key");
    }

    @Test
    void resolvesChannelProxyFromChannelSetting() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(12);
        channel.setType(ChannelConstants.TYPE_VERTEX_AI);
        channel.setSetting("{\"proxy\":\"socks5h://proxy.example.com:1080\"}");
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.findById(12)).thenReturn(Optional.of(channel));
        TaskPrivateData privateData = new TaskPrivateData();
        privateData.setResultUrl("https://video.example.com/result.mp4");

        TaskContentRemoteRequest request = new TaskContentRemoteRequestResolver(
                channelRepository, channelKeyCodec, new ObjectMapper()).resolve(task(12), privateData);

        assertThat(request.getProxy()).isEqualTo("socks5h://proxy.example.com:1080");
    }

    private TaskEntity task(int channelId) {
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_public");
        task.setChannelId(channelId);
        return task;
    }
}
