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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkflowCallWorkflowToolTest {

    interface TestAgentContext extends ActionContext, ActionContextAware {
    }

    @Test
    void testToolSuspendsWithPendingSubflowRequest() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", false))
            .thenReturn(new Subflow("wf-99", "newWorkflowCall"));

        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();

        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getSuspend()).thenAnswer(invocation -> suspendRef.get());

        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(agentContext)
            .suspend(any());

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowDataSource, subflowResolver);

        Parameters inputParameters = MockParametersFactory.create(
            Map.of("workflowUuid", "uuid-1", "inputs", Map.of("amount", 5)));

        Object result = toolFunction.apply(
            inputParameters, MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertTrue(ToolSuspension.isSuspendedToolResult((String) result, suspendRef.get()));

        ActionContext.Suspend suspend = suspendRef.get();

        assertNotNull(suspend);

        Object pending = suspend.continueParameters()
            .get(SubflowRequestConstants.PENDING_SUBFLOW);

        PendingSubflowRequest pendingSubflowRequest = assertInstanceOf(PendingSubflowRequest.class, pending);

        assertEquals("wf-99", pendingSubflowRequest.workflowId());
        assertEquals("newWorkflowCall", pendingSubflowRequest.inputsName());
        assertEquals(Map.of("amount", 5), pendingSubflowRequest.inputs());
        assertEquals(
            true, suspend.continueParameters()
                .get(MetadataConstants.SUBFLOW_RESUME));
    }

    @Test
    void testToolReturnsErrorWhenSuspendAlreadyPending() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), null));

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);

        ToolFunction toolFunction = getToolFunction(subflowDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-1")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertEquals(WorkflowCallWorkflowTool.ERROR_ALREADY_SUSPENDED, result);
        verify(agentContext, never()).suspend(any());
    }

    @Test
    void testToolReturnsErrorWhenContextIsNotClusterElementContextAware() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        ClusterElementContext context = mock(ClusterElementContext.class);

        ToolFunction toolFunction = getToolFunction(subflowDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-1")),
            MockParametersFactory.create(Map.of()),
            context);

        assertEquals(WorkflowCallWorkflowTool.ERROR_NOT_AGENT_CONTEXT, result);
    }

    @Test
    void testToolSuspendsInAPausableTestRun() throws Exception {
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("wf-draft", "newWorkflowCall"));

        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();

        TestAgentContext agentContext = mock(TestAgentContext.class);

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

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(mock(SubflowDataSource.class), subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-1", "inputs", Map.of("amount", 5))),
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
    void testToolRunsTheSubflowSynchronouslyInTheEditor() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of("amount", 5), true, 7L, 0L))
            .thenReturn(Map.of("total", 10));

        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getJobId()).thenReturn(7L);
        when(agentContext.getEnvironmentId()).thenReturn(0L);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(subflowDataSource, subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-1", "inputs", Map.of("amount", 5))),
            MockParametersFactory.create(Map.of()), (ClusterElementContext) context);

        assertEquals(Map.of("total", 10), result);
        verify(agentContext, never()).suspend(any());
        verify(subflowResolver, never()).resolveSubflow(any(), any(), anyBoolean());
    }

    @Test
    void testToolRunsTheSubflowSynchronouslyInASyncJob() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowSyncExecutor.isSyncJob(42L)).thenReturn(true);
        when(subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of("amount", 5), false, 42L, 2L))
            .thenReturn(Map.of("total", 10));

        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getJobId()).thenReturn(42L);
        when(agentContext.getEnvironmentId()).thenReturn(2L);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);

        Object result = getToolFunction(subflowDataSource, subflowResolver, subflowSyncExecutor).apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-1", "inputs", Map.of("amount", 5))),
            MockParametersFactory.create(Map.of()), (ClusterElementContext) context);

        assertEquals(Map.of("total", 10), result);
        verify(agentContext, never()).suspend(any());
        verify(subflowResolver, never()).resolveSubflow(any(), any(), anyBoolean());
    }

    @Test
    void testToolReturnsErrorWhenTheSynchronousSubflowFails() throws Exception {
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, null, null))
            .thenThrow(new IllegalStateException("Step 'approve' (approval/v1/requestApproval) would pause it."));

        ClusterElementContext context = mock(ClusterElementContext.class);

        when(context.isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(
            mock(SubflowDataSource.class), mock(SubflowResolver.class), subflowSyncExecutor).apply(
                MockParametersFactory.create(Map.of("workflowUuid", "uuid-1")),
                MockParametersFactory.create(Map.of()), context);

        assertEquals(
            SubflowToolSupport.ERROR_SYNC_EXECUTION_FAILED_PREFIX +
                "Step 'approve' (approval/v1/requestApproval) would pause it.",
            result);
    }

    @Test
    void testToolNamesTheExceptionWhenTheSynchronousSubflowFailsWithoutAMessage() throws Exception {
        SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

        when(subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, null, null))
            .thenThrow(new NullPointerException());

        ClusterElementContext context = mock(ClusterElementContext.class);

        when(context.isEditorEnvironment()).thenReturn(true);

        Object result = getToolFunction(
            mock(SubflowDataSource.class), mock(SubflowResolver.class), subflowSyncExecutor).apply(
                MockParametersFactory.create(Map.of("workflowUuid", "uuid-1")),
                MockParametersFactory.create(Map.of()), context);

        assertEquals(SubflowToolSupport.ERROR_SYNC_EXECUTION_FAILED_PREFIX + "NullPointerException", result);
    }

    @Test
    void testToolReturnsErrorWhenResolutionFails() throws Exception {
        SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);
        SubflowResolver subflowResolver = mock(SubflowResolver.class);

        when(subflowResolver.resolveSubflow("uuid-missing", "newWorkflowCall", false))
            .thenThrow(new IllegalStateException("workflow not found"));

        TestAgentContext agentContext = mock(TestAgentContext.class);

        when(agentContext.getSuspend()).thenReturn(null);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class,
            withSettings().extraInterfaces(ClusterElementContext.class));

        when(context.toActionContext("workflow", 1, "callWorkflow", null)).thenReturn(agentContext);
        when(((ClusterElementContext) context).isEditorEnvironment()).thenReturn(false);

        ToolFunction toolFunction = getToolFunction(subflowDataSource, subflowResolver);

        Object result = toolFunction.apply(
            MockParametersFactory.create(Map.of("workflowUuid", "uuid-missing")),
            MockParametersFactory.create(Map.of()),
            (ClusterElementContext) context);

        assertInstanceOf(String.class, result);
        assertTrue(
            ((String) result).startsWith(WorkflowCallWorkflowTool.ERROR_RESOLVE_FAILED_PREFIX),
            "Expected resolution-failure error prefix, got: " + result);
        assertTrue(
            ((String) result).contains("workflow not found"),
            "Expected underlying exception message in the tool-result error, got: " + result);

        verify(agentContext, never()).suspend(any());
    }

    @Test
    void testSecondCallInARoundAppendsToTheBatch() throws Exception {
        Fixture fixture = new Fixture(10);

        Object first = fixture.call("a");
        Object second = fixture.call("b");

        List<?> pending = fixture.pendingSubflows();

        assertEquals(2, pending.size());
        assertNotEquals(first, second);

        PendingSubflowRequest firstRequest = (PendingSubflowRequest) pending.get(0);
        PendingSubflowRequest secondRequest = (PendingSubflowRequest) pending.get(1);

        assertEquals(first, firstRequest.requestId());
        assertEquals(second, secondRequest.requestId());
        assertEquals(List.of(first, second), fixture.markers());
        assertTrue(ToolSuspension.isSubflowBatch(fixture.suspendRef.get()));
    }

    @Test
    void testSameToolTwiceWithIdenticalInputsRegistersTwoRequests() throws Exception {
        Fixture fixture = new Fixture(10);

        fixture.call("a");
        fixture.call("a");

        assertEquals(2, fixture.pendingSubflows()
            .size());
        assertEquals(2, fixture.markers()
            .size());
    }

    @Test
    void testCallOverTheCapReturnsAnErrorAndRegistersNothing() throws Exception {
        Fixture fixture = new Fixture(10);

        for (int i = 0; i < 10; i++) {
            fixture.call("w" + i);
        }

        Object result = fixture.call("w10");

        assertEquals(
            "Error: at most 10 sub-workflow calls can run in parallel in one turn; call the rest after these " +
                "finish.",
            result);
        assertEquals(10, fixture.pendingSubflows()
            .size());
        assertEquals(10, fixture.markers()
            .size());
    }

    @Test
    void testCapOfOneRejectsTheSecondCallAsToday() throws Exception {
        Fixture fixture = new Fixture(1);

        fixture.call("a");

        Object result = fixture.call("b");

        assertEquals(WorkflowCallWorkflowTool.ERROR_ALREADY_SUSPENDED, result);
        assertEquals(1, fixture.pendingSubflows()
            .size());
    }

    @Test
    void testCapOfOneDoesNotOpenABatchOtherCallsMayJoin() throws Exception {
        Fixture fixture = new Fixture(1);

        Object marker = fixture.call("a");

        ActionContext.Suspend suspend = fixture.suspendRef.get();

        assertFalse(ToolSuspension.isSubflowBatch(suspend));
        assertEquals(List.of(marker), ToolSuspension.getSuspendedToolResults(suspend));
    }

    @Test
    void testBatchOfOneAlsoWritesTheLegacyKeys() throws Exception {
        Fixture fixture = new Fixture(10);

        Object marker = fixture.call("a");

        Map<String, ?> continueParameters = fixture.suspendRef.get()
            .continueParameters();

        assertEquals(marker, continueParameters.get(ToolSuspension.SUSPENDED_TOOL_RESULT));
        assertInstanceOf(PendingSubflowRequest.class, continueParameters.get(SubflowRequestConstants.PENDING_SUBFLOW));
    }

    @Test
    void testSecondEntryRemovesTheLegacyKeys() throws Exception {
        Fixture fixture = new Fixture(10);

        fixture.call("a");
        fixture.call("b");

        Map<String, ?> continueParameters = fixture.suspendRef.get()
            .continueParameters();

        assertFalse(continueParameters.containsKey(ToolSuspension.SUSPENDED_TOOL_RESULT));
        assertFalse(continueParameters.containsKey(SubflowRequestConstants.PENDING_SUBFLOW));
    }

    @Test
    void testCallIsRejectedWhenAHumanSuspensionIsPending() throws Exception {
        Fixture fixture = new Fixture(10);

        fixture.suspendRef.set(new ActionContext.Suspend(Map.of(ToolSuspension.SUSPENDED_TOOL_RESULT, "human"), null));

        Object result = fixture.call("a");

        assertEquals(WorkflowCallWorkflowTool.ERROR_ALREADY_SUSPENDED, result);
        assertNull(fixture.suspendRef.get()
            .continueParameters()
            .get(SubflowRequestConstants.PENDING_SUBFLOWS));
    }

    private static final class Fixture {

        private final AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();
        private final ToolFunction toolFunction;
        private final ClusterElementContext context;

        private Fixture(int cap) throws Exception {
            SubflowResolver subflowResolver = mock(SubflowResolver.class);

            when(subflowResolver.resolveSubflow(any(), any(), anyBoolean()))
                .thenAnswer(invocation -> new Subflow("wf-" + invocation.getArgument(0), "newWorkflowCall"));

            SubflowSyncExecutor subflowSyncExecutor = mock(SubflowSyncExecutor.class);

            when(subflowSyncExecutor.getMaxParallelAgentSubflows()).thenReturn(cap);

            TestAgentContext agentContext = mock(TestAgentContext.class);

            when(agentContext.getSuspend()).thenAnswer(invocation -> suspendRef.get());

            doAnswer(invocation -> {
                suspendRef.set(invocation.getArgument(0));

                return null;
            }).when(agentContext)
                .suspend(any());

            ClusterElementContextAware clusterElementContextAware = mock(
                ClusterElementContextAware.class, withSettings().extraInterfaces(ClusterElementContext.class));

            when(clusterElementContextAware.toActionContext("workflow", 1, "callWorkflow", null))
                .thenReturn(agentContext);

            context = (ClusterElementContext) clusterElementContextAware;
            toolFunction = getToolFunction(mock(SubflowDataSource.class), subflowResolver, subflowSyncExecutor);
        }

        private Object call(String workflowUuid) throws Exception {
            return toolFunction.apply(
                MockParametersFactory.create(Map.of("workflowUuid", workflowUuid, "inputs", Map.of("amount", 5))),
                MockParametersFactory.create(Map.of()), context);
        }

        private List<?> pendingSubflows() {
            return (List<?>) suspendRef.get()
                .continueParameters()
                .get(SubflowRequestConstants.PENDING_SUBFLOWS);
        }

        private List<?> markers() {
            return (List<?>) suspendRef.get()
                .continueParameters()
                .get(ToolSuspension.SUSPENDED_TOOL_RESULTS);
        }
    }

    private static ToolFunction getToolFunction(
        SubflowDataSource subflowDataSource, SubflowResolver subflowResolver) {

        return getToolFunction(subflowDataSource, subflowResolver, mock(SubflowSyncExecutor.class));
    }

    private static ToolFunction getToolFunction(
        SubflowDataSource subflowDataSource, SubflowResolver subflowResolver,
        SubflowSyncExecutor subflowSyncExecutor) {

        ClusterElementDefinition<ToolFunction> definition = WorkflowCallWorkflowTool.of(
            subflowDataSource, subflowResolver, subflowSyncExecutor);

        return definition.getElement();
    }
}
