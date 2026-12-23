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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageEventListener;
import com.bytechef.platform.ai.usage.AiUsageEventPublisher;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ActionDefinitionServiceAiUsageTest {

    private final List<AiUsageEvent> aiUsageEvents = new ArrayList<>();
    private final AiUsageEventListener aiUsageEventListener = aiUsageEvent -> aiUsageEvents.add(aiUsageEvent);
    private final AtomicReference<AiUsageContext> capturedAiUsageContext = new AtomicReference<>();

    @BeforeEach
    void beforeEach() {
        AiUsageContextHolder.clear();
        AiUsageEventPublisher.addListener(aiUsageEventListener);
    }

    @AfterEach
    void afterEach() {
        AiUsageContextHolder.clear();
        AiUsageEventPublisher.removeListener(aiUsageEventListener);
    }

    @Test
    void testExecutePerformBindsTheContextOfTheJob() {
        executePerform("openAi", "ask", 5L);

        AiUsageContext aiUsageContext = capturedAiUsageContext.get();

        assertThat(aiUsageContext.source()).isEqualTo(AiUsageSource.WORKFLOW);
        assertThat(aiUsageContext.componentName()).isEqualTo("openAi");
        assertThat(aiUsageContext.environmentId()).isEqualTo(2);
        assertThat(aiUsageContext.jobId()).isEqualTo(5L);
        assertThat(aiUsageContext.jobPrincipalId()).isEqualTo(4L);
        assertThat(aiUsageContext.platformType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(aiUsageContext.taskExecutionId()).isEqualTo(6L);
        assertThat(aiUsageContext.workflowId()).isEqualTo("workflow-1");
        assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
        assertThat(aiUsageEvents).isEmpty();
    }

    @Test
    void testExecutePerformWithoutAJobKeepsTheContextOfTheCaller() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.AI_HUB)
            .workspaceId(3L)
            .build();

        AiUsageContextHolder.runWith(aiUsageContext, () -> executePerform("openAi", "ask", null));

        assertThat(capturedAiUsageContext.get()).isEqualTo(aiUsageContext.withComponentName("openAi"));
    }

    @Test
    void testExecutePerformDoesNotRecordAPaidActionThatNoModelCalled() {
        executePerform("firecrawl", "scrape", 5L);

        assertThat(aiUsageEvents).isEmpty();
    }

    private void executePerform(String componentName, String actionName, @Nullable Long jobId) {
        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);
        ContextFactory contextFactory = mock(ContextFactory.class);

        MultipleConnectionsPerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> {
                capturedAiUsageContext.set(AiUsageContextHolder.fetchCurrent());

                return "ok";
            };

        com.bytechef.component.definition.ActionDefinition actionDefinition =
            mock(com.bytechef.component.definition.ActionDefinition.class);

        when(componentDefinitionRegistry.getActionDefinition(componentName, 1, actionName))
            .thenReturn(actionDefinition);
        when(actionDefinition.getResumePerform()).thenReturn(Optional.empty());
        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenReturn(mock(ActionContext.class));

        ActionDefinitionServiceImpl actionDefinitionService = new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of());

        actionDefinitionService.executePerform(
            componentName, 1, actionName, 4L, null, jobId, 6L, "workflow-1", Map.of(), Map.of(), Map.of(), 2L, false,
            PlatformType.AUTOMATION, null, null, null);
    }
}
