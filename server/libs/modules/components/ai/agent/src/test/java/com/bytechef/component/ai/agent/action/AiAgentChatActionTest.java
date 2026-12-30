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

import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.COMPONENT_DISABLED_MESSAGE;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.CONVERSATION_ID;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.FAILING_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.LOOK_UP_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.LOOK_UP_TOOL_RESULT;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.SUSPENDING_TOOL_NAME;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.USER_PROMPT;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createActionContext;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createChatModel;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createClusterElementDefinitionService;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createConnectionParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createExtensions;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createInputParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createInputParametersWithoutResponse;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.createToolCallingManagerFactory;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.disableTestTools;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.findLastToolResponseMessage;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.mockJson;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.textResponse;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toPersistedContinueParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toPersistedGatedToolContinueParameters;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toolCall;
import static com.bytechef.component.ai.agent.action.AiAgentResumeTestSupport.toolCallResponse;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.RESPONSE_PROMPT;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.guardrails.advisor.CheckForViolationsAdvisor;
import com.bytechef.component.ai.agent.tool.AgentToolSuspension;
import com.bytechef.component.ai.agent.tool.ConversationState;
import com.bytechef.component.ai.agent.tool.DeferredToolCallReplay;
import com.bytechef.component.ai.agent.tool.PendingToolCall;
import com.bytechef.component.ai.agent.tool.SuspendableToolCallingManager;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.approval.cluster.tool.RequestApprovalApprovalTool;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.tool.QuestionSuspension;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.ai.workspaceprompt.WorkspaceSystemPromptAdvisorProvider;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallDrain;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.RagFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailCheckFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailContext;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailStage;
import com.bytechef.platform.component.definition.ai.agent.guardrails.HumanToolResponses;
import com.bytechef.platform.component.definition.ai.agent.guardrails.Violation;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.function.FunctionToolCallback;
import reactor.core.scheduler.Scheduler;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentChatActionTest {

    private static final String FINAL_ANSWER = "final answer";
    private static final String FIRST_TOOL_CALL_ID = "call_1";
    private static final String SECOND_TOOL_CALL_ID = "call_2";
    private static final Map<String, Object> BOOKED_OUTCOME = Map.of("status", "completed", "result", "booked");
    private static final Map<String, Object> NO_SEATS_OUTCOME = Map.of("status", "failed", "error", "no seats");
    private static final String THIRD_TOOL_CALL_ID = "call_3";
    private static final String BLOCKED_MARKER = "BLOCKED-MARKER";
    private static final long JOB_ID = 6559L;
    private static final long TASK_EXECUTION_ID = 65_590L;

    @BeforeEach
    void drainRecorderBefore() {
        ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);
    }

    @AfterEach
    void drainRecorderAfter() {
        ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);
    }

    @Test
    void testModelFailureUnderAGuardrailFailsTheAgent() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createGuardedChatActionDefinition(
            prompts, callNumber -> {
                throw new RuntimeException("invalid api key");
            }, null, false);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false, true),
            createRecordingActionContext(new AtomicReference<>())))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("invalid api key")
                .hasMessageNotContaining(BLOCKED_MARKER);

        assertThat(prompts).hasSize(1);
    }

    @Test
    void testModelFailureIsRecordedOnlyOnTheModelElement() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createGuardedChatActionDefinition(
            new ArrayList<>(), callNumber -> {
                throw new RuntimeException("invalid api key");
            }, chatMemoryResult, true);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true, true),
            createRecordingActionContext(new AtomicReference<>()))).hasMessageContaining("invalid api key");

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        List<ClusterElementCallRecord> failedRecords = drain.records()
            .stream()
            .filter(callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED)
            .toList();

        assertThat(failedRecords).hasSize(1);
        assertThat(failedRecords.getFirst()
            .workflowNodeName()).isEqualTo("model_1");
        assertThat(drain.records()).extracting(ClusterElementCallRecord::workflowNodeName)
            .doesNotContain("chatMemory_1", "rag_1");
    }

    @Test
    void testToolSuspensionPassesThroughAnAttachedGuardrail() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        List<Prompt> suspendPrompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper suspendDefinition = createGuardedChatActionDefinition(
            suspendPrompts, callNumber -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID), chatMemoryResult, true);

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        Object performResult = getPerformFunction(suspendDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true, true),
            createRecordingActionContext(suspendReference));

        assertThat(performResult).isNull();
        assertThat(performResult).isNotEqualTo(BLOCKED_MARKER);
        assertThat(suspendReference.get()).isNotNull();
        assertThat(suspendPrompts).hasSize(1);

        List<Prompt> failingPrompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper failingDefinition = createGuardedChatActionDefinition(
            failingPrompts, callNumber -> toolCallResponse(FAILING_TOOL_NAME, FIRST_TOOL_CALL_ID), chatMemoryResult,
            true);

        MultipleConnectionsPerformFunction failingPerformFunction = getPerformFunction(failingDefinition);

        assertThatThrownBy(() -> failingPerformFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true, true),
            createRecordingActionContext(new AtomicReference<>()))).isInstanceOf(ToolSuspensionException.class);

        assertThat(failingPrompts).hasSize(1);

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).filteredOn(
            callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED)
            .extracting(ClusterElementCallRecord::workflowNodeName)
            .doesNotContain("model_1", "chatMemory_1", "rag_1");
    }

    @Test
    void testMemoryReadFailureIsRecordedOnTheMemoryElement() throws Exception {
        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(new FailingMemoryAdvisor(), null);

        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createGuardedChatActionDefinition(
            prompts, callNumber -> finalAnswer(), chatMemoryResult, false);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true),
            createRecordingActionContext(new AtomicReference<>()))).hasMessageContaining("memory store unavailable");

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).hasSize(1);
        assertThat(drain.records()
            .getFirst()
            .workflowNodeName()).isEqualTo("chatMemory_1");
        assertThat(drain.records()
            .getFirst()
            .status()).isEqualTo(ClusterElementCallRecord.Status.FAILED);
        assertThat(prompts).isEmpty();
    }

    @Test
    void testUnknownToolNameDoesNotTurnChatMemoryRed() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createGuardedChatActionDefinition(
            new ArrayList<>(), callNumber -> toolCallResponse("inventedTool", FIRST_TOOL_CALL_ID), chatMemoryResult,
            true);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true, true),
            createRecordingActionContext(new AtomicReference<>()))).hasMessageContaining("inventedTool");

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).filteredOn(
            callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED)
            .extracting(ClusterElementCallRecord::workflowNodeName)
            .doesNotContain("chatMemory_1", "rag_1");
    }

    @Test
    void testRagAdvisorFailureIsRecordedOnTheRagElement() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createGuardedChatActionDefinition(
            prompts, callNumber -> finalAnswer(), chatMemoryResult, new FailingRagAdvisor());

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true, true, true),
            createRecordingActionContext(new AtomicReference<>()))).hasMessageContaining("vector store unavailable");

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        List<ClusterElementCallRecord> failedRecords = drain.records()
            .stream()
            .filter(callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED)
            .toList();

        assertThat(failedRecords).hasSize(1);
        assertThat(failedRecords.getFirst()
            .workflowNodeName()).isEqualTo("rag_1");
        assertThat(prompts).isEmpty();
    }

    @Test
    void testChatMemorySetUpFailureIsRecordedOnTheMemoryElement() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(prompts, callNumber -> finalAnswer()), null);

        ChatMemoryFunction chatMemoryFunction = (
            inputParameters, connectionParameters, extensions, componentConnections) -> {

            throw new IllegalStateException("memory store unreachable");
        };

        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testChatMemory"))).thenReturn(chatMemoryFunction);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(
            AiAgentChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of(),
                List.of(), List.of()));

        Throwable throwable = catchThrowable(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
            createRecordingActionContext(new AtomicReference<>())));

        assertThat(throwable).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Failed to initialize chat memory advisor")
            .hasMessageContaining("memory store unreachable");

        assertSingleSetUpFailure("chatMemory_1", throwable.getMessage());
        assertThat(prompts).isEmpty();
    }

    @Test
    void testRagSetUpFailureIsRecordedOnTheRagElement() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(prompts, callNumber -> finalAnswer()), null);

        RagFunction ragFunction = (inputParameters, connectionParameters, extensions, componentConnections) -> {
            throw new IllegalStateException("vector store unreachable");
        };

        when(clusterElementDefinitionService.<RagFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testRag"))).thenReturn(ragFunction);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(
            AiAgentChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of(),
                List.of(), List.of()));

        Throwable throwable = catchThrowable(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false, false, true),
            createRecordingActionContext(new AtomicReference<>())));

        assertThat(throwable).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Failed to initialize RAG advisor")
            .hasMessageContaining("vector store unreachable");

        assertSingleSetUpFailure("rag_1", throwable.getMessage());
        assertThat(prompts).isEmpty();
    }

    @Test
    void testTheContextReachesTheRagElement() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(new ArrayList<>(), callNumber -> finalAnswer()), null);

        RagFunction ragFunction = mock(RagFunction.class);

        when(clusterElementDefinitionService.<RagFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testRag"))).thenReturn(ragFunction);
        when(ragFunction.apply(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("rag element reached"));

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(
            AiAgentChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of(),
                List.of(), List.of()));
        ActionContext actionContext = createRecordingActionContext(new AtomicReference<>());

        Throwable throwable = catchThrowable(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false, false, true),
            actionContext));

        assertThat(throwable).hasStackTraceContaining("rag element reached");

        verify(ragFunction).apply(any(), any(), any(), any(), same(actionContext));
    }

    @Test
    void testModelSetUpFailureIsRecordedOnTheModelElement() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(prompts, callNumber -> finalAnswer()), null);

        ModelFunction modelFunction = mock(ModelFunction.class);

        when(modelFunction.apply(any(), any(), anyBoolean()))
            .thenThrow(new IllegalArgumentException("model is required"));
        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testModel"))).thenReturn(modelFunction);

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(
            AiAgentChatAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
                List.of(),
                List.of(), List.of()));

        Throwable throwable = catchThrowable(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createRecordingActionContext(new AtomicReference<>())));

        assertThat(throwable).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Failed to initialize model for cluster element")
            .hasMessageContaining("model is required");

        assertSingleSetUpFailure("model_1", throwable.getMessage());
        assertThat(prompts).isEmpty();
    }

    @Test
    void testFailingToolSimulationDoesNotFailTheModel() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> switch (callNumber) {
                case 1 -> lookUpToolCallResponse();
                case 2 -> throw new IllegalArgumentException("unknown simulation model");
                default -> finalAnswer();
            });

        Map<String, Object> inputParameterValues = new HashMap<>(createInputParameters("TEXT").toMap());

        inputParameterValues.put(
            TOOL_SIMULATIONS, Map.of(LOOK_UP_TOOL_NAME, Map.of(RESPONSE_PROMPT, "Return a customer")));

        Object result = getPerformFunction(chatActionDefinition).apply(
            MockParametersFactory.create(inputParameterValues), createConnectionParameters(), createExtensions(false),
            createRecordingActionContext(new AtomicReference<>()));

        assertThat(result).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(3);

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).noneMatch(
            callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED);
    }

    @Test
    void testGuardrailsFailureInAToolSimulationFailsTheRun() throws Exception {
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        when(workspaceGuardrails.checkUserMessages(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(workspaceGuardrails.guard(any(), anyBoolean())).thenAnswer(invocation -> {
            ChatModel chatModel = invocation.getArgument(0);

            return new ChatModel() {

                @Override
                public ChatResponse call(Prompt prompt) {
                    if (String.join("", getTexts(prompt.getInstructions()))
                        .contains("Return a customer")) {

                        throw new GuardrailsException("prompt not checked");
                    }

                    return chatModel.call(prompt);
                }

                @Override
                public ChatOptions getOptions() {
                    return chatModel.getOptions();
                }
            };
        });

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            new ArrayList<>(), callNumber -> callNumber == 1 ? lookUpToolCallResponse() : finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(workspaceGuardrails));

        Map<String, Object> inputParameterValues = new HashMap<>(createInputParameters("TEXT").toMap());

        inputParameterValues.put(
            TOOL_SIMULATIONS, Map.of(LOOK_UP_TOOL_NAME, Map.of(RESPONSE_PROMPT, "Return a customer")));

        assertThatThrownBy(() -> getPerformFunction(chatActionDefinition).apply(
            MockParametersFactory.create(inputParameterValues), createConnectionParameters(), createExtensions(false),
            createActionContext(new AtomicReference<>()))).hasMessageContaining("prompt not checked");
    }

    @Test
    void testAnInterruptedToolSimulationEndsTheTurn() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> switch (callNumber) {
                case 1 -> lookUpToolCallResponse();
                case 2 -> throw new IllegalStateException("The request was interrupted", new InterruptedException());
                default -> finalAnswer();
            });

        Map<String, Object> inputParameterValues = new HashMap<>(createInputParameters("TEXT").toMap());

        inputParameterValues.put(
            TOOL_SIMULATIONS, Map.of(LOOK_UP_TOOL_NAME, Map.of(RESPONSE_PROMPT, "Return a customer")));

        try {
            assertThatThrownBy(() -> getPerformFunction(chatActionDefinition).apply(
                MockParametersFactory.create(inputParameterValues), createConnectionParameters(),
                createExtensions(false), createRecordingActionContext(new AtomicReference<>())))
                    .isInstanceOf(CancellationException.class);
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }

        assertThat(prompts).hasSize(2);
    }

    @Test
    void testPerformSuspendsAndResumeContinuesFromPersistedState() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer());

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(firstTurnSuspend));

        assertThat(performResult).isNull();

        ActionContext.Suspend suspend = firstTurnSuspend.get();

        assertThat(suspend).isNotNull();

        AgentToolSuspension agentToolSuspension = getAgentToolSuspension(suspend);

        assertThat(agentToolSuspension.single()
            .toolCallId()).isEqualTo(FIRST_TOOL_CALL_ID);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
            createActionContext(new AtomicReference<>()));

        assertThat(prompts).hasSize(2);

        ToolResponseMessage resumedToolResponseMessage = findLastToolResponseMessage(prompts.get(1)
            .getInstructions());

        assertThat(resumedToolResponseMessage).isNotNull();
        assertThat(resumedToolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":true}"));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
    }

    @Test
    void testResumeOutputHasTheSameShapeAsPerformOutput() throws Exception {
        List<Prompt> performPrompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper performChatActionDefinition = createChatActionDefinition(
            performPrompts, callNumber -> callNumber == 1 ? lookUpToolCallResponse() : finalAnswer());

        ActionContextAware performActionContext = createActionContext(new AtomicReference<>());

        when(performActionContext.isEditorEnvironment()).thenReturn(true);
        when(performActionContext.getJobId()).thenReturn(null);

        Object performResult = getPerformFunction(performChatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            performActionContext);

        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> switch (callNumber) {
                case 1 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                case 2 -> lookUpToolCallResponse();
                default -> finalAnswer();
            });

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        ActionContextAware resumeActionContext = createActionContext(new AtomicReference<>());

        when(resumeActionContext.isEditorEnvironment()).thenReturn(true);
        when(resumeActionContext.getJobId()).thenReturn(null);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), resumeActionContext);

        assertThat(performResult).isInstanceOf(Map.class);
        assertThat(resumeResult).isInstanceOf(Map.class);

        Map<String, Object> performOutput = toMap(performResult);
        Map<String, Object> resumeOutput = toMap(resumeResult);

        assertThat(resumeOutput.keySet()).containsExactlyElementsOf(performOutput.keySet());
        assertThat(resumeOutput).containsEntry("response", FINAL_ANSWER);
        assertThat(resumeOutput.get("toolExecutions")).isEqualTo(performOutput.get("toolExecutions"));

        List<?> toolExecutions = (List<?>) resumeOutput.get("toolExecutions");

        assertThat(toolExecutions).hasSize(1);
        assertThat(toMap(toolExecutions.getFirst())).containsEntry("toolName", LOOK_UP_TOOL_NAME)
            .containsEntry("output", LOOK_UP_TOOL_RESULT);
    }

    @Test
    void testBatchResumeOutputIncludesTheSubflowToolExecutions() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer());

        ActionContextAware resumeActionContext = createActionContext(new AtomicReference<>());

        when(resumeActionContext.isEditorEnvironment()).thenReturn(true);
        when(resumeActionContext.getJobId()).thenReturn(null);

        Object resumeResult = resumeSubflowBatch(chatActionDefinition, resumeActionContext);

        Map<String, Object> resumeOutput = toMap(resumeResult);

        assertThat(resumeOutput).containsEntry("response", FINAL_ANSWER);

        List<?> toolExecutions = (List<?>) resumeOutput.get("toolExecutions");

        assertThat(toolExecutions)
            .extracting(
                toolExecution -> toMap(toolExecution).get("toolName"),
                toolExecution -> toMap(toolExecution).get("inputs"),
                toolExecution -> JsonUtils.readMap(String.valueOf(toMap(toolExecution).get("output"))))
            .containsExactly(
                tuple("callWorkflow", Map.of("city", "Paris"), BOOKED_OUTCOME),
                tuple("callWorkflow", Map.of("city", "Rome"), NO_SEATS_OUTCOME));
    }

    @Test
    void testBatchResumeOfAJobLogsTheSubflowToolExecutionsWithoutAddingThemToTheOutput() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer());

        ActionContextAware resumeActionContext = createActionContext(new AtomicReference<>());

        when(resumeActionContext.isEditorEnvironment()).thenReturn(true);
        when(resumeActionContext.getJobId()).thenReturn(1L);

        Context.Log log = mock(Context.Log.class);
        AtomicInteger skippedLogCount = new AtomicInteger();

        doAnswer(invocation -> {
            Context.ContextConsumer<Context.Log> logConsumer = invocation.getArgument(0);

            try {
                logConsumer.accept(log);
            } catch (RuntimeException exception) {
                // The model request log serializes the mocked action context, which only a real context supports.
                skippedLogCount.incrementAndGet();
            }

            return null;
        }).when(resumeActionContext)
            .log(any());

        Object resumeResult = resumeSubflowBatch(chatActionDefinition, resumeActionContext);

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);

        ArgumentCaptor<String> messageArgumentCaptor = ArgumentCaptor.forClass(String.class);

        verify(log, atLeastOnce()).info(messageArgumentCaptor.capture());

        assertThat(messageArgumentCaptor.getAllValues())
            .filteredOn(message -> message.contains("\"toolName\":\"callWorkflow\""))
            .satisfiesExactly(
                message -> assertThat(message).contains("\"inputs\":{\"city\":\"Paris\"}", "booked"),
                message -> assertThat(message).contains("\"inputs\":{\"city\":\"Rome\"}", "no seats"));
    }

    private static @Nullable Object resumeSubflowBatch(
        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition, ActionContextAware resumeActionContext)
        throws Exception {

        String firstMarker = ToolSuspension.newSuspendedToolResult();
        String secondMarker = ToolSuspension.newSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage(USER_PROMPT),
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(
                                new AssistantMessage.ToolCall(
                                    FIRST_TOOL_CALL_ID, "function", "callWorkflow", "{\"city\":\"Paris\"}"),
                                new AssistantMessage.ToolCall(
                                    SECOND_TOOL_CALL_ID, "function", "callWorkflow", "{\"city\":\"Rome\"}")))
                        .build(),
                    ToolResponseMessage.builder()
                        .responses(
                            List.of(
                                new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, "callWorkflow", firstMarker),
                                new ToolResponseMessage.ToolResponse(
                                    SECOND_TOOL_CALL_ID, "callWorkflow", secondMarker)))
                        .build())),
            List.of(
                new PendingToolCall(FIRST_TOOL_CALL_ID, firstMarker, firstMarker, null, null),
                new PendingToolCall(SECOND_TOOL_CALL_ID, secondMarker, secondMarker, null, null)));

        Map<String, Object> outcomes = new LinkedHashMap<>();

        outcomes.put(firstMarker, BOOKED_OUTCOME);
        outcomes.put(secondMarker, NO_SEATS_OUTCOME);

        return getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(
                new ActionContext.Suspend(Map.of(AgentToolSuspension.CONTINUE_PARAMETER_KEY, agentToolSuspension),
                    null)),
            MockParametersFactory.create(
                new LinkedHashMap<>(
                    JsonUtils.readMap(JsonUtils.write(Map.of(MetadataConstants.SUBFLOW_OUTCOMES, outcomes))))),
            resumeActionContext);
    }

    @Test
    void testGuardrailsBlockAViolatingHumanAnswerOnTheResumedTurn() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(
                prompts,
                callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer()),
            null);

        GuardrailsFunction guardrailsFunction = (
            inputParameters, connectionParameters, extensions, componentConnections, context,
            conversationHistory) -> new HumanAnswerBlockingAdvisor();

        when(clusterElementDefinitionService.<GuardrailsFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testGuardrail"))).thenReturn(guardrailsFunction);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(),
            List.of(), List.of());

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false, true),
            createActionContext(firstTurnSuspend));

        ActionContext.Suspend suspend = firstTurnSuspend.get();

        assertThat(suspend).isNotNull();

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false, true),
            toPersistedContinueParameters(suspend),
            MockParametersFactory.create(Map.of("answer", HumanAnswerBlockingAdvisor.VIOLATION)),
            createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(HumanAnswerBlockingAdvisor.BLOCKED_MESSAGE);
        assertThat(prompts).hasSize(1);
    }

    @Test
    void testResumeWithEmptyDataSendsTheNoHumanResponseToolResult() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer());

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()), MockParametersFactory.create(Map.of()),
            createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);

        ToolResponseMessage resumedToolResponseMessage = findLastToolResponseMessage(prompts.get(1)
            .getInstructions());

        assertThat(resumedToolResponseMessage).isNotNull();
        assertThat(resumedToolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse(
                FIRST_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, AbstractAiAgentChatAction.NO_HUMAN_RESPONSE_TOOL_RESULT));
        assertThat(AbstractAiAgentChatAction.NO_HUMAN_RESPONSE_TOOL_RESULT).contains("NO_RESPONSE");
    }

    @Test
    void testResumeWithoutAgentToolSuspensionThrowsAndNeverCallsTheModel() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer());

        MultipleConnectionsResumePerformFunction resumePerformFunction = getResumePerformFunction(
            chatActionDefinition);

        assertThatThrownBy(() -> resumePerformFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            ParametersFactory.create(Map.of("formUrl", "https://example.com")),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertThat(prompts).isEmpty();
    }

    @Test
    void testAnAgentWithoutAResponseFormatReturnsTheText() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1
                ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : textResponse(FINAL_ANSWER));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParametersWithoutResponse(), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParametersWithoutResponse(), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParametersWithoutResponse(), createConnectionParameters(), createExtensions(false),
            createActionContext(new AtomicReference<>()));

        assertThat(performResult).isEqualTo(FINAL_ANSWER);
    }

    @Test
    void testResumeWithJsonResponseFormatValidatesTheStructuredOutput() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> {
                List<Prompt> resumedPrompts = getResumedPrompts(prompts);

                if (resumedPrompts.isEmpty()) {
                    return suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                }

                return resumedPrompts.size() == 1
                    ? textResponse("this is not JSON") : textResponse("{\"answer\":\"approved\"}");
            });

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware performActionContext = createActionContext(suspendReference);

        mockJson(performActionContext);

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParameters("JSON"), createConnectionParameters(), createExtensions(false),
            performActionContext);

        assertThat(performResult).isNull();
        assertThat(suspendReference.get()).isNotNull();

        ActionContextAware resumeActionContext = createActionContext(new AtomicReference<>());

        mockJson(resumeActionContext);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("JSON"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), resumeActionContext);

        List<Prompt> resumedPrompts = getResumedPrompts(prompts);

        assertThat(resumedPrompts)
            .as("the invalid answer is sent back to the model by the structured output validation")
            .hasSize(2);
        assertThat(resumeResult).isEqualTo(Map.of("answer", "approved"));

        List<Message> resumedInstructions = resumedPrompts.getFirst()
            .getInstructions();

        assertThat(resumedInstructions.getLast()).isInstanceOf(ToolResponseMessage.class);
        assertThat(countUserMessages(resumedInstructions)).isEqualTo(
            countUserMessages(
                prompts.getFirst()
                    .getInstructions()));
    }

    @Test
    void testResumedTurnThatSuspendsAgainRecordsTheNewPendingToolCall() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts,
            callNumber -> suspendingToolCallResponse(callNumber == 1 ? FIRST_TOOL_CALL_ID : SECOND_TOOL_CALL_ID));

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(firstTurnSuspend));

        AtomicReference<ActionContext.Suspend> secondTurnSuspend = new AtomicReference<>();

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(firstTurnSuspend.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(secondTurnSuspend));

        assertThat(resumeResult).isNull();

        ActionContext.Suspend suspend = secondTurnSuspend.get();

        assertThat(suspend).isNotNull();

        AgentToolSuspension agentToolSuspension = getAgentToolSuspension(suspend);

        assertThat(agentToolSuspension.single()
            .toolCallId()).isEqualTo(SECOND_TOOL_CALL_ID);

        List<Message> resumedConversation = agentToolSuspension.resumeConversation("{\"approved\":false}");
        ToolResponseMessage firstToolResponseMessage = (ToolResponseMessage) resumedConversation.stream()
            .filter(message -> message instanceof ToolResponseMessage)
            .findFirst()
            .orElseThrow();

        assertThat(firstToolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":true}"));
    }

    @Test
    void testToolSuspensionExceptionFailsTheResumedAgent() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> switch (callNumber) {
                case 1 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                case 2 -> toolCallResponse(FAILING_TOOL_NAME, SECOND_TOOL_CALL_ID);
                default -> finalAnswer();
            });

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        MultipleConnectionsResumePerformFunction resumePerformFunction = getResumePerformFunction(
            chatActionDefinition);

        assertThatThrownBy(() -> resumePerformFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>())))
                .isInstanceOf(ToolSuspensionException.class)
                .hasMessage("The approval request could not be sent");

        assertThat(prompts).as("the failure must not be sent to the model as a tool result")
            .hasSize(2);
    }

    @Test
    void testToolSuspensionExceptionFailsTheAgent() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts,
            callNumber -> callNumber == 1 ? toolCallResponse(FAILING_TOOL_NAME, FIRST_TOOL_CALL_ID) : finalAnswer());

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(chatActionDefinition);

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(new AtomicReference<>())))
                .isInstanceOf(ToolSuspensionException.class);

        assertThat(prompts).hasSize(1);
    }

    @Test
    void testRequestApprovalToolWithOnlyADisabledChannelFailsTheAgent() throws Exception {
        String disabledMessage = "Component 'slack' is disabled by an administrator and cannot be executed.";

        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            disabledMessage, mock(ErrorType.class));

        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(
                prompts,
                callNumber -> callNumber == 1
                    ? toolCallResponse(SUSPENDING_TOOL_NAME, FIRST_TOOL_CALL_ID) : finalAnswer()),
            null);

        ClusterElementDefinition<MultipleConnectionsToolFunction> requestApprovalToolDefinition =
            RequestApprovalApprovalTool.of(clusterElementDefinitionService);

        MultipleConnectionsToolFunction requestApprovalToolFunction = requestApprovalToolDefinition.getElement();

        when(clusterElementDefinitionService.getClusterElement("approval", 1, "requestApproval"))
            .thenReturn(requestApprovalToolFunction);
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("slack"), eq(1), eq("slack"), any(), any(), any(), any()))
                    .thenThrow(componentDisabledException);

        AiAgentToolFacade aiAgentToolFacade = mock(AiAgentToolFacade.class);

        when(aiAgentToolFacade.getFunctionToolCallback(any(), anyMap(), isNull(), any())).thenAnswer(
            invocation -> createRequestApprovalToolCallback(
                requestApprovalToolFunction, invocation.getArgument(0), invocation.getArgument(3)));

        MultipleConnectionsPerformFunction performFunction = getPerformFunction(
            AiAgentChatAction.of(
                aiAgentToolFacade, clusterElementDefinitionService, createToolCallingManagerFactory(), List.of(),
                List.of(), List.of()));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();
        ActionContextAware actionContext = createActionContext(suspendReference);

        when(actionContext.getApprovalLinks(any())).thenReturn(
            new ActionContextAware.ApprovalLinks(
                "https://example.com", "resume-1", "https://example.com/resume", "https://example.com/form"));

        assertThatThrownBy(() -> performFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createRequestApprovalExtensions(),
            actionContext))
                .isInstanceOf(ToolSuspensionException.class)
                .hasMessageContaining(disabledMessage);

        assertThat(prompts).hasSize(1);
        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testResumeStoresOnlyTheFinalAssistantMessageInChatMemory() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        chatMemory.add(
            CONVERSATION_ID, List.of(new UserMessage("earlier question"), new AssistantMessage("earlier answer")));

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer(),
            chatMemoryResult);

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
            createActionContext(suspendReference));

        List<Message> memoryAfterSuspend = List.copyOf(chatMemory.get(CONVERSATION_ID));

        assertThat(getTexts(memoryAfterSuspend)).containsExactly("earlier question", "earlier answer", USER_PROMPT);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);

        List<Message> memoryAfterResume = chatMemory.get(CONVERSATION_ID);

        assertThat(memoryAfterResume).hasSize(memoryAfterSuspend.size() + 1)
            .noneMatch(message -> message instanceof ToolResponseMessage);
        assertThat(memoryAfterResume.getLast()).isInstanceOf(AssistantMessage.class);
        assertThat(memoryAfterResume.getLast()
            .getText()).isEqualTo(FINAL_ANSWER);

        List<String> resumedPromptTexts = getTexts(
            prompts.get(1)
                .getInstructions());

        assertThat(resumedPromptTexts).as("the memory loaded when the turn started is not prepended again")
            .containsOnlyOnce("earlier question", "earlier answer", USER_PROMPT);
    }

    @Test
    void testJsonResponseFormatSuspendsWithoutParsingTheToolResult() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware actionContext = createActionContext(suspendReference);

        mockJson(actionContext);

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParameters("JSON"), createConnectionParameters(), createExtensions(false), actionContext);

        assertThat(performResult).isNull();
        assertThat(suspendReference.get()).isNotNull();
        assertThat(prompts).hasSize(1);
    }

    @Test
    void testRoundWithASiblingToolCallResumesWithBothToolResponses() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1
                ? toolCallResponse(
                    toolCall(LOOK_UP_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(SUSPENDING_TOOL_NAME, SECOND_TOOL_CALL_ID),
                    toolCall(LOOK_UP_TOOL_NAME, THIRD_TOOL_CALL_ID))
                : finalAnswer());

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(firstTurnSuspend));

        assertThat(performResult).isNull();

        ActionContext.Suspend suspend = firstTurnSuspend.get();

        assertThat(suspend).isNotNull();
        assertThat(getAgentToolSuspension(suspend).single()
            .toolCallId()).isEqualTo(SECOND_TOOL_CALL_ID);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
            createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(2);

        List<ToolResponseMessage> resumedToolResponseMessages = findToolResponseMessages(prompts.get(1)
            .getInstructions());

        assertThat(resumedToolResponseMessages).hasSize(2);
        assertThat(resumedToolResponseMessages.getFirst()
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, LOOK_UP_TOOL_NAME, LOOK_UP_TOOL_RESULT),
                new ToolResponseMessage.ToolResponse(
                    SECOND_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":true}"),
                new ToolResponseMessage.ToolResponse(
                    THIRD_TOOL_CALL_ID, LOOK_UP_TOOL_NAME, DeferredToolCallReplay.DEFERRED_TOOL_RESULT));
        assertThat(resumedToolResponseMessages.getLast()
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(
                    THIRD_TOOL_CALL_ID + "_deferred", LOOK_UP_TOOL_NAME, LOOK_UP_TOOL_RESULT));
    }

    @Test
    void testRejectedRoundReturnsItsSiblingToolCallsToTheModelWithoutReplayingThem() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1
                ? toolCallResponse(
                    toolCall(LOOK_UP_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(SUSPENDING_TOOL_NAME, SECOND_TOOL_CALL_ID),
                    toolCall(LOOK_UP_TOOL_NAME, THIRD_TOOL_CALL_ID))
                : finalAnswer());

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(firstTurnSuspend));

        Parameters rejectedData = MockParametersFactory.create(Map.of("approved", false));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(firstTurnSuspend.get()), rejectedData,
            createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(2);

        List<ToolResponseMessage> resumedToolResponseMessages = findToolResponseMessages(prompts.get(1)
            .getInstructions());

        assertThat(resumedToolResponseMessages).hasSize(1);

        ToolResponseMessage resumedToolResponseMessage = resumedToolResponseMessages.getFirst();

        assertThat(resumedToolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse(FIRST_TOOL_CALL_ID, LOOK_UP_TOOL_NAME, LOOK_UP_TOOL_RESULT),
            new ToolResponseMessage.ToolResponse(SECOND_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":false}"),
            new ToolResponseMessage.ToolResponse(
                THIRD_TOOL_CALL_ID, LOOK_UP_TOOL_NAME, SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT));
    }

    @Test
    void testTheRunStopsAtTheMaxToolCallsOfTheAgent() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> toolCallResponse(LOOK_UP_TOOL_NAME, "call_" + callNumber));

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParametersWithMaxToolCalls(2), createConnectionParameters(), createExtensions(false),
            createActionContext(new AtomicReference<>()));

        assertThat(performResult).asString()
            .contains("Total tool call limit (2) exceeded");
        assertThat(prompts).hasSize(3);
    }

    @Test
    void testTheToolCallCountContinuesAfterAnApproval() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1
                ? toolCallResponse(
                    toolCall(LOOK_UP_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(SUSPENDING_TOOL_NAME, SECOND_TOOL_CALL_ID),
                    toolCall(LOOK_UP_TOOL_NAME, THIRD_TOOL_CALL_ID))
                : toolCallResponse(LOOK_UP_TOOL_NAME, "call_" + callNumber));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        Parameters inputParameters = createInputParametersWithMaxToolCalls(4);

        getPerformFunction(chatActionDefinition).apply(
            inputParameters, createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            inputParameters, createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).asString()
            .contains("Total tool call limit (4) exceeded");
        assertThat(prompts).hasSize(3);
    }

    private static Parameters createInputParametersWithMaxToolCalls(int maxToolCalls) {
        Map<String, Object> inputParameters = new HashMap<>(createInputParameters("TEXT").toMap());

        inputParameters.put("maxToolCalls", maxToolCalls);

        return MockParametersFactory.create(inputParameters);
    }

    @Test
    void testASecondSuspendingCallOfTheRoundSuspendsAgainOnResumeWithoutAskingTheModel() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1
                ? toolCallResponse(
                    toolCall(SUSPENDING_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(SUSPENDING_TOOL_NAME, SECOND_TOOL_CALL_ID))
                : finalAnswer());

        AtomicReference<ActionContext.Suspend> firstTurnSuspend = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(firstTurnSuspend));

        assertThat(getAgentToolSuspension(firstTurnSuspend.get()).single()
            .toolCallId()).isEqualTo(FIRST_TOOL_CALL_ID);

        AtomicReference<ActionContext.Suspend> secondTurnSuspend = new AtomicReference<>();

        Object firstResumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(firstTurnSuspend.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(secondTurnSuspend));

        assertThat(firstResumeResult).isNull();
        assertThat(prompts).hasSize(1);
        assertThat(secondTurnSuspend.get()).isNotNull();
        assertThat(getAgentToolSuspension(secondTurnSuspend.get()).single()
            .toolCallId())
                .isEqualTo(SECOND_TOOL_CALL_ID + "_deferred");

        Object secondResumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(secondTurnSuspend.get()),
            MockParametersFactory.create(Map.of("approved", false)), createActionContext(new AtomicReference<>()));

        assertThat(secondResumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(2);

        List<ToolResponseMessage> toolResponseMessages = findToolResponseMessages(prompts.get(1)
            .getInstructions());

        assertThat(toolResponseMessages).hasSize(2);
        assertThat(toolResponseMessages.getFirst()
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(
                    FIRST_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, "{\"approved\":true}"),
                new ToolResponseMessage.ToolResponse(
                    SECOND_TOOL_CALL_ID, SUSPENDING_TOOL_NAME, DeferredToolCallReplay.DEFERRED_TOOL_RESULT));
        assertThat(toolResponseMessages.getLast()
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(
                    SECOND_TOOL_CALL_ID + "_deferred", SUSPENDING_TOOL_NAME, "{\"approved\":false}"));
    }

    @Test
    void testTheModelIsToldThatTheProviderOfAnApprovedToolWasDisabledAndTheRunGoesOn() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(prompts, callNumber -> switch (callNumber) {
                case 1 -> toolCallResponse(
                    toolCall(SUSPENDING_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(LOOK_UP_TOOL_NAME, SECOND_TOOL_CALL_ID));
                case 2 -> toolCallResponse(toolCall(LOOK_UP_TOOL_NAME, THIRD_TOOL_CALL_ID));
                default -> finalAnswer();
            }), null);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(), List.of(), List.of());

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        disableTestTools(clusterElementDefinitionService);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedGatedToolContinueParameters(suspendReference.get(), SUSPENDING_TOOL_NAME),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(3);

        List<ToolResponseMessage> toolResponseMessages = findToolResponseMessages(prompts.get(2)
            .getInstructions());

        assertThat(toolResponseMessages).hasSize(3);

        Map<String, ?> approvedResult = JsonUtils.readMap(toolResponseMessages.getFirst()
            .getResponses()
            .getFirst()
            .responseData());

        assertThat(approvedResult.get("approvedByReviewer")).isEqualTo(true);
        assertThat(approvedResult.get("error")).isEqualTo(COMPONENT_DISABLED_MESSAGE);
        assertThat(toolResponseMessages.get(1)
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(
                    SECOND_TOOL_CALL_ID + "_deferred", LOOK_UP_TOOL_NAME, COMPONENT_DISABLED_MESSAGE));
        assertThat(toolResponseMessages.getLast()
            .getResponses()).containsExactly(
                new ToolResponseMessage.ToolResponse(
                    THIRD_TOOL_CALL_ID, LOOK_UP_TOOL_NAME, COMPONENT_DISABLED_MESSAGE));
    }

    @Test
    void testADeferredToolThatIsMissingForAnotherReasonStillFails() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(
                new ArrayList<>(),
                callNumber -> toolCallResponse(
                    toolCall(SUSPENDING_TOOL_NAME, FIRST_TOOL_CALL_ID),
                    toolCall(LOOK_UP_TOOL_NAME, SECOND_TOOL_CALL_ID))),
            null);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(), List.of(), List.of());

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        ToolCallbackProviderFunction toolCallbackProviderFunction =
            (inputParameters, connectionParameters, context) -> ToolCallbackProvider.from();

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            "testComponent", 1, "testTools")).thenReturn(toolCallbackProviderFunction);

        assertThatThrownBy(
            () -> getResumePerformFunction(chatActionDefinition).apply(
                createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
                toPersistedContinueParameters(suspendReference.get()),
                MockParametersFactory.create(Map.of("approved", true)),
                createActionContext(new AtomicReference<>())))
                    .hasMessageContaining("No ToolCallback found");
    }

    private static List<ToolResponseMessage> findToolResponseMessages(List<Message> messages) {
        return messages.stream()
            .filter(ToolResponseMessage.class::isInstance)
            .map(ToolResponseMessage.class::cast)
            .toList();
    }

    @Test
    void testWorkspaceSystemPromptReachesEveryModelCallAndIsNeverSaved() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        WorkspaceSystemPromptAdvisorProvider workspaceSystemPromptAdvisorProvider = mock(
            WorkspaceSystemPromptAdvisorProvider.class);

        when(workspaceSystemPromptAdvisorProvider.getAdvisor(PlatformType.AUTOMATION, 5L, "workflow1"))
            .thenReturn(Optional.of(new WorkspaceInstructionsAdvisor()));

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class),
            createClusterElementDefinitionService(
                createChatModel(
                    prompts,
                    callNumber -> switch (callNumber) {
                        case 1 -> lookUpToolCallResponse();
                        case 2 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                        default -> finalAnswer();
                    }),
                null),
            createToolCallingManagerFactory(), List.of(), List.of(workspaceSystemPromptAdvisorProvider), List.of());

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createWorkflowActionContext(suspendReference));

        ActionContext.Suspend suspend = suspendReference.get();

        assertThat(JsonUtils.write(getAgentToolSuspension(suspend)))
            .contains(LOOK_UP_TOOL_RESULT)
            .doesNotContain(WorkspaceInstructionsAdvisor.INSTRUCTIONS);

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspend), MockParametersFactory.create(Map.of("approved", true)),
            createWorkflowActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(3);
        assertThat(prompts).allSatisfy(
            prompt -> assertThat(getTexts(prompt.getInstructions()))
                .filteredOn(WorkspaceInstructionsAdvisor.INSTRUCTIONS::equals)
                .hasSize(1));
    }

    @Test
    void testWorkspaceSystemPromptIsNotLookedUpWithoutAnActionContextAware() throws Exception {
        WorkspaceSystemPromptAdvisorProvider workspaceSystemPromptAdvisorProvider = mock(
            WorkspaceSystemPromptAdvisorProvider.class);

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class),
            createClusterElementDefinitionService(
                createChatModel(new ArrayList<>(), callNumber -> finalAnswer()), null),
            createToolCallingManagerFactory(), List.of(), List.of(workspaceSystemPromptAdvisorProvider), List.of());

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            mock(ActionContext.class));

        verifyNoInteractions(workspaceSystemPromptAdvisorProvider);
    }

    @Test
    void testWorkspaceGuardrailsCoverEveryModelCallOfTheRun() throws Exception {
        List<Boolean> jsonResponses = new ArrayList<>();
        List<Prompt> prompts = new ArrayList<>();
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(PlatformType.AUTOMATION, 5L, "workflow1"))
            .thenReturn(Optional.of(new MarkingWorkspaceGuardrails(jsonResponses)));

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts,
            callNumber -> switch (callNumber) {
                case 1 -> lookUpToolCallResponse();
                case 2 -> textResponse("{}");
                case 3 -> suspendingToolCallResponse(FIRST_TOOL_CALL_ID);
                default -> finalAnswer();
            }, workspaceGuardrailsProvider);

        Map<String, Object> inputParameterValues = new HashMap<>(createInputParameters("TEXT").toMap());

        inputParameterValues.put(
            TOOL_SIMULATIONS, Map.of(LOOK_UP_TOOL_NAME, Map.of(RESPONSE_PROMPT, "Return a customer")));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            MockParametersFactory.create(inputParameterValues), createConnectionParameters(), createExtensions(false),
            createWorkflowActionContext(suspendReference));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)),
            createWorkflowActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(jsonResponses).containsOnly(false);
        assertThat(prompts).hasSize(4)
            .allSatisfy(
                prompt -> assertThat(getTexts(prompt.getInstructions()))
                    .filteredOn(MarkingWorkspaceGuardrails.MARKER::equals)
                    .hasSize(1));
    }

    @Test
    void testGuardedRunStoresRedactedMessagesInTheChatMemory() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction.Result chatMemoryResult = ChatMemoryFunction.Result.of(
            MessageChatMemoryAdvisor.builder(chatMemory)
                .build(),
            chatMemory);

        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = AiAgentChatAction.of(
            mock(AiAgentToolFacade.class),
            createClusterElementDefinitionService(
                createChatModel(
                    prompts,
                    callNumber -> callNumber == 1
                        ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer()),
                chatMemoryResult),
            createToolCallingManagerFactory(), List.of(), List.of(),
            List.of(
                (platformType, jobPrincipalId, workflowId) -> Optional.of(new MemoryRedactingWorkspaceGuardrails())));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
            createActionContext(suspendReference));

        Object resumeResult = getResumePerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(true),
            toPersistedContinueParameters(suspendReference.get()),
            MockParametersFactory.create(Map.of("approved", true)), createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
        assertThat(prompts).hasSize(2)
            .allSatisfy(prompt -> assertThat(getTexts(prompt.getInstructions())).contains(USER_PROMPT));
        assertThat(getTexts(chatMemory.get(CONVERSATION_ID))).containsExactly(
            MemoryRedactingWorkspaceGuardrails.LABEL, MemoryRedactingWorkspaceGuardrails.LABEL);
    }

    @Test
    void testBlockedUserMessageNeverReachesTheModelAndIsNotAModelFailure() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(new BlockingWorkspaceGuardrails(USER_PROMPT)));

        assertThatThrownBy(() -> getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createRecordingActionContext(new AtomicReference<>())))
                .hasMessageContaining(BlockingWorkspaceGuardrails.MESSAGE);

        assertThat(prompts).isEmpty();

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).isEmpty();
    }

    @Test
    void testJsonResponseFormatReachesTheGuardrails() throws Exception {
        List<Boolean> jsonResponses = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            new ArrayList<>(), callNumber -> textResponse("{}"),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(
                new MarkingWorkspaceGuardrails(jsonResponses)));

        ActionContext actionContext = createActionContext(new AtomicReference<>());

        mockJson(actionContext);

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("JSON"), createConnectionParameters(), createExtensions(false), actionContext);

        assertThat(jsonResponses).isNotEmpty()
            .containsOnly(true);
    }

    @Test
    void testFailingGuardIsNotAModelFailure() throws Exception {
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        when(workspaceGuardrails.checkUserMessages(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(workspaceGuardrails.guard(any(), anyBoolean())).thenAnswer(invocation -> {
            ChatModel chatModel = invocation.getArgument(0);

            return new ChatModel() {

                @Override
                public ChatResponse call(Prompt prompt) {
                    throw new IllegalStateException("prompt not checked");
                }

                @Override
                public ChatOptions getOptions() {
                    return chatModel.getOptions();
                }
            };
        });

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            new ArrayList<>(), callNumber -> finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(workspaceGuardrails));

        assertThatThrownBy(() -> getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createRecordingActionContext(new AtomicReference<>()))).hasMessageContaining("prompt not checked");

        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        assertThat(drain.records()).noneMatch(
            callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED);
    }

    @Test
    void testCheckedUserMessageReachesTheModelInsteadOfTheOriginal() throws Exception {
        List<Prompt> prompts = new ArrayList<>();
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        when(workspaceGuardrails.checkUserMessages(any())).thenReturn(List.of(new UserMessage("[BLOCKED]")));
        when(workspaceGuardrails.guard(any(), anyBoolean())).thenAnswer(invocation -> invocation.getArgument(0));

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(workspaceGuardrails));

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(new AtomicReference<>()));

        assertThat(prompts).hasSize(1);
        assertThat(getTexts(prompts.getFirst()
            .getInstructions())).contains("[BLOCKED]")
                .doesNotContain(USER_PROMPT);
    }

    @Test
    void testAnswerToAQuestionIsCheckedButTheQuestionIsNot() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> callNumber == 1 ? suspendingToolCallResponse(FIRST_TOOL_CALL_ID) : finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> Optional.of(new BlockingWorkspaceGuardrails("falcon")));

        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            createActionContext(suspendReference));

        Map<String, Object> continueParameters = new HashMap<>(
            toPersistedContinueParameters(suspendReference.get()).toMap());

        QuestionSuspension questionSuspension = new QuestionSuspension(
            List.of(new QuestionSuspension.Question("Which falcon?", List.of(), false)));

        continueParameters.putAll(questionSuspension.toContinueParameters());

        MultipleConnectionsResumePerformFunction resumePerformFunction = getResumePerformFunction(
            chatActionDefinition);

        assertThatThrownBy(() -> resumePerformFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            MockParametersFactory.create(continueParameters),
            MockParametersFactory.create(Map.of("reply", "the falcon project")),
            createActionContext(new AtomicReference<>())))
                .hasMessageContaining(BlockingWorkspaceGuardrails.MESSAGE);

        assertThat(prompts).hasSize(1);

        Object resumeResult = resumePerformFunction.apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            MockParametersFactory.create(continueParameters),
            MockParametersFactory.create(Map.of("reply", "the other one", "question_0", "falcon")),
            createActionContext(new AtomicReference<>()));

        assertThat(resumeResult).isEqualTo(FINAL_ANSWER);
    }

    @Test
    void testUnreadableWorkspaceGuardrailsFailTheRun() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer(),
            (platformType, jobPrincipalId, workflowId) -> {
                throw new IllegalStateException("settings unavailable");
            });

        assertThatThrownBy(() -> getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            mock(ActionContext.class))).isInstanceOf(GuardrailsException.class)
                .hasRootCauseMessage("settings unavailable");

        assertThat(prompts).isEmpty();
    }

    @Test
    void testPerformWithAContextThatIsNotActionContextAware() throws Exception {
        List<Prompt> prompts = new ArrayList<>();

        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition = createChatActionDefinition(
            prompts, callNumber -> finalAnswer());

        Object performResult = getPerformFunction(chatActionDefinition).apply(
            createInputParameters("TEXT"), createConnectionParameters(), createExtensions(false),
            mock(ActionContext.class));

        assertThat(performResult).isEqualTo(FINAL_ANSWER);
    }

    private static ToolCallback createRequestApprovalToolCallback(
        MultipleConnectionsToolFunction requestApprovalToolFunction, ClusterElement clusterElement,
        ActionContext actionContext) {

        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.toActionContext("approval", 1, "requestApproval", null)).thenReturn(actionContext);

        Function<Map<String, Object>, Object> toolFunction = request -> {
            try {
                return requestApprovalToolFunction.apply(
                    ParametersFactory.create(request), ParametersFactory.create(Map.of()),
                    ParametersFactory.create(clusterElement.getExtensions()), Map.of(), clusterElementContext);
            } catch (Exception exception) {
                throw new ExecutionException(exception, mock(ErrorType.class));
            }
        };

        return FunctionToolCallback.builder(SUSPENDING_TOOL_NAME, toolFunction)
            .description("Request an approval")
            .inputType(Map.class)
            .build();
    }

    private static Parameters createRequestApprovalExtensions() {
        Map<String, Object> channelElementMap = Map.of(
            "name", "slack_1", "type", "slack/v1/slack", "parameters", Map.of());
        Map<String, Object> toolElementMap = Map.of(
            "name", "requestApproval_1", "type", "approval/v1/requestApproval", "parameters", Map.of(),
            "clusterElements", Map.of("approvalChannels", List.of(channelElementMap)));
        Map<String, Object> modelElementMap = Map.of(
            "name", "model_1", "type", "testComponent/v1/testModel", "parameters", Map.of("model", "gpt-4o"));

        return MockParametersFactory.create(
            Map.of("clusterElements", Map.of("model", modelElementMap, "tools", List.of(toolElementMap))));
    }

    private static void assertSingleSetUpFailure(String workflowNodeName, String error) {
        ClusterElementCallDrain drain = ClusterElementCallRecorder.getInstance()
            .drain(TASK_EXECUTION_ID);

        List<ClusterElementCallRecord> failedRecords = drain.records()
            .stream()
            .filter(callRecord -> callRecord.status() == ClusterElementCallRecord.Status.FAILED)
            .toList();

        assertThat(failedRecords).hasSize(1);

        ClusterElementCallRecord failedRecord = failedRecords.getFirst();

        assertThat(failedRecord.workflowNodeName()).isEqualTo(workflowNodeName);
        assertThat(failedRecord.componentName()).isEqualTo("testComponent");
        assertThat(failedRecord.parentId()).isNull();
        assertThat(failedRecord.error()).isEqualTo(error);
    }

    private static AiAgentChatAction.ChatActionDefinitionWrapper createChatActionDefinition(
        List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction) throws Exception {

        return createChatActionDefinition(prompts, responseFunction, (ChatMemoryFunction.Result) null);
    }

    private static AiAgentChatAction.ChatActionDefinitionWrapper createChatActionDefinition(
        List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction,
        ChatMemoryFunction.@Nullable Result chatMemoryResult) throws Exception {

        return AiAgentChatAction.of(
            mock(AiAgentToolFacade.class),
            createClusterElementDefinitionService(createChatModel(prompts, responseFunction), chatMemoryResult),
            createToolCallingManagerFactory(), List.of(), List.of(), List.of());
    }

    private static AiAgentChatAction.ChatActionDefinitionWrapper createChatActionDefinition(
        List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction,
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider) throws Exception {

        return AiAgentChatAction.of(
            mock(AiAgentToolFacade.class),
            createClusterElementDefinitionService(createChatModel(prompts, responseFunction), null),
            createToolCallingManagerFactory(), List.of(), List.of(), List.of(workspaceGuardrailsProvider));
    }

    private static ActionContextAware createWorkflowActionContext(
        AtomicReference<ActionContext.Suspend> suspendReference) {

        ActionContextAware actionContext = createActionContext(suspendReference);

        when(actionContext.getJobPrincipalId()).thenReturn(5L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getWorkflowId()).thenReturn("workflow1");
        when(actionContext.isEditorEnvironment()).thenReturn(true);

        return actionContext;
    }

    private static ActionContextAware createRecordingActionContext(
        AtomicReference<ActionContext.Suspend> suspendReference) {

        ActionContextAware actionContext = createActionContext(suspendReference);

        when(actionContext.getJobId()).thenReturn(JOB_ID);
        when(actionContext.getTaskExecutionId()).thenReturn(TASK_EXECUTION_ID);

        return actionContext;
    }

    private static AiAgentChatAction.ChatActionDefinitionWrapper createGuardedChatActionDefinition(
        List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction,
        ChatMemoryFunction.@Nullable Result chatMemoryResult, boolean withRag) throws Exception {

        return createGuardedChatActionDefinition(
            prompts, responseFunction, chatMemoryResult, withRag ? new PassThroughAdvisor("rag", 0) : null);
    }

    private static AiAgentChatAction.ChatActionDefinitionWrapper createGuardedChatActionDefinition(
        List<Prompt> prompts, Function<Integer, ChatResponse> responseFunction,
        ChatMemoryFunction.@Nullable Result chatMemoryResult, @Nullable CallAdvisor ragAdvisor) throws Exception {

        ClusterElementDefinitionService clusterElementDefinitionService = createClusterElementDefinitionService(
            createChatModel(prompts, responseFunction), chatMemoryResult);

        Parameters empty = MockParametersFactory.create(Map.of());

        GuardrailsFunction guardrailsFunction = (
            inputParameters, connectionParameters, extensions, componentConnections, context,
            conversationHistory) -> CheckForViolationsAdvisor.builder()
                .context(context)
                .blockedMessage(BLOCKED_MARKER)
                .add("neverMatches", new NeverMatchingCheck(), empty, empty, empty)
                .build();

        when(clusterElementDefinitionService.<GuardrailsFunction>getClusterElement(
            eq("testComponent"), eq(1), eq("testGuardrail"))).thenReturn(guardrailsFunction);

        if (ragAdvisor != null) {
            RagFunction ragFunction = (
                inputParameters, connectionParameters, extensions, componentConnections) -> ragAdvisor;

            when(clusterElementDefinitionService.<RagFunction>getClusterElement(
                eq("testComponent"), eq(1), eq("testRag"))).thenReturn(ragFunction);
        }

        return AiAgentChatAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService, createToolCallingManagerFactory(),
            List.of(),
            List.of(), List.of());
    }

    private static MultipleConnectionsPerformFunction getPerformFunction(
        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition) {

        return (MultipleConnectionsPerformFunction) chatActionDefinition.getPerform()
            .orElseThrow();
    }

    private static MultipleConnectionsResumePerformFunction getResumePerformFunction(
        AiAgentChatAction.ChatActionDefinitionWrapper chatActionDefinition) {

        return (MultipleConnectionsResumePerformFunction) chatActionDefinition.getResumePerform()
            .orElseThrow();
    }

    private static AgentToolSuspension getAgentToolSuspension(ActionContext.Suspend suspend) {
        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters).containsKey(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        return (AgentToolSuspension) continueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object value) {
        return (Map<String, Object>) value;
    }

    private static List<Prompt> getResumedPrompts(List<Prompt> prompts) {
        return prompts.stream()
            .filter(prompt -> findLastToolResponseMessage(prompt.getInstructions()) != null)
            .toList();
    }

    private static long countUserMessages(List<Message> messages) {
        return messages.stream()
            .filter(message -> message instanceof UserMessage)
            .count();
    }

    private static List<String> getTexts(List<Message> messages) {
        return messages.stream()
            .map(Message::getText)
            .filter(text -> text != null && !text.isEmpty())
            .toList();
    }

    private static ChatResponse finalAnswer() {
        return textResponse(FINAL_ANSWER);
    }

    private static ChatResponse lookUpToolCallResponse() {
        return toolCallResponse(LOOK_UP_TOOL_NAME, "call_look_up");
    }

    private static ChatResponse suspendingToolCallResponse(String toolCallId) {
        return toolCallResponse(SUSPENDING_TOOL_NAME, toolCallId);
    }

    private static final class NeverMatchingCheck implements GuardrailCheckFunction {

        @Override
        public Optional<Violation> apply(String text, GuardrailContext context) {
            return Optional.empty();
        }

        @Override
        public GuardrailStage stage() {
            return GuardrailStage.PREFLIGHT;
        }
    }

    private static final class PassThroughAdvisor implements CallAdvisor {

        private final String name;
        private final int order;

        private PassThroughAdvisor(String name, int order) {
            this.name = name;
            this.order = order;
        }

        @Override
        public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
            return callAdvisorChain.nextCall(chatClientRequest);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public int getOrder() {
            return order;
        }
    }

    private static final class BlockingWorkspaceGuardrails implements WorkspaceGuardrails {

        private static final String MESSAGE = "The message contains a blocked term.";

        private final String blockedTerm;

        private BlockingWorkspaceGuardrails(String blockedTerm) {
            this.blockedTerm = blockedTerm;
        }

        @Override
        public Optional<String> checkToolInput(String toolInput) {
            return Optional.empty();
        }

        @Override
        public List<Message> checkUserMessages(List<Message> messages) {
            if (getTexts(messages).stream()
                .anyMatch(text -> text.contains(blockedTerm))) {

                throw new IllegalStateException(MESSAGE);
            }

            return messages;
        }

        @Override
        public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
            return chatModel;
        }

        @Override
        public boolean isMemoryRedacted() {
            return false;
        }

        @Override
        public List<Message> redactForMemory(List<Message> messages) {
            return messages;
        }
    }

    private static final class MemoryRedactingWorkspaceGuardrails implements WorkspaceGuardrails {

        private static final String LABEL = "[REDACTED]";

        @Override
        public Optional<String> checkToolInput(String toolInput) {
            return Optional.empty();
        }

        @Override
        public List<Message> checkUserMessages(List<Message> messages) {
            return messages;
        }

        @Override
        public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
            return chatModel;
        }

        @Override
        public boolean isMemoryRedacted() {
            return true;
        }

        @Override
        public List<Message> redactForMemory(List<Message> messages) {
            return messages.stream()
                .map(message -> message instanceof UserMessage
                    ? new UserMessage(LABEL) : (Message) new AssistantMessage(LABEL))
                .toList();
        }
    }

    private static final class MarkingWorkspaceGuardrails implements WorkspaceGuardrails {

        private static final String MARKER = "guarded";

        private final List<Boolean> jsonResponses;

        private MarkingWorkspaceGuardrails(List<Boolean> jsonResponses) {
            this.jsonResponses = jsonResponses;
        }

        @Override
        public Optional<String> checkToolInput(String toolInput) {
            return Optional.empty();
        }

        @Override
        public List<Message> checkUserMessages(List<Message> messages) {
            return messages;
        }

        @Override
        public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
            jsonResponses.add(jsonResponse);

            return new ChatModel() {

                @Override
                public ChatResponse call(Prompt prompt) {
                    List<Message> messages = new ArrayList<>(prompt.getInstructions());

                    messages.addFirst(new SystemMessage(MARKER));

                    return chatModel.call(new Prompt(messages, prompt.getOptions()));
                }

                @Override
                public ChatOptions getOptions() {
                    return chatModel.getOptions();
                }
            };
        }

        @Override
        public boolean isMemoryRedacted() {
            return false;
        }

        @Override
        public List<Message> redactForMemory(List<Message> messages) {
            return messages;
        }
    }

    private static final class WorkspaceInstructionsAdvisor implements CallAdvisor {

        private static final String INSTRUCTIONS = "Always answer in German.";

        @Override
        public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
            Prompt prompt = chatClientRequest.prompt();

            List<Message> messages = new ArrayList<>(prompt.getInstructions());

            messages.addFirst(new SystemMessage(INSTRUCTIONS));

            return callAdvisorChain.nextCall(
                chatClientRequest.mutate()
                    .prompt(new Prompt(messages, prompt.getOptions()))
                    .build());
        }

        @Override
        public String getName() {
            return "workspaceInstructions";
        }

        @Override
        public int getOrder() {
            return HIGHEST_PRECEDENCE + 500;
        }
    }

    private static final class FailingRagAdvisor implements CallAdvisor {

        @Override
        public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
            throw new IllegalStateException("vector store unavailable");
        }

        @Override
        public String getName() {
            return "failingRag";
        }

        @Override
        public int getOrder() {
            return 0;
        }
    }

    private static final class FailingMemoryAdvisor implements BaseAdvisor {

        @Override
        public ChatClientRequest before(ChatClientRequest chatClientRequest, AdvisorChain advisorChain) {
            throw new IllegalStateException("memory store unavailable");
        }

        @Override
        public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
            return chatClientResponse;
        }

        @Override
        public Scheduler getScheduler() {
            return DEFAULT_SCHEDULER;
        }

        @Override
        public String getName() {
            return "failingMemory";
        }

        @Override
        public int getOrder() {
            return 0;
        }
    }

    private static final class HumanAnswerBlockingAdvisor implements CallAdvisor {

        static final String BLOCKED_MESSAGE = "The answer was blocked.";
        static final String VIOLATION = "forbidden answer";

        @Override
        public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
            Prompt prompt = chatClientRequest.prompt();

            for (Message message : prompt.getInstructions()) {
                String humanResponseText = HumanToolResponses.getHumanResponseText(message);

                if (humanResponseText != null && humanResponseText.contains(VIOLATION)) {
                    ChatResponse chatResponse = new ChatResponse(
                        List.of(new Generation(new AssistantMessage(BLOCKED_MESSAGE))));

                    return ChatClientResponse.builder()
                        .chatResponse(chatResponse)
                        .build();
                }
            }

            return callAdvisorChain.nextCall(chatClientRequest);
        }

        @Override
        public String getName() {
            return "humanAnswerBlocking";
        }

        @Override
        public int getOrder() {
            return HIGHEST_PRECEDENCE;
        }
    }
}
