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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsAskUserQuestionTool;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsTaskTool;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springaicommunity.agent.common.task.subagent.TaskCall;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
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
    void testSubagentAskUserQuestionDoesNotPause() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> askUserQuestionToolDefinition =
            AiAgentUtilsAskUserQuestionTool.of(
                clusterElementDefinitionService, mock(JobService.class), mock());
        QuestionAskingChatModel chatModel = new QuestionAskingChatModel();
        ModelFunction modelFunction = (inputParameters, connectionParameters, responseFormatRequired) -> chatModel;

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement("openAi", 1, "model"))
            .thenReturn(modelFunction);
        when(clusterElementDefinitionService.<MultipleConnectionsToolCallbackProviderFunction>getClusterElement(
            "aiAgentUtils", 1, "askUserQuestionTool"))
                .thenReturn(askUserQuestionToolDefinition.getElement());

        ActionContextAware parentActionContext = mock(ActionContextAware.class);

        when(parentActionContext.getJobId()).thenReturn(null);
        when(parentActionContext.isEditorEnvironment()).thenReturn(true);
        when(parentActionContext.isPausableTestRun()).thenReturn(true);

        ToolCallback taskToolCallback = createTaskToolCallback(clusterElementDefinitionService, parentActionContext);

        AiAgentToolContext parentToolContext = new AiAgentToolContext(
            parentActionContext, new AiAgentToolContext.SseTransport());

        String result = taskToolCallback.call(
            "{\"description\":\"Analyse\",\"prompt\":\"Analyse it\",\"subagent_type\":\"Analyst\"}",
            new ToolContext(parentToolContext.toMap()));

        assertThat(result).contains("done without asking");
        assertThat(chatModel.toolResults)
            .singleElement()
            .asString()
            .contains("The user cannot be asked questions in this context");

        verify(parentActionContext, never()).suspend(any());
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

    private static ToolCallback createTaskToolCallback(
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext)
        throws Exception {

        Map<String, Object> subagentElementMap = Map.of(
            "name", "subagent_1", "type", "aiAgentUtils/v1/subagentTool", "parameters",
            Map.of("subagentName", "Analyst", "description", "Analyses things", "instructions", "Analyse carefully"),
            "clusterElements",
            Map.of(
                "model", Map.of("name", "openAi_1", "type", "openAi/v1/model", "parameters", Map.of()),
                "tools",
                List.of(
                    Map.of(
                        "name", "askUserQuestionTool_1", "type", "aiAgentUtils/v1/askUserQuestionTool", "parameters",
                        Map.of()))));

        AiAgentUtilsTaskTool aiAgentUtilsTaskTool = new AiAgentUtilsTaskTool(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, List.of(), List.of());

        MultipleConnectionsToolCallbackProviderFunction taskToolFunction =
            aiAgentUtilsTaskTool.clusterElementDefinition.getElement();

        ToolCallbackProvider toolCallbackProvider = taskToolFunction.apply(
            MockParametersFactory.create(Map.of()), MockParametersFactory.create(Map.of()),
            MockParametersFactory.create(Map.of("clusterElements", Map.of("subagent", List.of(subagentElementMap)))),
            Map.of(), actionContext);

        return toolCallbackProvider.getToolCallbacks()[0];
    }

    private static final class QuestionAskingChatModel implements ChatModel {

        private static final String TOOL_INPUT = """
            {
              "questions": [
                {
                  "question": "Which library should we use?",
                  "header": "Library",
                  "options": [
                    {"label": "Alpha", "description": "Use alpha"},
                    {"label": "Beta", "description": "Use beta"}
                  ],
                  "multiSelect": false
                }
              ]
            }
            """;

        private final List<String> toolResults = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();

            if (messages.getLast() instanceof ToolResponseMessage toolResponseMessage) {
                for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                    toolResults.add(toolResponse.responseData());
                }

                return new ChatResponse(List.of(new Generation(new AssistantMessage("done without asking"))));
            }

            AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call-1", "function", "AskUserQuestionTool", TOOL_INPUT);

            return new ChatResponse(
                List.of(
                    new Generation(
                        AssistantMessage.builder()
                            .content("")
                            .toolCalls(List.of(toolCall))
                            .build())));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }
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
