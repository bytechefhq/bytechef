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

package com.bytechef.platform.webhook.web.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class JobPrincipalTriggerResolverTest {

    private final JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = mock(JobPrincipalAccessorRegistry.class);
    private final WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 7L, "wf-uuid", "trigger_1");
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private JobPrincipalTriggerResolver triggerResolver;

    @BeforeEach
    void beforeEach() {
        triggerResolver = new JobPrincipalTriggerResolver(jobPrincipalAccessorRegistry, workflowService);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(7L, "wf-uuid")).thenReturn("wf-1");
    }

    @Test
    void testEnabledTriggerOfAnEnabledWorkflowIsEnabled() {
        mockWorkflow(true, false);

        assertThat(triggerResolver.isWorkflowEnabled(workflowExecutionId)).isTrue();
    }

    @Test
    void testDisabledTriggerOfAnEnabledWorkflowIsNotEnabled() {
        mockWorkflow(true, true);

        assertThat(triggerResolver.isWorkflowEnabled(workflowExecutionId)).isFalse();
    }

    @Test
    void testEnabledTriggerOfADisabledWorkflowIsNotEnabled() {
        mockWorkflow(false, false);

        assertThat(triggerResolver.isWorkflowEnabled(workflowExecutionId)).isFalse();
    }

    private void mockWorkflow(boolean workflowEnabled, boolean triggerDisabled) {
        Workflow workflow = HandlerTestSupport.voiceWorkflow(triggerDisabled);

        when(jobPrincipalAccessor.isWorkflowEnabled(7L, "wf-uuid")).thenReturn(workflowEnabled);
        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);
    }
}
