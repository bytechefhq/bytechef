/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest.config;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup;
import com.bytechef.platform.webhook.web.rest.handler.DiscordGatewayEventHandler;
import com.bytechef.platform.webhook.web.rest.handler.DiscordInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.DiscordTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCoordinator
public class DiscordInteractivityConfiguration {

    private static final String BASE_URL = "https://discord.com/api/v10";
    private static final Duration PAUSE_TIME = Duration.ofSeconds(1);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final String USER_AGENT = "DiscordBot (https://www.bytechef.io, 1.0)";
    private static final Duration WAIT_TIME = Duration.ofSeconds(60);

    @Bean
    DiscordGatewayEventHandler discordGatewayEventHandler(
        DiscordInteractivityHandler discordInteractivityHandler, DiscordTypedAnswerHandler discordTypedAnswerHandler) {

        return new DiscordGatewayEventHandler(discordInteractivityHandler, discordTypedAnswerHandler);
    }

    @Bean
    DiscordInteractivityHandler discordInteractivityHandler(
        ApplicationProperties applicationProperties, JobResumeFacade jobResumeFacade, JobService jobService,
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider) {

        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        ApplicationProperties.Webhook.Discord discord = webhook.getDiscord();

        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();

        return new DiscordInteractivityHandler(
            new ApprovalResolutionLookup(jobService, approvalTokens), jobResumeFacade, approvalTokens,
            discord.getPublicKey());
    }

    @Bean
    DiscordTypedAnswerHandler discordTypedAnswerHandler(
        ConnectionService connectionService, JobResumeFacade jobResumeFacade, JobService jobService,
        OpenQuestionService openQuestionService, ObjectProvider<ApprovalTokens> approvalTokensObjectProvider) {

        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();

        return new DiscordTypedAnswerHandler(
            connectionService, openQuestionService,
            new TypedAnswerResolver(
                new ApprovalResolutionLookup(jobService, approvalTokens), jobResumeFacade, openQuestionService),
            createRestClient(BASE_URL), WAIT_TIME, PAUSE_TIME);
    }

    static RestClient createRestClient(String baseUrl) {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();

        JdkClientHttpRequestFactory clientHttpRequestFactory = new JdkClientHttpRequestFactory(httpClient);

        clientHttpRequestFactory.setReadTimeout(TIMEOUT);

        return RestClient.builder()
            .baseUrl(baseUrl)
            .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
            .requestFactory(clientHttpRequestFactory)
            .build();
    }
}
