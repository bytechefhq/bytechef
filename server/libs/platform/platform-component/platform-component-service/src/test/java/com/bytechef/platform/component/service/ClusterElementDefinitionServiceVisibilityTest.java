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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.tool;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.aspect.TokenRefreshAspect;
import com.bytechef.platform.component.aspect.TokenRefreshHandler;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProvider;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementDefinitionServiceVisibilityTest {

    private static final String ACTION_DISABLED_MESSAGE =
        "Action 'deleteMessage' of component 'gmail' is disabled by an administrator and cannot be executed.";
    private static final String COMPONENT_DISABLED_MESSAGE =
        "Component 'slack' is disabled by an administrator and cannot be executed.";
    private static final Map<String, ComponentConnection> NO_CONNECTIONS = Map.of();

    private final ActionContextAware actionContext = mock(ActionContextAware.class);
    private final ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);
    private final ContextFactory contextFactory = mock(ContextFactory.class);
    private final McpToolsProvider mcpToolsProvider = mock(McpToolsProvider.class);
    private final AtomicInteger runCount = new AtomicInteger();

    private ClusterElementDefinitionServiceImpl service;

    @BeforeEach
    void setUp() {
        ComponentVisibilityProvider componentVisibilityProvider = new ComponentVisibilityProvider() {

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return isVisible(componentName) && !actionName.equals("deleteMessage");
            }

            @Override
            public boolean isVisible(String componentName) {
                return !componentName.equals("slack");
            }
        };

        service = new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(componentVisibilityProvider),
            mock(ObjectProvider.class));

        ClusterElementContext clusterElementContext = mock(ClusterElementContext.class);

        when(actionContext.toClusterElementContext(anyString(), anyInt(), anyString(), nullable(
            ComponentConnection.class))).thenReturn(clusterElementContext);
        when(contextFactory.createClusterElementContext(
            anyString(), anyInt(), anyString(), nullable(ComponentConnection.class), any(), any(), anyBoolean()))
                .thenReturn(clusterElementContext);

        mockComponent("gmail");
        mockComponent("slack");
    }

    @Test
    void testExecuteToolRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.executeTool("slack", 1, "sendMessage", Map.of(), null, null, null, false));
    }

    @Test
    void testExecuteToolMultipleConnectionsRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.executeTool(
                "slack", 1, "sendMessage", Map.of(), Map.of(), NO_CONNECTIONS, null, null, false));
    }

    @Test
    void testExecuteToolOfAnAgentRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.executeTool("slack", 1, "sendMessage", Map.of(), null, actionContext));
    }

    @Test
    void testExecuteToolMultipleConnectionsOfAnAgentRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.executeTool(
                "slack", 1, "sendMessage", Map.of(), Map.of(), NO_CONNECTIONS, actionContext));
    }

    @Test
    void testExecuteToolRejectsDisabledAction() {
        assertRejected(
            ACTION_DISABLED_MESSAGE,
            () -> service.executeTool("gmail", 1, "deleteMessage", Map.of(), null, null, null, false));
    }

    @Test
    void testExecuteToolMultipleConnectionsRejectsDisabledAction() {
        assertRejected(
            ACTION_DISABLED_MESSAGE,
            () -> service.executeTool(
                "gmail", 1, "deleteMessage", Map.of(), Map.of(), NO_CONNECTIONS, null, null, false));
    }

    @Test
    void testExecuteToolOfAnAgentRejectsDisabledAction() {
        assertRejected(
            ACTION_DISABLED_MESSAGE,
            () -> service.executeTool("gmail", 1, "deleteMessage", Map.of(), null, actionContext));
    }

    @Test
    void testExecuteToolMultipleConnectionsOfAnAgentRejectsDisabledAction() {
        assertRejected(
            ACTION_DISABLED_MESSAGE,
            () -> service.executeTool(
                "gmail", 1, "deleteMessage", Map.of(), Map.of(), NO_CONNECTIONS, actionContext));
    }

    @Test
    void testExecuteToolRunsAnEnabledActionOfAComponentWithADisabledAction() {
        assertThat(service.executeTool("gmail", 1, "sendMessage", Map.of(), null, null, null, false))
            .isEqualTo("sent");
        assertThat(
            service.executeTool("gmail", 1, "sendMessage", Map.of(), Map.of(), NO_CONNECTIONS, null, null, false))
                .isEqualTo("sent");
        assertThat(service.executeTool("gmail", 1, "sendMessage", Map.of(), null, actionContext)).isEqualTo("sent");
        assertThat(
            service.executeTool("gmail", 1, "sendMessage", Map.of(), Map.of(), NO_CONNECTIONS, actionContext))
                .isEqualTo("sent");
        assertThat(runCount).hasValue(4);
    }

    @Test
    void testListMcpToolsRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE, () -> service.listMcpTools("slack", 1, "mcpTools", Map.of(), null));

        verifyNoInteractions(mcpToolsProvider);
    }

    @Test
    void testCallMcpToolRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.callMcpTool("slack", 1, "mcpTools", Map.of(), null, "search", Map.of()));

        verifyNoInteractions(mcpToolsProvider);
    }

    @Test
    void testMcpToolsOfAnEnabledComponentRun() {
        when(mcpToolsProvider.callTool("search", Map.of())).thenReturn(Map.of("content", "found"));

        assertThat(service.listMcpTools("gmail", 1, "mcpTools", Map.of(), null)).isEmpty();
        assertThat(service.callMcpTool("gmail", 1, "mcpTools", Map.of(), null, "search", Map.of()))
            .isEqualTo(Map.of("content", "found"));
    }

    @Test
    void testExecuteTypingIndicatorRejectsDisabledComponent() {
        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> service.executeTypingIndicator("slack", 1, "typing", Map.of(), null, actionContext));

        assertThat(service.executeTypingIndicator("gmail", 1, "typing", Map.of(), null, actionContext))
            .isEqualTo(Duration.ofSeconds(4));
    }

    @Test
    void testCheckToolEnabled() {
        assertRejected(COMPONENT_DISABLED_MESSAGE, () -> service.checkToolEnabled("slack", 1, "sendMessage"));
        assertRejected(ACTION_DISABLED_MESSAGE, () -> service.checkToolEnabled("gmail", 1, "deleteMessage"));
        assertThatCode(() -> service.checkToolEnabled("gmail", 1, "sendMessage")).doesNotThrowAnyException();
    }

    @Test
    void testAToolThatRunsADisabledActionUnderAnotherNameIsRejected() {
        assertRejected(ACTION_DISABLED_MESSAGE, () -> service.checkToolEnabled("gmail", 1, "assistant"));
        assertRejected(
            ACTION_DISABLED_MESSAGE,
            () -> service.executeTool("gmail", 1, "assistant", Map.of(), Map.of(), NO_CONNECTIONS, actionContext));
    }

    @Test
    void testADisabledToolRefreshesNoToken() {
        TokenRefreshHandler tokenRefreshHandler = mock(TokenRefreshHandler.class);

        when(tokenRefreshHandler.shouldRefresh(any(), any(), any())).thenReturn(true);

        AspectJProxyFactory aspectJProxyFactory = new AspectJProxyFactory(service);

        aspectJProxyFactory.setProxyTargetClass(true);
        aspectJProxyFactory.addAspect(new TokenRefreshAspect(contextFactory, tokenRefreshHandler));

        ClusterElementDefinitionService proxiedService = aspectJProxyFactory.getProxy();

        ComponentConnection componentConnection = new ComponentConnection(
            "slack", 1, 7L, Map.of(), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

        assertRejected(
            COMPONENT_DISABLED_MESSAGE,
            () -> proxiedService.executeTool(
                "slack", 1, "sendMessage", Map.of(), componentConnection, actionContext));

        verify(tokenRefreshHandler, never()).refreshCredentials(any(), any());
    }

    private void assertRejected(String message, ThrowingCallable throwingCallable) {
        int previousRunCount = runCount.get();

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message);

        assertThat(runCount).hasValue(previousRunCount);

        verifyNoInteractions(contextFactory);
        verify(actionContext, never()).toClusterElementContext(any(), anyInt(), any(), any());
    }

    private ClusterElementDefinition<?> createActionTool(String actionName) {
        return tool(
            action(actionName)
                .perform((PerformFunction) (inputParameters, connectionParameters, context) -> {
                    runCount.incrementAndGet();

                    return "sent";
                }));
    }

    private static ClusterElementDefinition<?> createClusterElementDefinition(String name, Object element) {
        ClusterElementDefinition<?> clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getName()).thenReturn(name);
        when(clusterElementDefinition.getElement()).thenAnswer(invocation -> element);

        return clusterElementDefinition;
    }

    private void mockComponent(String componentName) {
        List<ClusterElementDefinition<?>> clusterElementDefinitions = List.of(
            createActionTool("deleteMessage"), createActionTool("sendMessage"),
            createClusterElementDefinition("assistant", new AssistantToolFunction()),
            createClusterElementDefinition(
                "mcpTools",
                (McpToolsProviderFunction) (inputParameters, connectionParameters, context) -> mcpToolsProvider),
            createClusterElementDefinition(
                "typing",
                (TypingIndicatorFunction) (inputParameters, connectionParameters, context) -> {
                    runCount.incrementAndGet();

                    return Duration.ofSeconds(4);
                }));

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(clusterElementDefinitions);
        when(componentDefinitionRegistry.getComponentDefinition(componentName, 1)).thenReturn(componentDefinition);
    }

    private final class AssistantToolFunction implements MultipleConnectionsToolFunction {

        @Override
        public String actionName() {
            return "deleteMessage";
        }

        @Override
        public Object apply(
            Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
            Map<String, ComponentConnection> componentConnections, ClusterElementContext context) {

            runCount.incrementAndGet();

            return "sent";
        }
    }

    @Test
    void testExecuteToolInARunRejectsDisabledComponent() {
        ActionContextAware actionContext = mock(ActionContextAware.class);
        ComponentConnection componentConnection = mock(ComponentConnection.class);

        assertThatThrownBy(
            () -> service.executeTool("slack", 1, "sendMessage", Map.of(), componentConnection, actionContext))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("disabled");

        verifyNoInteractions(actionContext);
    }

    @Test
    void testExecuteToolMultipleConnectionsInARunRejectsDisabledComponent() {
        ActionContextAware actionContext = mock(ActionContextAware.class);
        Map<String, ComponentConnection> componentConnections = Map.of();

        assertThatThrownBy(
            () -> service.executeTool(
                "slack", 1, "sendMessage", Map.of(), Map.of(), componentConnections, actionContext))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("disabled");

        verifyNoInteractions(actionContext);
    }
}
