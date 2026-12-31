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

package com.bytechef.component.ai.llm.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementToolCallbacksTest {

    private static final String DISABLED_MESSAGE =
        "Component 'mcpClient' is disabled by an administrator and cannot be executed.";

    private final AiAgentToolFacade aiAgentToolFacade = mock(AiAgentToolFacade.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ClusterElementToolCallbacks clusterElementToolCallbacks =
        new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService, List.of());

    @Test
    void testProviderFunctionElementReturnsTheProvidersCallbacks() {
        ToolCallback providerToolCallback = mock(ToolCallback.class);

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/grepTool", "grepTool_1"), Map.of(), mock(ActionContext.class));

        assertDelegatesTo(toolCallbacks, providerToolCallback);

        verifyNoInteractions(aiAgentToolFacade);
    }

    @Test
    void testMultipleConnectionsProviderFunctionElementReturnsTheProvidersCallbacks() {
        ToolCallback providerToolCallback = mock(ToolCallback.class);

        MultipleConnectionsToolCallbackProviderFunction providerFunction =
            (
                inputParameters, connectionParameters, extensions, componentConnections,
                context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(providerFunction);

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/taskTool", "taskTool_1"), Map.of(), mock(ActionContext.class));

        assertDelegatesTo(toolCallbacks, providerToolCallback);

        verifyNoInteractions(aiAgentToolFacade);
    }

    @Test
    void testToolThatNeedsTheCallerIsRefusedWithoutOne() {
        ToolCallback providerToolCallback = mock(ToolCallback.class);

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);
        when(providerToolCallback.call("{}", null)).thenReturn("rows");
        when(aiAgentToolFacade.isCallerKnown(any(ClusterElement.class), any(ActionContext.class)))
            .thenReturn(false, true);

        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(WorkflowExtConstants.CALLER_REQUIRED, true), null, "aiAgentUtils/v1/grepTool",
            Map.of(), "grepTool_1");

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement, Map.of(), mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThat(toolCallback.call("{}", null)).isEqualTo(CallerRequiredToolCallback.CALLER_REQUIRED_MESSAGE);

        verify(providerToolCallback, never()).call("{}", null);

        assertThat(toolCallback.call("{}", null)).isEqualTo("rows");
    }

    @Test
    void testToolWithTheUnresolvedCallerIsRefusedWithoutTheMark() {
        ToolCallback providerToolCallback = mock(ToolCallback.class);

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);

        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(), null, "aiAgentUtils/v1/grepTool", Map.of("owner", "${__caller.login}"),
            "grepTool_1");

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement, Map.of(), mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThat(toolCallback.call("{}", null)).isEqualTo(CallerRequiredToolCallback.CALLER_REQUIRED_MESSAGE);

        verify(providerToolCallback, never()).call("{}", null);
    }

    @Test
    void testPlainFunctionElementDelegatesToTheFacade() {
        ToolCallback facadeToolCallback = mock(ToolCallback.class);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());
        when(
            aiAgentToolFacade.getFunctionToolCallback(
                any(ClusterElement.class), any(ComponentConnection.class), any(ActionContext.class)))
                    .thenReturn(facadeToolCallback);

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/createAiSkill", "createAiSkill_1"),
            Map.of("createAiSkill_1", mock(ComponentConnection.class)), mock(ActionContext.class));

        assertDelegatesTo(toolCallbacks, facadeToolCallback);
    }

    @Test
    void testInitializationFailureNamesTheClusterElement() {
        ToolCallbackProviderFunction toolCallbackProviderFunction = (
            inputParameters, connectionParameters,
            context) -> {
            throw new IllegalArgumentException("boom");
        };

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);

        ActionContext actionContext = mock(ActionContext.class);

        assertThatThrownBy(() -> clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/grepTool", "grepTool_1"), Map.of(), actionContext))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("grepTool", "aiAgentUtils", "boom");
    }

    @Test
    void testCloseableProviderIsClosedOnceItsToolDefinitionsAreRead() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContext.class));

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("search");
        assertThat(closeableToolCallbackProvider.openCount).hasValue(1);
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(1);
    }

    @Test
    void testCloseableProviderCallbackOpensAndClosesAFreshProviderPerCall() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThat(toolCallback.call("{\"query\":\"a\"}")).isEqualTo("search result for {\"query\":\"a\"}");
        assertThat(toolCallback.call("{\"query\":\"b\"}", new ToolContext(Map.of())))
            .isEqualTo("search result for {\"query\":\"b\"}");
        assertThat(closeableToolCallbackProvider.openCount).hasValue(3);
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(3);
    }

    @Test
    void testCloseableProviderIsClosedWhenTheCallFails() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThatThrownBy(() -> toolCallback.call("fail"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("remote failure");
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(2);
    }

    @Test
    void testCloseableProviderCallFailsWhenTheToolIsNoLongerOffered() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContext.class));

        closeableToolCallbackProvider.toolNames = List.of("fetch");

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("search");
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(2);
    }

    @Test
    void testCloseableProviderCallFailsWhenReopeningFails() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContext.class));

        closeableToolCallbackProvider.openFailure = new IllegalStateException("unreachable");

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasRootCauseMessage("unreachable");
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(1);
    }

    @Test
    void testCloseableMultipleConnectionsProviderIsClosedOnceItsToolDefinitionsAreRead() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        MultipleConnectionsToolCallbackProviderFunction providerFunction =
            (
                inputParameters, connectionParameters, extensions, componentConnections,
                context) -> closeableToolCallbackProvider.open();

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(providerFunction);

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/taskTool", "taskTool_1"), Map.of(), mock(ActionContext.class));

        assertThat(toolCallbacks.getFirst()
            .call("{}")).isEqualTo("search result for {}");
        assertThat(closeableToolCallbackProvider.openCount).hasValue(2);
        assertThat(closeableToolCallbackProvider.closeCount).hasValue(2);
    }

    @Test
    void testBuildWithholdsAskFirstTools() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            mockMarkedToolCallbacks();

            assertThat(
                currentToolCallbacks.build(
                    clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class)))
                        .extracting(ClusterElementToolCallbacksTest::getToolName)
                        .containsExactly("allowed", "unmarked");
        }
    }

    @Test
    void testBuildNonSuspendingWithholdsAskFirstTools() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            mockMarkedToolCallbacks();

            assertThat(
                currentToolCallbacks.buildNonSuspending(
                    clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class)))
                        .extracting(ClusterElementToolCallbacksTest::getToolName)
                        .containsExactly("allowed", "unmarked");
        }
    }

    @Test
    void testBuildNonSuspendingKeepsAPausableTestRunFromPausing() {
        ActionContextAware actionContext = mock(ActionContextAware.class);
        ActionContextAware nonPausingActionContext = mock(ActionContextAware.class);

        when(actionContext.isPausableTestRun()).thenReturn(true);
        when(actionContext.withoutTestRunPause()).thenReturn(nonPausingActionContext);
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());
        when(
            aiAgentToolFacade.getFunctionToolCallback(
                any(ClusterElement.class), any(ComponentConnection.class), any(ActionContext.class)))
                    .thenReturn(mock(ToolCallback.class));

        ClusterElement clusterElement = clusterElement("workflow/v1/callWorkflow", "callWorkflow_1");
        ComponentConnection componentConnection = mock(ComponentConnection.class);

        clusterElementToolCallbacks.buildNonSuspending(
            clusterElement, Map.of("callWorkflow_1", componentConnection), actionContext);

        verify(aiAgentToolFacade).getFunctionToolCallback(
            clusterElement, componentConnection, nonPausingActionContext);
    }

    @Test
    void testBuildForApprovalGateKeepsAskFirstTools() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            mockMarkedToolCallbacks();

            assertThat(
                currentToolCallbacks.buildForApprovalGate(
                    clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class)))
                        .extracting(ClusterElementToolCallbacksTest::getToolName)
                        .containsExactly("allowed", "asked", "unmarked");
        }
    }

    @Test
    void testMarkSurvivesSessionPerCallAndRuleEnforcement() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ASK, false);

        mockProvider(closeableToolCallbackProvider);

        ClusterElementToolCallbacks enforcedToolCallbacks = createWithAndWithoutEnforcers().getLast();

        ToolCallback toolCallback = enforcedToolCallbacks
            .buildForApprovalGate(
                clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class))
            .getFirst();

        assertThat(toolCallback).isInstanceOf(RuleEnforcingToolCallback.class);
        assertThat(McpToolMetadata.getPermission(toolCallback.getToolMetadata())).isEqualTo(McpToolPermission.ASK);
    }

    @Test
    void testCallFailsWhenThePermissionBecameStricter() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ALLOW, false);

        mockProvider(closeableToolCallbackProvider);

        ToolCallback toolCallback = clusterElementToolCallbacks
            .build(clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class))
            .getFirst();

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ASK, false);

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("search");
        assertThat(closeableToolCallbackProvider.callCount).hasValue(0);
    }

    @Test
    void testCallFailsWhenAnAskFirstToolIsBlockedLater() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ASK, false);

        mockProvider(closeableToolCallbackProvider);

        ToolCallback toolCallback = clusterElementToolCallbacks
            .buildForApprovalGate(
                clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class))
            .getFirst();

        closeableToolCallbackProvider.toolNames = List.of();

        assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(ToolExecutionException.class);
        assertThat(closeableToolCallbackProvider.callCount).hasValue(0);
    }

    @Test
    void testCallRunsWhenThePermissionBecameLooser() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ASK, false);

        mockProvider(closeableToolCallbackProvider);

        ToolCallback toolCallback = clusterElementToolCallbacks
            .buildForApprovalGate(
                clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class))
            .getFirst();

        closeableToolCallbackProvider.toolMetadata = new McpToolMetadata(McpToolPermission.ALLOW, false);

        assertThat(toolCallback.call("{}")).isEqualTo("search result for {}");
    }

    @Test
    void testAProviderToolDoesNotRunOnAnInterruptedThread() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

            mockProvider(closeableToolCallbackProvider);

            ToolCallback toolCallback = currentToolCallbacks
                .buildNonSuspending(
                    clusterElement("mcpClient/v1/mcpTools", "mcpTools_1"), Map.of(), mock(ActionContextAware.class))
                .getFirst();

            Thread thread = Thread.currentThread();

            thread.interrupt();

            try {
                assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(CancellationException.class);
            } finally {
                assertThat(Thread.interrupted()).isTrue();
            }

            assertThat(closeableToolCallbackProvider.callCount).hasValue(0);
        }
    }

    @Test
    void testAnInterruptedToolEndsTheCallAndKeepsTheInterrupt() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            IllegalStateException toolException = new IllegalStateException(
                "Unable to execute HTTP request", new InterruptedException());

            ToolCallback toolCallback = buildFacadeTool(currentToolCallbacks, toolInput -> {
                throw toolException;
            });

            try {
                assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(CancellationException.class)
                    .hasCause(toolException);
            } finally {
                assertThat(Thread.interrupted()).isTrue();
            }
        }
    }

    @Test
    void testAToolThatReturnsAfterAnInterruptEndsTheCall() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            ToolCallback toolCallback = buildFacadeTool(currentToolCallbacks, toolInput -> {
                Thread thread = Thread.currentThread();

                thread.interrupt();

                return "cut short";
            });

            try {
                assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(CancellationException.class)
                    .hasMessageContaining("tool finished");
            } finally {
                assertThat(Thread.interrupted()).isTrue();
            }
        }
    }

    @Test
    void testAFailedToolDoesNotInterruptTheThread() {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            ToolCallback toolCallback = buildFacadeTool(currentToolCallbacks, toolInput -> {
                throw new IllegalStateException("Unable to execute HTTP request", new IOException());
            });

            assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(IllegalStateException.class);
            assertThat(Thread.interrupted()).isFalse();
        }
    }

    @Test
    void testAToolOfAStoppedAgentDoesNotRun() throws Exception {
        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            AtomicInteger callCount = new AtomicInteger();
            AtomicReference<AgentStopSignal> agentStopSignalReference = new AtomicReference<>();

            ToolCallback toolCallback = AgentStopSignal.callAgentTurn(() -> {
                agentStopSignalReference.set(AgentStopSignal.fetchCurrent());

                return buildFacadeTool(currentToolCallbacks, toolInput -> "result" + callCount.incrementAndGet());
            });

            assertThat(toolCallback.call("{}")).isEqualTo("result1");

            AgentStopSignal agentStopSignal = agentStopSignalReference.get();

            agentStopSignal.stop();

            try {
                assertThatThrownBy(() -> toolCallback.call("{}")).isInstanceOf(CancellationException.class);
            } finally {
                assertThat(Thread.interrupted()).isTrue();
            }

            assertThat(callCount).hasValue(1);
        }
    }

    private List<ClusterElementToolCallbacks> createWithAndWithoutEnforcers() {
        return List.of(
            clusterElementToolCallbacks,
            new ClusterElementToolCallbacks(
                aiAgentToolFacade, clusterElementDefinitionService, List.of(mock(ComponentRuleEnforcer.class))));
    }

    private void mockMarkedToolCallbacks() {
        ToolCallbackProvider toolCallbackProvider = ToolCallbackProvider.from(
            CloseableToolCallbackProvider.remoteToolCallback(
                "allowed", new McpToolMetadata(McpToolPermission.ALLOW, false), new AtomicInteger()),
            CloseableToolCallbackProvider.remoteToolCallback(
                "asked", new McpToolMetadata(McpToolPermission.ASK, false), new AtomicInteger()),
            CloseableToolCallbackProvider.remoteToolCallback(
                "unmarked", ToolMetadata.builder()
                    .build(),
                new AtomicInteger()));

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> toolCallbackProvider;

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);
    }

    private void mockProvider(CloseableToolCallbackProvider closeableToolCallbackProvider) {
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());
    }

    private static String getToolName(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }

    @Test
    void testAToolProviderOfADisabledComponentIsNotOpenedAndItsPlaceholderIsRefused() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(closeableToolCallbackProvider.toolCallbackProviderFunction());

        disableMcpTools();

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpClient_1"), Map.of(), mock(ActionContext.class));

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("mcpClient_1");
        assertThat(toolDefinition.description()).isEqualTo(DISABLED_MESSAGE);

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage(DISABLED_MESSAGE);
        assertThat(closeableToolCallbackProvider.openCount).hasValue(0);
    }

    @Test
    void testAProviderWhoseCheckFailsIsNotOpenedAndItsPlaceholderIsRefused() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider("search");

        mockProvider(closeableToolCallbackProvider);

        doThrow(new IllegalStateException("ERROR: relation component_policy does not exist"))
            .when(clusterElementDefinitionService)
            .checkToolEnabled("mcpClient", 1, "mcpTools");

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpClient_1"), Map.of(), mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("could not check")
            .hasMessageNotContaining("component_policy");
        assertThat(closeableToolCallbackProvider.openCount).hasValue(0);
    }

    @Test
    void testEveryToolOfAProviderDisabledDuringTheRunIsRefusedAndCheckedOncePerCall() {
        CloseableToolCallbackProvider closeableToolCallbackProvider = new CloseableToolCallbackProvider(
            "search", "fetch");

        mockProvider(closeableToolCallbackProvider);

        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        ClusterElementToolCallbacks enforcedToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        List<ToolCallback> toolCallbacks = enforcedToolCallbacks.build(
            clusterElement("mcpClient/v1/mcpTools", "mcpClient_1"), Map.of(), mock(ActionContextAware.class));

        assertThat(toolCallbacks)
            .extracting(ClusterElementToolCallbacksTest::getToolName)
            .containsExactly("search", "fetch");

        clearInvocations(clusterElementDefinitionService);

        for (ToolCallback toolCallback : toolCallbacks) {
            assertThat(toolCallback.call("{}")).isEqualTo(getToolName(toolCallback) + " result for {}");
        }

        verify(clusterElementDefinitionService, times(2)).checkToolEnabled("mcpClient", 1, "mcpTools");

        int openCount = closeableToolCallbackProvider.openCount.get();

        disableMcpTools();

        for (ToolCallback toolCallback : toolCallbacks) {
            assertThatThrownBy(() -> toolCallback.call("{}"))
                .isInstanceOf(ToolExecutionException.class)
                .hasMessage(DISABLED_MESSAGE);
        }

        assertThat(closeableToolCallbackProvider.callCount).hasValue(2);
        assertThat(closeableToolCallbackProvider.openCount).hasValue(openCount);
    }

    @Test
    void testTheMissingToolOfADisabledProviderIsRefusedUnderItsOwnName() {
        disableMcpTools();

        Optional<ToolCallback> toolCallbackOptional = clusterElementToolCallbacks.fetchDisabledToolCallback(
            List.of(clusterElement("mcpClient/v1/mcpTools", "mcpClient_1")), "mcpClient_1", "search");

        assertThat(toolCallbackOptional).hasValueSatisfying(toolCallback -> {
            assertThat(getToolName(toolCallback)).isEqualTo("search");
            assertThatThrownBy(() -> toolCallback.call("{}")).hasMessage(DISABLED_MESSAGE);
        });
    }

    @Test
    void testTheMissingToolOfAProviderDisabledInsideAGateIsRefused() {
        disableMcpTools();

        ClusterElement gateClusterElement = new ClusterElement(
            null, null,
            Map.of(
                "clusterElements",
                Map.of("tools", List.of(Map.of("name", "mcpClient_1", "type", "mcpClient/v1/mcpTools")))),
            null, "aiAgentUtils/v1/approvalToolGate", Map.of(), "approvalToolGate_1");

        Optional<ToolCallback> toolCallbackOptional = clusterElementToolCallbacks.fetchDisabledToolCallback(
            List.of(gateClusterElement), "mcpClient_1", "search");

        assertThat(toolCallbackOptional).hasValueSatisfying(
            toolCallback -> assertThatThrownBy(() -> toolCallback.call("{}")).hasMessage(DISABLED_MESSAGE));
    }

    @Test
    void testAMissingToolOfAnEnabledOrRemovedElementIsNotReplaced() {
        List<ClusterElement> clusterElements = List.of(clusterElement("mcpClient/v1/mcpTools", "mcpClient_1"));

        assertThat(clusterElementToolCallbacks.fetchDisabledToolCallback(clusterElements, "mcpClient_1", "search"))
            .isEmpty();

        disableMcpTools();

        assertThat(clusterElementToolCallbacks.fetchDisabledToolCallback(clusterElements, "removed_1", "search"))
            .isEmpty();
    }

    @Test
    void testEnforcedElementWrapsEachCallbackAndCarriesTheResolvedConnectionId() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        ToolCallback facadeToolCallback = mock(ToolCallback.class);

        when(facadeToolCallback.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name("CREATE_AI_SKILL")
                .description("Create an AI skill")
                .inputSchema("{}")
                .build());

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());

        ComponentConnection componentConnection = new ComponentConnection("aiAgentUtils", 1, 42L, Map.of(), null);

        when(
            aiAgentToolFacade.getFunctionToolCallback(
                any(ClusterElement.class), any(ComponentConnection.class), any(ActionContext.class)))
                    .thenReturn(facadeToolCallback);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        ActionContext actionContext =
            mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        List<ToolCallback> toolCallbacks = enforcedClusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/createAiSkill", "createAiSkill_1"),
            Map.of("createAiSkill_1", componentConnection), actionContext);

        assertThat(toolCallbacks).hasSize(1);
        assertThat(toolCallbacks.getFirst()).isInstanceOf(RuleEnforcingToolCallback.class);

        toolCallbacks.getFirst()
            .call("{}", null);

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        ToolCall toolCall = toolCallCaptor.getValue();

        assertThat(toolCall.connectionId()).isEqualTo(42L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRulesSeeTheConfiguredAndRenamedParametersTheToolExecutesWith() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        AiAgentToolFacade realAiAgentToolFacade = new AiAgentToolFacade(
            clusterElementDefinitionService, mock(Evaluator.class), mock(JobService.class));
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            realAiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("slack");
        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(), null, "slack/v1/sendMessage",
            Map.of(
                "channel", "C-RESTRICTED",
                "text", new FromAiResult("message", "STRING", "The message", null, null, true),
                "username", new FromAiResult("sender", "STRING", "The sender", "bot", null, false)),
            "slack_1");

        ActionContext actionContext =
            mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        List<ToolCallback> toolCallbacks = enforcedClusterElementToolCallbacks.build(
            clusterElement, Map.of(), actionContext);

        toolCallbacks.getFirst()
            .call("{\"message\": \"hello\"}", null);

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        ToolCall toolCall = toolCallCaptor.getValue();

        assertThat((Map<String, Object>) toolCall.inputParameters())
            .containsEntry("channel", "C-RESTRICTED")
            .containsEntry("text", "hello")
            .containsEntry("username", "bot");

        ArgumentCaptor<Map<String, ?>> executedParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeTool(
            eq("slack"), eq(1), eq("sendMessage"), executedParametersCaptor.capture(), any(),
            any(ActionContextAware.class));

        assertThat(toolCall.inputParameters()).isEqualTo(executedParametersCaptor.getValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRulesDoNotSeeAScriptThatTheModelSendsToAScriptTool() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        AiAgentToolFacade realAiAgentToolFacade = new AiAgentToolFacade(
            clusterElementDefinitionService, mock(Evaluator.class), mock(JobService.class));
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            realAiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("script");
        when(clusterElementDefinition.getName()).thenReturn("javaScript");
        when(clusterElementDefinitionService.getClusterElementDefinition("script", 1, "javaScript"))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(mock(MultipleConnectionsToolFunction.class));
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        ActionContext actionContext =
            mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        List<ToolCallback> toolCallbacks = enforcedClusterElementToolCallbacks.build(
            clusterElement("script/v1/javaScript", "script_1"), Map.of(), actionContext);

        toolCallbacks.getFirst()
            .call("{\"input\": \"hello\", \"script\": \"return 2\"}", null);

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        ToolCall toolCall = toolCallCaptor.getValue();

        ArgumentCaptor<Map<String, ?>> executedParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeTool(
            eq("script"), eq(1), eq("javaScript"), executedParametersCaptor.capture(), any(), any(),
            any(ActionContextAware.class));

        assertThat(toolCall.inputParameters())
            .isEqualTo(executedParametersCaptor.getValue())
            .isEqualTo(Map.of("input", "hello"));
    }

    @Test
    void testAProviderCallbackRuleSeesTheModelArgumentsWithoutFacadeResolution() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        ToolCallback providerToolCallback = mock(ToolCallback.class);

        when(providerToolCallback.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name("GREP")
                .description("Grep")
                .inputSchema("{}")
                .build());

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        List<ToolCallback> toolCallbacks = enforcedClusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/grepTool", "grepTool_1"), Map.of(),
            mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class)));

        toolCallbacks.getFirst()
            .call("{\"pattern\": \"TODO\"}", null);

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        ToolCall toolCall = toolCallCaptor.getValue();

        assertThat(toolCall.inputParameters()).isEqualTo(Map.of("pattern", "TODO"));

        verifyNoInteractions(aiAgentToolFacade);
    }

    @Test
    void testAnAlreadyGovernedCallbackIsNotWrappedASecondTime() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        RuleEnforcingToolCallback ruleEnforcingToolCallback = new RuleEnforcingToolCallback(
            mock(ToolCallback.class), clusterElement("slack/v1/sendMessage", "slack_1"), List.of(componentRuleEnforcer),
            null, mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class)),
            clusterElementDefinitionService, true, inputParameters -> inputParameters);

        DelegatingToolCallback delegatingToolCallback = new DelegatingToolCallback() {

            @Override
            public ToolCallback getDelegate() {
                return ruleEnforcingToolCallback;
            }

            @Override
            public ToolDefinition getToolDefinition() {
                return ruleEnforcingToolCallback.getToolDefinition();
            }

            @Override
            public String call(String toolInput) {
                return ruleEnforcingToolCallback.call(toolInput);
            }
        };

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> (ToolCallbackProvider) () -> new ToolCallback[] {
                delegatingToolCallback
            };

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);

        List<ToolCallback> toolCallbacks = enforcedClusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/approvalToolGate", "approvalToolGate_1"), Map.of(),
            mock(ActionContext.class));

        assertThat(toolCallbacks).containsExactly(delegatingToolCallback);
    }

    @Test
    void testAnAgentCalledByANestedAgentGetsTheFactsOfTheRun() {
        ActionContext nestedContext = mock(
            ActionContext.class, withSettings().extraInterfaces(JobContextAware.class));
        ActionContextAware runContext = mock(ActionContextAware.class);

        when(((JobContextAware) nestedContext).toActionContext(anyString(), anyInt(), anyString(), isNull()))
            .thenReturn(runContext);

        for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
            assertThat(getMultipleConnectionsToolContext(currentToolCallbacks, "aiAgent/v1/aiAgent", nestedContext))
                .isSameAs(runContext);
        }
    }

    @Test
    void testAnAgentWhoseContextDoesNotLeadToARunKeepsItsContextWithoutRules() {
        ActionContext contextWithoutRun = mock(ActionContext.class);

        assertThat(getMultipleConnectionsToolContext(
            clusterElementToolCallbacks, "aiAgent/v1/aiAgent", contextWithoutRun)).isSameAs(contextWithoutRun);
    }

    @Test
    void testOtherToolsOfANestedAgentKeepTheNestedContext() {
        ActionContext nestedContext = mock(
            ActionContext.class, withSettings().extraInterfaces(JobContextAware.class));

        when(((JobContextAware) nestedContext).toActionContext(anyString(), anyInt(), anyString(), isNull()))
            .thenReturn(mock(ActionContextAware.class));

        for (String type : List.of("approval/v1/requestApproval", "knowledgeBase/v1/search", "script/v1/javaScript")) {
            for (ClusterElementToolCallbacks currentToolCallbacks : createWithAndWithoutEnforcers()) {
                assertThat(getMultipleConnectionsToolContext(currentToolCallbacks, type, nestedContext))
                    .isSameAs(nestedContext);
            }
        }
    }

    @Test
    void testRecordRuleApprovalResolutionForwardsTheDecisionToTheEnforcers() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
        ClusterElementToolCallbacks enforcedClusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer));

        enforcedClusterElementToolCallbacks.recordRuleApprovalResolution(
            List.of(7L), "slack", "sendMessage", "SLACK_SEND_MESSAGE", false, "@jane",
            ComponentRuleEnforcer.ANONYMOUS_REVIEWER, 11L, 7L);

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).recordApprovalResolution(
            eq(List.of(7L)), toolCallCaptor.capture(), eq(false), eq("@jane"),
            eq(ComponentRuleEnforcer.ANONYMOUS_REVIEWER));

        ToolCall toolCall = toolCallCaptor.getValue();

        assertThat(toolCall.componentName()).isEqualTo("slack");
        assertThat(toolCall.toolName()).isEqualTo("sendMessage");
        assertThat(toolCall.toolCallName()).isEqualTo("SLACK_SEND_MESSAGE");
        assertThat(toolCall.jobId()).isEqualTo(11L);
        assertThat(toolCall.taskExecutionId()).isEqualTo(7L);
        assertThat(toolCall.approvedBy()).isEqualTo("@jane");
    }

    private void disableMcpTools() {
        doThrow(new ComponentDisabledException(
            DISABLED_MESSAGE, mock(ErrorType.class)))
                .when(clusterElementDefinitionService)
                .checkToolEnabled("mcpClient", 1, "mcpTools");
    }

    private static void assertDelegatesTo(List<ToolCallback> toolCallbacks, ToolCallback expectedToolCallback) {
        when(expectedToolCallback.call("{}")).thenReturn("result");

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThat(toolCallback.call("{}")).isEqualTo("result");
    }

    private static ToolCallback createToolCallback(UnaryOperator<String> toolFunction) {
        ToolDefinition toolDefinition = ToolDefinition.builder()
            .name("search")
            .description("search")
            .inputSchema("{}")
            .build();

        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                return toolFunction.apply(toolInput);
            }
        };
    }

    private ToolCallback buildFacadeTool(
        ClusterElementToolCallbacks currentToolCallbacks, UnaryOperator<String> toolFunction) {

        ToolCallback facadeToolCallback = createToolCallback(toolFunction);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());
        when(aiAgentToolFacade.getFunctionToolCallback(
            any(ClusterElement.class), nullable(ComponentConnection.class), any(ActionContext.class)))
                .thenReturn(facadeToolCallback);

        return currentToolCallbacks
            .buildNonSuspending(
                clusterElement("slack/v1/sendMessage", "slack_1"), Map.of(), mock(ActionContextAware.class))
            .getFirst();
    }

    private ActionContext getMultipleConnectionsToolContext(
        ClusterElementToolCallbacks currentToolCallbacks, String type, ActionContext context) {

        clearInvocations(aiAgentToolFacade);

        ToolCallback facadeToolCallback = createToolCallback(UnaryOperator.identity());

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(mock(MultipleConnectionsToolFunction.class));
        when(aiAgentToolFacade.getFunctionToolCallback(any(ClusterElement.class), anyMap(), isNull(), any()))
            .thenReturn(facadeToolCallback);

        currentToolCallbacks.build(clusterElement(type, "tool_1"), Map.of(), context);

        ArgumentCaptor<ActionContext> contextCaptor = ArgumentCaptor.forClass(ActionContext.class);

        verify(aiAgentToolFacade).getFunctionToolCallback(
            any(ClusterElement.class), anyMap(), isNull(), contextCaptor.capture());

        return contextCaptor.getValue();
    }

    private static ClusterElement clusterElement(String type, String workflowNodeName) {
        return new ClusterElement(null, null, Map.of(), null, type, Map.of(), workflowNodeName);
    }

    private static final class CloseableToolCallbackProvider {

        private final AtomicInteger callCount = new AtomicInteger();
        private final AtomicInteger closeCount = new AtomicInteger();
        private final AtomicInteger openCount = new AtomicInteger();
        private RuntimeException openFailure;
        private ToolMetadata toolMetadata = ToolMetadata.builder()
            .build();
        private List<String> toolNames;

        private CloseableToolCallbackProvider(String... toolNames) {
            this.toolNames = List.of(toolNames);
        }

        private ToolCallbackProviderFunction toolCallbackProviderFunction() {
            return (inputParameters, connectionParameters, context) -> open();
        }

        private ToolCallbackProvider open() {
            if (openFailure != null) {
                throw openFailure;
            }

            openCount.incrementAndGet();

            List<ToolCallback> toolCallbacks = toolNames.stream()
                .map(toolName -> remoteToolCallback(toolName, toolMetadata, callCount))
                .toList();

            return new ClosingToolCallbackProvider(toolCallbacks, closeCount);
        }

        private static ToolCallback remoteToolCallback(
            String toolName, ToolMetadata toolMetadata, AtomicInteger callCount) {

            ToolDefinition toolDefinition = ToolDefinition.builder()
                .name(toolName)
                .description(toolName + " description")
                .inputSchema("{}")
                .build();

            return new ToolCallback() {

                @Override
                public ToolDefinition getToolDefinition() {
                    return toolDefinition;
                }

                @Override
                public ToolMetadata getToolMetadata() {
                    return toolMetadata;
                }

                @Override
                public String call(String toolInput) {
                    callCount.incrementAndGet();

                    if ("fail".equals(toolInput)) {
                        throw new IllegalStateException("remote failure");
                    }

                    return toolName + " result for " + toolInput;
                }
            };
        }
    }

    private record ClosingToolCallbackProvider(List<ToolCallback> toolCallbacks, AtomicInteger closeCount)
        implements ToolCallbackProvider, AutoCloseable {

        @Override
        public ToolCallback[] getToolCallbacks() {
            return toolCallbacks.toArray(ToolCallback[]::new);
        }

        @Override
        public void close() {
            closeCount.incrementAndGet();
        }
    }
}
