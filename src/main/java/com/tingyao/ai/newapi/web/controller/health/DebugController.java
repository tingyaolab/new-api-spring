package com.tingyao.ai.newapi.web.controller.health;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/debug")
public class DebugController {

    @GetMapping("/business-error")
    public void businessError() {
        throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Business debug error");
    }

    @GetMapping("/system-error")
    public void systemError() {
        throw new IllegalStateException("System debug error");
    }
}
