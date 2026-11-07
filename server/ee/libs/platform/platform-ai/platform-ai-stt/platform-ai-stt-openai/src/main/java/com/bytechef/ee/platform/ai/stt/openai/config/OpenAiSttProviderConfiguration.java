/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.openai.config;

import com.bytechef.config.ApplicationProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
public class OpenAiSttProviderConfiguration {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

    @Bean
    RestClient openAiSttRestClient(ApplicationProperties applicationProperties) {
        ApplicationProperties.Ai.Stt.OpenAi openAi = applicationProperties.getAi()
            .getStt()
            .getOpenAi();

        return RestClient.builder()
            .baseUrl(openAi.getBaseUrl())
            .requestFactory(openAiSttRequestFactory())
            .build();
    }

    private static JdkClientHttpRequestFactory openAiSttRequestFactory() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build());

        requestFactory.setReadTimeout(READ_TIMEOUT);

        return requestFactory;
    }
}
