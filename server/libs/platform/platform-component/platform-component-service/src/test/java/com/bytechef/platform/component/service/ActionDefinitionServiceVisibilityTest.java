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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.exception.ActionDefinitionErrorType;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ObjectMapperSetupExtension.class)
class ActionDefinitionServiceVisibilityTest {

    @Test
    void testExecutePerformRejectsDisabledComponent() {
        ComponentVisibilityProvider disableSlack = componentName -> !componentName.equals("slack");

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            mock(ComponentDefinitionRegistry.class), mock(ContextFactory.class), List.of(disableSlack));

        assertThatThrownBy(
            () -> service.executePerform(
                "slack", 1, "sendMessage", 1L, 1L, 1L, 1L, "workflow1", Map.of(), Map.of(), Map.of(), 1L, false,
                PlatformType.AUTOMATION, null, null, null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("disabled");
    }

    @Test
    void testExecutePerformForPolyglotWithDisabledComponent() {
        ComponentVisibilityProvider disableSlack = componentName -> !componentName.equals("slack");

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            mock(ComponentDefinitionRegistry.class), mock(ContextFactory.class), List.of(disableSlack));

        assertThatThrownBy(
            () -> service.executePerformForPolyglot(
                "slack", 1, "sendMessage", Map.of(), null, Map.of(), Map.of(), null, mock(ActionContext.class)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("disabled");
    }

    @Test
    void testExecutePerformForPolyglotWithDisabledAction() {
        ComponentVisibilityProvider componentVisibilityProvider = new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return true;
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return !"sendMessage".equals(actionName);
            }
        };

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            mock(ComponentDefinitionRegistry.class), mock(ContextFactory.class),
            List.of(componentVisibilityProvider));

