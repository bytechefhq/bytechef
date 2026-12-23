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

package com.bytechef.component.approval.cluster.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.context.ContextFactoryImpl;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.tracing.Tracer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RequestApprovalApprovalToolTest {

    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com", "abc", "https://example.com/job/resume/abc", "https://example.com/resume/abc");

    private final ActionContextAware actionContextAware = mock(ActionContextAware.class);
    private final ClusterElementContextAware clusterElementContextAware = mock(ClusterElementContextAware.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final Parameters connectionParameters = mock(Parameters.class);
    private final Parameters extensions = mock(Parameters.class);
    private final Parameters inputParameters = mock(Parameters.class);
    private final AtomicReference<Suspend> suspendReference = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        when(clusterElementContextAware.toActionContext("approval", 1, "requestApproval", null))
            .thenReturn(actionContextAware);
        when(actionContextAware.isEditorEnvironment()).thenReturn(true);
        when(actionContextAware.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContextAware)
            .suspend(any(Suspend.class));

        doReturn(Map.of("formTitle", "Refund order 42")).when(inputParameters)
            .toMap();
        when(extensions.toMap()).thenReturn(Map.of());
    }

    @Test
    void testToolReturnsSuspendedToolResultAfterInvokingPerform() throws Exception {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        MultipleConnectionsToolFunction toolFunction = getToolFunction();

        assertNotNull(toolFunction, "Cluster element must expose the tool function");

        Object result = toolFunction.apply(
            inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware);

        assertTrue(
            ToolSuspension.isSuspendedToolResult((String) result, suspendReference.get()),
            "Tool must return the suspended tool result so the agent loop can pair it with the pending tool call id.");

        verify(clusterElementContextAware, times(1)).toActionContext("approval", 1, "requestApproval", null);
    }

    @Test
    void testToolStoresItsInputParametersAsTheApprovalFormParameters() throws Exception {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        getToolFunction().apply(
            inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware);

        Suspend suspend = suspendReference.get();

        assertNotNull(suspend);
        assertEquals(
            Map.of("formTitle", "Refund order 42"),
            suspend.continueParameters()
                .get(MetadataConstants.APPROVAL_FORM_PARAMETERS));
        assertEquals(
            "https://example.com/resume/abc", suspend.continueParameters()
                .get("formUrl"));
        assertNotNull(suspend.expiresAt(), "the approval keeps the action's expiry so an unanswered request times out");
    }

    @Test
    void testToolStoresTheListBesideTheApprovalFormParameters() throws Exception {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        List<Map<String, String>> respondents = List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"));

        Parameters restrictedInputParameters = ParametersFactory.create(
            Map.of(
                "formTitle", "Refund order 42", "respondents", respondents, "respondentConnectionIds", List.of(66L),
                "respondentPlaces", List.of("SLACK"), "respondentsRestricted", false));
        Parameters slackExtensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of("approvalChannels", List.of(Map.of("name", "slack_1", "type", "slack/v1/slack")))));

        getToolFunction().apply(
            restrictedInputParameters, connectionParameters, slackExtensions,
            Map.of("slack_1", new ComponentConnection("slack", 1, 10L, Map.of(), null)), clusterElementContextAware);

        Map<String, ?> continueParameters = suspendReference.get()
            .continueParameters();

        assertEquals(respondents, continueParameters.get(MetadataConstants.RESPONDENTS));
        assertEquals(List.of(10L), continueParameters.get(MetadataConstants.RESPONDENT_CONNECTION_IDS));
        assertEquals(
            Map.of("formTitle", "Refund order 42"),
            continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS));
    }

    @Test
    void testToolFailsTheAgentWhenTheListIsEmpty() {
        assertToolFailsTheAgentBecauseNobodyIsListed(List.of());
    }

    @Test
    void testToolFailsTheAgentWhenTheListIsNull() {
        assertToolFailsTheAgentBecauseNobodyIsListed(null);
    }

    private void assertToolFailsTheAgentBecauseNobodyIsListed(@Nullable List<Map<String, String>> respondents) {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Map<String, Object> inputParameterMap = new HashMap<>();

        inputParameterMap.put("respondents", respondents);

        Parameters restrictedInputParameters = ParametersFactory.create(inputParameterMap);

        MultipleConnectionsToolFunction toolFunction = getToolFunction();

        ToolSuspensionException exception = assertThrows(
            ToolSuspensionException.class,
            () -> toolFunction.apply(
                restrictedInputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware));

        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
        assertEquals(
            "The approval request could not be sent: Who Can Answer lists nobody, so nobody could answer.",
            exception.getMessage());
        verify(actionContextAware, never()).getApprovalLinks(any());
        verify(actionContextAware, never()).suspend(any(Suspend.class));
    }

    @Test
    void testToolInEditorEnvironmentNeitherSendsTheRequestNorSuspends() throws Exception {
        when(clusterElementContextAware.isEditorEnvironment()).thenReturn(true);
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Object result = getToolFunction().apply(
            inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware);

        assertEquals(
            "Approval requests cannot be sent in this test run, so nothing was approved. Do not perform the action " +
                "that needed approval; tell the user that it needs approval, which is possible after the workflow or " +
                "agent is deployed.",
            result);
        verify(actionContextAware, never()).getApprovalLinks(any());
        verify(actionContextAware, never()).suspend(any(Suspend.class));
    }

    @Test
    void testPausableRunSuspendsWithTheInteraction() throws Exception {
        ActionContextAware agentActionContext = createAgentActionContext(true);

        Object result = callToolInEditor(agentActionContext);

        Suspend suspend = agentActionContext.getSuspend();

        assertNotNull(suspend);
        assertTrue(ToolSuspension.isSuspendedToolResult((String) result, suspend));

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters).doesNotContainKeys(
            "formUrl", MetadataConstants.APPROVAL_RESUME, MetadataConstants.JOB_RESUME_ID);

        assertThat(continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION)).isEqualTo(
            Map.of(
                "type", "approval_request", "formTitle", "Refund order 42", "expiresAt", suspend.expiresAt()
                    .toString(),
                "inputs", List.of(), "channels", List.of()));
    }

    @Test
    void testNonPausableEditorRunNeitherSendsTheRequestNorSuspends() throws Exception {
        ActionContextAware agentActionContext = createAgentActionContext(false);

        assertEquals(RequestApprovalApprovalTool.EDITOR_ENVIRONMENT_RESULT, callToolInEditor(agentActionContext));
        assertNull(agentActionContext.getSuspend());
    }

    @Test
    void testPausableRunDefersWhileASubflowBatchIsOpen() throws Exception {
        ActionContextAware agentActionContext = createAgentActionContext(true);

        Suspend subflowSuspend = new Suspend(
            Map.of(
                MetadataConstants.SUBFLOW_RESUME, true, ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
            null);

        agentActionContext.suspend(subflowSuspend);

        assertTrue(ToolSuspension.isDeferredToolResult((String) callToolInEditor(agentActionContext)));
        assertSame(subflowSuspend, agentActionContext.getSuspend());
    }

    @Test
    void testDefersWithoutPerformingWhileASubflowBatchIsOpen() throws Exception {
        when(clusterElementContextAware.isEditorEnvironment()).thenReturn(false);
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        suspendReference.set(
            new Suspend(
                Map.of(
                    MetadataConstants.SUBFLOW_RESUME, true,
                    ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
                null));

        Object result = getToolFunction().apply(
            inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware);

        assertTrue(ToolSuspension.isDeferredToolResult((String) result));
        verify(actionContextAware, never()).suspend(any(Suspend.class));
        verify(actionContextAware, never()).getApprovalLinks(any());
    }

    @Test
    void testToolThrowsToolSuspensionExceptionWithCauseWhenApprovalRequestCannotBeSent() {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(null);

        MultipleConnectionsToolFunction toolFunction = getToolFunction();

        ToolSuspensionException exception = assertThrows(
            ToolSuspensionException.class,
            () -> toolFunction.apply(
                inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware));

        Throwable cause = exception.getCause();

        assertInstanceOf(IllegalStateException.class, cause);
        assertTrue(exception.getMessage()
            .startsWith("The approval request could not be sent: "));
        assertTrue(exception.getMessage()
            .contains(cause.getMessage()));
        verify(actionContextAware, never()).suspend(any(Suspend.class));
    }

    @Test
    void testToolThrowsToolSuspensionExceptionWithCauseWhenSuspendFails() {
        when(actionContextAware.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        IllegalStateException suspendFailure = new IllegalStateException("suspend failed");

        doAnswer(invocation -> {
            throw suspendFailure;
        }).when(actionContextAware)
            .suspend(any(Suspend.class));

        MultipleConnectionsToolFunction toolFunction = getToolFunction();

        ToolSuspensionException exception = assertThrows(
            ToolSuspensionException.class,
            () -> toolFunction.apply(
                inputParameters, connectionParameters, extensions, Map.of(), clusterElementContextAware));

        assertSame(suspendFailure, exception.getCause());
        assertEquals("The approval request could not be sent: suspend failed", exception.getMessage());
    }

    @Test
    void testToolFunctionAndDefinitionMetadataIsStable() {
        ModifiableClusterElementDefinition<MultipleConnectionsToolFunction> definition =
            RequestApprovalApprovalTool.of(clusterElementDefinitionService);

        assertEquals("requestApproval", definition.getName());
        assertEquals(
            "Request Approval", definition.getTitle()
                .orElseThrow());
        assertEquals(
            "Sends an approval request and waits for a human to approve or reject.",
            definition.getDescription()
                .orElseThrow());
    }

    private Object callToolInEditor(ActionContextAware agentActionContext) throws Exception {
        ClusterElementContextAware toolContext = (ClusterElementContextAware) agentActionContext
            .toClusterElementContext("approval", 1, "requestApproval", null);

        return getToolFunction().apply(
            ParametersFactory.create(Map.of("formTitle", "Refund order 42")), ParametersFactory.create(Map.of()),
            ParametersFactory.create(Map.of()), Map.of(), toolContext);
    }

    private static ActionContextAware createAgentActionContext(boolean pausableTestRun) {
        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        ContextFactoryImpl contextFactory = new ContextFactoryImpl(
            mock(ApplicationContext.class), new ApplicationProperties(), mock(CacheManager.class),
            mock(DataStorage.class), mock(EditorLogFileStorage.class), mock(EditorTempFileStorage.class),
            mock(ApplicationEventPublisher.class), approvalTokensProvider, mock(LogFileStorage.class),
            mock(TempFileStorage.class), mock(Tracer.class), mock(TriggerLogFileStorage.class));

        return (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 200L, 10L, "workflow1", null, null, null, true, pausableTestRun,
            null);
    }

    private MultipleConnectionsToolFunction getToolFunction() {
        ModifiableClusterElementDefinition<MultipleConnectionsToolFunction> definition =
            RequestApprovalApprovalTool.of(clusterElementDefinitionService);

        return definition.getElement();
    }
}
