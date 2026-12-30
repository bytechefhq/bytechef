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
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotCardUpdater;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotClient;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCoordinator
public class MicrosoftTeamsBotInteractivityConfiguration {

    private static final Duration PAUSE_TIME = Duration.ofMillis(500);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Duration WAIT_TIME = Duration.ofSeconds(10);

    @Bean
    MicrosoftTeamsBotCardUpdater microsoftTeamsBotCardUpdater(
        MicrosoftTeamsBotClient microsoftTeamsBotClient,
        @Qualifier("webhookDeliveryExecutor") Executor webhookDeliveryExecutor) {

        return new MicrosoftTeamsBotCardUpdater(
            microsoftTeamsBotClient, Clock.systemUTC(), webhookDeliveryExecutor);
    }

    @Bean
    MicrosoftTeamsBotClient microsoftTeamsBotClient() {
        return new MicrosoftTeamsBotClient(BotFrameworkTokens.getInstance(), createRestClient());
    }

    @Bean
    MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler(
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, JobService jobService,
        MicrosoftTeamsBotCardUpdater microsoftTeamsBotCardUpdater) {

        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();

        return new MicrosoftTeamsBotInteractivityHandler(
            new ApprovalResolutionLookup(jobService, approvalTokens), approvalTokens,
            BotFrameworkTokenVerifier.getInstance(), microsoftTeamsBotCardUpdater, connectionService, jobResumeFacade);
    }

    @Bean
    MicrosoftTeamsBotTypedAnswerHandler microsoftTeamsBotTypedAnswerHandler(
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, JobService jobService,
        MicrosoftTeamsBotCardUpdater microsoftTeamsBotCardUpdater, MicrosoftTeamsBotClient microsoftTeamsBotClient,
        OpenQuestionService openQuestionService,
        @Qualifier("webhookDeliveryExecutor") Executor webhookDeliveryExecutor) {

        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();

        return new MicrosoftTeamsBotTypedAnswerHandler(
            BotFrameworkTokenVerifier.getInstance(), microsoftTeamsBotCardUpdater, connectionService,
            microsoftTeamsBotClient, openQuestionService,
            new TypedAnswerResolver(
                new ApprovalResolutionLookup(jobService, approvalTokens), jobResumeFacade, openQuestionService),
            webhookDeliveryExecutor, WAIT_TIME, PAUSE_TIME);
    }

    static RestClient createRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(Redirect.NEVER)
            .build();

        JdkClientHttpRequestFactory clientHttpRequestFactory = new JdkClientHttpRequestFactory(httpClient);

        clientHttpRequestFactory.setReadTimeout(TIMEOUT);

        return RestClient.builder()
            .requestFactory(clientHttpRequestFactory)
            .build();
    }
}
