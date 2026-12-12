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

package com.bytechef.platform.webhook.executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.trigger.dispatcher.TriggerDispatcherPreSendProcessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class WebhookWorkflowSyncExecutorTest {

    private static final long ENVIRONMENT_ID = 2L;

    @Test
    void testExecuteRunsTheTriggerInTheEnvironmentOfItsDeployment() {
        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = mock(JobPrincipalAccessorRegistry.class);
        TriggerDefinitionFacade triggerDefinitionFacade = mock(TriggerDefinitionFacade.class);
        TriggerDispatcherPreSendProcessor triggerDispatcherPreSendProcessor =
            mock(TriggerDispatcherPreSendProcessor.class);
        TriggerExecutionService triggerExecutionService = mock(TriggerExecutionService.class);
        TriggerStateFacade triggerStateFacade = mock(TriggerStateFacade.class);
        Workflow workflow = mock(Workflow.class);
        WorkflowService workflowService = mock(WorkflowService.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(any())).thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getInputMap(anyLong(), anyString())).thenReturn(Map.of());
        when(jobPrincipalAccessor.getWorkflowId(anyLong(), anyString())).thenReturn("workflow-id");
        when(triggerDispatcherPreSendProcessor.canProcess(any())).thenReturn(true);
        when(triggerDispatcherPreSendProcessor.process(any())).thenAnswer(invocation -> {
            TriggerExecution triggerExecution = invocation.getArgument(0);

            triggerExecution.putMetadata(MetadataConstants.ENVIRONMENT_ID, ENVIRONMENT_ID);

            return triggerExecution;
        });
        when(triggerExecutionService.create(any())).thenAnswer(invocation -> {
            TriggerExecution triggerExecution = invocation.getArgument(0);

            triggerExecution.setId(1L);

            return triggerExecution;
        });
        when(triggerStateFacade.fetchValue(any())).thenReturn(Optional.empty());
        when(workflow.getExtensions("triggers", WorkflowTrigger.class, List.of())).thenReturn(
            List.of(new WorkflowTrigger(Map.of("name", "trigger_1", "type", "whatsApp/v1/messageReceived"))));
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);

        TriggerOutput triggerOutput = new TriggerOutput(Map.of("text", "Hello"), null, false);

        when(
            triggerDefinitionFacade.executeTrigger(
                anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                anyBoolean())).thenReturn(triggerOutput);

        WebhookWorkflowSyncExecutor webhookWorkflowSyncExecutor = new WebhookWorkflowSyncExecutor(
            SpelEvaluator.create(), jobPrincipalAccessorRegistry, triggerDefinitionFacade, triggerExecutionService,
            List.of(triggerDispatcherPreSendProcessor), mock(TriggerFileStorage.class), triggerStateFacade,
            workflowService);

        WebhookRequest webhookRequest = new WebhookRequest(Map.of(), Map.of(), null, WebhookMethod.POST);

        assertEquals(
            triggerOutput,
            webhookWorkflowSyncExecutor.execute(
                WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger_1"), webhookRequest));

        verify(triggerDefinitionFacade).executeTrigger(
            eq("whatsApp"), eq(1), eq("messageReceived"), eq(1L), eq("workflow-uuid"), eq(1L), any(), any(), any(),
            any(), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION), eq(false));
    }
}
