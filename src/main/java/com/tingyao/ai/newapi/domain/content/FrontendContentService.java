package com.tingyao.ai.newapi.domain.content;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.LegalOptionKeys;
import org.springframework.stereotype.Service;

/** 读取前端公开展示所需的静态内容。 */
@Service
public class FrontendContentService {

    private static final String OPTION_HOME_PAGE_CONTENT = "HomePageContent";
    private static final String OPTION_NOTICE = "Notice";
    private static final String OPTION_ABOUT = "About";

    private final OptionService optionService;

    public FrontendContentService(OptionService optionService) {
        this.optionService = optionService;
    }

    public String getHomePageContent() {
        return readRawContent(OPTION_HOME_PAGE_CONTENT);
    }

    public String getNotice() {
        return readRawContent(OPTION_NOTICE);
    }

    /** 获取关于页原始内容。 */
    public String getAbout() {
        return readRawContent(OPTION_ABOUT);
    }

    /** 获取用户协议原始内容。 */
    public String getUserAgreement() {
        return readRawContent(LegalOptionKeys.USER_AGREEMENT);
    }

    /** 获取隐私政策原始内容。 */
    public String getPrivacyPolicy() {
        return readRawContent(LegalOptionKeys.PRIVACY_POLICY);
    }

    private String readRawContent(String optionKey) {
        // Go 原样返回配置内容，仅在配置不存在时使用空字符串。
        return optionService.getValue(optionKey).orElse("");
    }
}
