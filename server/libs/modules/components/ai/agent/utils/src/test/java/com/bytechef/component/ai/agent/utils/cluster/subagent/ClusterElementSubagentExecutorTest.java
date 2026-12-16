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

package com.bytechef.component.ai.agent.utils.cluster.subagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springaicommunity.agent.common.task.subagent.TaskCall;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * @author Ivica Cardic
 */
class ClusterElementSubagentExecutorTest {

    @Test
    void testExecutorReportsTheSubagentDefinitionKind() {
        ClusterElementSubagentExecutor subagentExecutor =
            new ClusterElementSubagentExecutor(null, clusterElement -> List.of());

        assertThat(subagentExecutor.getKind()).isEqualTo(ClusterElementSubagentDefinition.KIND);
    }

    @Test
    void testResolvesToolsOnlyFromTheSubagentsOwnElement() {
        AtomicReference<ClusterElement> resolvedClusterElement = new AtomicReference<>();

        ClusterElementSubagentExecutor subagentExecutor = new ClusterElementSubagentExecutor(null, clusterElement -> {
            resolvedClusterElement.set(clusterElement);

            return List.of();
        });

        ClusterElement clusterElement = clusterElement();

        subagentExecutor.resolveToolCallbacks(ClusterElementSubagentDefinition.of(clusterElement));

        assertThat(resolvedClusterElement.get()).isSameAs(clusterElement);
    }

    @Test
    void testExecuteFailsWithAnActionableMessageWhenNoModelIsAttached() {
        ClusterElementSubagentExecutor subagentExecutor =
            new ClusterElementSubagentExecutor(null, clusterElement -> List.of());

        ClusterElementSubagentDefinition subagentDefinition = ClusterElementSubagentDefinition.of(clusterElement());

        TaskCall taskCall = new TaskCall("Find it", "Find the thing", "Analyst", null, null, Boolean.FALSE);

        assertThatThrownBy(() -> subagentExecutor.execute(taskCall, subagentDefinition))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Analyst")
            .hasMessageContaining("Model");
    }

    @Test
    void testSubagentModelOverridesTheTaskToolModel() {
        ChatModel taskToolChatModel = mock(ChatModel.class);
        ChatModel subagentChatModel = mock(ChatModel.class);

        ClusterElementSubagentExecutor subagentExecutor = new ClusterElementSubagentExecutor(
            taskToolChatModel, clusterElement -> subagentChatModel, clusterElement -> List.of());

        assertThat(subagentExecutor.resolveChatModel(ClusterElementSubagentDefinition.of(clusterElement())))
            .isSameAs(subagentChatModel);
    }

    @Test
    void testSubagentWithoutAModelFallsBackToTheTaskToolModel() {
        ChatModel taskToolChatModel = mock(ChatModel.class);

        ClusterElementSubagentExecutor subagentExecutor = new ClusterElementSubagentExecutor(
            taskToolChatModel, clusterElement -> null, clusterElement -> List.of());

        assertThat(subagentExecutor.resolveChatModel(ClusterElementSubagentDefinition.of(clusterElement())))
            .isSameAs(taskToolChatModel);
    }

    @Test
    void testSubagentModelIsResolvedFromTheSubagentsOwnElement() {
        AtomicReference<ClusterElement> resolvedClusterElement = new AtomicReference<>();

        ClusterElementSubagentExecutor subagentExecutor = new ClusterElementSubagentExecutor(null, clusterElement -> {
            resolvedClusterElement.set(clusterElement);

            return null;
        }, clusterElement -> List.of());

        ClusterElement clusterElement = clusterElement();

        subagentExecutor.resolveChatModel(ClusterElementSubagentDefinition.of(clusterElement));

        assertThat(resolvedClusterElement.get()).isSameAs(clusterElement);
    }

    @Test
    void testExecuteReturnsTheAnswerThatFollowsTheModelsThinking() {
        ChatModel chatModel = mock(ChatModel.class);

        Generation thinkingGeneration = new Generation(
            AssistantMessage.builder()
                .content("")
                .properties(Map.of("signature", "Eu0LCpABCBIYAipA"))
                .build());
        Generation answerGeneration = new Generation(new AssistantMessage("Found it."));

        when(chatModel.getOptions()).thenReturn(ChatOptions.builder()
            .build());
        when(chatModel.call(any(Prompt.class)))
            .thenReturn(new ChatResponse(List.of(thinkingGeneration, answerGeneration)));

        ClusterElementSubagentExecutor subagentExecutor =
            new ClusterElementSubagentExecutor(chatModel, clusterElement -> List.of());

        TaskCall taskCall = new TaskCall("Find it", "Find the thing", "Analyst", null, null, Boolean.FALSE);

        assertThat(subagentExecutor.execute(taskCall, ClusterElementSubagentDefinition.of(clusterElement())))
            .isEqualTo("Found it.");
    }

    @Test
    void testExecuteRejectsAForeignSubagentDefinition() {
        ClusterElementSubagentExecutor subagentExecutor =
            new ClusterElementSubagentExecutor(null, clusterElement -> List.of());

        TaskCall taskCall = new TaskCall("Find it", "Find the thing", "Analyst", null, null, Boolean.FALSE);

        assertThatThrownBy(() -> subagentExecutor.execute(taskCall, new ForeignSubagentDefinition()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private static ClusterElement clusterElement() {
        return new ClusterElement(
            null, null, Map.of(), null, "aiAgentUtils/v1/subagentTool",
            Map.of("subagentName", "Analyst", "description", "Reads", "instructions", "Answer."), "subagent_1");
    }

    private static class ForeignSubagentDefinition
        implements org.springaicommunity.agent.common.task.subagent.SubagentDefinition {

        @Override
        public String getDescription() {
            return "";
        }

        @Override
        public String getKind() {
            return "claude";
        }

        @Override
        public String getName() {
            return "Explore";
        }

        @Override
        public org.springaicommunity.agent.common.task.subagent.SubagentReference getReference() {
            return new org.springaicommunity.agent.common.task.subagent.SubagentReference("explore", "claude");
        }
    }
}
