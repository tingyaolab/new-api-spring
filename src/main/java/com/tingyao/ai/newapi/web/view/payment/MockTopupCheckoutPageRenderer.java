package com.tingyao.ai.newapi.web.view.payment;

import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupCheckout;
import org.springframework.stereotype.Component;

/** 渲染不具备结算能力的本地模拟支付提示页。 */
@Component
public class MockTopupCheckoutPageRenderer {

    public String render(MockTopupCheckout checkout) {
        String tradeNo = escapeHtml(checkout.getTradeNo());
        String money = escapeHtml(checkout.getMoney().toPlainString());
        String status = escapeHtml(checkout.getStatus());
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<title>Mock payment pending</title></head><body>"
                + "<h1>Mock payment pending</h1>"
                + "<p>Order: " + tradeNo + "</p>"
                + "<p>Amount: " + money + "</p>"
                + "<p>Status: " + status + "</p>"
                + "<p>An administrator must complete this order before funds are credited.</p>"
                + "</body></html>";
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        // 订单号来自持久化数据，仍需转义以避免输出链路形成 XSS 入口。
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
