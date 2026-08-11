package com.tingyao.ai.newapi.bootstrap.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties({
        NewApiProperties.class,
        ClickHouseLogProperties.class,
        LinuxDoOAuthProperties.class,
        NotificationProperties.class,
        RegistrationProperties.class,
        SsrfProperties.class
})
public class InfrastructureBootstrapConfig {

    private static final Logger log = LoggerFactory.getLogger(InfrastructureBootstrapConfig.class);

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    public WebClient.Builder webClientBuilder() {
        log.info("Infrastructure bootstrap prepared WebClient builder");
        return WebClient.builder();
    }

    @Bean
    public HttpClient upstreamHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }
}
