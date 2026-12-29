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

package com.bytechef.component.workflow.cluster;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.StringProperty;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkflowCallAiAgentToolTest {

    private static final String CALLER_WORKFLOW_ID = "caller-workflow-1";

    interface TestAgentContext extends ActionContext, ActionContextAware {
    }

    @Test
    void testToolSuspendsWithPendingSubflowRequestCarryingMessageAndConversationId() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, false))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowResolver.resolveSubflow("workflow-uuid-1", "newWorkflowCall", false))
            .thenReturn(new Subflow("wf-99", "newWorkflowCall"));

        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getSuspend()).thenAnswer(invocation -> suspendRef.get());

        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(agentContext)
            .suspend(any());

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Parameters inputParameters = MockParametersFactory.create(
            Map.of(
                "agentUuid", "agent-uuid-1", "message", "Please look into this.", "conversationId", "conv-1"));

        Object result = toolFunction.apply(
            inputParameters, MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertTrue(ToolSuspension.isSuspendedToolResult((String) result, suspendRef.get()));

        ActionContext.Suspend suspend = suspendRef.get();

        assertNotNull(suspend);

        Object pending = suspend.continueParameters()
            .get(SubflowRequestConstants.PENDING_SUBFLOW);

        assertInstanceOf(PendingSubflowRequest.class, pending);

        PendingSubflowRequest pendingSubflowRequest = (PendingSubflowRequest) pending;

        assertEquals("wf-99", pendingSubflowRequest.workflowId());
        assertEquals(
            Map.of("attachments", List.of(), "message", "Please look into this.", "conversationId", "conv-1"),
            pendingSubflowRequest.inputs());
    }

    @Test
    void testToolSuspendsWithGeneratedConversationIdWhenBlank() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, false))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowResolver.resolveSubflow("workflow-uuid-1", "newWorkflowCall", false))
            .thenReturn(new Subflow("wf-99", "newWorkflowCall"));

        TestAgentContext agentContext = mockAgentContext();

        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();

        when(agentContext.getSuspend()).thenAnswer(invocation -> suspendRef.get());

        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(agentContext)
            .suspend(any());

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Parameters inputParameters = MockParametersFactory.create(
            Map.of("agentUuid", "agent-uuid-1", "message", "Please look into this."));

        toolFunction.apply(inputParameters, MockParametersFactory.create(Map.of()), (ClusterElementContext) context);

        PendingSubflowRequest pendingSubflowRequest = (PendingSubflowRequest) suspendRef.get()
            .continueParameters()
            .get(SubflowRequestConstants.PENDING_SUBFLOW);

        Map<String, ?> inputs = pendingSubflowRequest.inputs();

        assertEquals("Please look into this.", inputs.get("message"));
        assertEquals(List.of(), inputs.get("attachments"));
        assertDoesNotThrow(() -> UUID.fromString((String) inputs.get("conversationId")));
    }

    @Test
    void testToolReturnsErrorWhenSuspendAlreadyPending() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), null));

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("agentUuid", "agent-uuid-1", "message", "hi")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertEquals(WorkflowCallAiAgentTool.ERROR_ALREADY_SUSPENDED, result);
        verify(agentContext, never()).suspend(any());
    }

    @Test
    void testToolReturnsErrorWhenContextIsNotClusterElementContextAware() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        ClusterElementContext context = mock(ClusterElementContext.class);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("agentUuid", "agent-uuid-1", "message", "hi")),
            MockParametersFactory.create(Map.of()),
            context);

        assertEquals(WorkflowCallAiAgentTool.ERROR_NOT_AGENT_CONTEXT, result);
    }

    @Test
    void testToolReturnsErrorWhenAgentResolutionFails() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowAiAgentDataSource.resolveAgent("missing-agent-uuid", CALLER_WORKFLOW_ID, false))
            .thenThrow(new IllegalArgumentException("agent has no published version"));

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getSuspend()).thenReturn(null);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("agentUuid", "missing-agent-uuid", "message", "hi")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertInstanceOf(String.class, result);
        assertTrue(
            ((String) result).startsWith(WorkflowCallAiAgentTool.ERROR_AGENT_RESOLVE_FAILED_PREFIX),
            "Expected agent-resolve error prefix, got: " + result);
        assertTrue(
            ((String) result).contains("agent has no published version"),
            "Expected underlying exception message in the tool-result error, got: " + result);

        verify(agentContext, never()).suspend(any());
    }

    @Test
    void testToolReturnsErrorWhenSubflowResolutionFails() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, false))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowResolver.resolveSubflow("workflow-uuid-1", "newWorkflowCall", false))
            .thenThrow(new IllegalStateException("no callable trigger found"));

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getSuspend()).thenReturn(null);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowAiAgentDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("agentUuid", "agent-uuid-1", "message", "hi")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertInstanceOf(String.class, result);
        assertTrue(
            ((String) result).startsWith(WorkflowCallAiAgentTool.ERROR_RESOLVE_FAILED_PREFIX),
            "Expected sub-workflow resolve error prefix, got: " + result);
        assertTrue(
            ((String) result).contains("no callable trigger found"),
            "Expected underlying exception message in the tool-result error, got: " + result);

        verify(agentContext, never()).suspend(any());
    }

    @Test
    void testToolSuspendsInAPausableTestRun() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, true))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowResolver.resolveSubflow("workflow-uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("wf-draft", "newWorkflowCall"));

        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.isPausableTestRun()).thenReturn(true);
        when(agentContext.getSuspend()).thenAnswer(invocation -> suspendRef.get());

        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(agentContext)
            .suspend(any());

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(subflowAiAgentDataSource, subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(Map.of("agentUuid", "agent-uuid-1", "message", "hi")),
            MockParametersFactory.create(Map.of()), (ClusterElementContext) context);

        assertTrue(ToolSuspension.isSuspendedToolResult((String) result, suspendRef.get()));

        Map<String, ?> continueParameters = suspendRef.get()
            .continueParameters();

        PendingSubflowRequest pendingSubflowRequest = assertInstanceOf(
            PendingSubflowRequest.class, continueParameters.get(SubflowRequestConstants.PENDING_SUBFLOW));

        assertEquals("wf-draft", pendingSubflowRequest.workflowId());
        assertEquals(true, continueParameters.get(MetadataConstants.SUBFLOW_RESUME));
        verify(subflowSyncExecutor, never()).execute(any(), any(), any(), anyBoolean(), any(), any());
    }

    @Test
    void testToolRunsTheAgentWorkflowSynchronouslyInTheEditor() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, true))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowSyncExecutor.execute(
            "workflow-uuid-1", "newWorkflowCall",
            Map.of("attachments", List.of(), "message", "hi", "conversationId", "conv-1"), true, 7L, 1L))
                .thenReturn(Map.of("answer", "done"));

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getJobId()).thenReturn(7L);
        when(agentContext.getEnvironmentId()).thenReturn(1L);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(subflowAiAgentDataSource, subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(
                Map.of("agentUuid", "agent-uuid-1", "message", "hi", "conversationId", "conv-1")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertEquals(Map.of("answer", "done"), result);
        verify(subflowResolver, never()).resolveSubflow(any(), any(), anyBoolean());
    }

    @Test
    void testToolNamesTheAgentThatFailedInTheEditor() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", null, true))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowSyncExecutor.execute(any(), any(), any(), anyBoolean(), any(), any()))
            .thenThrow(new IllegalStateException("The AI agent's model 'openAi' has no connection."));

        ClusterElementContext context = mock(ClusterElementContext.class);

        when(context.isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(
            subflowAiAgentDataSource, mock(SubflowResolver.class), subflowSyncExecutor).apply(
                MockParametersFactory.create(
                    Map.of("agentUuid", "agent-uuid-1", "message", "hi", "toolName", "fact_checker")),
                MockParametersFactory.create(Map.of()), context);

        assertEquals(
            "Error: the sub-agent 'fact_checker' failed: The AI agent's model 'openAi' has no connection.", result);
    }

    @Test
    void testToolRunsTheAgentWorkflowSynchronouslyInASyncJob() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid-1", CALLER_WORKFLOW_ID, false))
            .thenReturn(new ResolvedAiAgent("workflow-uuid-1", "Support Agent", "Handles support questions."));
        when(subflowSyncExecutor.isSyncJob(42L)).thenReturn(true);
        when(subflowSyncExecutor.execute(
            eq("workflow-uuid-1"), eq("newWorkflowCall"), argThat(inputs -> "hi".equals(inputs.get("message")) &&
                inputs.get("conversationId") instanceof String conversationId && !conversationId.isBlank()),
            eq(false), eq(42L), eq(2L)))
                .thenReturn(Map.of("answer", "done"));

        TestAgentContext agentContext = mockAgentContext();

        when(agentContext.getJobId()).thenReturn(42L);
        when(agentContext.getEnvironmentId()).thenReturn(2L);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callAiAgent", null)).thenReturn(agentContext);

        Object result = getToolFunction(subflowAiAgentDataSource, subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(Map.of("agentUuid", "agent-uuid-1", "message", "hi")),
            MockParametersFactory.create(Map.of()), (ClusterElementContext) context);

        assertEquals(Map.of("answer", "done"), result);
        verify(agentContext, never()).suspend(any());
        verify(subflowResolver, never()).resolveSubflow(any(), any(), anyBoolean());
    }

    @Test
    void testAgentOptionsListOnlyTheAgentsOfTheCallerWorkflowWorkspace() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);

        when(subflowAiAgentDataSource.getCallableAgents(CALLER_WORKFLOW_ID, "sup"))
            .thenReturn(List.of(new CallableAiAgentEntry("agent-uuid-1", "Support Agent", "Helps.")));

        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.getWorkflowId()).thenReturn(CALLER_WORKFLOW_ID);

        ClusterElementDefinition.OptionsFunction<String> optionsFunction = getAgentOptionsFunction(
            subflowAiAgentDataSource);

        List<? extends Option<String>> options = optionsFunction.apply(
            MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), Map.of(), "sup",
            clusterElementContext);

        assertEquals(1, options.size());

        Option<String> option = options.getFirst();

        assertEquals("Support Agent", option.getLabel());
        assertEquals("agent-uuid-1", option.getValue());
        verify(subflowAiAgentDataSource).getCallableAgents(CALLER_WORKFLOW_ID, "sup");
    }

    @Test
    void testAgentOptionsPassNoCallerWorkflowWhenContextIsNotClusterElementContextAware() throws Exception {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);

        when(subflowAiAgentDataSource.getCallableAgents(null, null))
            .thenReturn(List.of());

        ClusterElementDefinition.OptionsFunction<String> optionsFunction = getAgentOptionsFunction(
            subflowAiAgentDataSource);

        List<? extends Option<String>> options = optionsFunction.apply(
            MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()), Map.of(), null,
            mock(ClusterElementContext.class));

        assertTrue(options.isEmpty());
        verify(subflowAiAgentDataSource).getCallableAgents(null, null);
    }

    private static TestAgentContext mockAgentContext() {
        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getWorkflowId()).thenReturn(CALLER_WORKFLOW_ID);

        return agentContext;
    }

    private static ToolFunction getToolFunction(
        SubflowAiAgentDataSource subflowAiAgentDataSource, SubflowResolver subflowResolver) {

        return getToolFunction(subflowAiAgentDataSource, subflowResolver, mock(SubflowSyncExecutor.class));
    }

    private static ToolFunction getToolFunction(
        SubflowAiAgentDataSource subflowAiAgentDataSource, SubflowResolver subflowResolver,
        SubflowSyncExecutor subflowSyncExecutor) {

        ClusterElementDefinition<ToolFunction> definition = WorkflowCallAiAgentTool.of(
            subflowAiAgentDataSource, subflowResolver, subflowSyncExecutor);

        return definition.getElement();
    }

    @SuppressWarnings("unchecked")
    private static ClusterElementDefinition.OptionsFunction<String> getAgentOptionsFunction(
        SubflowAiAgentDataSource subflowAiAgentDataSource) {

        ClusterElementDefinition<ToolFunction> definition = WorkflowCallAiAgentTool.of(
            subflowAiAgentDataSource, mock(SubflowResolver.class), mock(SubflowSyncExecutor.class));

        StringProperty agentUuidProperty = definition.getProperties()
            .stream()
            .filter(property -> WorkflowCallAiAgentTool.AGENT_UUID.equals(property.getName()))
            .map(StringProperty.class::cast)
            .findFirst()
            .orElseThrow();

        OptionsDataSource<?> optionsDataSource = agentUuidProperty.getOptionsDataSource()
            .orElseThrow();

        return (ClusterElementDefinition.OptionsFunction<String>) optionsDataSource.getOptions();
    }
}
