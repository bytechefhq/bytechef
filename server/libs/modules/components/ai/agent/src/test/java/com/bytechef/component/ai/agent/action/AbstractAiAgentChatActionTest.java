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

package com.bytechef.component.ai.agent.action;

import static com.bytechef.component.ai.llm.constant.LLMConstants.SUBAGENT_CONVERSATION_ID;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.RESPONSE_PROMPT;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;
import com.bytechef.component.ai.agent.action.event.listener.ToolExecutionListener;
import com.bytechef.component.ai.agent.tool.AgentToolSuspension;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.DeferredToolCallReplay;
import com.bytechef.component.ai.agent.tool.PendingToolCall;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsApprovalToolGate;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsAskUserQuestionTool;
import com.bytechef.component.ai.llm.advisor.CodeFenceStrippingAdvisor;
import com.bytechef.component.ai.llm.advisor.JsonSchemaValidationAdvisor;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.ai.llm.util.ModelUtils;
import com.bytechef.component.approval.cluster.tool.RequestApprovalApprovalTool;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.GateDecision;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.tool.QuestionSuspension;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.AgentSubflowMessages;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallScope;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementFailureAttributingAdvisor;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.SessionConversationHistoryReader;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Supplier;
import org.assertj.core.groups.Tuple;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.DefaultChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.api.BaseChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AbstractAiAgentChatActionTest {

    private static final String MCP_TOOL_NAME = "create_page";
    private static final String QUESTION_TOOL_NAME = "askUserQuestion";
    private static final String SEND_EMAIL_TOOL_NAME = "sendEmail";
    private static final long TOOL_CALL_JOB_ID = 6333L;
    private static final long TOOL_CALL_TASK_EXECUTION_ID = 63331L;

    private static final String TOOL_LOOP_CONVERSATION_ID = "tool-loop-conversation";

    @Mock
    private AiAgentToolFacade aiAgentToolFacade;

    @Mock
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Mock
    private ToolCallingManager toolCallingManager;

    private List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of();

    @Test
    void testChatMemoryToolExecutionNotifiesToolExecutionListener() {
        ToolCallback conversationSearchToolCallback = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder()
                    .name("conversation_search")
                    .description("Search the conversation")
                    .inputSchema("{}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return "[{\"text\":\"My dog is called Pixel.\"}]";
            }
        };

        ChatMemoryFunction.Result chatMemoryResult = new ChatMemoryFunction.Result(
            mock(BaseAdvisor.class), conversationId -> List.of(), List.of(conversationSearchToolCallback), false);
        List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

        List<ToolCallback> toolCallbacks = AbstractAiAgentChatAction.concatToolCallbacks(
            List.of(), Optional.of(chatMemoryResult), toolExecutionEvents::add, mock(ActionContext.class));

        ToolCallback toolCallback = toolCallbacks.getFirst();

        toolCallback.call("{\"query\":\"Pixel\"}");

        assertThat(toolExecutionEvents)
            .singleElement()
            .satisfies(toolExecutionEvent -> {
                assertThat(toolExecutionEvent.toolName()).isEqualTo("conversation_search");
                assertThat(toolExecutionEvent.inputs()).containsEntry("query", "Pixel");
            });
    }

    @Test
    void testGetChatClientRequestSpecWithNullParameterValues() throws Exception {
        HashMap<String, Object> inputParamsMap = new HashMap<>();

        inputParamsMap.put("key1", "value1");
        inputParamsMap.put("nullableKey", null);

        Parameters inputParameters = MockParametersFactory.create(inputParamsMap);

        HashMap<String, Object> clusterElementParams = new HashMap<>();

        clusterElementParams.put("model", "gpt-4o");
        clusterElementParams.put("conversationId", "sampleConversationId");
        clusterElementParams.put("nullableParam", null);

        Map<String, Object> modelElement = new HashMap<>();

        modelElement.put("name", "model_1");
        modelElement.put("type", "testComponent/v1/testModel");
        modelElement.put("parameters", clusterElementParams);

        Map<String, Object> chatMemoryElement = new HashMap<>();

        chatMemoryElement.put("name", "chatMemory_1");
        chatMemoryElement.put("type", "testComponent/v1/testChatMemory");
        chatMemoryElement.put("parameters", clusterElementParams);

        Parameters extensions = MockParametersFactory.create(
            Map.of("clusterElements", Map.of("model", modelElement, "chatMemory", chatMemoryElement)));

        ModelFunction modelFunction = mock(ModelFunction.class);
        ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

        ChatModel chatModel = mock(ChatModel.class);
        BaseChatMemoryAdvisor chatMemoryAdvisor = mock(BaseChatMemoryAdvisor.class);
        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(chatMemoryAdvisor, null);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);
        when(chatMemoryFunction.apply(any(), any(), any(), any(), any())).thenReturn(chatMemoryResult);

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);

        Map<String, ComponentConnection> connectionParameters = Map.of("model_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertDoesNotThrow(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext));
        }
    }

    @Test
    void testMissingModelIsReportedInPlainWords() {
        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        Parameters extensions = MockParametersFactory.create(Map.of("clusterElements", Map.of()));

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(() -> action.getChatClientRequestSpec(
                MockParametersFactory.create(Map.of()), Map.of(), extensions, null, mock(ActionContextAware.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("The AI agent has no model. Select a model and try again.");
        }
    }

    @Test
    void testModelWithoutConnectionIsReportedInPlainWords() {
        Parameters extensions = MockParametersFactory.create(
            Map.of("clusterElements", Map.of("model", buildModelElement())));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(() -> action.getChatClientRequestSpec(
                MockParametersFactory.create(Map.of()), Map.of(), extensions, null, mock(ActionContextAware.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'testComponent' has no connection");
        }
    }

    @Test
    void testMultipleCheckForViolationsRejectedAtAdvisorBuild() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();
        Map<String, Object> checkForViolationsA = buildGuardrailElement(
            "checkForViolationsA", "checkForViolations/v1/checkForViolations");
        Map<String, Object> checkForViolationsB = buildGuardrailElement(
            "checkForViolationsB", "checkForViolations/v1/checkForViolations");

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", modelElement,
                    "guardrails", List.of(checkForViolationsA, checkForViolationsB))));

        stubModelLookup();

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = Map.of("model_1", componentConnection);
        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Multiple CheckForViolations");
        }
    }

    @Test
    void testMultipleSanitizeTextRejectedAtAdvisorBuild() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();
        Map<String, Object> sanitizeTextA = buildGuardrailElement(
            "sanitizeTextA", "sanitizeText/v1/sanitizeText");
        Map<String, Object> sanitizeTextB = buildGuardrailElement(
            "sanitizeTextB", "sanitizeText/v1/sanitizeText");

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", modelElement,
                    "guardrails", List.of(sanitizeTextA, sanitizeTextB))));

        stubModelLookup();

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = Map.of("model_1", componentConnection);
        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Multiple SanitizeText");
        }
    }

    @Test
    void testSingleCheckForViolationsAndSingleSanitizeTextAccepted() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();
        Map<String, Object> checkForViolations = buildGuardrailElement(
            "checkForViolations_1", "checkForViolations/v1/checkForViolations");
        Map<String, Object> sanitizeText = buildGuardrailElement(
            "sanitizeText_1", "sanitizeText/v1/sanitizeText");

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", modelElement,
                    "guardrails", List.of(checkForViolations, sanitizeText))));

        ModelFunction modelFunction = mock(ModelFunction.class);
        ChatModel chatModel = mock(ChatModel.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);

        com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction guardrailsFunction = mock(
            com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction.class);
        Advisor advisor = mock(Advisor.class);

        when(
            clusterElementDefinitionService.<com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction>getClusterElement(
                eq("checkForViolations"), eq(1), eq("checkForViolations")))
                    .thenReturn(guardrailsFunction);
        when(
            clusterElementDefinitionService.<com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction>getClusterElement(
                eq("sanitizeText"), eq(1), eq("sanitizeText")))
                    .thenReturn(guardrailsFunction);
        when(guardrailsFunction.apply(any(), any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(advisor);

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = new HashMap<>();

        connectionParameters.put("model_1", componentConnection);
        connectionParameters.put("checkForViolations_1", componentConnection);
        connectionParameters.put("sanitizeText_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertDoesNotThrow(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext));
        }

        assertThat(advisor).isNotNull();
    }

    @Test
    void testGuardrailAdvisorBuildFailureInvokesContextLog() throws Exception {
        // Pins the Context-threading promise from commit ee185584cf5: when a cluster element fails to initialize,
        // the error path MUST go through ActionContext.log(...) rather than raw SLF4J, so tenant-aware structured
        // logging captures the failure. A refactor dropping context.log for raw SLF4J would otherwise pass CI.
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();
        Map<String, Object> guardrailElement = buildGuardrailElement(
            "checkForViolations_1", "checkForViolations/v1/checkForViolations");

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", modelElement,
                    "guardrails", List.of(guardrailElement))));

        stubModelLookup();

        com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction guardrailsFunction = mock(
            com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction.class);

        when(
            clusterElementDefinitionService.<com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction>getClusterElement(
                eq("checkForViolations"), eq(1), eq("checkForViolations")))
                    .thenReturn(guardrailsFunction);
        when(guardrailsFunction.apply(any(), any(), any(), any(), any(), any(), any(), any()))
            .thenThrow(new RuntimeException("simulated guardrail init failure"));

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = new HashMap<>();

        connectionParameters.put("model_1", componentConnection);
        connectionParameters.put("checkForViolations_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("guardrails");
        }

        verify(actionContext, org.mockito.Mockito.atLeastOnce()).log(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGuardrailHistoryLoadFailureFailsTheRequest() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();

        Map<String, Object> chatMemoryParameters = new HashMap<>();

        chatMemoryParameters.put("conversationId", "test-conversation");

        Map<String, Object> chatMemoryElement = new HashMap<>();

        chatMemoryElement.put("name", "chatMemory_1");
        chatMemoryElement.put("type", "testComponent/v1/testChatMemory");
        chatMemoryElement.put("parameters", chatMemoryParameters);

        Map<String, Object> guardrailElement = buildGuardrailElement(
            "checkForViolations_1", "checkForViolations/v1/checkForViolations");

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", modelElement,
                    "chatMemory", chatMemoryElement,
                    "guardrails", List.of(guardrailElement))));

        stubModelLookup();

        ChatMemory failingChatMemory = mock(ChatMemory.class);

        when(failingChatMemory.get("test-conversation")).thenThrow(new IllegalStateException("memory backend down"));

        ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);
        when(chatMemoryFunction.apply(any(), any(), any(), any(), any()))
            .thenReturn(
                ChatMemoryFunction.Result.of(
                    MessageChatMemoryAdvisor.builder(failingChatMemory)
                        .build(),
                    failingChatMemory));

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", componentConnection,
            "chatMemory_1", componentConnection,
            "checkForViolations_1", componentConnection);

        ActionContext actionContext = mock(ActionContext.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertThatThrownBy(
                () -> action.getChatClientRequestSpec(
                    inputParameters, connectionParameters, extensions, null, actionContext))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage(
                            "Failed to load conversation history for guardrails, conversationId=test-conversation")
                        .hasRootCauseMessage("memory backend down");
        }

        verify(clusterElementDefinitionService, never()).getClusterElement(
            eq("checkForViolations"), anyInt(), anyString());

        ArgumentCaptor<Context.ContextConsumer<Context.Log>> logConsumerCaptor = ArgumentCaptor.forClass(
            Context.ContextConsumer.class);

        verify(actionContext, org.mockito.Mockito.atLeastOnce()).log(logConsumerCaptor.capture());

        Context.Log log = mock(Context.Log.class);

        for (Context.ContextConsumer<Context.Log> logConsumer : logConsumerCaptor.getAllValues()) {
            logConsumer.accept(log);
        }

        verify(log).error(
            eq("Failed to load conversation history for guardrails, conversationId=test-conversation"),
            any(IllegalStateException.class));
    }

    @Test
    void testNoGuardrailsConfiguredRunsModelChainWithoutAddingAdvisor() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of("model", modelElement)));

        stubModelLookup();

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = new HashMap<>();

        connectionParameters.put("model_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            assertDoesNotThrow(() -> action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext));
        }

        verify(clusterElementDefinitionService,
            never()).<com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction>getClusterElement(
                eq("checkForViolations"), anyInt(), anyString());
        verify(clusterElementDefinitionService,
            never()).<com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction>getClusterElement(
                eq("sanitizeText"), anyInt(), anyString());
    }

    @Test
    void testChatMemoryAdvisorOrderedUpstreamOfToolCallingAdvisor() throws Exception {
        // Spring AI 2.0.0-RC1 default ordering: ChatMemoryAdvisor (DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER,
        // MIN+200) runs upstream of ToolCallingAdvisor (DEFAULT_ORDER, MIN+300), so memory wraps the whole
        // tool-call loop — persisted history is applied once before the loop and only the final assistant
        // message is written back. Validity inside the loop comes from ToolCallingAdvisor retaining the
        // (assistant-with-tool_calls, toolResultMsg) pairs in its own in-loop history
        // (conversationHistoryEnabled defaults to true), so OpenAI never sees an orphaned tool result. This
        // test pins the default composition so a future bump that changes it surfaces at the dependency PR.
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();

        Map<String, Object> chatMemoryParameters = new HashMap<>();
        chatMemoryParameters.put("conversationId", "test-conversation");

        Map<String, Object> chatMemoryElement = new HashMap<>();
        chatMemoryElement.put("name", "chatMemory_1");
        chatMemoryElement.put("type", "testComponent/v1/testChatMemory");
        chatMemoryElement.put("parameters", chatMemoryParameters);

        Parameters extensions = MockParametersFactory.create(
            Map.of("clusterElements", Map.of("model", modelElement, "chatMemory", chatMemoryElement)));

        // stubModelLookup() is invoked for its side effect of wiring the cluster-element model resolution;
        // the returned ChatModel handle is no longer needed now that getOptions() is not stubbed.
        stubModelLookup();

        ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);

        // Build the chat-memory advisor exactly as the production chat-memory components do
        // (default order via the builder), so the assertion catches regressions in any of them.
        ChatMemory chatMemory = mock(ChatMemory.class);

        MessageChatMemoryAdvisor productionStyleChatMemoryAdvisor = MessageChatMemoryAdvisor
            .builder(chatMemory)
            .build();

        when(chatMemoryFunction.apply(any(), any(), any(), any(), any()))
            .thenReturn(ChatMemoryFunction.Result.of(productionStyleChatMemoryAdvisor, null));

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", componentConnection,
            "chatMemory_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            ChatClient.ChatClientRequestSpec spec = action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext);

            List<Advisor> advisors = ((DefaultChatClient.DefaultChatClientRequestSpec) spec).getAdvisors();

            Advisor toolCallAdvisor = advisors.stream()
                .filter(ToolCallingAdvisor.class::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError("ToolCallingAdvisor missing from advisor chain"));

            Advisor chatMemoryAdvisor = advisors.stream()
                .filter(AbstractAiAgentChatActionTest::isChatMemoryAdvisor)
                .findFirst()
                .orElseThrow(() -> new AssertionError("ChatMemoryAdvisor missing from advisor chain"));

            assertThat(chatMemoryAdvisor.getOrder())
                .as(
                    "Spring AI RC1 default ordering places ChatMemoryAdvisor upstream of ToolCallingAdvisor; " +
                        "ToolCallingAdvisor's own in-loop history (conversationHistoryEnabled=true) is what " +
                        "keeps each tool-call iteration valid, not advisor ordering.")
                .isLessThan(toolCallAdvisor.getOrder());
        }
    }

    @Test
    void testSupportingChatMemoryAdvisorOrderedInsideToolCallingAdvisor() throws Exception {
        Parameters inputParameters = MockParametersFactory.create(Map.of());

        Map<String, Object> modelElement = buildModelElement();

        Map<String, Object> chatMemoryParameters = new HashMap<>();
        chatMemoryParameters.put("conversationId", "test-conversation");

        Map<String, Object> chatMemoryElement = new HashMap<>();
        chatMemoryElement.put("name", "chatMemory_1");
        chatMemoryElement.put("type", "testComponent/v1/testChatMemory");
        chatMemoryElement.put("parameters", chatMemoryParameters);

        Parameters extensions = MockParametersFactory.create(
            Map.of("clusterElements", Map.of("model", modelElement, "chatMemory", chatMemoryElement)));

        stubModelLookup();

        ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);

        MessageChatMemoryAdvisor insideLoopChatMemoryAdvisor = MessageChatMemoryAdvisor
            .builder(mock(ChatMemory.class))
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .build();

        when(chatMemoryFunction.apply(any(), any(), any(), any(), any()))
            .thenReturn(
                ChatMemoryFunction.Result.persistingToolMessages(
                    insideLoopChatMemoryAdvisor, conversationId -> List.of(), List.of()));

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);
        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", componentConnection,
            "chatMemory_1", componentConnection);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            ChatClient.ChatClientRequestSpec spec = action.getChatClientRequestSpec(
                inputParameters, connectionParameters, extensions, null, actionContext);

            List<Advisor> advisors = ((DefaultChatClient.DefaultChatClientRequestSpec) spec).getAdvisors();

            ToolCallingAdvisor toolCallAdvisor = findToolCallAdvisor(advisors);

            Advisor chatMemoryAdvisor = advisors.stream()
                .filter(AbstractAiAgentChatActionTest::isChatMemoryAdvisor)
                .findFirst()
                .orElseThrow(() -> new AssertionError("ChatMemoryAdvisor missing from advisor chain"));

            assertThat(chatMemoryAdvisor.getOrder())
                .as(
                    "A memory type declaring supportsToolMessagePersistence must run inside the tool loop " +
                        "(order > ToolCallingAdvisor.DEFAULT_ORDER) so it captures the full tool transcript.")
                .isGreaterThan(toolCallAdvisor.getOrder());

            assertThat(readConversationHistoryEnabled(toolCallAdvisor))
                .as(
                    "When memory persists tool messages inside the loop, ToolCallingAdvisor.disableInternal" +
                        "ConversationHistory() must be applied so the transcript is not written twice.")
                .isFalse();
        }
    }

    @Test
    void testSupportingChatMemoryPersistsOneToolTranscriptDuringAToolLoop() throws Exception {
        SessionService sessionService = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder()
                .build())
            .build();

        SessionMemoryAdvisor sessionMemoryAdvisor = SessionMemoryAdvisor.builder(sessionService)
            .defaultUserId("user-1")
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .build();

        ToolLoopChatModel toolLoopChatModel = new ToolLoopChatModel();

        ChatResponse chatResponse = runToolLoop(
            toolLoopChatModel,
            ChatMemoryFunction.Result.persistingToolMessages(
                sessionMemoryAdvisor, new SessionConversationHistoryReader(sessionService),
                List.of(echoToolCallback())));

        assertThat(Objects.requireNonNull(chatResponse.getResult())
            .getOutput()
            .getText()).isEqualTo("done");

        List<Message> persistedMessages = sessionService.getMessages(TOOL_LOOP_CONVERSATION_ID);

        assertThat(persistedMessages)
            .as("a supporting memory must persist the tool response exactly once")
            .filteredOn(ToolResponseMessage.class::isInstance)
            .hasSize(1);
        assertThat(persistedMessages)
            .as("a supporting memory must persist the tool call exactly once")
            .filteredOn(AbstractAiAgentChatActionTest::isToolCallMessage)
            .hasSize(1);

        assertSingleToolTranscriptSentToModel(toolLoopChatModel.getPrompts());
    }

    @Test
    void testResumedTurnWithSupportingChatMemoryKeepsTheToolTranscriptComplete() throws Exception {
        SessionService sessionService = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder()
                .build())
            .build();

        UserMessage userMessage = new UserMessage("ask me");
        AssistantMessage questionToolCallMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "askUserQuestion", "{}")))
            .build();

        sessionService.create(CreateSessionRequest.builder()
            .id(TOOL_LOOP_CONVERSATION_ID)
            .userId("user-1")
            .build());
        sessionService.appendEvent(SessionEvent.builder()
            .sessionId(TOOL_LOOP_CONVERSATION_ID)
            .message(userMessage)
            .build());
        sessionService.appendEvent(SessionEvent.builder()
            .sessionId(TOOL_LOOP_CONVERSATION_ID)
            .message(questionToolCallMessage)
            .build());

        SessionMemoryAdvisor sessionMemoryAdvisor = SessionMemoryAdvisor.builder(sessionService)
            .defaultUserId("user-1")
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .build();

        ResumedToolLoopChatModel resumedToolLoopChatModel = new ResumedToolLoopChatModel();

        List<Message> resumedConversation = List.of(
            userMessage, questionToolCallMessage,
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call-1", "askUserQuestion", "{\"answer\":\"blue\"}")))
                .build());

        ChatResponse chatResponse = runToolLoop(
            resumedToolLoopChatModel,
            ChatMemoryFunction.Result.persistingToolMessages(
                sessionMemoryAdvisor, new SessionConversationHistoryReader(sessionService),
                List.of(echoToolCallback())),
            resumedConversation, true);

        assertThat(Objects.requireNonNull(chatResponse.getResult())
            .getOutput()
            .getText()).isEqualTo("done");

        List<Prompt> prompts = resumedToolLoopChatModel.getPrompts();

        assertThat(prompts)
            .as("the resumed turn calls one more tool, then answers")
            .hasSize(2);

        for (Prompt prompt : prompts) {
            List<Message> instructions = prompt.getInstructions();

            assertThat(instructions)
                .as("every model call of the resumed turn carries the user turn exactly once")
                .filteredOn(UserMessage.class::isInstance)
                .hasSize(1);
            assertThat(instructions)
                .as("every tool call sent to the model has its tool response")
                .filteredOn(AbstractAiAgentChatActionTest::isToolCallMessage)
                .hasSameSizeAs(
                    instructions.stream()
                        .filter(ToolResponseMessage.class::isInstance)
                        .toList());
        }

        assertThat(prompts.get(1)
            .getInstructions())
                .as("the second model call carries both tool exchanges")
                .filteredOn(ToolResponseMessage.class::isInstance)
                .hasSize(2);

        List<Message> persistedMessages = sessionService.getMessages(TOOL_LOOP_CONVERSATION_ID);

        assertThat(persistedMessages)
            .as("the session keeps the user turn once")
            .filteredOn(UserMessage.class::isInstance)
            .hasSize(1);
        assertThat(persistedMessages)
            .as("the session keeps both tool calls once")
            .filteredOn(AbstractAiAgentChatActionTest::isToolCallMessage)
            .hasSize(2);
        assertThat(persistedMessages)
            .as("the session keeps the answer to the question and the second tool response")
            .filteredOn(ToolResponseMessage.class::isInstance)
            .hasSize(2);
        assertThat(persistedMessages.getLast()
            .getText()).isEqualTo("done");
    }

    @Test
    void testNonSupportingChatMemoryKeepsTheToolTranscriptOutsideMemory() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .build();

        ToolLoopChatModel toolLoopChatModel = new ToolLoopChatModel();

        runToolLoop(
            toolLoopChatModel,
            new ChatMemoryFunction.Result(
                MessageChatMemoryAdvisor.builder(chatMemory)
                    .build(),
                chatMemory::get, List.of(echoToolCallback()), false));

        assertThat(chatMemory.get(TOOL_LOOP_CONVERSATION_ID))
            .as("an outside-the-loop memory records only the user/assistant exchange")
            .noneMatch(ToolResponseMessage.class::isInstance);

        assertSingleToolTranscriptSentToModel(toolLoopChatModel.getPrompts());
    }

    @Test
    void testToolMessagePersistenceAdvisorOrderIsInsideToolLoop() {
        ToolCallingAdvisor toolCallingAdvisor = ToolCallingAdvisor.builder()
            .build();

        assertThat(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .as("TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER must be greater than ToolCallingAdvisor.DEFAULT_ORDER")
            .isGreaterThan(toolCallingAdvisor.getOrder());
    }

    @Test
    void testSpringAiDefaultOrdersComposeCorrectly() {
        // Safety net for Spring AI version bumps. Our chat-memory components and AbstractAiAgentChatAction
        // both rely on Spring AI's builder defaults (no explicit .order(...) / .advisorOrder(...) calls).
        // As of 2.0.0-RC1 those defaults place ChatMemoryAdvisor (MIN+200) upstream of ToolCallingAdvisor
        // (MIN+300). If a future bump changes this relationship, the regression surfaces at the
        // dependency-bump PR rather than in production.
        ToolCallingAdvisor toolCallingAdvisor = ToolCallingAdvisor.builder()
            .build();

        MessageChatMemoryAdvisor chatMemoryAdvisor = MessageChatMemoryAdvisor
            .builder(mock(ChatMemory.class))
            .build();

        assertThat(chatMemoryAdvisor.getOrder())
            .as("Spring AI default ordering must keep ChatMemoryAdvisor upstream of ToolCallingAdvisor")
            .isLessThan(toolCallingAdvisor.getOrder());
    }

    @Test
    void testStructuredOutputAdvisorsOrderedInsideToolCallingAdvisor() {
        // JsonSchemaValidationAdvisor must sit inside ToolCallingAdvisor so a validation retry repeats only the final
        // answer, never the tool calls, and CodeFenceStrippingAdvisor must sit inside the validation so every attempt
        // is unwrapped before it is validated.
        ToolCallingAdvisor toolCallingAdvisor = ToolCallingAdvisor.builder()
            .build();

        JsonSchemaValidationAdvisor jsonSchemaValidationAdvisor = new JsonSchemaValidationAdvisor(
            "{\"type\":\"object\"}");

        assertThat(toolCallingAdvisor.getOrder()).isLessThan(jsonSchemaValidationAdvisor.getOrder());
        assertThat(jsonSchemaValidationAdvisor.getOrder()).isLessThan(new CodeFenceStrippingAdvisor().getOrder());
    }

    @Test
    void testApplyStructuredOutputValidationAddsAdvisorForJsonResponseFormat() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of(
                "response",
                Map.of(
                    "responseFormat", "JSON",
                    "responseSchema", "{\"type\":\"object\",\"properties\":{\"answer\":{\"type\":\"string\"}}}")));

        ActionContext context = mock(ActionContext.class);
        Context.Json json = mock(Context.Json.class);

        Map<String, Object> schemaMap = new LinkedHashMap<>();

        schemaMap.put("type", "object");
        schemaMap.put("properties", Map.of("answer", Map.of("type", "string")));

        when(json.readMap(anyString(), eq(Object.class))).thenReturn(schemaMap);
        when(json.write(any())).thenReturn(
            "{\"type\":\"object\",\"properties\":{\"answer\":{\"type\":\"string\"}}," +
                "\"required\":[\"answer\"],\"additionalProperties\":false}");
        when(context.json(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.Json, Object> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(json);
        });

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = ChatClient.builder(mock(ChatModel.class))
            .build()
            .prompt();

        AbstractAiAgentChatAction.applyStructuredOutputValidation(chatClientRequestSpec, inputParameters, context);

        List<Advisor> advisors =
            ((DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec).getAdvisors();

        assertThat(advisors).anyMatch(JsonSchemaValidationAdvisor.class::isInstance);
        assertThat(advisors).anyMatch(CodeFenceStrippingAdvisor.class::isInstance);
    }

    @Test
    void testApplyStructuredOutputValidationSkipsAdvisorForTextResponseFormat() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of("response", Map.of("responseFormat", "TEXT")));

        ActionContext context = mock(ActionContext.class);

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = ChatClient.builder(mock(ChatModel.class))
            .build()
            .prompt();

        AbstractAiAgentChatAction.applyStructuredOutputValidation(chatClientRequestSpec, inputParameters, context);

        List<Advisor> advisors =
            ((DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec).getAdvisors();

        assertThat(advisors).noneMatch(JsonSchemaValidationAdvisor.class::isInstance);
        assertThat(advisors).noneMatch(CodeFenceStrippingAdvisor.class::isInstance);

        // No JSON schema is read for a TEXT response, so the converter (and therefore context.json) is never touched.
        verifyNoInteractions(context);
    }

    private static Map<String, Object> buildModelElement() {
        HashMap<String, Object> modelParams = new HashMap<>();
        modelParams.put("model", "gpt-4o");

        Map<String, Object> modelElement = new HashMap<>();
        modelElement.put("name", "model_1");
        modelElement.put("type", "testComponent/v1/testModel");
        modelElement.put("parameters", modelParams);

        return modelElement;
    }

    @Test
    void testGetAdvisorsIncludesToolCallAdvisorWithDefaultConversationHistoryWhenNoChatMemory() {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            Map.of("clusterElements", Map.of("model", buildModelClusterElement())));

        ChatModel chatModel = mock(ChatModel.class);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        List<Advisor> advisors = action.getAdvisors(
            clusterElementMap, Map.of(), chatModel, actionContext, Optional.empty(), null);

        ToolCallingAdvisor toolCallAdvisor = findToolCallAdvisor(advisors);

        assertThat(toolCallAdvisor).isNotNull();
        assertThat(advisors).noneMatch(BaseChatMemoryAdvisor.class::isInstance);
        assertThat(advisors).noneMatch(BlankReplySkippingChatMemoryAdvisor.class::isInstance);
        assertThat(readConversationHistoryEnabled(toolCallAdvisor)).isTrue();
    }

    @Test
    void testGetAdvisorsAddsChatMemoryBeforeToolCallAdvisor() throws Exception {
        Map<String, Object> chatMemoryElement = new HashMap<>();

        chatMemoryElement.put("name", "memory_1");
        chatMemoryElement.put("type", "memoryComponent/v1/memoryElement");
        chatMemoryElement.put("parameters", Map.of());

        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            Map.of(
                "clusterElements",
                Map.of("model", buildModelClusterElement(), "chatMemory", chatMemoryElement)));

        BaseChatMemoryAdvisor chatMemoryAdvisor = mock(BaseChatMemoryAdvisor.class);

        Optional<ChatMemoryFunction.Result> chatMemoryResult =
            Optional.of(ChatMemoryFunction.Result.of(chatMemoryAdvisor, null));

        ComponentConnection memoryConnection = new ComponentConnection(
            "memoryComponent", 1, 2L, Map.of(), null);

        Map<String, ComponentConnection> connectionParameters = Map.of("memory_1", memoryConnection);
        ActionContextAware actionContext = mock(ActionContextAware.class);

        ChatModel chatModel = mock(ChatModel.class);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        List<Advisor> advisors = action.getAdvisors(
            clusterElementMap, connectionParameters, chatModel, actionContext, chatMemoryResult, null);

        Advisor wrappedChatMemoryAdvisor = advisors.stream()
            .filter(AbstractAiAgentChatActionTest::isChatMemoryAdvisor)
            .findFirst()
            .orElseThrow(() -> new AssertionError("ChatMemoryAdvisor missing from advisor chain"));

        int chatMemoryIndex = advisors.indexOf(wrappedChatMemoryAdvisor);
        ToolCallingAdvisor toolCallAdvisor = findToolCallAdvisor(advisors);
        int toolCallIndex = advisors.indexOf(toolCallAdvisor);

        assertThat(chatMemoryIndex).isGreaterThanOrEqualTo(0);
        assertThat(toolCallIndex).isGreaterThan(chatMemoryIndex);

        // With ChatMemoryAdvisor now upstream of the tool loop (RC1 defaults), ToolCallingAdvisor keeps its
        // internal in-loop history enabled — the former disableInternalConversationHistory() workaround is gone.
        assertThat(readConversationHistoryEnabled(toolCallAdvisor)).isTrue();
    }

    @Test
    void testAiAgentToolGetsConversationScopedUnderTheParentConversation() throws Exception {
        buildChatClientRequestSpec(
            Map.of(), "parent-conversation", buildToolClusterElement("aiAgent_2", "aiAgent/v1/aiAgent"));

        assertThat(captureSubagentConversationId()).isEqualTo("parent-conversation:aiAgent_2");

        ClusterElement toolClusterElement = captureToolClusterElement();

        Map<String, Object> toolParameters = new HashMap<>(toolClusterElement.getParameters());

        assertThat(toolParameters)
            .doesNotContainKey(SUBAGENT_CONVERSATION_ID)
            .containsEntry("prompt", "Research the topic");
    }

    @Test
    void testParentConversationIdContainingFromAiReachesTheSubagentOutsideTheToolParameters() throws Exception {
        String parentConversationId = "fromAi('x') != null ? 'a' : 'b'";

        buildChatClientRequestSpec(
            Map.of(), parentConversationId, buildToolClusterElement("aiAgent_2", "aiAgent/v1/aiAgent"));

        assertThat(captureSubagentConversationId()).isEqualTo(parentConversationId + ":aiAgent_2");

        ClusterElement toolClusterElement = captureToolClusterElement();

        assertThat(toolClusterElement.getParameters()).doesNotContainKey(SUBAGENT_CONVERSATION_ID);
    }

    @Test
    void testOtherMultipleConnectionsToolsDoNotGetASubagentConversation() throws Exception {
        buildChatClientRequestSpec(
            Map.of(), "parent-conversation", buildToolClusterElement("otherTool_1", "otherComponent/v1/otherTool"));

        assertThat(captureSubagentConversationId()).isNull();

        ClusterElement toolClusterElement = captureToolClusterElement();

        assertThat(toolClusterElement.getParameters()).doesNotContainKey(SUBAGENT_CONVERSATION_ID);
    }

    @Test
    void testAiAgentToolKeepsItsOwnConversationWhenTheParentHasNoChatMemory() throws Exception {
        buildChatClientRequestSpec(Map.of(), null, buildToolClusterElement("aiAgent_2", "aiAgent/v1/aiAgent"));

        assertThat(captureSubagentConversationId()).isNull();

        ClusterElement toolClusterElement = captureToolClusterElement();

        assertThat(toolClusterElement.getParameters()).doesNotContainKey(SUBAGENT_CONVERSATION_ID);
    }

    @Test
    void testSubagentConversationReplacesTheChatMemoryConversation() throws Exception {
        ChatClient.ChatClientRequestSpec chatClientRequestSpec = buildChatClientRequestSpec(
            Map.of(SUBAGENT_CONVERSATION_ID, "parent-conversation:aiAgent_2"), "own-conversation", null);

        DefaultChatClient.DefaultChatClientRequestSpec defaultChatClientRequestSpec =
            (DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec;

        assertThat(defaultChatClientRequestSpec.getAdvisorParams())
            .containsEntry(ChatMemory.CONVERSATION_ID, "parent-conversation:aiAgent_2");
    }

    @Test
    void testConversationWithoutAScopeKeepsItsId() {
        assertThat(resolveConversationId(Map.of("conversationId", "customer-42"), 1L, true)).isEqualTo("customer-42");
    }

    @Test
    void testScopedConversationIsSeparatePerAgentEnvironmentAndTestRun() {
        assertThat(resolveConversationId(scopedParameters("agent-1", "customer-42"), 1L, false))
            .isEqualTo("agent-1:1:live:customer-42");
        assertThat(resolveConversationId(scopedParameters("agent-2", "customer-42"), 1L, false))
            .isEqualTo("agent-2:1:live:customer-42");
        assertThat(resolveConversationId(scopedParameters("agent-1", "customer-42"), 2L, false))
            .isEqualTo("agent-1:2:live:customer-42");
        assertThat(resolveConversationId(scopedParameters("agent-1", "customer-42"), 1L, true))
            .isEqualTo("agent-1:1:test:customer-42");
    }

    @Test
    void testScopedConversationWithALongIdFitsTheMemoryStores() {
        String conversationId = "c".repeat(255);

        String scopedConversationId = resolveConversationId(scopedParameters("agent-1", conversationId), 1L, false);

        assertThat(scopedConversationId)
            .startsWith("agent-1:1:live:")
            .hasSizeLessThanOrEqualTo(255)
            .isEqualTo(resolveConversationId(scopedParameters("agent-1", conversationId), 1L, false))
            .isNotEqualTo(resolveConversationId(scopedParameters("agent-1", conversationId + "d"), 1L, false));
    }

    @Test
    void testChatMemoryWithoutToolCallbacksKeepsTheConversationOutOfTheToolContext() throws Exception {
        ChatClient.ChatClientRequestSpec chatClientRequestSpec = buildChatClientRequestSpec(
            Map.of(), "own-conversation", buildToolClusterElement("otherTool_1", "otherComponent/v1/otherTool"));

        DefaultChatClient.DefaultChatClientRequestSpec defaultChatClientRequestSpec =
            (DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec;

        assertThat(defaultChatClientRequestSpec.getAdvisorParams())
            .containsEntry(ChatMemory.CONVERSATION_ID, "own-conversation");
        assertThat(defaultChatClientRequestSpec.getToolContext()).isEmpty();
    }

    @Test
    void testChatMemoryToolCallbacksGetTheConversationInTheToolContext() throws Exception {
        ChatClient.ChatClientRequestSpec chatClientRequestSpec = buildChatClientRequestSpec(
            Map.of(SUBAGENT_CONVERSATION_ID, "parent-conversation:aiAgent_2"), "own-conversation", null,
            List.of(echoToolCallback()));

        DefaultChatClient.DefaultChatClientRequestSpec defaultChatClientRequestSpec =
            (DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec;

        assertThat(defaultChatClientRequestSpec.getToolContext())
            .containsExactly(Map.entry(ChatMemory.CONVERSATION_ID, "parent-conversation:aiAgent_2"));
    }

    @Test
    void testRefusedChatMemoryToolCallIsNotRun() throws Exception {
        workspaceGuardrailsProviders = List.of((_, _, _) -> Optional.of(new RefusingWorkspaceGuardrails("masked")));

        DefaultChatClient.DefaultChatClientRequestSpec chatClientRequestSpec =
            (DefaultChatClient.DefaultChatClientRequestSpec) buildChatClientRequestSpec(
                Map.of(), "own-conversation", null, List.of(echoToolCallback()));

        ToolCallback toolCallback = findToolCallback(chatClientRequestSpec.getToolCallbacks(), "echo");

        assertThat(toolCallback.call("{\"query\":\"masked\"}")).contains("refused");
    }

    private ChatClient.ChatClientRequestSpec buildChatClientRequestSpec(
        Map<String, Object> inputParameterValues, String chatMemoryConversationId, Map<String, Object> toolElement)
        throws Exception {

        return buildChatClientRequestSpec(inputParameterValues, chatMemoryConversationId, toolElement, List.of());
    }

    private ChatClient.ChatClientRequestSpec buildChatClientRequestSpec(
        Map<String, Object> inputParameterValues, String chatMemoryConversationId, Map<String, Object> toolElement,
        List<ToolCallback> chatMemoryToolCallbacks) throws Exception {

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put("model", buildModelClusterElement());

        stubModelLookup();

        if (chatMemoryConversationId != null) {
            Map<String, Object> chatMemoryElement = new HashMap<>();

            chatMemoryElement.put("name", "chatMemory_1");
            chatMemoryElement.put("type", "testComponent/v1/testChatMemory");
            chatMemoryElement.put("parameters", Map.of("conversationId", chatMemoryConversationId));

            clusterElements.put("chatMemory", chatMemoryElement);

            ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

            when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
                eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);

            ChatMemoryFunction.Result chatMemoryResult;

            if (chatMemoryToolCallbacks.isEmpty()) {
                chatMemoryResult = ChatMemoryFunction.Result.of(mock(BaseChatMemoryAdvisor.class), null);
            } else {
                BaseChatMemoryAdvisor chatMemoryAdvisor = mock(BaseChatMemoryAdvisor.class);

                when(chatMemoryAdvisor.getOrder())
                    .thenReturn(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER);

                chatMemoryResult = ChatMemoryFunction.Result.persistingToolMessages(
                    chatMemoryAdvisor, conversationId -> List.of(), chatMemoryToolCallbacks);
            }

            when(chatMemoryFunction.apply(any(), any(), any(), any(), any())).thenReturn(chatMemoryResult);
        }

        if (toolElement != null) {
            clusterElements.put("tools", List.of(toolElement));

            String[] typeSegments = ((String) toolElement.get("type")).split("/");

            when(clusterElementDefinitionService.<MultipleConnectionsToolFunction>getClusterElement(
                eq(typeSegments[0]), eq(1), eq(typeSegments[2])))
                    .thenReturn(mock(MultipleConnectionsToolFunction.class));
            when(aiAgentToolFacade.getFunctionToolCallback(any(ClusterElement.class), anyMap(), any(), any()))
                .thenReturn(echoToolCallback());
        }

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, workspaceGuardrailsProviders);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            return action.getChatClientRequestSpec(
                MockParametersFactory.create(inputParameterValues), connectionParameters,
                MockParametersFactory.create(Map.of("clusterElements", clusterElements)), null,
                mock(ActionContext.class));
        }
    }

    private static Map<String, Object> scopedParameters(String conversationScope, String conversationId) {
        return Map.of("conversationId", conversationId, "conversationScope", conversationScope);
    }

    private static String resolveConversationId(
        Map<String, Object> chatMemoryParameters, Long environmentId, boolean editorEnvironment) {

        ActionContextAware actionContext = mock(ActionContextAware.class);

        lenient().when(actionContext.getEnvironmentId())
            .thenReturn(environmentId);
        lenient().when(actionContext.isEditorEnvironment())
            .thenReturn(editorEnvironment);

        Map<String, Object> chatMemoryElement = Map.of(
            "name", "chatMemory_1", "type", "testComponent/v1/testChatMemory", "parameters", chatMemoryParameters);

        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            MockParametersFactory.create(Map.of("clusterElements", Map.of("chatMemory", chatMemoryElement))));

        return AbstractAiAgentChatAction.resolveConversationId(
            MockParametersFactory.create(Map.of()),
            clusterElementMap.getClusterElement(ChatMemoryFunction.CHAT_MEMORY), actionContext);
    }

    private ClusterElement captureToolClusterElement() {
        ArgumentCaptor<ClusterElement> clusterElementArgumentCaptor = ArgumentCaptor.forClass(ClusterElement.class);

        verify(aiAgentToolFacade).getFunctionToolCallback(
            clusterElementArgumentCaptor.capture(), anyMap(), any(), any());

        return clusterElementArgumentCaptor.getValue();
    }

    private String captureSubagentConversationId() {
        ArgumentCaptor<String> subagentConversationIdArgumentCaptor = ArgumentCaptor.forClass(String.class);

        verify(aiAgentToolFacade).getFunctionToolCallback(
            any(ClusterElement.class), anyMap(), subagentConversationIdArgumentCaptor.capture(), any());

        return subagentConversationIdArgumentCaptor.getValue();
    }

    private static Map<String, Object> buildToolClusterElement(String workflowNodeName, String type) {
        Map<String, Object> toolElement = new HashMap<>();

        toolElement.put("name", workflowNodeName);
        toolElement.put("type", type);
        toolElement.put("parameters", Map.of("prompt", "Research the topic"));

        return toolElement;
    }

    private static Map<String, Object> buildModelClusterElement() {
        Map<String, Object> modelElement = new HashMap<>();

        modelElement.put("name", "model_1");
        modelElement.put("type", "testComponent/v1/testModel");
        modelElement.put("parameters", Map.of());

        return modelElement;
    }

    private static Map<String, Object> buildGuardrailElement(String workflowNodeName, String type) {
        Map<String, Object> element = new HashMap<>();
        element.put("name", workflowNodeName);
        element.put("type", type);
        element.put("parameters", new HashMap<>());

        return element;
    }

    private ChatModel stubModelLookup() throws Exception {
        ModelFunction modelFunction = mock(ModelFunction.class);
        ChatModel chatModel = mock(ChatModel.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);

        return chatModel;
    }

    private ChatResponse runToolLoop(ChatModel chatModel, ChatMemoryFunction.Result chatMemoryResult)
        throws Exception {

        return runToolLoop(chatModel, chatMemoryResult, List.of(new UserMessage("run the tool")), false);
    }

    private ChatResponse runToolLoop(
        ChatModel chatModel, ChatMemoryFunction.Result chatMemoryResult, List<Message> messages,
        boolean resumedTurn) throws Exception {

        ModelFunction modelFunction = mock(ModelFunction.class);
        ChatMemoryFunction chatMemoryFunction = mock(ChatMemoryFunction.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);
        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);
        when(chatMemoryFunction.apply(any(), any(), any(), any(), any())).thenReturn(chatMemoryResult);

        Parameters extensions = MockParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "model", buildModelElement(),
                    "chatMemory",
                    Map.of(
                        "name", "chatMemory_1",
                        "type", "testComponent/v1/testChatMemory",
                        "parameters", Map.of("conversationId", TOOL_LOOP_CONVERSATION_ID)))));

        ComponentConnection componentConnection = new ComponentConnection(
            "testComponent", 1, 1L, Map.of(), null);

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, ToolCallingManager.builder()
                .build());

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(messages);

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = action.getChatClientRequestSpec(
                MockParametersFactory.create(Map.of()),
                Map.of("model_1", componentConnection, "chatMemory_1", componentConnection), extensions, null,
                mock(ActionContextAware.class), messages, resumedTurn);

            return chatClientRequestSpec.call()
                .chatResponse();
        }
    }

    private static void assertSingleToolTranscriptSentToModel(List<Prompt> prompts) {
        assertThat(prompts)
            .as("one tool call then one final answer")
            .hasSize(2);

        Prompt toolLoopPrompt = prompts.get(1);

        List<Message> instructions = toolLoopPrompt.getInstructions();

        assertThat(instructions)
            .as("the second model call must carry the user turn exactly once")
            .filteredOn(UserMessage.class::isInstance)
            .hasSize(1);
        assertThat(instructions)
            .as("the second model call must carry the tool call exactly once")
            .filteredOn(AbstractAiAgentChatActionTest::isToolCallMessage)
            .hasSize(1);
        assertThat(instructions)
            .as("the second model call must carry the tool response exactly once")
            .filteredOn(ToolResponseMessage.class::isInstance)
            .hasSize(1);
    }

    private static boolean isToolCallMessage(Message message) {
        return message instanceof AssistantMessage assistantMessage && assistantMessage.hasToolCalls();
    }

    private static ToolCallback echoToolCallback() {
        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                    .name("echo")
                    .description("Echoes a fixed value")
                    .inputSchema("{\"type\":\"object\"}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return "echoed";
            }
        };
    }

    private static boolean isChatMemoryAdvisor(Advisor advisor) {
        return advisor instanceof BaseChatMemoryAdvisor || advisor instanceof BlankReplySkippingChatMemoryAdvisor ||
            advisor instanceof ClusterElementFailureAttributingAdvisor;
    }

    private static ToolCallingAdvisor findToolCallAdvisor(List<Advisor> advisors) {
        return advisors.stream()
            .filter(ToolCallingAdvisor.class::isInstance)
            .map(ToolCallingAdvisor.class::cast)
            .findFirst()
            .orElseThrow(() -> new AssertionError("Expected ToolCallingAdvisor in advisor list"));
    }

    private static boolean readConversationHistoryEnabled(ToolCallingAdvisor toolCallAdvisor) {
        try {
            Field field = ToolCallingAdvisor.class.getDeclaredField("conversationHistoryEnabled");

            field.setAccessible(true);

            return field.getBoolean(toolCallAdvisor);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                "Unable to read conversationHistoryEnabled from ToolCallingAdvisor — "
                    + "field name changed in Spring AI?",
                exception);
        }
    }

    private static final class ResumedToolLoopChatModel implements ChatModel {

        private final List<Prompt> prompts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);

            boolean secondToolAnswered = prompt.getInstructions()
                .stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(toolResponseMessage -> toolResponseMessage.getResponses()
                    .stream())
                .anyMatch(toolResponse -> Objects.equals(toolResponse.id(), "call-2"));

            AssistantMessage assistantMessage = secondToolAnswered || prompts.size() >= 3
                ? new AssistantMessage("done")
                : AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall("call-2", "function", "echo", "{}")))
                    .build();

            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        List<Prompt> getPrompts() {
            return prompts;
        }
    }

    private static final class ToolLoopChatModel implements ChatModel {

        private static final int MAX_MODEL_CALLS = 5;

        private final List<Prompt> prompts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);

            boolean toolAnswered = prompt.getInstructions()
                .stream()
                .anyMatch(ToolResponseMessage.class::isInstance);

            AssistantMessage assistantMessage = toolAnswered || prompts.size() >= MAX_MODEL_CALLS
                ? new AssistantMessage("done")
                : AssistantMessage.builder()
                    .content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "echo", "{}")))
                    .build();

            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        List<Prompt> getPrompts() {
            return prompts;
        }
    }

    @Nested
    class ObservableToolCallbackTests {

        @Test
        void testAFailedToolCallIsLoggedAndRethrown() {
            IllegalStateException toolFailure = new IllegalStateException("lookup service unavailable");
            ActionContext context = mock(ActionContext.class);
            Context.Log log = mockLog(context);

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                createFailingToolCallback(toolFailure), new AtomicReference<>(),
                toolExecutionEvent -> {
                    throw new AssertionError("A failed tool call must not be reported as executed");
                },
                context);

            assertThatThrownBy(() -> observableToolCallback.call("{\"customerId\":\"42\"}"))
                .isSameAs(toolFailure);

            ArgumentCaptor<String> messageArgumentCaptor = ArgumentCaptor.forClass(String.class);

            verify(log).error(messageArgumentCaptor.capture(), eq(toolFailure));

            assertThat(messageArgumentCaptor.getValue()).contains(
                "\"error\":\"lookup service unavailable\"", "\"inputs\":{\"customerId\":\"42\"}",
                "\"toolName\":\"lookUp\"");
        }

        @Test
        void testASuspendingToolCallIsNotLoggedAsAFailure() {
            ToolSuspensionException toolSuspensionException = new ToolSuspensionException(
                "The approval request could not be sent", new IllegalStateException("mail server down"));
            ActionContext context = mock(ActionContext.class);

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                createFailingToolCallback(new RuntimeException("wrapped", toolSuspensionException)),
                new AtomicReference<>(), toolExecutionEvent -> {}, context);

            assertThatThrownBy(() -> observableToolCallback.call("{}")).hasCause(toolSuspensionException);

            verify(context, never()).log(any());
        }

        @Test
        void testASuspendedToolCallLogsItsInputs() {
            String suspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:approval";
            ActionContextAware context = mock(ActionContextAware.class);

            when(context.getSuspend()).thenReturn(
                new ActionContext.Suspend(
                    Map.of(ToolSuspension.SUSPENDED_TOOL_RESULT, suspendedToolResult), Instant.now()));

            Context.Log log = mockLog(context);

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                createReturningToolCallback(suspendedToolResult), new AtomicReference<>(),
                toolExecutionEvent -> {
                    throw new AssertionError("A suspended tool call must not be reported as executed");
                },
                context);

            assertThat(observableToolCallback.call("{\"customerId\":\"42\"}")).isEqualTo(suspendedToolResult);

            verify(log).info("{\"inputs\":{\"customerId\":\"42\"},\"output\":null,\"toolName\":\"lookUp\"}");
        }

        @Test
        void testADeferredToolCallOfAnOpenSubflowBatchIsNotReportedUntilItIsReplayed() {
            String subflowMarker = ToolSuspension.newSuspendedToolResult();
            ActionContextAware context = mock(ActionContextAware.class);

            Map<String, Object> batchContinueParameters = new HashMap<>();

            batchContinueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
            batchContinueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of(subflowMarker));

            AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>(
                new ActionContext.Suspend(batchContinueParameters, null));

            when(context.getSuspend()).thenAnswer(invocation -> suspendReference.get());

            Context.Log log = mockLog(context);

            List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

            ToolCallback approvalToolCallback = createReturningToolCallback(
                () -> suspendReference.get() == null
                    ? "{\"approved\":true}" : "\"" + ToolSuspension.deferredToolResult() + "\"");

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                approvalToolCallback, new AtomicReference<>(), toolExecutionEvents::add, context);

            assertThat(ToolSuspension.isDeferredToolResult(observableToolCallback.call("{\"customerId\":\"42\"}")))
                .isTrue();
            assertThat(toolExecutionEvents).isEmpty();

            verify(log).info("{\"inputs\":{\"customerId\":\"42\"},\"output\":null,\"toolName\":\"lookUp\"}");

            suspendReference.set(null);

            assertThat(observableToolCallback.call("{\"customerId\":\"42\"}")).isEqualTo("{\"approved\":true}");
            assertThat(toolExecutionEvents)
                .extracting(ToolExecutionEvent::toolName, ToolExecutionEvent::inputs, ToolExecutionEvent::output)
                .containsExactly(tuple("lookUp", Map.of("customerId", "42"), "{\"approved\":true}"));
        }

        @Test
        void testABareDeferredResultOfAnOpenSubflowBatchIsNotReported() {
            ActionContextAware context = mock(ActionContextAware.class);

            Map<String, Object> batchContinueParameters = new HashMap<>();

            batchContinueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
            batchContinueParameters.put(
                ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of(ToolSuspension.newSuspendedToolResult()));

            when(context.getSuspend()).thenReturn(new ActionContext.Suspend(batchContinueParameters, null));

            mockLog(context);

            List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                createReturningToolCallback(ToolSuspension.deferredToolResult()), new AtomicReference<>(),
                toolExecutionEvents::add, context);

            assertThat(observableToolCallback.call("{}")).isEqualTo(ToolSuspension.deferredToolResult());
            assertThat(toolExecutionEvents).isEmpty();
        }

        @Test
        void testADeferredResultOutsideASubflowBatchIsReported() {
            ActionContextAware context = mock(ActionContextAware.class);

            when(context.getSuspend()).thenReturn(
                new ActionContext.Suspend(
                    Map.of(
                        MetadataConstants.SUBFLOW_RESUME, true, ToolSuspension.SUSPENDED_TOOL_RESULT,
                        ToolSuspension.newSuspendedToolResult()),
                    null));

            String quotedDeferredToolResult = "\"" + ToolSuspension.deferredToolResult() + "\"";
            List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

            ToolCallback observableToolCallback = AbstractAiAgentChatAction.createObservableToolCallback(
                createReturningToolCallback(quotedDeferredToolResult), new AtomicReference<>(),
                toolExecutionEvents::add, context);

            assertThat(observableToolCallback.call("{}")).isEqualTo(quotedDeferredToolResult);
            assertThat(toolExecutionEvents)
                .extracting(ToolExecutionEvent::output)
                .containsExactly(quotedDeferredToolResult);
        }

        private static ToolCallback createReturningToolCallback(String toolResult) {
            return createReturningToolCallback(() -> toolResult);
        }

        private static ToolCallback createReturningToolCallback(Supplier<String> toolResultSupplier) {
            ToolDefinition toolDefinition = DefaultToolDefinition.builder()
                .name("lookUp")
                .description("Looks up a customer")
                .inputSchema("{}")
                .build();

            return new ToolCallback() {

                @Override
                public ToolDefinition getToolDefinition() {
                    return toolDefinition;
                }

                @Override
                public String call(String toolInput) {
                    return toolResultSupplier.get();
                }
            };
        }

        private static ToolCallback createFailingToolCallback(RuntimeException toolFailure) {
            ToolDefinition toolDefinition = DefaultToolDefinition.builder()
                .name("lookUp")
                .description("Looks up a customer")
                .inputSchema("{}")
                .build();

            return new ToolCallback() {

                @Override
                public ToolDefinition getToolDefinition() {
                    return toolDefinition;
                }

                @Override
                public String call(String toolInput) {
                    throw toolFailure;
                }
            };
        }

        private static Context.Log mockLog(ActionContext context) {
            Context.Log log = mock(Context.Log.class);

            doAnswer(invocation -> {
                Context.ContextConsumer<Context.Log> logConsumer = invocation.getArgument(0);

                logConsumer.accept(log);

                return null;
            }).when(context)
                .log(any());

            return log;
        }
    }

    @Test
    void testToolCallbacksReportCallsByWorkflowNodeName() throws Exception {
        List<ClusterElementCallEvent> events = new CopyOnWriteArrayList<>();

        AutoCloseable handle = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, events::add);

        List<ClusterElementCallRecord> records;

        try {

            List<ToolCallback> toolCallbacks = buildToolCallbacks(Map.of(), "httpClient_1", "slack_1");

            findToolCallback(toolCallbacks, "httpClient_1").call("{}");
        } finally {
            handle.close();

            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).extracting(ClusterElementCallRecord::componentName)
            .containsExactly("httpClient");

        assertThat(events).extracting(ClusterElementCallEvent::type)
            .containsExactly(ClusterElementCallEvent.Type.STARTED, ClusterElementCallEvent.Type.COMPLETED);
        assertThat(events).extracting(event -> event.call()
            .workflowNodeName())
            .containsOnly("httpClient_1");
    }

    @Test
    void testAllowedCallInsideAGateIsRecordedOnTheMcpElement() throws Exception {
        ToolCallback mcpToolCallback = mock(ToolCallback.class);

        stubGatedMcpTool(
            clusterElementDefinitionService, new ClusterElementToolCallbacks(
                aiAgentToolFacade, clusterElementDefinitionService, List.of()),
            mcpToolCallback, McpToolPermission.ALLOW);

        when(mcpToolCallback.call(anyString())).thenReturn("found");

        List<ClusterElementCallRecord> records;

        try {
            List<ToolCallback> toolCallbacks = buildToolCallbacks(
                Map.of(TOOL_SIMULATIONS, Map.of("otherTool", Map.of("simulatedOutput", "none"))),
                event -> {}, List.of(createGatedMcpElement()));

            findToolCallback(toolCallbacks, MCP_TOOL_NAME).call("{}");
        } finally {
            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).hasSize(1);

        ClusterElementCallRecord callRecord = records.getFirst();

        assertThat(callRecord.workflowNodeName()).isEqualTo("mcpClient_1");
        assertThat(callRecord.componentName()).isEqualTo("mcpClient");
    }

    private static Map<String, Object> createGatedMcpElement() {
        return Map.of(
            "name", "approvalToolGate_1",
            "type", "aiAgentUtils/v1/approvalToolGate",
            "parameters", Map.of("name", "Gate"),
            "clusterElements",
            Map.of(
                "tools",
                List.of(Map.of("name", "mcpClient_1", "type", "mcpClient/v1/mcpTools", "parameters", Map.of()))));
    }

    private static void stubGatedMcpTool(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ClusterElementToolCallbacks clusterElementToolCallbacks, ToolCallback mcpToolCallback,
        McpToolPermission mcpToolPermission) {

        when(mcpToolCallback.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name(MCP_TOOL_NAME)
                .description("Creates a page")
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build());
        when(mcpToolCallback.getToolMetadata()).thenReturn(new McpToolMetadata(mcpToolPermission, false));

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(mcpToolCallback);

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            "mcpClient", 1, "mcpTools")).thenReturn(toolCallbackProviderFunction);

        ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> approvalGateDefinition =
            new AiAgentUtilsApprovalToolGate(
                clusterElementToolCallbacks, clusterElementDefinitionService).clusterElementDefinition;

        when(clusterElementDefinitionService.<MultipleConnectionsToolCallbackProviderFunction>getClusterElement(
            "aiAgentUtils", 1, "approvalToolGate")).thenReturn(approvalGateDefinition.getElement());
    }

    @Test
    void testToolExecutionListenerRunsInsideTheToolsCall() throws Exception {
        List<ClusterElementCallRef> listenerCallRefs = new CopyOnWriteArrayList<>();

        List<ClusterElementCallRecord> records;

        try {
            List<ToolCallback> toolCallbacks = buildToolCallbacks(
                Map.of(), toolExecutionEvent -> listenerCallRefs.add(ClusterElementCallScope.current()),
                "httpClient_1");

            findToolCallback(toolCallbacks, "httpClient_1").call("{}");
        } finally {
            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).hasSize(1);
        assertThat(listenerCallRefs).extracting(callRef -> callRef == null ? null : callRef.id())
            .containsExactly(records.getFirst()
                .id());
    }

    @Test
    void testResumeCompletesTheSuspendedCall() throws Exception {
        stubModelLookup();

        String suspendedToolResult = createSuspendedToolResult();

        ActionContext.Suspend suspend = new ActionContext.Suspend(
            Map.of(
                AgentToolSuspension.CONTINUE_PARAMETER_KEY,
                new AgentToolSuspension(
                    ConversationState.from(
                        List.of(
                            ToolResponseMessage.builder()
                                .responses(
                                    List.of(
                                        new ToolResponseMessage.ToolResponse(
                                            "call-1", "requestApproval", suspendedToolResult)))
                                .build())),
                    List.of(new PendingToolCall("call-1", suspendedToolResult, null, "id-1", "approval_1")))),
            Instant.now());

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        AutoCloseable handle = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, event -> {});

        List<ClusterElementCallRecord> records;

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            action.buildResumedRequestSpec(
                MockParametersFactory.create(Map.of()), connectionParameters,
                MockParametersFactory.create(Map.of("clusterElements", Map.of("model", buildModelClusterElement()))),
                MockParametersFactory.create(new HashMap<String, Object>(suspend.continueParameters())),
                MockParametersFactory.create(Map.of("approved", true)), null, createToolCallActionContext());
        } finally {
            handle.close();

            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).hasSize(1);
        assertThat(records.getFirst()
            .id()).isEqualTo("id-1");
        assertThat(records.getFirst()
            .status()).isEqualTo(ClusterElementCallRecord.Status.COMPLETED);
        assertThat(records.getFirst()
            .output()).isEqualTo("{\"approved\":true}");
    }

    @Test
    void testResumeAfterADenialEndsTheSuspendedCallAsDenied() throws Exception {
        stubModelLookup();

        String suspendedToolResult = createSuspendedToolResult();

        Map<String, Object> continueParameters = new HashMap<>(
            Map.of(
                ToolSuspendConstants.GATED_TOOL_NAME, "SLACK_SEND_MESSAGE",
                ToolSuspendConstants.GATED_TOOL_INPUT, "{\"text\":\"hi\"}",
                AgentToolSuspension.CONTINUE_PARAMETER_KEY,
                new AgentToolSuspension(
                    ConversationState.from(
                        List.of(
                            ToolResponseMessage.builder()
                                .responses(
                                    List.of(
                                        new ToolResponseMessage.ToolResponse(
                                            "call-1", "SLACK_SEND_MESSAGE", suspendedToolResult)))
                                .build())),
                    List.of(new PendingToolCall("call-1", suspendedToolResult, null, "id-1", "approvalToolGate_1")))));

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        List<ClusterElementCallRecord> records;

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            action.buildResumedRequestSpec(
                MockParametersFactory.create(Map.of()), connectionParameters,
                MockParametersFactory.create(Map.of("clusterElements", Map.of("model", buildModelClusterElement()))),
                MockParametersFactory.create(continueParameters),
                MockParametersFactory.create(Map.of("approved", false, "comment", "not now")), null,
                createToolCallActionContext());
        } finally {
            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).hasSize(1);

        ClusterElementCallRecord callRecord = records.getFirst();

        assertThat(callRecord.id()).isEqualTo("id-1");
        assertThat(callRecord.status()).isEqualTo(ClusterElementCallRecord.Status.DENIED);
        assertThat(callRecord.output())
            .contains("\"denied\":true")
            .contains("Denied by reviewer: not now");
    }

    @Test
    void testApprovedGateCallKeepsTheReviewerAndCommentWithoutAListener() {
        String suspendedToolResult = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    ToolResponseMessage.builder()
                        .responses(
                            List.of(
                                new ToolResponseMessage.ToolResponse(
                                    "call-1", "SLACK_SEND_MESSAGE", suspendedToolResult)))
                        .build())),
            List.of(new PendingToolCall("call-1", suspendedToolResult, null, "id-1", "approvalToolGate_1")));

        List<ClusterElementCallRecord> records;

        try {
            AbstractAiAgentChatAction.endSuspendedCall(
                agentToolSuspension, agentToolSuspension.single(),
                "{\"approvedByReviewer\":true,\"result\":\"message sent\"}",
                new GateDecision.Approved("jane@example.com", "ship it"), createToolCallActionContext());
        } finally {
            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records).hasSize(1);

        ClusterElementCallRecord callRecord = records.getFirst();

        assertThat(callRecord.id()).isEqualTo("id-1");
        assertThat(callRecord.status()).isEqualTo(ClusterElementCallRecord.Status.APPROVED);
        assertThat(callRecord.output())
            .contains("\"approved\":true")
            .contains("\"approvedBy\":\"jane@example.com\"")
            .contains("\"comment\":\"ship it\"")
            .doesNotContain("message sent");
        assertThat(callRecord.withoutValues()
            .output()).isEqualTo(callRecord.output());
    }

    @Test
    void testResumeLogsTheAnswerInsideTheSuspendedCall() throws Exception {
        stubModelLookup();

        String suspendedToolResult = createSuspendedToolResult();

        ActionContext.Suspend suspend = new ActionContext.Suspend(
            Map.of(
                AgentToolSuspension.CONTINUE_PARAMETER_KEY,
                new AgentToolSuspension(
                    ConversationState.from(
                        List.of(
                            ToolResponseMessage.builder()
                                .responses(
                                    List.of(
                                        new ToolResponseMessage.ToolResponse(
                                            "call-1", "requestApproval", suspendedToolResult)))
                                .build())),
                    List.of(new PendingToolCall("call-1", suspendedToolResult, null, "id-2", "approval_1")))),
            Instant.now());

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        ActionContextAware actionContext = createToolCallActionContext();

        List<String> loggedCallIds = new CopyOnWriteArrayList<>();
        List<String> loggedMessages = new CopyOnWriteArrayList<>();

        Context.Log log = mock(Context.Log.class);

        doAnswer(invocation -> {
            loggedMessages.add(invocation.getArgument(0));

            return null;
        }).when(log)
            .info(anyString());

        doAnswer(invocation -> {
            ClusterElementCallRef clusterElementCallRef = ClusterElementCallScope.current();

            loggedCallIds.add(clusterElementCallRef == null ? "none" : clusterElementCallRef.id());

            Context.ContextConsumer<Context.Log> logConsumer = invocation.getArgument(0);

            logConsumer.accept(log);

            return null;
        }).when(actionContext)
            .log(any());

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            action.buildResumedRequestSpec(
                MockParametersFactory.create(Map.of()), connectionParameters,
                MockParametersFactory.create(Map.of("clusterElements", Map.of("model", buildModelClusterElement()))),
                MockParametersFactory.create(new HashMap<String, Object>(suspend.continueParameters())),
                MockParametersFactory.create(Map.of("approved", true)), null, actionContext);
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(loggedCallIds).containsExactly("id-2");
        assertThat(loggedMessages).containsExactly(
            "{\"inputs\":null,\"output\":\"{\\\"approved\\\":true}\",\"toolName\":\"approval_1\"}");
    }

    @Test
    void testTypedReplyReachesTheModel() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        resumeQuestion(
            createQuestionSuspension().toContinueParameters(), Map.of("reply", "acme inc", "answeredBy", "@ana"),
            prompts, new ArrayList<>());

        assertThat(prompts).hasSize(1);
        assertThat(findToolResponses(prompts.getFirst())).contains(
            new ToolResponseMessage.ToolResponse(
                "call-1", QUESTION_TOOL_NAME,
                "{\"answers\":{\"Which customer?\":\"Acme Inc\"},\"answeredBy\":\"@ana\"}"));
    }

    @Test
    void testAnsweredQuestionReachesTheModel() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        resumeQuestion(
            createQuestionSuspension().toContinueParameters(), Map.of("question_0", "option_0"), prompts,
            new ArrayList<>());

        assertThat(prompts).hasSize(1);
        assertThat(findToolResponses(prompts.getFirst())).contains(
            new ToolResponseMessage.ToolResponse(
                "call-1", QUESTION_TOOL_NAME, "{\"answers\":{\"Which customer?\":\"Acme Inc\"}}"));
    }

    @Test
    void testExpiredQuestionTellsTheModelNobodyAnswered() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        resumeQuestion(createQuestionSuspension().toContinueParameters(), null, prompts, new ArrayList<>());

        assertThat(prompts).hasSize(1);
        assertThat(findToolResponses(prompts.getFirst())).containsExactly(
            new ToolResponseMessage.ToolResponse(
                "call-1", QUESTION_TOOL_NAME, AbstractAiAgentChatAction.NO_HUMAN_RESPONSE_TOOL_RESULT),
            new ToolResponseMessage.ToolResponse(
                "call-2", SEND_EMAIL_TOOL_NAME, SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT));
    }

    @Test
    void testACallWaitingBehindAnAnsweredQuestionDoesNotRun() throws Exception {
        List<Prompt> prompts = new ArrayList<>();
        List<String> sentEmails = new ArrayList<>();

        resumeQuestion(
            createQuestionSuspension().toContinueParameters(), Map.of("question_0", "option_0"), prompts, sentEmails);

        assertThat(sentEmails).isEmpty();
        assertThat(prompts).hasSize(1);
        assertThat(findToolResponses(prompts.getFirst()))
            .hasSize(2)
            .contains(
                new ToolResponseMessage.ToolResponse(
                    "call-2", SEND_EMAIL_TOOL_NAME, SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT));
    }

    @Test
    void testACallWaitingBehindAnExpiredQuestionDoesNotRun() throws Exception {
        List<Prompt> prompts = new ArrayList<>();
        List<String> sentEmails = new ArrayList<>();

        resumeQuestion(createQuestionSuspension().toContinueParameters(), null, prompts, sentEmails);

        assertThat(sentEmails).isEmpty();
        assertThat(prompts).hasSize(1);
    }

    @Test
    void testACallWaitingBehindAStreamedChatQuestionStillRuns() throws Exception {
        List<Prompt> prompts = new ArrayList<>();
        List<String> sentEmails = new ArrayList<>();

        resumeQuestion(
            Map.of(
                "questions", List.of(Map.of("question", "Which customer?")), MetadataConstants.STREAMING_RESUME, true),
            Map.of("message", "Acme Inc"), prompts, sentEmails);

        assertThat(sentEmails).hasSize(1);
        assertThat(prompts).hasSize(1);
        assertThat(findToolResponses(prompts.getFirst())).containsExactly(
            new ToolResponseMessage.ToolResponse("call-1", QUESTION_TOOL_NAME, "{\"message\":\"Acme Inc\"}"),
            new ToolResponseMessage.ToolResponse(
                "call-2", SEND_EMAIL_TOOL_NAME, DeferredToolCallReplay.DEFERRED_TOOL_RESULT),
            new ToolResponseMessage.ToolResponse("call-2_deferred", SEND_EMAIL_TOOL_NAME, "sent"));
    }

    @Test
    void testAnsweredQuestionIsRecordedAsTheModelReadsIt() throws Exception {
        List<ClusterElementCallRecord> records;

        try (AutoCloseable _ = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, event -> {})) {

            records = resumeQuestion(
                createQuestionSuspension().toContinueParameters(), Map.of("question_0", "option_0"), new ArrayList<>(),
                new ArrayList<>());
        }

        assertThat(records)
            .filteredOn(callRecord -> "id-1".equals(callRecord.id()))
            .extracting(ClusterElementCallRecord::output)
            .containsExactly("{\"answers\":{\"Which customer?\":\"Acme Inc\"}}");
    }

    private List<ClusterElementCallRecord> resumeQuestion(
        Map<String, Object> questionContinueParameters, @Nullable Map<String, ?> data, List<Prompt> prompts,
        List<String> sentEmails) throws Exception {

        ChatModel chatModel = AiAgentResumeTestSupport.createChatModel(
            prompts, callNumber -> AiAgentResumeTestSupport.textResponse("Done"));
        ModelFunction modelFunction = mock(ModelFunction.class);

        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);
        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(
                createSendEmailToolCallback(sentEmails));

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testTools"))).thenReturn(toolCallbackProviderFunction);

        Map<String, Object> continueParameters = new HashMap<>(questionContinueParameters);

        continueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, createQuestionToolSuspension());

        AbstractAiAgentChatAction action = new AbstractAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService,
            AiAgentResumeTestSupport.createToolCallingManagerFactory(), List.of(), List.of(), List.of()) {};

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();
        List<ClusterElementCallRecord> records;

        try {
            action.resumeChat(
                AiAgentResumeTestSupport.createInputParameters("TEXT"),
                AiAgentResumeTestSupport.createConnectionParameters(),
                AiAgentResumeTestSupport.createExtensions(false),
                AiAgentResumeTestSupport.toPersistedContinueParameters(
                    new ActionContext.Suspend(continueParameters, Instant.now())),
                ParametersFactory.create(data), null, createToolCallActionContext());
        } finally {
            records = clusterElementCallRecorder.drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        return records;
    }

    private static QuestionSuspension createQuestionSuspension() {
        return new QuestionSuspension(
            List.of(
                new QuestionSuspension.Question(
                    "Which customer?",
                    List.of(
                        new QuestionSuspension.Option("Acme Inc", "The one in Paris"),
                        new QuestionSuspension.Option("Acme Ltd", null)),
                    false)));
    }

    private static AgentToolSuspension createQuestionToolSuspension() {
        String marker = createSuspendedToolResult();

        return new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("send the invoice"),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(
                                new AssistantMessage.ToolCall("call-1", "function", QUESTION_TOOL_NAME, "{}"),
                                new AssistantMessage.ToolCall("call-2", "function", SEND_EMAIL_TOOL_NAME, "{}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(
                            List.of(
                                new ToolResponseMessage.ToolResponse("call-1", QUESTION_TOOL_NAME, marker),
                                new ToolResponseMessage.ToolResponse(
                                    "call-2", SEND_EMAIL_TOOL_NAME,
                                    SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT)))
                        .build())),
            List.of(new PendingToolCall("call-1", marker, null, "id-1", "askUserQuestionTool_1")));
    }

    private static ToolCallback createSendEmailToolCallback(List<String> sentEmails) {
        ToolDefinition toolDefinition = DefaultToolDefinition.builder()
            .name(SEND_EMAIL_TOOL_NAME)
            .description("Sends an email")
            .inputSchema("{\"type\":\"object\"}")
            .build();

        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return toolDefinition;
            }

            @Override
            public String call(String toolInput) {
                sentEmails.add(toolInput);

                return "sent";
            }
        };
    }

    private static List<ToolResponseMessage.ToolResponse> findToolResponses(Prompt prompt) {
        return prompt.getInstructions()
            .stream()
            .filter(ToolResponseMessage.class::isInstance)
            .map(ToolResponseMessage.class::cast)
            .flatMap(toolResponseMessage -> toolResponseMessage.getResponses()
                .stream())
            .toList();
    }

    @Test
    void testBatchResumeBuildsOneToolResponsePerCallUnderItsToolCallId() throws Exception {
        stubModelLookup();

        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        Map<String, Object> firstOutcome = subflowOutcome("completed", "result", "booked");
        Map<String, Object> secondOutcome = subflowOutcome("failed", "error", "no seats");

        List<Message> messages = resumeBatch(
            createBatchSuspension(firstMarker, secondMarker),
            Map.of(
                MetadataConstants.SUBFLOW_OUTCOMES, Map.of(firstMarker, firstOutcome, secondMarker, secondOutcome)),
            createToolCallActionContext());

        assertThat(toToolResults(messages.getLast())).containsExactly(
            tuple("call-1", "callWorkflow", firstOutcome), tuple("call-2", "callWorkflow", secondOutcome));
    }

    @Test
    void testBatchResumeEndsEverySuspendedCall() throws Exception {
        stubModelLookup();

        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        Map<String, Object> firstOutcome = subflowOutcome("completed", "result", "booked");
        Map<String, Object> secondOutcome = subflowOutcome("completed", "result", "paid");

        AutoCloseable handle = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, event -> {});

        List<ClusterElementCallRecord> records;

        try {
            resumeBatch(
                createBatchSuspension(firstMarker, secondMarker),
                Map.of(
                    MetadataConstants.SUBFLOW_OUTCOMES,
                    Map.of(firstMarker, firstOutcome, secondMarker, secondOutcome)),
                createToolCallActionContext());
        } finally {
            handle.close();

            records = ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID)
                .records();
        }

        assertThat(records)
            .extracting(
                ClusterElementCallRecord::id, ClusterElementCallRecord::status,
                callRecord -> JsonUtils.readMap(callRecord.output()))
            .containsExactlyInAnyOrder(
                tuple("id-1", ClusterElementCallRecord.Status.COMPLETED, firstOutcome),
                tuple("id-2", ClusterElementCallRecord.Status.COMPLETED, secondOutcome));
    }

    @Test
    void testBatchResumeFailsWithoutAnOutcomeForEveryRequest() throws Exception {
        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = createBatchSuspension(firstMarker, secondMarker);
        Map<String, Object> data = Map.of(
            MetadataConstants.SUBFLOW_OUTCOMES,
            Map.of(firstMarker, subflowOutcome("completed", "result", "booked")));
        ActionContextAware actionContext = createToolCallActionContext();

        try {
            assertThatThrownBy(() -> resumeBatch(agentToolSuspension, data, actionContext))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("sub-workflow batch resumed without an outcome for request %s".formatted(secondMarker));
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }
    }

    @Test
    void testFlatDataWithSeveralPendingCallsAnswersEachWithLostRequestError() throws Exception {
        stubModelLookup();

        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        List<Message> messages;

        try {
            messages = resumeBatch(
                createBatchSuspension(firstMarker, secondMarker), subflowOutcome("completed", "result", "booked"),
                createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        Map<String, Object> lostRequestOutcome = subflowOutcome(
            "failed", "error", AgentSubflowMessages.LOST_REQUEST_ERROR);

        assertThat(toToolResults(messages.getLast())).containsExactly(
            tuple("call-1", "callWorkflow", lostRequestOutcome), tuple("call-2", "callWorkflow", lostRequestOutcome));
    }

    @Test
    void testBatchResumeReportsTheCallOfTheSuspendedRoundWhenAToolCallIdIsReused() throws Exception {
        stubModelLookup();

        String marker = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("look up the customer, then book a flight"),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(new AssistantMessage.ToolCall("call_0", "function", "lookUp", "{\"id\":\"42\"}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("call_0", "lookUp", "customer 42")))
                        .build(),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(
                                new AssistantMessage.ToolCall(
                                    "call_0", "function", "callWorkflow", "{\"city\":\"Paris\"}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("call_0", "callWorkflow", marker)))
                        .build())),
            List.of(new PendingToolCall("call_0", marker, marker, null, null)));

        Map<String, Object> outcome = subflowOutcome("completed", "result", "booked");
        List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

        try {
            resumeBatch(
                agentToolSuspension, Map.of(MetadataConstants.SUBFLOW_OUTCOMES, Map.of(marker, outcome)),
                toolExecutionEvents::add, createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toolExecutionEvents).singleElement()
            .satisfies(toolExecutionEvent -> {
                assertThat(toolExecutionEvent.toolName()).isEqualTo("callWorkflow");
                assertThat(toolExecutionEvent.inputs()).isEqualTo(Map.of("city", "Paris"));
            });
    }

    @Test
    void testBatchResumeCompletesWhenTheToolExecutionListenerFails() throws Exception {
        stubModelLookup();

        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        Map<String, Object> firstOutcome = subflowOutcome("completed", "result", "booked");
        Map<String, Object> secondOutcome = subflowOutcome("completed", "result", "paid");

        List<Message> messages;

        try {
            messages = resumeBatch(
                createBatchSuspension(firstMarker, secondMarker),
                Map.of(
                    MetadataConstants.SUBFLOW_OUTCOMES,
                    Map.of(firstMarker, firstOutcome, secondMarker, secondOutcome)),
                toolExecutionEvent -> {
                    throw new IllegalStateException("chat client gone");
                },
                createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toToolResults(messages.getLast())).containsExactly(
            tuple("call-1", "callWorkflow", firstOutcome), tuple("call-2", "callWorkflow", secondOutcome));
    }

    @Test
    void testResumeReportsAPendingCallWithoutAnAssistantEntryByItsToolResponse() throws Exception {
        stubModelLookup();

        String marker = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("book a flight"),
                    ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "callWorkflow", marker)))
                        .build())),
            List.of(new PendingToolCall("call-1", marker, marker, null, null)));

        Map<String, Object> outcome = subflowOutcome("completed", "result", "booked");
        List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

        List<Message> messages;

        try {
            messages = resumeBatch(
                agentToolSuspension, Map.of(MetadataConstants.SUBFLOW_OUTCOMES, Map.of(marker, outcome)),
                toolExecutionEvents::add, createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toToolResults(messages.getLast())).containsExactly(tuple("call-1", "callWorkflow", outcome));
        assertThat(toolExecutionEvents)
            .extracting(ToolExecutionEvent::toolName, ToolExecutionEvent::inputs)
            .containsExactly(tuple("callWorkflow", Map.of()));
    }

    @Test
    void testResumeReportsAPendingCallWithoutArgumentsWithEmptyInputs() throws Exception {
        stubModelLookup();

        String marker = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("book a flight"),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "callWorkflow", null)))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "callWorkflow", marker)))
                        .build())),
            List.of(new PendingToolCall("call-1", marker, marker, null, null)));

        Map<String, Object> outcome = subflowOutcome("completed", "result", "booked");
        List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

        List<Message> messages;

        try {
            messages = resumeBatch(
                agentToolSuspension, Map.of(MetadataConstants.SUBFLOW_OUTCOMES, Map.of(marker, outcome)),
                toolExecutionEvents::add, createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toToolResults(messages.getLast())).containsExactly(tuple("call-1", "callWorkflow", outcome));
        assertThat(toolExecutionEvents)
            .extracting(ToolExecutionEvent::toolName, ToolExecutionEvent::inputs)
            .containsExactly(tuple("callWorkflow", Map.of()));
    }

    @Test
    void testLostRequestResumeReportsEveryCallWithTheLostRequestError() throws Exception {
        stubModelLookup();

        String firstMarker = createSuspendedToolResult();
        String secondMarker = createSuspendedToolResult();

        List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

        try {
            resumeBatch(
                createBatchSuspension(firstMarker, secondMarker), subflowOutcome("completed", "result", "booked"),
                toolExecutionEvents::add, createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        Map<String, Object> lostRequestOutcome = subflowOutcome(
            "failed", "error", AgentSubflowMessages.LOST_REQUEST_ERROR);

        assertThat(toolExecutionEvents)
            .extracting(
                ToolExecutionEvent::toolName,
                toolExecutionEvent -> JsonUtils.readMap(String.valueOf(toolExecutionEvent.output())))
            .containsExactly(
                tuple("callWorkflow", lostRequestOutcome), tuple("callWorkflow", lostRequestOutcome));
    }

    @Test
    void testFlatDataStillResumesASingleCall() throws Exception {
        stubModelLookup();

        String marker = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("book a flight"),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "callWorkflow", "{}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "callWorkflow", marker)))
                        .build())),
            List.of(new PendingToolCall("call-1", marker, marker, "id-1", "workflow_1")));

        Map<String, Object> outcome = subflowOutcome("completed", "result", "booked");

        List<Message> messages;

        try {
            messages = resumeBatch(agentToolSuspension, outcome, createToolCallActionContext());
        } finally {
            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toToolResults(messages.getLast())).containsExactly(tuple("call-1", "callWorkflow", outcome));
    }

    private List<Message> resumeBatch(
        AgentToolSuspension agentToolSuspension, Map<String, ?> data, ActionContextAware actionContext)
        throws Exception {

        return resumeBatch(agentToolSuspension, data, null, actionContext);
    }

    private List<Message> resumeBatch(
        AgentToolSuspension agentToolSuspension, Map<String, ?> data,
        @Nullable ToolExecutionListener toolExecutionListener, ActionContextAware actionContext) throws Exception {

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager);

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension);

        ChatClient.ChatClientRequestSpec chatClientRequestSpec = action.buildResumedRequestSpec(
            MockParametersFactory.create(Map.of()), connectionParameters,
            MockParametersFactory.create(Map.of("clusterElements", Map.of("model", buildModelClusterElement()))),
            MockParametersFactory.create(continueParameters), MockParametersFactory.create(new HashMap<>(data)),
            toolExecutionListener, actionContext);

        return ((DefaultChatClient.DefaultChatClientRequestSpec) Objects.requireNonNull(chatClientRequestSpec))
            .getMessages();
    }

    private static AgentToolSuspension createBatchSuspension(String firstMarker, String secondMarker) {
        return new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("book a flight and pay for it"),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(
                                new AssistantMessage.ToolCall("call-1", "function", "callWorkflow", "{}"),
                                new AssistantMessage.ToolCall("call-2", "function", "callWorkflow", "{}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(
                            List.of(
                                new ToolResponseMessage.ToolResponse("call-1", "callWorkflow", firstMarker),
                                new ToolResponseMessage.ToolResponse("call-2", "callWorkflow", secondMarker)))
                        .build())),
            List.of(
                new PendingToolCall("call-1", firstMarker, firstMarker, "id-1", "workflow_1"),
                new PendingToolCall("call-2", secondMarker, secondMarker, "id-2", "workflow_2")));
    }

    private static List<Tuple> toToolResults(Message message) {
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) message;

        return toolResponseMessage.getResponses()
            .stream()
            .map(toolResponse -> tuple(
                toolResponse.id(), toolResponse.name(), JsonUtils.readMap(toolResponse.responseData())))
            .toList();
    }

    private static Map<String, Object> subflowOutcome(String status, String key, String value) {
        Map<String, Object> outcome = new LinkedHashMap<>();

        outcome.put("status", status);
        outcome.put(key, value);

        return outcome;
    }

    @Test
    void testSimulatedToolCallIsReported() throws Exception {
        List<ClusterElementCallEvent> events = new CopyOnWriteArrayList<>();

        AutoCloseable handle = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, events::add);

        try {

            List<ToolCallback> toolCallbacks = buildToolCallbacks(
                Map.of(TOOL_SIMULATIONS, Map.of("httpClient_1", Map.of("instructions", "Return 42"))), "httpClient_1");

            findToolCallback(toolCallbacks, "httpClient_1").call("{}");
        } finally {
            handle.close();

            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(events).extracting(ClusterElementCallEvent::type)
            .containsExactly(ClusterElementCallEvent.Type.STARTED, ClusterElementCallEvent.Type.COMPLETED);
    }

    @Test
    void testRefusedToolCallsAreReportedAndReasoningIsNotChecked() throws Exception {
        List<String> results = new ArrayList<>();
        ToolExecutionListener toolExecutionListener = event -> results.add(String.valueOf(event.output()));

        workspaceGuardrailsProviders = List.of((_, _, _) -> Optional.of(new RefusingWorkspaceGuardrails("masked")));

        List<ToolCallback> toolCallbacks = buildToolCallbacks(Map.of(), toolExecutionListener, "httpClient_1");

        ToolCallback toolCallback = findToolCallback(toolCallbacks, "httpClient_1");

        assertThat(toolCallback.call("{\"key\":\"masked\"}")).contains("refused");
        assertThat(toolCallback.call("{\"reasoning\":\"The key is masked\"}")).contains("called");
        assertThat(results).satisfiesExactly(
            result -> assertThat(result).contains("refused"), result -> assertThat(result).contains("called"));
    }

    @Test
    void testSimulatedAndRealToolCallsAreRecordedForTheTranscript() throws Exception {
        List<ToolCallHolder.ToolCall> toolCalls;

        ToolCallHolder.start();

        try {
            List<ToolCallback> toolCallbacks = buildToolCallbacks(
                Map.of(TOOL_SIMULATIONS, Map.of("httpClient_1", Map.of(RESPONSE_PROMPT, "Return 42"))),
                "httpClient_1", "slack_1");

            findToolCallback(toolCallbacks, "httpClient_1").call("{\"id\":1}");
            findToolCallback(toolCallbacks, "slack_1").call("{}");
        } finally {
            toolCalls = ToolCallHolder.getAndClear();

            ClusterElementCallRecorder.getInstance()
                .drain(TOOL_CALL_TASK_EXECUTION_ID);
        }

        assertThat(toolCalls)
            .extracting(ToolCallHolder.ToolCall::name, ToolCallHolder.ToolCall::input)
            .containsExactly(tuple("httpClient_1", "{\"id\":1}"), tuple("slack_1", "{}"));

        ToolCallHolder.ToolCall simulatedToolCall = toolCalls.getFirst();
        ToolCallHolder.ToolCall realToolCall = toolCalls.getLast();

        assertThat(simulatedToolCall.output()).isNotEqualTo("called");
        assertThat(realToolCall.output()).isEqualTo("called");
    }

    @Test
    void testChatMemoryToolCallbacksAreNotReported() throws Exception {
        List<ClusterElementCallEvent> events = new CopyOnWriteArrayList<>();

        BaseChatMemoryAdvisor chatMemoryAdvisor = mock(BaseChatMemoryAdvisor.class);

        when(chatMemoryAdvisor.getOrder()).thenReturn(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER);

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.persistingToolMessages(
            chatMemoryAdvisor, conversationId -> List.of(), List.of(echoToolCallback()));

        AutoCloseable handle = ClusterElementCallRecorder.getInstance()
            .addListener(TOOL_CALL_JOB_ID, events::add);

        try {

            List<ToolCallback> toolCallbacks = AbstractAiAgentChatAction.concatToolCallbacks(
                List.of(), Optional.of(chatMemoryResult), null, createToolCallActionContext());

            toolCallbacks.getFirst()
                .call("{}");
        } finally {
            handle.close();
        }

        assertThat(events).isEmpty();
    }

    private List<ToolCallback> buildToolCallbacks(Map<String, Object> inputParameterValues, String... workflowNodeNames)
        throws Exception {

        return buildToolCallbacks(inputParameterValues, null, workflowNodeNames);
    }

    private List<ToolCallback> buildToolCallbacks(
        Map<String, Object> inputParameterValues, @Nullable ToolExecutionListener toolExecutionListener,
        String... workflowNodeNames) throws Exception {

        List<Map<String, Object>> toolElements = new ArrayList<>();

        for (String workflowNodeName : workflowNodeNames) {
            toolElements.add(buildToolClusterElement(workflowNodeName, "httpClient/v1/get"));
        }

        when(clusterElementDefinitionService.<MultipleConnectionsToolFunction>getClusterElement(
            eq("httpClient"), eq(1), eq("get")))
                .thenReturn(mock(MultipleConnectionsToolFunction.class));
        when(aiAgentToolFacade.getFunctionToolCallback(any(ClusterElement.class), anyMap(), any(), any()))
            .thenAnswer(invocation -> namedToolCallback(
                invocation.<ClusterElement>getArgument(0)
                    .getWorkflowNodeName()));

        return buildToolCallbacks(inputParameterValues, toolExecutionListener, toolElements);
    }

    private List<ToolCallback> buildToolCallbacks(
        Map<String, Object> inputParameterValues, @Nullable ToolExecutionListener toolExecutionListener,
        List<Map<String, Object>> toolElements) throws Exception {

        stubModelLookup();

        Map<String, Object> clusterElements = Map.of("model", buildModelClusterElement(), "tools", toolElements);

        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        TestAiAgentChatAction action = new TestAiAgentChatAction(
            aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, workspaceGuardrailsProviders);

        try (MockedStatic<ModelUtils> modelUtilsMockedStatic = mockStatic(ModelUtils.class)) {
            modelUtilsMockedStatic.when(() -> ModelUtils.getMessages(any(), any()))
                .thenReturn(List.of());

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = action.getChatClientRequestSpec(
                MockParametersFactory.create(inputParameterValues), connectionParameters,
                MockParametersFactory.create(Map.of("clusterElements", clusterElements)), toolExecutionListener,
                createToolCallActionContext());

            return ((DefaultChatClient.DefaultChatClientRequestSpec) chatClientRequestSpec).getToolCallbacks();
        }
    }

    private static String createSuspendedToolResult() {
        ActionContextAware suspendingContext = mock(ActionContextAware.class);

        when(suspendingContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), Instant.now()));

        return ToolSuspension.suspendedToolResult(suspendingContext);
    }

    private static ActionContextAware createToolCallActionContext() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        lenient().when(actionContext.getJobId())
            .thenReturn(TOOL_CALL_JOB_ID);
        lenient().when(actionContext.getTaskExecutionId())
            .thenReturn(TOOL_CALL_TASK_EXECUTION_ID);

        return actionContext;
    }

    private static ToolCallback findToolCallback(List<ToolCallback> toolCallbacks, String toolName) {
        return toolCallbacks.stream()
            .filter(toolCallback -> toolName.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }

    private static ToolCallback namedToolCallback(String toolName) {
        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                    .name(toolName)
                    .description("Returns a fixed value")
                    .inputSchema("{\"type\":\"object\"}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return "called";
            }
        };
    }

    @Nested
    @ExtendWith(ObjectMapperSetupExtension.class)
    class ResumeGateTests {

        private static final String GATED_TOOL_INPUT = "{\"channel\": \"#general\", \"text\": \"hi\"}";
        private static final String GATED_TOOL_NAME = "SLACK_SEND_MESSAGE";
        private static final String QUESTION_TOOL_INPUT = """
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
        private static final String REQUEST_APPROVAL_TOOL_NAME = "APPROVAL_REQUEST_APPROVAL";
        private static final String SECOND_GATED_TOOL_NAME = "EMAIL_SEND";

        private static final Map<String, ComponentConnection> TEST_RUN_CONNECTIONS = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        private static final Parameters NO_SIMULATION_INPUT = ParametersFactory.create(Map.of());

        private static final Parameters NO_RULE_CONTINUE_PARAMETERS = ParametersFactory.create(Map.of());

        private static final Parameters GATED_EXTENSIONS = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "tools",
                    List.of(
                        Map.of(
                            "name", "approvalToolGate_1",
                            "type", "aiAgentUtils/v1/approvalToolGate",
                            "parameters", Map.of("name", "Outbound messages"),
                            "clusterElements",
                            Map.of(
                                "tools",
                                List.of(
                                    Map.of(
                                        "name", "slack_1",
                                        "type", "slack/v1/sendMessage",
                                        "parameters", Map.of()))))))));

        private static final Parameters EXTENSIONS = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "tools",
                    List.of(
                        Map.of(
                            "name", "slack_1",
                            "type", "slack/v1/sendMessage",
                            "parameters", Map.of())))));

        private final ToolCallback secondToolCallback = mock(ToolCallback.class);
        private final ToolCallback toolCallback = mock(ToolCallback.class);

        private final ActionContextAware context = mock(
            ActionContextAware.class, withSettings().extraInterfaces(ActionContext.class));

        private AbstractAiAgentChatAction action;
        private List<ClusterElementCallRecord> mcpCallRecords = List.of();

        @BeforeEach
        void setUp() {
            action = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class), List.of(),
                List.of(), List.of()) {};

            lenient().when(context.isEditorEnvironment())
                .thenReturn(false);
            lenient().when(clusterElementDefinitionService.getClusterElement("slack", 1, "sendMessage"))
                .thenReturn(mock(MultipleConnectionsToolFunction.class));
            lenient().when(toolCallback.getToolDefinition())
                .thenReturn(
                    DefaultToolDefinition.builder()
                        .name(GATED_TOOL_NAME)
                        .description("Send a Slack message")
                        .inputSchema("{}")
                        .build());
            lenient().when(aiAgentToolFacade.getFunctionToolCallback(any(), anyMap(), isNull(), any()))
                .thenReturn(toolCallback);
        }

        @Test
        void testApprovedToolNestedUnderAnApprovalGateRunsTheUnwrappedTool() throws Exception {
            stubApprovalGate();

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME), data(true, null),
                Map.of(),
                GATED_EXTENSIONS, context, null);

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));
            verify(clusterElementDefinitionService, never()).executeApprovalChannel(
                anyString(), anyInt(), anyString(), anyMap(), anyString(), any(), any());
            verify(context, never()).suspend(any());

            assertThat(resumeData)
                .contains("approvedByReviewer")
                .contains("message sent: ts=1721");
        }

        @Test
        void testApprovedAskFirstCallRunsAfterResume() throws Exception {
            stubGatedMcpTool(
                clusterElementDefinitionService,
                new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService, List.of()),
                toolCallback, McpToolPermission.ASK);

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("page created");

            List<ClusterElementCallRecord> records = resolveMcpApproval(action, NO_RULE_CONTINUE_PARAMETERS);

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));

            assertThat(records).extracting(ClusterElementCallRecord::workflowNodeName)
                .containsExactly("mcpClient_1");
        }

        @Test
        void testRuleApprovalOfAnAllowedToolInsideAGateIsRecordedOnTheMcpElement() throws Exception {
            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new ComponentRuleEnforcer.Decision.Allow());

            stubGatedMcpTool(
                clusterElementDefinitionService,
                new ClusterElementToolCallbacks(
                    aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer)),
                toolCallback, McpToolPermission.ALLOW);

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("page created");

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            List<ClusterElementCallRecord> records = resolveMcpApproval(governedAction, ruleContinueParameters());

            verify(componentRuleEnforcer).enforceBeforeCall(any());

            assertThat(records).extracting(ClusterElementCallRecord::workflowNodeName)
                .containsExactly("mcpClient_1");
            assertThat(records).extracting(ClusterElementCallRecord::componentName)
                .containsExactly("mcpClient");
        }

        private List<ClusterElementCallRecord> resolveMcpApproval(
            AbstractAiAgentChatAction chatAction, Parameters ruleParameters) throws Exception {

            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);

            try {
                chatAction.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, ruleParameters, continueParameters(MCP_TOOL_NAME),
                    dataWithApprovedBy(true, "@jane"), Map.of(),
                    ParametersFactory.create(
                        Map.of("clusterElements", Map.of("tools", List.of(createGatedMcpElement())))),
                    context, null);
            } finally {
                mcpCallRecords = ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            return mcpCallRecords;
        }

        @Test
        void testApprovedToolThatSuspendsReturnsItsSuspendedToolResult() throws Exception {
            String childSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:child";

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn(childSuspendedToolResult);
            when(context.getSuspend()).thenReturn(
                new ActionContext.Suspend(
                    Map.of(ToolSuspension.SUSPENDED_TOOL_RESULT, childSuspendedToolResult, "childJobId", 42L),
                    null));

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME), data(true, null),
                Map.of(), EXTENSIONS,
                context, null);

            assertThat(resumeData).isEqualTo(childSuspendedToolResult);
        }

        @Test
        void testResumingAnApprovedToolThatSuspendsKeepsTheAgentSuspendedWithoutCallingTheModel() throws Exception {
            String gateSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:gate";
            String childSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:child";

            AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
                ConversationState.from(
                    List.of(
                        new UserMessage("send the message"),
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        "call_1", GATED_TOOL_NAME, gateSuspendedToolResult)))
                            .build())),
                List.of(new PendingToolCall("call_1", gateSuspendedToolResult, null, null, null)));

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn(childSuspendedToolResult);
            when(context.getSuspend()).thenReturn(
                new ActionContext.Suspend(
                    Map.of(ToolSuspension.SUSPENDED_TOOL_RESULT, childSuspendedToolResult, "childJobId", 42L),
                    null));

            Map<String, Object> continueParameters = new HashMap<>();

            continueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_NAME, GATED_TOOL_NAME);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_INPUT, GATED_TOOL_INPUT);

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = action.buildResumedRequestSpec(
                NO_SIMULATION_INPUT, Map.of(), EXTENSIONS, ParametersFactory.create(continueParameters),
                ParametersFactory.create(Map.of("approved", true)), null, (ActionContext) context);

            assertThat(chatClientRequestSpec).isNull();

            ArgumentCaptor<ActionContext.Suspend> suspendCaptor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

            verify(context).suspend(suspendCaptor.capture());

            ActionContext.Suspend suspend = suspendCaptor.getValue();

            Map<String, Object> suspendedContinueParameters = new HashMap<>(suspend.continueParameters());

            assertThat(suspendedContinueParameters)
                .containsEntry("childJobId", 42L)
                .containsEntry(ToolSuspension.SUSPENDED_TOOL_RESULT, childSuspendedToolResult);
            assertThat(suspendedContinueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY))
                .usingRecursiveComparison()
                .ignoringFields("pending.clusterElementCallId", "pending.workflowNodeName")
                .isEqualTo(agentToolSuspension);
        }

        @Test
        void testApprovedToolNestedUnderAnApprovalGateIsRecordedUnderItsOwnNode() throws Exception {
            stubApprovalGate();

            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            List<ClusterElementCallRecord> records;

            try {
                action.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                    data(true, null), Map.of(),
                    GATED_EXTENSIONS, context, new ClusterElementCallRef("gate-call", "approvalToolGate_1"));
            } finally {
                records = ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            assertThat(records).hasSize(1);

            ClusterElementCallRecord callRecord = records.getFirst();

            assertThat(callRecord.parentId()).isEqualTo("gate-call");
            assertThat(callRecord.workflowNodeName()).isEqualTo("slack_1");
            assertThat(callRecord.componentName()).isEqualTo("slack");
            assertThat(callRecord.status()).isEqualTo(ClusterElementCallRecord.Status.COMPLETED);
        }

        @Test
        void testResumingAnApprovedToolThatSuspendsRecordsTheApprovalAndResumesTheToolCall() throws Exception {
            stubApprovalGate();

            String gateSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:gate";
            String childSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:child";

            AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
                ConversationState.from(
                    List.of(
                        new UserMessage("send the message"),
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        "call_1", GATED_TOOL_NAME, gateSuspendedToolResult)))
                            .build())),
                List.of(
                    new PendingToolCall("call_1", gateSuspendedToolResult, null, "gate-call", "approvalToolGate_1")));

            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn(childSuspendedToolResult);
            when(context.getSuspend()).thenReturn(
                new ActionContext.Suspend(
                    Map.of(ToolSuspension.SUSPENDED_TOOL_RESULT, childSuspendedToolResult, "childJobId", 42L),
                    null));

            Map<String, Object> continueParameters = new HashMap<>();

            continueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_NAME, GATED_TOOL_NAME);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_INPUT, GATED_TOOL_INPUT);

            List<ClusterElementCallRecord> records;

            try {
                action.buildResumedRequestSpec(
                    NO_SIMULATION_INPUT, Map.of(), GATED_EXTENSIONS, ParametersFactory.create(continueParameters),
                    ParametersFactory.create(Map.of("approved", true, "comment", "ship it")), null,
                    (ActionContext) context);
            } finally {
                records = ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            ArgumentCaptor<ActionContext.Suspend> suspendCaptor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

            verify(context).suspend(suspendCaptor.capture());

            ActionContext.Suspend suspend = suspendCaptor.getValue();

            Map<String, ?> suspendedContinueParameters = suspend.continueParameters();

            AgentToolSuspension resumedAgentToolSuspension =
                (AgentToolSuspension) suspendedContinueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

            assertThat(records).hasSize(2);

            ClusterElementCallRecord gateRecord = findRecord(records, "gate-call");

            assertThat(gateRecord.status()).isEqualTo(ClusterElementCallRecord.Status.APPROVED);
            assertThat(gateRecord.output()).contains("\"comment\":\"ship it\"");

            ClusterElementCallRecord toolRecord = records.get(records.indexOf(gateRecord) == 0 ? 1 : 0);

            assertThat(toolRecord.parentId()).isEqualTo("gate-call");
            assertThat(toolRecord.workflowNodeName()).isEqualTo("slack_1");
            assertThat(toolRecord.status()).isEqualTo(ClusterElementCallRecord.Status.SUSPENDED);

            assertThat(resumedAgentToolSuspension.single()
                .toolCallId()).isEqualTo("call_1");
            assertThat(resumedAgentToolSuspension.single()
                .suspendedToolResult()).isEqualTo(gateSuspendedToolResult);
            assertThat(resumedAgentToolSuspension.single()
                .clusterElementCallId()).isEqualTo(toolRecord.id());
            assertThat(resumedAgentToolSuspension.single()
                .workflowNodeName()).isEqualTo("slack_1");
        }

        @Test
        void testApprovedGatedSubflowToolRegistersABatchOfOneAndIsReportedOnlyOnItsResume() throws Exception {
            stubApprovalGate();

            String gateSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:gate";
            String subflowSuspendedToolResult = "__BYTECHEF_TOOL_SUSPENDED__:subflow";

            AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
                ConversationState.from(
                    List.of(
                        new UserMessage("send the message"),
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        "call_1", GATED_TOOL_NAME, gateSuspendedToolResult)))
                            .build())),
                List.of(
                    new PendingToolCall("call_1", gateSuspendedToolResult, null, "gate-call", "approvalToolGate_1")));

            Map<String, Object> subflowContinueParameters = new HashMap<>();

            subflowContinueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
            subflowContinueParameters.put(
                SubflowRequestConstants.PENDING_SUBFLOWS,
                List.of(
                    new PendingSubflowRequest(subflowSuspendedToolResult, "workflow-1", "inputs", Map.of())));
            subflowContinueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, subflowSuspendedToolResult);

            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class)))
                .thenReturn(subflowSuspendedToolResult);
            when(context.getSuspend()).thenReturn(new ActionContext.Suspend(subflowContinueParameters, null));

            Map<String, Object> continueParameters = new HashMap<>();

            continueParameters.put(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_NAME, GATED_TOOL_NAME);
            continueParameters.put(ToolSuspendConstants.GATED_TOOL_INPUT, GATED_TOOL_INPUT);

            List<ClusterElementCallRecord> records;
            List<ToolExecutionEvent> approvalToolExecutionEvents = new ArrayList<>();

            try {
                action.buildResumedRequestSpec(
                    NO_SIMULATION_INPUT, Map.of(), GATED_EXTENSIONS, ParametersFactory.create(continueParameters),
                    ParametersFactory.create(Map.of("approved", true)), approvalToolExecutionEvents::add,
                    (ActionContext) context);
            } finally {
                records = ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            ArgumentCaptor<ActionContext.Suspend> suspendCaptor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

            verify(context).suspend(suspendCaptor.capture());

            ActionContext.Suspend suspend = suspendCaptor.getValue();

            Map<String, ?> suspendedContinueParameters = suspend.continueParameters();

            PendingToolCall pendingToolCall =
                ((AgentToolSuspension) suspendedContinueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY))
                    .single();

            ClusterElementCallRecord gateRecord = findRecord(records, "gate-call");
            ClusterElementCallRecord toolRecord = records.get(records.indexOf(gateRecord) == 0 ? 1 : 0);

            assertThat(pendingToolCall.toolCallId()).isEqualTo("call_1");
            assertThat(pendingToolCall.suspendedToolResult()).isEqualTo(gateSuspendedToolResult);
            assertThat(pendingToolCall.requestId()).isEqualTo(subflowSuspendedToolResult);
            assertThat(pendingToolCall.clusterElementCallId()).isEqualTo(toolRecord.id());
            assertThat(pendingToolCall.workflowNodeName()).isEqualTo("slack_1");
            assertThat(approvalToolExecutionEvents).isEmpty();

            stubModelLookup();

            Map<String, Object> outcome = subflowOutcome("completed", "result", "sent");
            List<ToolExecutionEvent> toolExecutionEvents = new ArrayList<>();

            try {
                resumeBatch(
                    (AgentToolSuspension) suspendedContinueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY),
                    Map.of(MetadataConstants.SUBFLOW_OUTCOMES, Map.of(subflowSuspendedToolResult, outcome)),
                    toolExecutionEvents::add, createToolCallActionContext());
            } finally {
                ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID);
            }

            assertThat(toolExecutionEvents).singleElement()
                .satisfies(toolExecutionEvent -> {
                    assertThat(toolExecutionEvent.toolName()).isEqualTo(GATED_TOOL_NAME);
                    assertThat(JsonUtils.readMap(String.valueOf(toolExecutionEvent.output()))).isEqualTo(outcome);
                });
        }

        @Test
        @SuppressWarnings("PMD.UnusedLocalVariable")
        void testApprovedRunIsRecordedAsAnAgentCallNestedUnderTheGateCall() throws Exception {
            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ClusterElementCallRecorder recorder = ClusterElementCallRecorder.getInstance();

            List<ClusterElementCallRecord> records;

            try (AutoCloseable handle = recorder.addListener(TOOL_CALL_JOB_ID, event -> {})) {
                action.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                    data(true, "ship it"), Map.of(),
                    EXTENSIONS, context, new ClusterElementCallRef("gate-call", "slack_1"));
            } finally {
                records = recorder.drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            assertThat(records).hasSize(1);

            ClusterElementCallRecord callRecord = records.getFirst();

            assertThat(callRecord.parentId()).isEqualTo("gate-call");
            assertThat(callRecord.workflowNodeName()).isEqualTo("slack_1");
            assertThat(callRecord.componentName()).isEqualTo("slack");
            assertThat(callRecord.toolName()).isEqualTo(GATED_TOOL_NAME);
            assertThat(callRecord.status()).isEqualTo(ClusterElementCallRecord.Status.COMPLETED);
            assertThat(callRecord.input()).isEqualTo(GATED_TOOL_INPUT);
            assertThat(callRecord.output()).isEqualTo("message sent: ts=1721");
        }

        @Test
        void testApprovedRunFailureIsRecordedAsAFailedAgentCall() throws Exception {
            when(context.getJobId()).thenReturn(TOOL_CALL_JOB_ID);
            when(context.getTaskExecutionId()).thenReturn(TOOL_CALL_TASK_EXECUTION_ID);
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class)))
                .thenThrow(new IllegalStateException("slack is down"));

            String resumeData;
            List<ClusterElementCallRecord> records;

            try {
                resumeData = action.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                    data(true, null), Map.of(), EXTENSIONS,
                    context, null);
            } finally {
                records = ClusterElementCallRecorder.getInstance()
                    .drain(TOOL_CALL_TASK_EXECUTION_ID)
                    .records();
            }

            assertThat(resumeData).contains("slack is down");
            assertThat(records).hasSize(1);
            assertThat(records.getFirst()
                .status()).isEqualTo(ClusterElementCallRecord.Status.FAILED);
        }

        @Test
        void testApprovedExecutesToolWithOriginalArgumentsAndReportsResult() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(true, "ship it"), Map.of(), EXTENSIONS, context, null);

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));

            assertThat(resumeData)
                .contains("approvedByReviewer")
                .contains("message sent: ts=1721")
                .contains("ship it");
        }

        @Test
        void testRejectedFeedsDenialWithCommentWithoutExecutingTheTool() throws Exception {
            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(false, "not now"), Map.of(), EXTENSIONS, context, null);

            assertThat(resumeData)
                .contains("denied")
                .contains("Denied by reviewer: not now");

            verifyNoInteractions(aiAgentToolFacade);
            verifyNoInteractions(toolCallback);
        }

        @Test
        void testApprovedCarriesVerifiedReviewerIdentity() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(true, "@jane"), Map.of(), EXTENSIONS, context, null);

            assertThat(resumeData)
                .contains("approvedByReviewer")
                .contains("\"reviewer\"")
                .contains("@jane");
        }

        @Test
        void testRejectedCarriesVerifiedReviewerIdentity() throws Exception {
            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(false, "@jane"), Map.of(), EXTENSIONS, context, null);

            assertThat(resumeData)
                .contains("denied")
                .contains("\"deniedBy\"")
                .contains("@jane");

            verifyNoInteractions(toolCallback);
        }

        @Test
        void testApprovedButToolNoLongerConfiguredFailsLoudly() {
            assertThatThrownBy(
                () -> action.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters("REMOVED_TOOL"),
                    data(true, null), Map.of(), EXTENSIONS, context, null))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("REMOVED_TOOL");
        }

        @Test
        void testAnInterruptedApprovedToolEndsTheTurn() {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class)))
                .thenThrow(new RuntimeException("Request failed", new InterruptedException()));

            try {
                assertThatThrownBy(() -> action.resolveGatedToolResumeData(
                    NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                    data(true, null), Map.of(), EXTENSIONS, context, null))
                        .isInstanceOf(CancellationException.class);
            } finally {
                assertThat(Thread.interrupted()).isTrue();
            }
        }

        @Test
        void testApprovedToolFailureIsReportedAsErrorInsteadOfPropagating() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class)))
                .thenThrow(new RuntimeException("connection refused"));

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(true, null), Map.of(), EXTENSIONS, context, null);

            assertThat(resumeData)
                .contains("approvedByReviewer")
                .contains("connection refused")
                .doesNotContain("\"result\"");
        }

        @Test
        void testApprovedResumeOfAGatedToolUnderRulesExecutesOnceWithoutSuspendingAgain() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new ComponentRuleEnforcer.Decision.Allow());

            AiAgentUtilsApprovalToolGate approvalGate = new AiAgentUtilsApprovalToolGate(
                new ClusterElementToolCallbacks(
                    aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer)),
                clusterElementDefinitionService);

            ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> approvalGateDefinition =
                approvalGate.clusterElementDefinition;

            when(clusterElementDefinitionService.getClusterElement("aiAgentUtils", 1, "approvalToolGate"))
                .thenReturn(approvalGateDefinition.getElement());

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(true, null), Map.of(), GATED_EXTENSIONS, context, null);

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));
            verify(componentRuleEnforcer).enforceBeforeCall(any());
            verify(context, never()).suspend(any());

            assertThat(resumeData)
                .contains("approvedByReviewer")
                .contains("message sent: ts=1721");
        }

        @Test
        void testAGateOnlyApprovalStillRaisesTheApprovalOfARuleRequiringIt() throws Exception {
            when(context.isEditorEnvironment()).thenReturn(true);

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenAnswer(invocation -> {
                ComponentRuleEnforcer.ToolCall toolCall = invocation.getArgument(0);

                if (toolCall.approvedBy() != null) {
                    return new ComponentRuleEnforcer.Decision.Allow();
                }

                return new ComponentRuleEnforcer.Decision.RequireApproval(
                    List.of(7L), "Approve tool call: " + GATED_TOOL_NAME, "Rule 7", Instant.now(), List.of(), List.of(),
                    null, null);
            });

            com.bytechef.platform.component.domain.ClusterElementDefinition gatedToolDefinition = mock(
                com.bytechef.platform.component.domain.ClusterElementDefinition.class);

            when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), anyInt(), anyString()))
                .thenReturn(gatedToolDefinition);

            AiAgentUtilsApprovalToolGate approvalGate = new AiAgentUtilsApprovalToolGate(
                new ClusterElementToolCallbacks(
                    aiAgentToolFacade, clusterElementDefinitionService, List.of(componentRuleEnforcer)),
                clusterElementDefinitionService);

            ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> approvalGateDefinition =
                approvalGate.clusterElementDefinition;

            when(clusterElementDefinitionService.getClusterElement("aiAgentUtils", 1, "approvalToolGate"))
                .thenReturn(approvalGateDefinition.getElement());

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(true, "@jane"), Map.of(), GATED_EXTENSIONS, context, null);

            ArgumentCaptor<ComponentRuleEnforcer.ToolCall> checkToolCallCaptor =
                ArgumentCaptor.forClass(ComponentRuleEnforcer.ToolCall.class);

            verify(componentRuleEnforcer).enforceBeforeCall(checkToolCallCaptor.capture());
            verify(componentRuleEnforcer, never()).recordApprovalResolution(any(), any(), anyBoolean(), any(), any());
            verify(toolCallback, never()).call(anyString(), any(ToolContext.class));

            ComponentRuleEnforcer.ToolCall checkToolCall = checkToolCallCaptor.getValue();

            assertThat(checkToolCall.approvedBy()).isNull();
            assertThat(resumeData).contains("needs human approval");
        }

        @Test
        void testApprovedRuleRaisedApprovalRecordsTheResolutionAndReExecutesAsTheReviewer() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");
            when(context.getJobId()).thenReturn(11L);
            when(context.getTaskExecutionId()).thenReturn(7L);

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new ComponentRuleEnforcer.Decision.Allow());

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters(), continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(true, "@jane"), Map.of(), EXTENSIONS, context, null);

            ArgumentCaptor<ComponentRuleEnforcer.ToolCall> resolutionToolCallCaptor =
                ArgumentCaptor.forClass(ComponentRuleEnforcer.ToolCall.class);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), resolutionToolCallCaptor.capture(), eq(true), eq("@jane"), isNull());

            ComponentRuleEnforcer.ToolCall resolutionToolCall = resolutionToolCallCaptor.getValue();

            assertThat(resolutionToolCall.componentName()).isEqualTo("slack");
            assertThat(resolutionToolCall.toolName()).isEqualTo("sendMessage");
            assertThat(resolutionToolCall.toolCallName()).isEqualTo(GATED_TOOL_NAME);
            assertThat(resolutionToolCall.jobId()).isEqualTo(11L);
            assertThat(resolutionToolCall.taskExecutionId()).isEqualTo(7L);

            ArgumentCaptor<ComponentRuleEnforcer.ToolCall> checkToolCallCaptor =
                ArgumentCaptor.forClass(ComponentRuleEnforcer.ToolCall.class);

            verify(componentRuleEnforcer).enforceBeforeCall(checkToolCallCaptor.capture());

            ComponentRuleEnforcer.ToolCall checkToolCall = checkToolCallCaptor.getValue();

            assertThat(checkToolCall.approvedBy()).isEqualTo("@jane");
            assertThat(resumeData).contains("message sent: ts=1721");
        }

        @Test
        void testAnApprovalWithoutAReviewerDoesNotSatisfyARule() throws Exception {
            when(context.getJobId()).thenReturn(11L);
            when(context.getTaskExecutionId()).thenReturn(7L);

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters(), continueParameters(GATED_TOOL_NAME), data(true, null),
                Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), any(), eq(false), isNull(), eq(ComponentRuleEnforcer.ANONYMOUS_REVIEWER));
            verify(componentRuleEnforcer, never()).enforceBeforeCall(any());
            verifyNoInteractions(toolCallback);

            assertThat(resumeData)
                .contains("\"denied\":true")
                .contains("without an identified reviewer");
        }

        @Test
        void testTheUserWhoStartedTheRunCannotApproveARule() throws Exception {
            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters("Jane@example.com"), continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(true, "jane@example.com"), Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), any(), eq(false), eq("jane@example.com"), eq(ComponentRuleEnforcer.SELF_APPROVAL));
            verify(componentRuleEnforcer, never()).enforceBeforeCall(any());
            verifyNoInteractions(toolCallback);

            assertThat(resumeData)
                .contains("\"denied\":true")
                .contains("the person who started the run cannot approve it");
        }

        @Test
        void testAnotherUserApprovesARuleOfAKnownUser() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new ComponentRuleEnforcer.Decision.Allow());

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters("jane@example.com"), continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(true, "admin@example.com"), Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), any(), eq(true), eq("admin@example.com"), isNull());

            assertThat(resumeData).contains("message sent: ts=1721");
        }

        @Test
        void testTheUserWhoStartedTheRunCanRejectARuleApproval() throws Exception {
            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters("jane@example.com"), continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(false, "jane@example.com"), Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), any(), eq(false), eq("jane@example.com"), isNull());
            verifyNoInteractions(toolCallback);
        }

        @Test
        void testAGateOnlyApprovalWithoutAReviewerStillRunsTheTool() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            String resumeData = action.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(true, null), Map.of(), EXTENSIONS, context, null);

            assertThat(resumeData).contains("message sent: ts=1721");
        }

        @Test
        void testDeniedRuleRaisedApprovalRecordsARejectionWithoutExecutingTheTool() throws Exception {
            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            String resumeData = governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, ruleContinueParameters(), continueParameters(GATED_TOOL_NAME),
                dataWithApprovedBy(false, "@jane"), Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer).recordApprovalResolution(
                eq(List.of(7L)), any(), eq(false), eq("@jane"), isNull());
            verify(componentRuleEnforcer, never()).enforceBeforeCall(any());
            verifyNoInteractions(toolCallback);

            assertThat(resumeData).contains("denied");
        }

        @Test
        void testGateRaisedApprovalRecordsNoRuleResolution() throws Exception {
            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

            when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new ComponentRuleEnforcer.Decision.Allow());

            AbstractAiAgentChatAction governedAction = new AbstractAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> mock(ToolCallingManager.class),
                List.of(componentRuleEnforcer), List.of(), List.of()) {};

            governedAction.resolveGatedToolResumeData(
                NO_SIMULATION_INPUT, NO_RULE_CONTINUE_PARAMETERS, continueParameters(GATED_TOOL_NAME),
                data(true, null), Map.of(), EXTENSIONS, context, null);

            verify(componentRuleEnforcer, never()).recordApprovalResolution(any(), any(), anyBoolean(), any(), any());
        }

        @Test
        void testDenyWithACommentAfterATestRunPause() throws Exception {
            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, GATED_TOOL_INPUT));

            ActionContext.Suspend suspend = pauseTestRun();

            assertThat(getInteraction(suspend)).containsEntry("toolName", GATED_TOOL_NAME);

            ChatResponse chatResponse = resumeTestRun(
                suspend, Map.of("approved", false, "comment", "not now"), new AtomicReference<>());

            assertThat(getText(chatResponse)).isEqualTo("done");
            assertThat(getLastToolResult(chatModel))
                .contains("\"denied\":true")
                .contains("Denied by reviewer: not now");

            verify(toolCallback, never()).call(anyString(), any());
        }

        @Test
        void testApproveAfterATestRunPause() throws Exception {
            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, GATED_TOOL_INPUT));

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ActionContext.Suspend suspend = pauseTestRun();

            verify(toolCallback, never()).call(anyString(), any());

            AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();

            ChatResponse chatResponse = resumeTestRun(
                suspend, Map.of("approved", true, "comment", "ship it"), suspendReference);

            assertThat(getText(chatResponse)).isEqualTo("done");
            assertThat(suspendReference.get()).isNull();
            assertThat(getLastToolResult(chatModel))
                .contains("message sent: ts=1721")
                .contains("ship it");

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));
        }

        @Test
        void testNobodyIsAskedToApproveARefusedToolCall() throws Exception {
            workspaceGuardrailsProviders = List.of((_, _, _) -> Optional.of(new RefusingWorkspaceGuardrails("masked")));

            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, "{\"text\":\"masked\"}"));

            assertThat(startTestRun(createTestRunExtensions())).isNull();
            assertThat(getLastToolResult(chatModel)).contains("refused");

            verify(toolCallback, never()).call(anyString(), any());
        }

        @Test
        void testApprovedToolCallIsCheckedAgainstThePolicyOfTheResumedRun() throws Exception {
            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, GATED_TOOL_INPUT));

            ActionContext.Suspend suspend = pauseTestRun();

            workspaceGuardrailsProviders = List.of(
                (_, _, _) -> Optional.of(new RefusingWorkspaceGuardrails(GATED_TOOL_INPUT)));

            resumeTestRun(suspend, Map.of("approved", true), new AtomicReference<>());

            assertThat(getLastToolResult(chatModel)).contains("refused");

            verify(toolCallback, never()).call(anyString(), any());
        }

        @Test
        void testSecondGatedCallInOneTurnPausesAgain() throws Exception {
            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, GATED_TOOL_INPUT),
                new AssistantMessage.ToolCall("call-2", "function", SECOND_GATED_TOOL_NAME, "{\"to\":\"jane\"}"));

            when(toolCallback.call(eq(GATED_TOOL_INPUT), any(ToolContext.class))).thenReturn("message sent: ts=1721");

            ActionContext.Suspend firstSuspend = pauseTestRun();

            assertThat(getInteraction(firstSuspend))
                .containsEntry("toolName", GATED_TOOL_NAME)
                .containsEntry("toolInput", GATED_TOOL_INPUT);

            AtomicReference<ActionContext.@Nullable Suspend> secondSuspendReference = new AtomicReference<>();

            resumeTestRun(firstSuspend, Map.of("approved", true), secondSuspendReference);

            ActionContext.Suspend secondSuspend = Objects.requireNonNull(secondSuspendReference.get());

            assertThat(getInteraction(secondSuspend))
                .containsEntry("type", "approval_request")
                .containsEntry("toolName", SECOND_GATED_TOOL_NAME)
                .containsEntry("toolInput", "{\"to\":\"jane\"}");
            assertThat(GatedToolSuspension.from(secondSuspend.continueParameters()))
                .contains(new GatedToolSuspension(SECOND_GATED_TOOL_NAME, "{\"to\":\"jane\"}"));
            assertThat(chatModel.getPrompts()).hasSize(1);

            verify(toolCallback).call(eq(GATED_TOOL_INPUT), any(ToolContext.class));
            verify(secondToolCallback, never()).call(anyString(), any());
        }

        @Test
        void testSecondGatedCallAsksAgainAfterADeniedFirstCall() throws Exception {
            String secondToolInput = "{\"to\":\"jane\"}";

            ScriptedToolCallChatModel chatModel = stubGatedTestRun(
                List.of(
                    List.of(
                        new AssistantMessage.ToolCall("call-1", "function", GATED_TOOL_NAME, GATED_TOOL_INPUT),
                        new AssistantMessage.ToolCall("call-2", "function", SECOND_GATED_TOOL_NAME, secondToolInput)),
                    List.of(
                        new AssistantMessage.ToolCall(
                            "call-3", "function", SECOND_GATED_TOOL_NAME, secondToolInput))));

            when(secondToolCallback.call(eq(secondToolInput), any(ToolContext.class))).thenReturn("email sent: id=7");

            ActionContext.Suspend firstSuspend = pauseTestRun();

            assertThat(getInteraction(firstSuspend)).containsEntry("toolName", GATED_TOOL_NAME);

            AtomicReference<ActionContext.@Nullable Suspend> secondSuspendReference = new AtomicReference<>();

            resumeTestRun(firstSuspend, Map.of("approved", false, "comment", "not now"), secondSuspendReference);

            List<Prompt> prompts = chatModel.getPrompts();

            assertThat(prompts).hasSize(2);

            List<ToolResponseMessage.ToolResponse> toolResponses = getLastToolResponses(prompts.getLast());

            assertThat(toolResponses).hasSize(2);

            ToolResponseMessage.ToolResponse deniedToolResponse = toolResponses.getFirst();

            assertThat(deniedToolResponse.id()).isEqualTo("call-1");
            assertThat(deniedToolResponse.responseData())
                .contains("\"denied\":true")
                .contains("Denied by reviewer: not now");
            assertThat(toolResponses.getLast()).isEqualTo(
                new ToolResponseMessage.ToolResponse(
                    "call-2", SECOND_GATED_TOOL_NAME, SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT));

            ActionContext.Suspend secondSuspend = Objects.requireNonNull(secondSuspendReference.get());

            assertThat(getInteraction(secondSuspend))
                .containsEntry("type", "approval_request")
                .containsEntry("toolName", SECOND_GATED_TOOL_NAME)
                .containsEntry("toolInput", secondToolInput);

            verify(toolCallback, never()).call(anyString(), any());
            verify(secondToolCallback, never()).call(anyString(), any());

            AtomicReference<ActionContext.@Nullable Suspend> thirdSuspendReference = new AtomicReference<>();

            ChatResponse chatResponse = resumeTestRun(secondSuspend, Map.of("approved", true), thirdSuspendReference);

            assertThat(getText(chatResponse)).isEqualTo("done");
            assertThat(thirdSuspendReference.get()).isNull();
            assertThat(prompts).hasSize(3);
            assertThat(getLastToolResponses(prompts.getLast()))
                .singleElement()
                .satisfies(toolResponse -> {
                    assertThat(toolResponse.id()).isEqualTo("call-3");
                    assertThat(toolResponse.responseData()).contains("email sent: id=7");
                });

            verify(toolCallback, never()).call(anyString(), any());
            verify(secondToolCallback).call(eq(secondToolInput), any(ToolContext.class));
        }

        @Test
        void testAnswerResumesTheTool() throws Exception {
            ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> askUserQuestionToolDefinition =
                AiAgentUtilsAskUserQuestionTool.of(
                    clusterElementDefinitionService, mock(JobService.class), mock());

            when(clusterElementDefinitionService.getClusterElement("aiAgentUtils", 1, "askUserQuestionTool"))
                .thenReturn(askUserQuestionToolDefinition.getElement());

            ScriptedToolCallChatModel chatModel = stubTestRunModel(
                new AssistantMessage.ToolCall("call-1", "function", "AskUserQuestionTool", QUESTION_TOOL_INPUT));

            ActionContext.Suspend suspend = pauseTestRun(createQuestionExtensions());

            assertThat(getInteraction(suspend))
                .containsEntry("type", "ask_user_question")
                .containsKey("questions");

            AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();

            ChatResponse chatResponse = resumeTestRun(
                createQuestionExtensions(), suspend, Map.of("answer", "Alpha"), suspendReference);

            assertThat(getText(chatResponse)).isEqualTo("done");
            assertThat(suspendReference.get()).isNull();
            assertThat(getLastToolResult(chatModel)).isEqualTo("{\"answer\":\"Alpha\"}");
        }

        @ParameterizedTest
        @CsvSource({
            "true, ship it", "false, not now"
        })
        void testDecisionAndCommentResumeTheRequestApprovalTool(boolean approved, String comment) throws Exception {
            stubRequestApprovalTool();

            ScriptedToolCallChatModel chatModel = stubTestRunModel(
                new AssistantMessage.ToolCall(
                    "call-1", "function", REQUEST_APPROVAL_TOOL_NAME, "{\"formTitle\":\"Refund order 42\"}"));

            ActionContext.Suspend suspend = pauseTestRun(createRequestApprovalExtensions());

            assertThat(getInteraction(suspend))
                .containsEntry("type", "approval_request")
                .containsEntry("formTitle", "Refund order 42")
                .doesNotContainKey("toolName");

            AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();

            ChatResponse chatResponse = resumeTestRun(
                createRequestApprovalExtensions(), suspend, Map.of("approved", approved, "comment", comment),
                suspendReference);

            Map<String, ?> toolResult = JsonUtils.readMap(getLastToolResult(chatModel));

            assertThat(getText(chatResponse)).isEqualTo("done");
            assertThat(suspendReference.get()).isNull();
            assertThat(toolResult).isEqualTo(Map.of("approved", approved, "comment", comment));
        }

        private void stubRequestApprovalTool() throws Exception {
            ClusterElementDefinition<MultipleConnectionsToolFunction> requestApprovalToolDefinition =
                RequestApprovalApprovalTool.of(clusterElementDefinitionService);

            MultipleConnectionsToolFunction requestApprovalToolFunction = requestApprovalToolDefinition.getElement();

            when(clusterElementDefinitionService.getClusterElement("approval", 1, "requestApproval"))
                .thenReturn(requestApprovalToolFunction);
            when(aiAgentToolFacade.getFunctionToolCallback(any(), anyMap(), isNull(), any())).thenAnswer(
                invocation -> createRequestApprovalToolCallback(
                    requestApprovalToolFunction, invocation.getArgument(3)));
        }

        private static ToolCallback createRequestApprovalToolCallback(
            MultipleConnectionsToolFunction requestApprovalToolFunction, ActionContext actionContext) {

            ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

            lenient().when(clusterElementContext.isEditorEnvironment())
                .thenReturn(true);
            lenient().when(clusterElementContext.toActionContext("approval", 1, "requestApproval", null))
                .thenReturn(actionContext);

            Function<Map<String, Object>, Object> toolFunction = request -> {
                try {
                    return requestApprovalToolFunction.apply(
                        ParametersFactory.create(request), ParametersFactory.create(Map.of()),
                        ParametersFactory.create(Map.of()), Map.of(), clusterElementContext);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            };

            return FunctionToolCallback.builder(REQUEST_APPROVAL_TOOL_NAME, toolFunction)
                .description("Request an approval")
                .inputType(Map.class)
                .build();
        }

        private static Parameters createRequestApprovalExtensions() {
            return ParametersFactory.create(
                Map.of(
                    "clusterElements",
                    Map.of(
                        "model", buildModelClusterElement(),
                        "tools",
                        List.of(
                            Map.of(
                                "name", "requestApproval_1",
                                "type", "approval/v1/requestApproval",
                                "parameters", Map.of())))));
        }

        private ScriptedToolCallChatModel stubTestRunModel(AssistantMessage.ToolCall... toolCalls) throws Exception {
            return stubTestRunModel(List.of(List.of(toolCalls)));
        }

        private ScriptedToolCallChatModel stubTestRunModel(List<List<AssistantMessage.ToolCall>> toolCallRounds)
            throws Exception {

            ScriptedToolCallChatModel chatModel = new ScriptedToolCallChatModel(toolCallRounds);
            ModelFunction modelFunction = mock(ModelFunction.class);

            when(clusterElementDefinitionService.<ModelFunction>getClusterElement("testComponent", 1, "testModel"))
                .thenReturn(modelFunction);
            when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> chatModel);

            return chatModel;
        }

        private ScriptedToolCallChatModel stubGatedTestRun(AssistantMessage.ToolCall... toolCalls) throws Exception {
            return stubGatedTestRun(List.of(List.of(toolCalls)));
        }

        private ScriptedToolCallChatModel stubGatedTestRun(List<List<AssistantMessage.ToolCall>> toolCallRounds)
            throws Exception {

            stubApprovalGate();

            ScriptedToolCallChatModel chatModel = stubTestRunModel(toolCallRounds);

            when(clusterElementDefinitionService.getClusterElement("email", 1, "send"))
                .thenReturn(mock(MultipleConnectionsToolFunction.class));
            lenient().when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), eq(1), anyString()))
                .thenReturn(mock(com.bytechef.platform.component.domain.ClusterElementDefinition.class));
            when(secondToolCallback.getToolDefinition()).thenReturn(
                DefaultToolDefinition.builder()
                    .name(SECOND_GATED_TOOL_NAME)
                    .description("Send an email")
                    .inputSchema("{}")
                    .build());
            when(aiAgentToolFacade.getFunctionToolCallback(any(), anyMap(), isNull(), any())).thenAnswer(
                invocation -> {
                    ClusterElement clusterElement = invocation.getArgument(0);

                    return "email_1".equals(clusterElement.getWorkflowNodeName()) ? secondToolCallback : toolCallback;
                });

            return chatModel;
        }

        private ActionContext.Suspend pauseTestRun() throws Exception {
            return pauseTestRun(createTestRunExtensions());
        }

        private ActionContext.Suspend pauseTestRun(Parameters extensions) throws Exception {
            return Objects.requireNonNull(startTestRun(extensions));
        }

        private ActionContext.@Nullable Suspend startTestRun(Parameters extensions) throws Exception {
            AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();
            ActionContextAware actionContext = createPausableTestRunContext(suspendReference);

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = createTestRunAction().getChatClientRequestSpec(
                NO_SIMULATION_INPUT, TEST_RUN_CONNECTIONS, extensions, null, actionContext,
                List.of(new UserMessage("send the message")), false);

            chatClientRequestSpec.toolContext(new AiAgentToolContext(actionContext).toMap());

            chatClientRequestSpec.call()
                .chatResponse();

            return suspendReference.get();
        }

        private ChatResponse resumeTestRun(
            ActionContext.Suspend suspend, Map<String, Object> data,
            AtomicReference<ActionContext.@Nullable Suspend> suspendReference) throws Exception {

            return resumeTestRun(createTestRunExtensions(), suspend, data, suspendReference);
        }

        private ChatResponse resumeTestRun(
            Parameters extensions, ActionContext.Suspend suspend, Map<String, Object> data,
            AtomicReference<ActionContext.@Nullable Suspend> suspendReference) throws Exception {

            Map<String, ?> continueParameters = JsonUtils.readMap(JsonUtils.write(suspend.continueParameters()));

            ChatClient.ChatClientRequestSpec chatClientRequestSpec = createTestRunAction().buildResumedRequestSpec(
                NO_SIMULATION_INPUT, TEST_RUN_CONNECTIONS, extensions,
                ParametersFactory.create(continueParameters), ParametersFactory.create(data), null,
                createPausableTestRunContext(suspendReference));

            ChatClient.CallResponseSpec callResponseSpec = Objects.requireNonNull(chatClientRequestSpec)
                .call();

            return Objects.requireNonNull(callResponseSpec.chatResponse());
        }

        private TestAiAgentChatAction createTestRunAction() {
            return new TestAiAgentChatAction(
                aiAgentToolFacade, clusterElementDefinitionService, ToolCallingManager.builder()
                    .build(),
                workspaceGuardrailsProviders);
        }

        private static ActionContextAware createPausableTestRunContext(
            AtomicReference<ActionContext.@Nullable Suspend> suspendReference) {

            ActionContextAware actionContext = mock(ActionContextAware.class);

            lenient().when(actionContext.isEditorEnvironment())
                .thenReturn(true);
            lenient().when(actionContext.isPausableTestRun())
                .thenReturn(true);
            lenient().when(actionContext.getSuspend())
                .thenAnswer(invocation -> suspendReference.get());

            lenient().doAnswer(invocation -> {
                suspendReference.set(invocation.getArgument(0));

                return null;
            })
                .when(actionContext)
                .suspend(any());

            return actionContext;
        }

        private static Parameters createQuestionExtensions() {
            return ParametersFactory.create(
                Map.of(
                    "clusterElements",
                    Map.of(
                        "model", buildModelClusterElement(),
                        "tools",
                        List.of(
                            Map.of(
                                "name", "askUserQuestionTool_1",
                                "type", "aiAgentUtils/v1/askUserQuestionTool",
                                "parameters", Map.of())))));
        }

        private static Parameters createTestRunExtensions() {
            return ParametersFactory.create(
                Map.of(
                    "clusterElements",
                    Map.of(
                        "model", buildModelClusterElement(),
                        "tools",
                        List.of(
                            Map.of(
                                "name", "approvalToolGate_1",
                                "type", "aiAgentUtils/v1/approvalToolGate",
                                "parameters", Map.of("name", "Outbound messages"),
                                "clusterElements",
                                Map.of(
                                    "tools",
                                    List.of(
                                        Map.of(
                                            "name", "slack_1",
                                            "type", "slack/v1/sendMessage",
                                            "parameters", Map.of()),
                                        Map.of(
                                            "name", "email_1",
                                            "type", "email/v1/send",
                                            "parameters", Map.of()))))))));
        }

        @SuppressWarnings("unchecked")
        private static Map<String, Object> getInteraction(ActionContext.Suspend suspend) {
            Map<String, ?> continueParameters = suspend.continueParameters();

            assertThat(continueParameters)
                .containsKey(MetadataConstants.TEST_RUN_INTERACTION)
                .doesNotContainKey(MetadataConstants.APPROVAL_RESUME);

            return (Map<String, Object>) continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION);
        }

        private static String getLastToolResult(ScriptedToolCallChatModel chatModel) {
            List<Prompt> prompts = chatModel.getPrompts();

            assertThat(prompts).hasSize(2);

            List<ToolResponseMessage.ToolResponse> toolResponses = getLastToolResponses(prompts.getLast());

            assertThat(toolResponses).hasSize(1);

            ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

            return toolResponse.responseData();
        }

        private static List<ToolResponseMessage.ToolResponse> getLastToolResponses(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();

            ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.getLast();

            return toolResponseMessage.getResponses();
        }

        private static @Nullable String getText(ChatResponse chatResponse) {
            Generation generation = Objects.requireNonNull(chatResponse.getResult());

            AssistantMessage assistantMessage = generation.getOutput();

            return assistantMessage.getText();
        }

        private static Parameters ruleContinueParameters() {
            return ParametersFactory.create(
                Map.of(
                    ToolSuspendConstants.RULE_IDS, List.of(7),
                    ToolSuspendConstants.RULE_COMPONENT_NAME, "slack",
                    ToolSuspendConstants.RULE_TOOL_NAME, "sendMessage"));
        }

        private static Parameters ruleContinueParameters(String triggeredBy) {
            return ParametersFactory.create(
                Map.of(
                    ToolSuspendConstants.RULE_IDS, List.of(7),
                    ToolSuspendConstants.RULE_COMPONENT_NAME, "slack",
                    ToolSuspendConstants.RULE_TOOL_NAME, "sendMessage",
                    ToolSuspendConstants.RULE_TRIGGERED_BY, triggeredBy));
        }

        private void stubApprovalGate() {
            AiAgentUtilsApprovalToolGate aiAgentUtilsApprovalToolGate = new AiAgentUtilsApprovalToolGate(
                new ClusterElementToolCallbacks(aiAgentToolFacade, clusterElementDefinitionService, List.of()),
                clusterElementDefinitionService);

            ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> approvalGateDefinition =
                aiAgentUtilsApprovalToolGate.clusterElementDefinition;

            when(clusterElementDefinitionService.getClusterElement("aiAgentUtils", 1, "approvalToolGate"))
                .thenReturn(approvalGateDefinition.getElement());
        }

        private static ClusterElementCallRecord findRecord(List<ClusterElementCallRecord> records, String id) {
            for (ClusterElementCallRecord record : records) {
                if (id.equals(record.id())) {
                    return record;
                }
            }

            throw new AssertionError("No call record with id " + id);
        }

        private static GatedToolSuspension continueParameters(String gatedToolName) {
            Map<String, Object> continueParameters = Map.of(
                ToolSuspendConstants.GATED_TOOL_NAME, gatedToolName,
                ToolSuspendConstants.GATED_TOOL_INPUT, GATED_TOOL_INPUT);

            return GatedToolSuspension.from(continueParameters)
                .orElseThrow();
        }

        private static GateDecision data(boolean approved, String comment) {
            return GateDecision.from(
                comment == null ? Map.of("approved", approved) : Map.of("approved", approved, "comment", comment));
        }

        private static GateDecision dataWithApprovedBy(boolean approved, String approvedBy) {
            return GateDecision.from(Map.of("approved", approved, "approvedBy", approvedBy));
        }
    }

    private static class TestAiAgentChatAction extends AbstractAiAgentChatAction {

        TestAiAgentChatAction(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager) {

            this(aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, List.of());
        }

        TestAiAgentChatAction(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

            super(aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of(), List.of(),
                workspaceGuardrailsProviders);
        }
    }
}
