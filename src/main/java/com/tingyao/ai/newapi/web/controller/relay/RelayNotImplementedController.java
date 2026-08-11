package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/** 承接 Go 已注册但尚未实现的 OpenAI 兼容 Relay 路由。 */
@RestController
public class RelayNotImplementedController {

    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;

    public RelayNotImplementedController(OpenAiErrorResponseWriter openAiErrorResponseWriter) {
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
    }

    @PostMapping("/v1/images/variations")
    public void createImageVariation(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @RequestMapping(value = "/v1/files", method = {RequestMethod.GET, RequestMethod.POST})
    public void listOrCreateFiles(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @DeleteMapping("/v1/files/{fileId}")
    public void deleteFile(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @GetMapping("/v1/files/{fileId}")
    public void retrieveFile(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @GetMapping("/v1/files/{fileId}/content")
    public void retrieveFileContent(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @RequestMapping(value = "/v1/fine-tunes", method = {RequestMethod.GET, RequestMethod.POST})
    public void listOrCreateFineTunes(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @GetMapping("/v1/fine-tunes/{fineTuneId}")
    public void retrieveFineTune(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @PostMapping("/v1/fine-tunes/{fineTuneId}/cancel")
    public void cancelFineTune(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @GetMapping("/v1/fine-tunes/{fineTuneId}/events")
    public void listFineTuneEvents(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    @DeleteMapping("/v1/models/{model}")
    public void deleteModel(HttpServletResponse response) throws IOException {
        writeNotImplemented(response);
    }

    private void writeNotImplemented(HttpServletResponse response) throws IOException {
        openAiErrorResponseWriter.writeRelayNotImplemented(response);
    }
}