        assertThatThrownBy(
            () -> service.executePerformForPolyglot(
                "slack", 1, "sendMessage", Map.of(), null, Map.of(), Map.of(), null, mock(ActionContext.class)))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                    .isEqualTo(ActionDefinitionErrorType.ACTION_DISABLED.getErrorKey());
    }

    @Test
    void testExecutePerformThrowsWhenActionDisabled() {
        ComponentVisibilityProvider componentVisibilityProvider = new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return true;
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return !"sendMessage".equals(actionName);
            }
        };

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            mock(ComponentDefinitionRegistry.class), mock(ContextFactory.class),
            List.of(componentVisibilityProvider));

        assertThatThrownBy(
            () -> service.executePerform(
                "slack", 1, "sendMessage", 1L, 1L, 1L, 1L, "workflow1", Map.of(), Map.of(), Map.of(), 1L, false,
                PlatformType.AUTOMATION, null, null, null))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(throwable -> ((ConfigurationException) throwable).getErrorKey())
                    .isEqualTo(ActionDefinitionErrorType.ACTION_DISABLED.getErrorKey());
    }

    @Test
    void testGetActionDefinitionsFiltersDisabledActions() {
        ComponentVisibilityProvider componentVisibilityProvider = new ComponentVisibilityProvider() {

            @Override
            public boolean isVisible(String componentName) {
                return true;
            }

            @Override
            public boolean isActionVisible(String componentName, String actionName) {
                return !"sendMessage".equals(actionName);
            }
        };

        com.bytechef.component.definition.ActionDefinition sendMessageActionDefinition =
            mock(com.bytechef.component.definition.ActionDefinition.class);

        when(sendMessageActionDefinition.getName()).thenReturn("sendMessage");

        com.bytechef.component.definition.ActionDefinition createChannelActionDefinition =
            mock(com.bytechef.component.definition.ActionDefinition.class);

        when(createChannelActionDefinition.getName()).thenReturn("createChannel");

        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        doReturn(List.of(sendMessageActionDefinition, createChannelActionDefinition))
            .when(componentDefinitionRegistry)
            .getActionDefinitions("slack", 1);

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, mock(ContextFactory.class), List.of(componentVisibilityProvider));

        List<com.bytechef.platform.component.domain.ActionDefinition> actionDefinitions =
            service.getActionDefinitions("slack", 1);

        assertThat(actionDefinitions)
            .extracting(com.bytechef.platform.component.domain.ActionDefinition::getName)
            .containsExactly("createChannel");
    }

    @Test
    void testExecutePerformRejectsAStepWithADisabledElement() {
        ContextFactory contextFactory = mock(ContextFactory.class);

        ActionDefinitionServiceImpl service = createService(contextFactory);

        assertThatThrownBy(() -> executePerform(service, getExtensions("model"), null))
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessageContaining("'openAi_1'");

        verifyNoInteractions(contextFactory);
    }

    @Test
    void testExecutePerformRejectsAResumedStepWithADisabledElement() {
        ContextFactory contextFactory = mock(ContextFactory.class);

        ActionDefinitionServiceImpl service = createService(contextFactory);

        assertThatThrownBy(() -> executePerform(service, getExtensions("model"), Map.of("key", "value")))
            .isInstanceOf(ComponentDisabledException.class);

        verifyNoInteractions(contextFactory);
    }

    @Test
    void testExecutePerformResumesAStepWithOnlyADisabledToolAndChannel() {
        MultipleConnectionsResumePerformFunction resumePerformFunction =
            (inputParameters, connections, extensions, continueParameters, data, context) -> "resumed";

        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);
        ContextFactory contextFactory = mock(ContextFactory.class);
        com.bytechef.component.definition.ActionDefinition actionDefinition =
            mock(com.bytechef.component.definition.ActionDefinition.class);

        when(componentDefinitionRegistry.fetchComponentDefinition("aiAgent", 1)).thenReturn(Optional.empty());
        when(componentDefinitionRegistry.getActionDefinition("aiAgent", 1, "chat")).thenReturn(actionDefinition);
        doReturn(Optional.of(resumePerformFunction)).when(actionDefinition)
            .getResumePerform();
        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenReturn(mock(ActionContext.class));

        ActionDefinitionServiceImpl service = new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(componentName -> !componentName.equals("openAi")));

        Object result = executePerform(
            service, getExtensions("tools", "approvalChannels"), Map.of("key", "value"));

        assertThat(result).isEqualTo("resumed");
    }

    @Test
    void testExecutePerformForPolyglotRejectsAScriptCallWithADisabledElement() {
        ActionDefinitionServiceImpl service = createService(mock(ContextFactory.class));

        assertThatThrownBy(
            () -> service.executePerformForPolyglot(
                "aiAgent", 1, "chat", Map.of(), null, Map.of(), getExtensions("model"), null,
                mock(ActionContext.class)))
                    .isInstanceOf(ComponentDisabledException.class)
                    .hasMessageContaining("'openAi_1'");
    }

    private static ActionDefinitionServiceImpl createService(ContextFactory contextFactory) {
        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        when(componentDefinitionRegistry.fetchComponentDefinition("aiAgent", 1)).thenReturn(Optional.empty());

        return new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(componentName -> !componentName.equals("openAi")));
    }

    private static Object executePerform(
        ActionDefinitionServiceImpl service, Map<String, ?> extensions, Map<String, ?> continueParameters) {

        return service.executePerform(
            "aiAgent", 1, "chat", 1L, 1L, 1L, 1L, "workflow1", Map.of(), Map.of(), extensions, 1L, false,
            PlatformType.AUTOMATION, continueParameters, Map.of(), null);
    }

    private static Map<String, ?> getExtensions(String... typeKeys) {
        Map<String, Object> clusterElements = new HashMap<>();

        for (String typeKey : typeKeys) {
            clusterElements.put(
                typeKey, List.of(Map.of("name", "openAi_1", "type", "openAi/v1/element", "parameters", Map.of())));
        }

        return Map.of("clusterElements", clusterElements);
    }
}
