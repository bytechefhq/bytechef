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

package com.bytechef.component.ai.agent.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.ai.agent.utils.cluster.ApprovalGateToolCallback;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;

class SuspendableToolCallingManagerTest {

    private static final String SUSPENDED_TOOL_RESULT = createSuspendedToolResult();

    private final Prompt prompt = new Prompt(List.of());
    private final ChatResponse chatResponse = ChatResponse.builder()
        .generations(List.of())
        .build();

    @Test
    void testNoSuspendReturnsDelegateResultUnchanged() {
        ToolExecutionResult delegateResult = ToolExecutionResult.builder()
            .conversationHistory(List.of())
            .returnDirect(false)
            .build();
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(delegateResult);

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(null);

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(prompt, chatResponse);

        assertEquals(delegateResult, result);
        assertFalse(result.returnDirect());
    }

    @Test
    void testSuspendCapturesConversationAndHaltsLoop() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "otherTool", "real result"),
                        new ToolResponseMessage.ToolResponse(
                            "call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(suspendWithSuspendedToolResult(Map.of("formUrl", "https://x")));

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(prompt, chatResponse);

        assertTrue(result.returnDirect());
        assertTrue(ToolExecutionResult.buildGenerations(result)
            .isEmpty());

        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        Map<String, ?> continueParameters = captor.getValue()
            .continueParameters();

        AgentToolSuspension agentToolSuspension =
            (AgentToolSuspension) continueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertNotNull(agentToolSuspension);
        assertEquals("call_b", agentToolSuspension.single()
            .toolCallId());
        assertEquals(ConversationState.from(conversation), agentToolSuspension.conversation());
        assertEquals(SUSPENDED_TOOL_RESULT, agentToolSuspension.single()
            .suspendedToolResult());
        assertEquals("https://x", continueParameters.get("formUrl"));
        assertEquals(3, continueParameters.size());
    }

    @Test
    void testStoresTheSuspendedCall() {
        long jobId = 64041L;
        long taskExecutionId = 640411L;

        ClusterElementCallRecorder recorder = ClusterElementCallRecorder.getInstance();

        ClusterElementCallRef callRef = recorder.callStarted(
            jobId, taskExecutionId, "approval_1", "approval", "requestApproval", null, "{}");

        recorder.callSuspended(jobId, taskExecutionId, SUSPENDED_TOOL_RESULT, callRef);

        try {
            List<Message> conversation = List.of(
                ToolResponseMessage.builder()
                    .responses(
                        List.of(
                            new ToolResponseMessage.ToolResponse(
                                "call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))
                    .build());
            ToolCallingManager delegate = mock(ToolCallingManager.class);

            when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
                ToolExecutionResult.builder()
                    .conversationHistory(conversation)
                    .returnDirect(false)
                    .build());

            ActionContextAware context = mock(ActionContextAware.class);

            when(context.getJobId()).thenReturn(jobId);
            when(context.getTaskExecutionId()).thenReturn(taskExecutionId);
            when(context.getSuspend()).thenReturn(suspendWithSuspendedToolResult(Map.of()));

            new SuspendableToolCallingManager(delegate, context).executeToolCalls(prompt, chatResponse);

            ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

            verify(context).suspend(captor.capture());

            AgentToolSuspension agentToolSuspension = (AgentToolSuspension) captor.getValue()
                .continueParameters()
                .get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

            assertEquals(callRef.id(), agentToolSuspension.single()
                .clusterElementCallId());
            assertEquals("approval_1", agentToolSuspension.single()
                .workflowNodeName());
        } finally {
            recorder.drain(taskExecutionId);
        }
    }

    @Test
    void testDelegateExceptionWithOrphanSuspendRethrowsCleanly() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        RuntimeException delegateException = new RuntimeException("downstream tool blew up");

        when(delegate.executeToolCalls(prompt, chatResponse)).thenThrow(delegateException);

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(
            new ActionContext.Suspend(Map.of("formUrl", "https://x"), Instant.now()));

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);

        RuntimeException thrown = assertThrows(
            RuntimeException.class, () -> manager.executeToolCalls(prompt, chatResponse));

        assertEquals(delegateException, thrown, "Delegate's exception must propagate unchanged");
    }

    @Test
    void testDelegateExceptionWithoutSuspendRethrowsCleanly() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        RuntimeException delegateException = new RuntimeException("downstream tool blew up");

        when(delegate.executeToolCalls(prompt, chatResponse)).thenThrow(delegateException);

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(null);

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);

        RuntimeException thrown = assertThrows(
            RuntimeException.class, () -> manager.executeToolCalls(prompt, chatResponse));

        assertEquals(delegateException, thrown);
    }

    @Test
    void testTwoSuspendedToolResultsInOneBatchThrows() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "t1", SUSPENDED_TOOL_RESULT),
                        new ToolResponseMessage.ToolResponse("call_b", "t2", SUSPENDED_TOOL_RESULT)))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(suspendWithSuspendedToolResult(Map.of()));

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> manager.executeToolCalls(prompt, chatResponse));

        assertTrue(
            exception.getMessage()
                .contains("More than one suspended tool response found"));
    }

    @Test
    void testAToolResultThatOnlyLooksLikeASuspensionIsNotTreatedAsOne() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "httpTool", createSuspendedToolResult()),
                        new ToolResponseMessage.ToolResponse("call_b", "mcpTool", "__BYTECHEF_TOOL_SUSPENDED__"),
                        new ToolResponseMessage.ToolResponse("call_c", "requestApproval", SUSPENDED_TOOL_RESULT)))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(suspendWithSuspendedToolResult(Map.of()));

        new SuspendableToolCallingManager(delegate, context).executeToolCalls(prompt, chatResponse);

        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        AgentToolSuspension agentToolSuspension = (AgentToolSuspension) captor.getValue()
            .continueParameters()
            .get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertNotNull(agentToolSuspension);
        assertEquals("call_c", agentToolSuspension.single()
            .toolCallId());
    }

    @Test
    void testASuspendedToolResultWithoutASuspendIsReturnedUnchanged() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse(
                            "call_a", "requestApproval", SUSPENDED_TOOL_RESULT)))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(null);

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(prompt, chatResponse);

        assertEquals(conversation, result.conversationHistory());
        assertFalse(result.returnDirect());

        verify(context, never()).suspend(any());
    }

    @Test
    void testReservedContinueParameterKeyCollisionThrows() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "requestApproval", SUSPENDED_TOOL_RESULT)))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(
            new ActionContext.Suspend(
                Map.of(AgentToolSuspension.CONTINUE_PARAMETER_KEY, "tool value"), Instant.now()));

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> manager.executeToolCalls(prompt, chatResponse));

        assertTrue(
            exception.getMessage()
                .contains(AgentToolSuspension.CONTINUE_PARAMETER_KEY));
        verify(context, never()).suspend(any());
    }

    @Test
    void testSuspendWithoutSuspendedToolResponseThrows() {
        List<Message> conversation = List.of(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "requestApproval", "approval request failed")))
                .build());
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenReturn(
            ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build());

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), Instant.now()));

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class, () -> manager.executeToolCalls(prompt, chatResponse));

        assertTrue(
            exception.getMessage()
                .contains("approval request failed"));
    }

    @Test
    void testToolCallsAfterTheSuspendingToolInTheSameRoundAreNotExecuted() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockSequentialDelegate(executedToolNames, suspendReference, "requestApproval");

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(
                    toolCall("call_a", "lookUp"), toolCall("call_b", "requestApproval"),
                    toolCall("call_c", "deleteRecord")));

        assertEquals(List.of("lookUp", "requestApproval"), executedToolNames);
        assertTrue(result.returnDirect());

        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        AgentToolSuspension agentToolSuspension = (AgentToolSuspension) captor.getValue()
            .continueParameters()
            .get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertNotNull(agentToolSuspension);
        assertEquals("call_b", agentToolSuspension.single()
            .toolCallId());

        List<Message> conversation = agentToolSuspension.conversation()
            .toMessages();

        assertEquals(
            List.of("call_a", "call_b", "call_c"),
            ((AssistantMessage) conversation.get(conversation.size() - 2)).getToolCalls()
                .stream()
                .map(AssistantMessage.ToolCall::id)
                .toList());

        List<ToolResponseMessage.ToolResponse> toolResponses =
            ((ToolResponseMessage) conversation.getLast()).getResponses();

        assertEquals(List.of("call_a", "call_b", "call_c"), toolResponses.stream()
            .map(ToolResponseMessage.ToolResponse::id)
            .toList());
        assertEquals("lookUp result", toolResponses.get(0)
            .responseData());
        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(2)
            .responseData());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", " "
    })
    void testSuspendingToolCallWithoutAnIdGetsOneAndResumes(@Nullable String toolCallId) {
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockSequentialDelegate(new ArrayList<>(), suspendReference, "requestApproval");

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(prompt, toolCallResponse(toolCall(toolCallId, "requestApproval")));

        assertTrue(result.returnDirect());

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        assertFalse(StringUtils.isBlank(pendingToolCall.toolCallId()));

        List<Message> conversation = agentToolSuspension.resumeConversation("approved");

        AssistantMessage assistantMessage = (AssistantMessage) conversation.get(conversation.size() - 2);
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) conversation.getLast();

        AssistantMessage.ToolCall toolCall = assistantMessage.getToolCalls()
            .getFirst();
        ToolResponseMessage.ToolResponse toolResponse = toolResponseMessage.getResponses()
            .getFirst();

        assertEquals(pendingToolCall.toolCallId(), toolCall.id());
        assertEquals(pendingToolCall.toolCallId(), toolResponse.id());
        assertEquals("approved", toolResponse.responseData());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "call_same"
    })
    void testToolCallsThatShareAnIdAreToldApartWhenTheRoundIsReplayed(@Nullable String toolCallId) {
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockSequentialDelegate(new ArrayList<>(), suspendReference, "requestApproval");

        new SuspendableToolCallingManager(delegate, context).executeToolCalls(
            prompt, toolCallResponse(
                toolCall(toolCallId, "requestApproval"),
                new AssistantMessage.ToolCall(toolCallId, "function", "deleteRecord", "{\"id\":1}"),
                new AssistantMessage.ToolCall(toolCallId, "function", "deleteRecord", "{\"id\":2}")));

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        List<ConversationState.ToolCallEntry> pendingToolCallEntries = agentToolSuspension.findPendingToolCallEntries();

        assertEquals(List.of("requestApproval"), pendingToolCallEntries.stream()
            .map(ConversationState.ToolCallEntry::name)
            .toList());

        DeferredToolCallReplay deferredToolCallReplay = DeferredToolCallReplay.of(
            agentToolSuspension.resumeConversation("approved"));

        List<AssistantMessage.ToolCall> replayedToolCalls = deferredToolCallReplay.toolCalls();

        assertEquals(List.of("{\"id\":1}", "{\"id\":2}"), replayedToolCalls.stream()
            .map(AssistantMessage.ToolCall::arguments)
            .toList());
        assertEquals(2, replayedToolCalls.stream()
            .map(AssistantMessage.ToolCall::id)
            .distinct()
            .count());
    }

    @Test
    void testSecondSuspendingToolInTheSameRoundIsNotExecuted() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockSequentialDelegate(
            executedToolNames, suspendReference, "askUserQuestion", "requestApproval");

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(toolCall("call_a", "askUserQuestion"), toolCall("call_b", "requestApproval")));

        assertEquals(List.of("askUserQuestion"), executedToolNames);
        assertTrue(result.returnDirect());

        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        AgentToolSuspension agentToolSuspension = (AgentToolSuspension) captor.getValue()
            .continueParameters()
            .get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertNotNull(agentToolSuspension);
        assertEquals("call_a", agentToolSuspension.single()
            .toolCallId());
    }

    @Test
    void testAllToolCallsOfARoundWithoutSuspendAreExecuted() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockSequentialDelegate(executedToolNames, suspendReference);

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(prompt, toolCallResponse(toolCall("call_a", "lookUp"), toolCall("call_b", "search")));

        assertEquals(List.of("lookUp", "search"), executedToolNames);
        assertFalse(result.returnDirect());

        List<Message> conversation = result.conversationHistory();

        assertEquals(2, ((AssistantMessage) conversation.get(conversation.size() - 2)).getToolCalls()
            .size());
        assertEquals(List.of("lookUp result", "search result"), ((ToolResponseMessage) conversation.getLast())
            .getResponses()
            .stream()
            .map(ToolResponseMessage.ToolResponse::responseData)
            .toList());

        verify(context, never()).suspend(any());
    }

    @Test
    void testAnInterruptedToolCallEndsTheTurnAndLeavesTheRestOfTheRoundUnexecuted() {
        List<String> executedToolNames = new ArrayList<>();

        ToolCallingManager delegate = mockInterruptingDelegate(executedToolNames);

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(
            delegate, mockSuspendableContext(new AtomicReference<>()));

        ChatResponse response = toolCallResponse(toolCall("call_a", "lookUp"), toolCall("call_b", "deleteRecord"));

        try {
            assertThrows(CancellationException.class, () -> manager.executeToolCalls(prompt, response));
        } finally {
            assertTrue(Thread.interrupted());
        }

        assertEquals(List.of("lookUp"), executedToolNames);
    }

    @Test
    void testAnInterruptedSingleToolCallEndsTheTurn() {
        ToolCallingManager delegate = mockInterruptingDelegate(new ArrayList<>());

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(
            delegate, mockSuspendableContext(new AtomicReference<>()));

        ChatResponse response = toolCallResponse(toolCall("call_a", "lookUp"));

        try {
            assertThrows(CancellationException.class, () -> manager.executeToolCalls(prompt, response));
        } finally {
            assertTrue(Thread.interrupted());
        }
    }

    @Test
    void testAnAlreadyInterruptedThreadExecutesNoToolCall() {
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(
            delegate, mockSuspendableContext(new AtomicReference<>()));

        ChatResponse response = toolCallResponse(toolCall("call_a", "lookUp"));

        Thread thread = Thread.currentThread();

        thread.interrupt();

        try {
            assertThrows(CancellationException.class, () -> manager.executeToolCalls(prompt, response));
        } finally {
            assertTrue(Thread.interrupted());
        }

        verify(delegate, never()).executeToolCalls(any(), any());
    }

    @Test
    void testApprovalGateSuspendIsRecognisedAsAGatedToolCallAtResume() {
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context =
            mock(ActionContextAware.class, withSettings().extraInterfaces(ActionContext.class));

        when(context.getSuspend()).thenAnswer(invocation -> suspendReference.get());
        when(context.getApprovalLinks(any())).thenReturn(
            new ApprovalLinks(
                "https://example.com", "abc123", "https://example.com/job/resume/abc123",
                "https://example.com/resume/abc123"));

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(context)
            .suspend(any(ActionContext.Suspend.class));

        ToolCallback slackToolCallback = mock(ToolCallback.class);

        when(slackToolCallback.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name("SLACK_SEND_MESSAGE")
                .description("Send a Slack message")
                .inputSchema("{}")
                .build());

        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        ApprovalGateToolCallback approvalGateToolCallback = new ApprovalGateToolCallback(
            slackToolCallback,
            new ClusterElement(null, null, Map.of(), null, "slack/v1/sendMessage", Map.of(), "slack_1"),
            "Outbound messages", List.of(), Map.of(), clusterElementDefinitionService, context, null);

        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(prompt, chatResponse)).thenAnswer(invocation -> {
            String toolResult = approvalGateToolCallback.call("{\"text\": \"hi\"}");

            return ToolExecutionResult.builder()
                .conversationHistory(
                    List.of(
                        ToolResponseMessage.builder()
                            .responses(
                                List.of(
                                    new ToolResponseMessage.ToolResponse(
                                        "call_a", "SLACK_SEND_MESSAGE", toolResult)))
                            .build()))
                .returnDirect(false)
                .build();
        });

        new SuspendableToolCallingManager(delegate, context).executeToolCalls(prompt, chatResponse);

        Map<String, ?> continueParameters = suspendReference.get()
            .continueParameters();

        assertNotNull(continueParameters.get(AgentToolSuspension.CONTINUE_PARAMETER_KEY));

        GatedToolSuspension gatedToolSuspension = GatedToolSuspension.from(continueParameters)
            .orElseThrow();

        assertEquals("SLACK_SEND_MESSAGE", gatedToolSuspension.toolName());
        assertEquals("{\"text\": \"hi\"}", gatedToolSuspension.toolInput());

        GatedToolSuspension.ApprovalRequest approvalRequest = Objects.requireNonNull(
            gatedToolSuspension.approvalRequest());

        assertEquals("https://example.com/resume/abc123", approvalRequest.formUrl());
        assertEquals("Outbound messages: approve tool call SLACK_SEND_MESSAGE", approvalRequest.formTitle());
        assertEquals(true, continueParameters.get(MetadataConstants.APPROVAL_RESUME));
        verify(slackToolCallback, never()).call(any());
        verify(slackToolCallback, never()).call(any(), any());
    }

    @Test
    void testTwoSuspendingCallsBothRunIntoOneBatch() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(toolCall("call_a", "callWorkflow"), toolCall("call_b", "callWorkflow")));

        assertEquals(List.of("callWorkflow", "callWorkflow"), executedToolNames);
        assertTrue(result.returnDirect());

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);
        List<String> markers = ToolSuspension.getSuspendedToolResults(suspendReference.get());

        assertEquals(2, markers.size());
        assertEquals(
            List.of("call_a", "call_b"), agentToolSuspension.pending()
                .stream()
                .map(PendingToolCall::toolCallId)
                .toList());
        assertEquals(
            markers, agentToolSuspension.pending()
                .stream()
                .map(PendingToolCall::suspendedToolResult)
                .toList());
        assertEquals(
            markers, agentToolSuspension.pending()
                .stream()
                .map(PendingToolCall::requestId)
                .toList());
    }

    @Test
    void testThreeSuspendingCallsWithOrdinaryToolsBeforeBetweenAndAfterAllExecute() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(
                    toolCall("call_1", "lookUp"), toolCall("call_2", "callWorkflow"), toolCall("call_3", "search"),
                    toolCall("call_4", "callWorkflow"), toolCall("call_5", "callWorkflow"),
                    toolCall("call_6", "format")));

        assertEquals(
            List.of("lookUp", "callWorkflow", "search", "callWorkflow", "callWorkflow", "format"), executedToolNames);

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        assertEquals(
            List.of("call_2", "call_4", "call_5"), agentToolSuspension.pending()
                .stream()
                .map(PendingToolCall::toolCallId)
                .distinct()
                .toList());

        List<Message> conversation = agentToolSuspension.conversation()
            .toMessages();

        List<ToolResponseMessage.ToolResponse> toolResponses =
            ((ToolResponseMessage) conversation.getLast()).getResponses();

        assertEquals(6, toolResponses.size());
        assertEquals("lookUp result", toolResponses.get(0)
            .responseData());
        assertEquals("search result", toolResponses.get(2)
            .responseData());
        assertEquals("format result", toolResponses.get(5)
            .responseData());
    }

    @Test
    void testHumanFirstRoundStillDefersTheRest() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(
                    toolCall("call_a", "requestApproval"), toolCall("call_b", "callWorkflow"),
                    toolCall("call_c", "lookUp")));

        assertEquals(List.of("requestApproval"), executedToolNames);

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        assertEquals("call_a", agentToolSuspension.single()
            .toolCallId());
        assertNull(agentToolSuspension.single()
            .requestId());

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(agentToolSuspension);

        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(1)
            .responseData());
        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(2)
            .responseData());
    }

    @Test
    void testBatchFirstRoundDefersALaterApprovalAsNotExecuted() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(
                    toolCall("call_a", "callWorkflow"), toolCall("call_b", "requestApproval"),
                    toolCall("call_c", "lookUp")));

        assertEquals(List.of("callWorkflow", "requestApproval", "lookUp"), executedToolNames);

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        assertEquals("call_a", agentToolSuspension.single()
            .toolCallId());

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(agentToolSuspension);

        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(1)
            .responseData());
        assertEquals("lookUp result", toolResponses.get(2)
            .responseData());
    }

    @Test
    void testRoundFailsWhenALaterToolReplacesTheBatch() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        SuspendableToolCallingManager manager = new SuspendableToolCallingManager(delegate, context);
        ChatResponse toolCallResponse = toolCallResponse(
            toolCall("call_a", "callWorkflow"), toolCall("call_b", "replaceSuspend"));

        assertThrows(IllegalStateException.class, () -> manager.executeToolCalls(prompt, toolCallResponse));

        verify(context, never()).suspend(any());
    }

    @Test
    void testSubflowCallWithACapOfOneDefersTheRestAsToday() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);
        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference);

        new SuspendableToolCallingManager(delegate, context)
            .executeToolCalls(
                prompt, toolCallResponse(
                    toolCall("call_a", "callWorkflowCapOne"), toolCall("call_b", "callWorkflowCapOne"),
                    toolCall("call_c", "lookUp")));

        assertEquals(List.of("callWorkflowCapOne"), executedToolNames);

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        assertEquals("call_a", pendingToolCall.toolCallId());
        assertEquals(pendingToolCall.suspendedToolResult(), pendingToolCall.requestId());

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(agentToolSuspension);

        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(1)
            .responseData());
        assertEquals(SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, toolResponses.get(2)
            .responseData());
    }

    @Test
    void testSameToolTwiceWithIdenticalInputsGetsTwoPendingCalls() {
        long jobId = 64042L;
        long taskExecutionId = 640421L;

        ClusterElementCallRecorder recorder = ClusterElementCallRecorder.getInstance();

        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();

        ActionContextAware context = mockSuspendableContext(suspendReference);

        when(context.getJobId()).thenReturn(jobId);
        when(context.getTaskExecutionId()).thenReturn(taskExecutionId);

        ToolCallingManager delegate = mockToolDelegate(executedToolNames, suspendReference, jobId, taskExecutionId);

        try {
            new SuspendableToolCallingManager(delegate, context)
                .executeToolCalls(
                    prompt, toolCallResponse(
                        new AssistantMessage.ToolCall("call_a", "function", "callWorkflow", "{\"amount\":5}"),
                        new AssistantMessage.ToolCall("call_b", "function", "callWorkflow", "{\"amount\":5}")));

            AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);
            List<PendingToolCall> pending = agentToolSuspension.pending();

            assertEquals(2, pending.size());
            assertEquals("call_a", pending.get(0)
                .toolCallId());
            assertEquals("call_b", pending.get(1)
                .toolCallId());
            assertNotEquals(
                pending.get(0)
                    .requestId(),
                pending.get(1)
                    .requestId());
            assertNotNull(pending.get(0)
                .clusterElementCallId());
            assertNotNull(pending.get(1)
                .clusterElementCallId());
            assertNotEquals(
                pending.get(0)
                    .clusterElementCallId(),
                pending.get(1)
                    .clusterElementCallId());
        } finally {
            recorder.drain(taskExecutionId);
        }
    }

    @Test
    void testParallelToolCallsOfOneRoundCountTowardsTheLimit() {
        List<String> executedToolNames = new ArrayList<>();
        ActionContextAware context = mockSuspendableContext(new AtomicReference<>());

        SuspendableToolCallingManager suspendableToolCallingManager = new SuspendableToolCallingManager(
            limitedToolCallingManager(2), context);

        Prompt toolPrompt = createToolPrompt(List.of(new UserMessage("go")), executedToolNames, () -> "done");

        ChatResponse roundResponse = toolCallResponse(
            toolCall("call_a", "lookUp"), toolCall("call_b", "lookUp"), toolCall("call_c", "lookUp"));

        ToolCallLimitExceededException exception = assertThrows(
            ToolCallLimitExceededException.class,
            () -> suspendableToolCallingManager.executeToolCalls(toolPrompt, roundResponse));

        assertEquals(2, exception.getLimit());
        assertEquals(2, executedToolNames.size());
    }

    @Test
    void testToolCallsThatWereNotExecutedDoNotCountTowardsTheLimit() {
        List<String> executedToolNames = new ArrayList<>();
        ActionContextAware context = mockSuspendableContext(new AtomicReference<>());

        List<Message> instructions = List.of(
            new UserMessage("go"),
            AssistantMessage.builder()
                .content("")
                .toolCalls(
                    List.of(
                        toolCall("call_a", "lookUp"), toolCall("call_b", "lookUp"), toolCall("call_c", "lookUp")))
                .build(),
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse("call_a", "lookUp", "done"),
                        new ToolResponseMessage.ToolResponse(
                            "call_b", "lookUp", SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT),
                        new ToolResponseMessage.ToolResponse(
                            "call_c", "lookUp", DeferredToolCallReplay.DEFERRED_TOOL_RESULT)))
                .build());

        ToolExecutionResult result = new SuspendableToolCallingManager(limitedToolCallingManager(2), context)
            .executeToolCalls(
                createToolPrompt(instructions, executedToolNames, () -> "done"),
                toolCallResponse(toolCall("call_d", "lookUp")));

        List<Message> conversation = result.conversationHistory();

        assertEquals(1, executedToolNames.size());
        assertEquals(5, conversation.size());
        assertEquals(instructions, conversation.subList(0, 3));
    }

    @Test
    void testAToolCallOverTheLimitAfterASuspendIsDeferredAndKeepsTheSuspend() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();
        ActionContextAware context = mockSuspendableContext(suspendReference);

        Prompt toolPrompt = createToolPrompt(
            List.of(new UserMessage("go")), executedToolNames,
            () -> registerSubflow(suspendReference, null, null, true));

        new SuspendableToolCallingManager(limitedToolCallingManager(1), context)
            .executeToolCalls(
                toolPrompt, toolCallResponse(toolCall("call_a", "lookUp"), toolCall("call_b", "lookUp")));

        AgentToolSuspension agentToolSuspension = captureAgentToolSuspension(context);

        PendingToolCall pendingToolCall = agentToolSuspension.single();

        assertEquals("call_a", pendingToolCall.toolCallId());
        assertEquals(1, executedToolNames.size());

        List<ToolResponseMessage.ToolResponse> toolResponses = lastToolResponses(agentToolSuspension);

        ToolResponseMessage.ToolResponse deferredToolResponse = toolResponses.getLast();

        assertEquals("call_b", deferredToolResponse.id());
        assertEquals(
            SuspendableToolCallingManager.NOT_EXECUTED_TOOL_RESULT, deferredToolResponse.responseData());
    }

    private static ToolCallingManager limitedToolCallingManager(int maxTotalToolCalls) {
        return DefaultToolCallingManager.builder()
            .maxTotalToolCalls(maxTotalToolCalls)
            .build();
    }

    private static Prompt createToolPrompt(
        List<Message> instructions, List<String> executedToolNames, Supplier<String> toolResultSupplier) {

        ToolCallback toolCallback = FunctionToolCallback.builder("lookUp", (Map<String, Object> _) -> {
            executedToolNames.add("lookUp");

            return toolResultSupplier.get();
        })
            .inputType(Map.class)
            .toolCallResultConverter((result, _) -> String.valueOf(result))
            .build();

        return new Prompt(
            instructions,
            ToolCallingChatOptions.builder()
                .toolCallbacks(toolCallback)
                .build());
    }

    @Test
    void testADeferredCallStopsTheAgentAndIsKeptToBeIssuedAgain() {
        List<String> executedToolNames = new ArrayList<>();
        AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();
        ActionContextAware context = mockSuspendableContext(suspendReference);

        when(context.isSuspendDeferred()).thenReturn(true);

        ToolCallingManager toolDelegate = mockSequentialDelegate(executedToolNames, suspendReference, "none");
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(any(), any())).thenAnswer(invocation -> {
            ToolExecutionResult result = toolDelegate.executeToolCalls(
                invocation.getArgument(0), invocation.getArgument(1));

            List<Message> conversation = new ArrayList<>(result.conversationHistory());

            ToolResponseMessage.ToolResponse toolResponse = ((ToolResponseMessage) conversation.removeLast())
                .getResponses()
                .getFirst();

            conversation.add(
                ToolResponseMessage.builder()
                    .responses(
                        List.of(
                            "requestApproval".equals(toolResponse.name())
                                ? new ToolResponseMessage.ToolResponse(
                                    toolResponse.id(), toolResponse.name(), ToolSuspension.deferredToolResult())
                                : toolResponse))
                    .build());

            return ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build();
        });

        ToolExecutionResult result = new SuspendableToolCallingManager(delegate, context).executeToolCalls(
            prompt,
            toolCallResponse(
                toolCall("call_1", "lookUp"), toolCall("call_2", "requestApproval"), toolCall("call_3", "sendMail")));

        assertTrue(result.returnDirect());
        assertEquals(List.of("lookUp", "requestApproval"), executedToolNames);

        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        Map<String, ?> continueParameters = captor.getValue()
            .continueParameters();

        ConversationState conversationState = (ConversationState) continueParameters.get(
            SuspendableToolCallingManager.DEFERRED_CONVERSATION_CONTINUE_PARAMETER_KEY);

        assertNotNull(conversationState);

        DeferredToolCallReplay deferredToolCallReplay = DeferredToolCallReplay.of(conversationState.toMessages());

        assertEquals(
            List.of("requestApproval", "sendMail"),
            deferredToolCallReplay.toolCalls()
                .stream()
                .map(AssistantMessage.ToolCall::name)
                .toList());
    }

    private static AgentToolSuspension captureAgentToolSuspension(ActionContextAware context) {
        ArgumentCaptor<ActionContext.Suspend> captor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(context).suspend(captor.capture());

        AgentToolSuspension agentToolSuspension = (AgentToolSuspension) captor.getValue()
            .continueParameters()
            .get(AgentToolSuspension.CONTINUE_PARAMETER_KEY);

        assertNotNull(agentToolSuspension);

        return agentToolSuspension;
    }

    private static List<ToolResponseMessage.ToolResponse> lastToolResponses(
        AgentToolSuspension agentToolSuspension) {

        List<Message> conversation = agentToolSuspension.conversation()
            .toMessages();

        return ((ToolResponseMessage) conversation.getLast()).getResponses();
    }

    private static ToolCallingManager mockToolDelegate(
        List<String> executedToolNames, AtomicReference<ActionContext.Suspend> suspendReference) {

        return mockToolDelegate(executedToolNames, suspendReference, null, null);
    }

    /**
     * A delegate whose tools behave like the real ones: {@code callWorkflow} registers into the sub-workflow batch
     * ({@code callWorkflowCapOne} as with a cap of 1, which other calls cannot join), {@code requestApproval} suspends
     * for a human unless a batch is open (then it returns the JSON-quoted deferral sentinel), {@code replaceSuspend}
     * overwrites the suspend with a human one, and every other tool returns {@code "<name> result"}.
     */
    private static ToolCallingManager mockToolDelegate(
        List<String> executedToolNames, AtomicReference<ActionContext.Suspend> suspendReference,
        @Nullable Long jobId, @Nullable Long taskExecutionId) {

        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(any(), any())).thenAnswer(invocation -> {
            Prompt toolPrompt = invocation.getArgument(0);
            ChatResponse toolChatResponse = invocation.getArgument(1);

            Generation generation = Objects.requireNonNull(toolChatResponse.getResult());

            AssistantMessage assistantMessage = generation.getOutput();

            AssistantMessage.ToolCall toolCall = assistantMessage.getToolCalls()
                .getFirst();

            executedToolNames.add(toolCall.name());

            ActionContext.Suspend suspend = suspendReference.get();

            String responseData = switch (toolCall.name()) {
                case "callWorkflow" -> registerSubflow(suspendReference, jobId, taskExecutionId, true);
                case "callWorkflowCapOne" -> registerSubflow(suspendReference, jobId, taskExecutionId, false);
                case "requestApproval" -> {
                    if (ToolSuspension.isSubflowBatch(suspend)) {
                        yield "\"" + ToolSuspension.deferredToolResult() + "\"";
                    }

                    suspendReference.set(suspendWithSuspendedToolResult(Map.of()));

                    yield SUSPENDED_TOOL_RESULT;
                }
                case "replaceSuspend" -> {
                    suspendReference.set(suspendWithSuspendedToolResult(Map.of()));

                    yield SUSPENDED_TOOL_RESULT;
                }
                default -> toolCall.name() + " result";
            };

            List<Message> conversation = new ArrayList<>(toolPrompt.getInstructions());

            conversation.add(assistantMessage);
            conversation.add(
                ToolResponseMessage.builder()
                    .responses(
                        List.of(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), responseData)))
                    .build());

            return ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build();
        });

        return delegate;
    }

    private static String registerSubflow(
        AtomicReference<ActionContext.Suspend> suspendReference, @Nullable Long jobId,
        @Nullable Long taskExecutionId, boolean joinable) {

        ActionContext.Suspend suspend = suspendReference.get();

        Map<String, Object> continueParameters = new HashMap<>();
        List<Object> pendingSubflows = new ArrayList<>();
        List<String> markers = new ArrayList<>();

        if (suspend != null) {
            continueParameters.putAll(suspend.continueParameters());
            pendingSubflows.addAll((List<?>) suspend.continueParameters()
                .get(SubflowRequestConstants.PENDING_SUBFLOWS));
            markers.addAll(ToolSuspension.getSuspendedToolResults(suspend));
        }

        String marker = ToolSuspension.newSuspendedToolResult();

        pendingSubflows.add(new PendingSubflowRequest(marker, "workflow-1", "inputs", Map.of("amount", 5)));
        markers.add(marker);

        continueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
        continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOWS, pendingSubflows);
        if (joinable) {
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, markers);
        } else {
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, marker);
        }

        suspendReference.set(new ActionContext.Suspend(continueParameters, null));

        if (jobId != null && taskExecutionId != null) {
            ClusterElementCallRecorder recorder = ClusterElementCallRecorder.getInstance();

            ClusterElementCallRef callRef = recorder.callStarted(
                jobId, taskExecutionId, "callWorkflow_1", "workflow", "callWorkflow", null, "{\"amount\":5}");

            recorder.callSuspended(jobId, taskExecutionId, marker, callRef);
        }

        return marker;
    }

    private static ActionContextAware mockSuspendableContext(
        AtomicReference<ActionContext.Suspend> suspendReference) {

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        return context;
    }

    private static ToolCallingManager mockInterruptingDelegate(List<String> executedToolNames) {
        ToolCallingManager sequentialDelegate = mockSequentialDelegate(
            executedToolNames, new AtomicReference<>(), "none");
        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(any(), any())).thenAnswer(invocation -> {
            ToolExecutionResult result = sequentialDelegate.executeToolCalls(
                invocation.getArgument(0), invocation.getArgument(1));

            Thread thread = Thread.currentThread();

            thread.interrupt();

            return result;
        });

        return delegate;
    }

    private static ToolCallingManager mockSequentialDelegate(
        List<String> executedToolNames, AtomicReference<ActionContext.Suspend> suspendReference,
        String... suspendingToolNames) {

        ToolCallingManager delegate = mock(ToolCallingManager.class);

        when(delegate.executeToolCalls(any(), any())).thenAnswer(invocation -> {
            Prompt toolPrompt = invocation.getArgument(0);
            ChatResponse toolChatResponse = invocation.getArgument(1);

            Generation generation = Objects.requireNonNull(toolChatResponse.getResult());

            AssistantMessage assistantMessage = generation.getOutput();

            AssistantMessage.ToolCall toolCall = assistantMessage.getToolCalls()
                .getFirst();

            executedToolNames.add(toolCall.name());

            String responseData = toolCall.name() + " result";

            if (List.of(suspendingToolNames)
                .contains(toolCall.name())) {

                suspendReference.set(suspendWithSuspendedToolResult(Map.of()));

                responseData = SUSPENDED_TOOL_RESULT;
            }

            List<Message> conversation = new ArrayList<>(toolPrompt.getInstructions());

            conversation.add(assistantMessage);
            conversation.add(
                ToolResponseMessage.builder()
                    .responses(
                        List.of(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), responseData)))
                    .build());

            return ToolExecutionResult.builder()
                .conversationHistory(conversation)
                .returnDirect(false)
                .build();
        });

        return delegate;
    }

    private static AssistantMessage.ToolCall toolCall(@Nullable String id, String name) {
        return new AssistantMessage.ToolCall(id, "function", name, "{}");
    }

    private static ChatResponse toolCallResponse(AssistantMessage.ToolCall... toolCalls) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(toolCalls))
            .build();

        return ChatResponse.builder()
            .generations(List.of(new Generation(assistantMessage)))
            .build();
    }

    private static ActionContext.Suspend suspendWithSuspendedToolResult(Map<String, Object> continueParameters) {
        Map<String, Object> suspendContinueParameters = new HashMap<>(continueParameters);

        suspendContinueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, SUSPENDED_TOOL_RESULT);

        return new ActionContext.Suspend(suspendContinueParameters, Instant.now());
    }

    private static String createSuspendedToolResult() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), Instant.now()));

        return ToolSuspension.suspendedToolResult(actionContext);
    }
}
