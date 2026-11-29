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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
class ClusterElementToolCallbacksTest {

    private final AiAgentToolFacade aiAgentToolFacade = mock(AiAgentToolFacade.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ClusterElementToolCallbacks clusterElementToolCallbacks =
        new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService);

    @Test
    void testProviderFunctionElementReturnsTheProvidersCallbacks() {
        ToolCallback providerToolCallback = mock(ToolCallback.class);

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(providerToolCallback);

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(toolCallbackProviderFunction);

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement("aiAgentUtils/v1/grepTool", "grepTool_1"), Map.of(), mock(ActionContext.class));

        assertThat(toolCallbacks).containsExactly(providerToolCallback);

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

        assertThat(toolCallbacks).containsExactly(providerToolCallback);

        verifyNoInteractions(aiAgentToolFacade);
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

        assertThat(toolCallbacks).containsExactly(facadeToolCallback);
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

    private static ClusterElement clusterElement(String type, String workflowNodeName) {
        return new ClusterElement(null, null, Map.of(), null, type, Map.of(), workflowNodeName);
    }

    private static final class CloseableToolCallbackProvider {

        private final AtomicInteger closeCount = new AtomicInteger();
        private final AtomicInteger openCount = new AtomicInteger();
        private RuntimeException openFailure;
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
                .map(CloseableToolCallbackProvider::remoteToolCallback)
                .toList();

            return new ClosingToolCallbackProvider(toolCallbacks, closeCount);
        }

        private static ToolCallback remoteToolCallback(String toolName) {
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
                public String call(String toolInput) {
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
