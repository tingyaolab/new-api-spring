package com.tingyao.ai.newapi.support.status;

import com.tingyao.ai.newapi.support.status.model.StatusTestResult;
import org.springframework.stereotype.Service;

/** 编排管理员状态测试。 */
@Service
public class StatusTestService {

    private final DatabaseStatusProbe databaseStatusProbe;
    private final HttpConnectionStats httpConnectionStats;

    public StatusTestService(DatabaseStatusProbe databaseStatusProbe,
                             HttpConnectionStats httpConnectionStats) {
        this.databaseStatusProbe = databaseStatusProbe;
        this.httpConnectionStats = httpConnectionStats;
    }

    public StatusTestResult testStatus() {
        if (!databaseStatusProbe.ping()) {
            return new StatusTestResult(false, 0L);
        }
        return new StatusTestResult(true, httpConnectionStats.getActiveConnections());
    }
}
