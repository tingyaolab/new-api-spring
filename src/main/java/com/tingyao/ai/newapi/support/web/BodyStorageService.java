package com.tingyao.ai.newapi.support.web;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorage;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageException;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;
import com.tingyao.ai.newapi.support.web.body.RequestBodyTooLargeException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class BodyStorageService {

    private final RequestBodyStorageFactory storageFactory;

    public BodyStorageService(RequestBodyStorageFactory storageFactory) {
        this.storageFactory = storageFactory;
    }

    public StoredRequestBody store(HttpServletRequest request, long maxBodyBytes) {
        if (request instanceof CachedBodyHttpServletRequest cachedRequest) {
            StoredRequestBody storedRequestBody = cachedRequest.getStoredRequestBody();
            if (storedRequestBody.size() > maxBodyBytes) {
                throw new I18nBusinessException(
                        ErrorCode.PAYLOAD_TOO_LARGE,
                        I18nMessageKeys.COMMON_INVALID_PARAMS,
                        "Request body is too large");
            }
            return storedRequestBody;
        }
        try {
            RequestBodyStorage storage = storageFactory.create(
                    request.getInputStream(), request.getContentLengthLong(), maxBodyBytes);
            return new StoredRequestBody(storage);
        } catch (RequestBodyTooLargeException exception) {
            throw new I18nBusinessException(
                    ErrorCode.PAYLOAD_TOO_LARGE,
                    I18nMessageKeys.COMMON_INVALID_PARAMS,
                    "Request body is too large");
        } catch (RequestBodyStorageException exception) {
            throw new I18nBusinessException(
                    ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_OPERATION_FAILED);
        } catch (IOException exception) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
    }
}
