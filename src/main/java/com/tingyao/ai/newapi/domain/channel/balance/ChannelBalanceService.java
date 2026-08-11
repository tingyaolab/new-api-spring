package com.tingyao.ai.newapi.domain.channel.balance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelRuntimeGovernanceService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 对齐 Go channel-billing.go 的单渠道及全量余额刷新。 */
@Service
public class ChannelBalanceService {

    private static final int TYPE_AIPROXY = 10;
    private static final int TYPE_API2GPT = 12;
    private static final int TYPE_AIGC2D = 13;
    private static final int TYPE_MOONSHOT = 25;
    private static final int TYPE_SILICONFLOW = 40;
    private static final int TYPE_DEEPSEEK = 43;

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelDefaultBaseUrlResolver baseUrlResolver;
    private final ChannelBalanceRemoteClient remoteClient;
    private final ChannelRuntimeGovernanceService runtimeGovernanceService;
    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public ChannelBalanceService(ChannelRepository channelRepository,
                                 ChannelKeyCodec channelKeyCodec,
                                 ChannelDefaultBaseUrlResolver baseUrlResolver,
                                 ChannelBalanceRemoteClient remoteClient,
                                 ChannelRuntimeGovernanceService runtimeGovernanceService,
                                 OptionService optionService,
                                 ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.baseUrlResolver = baseUrlResolver;
        this.remoteClient = remoteClient;
        this.runtimeGovernanceService = runtimeGovernanceService;
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public ChannelBalanceResult refreshChannel(Integer channelId) {
        if (channelId == null) {
            return ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_UPDATE_FAILED);
        }
        return channelRepository.findById(channelId)
                .map(this::refreshChannel)
                .orElseGet(() -> ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_UPDATE_FAILED));
    }

    /** 单个渠道失败不阻断其余刷新，与 Go 全量更新循环一致。 */
    public void refreshAllChannels() {
        for (ChannelEntity channel : channelRepository.listEnabledChannels()) {
            if (isMultiKey(channel)) {
                continue;
            }
            ChannelBalanceResult result = refreshChannel(channel);
            if (result.isSuccess() && result.getBalance().signum() <= 0) {
                runtimeGovernanceService.disableForInsufficientBalance(channel);
            }
        }
    }

    private ChannelBalanceResult refreshChannel(ChannelEntity channel) {
        if (channel == null || channel.getId() == null) {
            return ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_UPDATE_FAILED);
        }
        if (isMultiKey(channel)) {
            return ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_MULTI_KEY_UNSUPPORTED);
        }
        try {
            String key = channelKeyCodec.decode(channel);
            BigDecimal balance = queryBalance(channel, key);
            channelRepository.updateBalance(channel.getId(), balance, System.currentTimeMillis() / 1000);
            return ChannelBalanceResult.success(balance);
        } catch (UnsupportedOperationException exception) {
            return ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_NOT_SUPPORTED);
        } catch (IOException | RuntimeException exception) {
            return ChannelBalanceResult.failure(I18nMessageKeys.CHANNEL_BALANCE_UPDATE_FAILED);
        }
    }

    private BigDecimal queryBalance(ChannelEntity channel, String key) throws IOException {
        int type = channel.getType() == null ? -1 : channel.getType();
        return switch (type) {
            case ChannelConstants.TYPE_OPENAI, ChannelConstants.TYPE_CUSTOM -> queryOpenAiBalance(channel, key);
            case TYPE_AIPROXY -> queryAiProxyBalance(key);
            case TYPE_API2GPT -> requiredDecimal(remoteClient.getJson("https://api.api2gpt.com/dashboard/billing/credit_grants",
                    authorization(key)), "total_remaining");
            case TYPE_AIGC2D -> requiredDecimal(remoteClient.getJson("https://api.aigc2d.com/dashboard/billing/credit_grants",
                    authorization(key)), "total_available");
            case ChannelConstants.TYPE_OPEN_ROUTER -> queryOpenRouterBalance(key);
            case TYPE_MOONSHOT -> queryMoonshotBalance(key);
            case TYPE_SILICONFLOW -> querySiliconFlowBalance(key);
            case TYPE_DEEPSEEK -> queryDeepSeekBalance(key);
            default -> throw new UnsupportedOperationException("Unsupported channel balance type");
        };
    }

    private BigDecimal queryOpenAiBalance(ChannelEntity channel, String key) throws IOException {
        String baseUrl = baseUrlResolver.resolve(channel.getBaseUrl(), channel.getType());
        if (baseUrl.isBlank()) {
            throw new IOException("Channel base URL is empty");
        }
        JsonNode subscription = remoteClient.getJson(baseUrl + "/v1/dashboard/billing/subscription", authorization(key));
        BigDecimal hardLimit = requiredDecimal(subscription, "hard_limit_usd");
        LocalDate today = LocalDate.now();
        LocalDate startDate = subscription.path("has_payment_method").asBoolean(false)
                ? today.withDayOfMonth(1) : today.minusDays(100);
        JsonNode usage = remoteClient.getJson(baseUrl + "/v1/dashboard/billing/usage?start_date=" + startDate
                + "&end_date=" + today, authorization(key));
        return hardLimit.subtract(requiredDecimal(usage, "total_usage").movePointLeft(2));
    }

    private BigDecimal queryOpenRouterBalance(String key) throws IOException {
        JsonNode response = remoteClient.getJson("https://openrouter.ai/api/v1/credits", authorization(key));
        return requiredDecimal(response, "data", "total_credits")
                .subtract(requiredDecimal(response, "data", "total_usage"));
    }

    private BigDecimal queryAiProxyBalance(String key) throws IOException {
        JsonNode response = remoteClient.getJson("https://aiproxy.io/api/report/getUserOverview", Map.of("Api-Key", key));
        if (!response.path("success").asBoolean(false)) {
            throw new IOException("AIProxy balance response is unsuccessful");
        }
        return requiredDecimal(response, "data", "totalPoints");
    }

    private BigDecimal querySiliconFlowBalance(String key) throws IOException {
        JsonNode response = remoteClient.getJson("https://api.siliconflow.cn/v1/user/info", authorization(key));
        if (response.path("code").asInt(-1) != 20000) {
            throw new IOException("SiliconFlow balance response is unsuccessful");
        }
        return requiredDecimal(response, "data", "totalBalance");
    }

    private BigDecimal queryMoonshotBalance(String key) throws IOException {
        JsonNode response = remoteClient.getJson("https://api.moonshot.cn/v1/users/me/balance", authorization(key));
        if (!response.path("status").asBoolean(false) || response.path("code").asInt(-1) != 0) {
            throw new IOException("Moonshot balance response is unsuccessful");
        }
        BigDecimal price = optionService.getValue("Price").map(this::parseDecimal).orElse(BigDecimal.valueOf(7.3));
        if (price.signum() <= 0) {
            throw new IOException("Moonshot price must be positive");
        }
        return requiredDecimal(response, "data", "available_balance").divide(price, 12, RoundingMode.HALF_UP);
    }

    private BigDecimal queryDeepSeekBalance(String key) throws IOException {
        JsonNode response = remoteClient.getJson("https://api.deepseek.com/user/balance", authorization(key));
        for (JsonNode balanceInfo : response.path("balance_infos")) {
            if ("CNY".equals(balanceInfo.path("currency").asText())) {
                return requiredDecimal(balanceInfo, "total_balance");
            }
        }
        throw new IOException("DeepSeek CNY balance is missing");
    }

    private Map<String, String> authorization(String key) {
        return Map.of("Authorization", "Bearer " + key);
    }

    private BigDecimal requiredDecimal(JsonNode node, String... path) throws IOException {
        JsonNode value = node;
        for (String field : path) {
            value = value.path(field);
        }
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            throw new IOException("Balance response field is missing");
        }
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException exception) {
            throw new IOException("Balance response field is invalid", exception);
        }
    }

    private BigDecimal parseDecimal(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return BigDecimal.valueOf(7.3);
        }
    }

    private boolean isMultiKey(ChannelEntity channel) {
        if (channel == null || channel.getChannelInfo() == null || channel.getChannelInfo().isBlank()) {
            return false;
        }
        try {
            return objectMapper.readTree(channel.getChannelInfo()).path("is_multi_key").asBoolean(false);
        } catch (IOException exception) {
            return false;
        }
    }
}
