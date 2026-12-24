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
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCoordinator
public class SlackTypedAnswerConfiguration {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    @Bean
    SlackTypedAnswerHandler slackTypedAnswerHandler(
        ConnectionService connectionService, JobResumeFacade jobResumeFacade, JobService jobService,
        OpenQuestionService openQuestionService, ObjectProvider<ApprovalTokens> approvalTokensObjectProvider) {

        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();
        SimpleClientHttpRequestFactory clientHttpRequestFactory = new SimpleClientHttpRequestFactory();

        clientHttpRequestFactory.setConnectTimeout(TIMEOUT);
        clientHttpRequestFactory.setReadTimeout(TIMEOUT);

        RestClient restClient = RestClient.builder()
            .requestFactory(clientHttpRequestFactory)
            .build();

        return new SlackTypedAnswerHandler(
            new ApprovalResolutionLookup(jobService, approvalTokens), connectionService, jobResumeFacade,
            openQuestionService, restClient);
    }
}
