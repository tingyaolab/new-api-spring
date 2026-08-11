package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.CachedBodyHttpServletRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorage;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageException;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;
import com.tingyao.ai.newapi.support.web.body.RequestBodyTooLargeException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.brotli.dec.BrotliInputStream;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** 解压 Relay 请求体，并对解压后的数据执行统一限长。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RelayRequestDecompressionFilter extends OncePerRequestFilter {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;
    private static final Set<String> RELAY_PATH_PREFIXES = Set.of("/v1/", "/v1beta/", "/pg/");

    private final OptionService optionService;
    private final RequestBodyStorageFactory storageFactory;

    public RelayRequestDecompressionFilter(OptionService optionService,
                                           RequestBodyStorageFactory storageFactory) {
        this.optionService = optionService;
        this.storageFactory = storageFactory;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return !isRelayPath(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String encoding = normalizeEncoding(request.getHeader("Content-Encoding"));
        RequestBodyStorage storage;
        try (InputStream decodedStream = createDecodedStream(request.getInputStream(), encoding)) {
            long decodedContentLength = isCompressedEncoding(encoding) ? -1L : request.getContentLengthLong();
            storage = storageFactory.create(
                    decodedStream, decodedContentLength, resolveMaxBytes());
        } catch (RequestBodyTooLargeException exception) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        } catch (RequestBodyStorageException exception) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return;
        } catch (IOException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        StoredRequestBody storedRequestBody = new StoredRequestBody(storage);
        Set<String> removedHeaders = isCompressedEncoding(encoding)
                ? Set.of("Content-Encoding")
                : Set.of();
        CachedBodyHttpServletRequest decodedRequest = new CachedBodyHttpServletRequest(
                request, storedRequestBody, removedHeaders);
        try {
            filterChain.doFilter(decodedRequest, response);
        } finally {
            storedRequestBody.close();
        }
    }

    private InputStream createDecodedStream(InputStream inputStream, String encoding) throws IOException {
        if ("gzip".equals(encoding)) {
            return new GZIPInputStream(inputStream);
        }
        if ("br".equals(encoding)) {
            return new BrotliInputStream(inputStream);
        }
        return inputStream;
    }

    private long resolveMaxBytes() {
        long maxRequestBodyMb = optionService.getValue(OPTION_MAX_REQUEST_BODY_MB)
                .map(this::parseLong)
                .filter(value -> value > 0L)
                .orElse(DEFAULT_MAX_REQUEST_BODY_MB);
        return Math.multiplyExact(maxRequestBodyMb, 1024L * 1024L);
    }

    private long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_MAX_REQUEST_BODY_MB;
        }
    }

    private String normalizeEncoding(String encoding) {
        return encoding == null ? "" : encoding.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isCompressedEncoding(String encoding) {
        return "gzip".equals(encoding) || "br".equals(encoding);
    }

    private boolean isRelayPath(String path) {
        if (path == null) {
            return false;
        }
        for (String prefix : RELAY_PATH_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
