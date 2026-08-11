package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.domain.payment.epay.EpayPaymentUrlBuilder;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.subscription.payment.epay.EpaySubscriptionService;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/** 接收无需登录的 Epay 服务端通知和浏览器返回。 */
@RestController
@RequestMapping("/api")
public class EpayCallbackController {

    private static final String SUCCESS = "success";
    private static final String FAIL = "fail";

    private final EpayTopupService epayTopupService;
    private final EpaySubscriptionService epaySubscriptionService;
    private final EpayPaymentUrlBuilder paymentUrlBuilder;
    private final ClientIpResolver clientIpResolver;

    public EpayCallbackController(EpayTopupService epayTopupService,
                                  EpaySubscriptionService epaySubscriptionService,
                                  EpayPaymentUrlBuilder paymentUrlBuilder,
                                  ClientIpResolver clientIpResolver) {
        this.epayTopupService = epayTopupService;
        this.epaySubscriptionService = epaySubscriptionService;
        this.paymentUrlBuilder = paymentUrlBuilder;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping(value = "/user/epay/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> walletNotifyGet(@RequestParam MultiValueMap<String, String> parameters,
                                                   HttpServletRequest request) {
        return walletNotify(parameters, request);
    }

    @PostMapping(value = "/user/epay/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> walletNotifyPost(@RequestParam MultiValueMap<String, String> parameters,
                                                    HttpServletRequest request) {
        return walletNotify(parameters, request);
    }

    @GetMapping(value = "/subscription/epay/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> subscriptionNotifyGet(@RequestParam MultiValueMap<String, String> parameters,
                                                         HttpServletRequest request) {
        return subscriptionNotify(parameters, request);
    }

    @PostMapping(value = "/subscription/epay/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> subscriptionNotifyPost(@RequestParam MultiValueMap<String, String> parameters,
                                                          HttpServletRequest request) {
        return subscriptionNotify(parameters, request);
    }

    @GetMapping("/subscription/epay/return")
    public ResponseEntity<Void> subscriptionReturnGet(@RequestParam MultiValueMap<String, String> parameters,
                                                       HttpServletRequest request) {
        return subscriptionReturn(parameters, request);
    }

    @PostMapping("/subscription/epay/return")
    public ResponseEntity<Void> subscriptionReturnPost(@RequestParam MultiValueMap<String, String> parameters,
                                                        HttpServletRequest request) {
        return subscriptionReturn(parameters, request);
    }

    private ResponseEntity<String> walletNotify(MultiValueMap<String, String> parameters,
                                                 HttpServletRequest request) {
        boolean completed = epayTopupService.handleNotify(
                firstValues(parameters), clientIpResolver.resolve(request));
        return text(completed ? SUCCESS : FAIL);
    }

    private ResponseEntity<String> subscriptionNotify(MultiValueMap<String, String> parameters,
                                                       HttpServletRequest request) {
        boolean completed = epaySubscriptionService.handleNotify(
                firstValues(parameters), clientIpResolver.resolve(request));
        return text(completed ? SUCCESS : FAIL);
    }

    private ResponseEntity<Void> subscriptionReturn(MultiValueMap<String, String> parameters,
                                                     HttpServletRequest request) {
        String paymentStatus = epaySubscriptionService.handleReturn(
                firstValues(parameters), clientIpResolver.resolve(request));
        String location = paymentUrlBuilder.buildSubscriptionConsoleUrl(paymentStatus);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(location).toString())
                .build();
    }

    private ResponseEntity<String> text(String content) {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(content);
    }

    private Map<String, String> firstValues(MultiValueMap<String, String> parameters) {
        Map<String, String> values = new LinkedHashMap<>();
        parameters.forEach((key, items) -> values.put(key, items == null || items.isEmpty() ? "" : items.get(0)));
        return values;
    }

}
