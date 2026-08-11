package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.body.BodyStorageCacheManager;
import com.tingyao.ai.newapi.support.web.body.BodyStorageMetrics;
import com.tingyao.ai.newapi.support.web.body.BodyStorageOptions;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;
import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelayRequestDecompressionFilterTest {

    @TempDir
    Path tempDir;

    @Test
    void decompressesGzipBodyAndRemovesContentEncoding() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        MockHttpServletRequest request = relayRequest(gzip("{\"model\":\"gpt-4o\"}"), "gzip");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);
        AtomicReference<HttpServletRequest> decodedRequestRef = new AtomicReference<>();
        AtomicReference<byte[]> decodedBodyRef = new AtomicReference<>();
        doAnswer(invocation -> {
            HttpServletRequest decodedRequest = invocation.getArgument(0);
            decodedRequestRef.set(decodedRequest);
            decodedBodyRef.set(decodedRequest.getInputStream().readAllBytes());
            return null;
        }).when(filterChain).doFilter(any(), any());

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(any(), any());
        HttpServletRequest decodedRequest = decodedRequestRef.get();
        assertThat(decodedRequest.getHeader("Content-Encoding")).isNull();
        assertThat(decodedRequest.getContentLengthLong()).isEqualTo(18L);
        assertThat(decodedBodyRef.get())
                .isEqualTo("{\"model\":\"gpt-4o\"}".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsMalformedGzipBody() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        MockHttpServletRequest request = relayRequest("not-gzip".getBytes(StandardCharsets.UTF_8), "gzip");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(400);
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void decompressesBrotliBody() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        byte[] compressedHello = new byte[]{11, 2, -128, 104, 101, 108, 108, 111, 3};
        MockHttpServletRequest request = relayRequest(compressedHello, "br");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);
        AtomicReference<byte[]> decodedBodyRef = new AtomicReference<>();
        doAnswer(invocation -> {
            HttpServletRequest decodedRequest = invocation.getArgument(0);
            decodedBodyRef.set(decodedRequest.getInputStream().readAllBytes());
            return null;
        }).when(filterChain).doFilter(any(), any());

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(any(), any());
        assertThat(decodedBodyRef.get())
                .isEqualTo("hello".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsBodyThatExceedsLimitAfterDecompression() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        byte[] expandedBody = new byte[1024 * 1024 + 1];
        MockHttpServletRequest request = relayRequest(gzip(expandedBody), "gzip");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(413);
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void appliesSameLimitToUncompressedRelayBody() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        MockHttpServletRequest request = relayRequest(new byte[1024 * 1024 + 1], null);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(413);
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void ignoresCompressedBodiesOutsideRelayRoutes() throws Exception {
        OptionService optionService = mock(OptionService.class);
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/user/login");
        request.addHeader("Content-Encoding", "gzip");
        request.setContent(gzip("{}"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void spillsDecodedBodyToDiskAndCleansItAfterFilterChain() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        BodyStorageOptions storageOptions = mock(BodyStorageOptions.class);
        Path cacheDirectory = tempDir.resolve("new-api-body-cache");
        when(storageOptions.resolve()).thenReturn(new BodyStorageConfiguration(
                true, 4L, 1024L, tempDir.toString(), cacheDirectory));
        BodyStorageMetrics metrics = new BodyStorageMetrics();
        BodyStorageCacheManager cacheManager = new BodyStorageCacheManager(storageOptions, Clock.systemUTC());
        RequestBodyStorageFactory storageFactory = new RequestBodyStorageFactory(
                storageOptions, metrics, cacheManager);
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(optionService, storageFactory);
        MockHttpServletRequest request = relayRequest(gzip("decoded-body"), "gzip");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);
        doAnswer(invocation -> {
            HttpServletRequest decodedRequest = invocation.getArgument(0);
            assertThat(metrics.snapshot().getActiveDiskFiles()).isEqualTo(1L);
            assertThat(decodedRequest.getInputStream().readAllBytes())
                    .isEqualTo("decoded-body".getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(filterChain).doFilter(any(), any());

        filter.doFilter(request, response, filterChain);

        assertThat(metrics.snapshot().getActiveDiskFiles()).isZero();
        try (java.util.stream.Stream<Path> paths = Files.list(cacheDirectory)) {
            assertThat(paths.count()).isZero();
        }
    }

    @Test
    void propagatesDownstreamIoFailureInsteadOfMisreportingBadRequest() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("1"));
        RelayRequestDecompressionFilter filter = new RelayRequestDecompressionFilter(
                optionService, com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createFactory());
        MockHttpServletRequest request = relayRequest("{}".getBytes(StandardCharsets.UTF_8), null);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);
        doThrow(new java.io.IOException("response failed")).when(filterChain).doFilter(any(), any());

        assertThatThrownBy(() -> filter.doFilter(request, response, filterChain))
                .isInstanceOf(java.io.IOException.class)
                .hasMessage("response failed");
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private MockHttpServletRequest relayRequest(byte[] body, String encoding) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        if (encoding != null) {
            request.addHeader("Content-Encoding", encoding);
        }
        request.setContent(body);
        return request;
    }

    private byte[] gzip(String value) throws Exception {
        return gzip(value.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] gzip(byte[] value) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (GZIPOutputStream gzipOutputStream = new GZIPOutputStream(outputStream)) {
            gzipOutputStream.write(value);
        }
        return outputStream.toByteArray();
    }
}
