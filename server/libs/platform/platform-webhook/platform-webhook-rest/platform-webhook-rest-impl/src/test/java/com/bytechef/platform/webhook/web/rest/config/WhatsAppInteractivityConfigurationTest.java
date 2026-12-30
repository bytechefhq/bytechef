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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppTypedAnswerHandler;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class WhatsAppInteractivityConfigurationTest {

    @Test
    void testATypedAnswerIsTriedEveryHalfSecondForThreeSeconds() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        WhatsAppInteractivityConfiguration whatsAppInteractivityConfiguration =
            new WhatsAppInteractivityConfiguration();

        WhatsAppTypedAnswerHandler whatsAppTypedAnswerHandler =
            whatsAppInteractivityConfiguration.whatsAppTypedAnswerHandler(
                mock(ConnectionService.class), mock(JobResumeFacade.class), mock(JobService.class),
                mock(OpenQuestionService.class), beanFactory.getBeanProvider(ApprovalTokens.class));

        assertThat(whatsAppTypedAnswerHandler)
            .hasFieldOrPropertyWithValue("typedAnswerRetry.maxResendAge", Duration.ofMinutes(10))
            .hasFieldOrPropertyWithValue("typedAnswerRetry.pauseTime", Duration.ofMillis(500))
            .hasFieldOrPropertyWithValue("typedAnswerRetry.waitTime", Duration.ofSeconds(3));
    }
}
