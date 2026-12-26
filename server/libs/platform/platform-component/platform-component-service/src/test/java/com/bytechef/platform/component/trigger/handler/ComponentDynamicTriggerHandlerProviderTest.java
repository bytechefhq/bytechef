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

package com.bytechef.platform.component.trigger.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.workflow.worker.security.JobPrincipalAuthenticationRunner;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandler;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ComponentDynamicTriggerHandlerProviderTest {

    private final JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner =
        mock(JobPrincipalAuthenticationRunner.class);

    private final TriggerDefinitionFacade triggerDefinitionFacade = mock(TriggerDefinitionFacade.class);

    private final ComponentDynamicTriggerHandlerProvider componentDynamicTriggerHandlerProvider =
        new ComponentDynamicTriggerHandlerProvider(jobPrincipalAuthenticationRunner, triggerDefinitionFacade);

    @Test
    void testGetTriggerHandler() {
        TriggerHandler triggerHandler = componentDynamicTriggerHandlerProvider.getTriggerHandler(
            "customComponent/v2/jobDone");

        assertThat(triggerHandler)
            .isInstanceOf(ComponentTriggerHandler.class)
            .extracting(
                "componentName", "componentVersion", "triggerName", "triggerDefinitionFacade",
                "jobPrincipalAuthenticationRunner")
            .containsExactly(
                "customComponent", 2, "jobDone", triggerDefinitionFacade, jobPrincipalAuthenticationRunner);
    }

    @Test
    void testGetTriggerHandlerReturnsNullWithoutTriggerName() {
        assertThat(componentDynamicTriggerHandlerProvider.getTriggerHandler("customComponent/v2")).isNull();
    }

    @Test
    void testGetTriggerHandlerRejectsMalformedType() {
        assertThatThrownBy(() -> componentDynamicTriggerHandlerProvider.getTriggerHandler("customComponent"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
