package com.tingyao.ai.newapi.support.web;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.body.BodyStorageCacheManager;
import com.tingyao.ai.newapi.support.web.body.BodyStorageMetrics;
import com.tingyao.ai.newapi.support.web.body.BodyStorageOptions;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;

import java.time.Clock;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 为控制器测试创建默认内存请求体服务。 */
public final class BodyStorageTestSupport {

    private BodyStorageTestSupport() {
    }

    public static BodyStorageService createService() {
        return new BodyStorageService(createFactory());
    }

    public static RequestBodyStorageFactory createFactory() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(anyString())).thenReturn(Optional.empty());
        BodyStorageOptions options = new BodyStorageOptions(optionService);
        BodyStorageMetrics metrics = new BodyStorageMetrics();
        BodyStorageCacheManager cacheManager = new BodyStorageCacheManager(options, Clock.systemUTC());
        return new RequestBodyStorageFactory(options, metrics, cacheManager);
    }
}
