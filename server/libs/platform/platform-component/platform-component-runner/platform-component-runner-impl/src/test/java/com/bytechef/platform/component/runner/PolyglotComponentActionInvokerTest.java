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

package com.bytechef.platform.component.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ActionDefinitionServiceImpl;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class PolyglotComponentActionInvokerTest {

    private static final ComponentConnection SLACK_CONNECTION = new ComponentConnection(
        "slack", 1, 3L, Map.of("token", "secret"), null);

    private final ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
    private final PolyglotComponentCatalog componentCatalog = mock(PolyglotComponentCatalog.class);

    @Test
    void testInvokeNamedConnectionWithoutComponentConnections() {
        PolyglotComponentActionInvoker componentActionInvoker = new PolyglotComponentActionInvoker(
            mock(ApplicationContext.class), Map.of(), ScriptCaller.WORKFLOW, mock(JobContextAware.class),
            componentCatalog);

        when(componentCatalog.getComponentDefinition("httpClient")).thenReturn(mock(ComponentDefinition.class));

        assertThatThrownBy(() -> componentActionInvoker.invoke("httpClient", "get", Map.of(), "missing", Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Connection with name missing does not exist");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testInvokeAnAgentWithItsModelAndTools() {
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        ComponentConnection firstConnection = new ComponentConnection("openAi", 1, 1L, Map.of(), null);
        ComponentConnection secondConnection = new ComponentConnection("openAi", 1, 2L, Map.of(), null);
        Map<String, ComponentConnection> componentConnections = new LinkedHashMap<>();

        componentConnections.put("openAi", firstConnection);
        componentConnections.put("openAi2", secondConnection);

        when(applicationContext.getBean(ActionDefinitionService.class)).thenReturn(actionDefinitionService);
        when(componentCatalog.getComponentDefinition("aiAgent")).thenReturn(new ComponentDefinition("aiAgent"));

        PolyglotComponentActionInvoker componentActionInvoker = new PolyglotComponentActionInvoker(
            applicationContext, componentConnections, ScriptCaller.WORKFLOW, mock(JobContextAware.class),
            componentCatalog);

        componentActionInvoker.invoke(
            "aiAgent", "chat", Map.of(), null,
            Map.of(
                "model", Map.of("type", "openAi/v1/model"),
                "tools", List.of(Map.of("type", "openAi/v1/createImage", "name", "draw", "connection", "openAi2"))));

        ArgumentCaptor<Map<String, ComponentConnection>> connectionsCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, ?>> extensionsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("aiAgent"), anyInt(), eq("chat"), any(), isNull(), connectionsCaptor.capture(),
            extensionsCaptor.capture(), any(), any());

        assertThat(connectionsCaptor.getValue()).containsEntry("model", firstConnection)
            .containsEntry("draw", secondConnection);
        assertThat(extensionsCaptor.getValue()).isEqualTo(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", Map.of("name", "model", "type", "openAi/v1/model", "parameters", Map.of()),
                    "tools",
                    List.of(
                        Map.of(
                            "name", "draw", "type", "openAi/v1/createImage", "parameters",
                            Map.of("toolName", "draw"))))));
    }

    @Test
    void testInvokeAnAgentWithADisabledModelIsRefused() {
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        ActionDefinitionService actionDefinitionService = new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, mock(ContextFactory.class),
            List.of(componentName -> !componentName.equals("openAi")));

        when(applicationContext.getBean(ActionDefinitionService.class)).thenReturn(actionDefinitionService);
        when(componentCatalog.getComponentDefinition("aiAgent")).thenReturn(new ComponentDefinition("aiAgent"));
        when(componentDefinitionRegistry.fetchComponentDefinition(any(), anyInt())).thenReturn(Optional.empty());

        PolyglotComponentActionInvoker componentActionInvoker = new PolyglotComponentActionInvoker(
            applicationContext, Map.of(), ScriptCaller.WORKFLOW, mock(JobContextAware.class), componentCatalog);

        assertThatThrownBy(
            () -> componentActionInvoker.invoke(
                "aiAgent", "chat", Map.of(), null, Map.of("model", Map.of("type", "openAi/v1/model"))))
                    .isInstanceOf(ComponentDisabledException.class)
                    .hasMessageContaining("uses the component 'openAi', which is disabled by an administrator.");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testInvokeByAnAgentPassesOnlyTheConnectionsOfTheClusterElements() {
        ComponentDefinition componentDefinition = createComponentDefinition("aiAgent", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        componentActionInvoker.invoke(
            "aiAgent", "chat", Map.of(), null,
            Map.of(
                "model", Map.of("type", "openAi/v1/model"),
                "tools",
                List.of(
                    Map.of(
                        "type", "aiAgent/v1/chat", "name", "nested", "clusterElements",
                        Map.of("model", Map.of("type", "openAi/v1/model", "name", "nestedModel"))))));

        ArgumentCaptor<Map<String, ComponentConnection>> connectionsCaptor = ArgumentCaptor.forClass(Map.class);

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("aiAgent"), anyInt(), eq("chat"), any(), isNull(), connectionsCaptor.capture(), any(), any(), any());

        Map<String, ComponentConnection> connections = connectionsCaptor.getValue();

        assertThat(connections).containsOnlyKeys("model", "nestedModel");
        assertThat(connections.values()).extracting(ComponentConnection::getComponentName)
            .containsOnly("openAi");
    }

    @Test
    void testInvokeByAnAgentPassesNoConnectionsToOtherComponents() {
        ComponentDefinition componentDefinition = createComponentDefinition("slack", false);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        componentActionInvoker.invoke(
            "slack", "send", Map.of(), "slack_1", Map.of("model", Map.of("type", "openAi/v1/model")));

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("slack"), anyInt(), eq("send"), any(), eq(SLACK_CONNECTION), eq(Map.of()), any(), any(), any());
    }

    @Test
    void testInvokeByAnAgentRefusesAConnectionOfAnotherComponent() {
        ComponentDefinition componentDefinition = createComponentDefinition("aiAgent", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        assertThatThrownBy(() -> componentActionInvoker.invoke("aiAgent", "chat", Map.of(), "slack_1", Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("belongs to the component slack");

        Map<String, ?> clusterElements = Map.of("model", Map.of("type", "openAi/v1/model", "connection", "slack_1"));

        assertThatThrownBy(() -> componentActionInvoker.invoke("aiAgent", "chat", Map.of(), null, clusterElements))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("belongs to the component slack");

        verifyNoInteractions(actionDefinitionService);
    }

    @Test
    void testInvokeByAToolOfAnAgentCallsAComponentWithAConnection() {
        ComponentDefinition componentDefinition = createComponentDefinition("slack", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_TOOL, mock(JobContextAware.class));

        componentActionInvoker.invoke(
            "slack", "send", Map.of(), null, Map.of("model", Map.of("type", "openAi/v1/model")));

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("slack"), anyInt(), eq("send"), any(), eq(SLACK_CONNECTION), any(), any(), any(), any());
    }

    @Test
    void testInvokeByAToolOfAnAgentRefusesAComponentWithoutAConnection() {
        ComponentDefinition componentDefinition = createComponentDefinition("filesystem", false);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_TOOL, mock(JobContextAware.class));

        assertThatThrownBy(() -> componentActionInvoker.invoke("filesystem", "readFile", Map.of(), null, Map.of()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot call the component filesystem, because no connection for it is set");

        verifyNoInteractions(actionDefinitionService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testInvokeByAToolOfAnAgentRefusesAClusterElementWithoutAConnection(boolean clusterRoot) {
        ComponentDefinition componentDefinition = createComponentDefinition("slack", clusterRoot);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_TOOL, mock(JobContextAware.class));

        Map<String, ?> clusterElements = Map.of(
            "tools",
            List.of(
                Map.of(
                    "type", "openAi/v1/model", "clusterElements",
                    Map.of("tools", List.of(Map.of("type", "filesystem/v1/readFile"))))));

        assertThatThrownBy(() -> componentActionInvoker.invoke("slack", "send", Map.of(), null, clusterElements))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot call the component filesystem, because no connection for it is set");

        verifyNoInteractions(actionDefinitionService);
    }

    @Test
    void testInvokeByASkillCallsAComponentWithoutAConnection() {
        ComponentDefinition componentDefinition = createComponentDefinition("filesystem", false);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        componentActionInvoker.invoke("filesystem", "readFile", Map.of(), null, Map.of());

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("filesystem"), anyInt(), eq("readFile"), any(), isNull(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "bash", "claudeCode", "codeWorkflow", "commands", "script"
    })
    void testInvokeByAnAgentRefusesAComponentThatRunsCode(String componentName) {
        ComponentDefinition componentDefinition = createComponentDefinition(componentName, false);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        assertThatThrownBy(() -> componentActionInvoker.invoke(componentName, "run", Map.of(), null, Map.of()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot call the component " + componentName);

        verifyNoInteractions(actionDefinitionService);
    }

    @Test
    void testInvokeByAnAgentRefusesAComponentThatRunsCodeInAnyCase() {
        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            createComponentDefinition("script", false));

        assertThatThrownBy(() -> componentActionInvoker.invoke("SCRIPT", "javaScript", Map.of(), null, Map.of()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot call the component script");

        verifyNoInteractions(actionDefinitionService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "aiAgentUtils/v1/shellTools", "AiAgentUtils/v1/ShellTools"
    })
    void testInvokeByAnAgentRefusesAnAgentWithShellTools(String type) {
        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            createComponentDefinition("aiAgent", true));

        Map<String, ?> clusterElements = Map.of("tools", List.of(Map.of("type", type)));

        assertThatThrownBy(() -> componentActionInvoker.invoke("aiAgent", "chat", Map.of(), null, clusterElements))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("because it runs commands");

        verifyNoInteractions(actionDefinitionService);
    }

    @Test
    void testInvokeByAToolOfAnAgentFindsAConnectionOfAClusterElementInAnyCase() {
        ComponentDefinition componentDefinition = createComponentDefinition("slack", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_TOOL, mock(JobContextAware.class));

        componentActionInvoker.invoke(
            "SLACK", "send", Map.of(), null, Map.of("model", Map.of("type", "OpenAi/v1/model", "name", "model_1")));

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("slack"), anyInt(), eq("send"), any(), eq(SLACK_CONNECTION),
            eq(Map.of("model_1", new ComponentConnection("openAi", 1, 1L, Map.of(), null))), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "script/v1/python", "Script/v1/javaScript"
    })
    void testInvokeByAnAgentRefusesAClusterElementThatRunsCode(String type) {
        ComponentDefinition componentDefinition = createComponentDefinition("dataStream", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(componentDefinition);

        Map<String, ?> clusterElements = Map.of("processor", Map.of("type", type));

        assertThatThrownBy(
            () -> componentActionInvoker.invoke("dataStream", "stream", Map.of(), null, clusterElements))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot call the component script");

        verifyNoInteractions(actionDefinitionService);
    }

    @Test
    void testInvokeByAnAgentTakesTheRunControlFromAnActionContext() {
        ActionContextAware contextWithoutRunControl = mock(ActionContextAware.class);
        ActionContextAware actionContext = mock(ActionContextAware.class);
        ActionContext calledActionContext = mock(ActionContext.class);

        when(actionContext.withoutRunControl()).thenReturn(contextWithoutRunControl);
        when(contextWithoutRunControl.toActionContext("wait", 1, "pause", null)).thenReturn(calledActionContext);

        ComponentDefinition componentDefinition = createComponentDefinition("wait", true);

        PolyglotComponentActionInvoker componentActionInvoker = createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_SKILL, actionContext);

        componentActionInvoker.invoke("wait", "pause", Map.of(), null, Map.of());

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("wait"), anyInt(), eq("pause"), any(), isNull(), any(), any(), any(), eq(calledActionContext));
    }

    private PolyglotComponentActionInvoker createComponentActionInvoker(ComponentDefinition componentDefinition) {
        return createComponentActionInvoker(
            componentDefinition, ScriptCaller.AGENT_SKILL, mock(JobContextAware.class));
    }

    private PolyglotComponentActionInvoker createComponentActionInvoker(
        ComponentDefinition componentDefinition, ScriptCaller scriptCaller, JobContextAware jobContextAware) {

        ApplicationContext applicationContext = mock(ApplicationContext.class);
        Map<String, ComponentConnection> componentConnections = new LinkedHashMap<>();

        componentConnections.put("openAi_1", new ComponentConnection("openAi", 1, 1L, Map.of(), null));
        componentConnections.put("slack_1", SLACK_CONNECTION);

        when(applicationContext.getBean(ActionDefinitionService.class)).thenReturn(actionDefinitionService);
        when(componentCatalog.getComponentDefinition(any())).thenAnswer(
            invocation -> {
                String componentName = StringUtils.uncapitalize(invocation.getArgument(0, String.class));

                return componentName.equalsIgnoreCase(componentDefinition.getName())
                    ? componentDefinition : createComponentDefinition(componentName, false);
            });

        return new PolyglotComponentActionInvoker(
            applicationContext, componentConnections, scriptCaller, jobContextAware, componentCatalog);
    }

    private static ComponentDefinition createComponentDefinition(String name, boolean clusterRoot) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(name);
        when(componentDefinition.getVersion()).thenReturn(1);
        when(componentDefinition.isClusterRoot()).thenReturn(clusterRoot);

        return componentDefinition;
    }
}
