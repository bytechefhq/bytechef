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

package com.bytechef.component.ai.llm.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.voice.VoiceAgentToolset;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class VoiceAgentToolsetFactoryTest {

    private static final Map<String, ?> TRIGGER_EXTENSIONS = Map.of(
        "clusterElements",
        Map.of(
            "tools", List.of(Map.of("name", "lookupOrder_1", "type", "shop/v1/lookupOrder", "parameters", Map.of()))));

    private final ActionContext actionContext = mock(
        ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));
    private final ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
    private final ToolCallback toolCallback = mock(ToolCallback.class);
    private VoiceAgentToolset voiceAgentToolset;

    @BeforeEach
    void beforeEach() {
        AiAgentToolFacade aiAgentToolFacade = mock(AiAgentToolFacade.class);
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name("lookupOrder")
                .description("Look up an order")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(anyString(), any())).thenReturn("order 4411 shipped");
        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenReturn(new Object());
        when(
            aiAgentToolFacade.getFunctionToolCallback(
                any(ClusterElement.class), any(ComponentConnection.class), any(ActionContext.class)))
                    .thenReturn(toolCallback);
        when(((ActionContextAware) actionContext).getWorkflowId()).thenReturn("wf-1");

        voiceAgentToolset = new VoiceAgentToolsetFactoryImpl(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer)).create(
                TRIGGER_EXTENSIONS,
                Map.of("lookupOrder_1", new ComponentConnection("shop", 1, 42L, Map.of(), null)), actionContext);
    }

    @Test
    void testAllowedToolCallRunsAndNamesTheWorkflowToTheRules() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        assertThat(voiceAgentToolset.call("lookupOrder", "{}")).isEqualTo("order 4411 shipped");

        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        ToolCall toolCall = toolCallCaptor.getValue();

        assertThat(toolCall.componentName()).isEqualTo("shop");
        assertThat(toolCall.connectionId()).isEqualTo(42L);
        assertThat(toolCall.workflowId()).isEqualTo("wf-1");
    }

    @Test
    void testBlockedToolCallDoesNotRun() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Block("orders are off limits"));

        assertThat(voiceAgentToolset.call("lookupOrder", "{}")).contains("orders are off limits");

        verify(toolCallback, never()).call(anyString(), any());
    }

    @Test
    void testToolCallThatRequiresApprovalIsDeniedWithoutPausing() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(
            new Decision.RequireApproval(
                List.of(1L), "Order lookup", "Needs a reviewer", Instant.now(), List.of(), List.of(), null, null));

        assertThat(voiceAgentToolset.call("lookupOrder", "{}")).contains("requires approval");

        verify(toolCallback, never()).call(anyString(), any());
        verify(actionContext, never()).suspend(any(Suspend.class));
    }
}
