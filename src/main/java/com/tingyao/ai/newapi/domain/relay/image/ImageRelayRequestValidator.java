package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/** 校验 OpenAI 生图请求中 Go 已约束的公共字段。 */
@Service
public class ImageRelayRequestValidator {

    private static final int MAX_IMAGE_COUNT = 128;

    private final ObjectMapper objectMapper;

    public ImageRelayRequestValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ValidatedImageRelayRequest validate(StoredRequestBody storedRequestBody) {
        // 保留原始 JSON，供渠道参数覆盖在协议转换后使用。
        JsonNode rootNode = parseRootNode(storedRequestBody);
        ImageGenerationRequest request = convert(rootNode);
        validateModel(request.getModel());
        validateSize(request.getSize());
        normalizeImageCount(request);
        return new ValidatedImageRelayRequest(request, rootNode, new byte[0]);
    }

    /** 校验 JSON 图片编辑请求；gpt-image-1 的默认质量与 Go 保持一致。 */
    public ValidatedImageRelayRequest validateImageEditJson(StoredRequestBody storedRequestBody) {
        ValidatedImageRelayRequest validatedRequest = validate(storedRequestBody);
        if ("gpt-image-1".equals(validatedRequest.getRequest().getModel())
                && (validatedRequest.getRequest().getQuality() == null
                || validatedRequest.getRequest().getQuality().isBlank())) {
            validatedRequest.getRequest().setQuality("auto");
        }
        return validatedRequest;
    }

    /** 校验 multipart 图片编辑请求并提取选路、计费所需字段。 */
    public ValidatedImageRelayRequest validateImageEditMultipart(HttpServletRequest request) {
        if (!(request instanceof MultipartHttpServletRequest multipartRequest)) {
            throw invalidInput();
        }
        ensureImageProvided(multipartRequest);
        ImageGenerationRequest imageRequest = new ImageGenerationRequest();
        imageRequest.setModel(normalize(multipartRequest.getParameter("model")));
        validateModel(imageRequest.getModel());
        imageRequest.setPrompt(multipartRequest.getParameter("prompt"));
        imageRequest.setSize(multipartRequest.getParameter("size"));
        imageRequest.setQuality(multipartRequest.getParameter("quality"));
        imageRequest.setN(parseImageCount(multipartRequest.getParameter("n")));
        validateSize(imageRequest.getSize());
        normalizeImageCount(imageRequest);
        if ("gpt-image-1".equals(imageRequest.getModel())
                && (imageRequest.getQuality() == null || imageRequest.getQuality().isBlank())) {
            imageRequest.setQuality("standard");
        }
        return new ValidatedImageRelayRequest(imageRequest, buildMultipartRootNode(multipartRequest), new byte[0]);
    }

    private JsonNode parseRootNode(StoredRequestBody storedRequestBody) {
        try {
            // 图像 Relay 与 Go 一样仅接受 JSON 对象。
            JsonNode rootNode = storedRequestBody.readJson(objectMapper);
            if (rootNode == null || !rootNode.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body must be a JSON object");
            }
            return rootNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid image generation request");
        }
    }

    private ImageGenerationRequest convert(JsonNode rootNode) {
        try {
            return objectMapper.treeToValue(rootNode, ImageGenerationRequest.class);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid image generation request");
        }
    }

    private void validateModel(String model) {
        if (model == null || model.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "model is required");
        }
    }

    private void validateSize(String size) {
        // Go 显式拒绝 Unicode 乘号，避免尺寸转换产生歧义。
        if (size != null && size.contains("×")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "size must use x instead of ×");
        }
    }

    private void normalizeImageCount(ImageGenerationRequest request) {
        Integer requestedCount = request.getN();
        if (requestedCount == null || requestedCount == 0) {
            // OpenAI 与 Go 均将缺省或零数量归一为一张。
            request.setN(1);
            return;
        }
        if (requestedCount < 0 || requestedCount > MAX_IMAGE_COUNT) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "n must be an integer between 1 and 128");
        }
    }

    private Integer parseImageCount(String value) {
        String normalizedValue = normalize(value);
        if (normalizedValue == null) {
            return null;
        }
        try {
            return Integer.valueOf(normalizedValue);
        } catch (NumberFormatException exception) {
            throw invalidInput();
        }
    }

    private void ensureImageProvided(MultipartHttpServletRequest request) {
        for (String fieldName : request.getMultiFileMap().keySet()) {
            if ("image".equals(fieldName) || "image[]".equals(fieldName) || fieldName.startsWith("image[")) {
                List<MultipartFile> files = request.getMultiFileMap().get(fieldName);
                if (files != null && !files.isEmpty()) {
                    return;
                }
            }
        }
        throw invalidInput();
    }

    private JsonNode buildMultipartRootNode(MultipartHttpServletRequest request) {
        ObjectNode rootNode = objectMapper.createObjectNode();
        request.getParameterMap().forEach((name, values) -> {
            if (values == null || values.length == 0) {
                return;
            }
            if (values.length == 1) {
                rootNode.put(name, values[0]);
                return;
            }
            for (String value : values) {
                rootNode.withArray(name).add(value);
            }
        });
        return rootNode;
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
