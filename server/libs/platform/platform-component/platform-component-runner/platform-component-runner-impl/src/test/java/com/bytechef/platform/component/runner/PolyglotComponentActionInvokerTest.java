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
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;

/**
 * @author Ivica Cardic
 */
class PolyglotComponentActionInvokerTest {

    private final PolyglotComponentCatalog componentCatalog = mock(PolyglotComponentCatalog.class);

    @Test
    void testInvokeNamedConnectionWithoutComponentConnections() {
        PolyglotComponentActionInvoker componentActionInvoker = new PolyglotComponentActionInvoker(
            mock(ApplicationContext.class), Map.of(), mock(JobContextAware.class), componentCatalog);

        when(componentCatalog.getComponentDefinition("httpClient")).thenReturn(mock(ComponentDefinition.class));

        assertThatThrownBy(() -> componentActionInvoker.invoke("httpClient", "get", Map.of(), "missing", Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Connection with name missing does not exist");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testInvokeAnAgentWithItsModelAndTools() {
        ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        ComponentConnection firstConnection = new ComponentConnection("openAi", 1, 1L, Map.of(), null);
        ComponentConnection secondConnection = new ComponentConnection("openAi", 1, 2L, Map.of(), null);
        Map<String, ComponentConnection> componentConnections = new LinkedHashMap<>();

        componentConnections.put("openAi", firstConnection);
        componentConnections.put("openAi2", secondConnection);

        when(applicationContext.getBean(ActionDefinitionService.class)).thenReturn(actionDefinitionService);
        when(componentCatalog.getComponentDefinition("aiAgent")).thenReturn(new ComponentDefinition("aiAgent"));

        PolyglotComponentActionInvoker componentActionInvoker = new PolyglotComponentActionInvoker(
            applicationContext, componentConnections, mock(JobContextAware.class), componentCatalog);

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
}
