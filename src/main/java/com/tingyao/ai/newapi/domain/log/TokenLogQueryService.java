package com.tingyao.ai.newapi.domain.log;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.web.dto.log.TokenLogView;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TokenLogQueryService {

    private static final int MAX_RECENT_ITEMS = 1000;

    private final LogRepository logRepository;
    private final UsageLogViewConverter usageLogViewConverter;

    public TokenLogQueryService(LogRepository logRepository,
                                UsageLogViewConverter usageLogViewConverter) {
        this.logRepository = logRepository;
        this.usageLogViewConverter = usageLogViewConverter;
    }

    public List<TokenLogView> listRecentLogs(Integer tokenId) {
        ensurePersistenceAvailable();
        if (tokenId == null || tokenId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid token");
        }

        return logRepository.listRecentByTokenId(tokenId, MAX_RECENT_ITEMS)
                .stream()
                .map(usageLogViewConverter::toTokenView)
                .toList();
    }

    private void ensurePersistenceAvailable() {
        if (!logRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Log persistence is not available");
        }
    }
}
