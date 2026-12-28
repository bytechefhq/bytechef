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

package com.bytechef.component.ai.agent.utils.cluster;

import static com.bytechef.platform.ai.constant.AiAgentSseEventType.ASK_USER_QUESTION;
import static com.bytechef.platform.ai.constant.AiAgentSseEventType.EVENT_TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.AiAgentToolContext.SseTransport;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.constant.ToolConstants;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentUtilsAskUserQuestionToolTest {

    private static final Map<String, Object> CONVERSATION_PARAMETERS = Map.of(
        ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC", ApprovalChannelFunction.QUESTION_THREAD_ID, "1710.0001",
        ToolConstants.QUESTION_CONVERSATION_ID, "C1");
    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com", "abc123", "https://example.com/job/resume/abc123", "https://example.com/resume/abc123");
    private static final long JOB_ID = 17L;
    private static final String RESUME_URL = "https://example.com/api/job/resume/abc";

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

    private static final List<Map<String, Object>> EXPECTED_QUESTIONS = List.of(
        Map.of(
            "header", "Library",
            "multiSelect", false,
            "options", List.of(
                Map.of("description", "Use alpha", "label", "Alpha"),
                Map.of("description", "Use beta", "label", "Beta")),
            "question", "Which library should we use?"));

    private static final String LINK_ONLY_MESSAGE =
        "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a ByteChef account, "
            +
            "which can answer on the page.";
    private static final List<Map<String, String>> RESPONDENTS = List.of(
        Map.of("place", "SLACK", "id", "U1ABC", "name", "Ana"), Map.of("place", "BYTECHEF", "id", "ana@example.com"));

    private static final ComponentConnection SLACK_CONNECTION = new ComponentConnection(
        "slack", 1, 10L, Map.of(), null);
    private static final ComponentConnection SECOND_SLACK_CONNECTION = new ComponentConnection(
        "slack", 1, 11L, Map.of(), null);

    private ActionContext actionContext;
    private ClusterElementDefinitionService clusterElementDefinitionService;
    private Job job;
    private JobService jobService;
    private OpenQuestionService openQuestionService;
    private ObjectProvider<OpenQuestionService> openQuestionServiceProvider;
    private final AtomicReference<Suspend> suspendReference = new AtomicReference<>();
    private ToolCallback toolCallback;

    @BeforeEach
    void setUp() throws Exception {
        actionContext = mock(ActionContext.class, withSettings().extraInterfaces(ActionContextAware.class));

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any(Suspend.class));

        when(((ActionContextAware) actionContext).getSuspend()).thenAnswer(invocation -> suspendReference.get());

        job = new Job();

        job.setMetadata(Map.of(MetadataConstants.STREAMED_EXECUTION, true));

        jobService = mock(JobService.class);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(((ActionContextAware) actionContext).getJobId()).thenReturn(JOB_ID);

        when(((ActionContextAware) actionContext).getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        openQuestionService = mock(OpenQuestionService.class);
        openQuestionServiceProvider = mock();

        when(openQuestionServiceProvider.getIfAvailable()).thenReturn(openQuestionService);

        toolCallback = createToolCallback(Map.of(), Map.of());
    }

    @Test
    void testCallWithoutToolContextReturnsGuidance() {
        String result = toolCallback.call(TOOL_INPUT);

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT, result);
    }

    @Test
    void testCallWithoutEventTransportReturnsGuidanceWithoutSuspending() {
        ToolContext toolContext = new ToolContext(new AiAgentToolContext(actionContext).toMap());

        String result = toolCallback.call(TOOL_INPUT, toolContext);

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT, result);
        verify(actionContext, never()).suspend(any());
        verify((ActionContextAware) actionContext, never()).getResumeUrl();
    }

    @Test
    void testCallWithResumeUrlSendsQuestionAndSuspends() {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseTransport sseTransport = new SseTransport();

        Instant before = Instant.now();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertTrue(ToolSuspension.isSuspendedToolResult(result, suspendReference.get()));

        Map<String, @Nullable Object> event = getFirstBufferedEvent(sseTransport);

        assertNotNull(event);
        assertEquals(ASK_USER_QUESTION, event.get(EVENT_TYPE));
        assertEquals(RESUME_URL, event.get("resumeUrl"));
        assertEquals(EXPECTED_QUESTIONS, event.get("questions"));

        Suspend suspend = suspendReference.get();

        assertNotNull(suspend);
        Map<String, ?> continueParameters = suspend.continueParameters();

        assertEquals(1, ((List<?>) continueParameters.get("questions")).size());
        assertEquals(true, continueParameters.get(MetadataConstants.STREAMING_RESUME));

        Instant expectedExpiresAt = before.plus(AiAgentUtilsAskUserQuestionTool.SUSPEND_TIMEOUT);
        Duration drift = Duration.between(expectedExpiresAt, suspend.expiresAt());

        assertFalse(drift.isNegative());
        assertTrue(drift.compareTo(Duration.ofMinutes(1)) < 0);
    }

    @Test
    void testCallInARunNotStartedFromAChatTellsTheModelThatNobodyCanAnswer() {
        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_CHAT_RESULT, result);
        assertTrue(getBufferedEvents(sseTransport).isEmpty());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testCallInAChatRunResumedAfterAnApprovalStillAsks() {
        job.setMetadata(
            Map.of(MetadataConstants.STREAMED_EXECUTION, true, MetadataConstants.STREAMING_RESUME, false));

        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(new SseTransport()));

        assertTrue(ToolSuspension.isSuspendedToolResult(result, suspendReference.get()));
    }

    @Test
    void testCallWithoutAJobStillShowsTheQuestion() {
        when(((ActionContextAware) actionContext).getJobId()).thenReturn(null);
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(null);

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT, result);
        assertEquals(1, getBufferedEvents(sseTransport).size());
    }

    @Test
    void testCallInEditorEnvironmentSendsQuestionWithoutResumeUrlAndDoesNotSuspend() {
        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).isEditorEnvironment()).thenReturn(true);
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT, result);

        Map<String, @Nullable Object> event = getFirstBufferedEvent(sseTransport);

        assertNotNull(event);
        assertFalse(event.containsKey("resumeUrl"));
        assertEquals(EXPECTED_QUESTIONS, event.get("questions"));

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testPausableRunSuspendsWithoutATransport() {
        stubEditorRun(true);

        String result = toolCallback.call(
            TOOL_INPUT, new ToolContext(new AiAgentToolContext(actionContext).toMap()));

        assertPausedForTheQuestion(result);
    }

    @Test
    void testPausableRunWithATransportSendsNoEvent() {
        stubEditorRun(true);

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertPausedForTheQuestion(result);
        assertTrue(getBufferedEvents(sseTransport).isEmpty());
    }

    @Test
    void testPausableRunWithAChannelPausesWithoutUsingTheChannel() throws Exception {
        stubEditorRun(true);

        ToolCallback toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        assertPausedForTheQuestion(toolCallback.call(TOOL_INPUT, createToolContext()));

        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testPausableRunDefersWhileASubflowBatchIsOpen() {
        stubEditorRun(true);

        suspendReference.set(
            new Suspend(
                Map.of(
                    MetadataConstants.SUBFLOW_RESUME, true, ToolSuspension.SUSPENDED_TOOL_RESULTS,
                    List.of("marker-1")),
                null));

        String result = toolCallback.call(
            TOOL_INPUT, new ToolContext(new AiAgentToolContext(actionContext).toMap()));

        assertTrue(ToolSuspension.isDeferredToolResult(result));
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testNonPausableRunKeepsTodaysBehaviour() {
        stubEditorRun(false);

        String resultWithoutTransport = toolCallback.call(
            TOOL_INPUT, new ToolContext(new AiAgentToolContext(actionContext).toMap()));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT, resultWithoutTransport);

        SseTransport sseTransport = new SseTransport();

        String resultWithTransport = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT, resultWithTransport);
        assertEquals(1, getBufferedEvents(sseTransport).size());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testCallWithoutResumeUrlSendsQuestionAndTellsModelToEndTurn() {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(null);

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT, result);

        Map<String, @Nullable Object> event = getFirstBufferedEvent(sseTransport);

        assertNotNull(event);
        assertEquals(ASK_USER_QUESTION, event.get(EVENT_TYPE));
        assertFalse(event.containsKey("resumeUrl"));
        assertEquals(EXPECTED_QUESTIONS, event.get("questions"));
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testCallSendsQuestionThroughEmitterWhenPresent() {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseEmitter sseEmitter = mock(SseEmitter.class);
        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(
            TOOL_INPUT, createStreamingToolContext(attach(sseTransport, sseEmitter)));

        assertTrue(ToolSuspension.isSuspendedToolResult(result, suspendReference.get()));
        verify(sseEmitter, times(1)).send(any(Map.class));
    }

    @Test
    void testCallReportsUndeliveredQuestionsWithoutSuspendingWhenEmitterSendFails() {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseEmitter sseEmitter = mock(SseEmitter.class);

        doThrow(new IllegalStateException("client disconnected")).when(sseEmitter)
            .send(any());

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(
            TOOL_INPUT, createStreamingToolContext(attach(sseTransport, sseEmitter)));

        assertEquals(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT, result);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testMalformedInputFailsWithoutSendingAQuestionOrSuspending() {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        SseTransport sseTransport = new SseTransport();

        ToolContext toolContext = createStreamingToolContext(sseTransport);

        assertThrows(RuntimeException.class, () -> toolCallback.call("not json", toolContext));

        assertTrue(getBufferedEvents(sseTransport).isEmpty());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testCallWithoutAgentToolContextReturnsGuidanceAndDoesNotLeakToolContext() {
        SseTransport sseTransport = new SseTransport();

        ToolContext toolContextWithoutAgentToolContext = new ToolContext(Map.of("unrelated", "value"));

        String guidance = toolCallback.call(TOOL_INPUT, toolContextWithoutAgentToolContext);

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT, guidance);
        assertTrue(getBufferedEvents(sseTransport).isEmpty());

        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(null);

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertEquals(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT, result);
    }

    @Test
    void testReturnsSuspendedToolResultWhenSuspendObservedOnActionContext() {
        ToolCallback delegate = mock(ToolCallback.class);
        ActionContextAware actionContextAware = createChatActionContext();

        when(delegate.getToolDefinition()).thenReturn(createToolDefinition());
        AtomicReference<Suspend> currentSuspend = new AtomicReference<>();

        when(delegate.call(eq("input"), any(ToolContext.class))).thenAnswer(invocation -> {
            currentSuspend.set(new ActionContext.Suspend(Map.of("questions", "q1"), null));

            return "real-delegate-result";
        });
        when(actionContextAware.getSuspend()).thenAnswer(invocation -> currentSuspend.get());

        ToolContext toolContext = new ToolContext(
            new AiAgentToolContext(actionContextAware, new SseTransport()).toMap());

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        String result = callback.call("input", toolContext);

        ArgumentCaptor<Suspend> suspendCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(actionContextAware).suspend(suspendCaptor.capture());

        assertTrue(
            ToolSuspension.isSuspendedToolResult(result, suspendCaptor.getValue()),
            "When the tool sets a suspend on the agent context, the callback must replace the delegate's result with " +
                "the suspended tool result so the agent loop can locate the pending tool call on resume.");

        verify(delegate, times(1)).call("input", toolContext);
    }

    @Test
    void testPassesThroughDelegateResultWhenNoSuspendObserved() {
        ToolCallback delegate = mock(ToolCallback.class);
        ActionContextAware actionContextAware = createChatActionContext();

        when(delegate.getToolDefinition()).thenReturn(createToolDefinition());
        when(delegate.call(eq("input"), any(ToolContext.class))).thenReturn("real-delegate-result");
        when(actionContextAware.getSuspend()).thenReturn(null);

        ToolContext toolContext = new ToolContext(
            new AiAgentToolContext(actionContextAware, new SseTransport()).toMap());

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        String result = callback.call("input", toolContext);

        assertEquals("real-delegate-result", result,
            "Without a suspend, the delegate's real result must pass through.");
    }

    @Test
    void testDefersWhileASubflowBatchIsOpen() {
        ToolCallback delegate = mock(ToolCallback.class);
        ActionContextAware actionContextAware = createChatActionContext();

        when(delegate.getToolDefinition()).thenReturn(createToolDefinition());
        when(actionContextAware.getSuspend())
            .thenReturn(
                new ActionContext.Suspend(
                    Map.of(
                        MetadataConstants.SUBFLOW_RESUME, true,
                        ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
                    null));

        ToolContext toolContext = new ToolContext(
            new AiAgentToolContext(actionContextAware, new SseTransport()).toMap());

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        String result = callback.call("input", toolContext);

        assertTrue(ToolSuspension.isDeferredToolResult(result));
        verify(delegate, never()).call(any(), any());
        verify(actionContextAware, never()).suspend(any());
    }

    @Test
    void testReturnsTheDelegateResultWhenTheDelegateDidNotSuspend() {
        ToolCallback delegate = mock(ToolCallback.class);
        ActionContextAware actionContextAware = createChatActionContext();

        when(delegate.getToolDefinition()).thenReturn(createToolDefinition());
        when(delegate.call(eq("input"), any(ToolContext.class))).thenReturn("real-delegate-result");

        // A suspend that was already present before the call and is left untouched by the delegate (here one that is
        // not an open sub-workflow batch) must not be taken for a suspension of this tool call.
        when(actionContextAware.getSuspend())
            .thenReturn(new ActionContext.Suspend(Map.of(ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("m")), null));

        ToolContext toolContext = new ToolContext(
            new AiAgentToolContext(actionContextAware, new SseTransport()).toMap());

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        String result = callback.call("input", toolContext);

        assertEquals("real-delegate-result", result);
        verify(actionContextAware, never()).suspend(any());
    }

    @Test
    void testPassesThroughDelegateResultWhenTheActionContextCannotSuspend() {
        ToolCallback delegate = mock(ToolCallback.class);

        when(delegate.getToolDefinition()).thenReturn(createToolDefinition());
        when(delegate.call(eq("input"), any(ToolContext.class))).thenReturn("real-delegate-result");

        ToolContext toolContext = new ToolContext(
            new AiAgentToolContext(mock(ActionContext.class), new SseTransport())
                .toMap());

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        String result = callback.call("input", toolContext);

        assertEquals("real-delegate-result", result);
    }

    @Test
    void testGetToolDefinitionDelegates() {
        ToolCallback delegate = mock(ToolCallback.class);

        ToolDefinition toolDefinition = createToolDefinition();

        when(delegate.getToolDefinition()).thenReturn(toolDefinition);

        AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback callback =
            new AiAgentUtilsAskUserQuestionTool.ToolContextAwareToolCallback(delegate, jobService);

        assertEquals(toolDefinition, callback.getToolDefinition());
    }

    @Test
    void testAsksOverTheChannelInAScheduledRun() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of("channel", "C1")));

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        Suspend suspend = suspendReference.get();

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();
        assertThat(getBufferedEvents(sseTransport)).isEmpty();

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters.get(MetadataConstants.QUESTION_RESUME)).isEqualTo(true);
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RESUME)).isNull();
        assertThat(continueParameters.get(MetadataConstants.STREAMING_RESUME)).isNull();

        Map<String, ?> inputParameters = getSlackInputParameters();

        assertThat(inputParameters.get("channel")).isEqualTo("C1");
        assertThat(inputParameters.get(ApprovalChannelFunction.FORM_TITLE)).isEqualTo("The AI agent has a question");
        assertThat(inputParameters.get(ApprovalChannelFunction.REQUEST_KIND))
            .isEqualTo(ApprovalChannelFunction.REQUEST_KIND_QUESTION);
        assertThat(inputParameters.get(ApprovalChannelFunction.RESUME_ID)).isEqualTo(APPROVAL_LINKS.resumeId());
        assertThat(inputParameters.get(ApprovalChannelFunction.EXPIRES_AT)).isEqualTo(
            String.valueOf(suspend.expiresAt()));

        Map<?, ?> approvalFormParameters = (Map<?, ?>) continueParameters.get(
            MetadataConstants.APPROVAL_FORM_PARAMETERS);

        assertThat((List<?>) inputParameters.get(ApprovalChannelFunction.INPUTS))
            .hasSize(2)
            .isEqualTo(approvalFormParameters.get(ApprovalChannelFunction.INPUTS));

        InOrder inOrder = inOrder(clusterElementDefinitionService, actionContext);

        inOrder.verify(clusterElementDefinitionService)
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
        inOrder.verify(actionContext, times(2))
            .suspend(any());
    }

    @Test
    void testAsksFromTheNonStreamingAction() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getSlackInputParameters()).isNotEmpty();
    }

    @Test
    void testStreamedChatSendsNoChannelMessage() throws Exception {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        Suspend suspend = suspendReference.get();

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();
        assertThat(getBufferedEvents(sseTransport)).hasSize(1);

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters.get(MetadataConstants.STREAMING_RESUME)).isEqualTo(true);
        assertThat(continueParameters.get(MetadataConstants.QUESTION_RESUME)).isNull();

        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testSynchronousRunDoesNotPause() throws Exception {
        job.setMetadata(Map.of(MetadataConstants.SYNC_EXECUTION, true));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(new SseTransport()));

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_CHAT_RESULT);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testEditorRunSendsNoChannelMessage() throws Exception {
        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).isEditorEnvironment()).thenReturn(true);

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_RESUME_URL_RESULT);
        assertThat(getBufferedEvents(sseTransport)).hasSize(1);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testSubagentCannotAsk() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        assertThat(toolCallback.call(TOOL_INPUT)).isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT);
        assertThat(toolCallback.call(TOOL_INPUT, new ToolContext(Map.of())))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testSubflowBatchIsDeferred() throws Exception {
        job.setMetadata(Map.of());

        suspendReference.set(
            new Suspend(
                Map.of(
                    MetadataConstants.SUBFLOW_RESUME, true, ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
                null));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isDeferredToolResult(result)).isTrue();

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testEveryChannelFailing() throws Exception {
        job.setMetadata(Map.of());

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("channel_not_found"));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);
        assertThat(getSlackInputParameters()).isNotEmpty();

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testChatChannelInAScheduledRunLeavesNothingWaiting() throws Exception {
        job.setMetadata(Map.of());

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("The chat approval channel requires a run with a chat origin"));

        toolCallback = createToolCallback(Map.of(), createChatChannelExtensions());

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), eq(1), eq("chat"), any(), eq(APPROVAL_LINKS.formUrl()), any(),
            eq((ActionContextAware) actionContext));
        verify(actionContext, never()).suspend(any());

        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testChatChannelInAStreamedRunIsNotUsed() throws Exception {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        toolCallback = createToolCallback(Map.of(), createChatChannelExtensions());

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        Suspend suspend = suspendReference.get();

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();

        List<Map<String, @Nullable Object>> events = getBufferedEvents(sseTransport);

        assertThat(events).hasSize(1);
        assertThat(events.getFirst()).containsEntry(EVENT_TYPE, ASK_USER_QUESTION);
        assertThat(suspend.continueParameters()
            .get(MetadataConstants.QUESTION_RESUME)).isNull();

        verify(clusterElementDefinitionService, never())
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void testNoResumeLink() throws Exception {
        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).getApprovalLinks(any())).thenReturn(null);

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testDefaultExpiryIsADay() throws Exception {
        assertExpiry(Map.of(), Duration.ofHours(24));
    }

    @Test
    void testExpiryInHours() throws Exception {
        assertExpiry(Map.of("answerExpiresIn", 3), Duration.ofHours(3));
    }

    @Test
    void testExpiryInDays() throws Exception {
        assertExpiry(Map.of("answerExpiresIn", 3, "answerExpiresInUnit", "DAYS"), Duration.ofDays(3));
    }

    @Test
    void testExpiryWrittenAsTextIsRead() throws Exception {
        assertExpiry(Map.of("answerExpiresIn", "48"), Duration.ofHours(48));
    }

    @Test
    void testExpiryThatIsNotAPositiveNumberIsADay() throws Exception {
        for (Object answerExpiresIn : List.of("soon", "", "0", "-3", 0, -3)) {
            assertExpiry(Map.of("answerExpiresIn", answerExpiresIn), Duration.ofHours(24));
            assertExpiry(
                Map.of("answerExpiresIn", answerExpiresIn, "answerExpiresInUnit", "DAYS"), Duration.ofHours(24));
        }
    }

    @Test
    void testHugeExpiryIsLimitedToAYear() throws Exception {
        for (Object answerExpiresIn : List.of(Long.MAX_VALUE, 1_000_000_000_000L, "99999999999999999999", 366 * 24)) {
            assertExpiry(Map.of("answerExpiresIn", answerExpiresIn), Duration.ofDays(365));
            assertExpiry(
                Map.of("answerExpiresIn", answerExpiresIn, "answerExpiresInUnit", "DAYS"), Duration.ofDays(365));
        }
    }

    @Test
    void testHugeExpiryDoesNotBreakAStreamedChat() throws Exception {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        toolCallback = createToolCallback(
            Map.of("answerExpiresIn", Long.MAX_VALUE, "answerExpiresInUnit", "DAYS"), Map.of());

        SseTransport sseTransport = new SseTransport();

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(sseTransport));

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getBufferedEvents(sseTransport)).hasSize(1);
    }

    @Test
    void testOneFailingChannelDoesNotKeepTheOthersFromAsking() throws Exception {
        job.setMetadata(Map.of());

        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("chat"), anyInt(), any(), any(), any(), any(), any()))
                    .thenThrow(new IllegalStateException("channel_not_found"));

        toolCallback = createToolCallback(
            Map.of(),
            createChannelExtensions(
                Map.of("name", "chat_1", "type", "chat/v1/chat", "parameters", Map.of()),
                Map.of("name", "slack_1", "type", "slack/v1/slack", "parameters", Map.of())));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getSlackInputParameters()).isNotEmpty();

        verify(clusterElementDefinitionService, times(2))
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void testOnlyTheChannelOfThisTriggerIsUsedBesideOneOfAnotherTrigger() throws Exception {
        job.setMetadata(Map.of());
        job.setInputs(Map.of(JobInputConstants.TRIGGER_NAME_INPUT, "schedule_1"));

        toolCallback = createToolCallback(
            Map.of(),
            createChannelExtensions(
                Map.of(
                    "name", "slack_1", "type", "slack/v1/slack", "parameters",
                    Map.of("channel", "C1", ToolConstants.QUESTION_TRIGGER_NAME, "schedule_1")),
                Map.of(
                    "name", "slack_2", "type", "slack/v1/slack", "parameters",
                    Map.of("channel", "C2", ToolConstants.QUESTION_TRIGGER_NAME, "schedule_2"))));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getSlackInputParameters().get("channel")).isEqualTo("C1");

        verify(clusterElementDefinitionService, times(1))
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void testNothingIsDeliveredWithoutInputs() {
        ApprovalChannel approvalChannel = new ApprovalChannel("slack", 1, "slack", Map.of(), SLACK_CONNECTION);

        boolean asked = AiAgentUtilsAskUserQuestionTool.askOverChannels(
            List.of(), List.of(approvalChannel), Duration.ofHours(24), clusterElementDefinitionService,
            openQuestionServiceProvider, (ActionContextAware) actionContext);

        assertThat(asked).isFalse();

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testChannelOfAnotherTriggerIsNotUsed() throws Exception {
        job.setMetadata(Map.of());
        job.setInputs(Map.of(JobInputConstants.TRIGGER_NAME_INPUT, "telegram_1"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ToolConstants.QUESTION_TRIGGER_NAME, "schedule_1")));

        String result = toolCallback.call(TOOL_INPUT, createStreamingToolContext(new SseTransport()));

        assertThat(result).isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_CHAT_RESULT);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testChannelOfThisTriggerIsUsed() throws Exception {
        job.setMetadata(Map.of());
        job.setInputs(Map.of(JobInputConstants.TRIGGER_NAME_INPUT, "schedule_1"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ToolConstants.QUESTION_TRIGGER_NAME, "schedule_1")));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getSlackInputParameters()).isNotEmpty();
    }

    @Test
    void testUnmarkedChannelIsUsedForEveryTrigger() throws Exception {
        job.setMetadata(Map.of());
        job.setInputs(Map.of(JobInputConstants.TRIGGER_NAME_INPUT, "telegram_1"));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        assertThat(getSlackInputParameters()).isNotEmpty();
    }

    @Test
    void testTriggerNameParameterMatchesTheAgentConstant() {
        assertThat(ToolConstants.QUESTION_CONVERSATION_ID)
            .isEqualTo(AiAgentConstants.QUESTION_CONVERSATION_ID_PARAM);
        assertThat(ToolConstants.QUESTION_TRIGGER_NAME).isEqualTo(AiAgentConstants.QUESTION_TRIGGER_NAME_PARAM);
    }

    private void assertExpiry(Map<String, ?> parameters, Duration expectedExpiry) throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(parameters, createSlackChannelExtensions(Map.of()));

        Instant before = Instant.now();

        toolCallback.call(TOOL_INPUT, createToolContext());

        Suspend suspend = suspendReference.get();

        Instant expiresAt = suspend.expiresAt();

        assertThat(expiresAt).isBetween(before.plus(expectedExpiry), before.plus(expectedExpiry.plusMinutes(1)));

        verify((ActionContextAware) actionContext).getApprovalLinks(expiresAt);

        suspendReference.set(null);
    }

    @Test
    void testListIsStoredWithThePausedRun() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(
            Map.of("respondents", RESPONDENTS), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        Suspend suspend = suspendReference.get();

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();
        assertThat(result).doesNotContain("U1ABC");

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters.get(MetadataConstants.RESPONDENTS)).isEqualTo(RESPONDENTS);
        assertThat(continueParameters.get(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isEqualTo(List.of(10L));
        assertThat(continueParameters.get(MetadataConstants.QUESTION_RESUME)).isEqualTo(true);
        assertThat(String.valueOf(continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS)))
            .doesNotContain("U1ABC", "respondentConnectionIds");
        assertThat(result).doesNotContain("respondentConnectionIds");
    }

    @Test
    void testRestrictedFlagReachesTheChannel() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(
            Map.of("respondents", RESPONDENTS), createSlackChannelExtensions(Map.of()));

        toolCallback.call(TOOL_INPUT, createToolContext());

        Map<String, ?> inputParameters = getSlackInputParameters();

        assertThat(inputParameters.get(ApprovalChannelFunction.RESPONDENTS_RESTRICTED)).isEqualTo(true);
        assertThat(inputParameters.get(ApprovalChannelFunction.RESPONDENT_PLACES))
            .isEqualTo(List.of("SLACK", "BYTECHEF"));
        assertThat(inputParameters.containsKey("respondents")).isFalse();
        assertThat(inputParameters.containsKey("respondentConnectionIds")).isFalse();
    }

    @Test
    void testNoListBehavesAsBefore() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(Map.of()));

        toolCallback.call(TOOL_INPUT, createToolContext());

        Map<String, ?> inputParameters = getSlackInputParameters();

        assertThat(inputParameters.containsKey("respondents")).isFalse();
        assertThat(inputParameters.containsKey(ApprovalChannelFunction.RESPONDENT_PLACES)).isFalse();
        assertThat(inputParameters.containsKey(ApprovalChannelFunction.RESPONDENTS_RESTRICTED)).isFalse();

        Suspend suspend = suspendReference.get();

        assertThat(
            suspend.continueParameters()
                .containsKey(MetadataConstants.RESPONDENTS)).isFalse();
        assertThat(
            suspend.continueParameters()
                .containsKey(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isFalse();
    }

    @Test
    void testEmptyListTellsTheAgentNothingWasDelivered() throws Exception {
        assertNothingIsDeliveredOverTheChannel(List.of(), "Who Can Answer lists nobody, so nobody could answer.");
    }

    @Test
    void testUnreachableListTellsTheAgentNothingWasDelivered() throws Exception {
        assertNothingIsDeliveredOverTheChannel(
            List.of(Map.of("place", "TELEGRAM", "id", "42")),
            "Nobody on the Who Can Answer list can answer through the chosen channels.");
    }

    @Test
    void testMalformedListTellsTheAgentNothingWasDelivered() throws Exception {
        assertNothingIsDeliveredOverTheChannel(
            List.of(Map.of("place", "SLACK")), "Who Can Answer has an entry without a known place or without an ID.");
    }

    @Test
    void testNullListTellsTheAgentNothingWasDelivered() throws Exception {
        assertNothingIsDeliveredOverTheChannel(null, "Who Can Answer lists nobody, so nobody could answer.");
    }

    @Test
    void testStreamedChatAsksNothingWhenAListIsSet() throws Exception {
        when(((ActionContextAware) actionContext).getResumeUrl()).thenReturn(RESUME_URL);

        assertStreamedChatAsksNothing(RESPONDENTS);
        assertStreamedChatAsksNothing(List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")));
        assertStreamedChatAsksNothing(List.of(Map.of("place", "SLACK", "id", "U1ABC")));
        assertStreamedChatAsksNothing(List.of(Map.of("place", "SLACK")));
        assertStreamedChatAsksNothing(List.of());
        assertStreamedChatAsksNothing(null);
    }

    @Test
    void testStreamedChatWithoutAResumeUrlAsksNothingWhenAListIsSet() throws Exception {
        assertStreamedChatAsksNothing(RESPONDENTS);
    }

    @Test
    void testHelpSaysThatAListStopsTheQuestionsInAStreamedChat() {
        ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> clusterElementDefinition =
            AiAgentUtilsAskUserQuestionTool.of(
                clusterElementDefinitionService, jobService, openQuestionServiceProvider);

        List<? extends Property> properties = clusterElementDefinition.getProperties();

        ModifiableArrayProperty sharedProperty = Respondents.property();

        String sharedDescription = sharedProperty.getDescription()
            .orElseThrow();

        assertThat(properties)
            .filteredOn(property -> "respondents".equals(property.getName()))
            .singleElement()
            .extracting(Property::getDescription)
            .isEqualTo(
                Optional.of(
                    sharedDescription + " In a streamed chat the agent asks nothing when this is set, because a " +
                        "chat cannot recognize the person."));
    }

    @Test
    void testALinkThatNobodyOnTheListCanAnswerTellsTheAgentNothingWasDelivered() throws Exception {
        job.setMetadata(Map.of());

        refuseALinkWithoutAByteChefAccount();

        toolCallback = createToolCallback(
            createRespondentsParameters(List.of(Map.of("place", "SLACK", "id", "U1"))),
            createSlackChannelExtensions(Map.of()));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verify(actionContext, never()).suspend(any());

        toolCallback = createToolCallback(
            Map.of("respondents", RESPONDENTS), createSlackChannelExtensions(Map.of()));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
    }

    @Test
    void testOnlyAChannelNobodyOnTheListAnswersThroughDeliveringTellsTheAgentNothingWasDelivered() throws Exception {
        job.setMetadata(Map.of());

        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                    .thenThrow(new IllegalStateException("channel_not_found"));

        Map<String, ?> extensions = createChannelExtensions(
            Map.of("name", "slack_1", "type", "slack/v1/slack", "parameters", Map.of()),
            Map.of("name", "email_1", "type", "email/v1/email", "parameters", Map.of()));

        toolCallback = createToolCallback(
            createRespondentsParameters(List.of(Map.of("place", "SLACK", "id", "U1"))), extensions);

        ToolCallResult toolCallResult = callAndCaptureLog(createToolContext());

        assertThat(toolCallResult.result()).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);
        assertThat(toolCallResult.messages())
            .anyMatch(message -> message.contains("nobody on the Who Can Answer list can answer"));

        verify(actionContext, never()).suspend(any());

        toolCallback = createToolCallback(Map.of("respondents", RESPONDENTS), extensions);

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
    }

    @Test
    void testSlackQuestionIsStored() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", "1710.0001", "1710.0002"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        Suspend suspend = suspendReference.get();

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();

        OpenQuestion openQuestion = getStoredOpenQuestion();

        assertThat(openQuestion.getComponentName()).isEqualTo("slack");
        assertThat(openQuestion.getConnectionId()).isEqualTo(10L);
        assertThat(openQuestion.getConversationId()).isEqualTo("C1");
        assertThat(openQuestion.getThreadId()).isEqualTo("1710.0001");
        assertThat(openQuestion.getMessageId()).isEqualTo("1710.0002");
        assertThat(openQuestion.getPersonId()).isEqualTo("U1ABC");
        assertThat(openQuestion.getResumeId()).isEqualTo(APPROVAL_LINKS.resumeId());
        assertThat(openQuestion.getJobId()).isEqualTo(JOB_ID);
        assertThat(openQuestion.getExpiresAt()).isEqualTo(suspend.expiresAt());
        assertThat(openQuestion.getAnswerMessageId()).isNull();
        assertThat(openQuestion.isClosed()).isFalse();

        InOrder inOrder = inOrder(clusterElementDefinitionService, openQuestionService, actionContext);

        inOrder.verify(clusterElementDefinitionService)
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
        inOrder.verify(openQuestionService)
            .create(any());
        inOrder.verify(actionContext, times(2))
            .suspend(any());
    }

    @Test
    void testQuestionIsStoredBeforeItIsSentAndConfirmedAfterwards() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);
        deliverWithAReceipt(new DeliveryReceipt("C1", "1710.0001", "1710.0002"));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        OpenQuestion openQuestion = getStoredOpenQuestion();

        assertThat(openQuestion.getConversationId()).isEqualTo("C1");
        assertThat(openQuestion.getThreadId()).isEqualTo("1710.0001");
        assertThat(openQuestion.getMessageId()).isNull();
        assertThat(openQuestion.getPersonId()).isEqualTo("U1ABC");
        assertThat(openQuestion.getResumeId()).isEqualTo(APPROVAL_LINKS.resumeId());

        InOrder inOrder = inOrder(clusterElementDefinitionService, openQuestionService, actionContext);

        inOrder.verify(openQuestionService)
            .create(any());
        inOrder.verify(clusterElementDefinitionService)
            .executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any());
        inOrder.verify(openQuestionService)
            .confirmSent(5L, "1710.0002");
        inOrder.verify(actionContext, times(2))
            .suspend(any());

        verify(openQuestionService, never()).delete(anyLong());
    }

    @Test
    void testStoredQuestionIsDeletedWhenItCannotBeAnsweredByTyping() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        verify(openQuestionService).delete(5L);
        verify(openQuestionService, never()).confirmSent(anyLong(), any());
    }

    @Test
    void testStoredQuestionIsDeletedWhenItIsNotDelivered() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("channel_not_found"));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verify(openQuestionService).delete(5L);
    }

    @Test
    void testStoredQuestionIsDeletedWhenItsChannelIsDisabled() throws Exception {
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            "Component 'slack' is disabled by an administrator and cannot be executed.", mock(ErrorType.class));

        job.setMetadata(Map.of());

        storeWithId(5L);

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenThrow(componentDisabledException);

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verify(openQuestionService).create(any());
        verify(openQuestionService).delete(5L);
        verify(openQuestionService, never()).confirmSent(anyLong(), any());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testOnlyTheDeliveredOneOfTwoStoredQuestionsIsConfirmed() throws Exception {
        job.setMetadata(Map.of());

        AtomicLong idCounter = new AtomicLong(5);

        when(openQuestionService.create(any())).thenAnswer(invocation -> {
            OpenQuestion openQuestion = new OpenQuestion();

            openQuestion.setId(idCounter.getAndIncrement());

            return openQuestion;
        });
        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenReturn(new DeliveryReceipt("C1", null, "1710.0002"))
            .thenThrow(new IllegalStateException("channel_not_found"));

        toolCallback = createToolCallback(
            Map.of(),
            createChannelExtensions(
                Map.of("name", "slack_1", "type", "slack/v1/slack", "parameters", CONVERSATION_PARAMETERS),
                Map.of("name", "slack_3", "type", "slack/v1/slack", "parameters", CONVERSATION_PARAMETERS)),
            Map.of("slack_1", SLACK_CONNECTION, "slack_3", SECOND_SLACK_CONNECTION));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        verify(openQuestionService).confirmSent(5L, "1710.0002");
        verify(openQuestionService).delete(6L);
        verify(openQuestionService, never()).delete(5L);
    }

    @Test
    void testQuestionOutsideAThreadIsStoredWithoutAThread() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);
        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        Map<String, Object> parameters = new HashMap<>(CONVERSATION_PARAMETERS);

        parameters.put(ApprovalChannelFunction.QUESTION_THREAD_ID, "");

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(parameters));

        toolCallback.call(TOOL_INPUT, createToolContext());

        OpenQuestion openQuestion = getStoredOpenQuestion();

        assertThat(openQuestion.getThreadId()).isNull();
        assertThat(openQuestion.getMessageId()).isNull();
    }

    @Test
    void testAFailedConfirmationOrDeletionStillAsks() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);

        IllegalStateException exception = new IllegalStateException(APPROVAL_LINKS.resumeId());

        doThrow(exception).when(openQuestionService)
            .confirmSent(anyLong(), any());
        doThrow(exception).when(openQuestionService)
            .delete(anyLong());

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenReturn(new DeliveryReceipt("C1", null, "1710.0002"), (Object) null);

        for (int attempt = 0; attempt < 2; attempt++) {
            toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

            ToolCallResult toolCallResult = callAndCaptureLog(createToolContext());

            assertThat(ToolSuspension.isSuspendedToolResult(toolCallResult.result(), suspendReference.get())).isTrue();
            assertThat(toolCallResult.messages())
                .anyMatch(message -> message.contains("IllegalStateException"))
                .noneMatch(message -> message.contains(APPROVAL_LINKS.resumeId()));
        }

        verify(openQuestionService).confirmSent(5L, "1710.0002");
        verify(openQuestionService).delete(5L);
    }

    @Test
    void testStoredQuestionNamesNoPersonWhenAListDecides() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5L);
        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        toolCallback = createToolCallback(
            Map.of("respondents", RESPONDENTS), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(getStoredOpenQuestion().getPersonId()).isNull();

        verify(openQuestionService).confirmSent(5L, "1710.0002");
    }

    @Test
    void testQuestionThatCouldNotBeStoredBeforehandIsStoredAfterwards() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        when(openQuestionService.create(any()))
            .thenThrow(new IllegalStateException("connection refused"))
            .thenAnswer(invocation -> invocation.getArgument(0));

        toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(CONVERSATION_PARAMETERS));

        toolCallback.call(TOOL_INPUT, createToolContext());

        ArgumentCaptor<OpenQuestion> openQuestionCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService, times(2)).create(openQuestionCaptor.capture());

        assertThat(openQuestionCaptor.getAllValues())
            .extracting(OpenQuestion::getMessageId)
            .containsExactly(null, "1710.0002");
    }

    @Test
    void testEachDeliveredChannelWithAReceiptAndAConnectionIsStored() throws Exception {
        job.setMetadata(Map.of());

        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenReturn(
                new DeliveryReceipt("C1", null, "1710.0001"), new DeliveryReceipt("C2", null, "1710.0002"),
                new DeliveryReceipt("C3", null, "1710.0003"));
        when(openQuestionService.create(any()))
            .thenThrow(new IllegalStateException("connection refused"))
            .thenAnswer(invocation -> invocation.getArgument(0));

        toolCallback = createToolCallback(
            Map.of(),
            createChannelExtensions(
                createSlackChannel("slack_1", "U1ABC"), createSlackChannel("slack_2", "U2ABC"),
                createSlackChannel("slack_3", "U3ABC")),
            Map.of("slack_1", SLACK_CONNECTION, "slack_3", SECOND_SLACK_CONNECTION));

        toolCallback.call(TOOL_INPUT, createToolContext());

        ArgumentCaptor<OpenQuestion> openQuestionCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService, times(2)).create(openQuestionCaptor.capture());

        assertThat(openQuestionCaptor.getAllValues())
            .extracting(
                OpenQuestion::getConversationId, OpenQuestion::getConnectionId, OpenQuestion::getPersonId)
            .containsExactly(tuple("C1", 10L, "U1ABC"), tuple("C3", 11L, "U3ABC"));
    }

    @Test
    void testQuestionWithoutAReceiptIsNotStored() throws Exception {
        job.setMetadata(Map.of());

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        String result = toolCallback.call(TOOL_INPUT, createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        verifyNoInteractions(openQuestionService);
    }

    @Test
    void testQuestionThatNamesNobodyIsNotStored() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        for (Map<String, ?> parameters : List.of(
            Map.<String, Object>of(), Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, " "))) {

            toolCallback = createToolCallback(Map.of(), createSlackChannelExtensions(parameters));

            String result = toolCallback.call(TOOL_INPUT, createToolContext());

            assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
        }

        verifyNoInteractions(openQuestionService);
    }

    @Test
    void testNumericIdsOfAChatAreStoredAsText() throws Exception {
        job.setMetadata(Map.of());

        storeWithId(5);

        toolCallback = createToolCallback(
            Map.of(),
            createSlackChannelExtensions(
                Map.of(
                    ToolConstants.QUESTION_CONVERSATION_ID, -1001234567890L,
                    ApprovalChannelFunction.QUESTION_PERSON_ID, 7)));

        toolCallback.call(TOOL_INPUT, createToolContext());

        OpenQuestion openQuestion = getStoredOpenQuestion();

        assertThat(openQuestion.getConversationId()).isEqualTo("-1001234567890");
        assertThat(openQuestion.getPersonId()).isEqualTo("7");
    }

    @Test
    void testRespondentsReplaceThePerson() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        toolCallback = createToolCallback(
            Map.of("respondents", RESPONDENTS),
            createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U2DEF")));

        toolCallback.call(TOOL_INPUT, createToolContext());

        OpenQuestion openQuestion = getStoredOpenQuestion();

        assertThat(openQuestion.getPersonId()).isNull();
        assertThat(openQuestion.getThreadId()).isNull();
        assertThat(openQuestion.getMessageId()).isEqualTo("1710.0002");
    }

    @Test
    void testAFailedStoreStillAsks() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        when(openQuestionService.create(any()))
            .thenThrow(new IllegalStateException("Failing row contains (" + APPROVAL_LINKS.resumeId() + ")"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        ToolCallResult toolCallResult = callAndCaptureLog(createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(toolCallResult.result(), suspendReference.get())).isTrue();
        assertThat(toolCallResult.messages())
            .singleElement()
            .asString()
            .contains("slack", String.valueOf(JOB_ID), "IllegalStateException")
            .doesNotContain(APPROVAL_LINKS.resumeId());

        verify(openQuestionService).create(any());
    }

    @Test
    void testUndeliveredQuestionIsNotStored() throws Exception {
        job.setMetadata(Map.of());

        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                    .thenThrow(new IllegalStateException("channel_not_found"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verifyNoInteractions(openQuestionService);
    }

    @Test
    void testDeliveredQuestionThatNobodyOnTheListCanAnswerIsNotStored() throws Exception {
        job.setMetadata(Map.of());

        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                    .thenThrow(new IllegalStateException("channel_not_found"));
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("email"), anyInt(), any(), any(), any(), any(), any()))
                    .thenReturn(new DeliveryReceipt("C1", null, "1710.0002"));

        toolCallback = createToolCallback(
            createRespondentsParameters(List.of(Map.of("place", "SLACK", "id", "U1"))),
            createChannelExtensions(
                Map.of("name", "slack_2", "type", "slack/v1/slack", "parameters", Map.of()),
                Map.of("name", "slack_1", "type", "email/v1/email", "parameters", Map.of())));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verifyNoInteractions(openQuestionService);
    }

    @Test
    void testQuestionThatCannotPauseIsNotStored() throws Exception {
        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        job.setMetadata(Map.of(MetadataConstants.SYNC_EXECUTION, true));

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.NO_EVENT_TRANSPORT_RESULT);

        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).getApprovalLinks(any())).thenReturn(null);

        assertThat(toolCallback.call(TOOL_INPUT, createToolContext()))
            .isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);

        verifyNoInteractions(openQuestionService);
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testMissingServiceStillAsks() throws Exception {
        job.setMetadata(Map.of());

        deliverWithAReceipt(new DeliveryReceipt("C1", null, "1710.0002"));

        when(openQuestionServiceProvider.getIfAvailable()).thenReturn(null);

        toolCallback = createToolCallback(
            Map.of(), createSlackChannelExtensions(Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, "U1ABC")));

        ToolCallResult toolCallResult = callAndCaptureLog(createToolContext());

        assertThat(ToolSuspension.isSuspendedToolResult(toolCallResult.result(), suspendReference.get())).isTrue();
        assertThat(toolCallResult.messages()).isEmpty();

        verify(openQuestionServiceProvider).getIfAvailable();
    }

    private void deliverWithAReceipt(DeliveryReceipt deliveryReceipt) {
        when(clusterElementDefinitionService.executeApprovalChannel(any(), anyInt(), any(), any(), any(), any(), any()))
            .thenReturn(deliveryReceipt);
    }

    private void storeWithId(long id) {
        when(openQuestionService.create(any())).thenAnswer(invocation -> {
            OpenQuestion openQuestion = new OpenQuestion();

            openQuestion.setId(id);

            return openQuestion;
        });
    }

    private OpenQuestion getStoredOpenQuestion() {
        ArgumentCaptor<OpenQuestion> openQuestionCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService).create(openQuestionCaptor.capture());

        return openQuestionCaptor.getValue();
    }

    private void assertStreamedChatAsksNothing(@Nullable List<Map<String, String>> respondents) throws Exception {
        toolCallback = createToolCallback(createRespondentsParameters(respondents), Map.of());

        SseTransport sseTransport = new SseTransport();

        ToolCallResult toolCallResult = callAndCaptureLog(createStreamingToolContext(sseTransport));

        assertThat(toolCallResult.result()).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);
        assertThat(toolCallResult.messages())
            .anyMatch(message -> message.contains("a chat cannot recognize the person"));
        assertThat(getBufferedEvents(sseTransport)).isEmpty();

        verify(actionContext, never()).suspend(any());
    }

    private void assertNothingIsDeliveredOverTheChannel(
        @Nullable List<Map<String, String>> respondents, String reason) throws Exception {

        job.setMetadata(Map.of());

        toolCallback = createToolCallback(
            createRespondentsParameters(respondents), createSlackChannelExtensions(Map.of()));

        ToolCallResult toolCallResult = callAndCaptureLog(createToolContext());

        assertThat(toolCallResult.result()).isEqualTo(AiAgentUtilsAskUserQuestionTool.QUESTIONS_NOT_DELIVERED_RESULT);
        assertThat(toolCallResult.messages()).anyMatch(message -> message.contains(reason));

        verifyNoInteractions(clusterElementDefinitionService);
        verify((ActionContextAware) actionContext, never()).getApprovalLinks(any());
        verify(actionContext, never()).suspend(any());
    }

    private ToolCallResult callAndCaptureLog(ToolContext toolContext) {
        Logger logger = (Logger) LoggerFactory.getLogger(AiAgentUtilsAskUserQuestionTool.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            String result = toolCallback.call(TOOL_INPUT, toolContext);

            return new ToolCallResult(
                result, listAppender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .toList());
        } finally {
            logger.detachAppender(listAppender);
        }
    }

    private void refuseALinkWithoutAByteChefAccount() {
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    Map<String, ?> channelInputParameters = invocation.getArgument(3);

                    List<?> places = (List<?>) channelInputParameters.get(ApprovalChannelFunction.RESPONDENT_PLACES);

                    if (places != null && !places.contains("BYTECHEF")) {
                        throw new IllegalStateException(LINK_ONLY_MESSAGE);
                    }

                    return null;
                });
    }

    private static Map<String, Object> createRespondentsParameters(@Nullable List<Map<String, String>> respondents) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("respondents", respondents);

        return parameters;
    }

    private ToolCallback createToolCallback(Map<String, ?> parameters, Map<String, ?> extensions) throws Exception {
        return createToolCallback(parameters, extensions, Map.of("slack_1", SLACK_CONNECTION));
    }

    private ToolCallback createToolCallback(
        Map<String, ?> parameters, Map<String, ?> extensions, Map<String, ComponentConnection> componentConnections)
        throws Exception {

        ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> clusterElementDefinition =
            AiAgentUtilsAskUserQuestionTool.of(
                clusterElementDefinitionService, jobService, openQuestionServiceProvider);

        MultipleConnectionsToolCallbackProviderFunction toolCallbackProviderFunction =
            clusterElementDefinition.getElement();

        ToolCallbackProvider toolCallbackProvider = toolCallbackProviderFunction.apply(
            ParametersFactory.create(parameters), ParametersFactory.create(Map.of()),
            ParametersFactory.create(extensions), componentConnections, actionContext);

        return toolCallbackProvider.getToolCallbacks()[0];
    }

    private static Map<String, ?> createSlackChannelExtensions(Map<String, ?> parameters) {
        return Map.of(
            "clusterElements",
            Map.of(
                "approvalChannels",
                List.of(Map.of("name", "slack_1", "type", "slack/v1/slack", "parameters", parameters))));
    }

    private static Map<String, ?> createSlackChannel(String name, String personId) {
        return Map.of(
            "name", name, "type", "slack/v1/slack", "parameters",
            Map.of(ApprovalChannelFunction.QUESTION_PERSON_ID, personId));
    }

    @SafeVarargs
    private static Map<String, ?> createChannelExtensions(Map<String, ?>... channels) {
        return Map.of("clusterElements", Map.of("approvalChannels", List.of(channels)));
    }

    private static Map<String, ?> createChatChannelExtensions() {
        return Map.of(
            "clusterElements",
            Map.of(
                "approvalChannels",
                List.of(Map.of("name", "chat_1", "type", "chat/v1/chat", "parameters", Map.of()))));
    }

    private ToolContext createToolContext() {
        return new ToolContext(new AiAgentToolContext(actionContext).toMap());
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> getSlackInputParameters() {
        ArgumentCaptor<Map<String, ?>> inputParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), eq(1), eq("slack"), inputParametersCaptor.capture(), eq(APPROVAL_LINKS.formUrl()),
            eq(SLACK_CONNECTION), eq((ActionContextAware) actionContext));

        return inputParametersCaptor.getValue();
    }

    private static ActionContextAware createChatActionContext() {
        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        when(actionContextAware.getJobId()).thenReturn(JOB_ID);

        return actionContextAware;
    }

    private void assertPausedForTheQuestion(String result) {
        Suspend suspend = suspendReference.get();

        assertNotNull(suspend);
        assertTrue(ToolSuspension.isSuspendedToolResult(result, suspend));

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertEquals(
            Set.of(MetadataConstants.TEST_RUN_INTERACTION, ToolSuspension.SUSPENDED_TOOL_RESULT),
            continueParameters.keySet());
        assertEquals(
            Map.of("type", ASK_USER_QUESTION, "questions", EXPECTED_QUESTIONS),
            continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION));

        verify((ActionContextAware) actionContext, never()).getResumeUrl();
    }

    private void stubEditorRun(boolean pausableTestRun) {
        job.setMetadata(Map.of());

        when(((ActionContextAware) actionContext).isEditorEnvironment()).thenReturn(true);
        when(((ActionContextAware) actionContext).isPausableTestRun()).thenReturn(pausableTestRun);
    }

    private ToolContext createStreamingToolContext(SseTransport sseTransport) {
        return new ToolContext(new AiAgentToolContext(actionContext, sseTransport).toMap());
    }

    private static SseTransport attach(SseTransport sseTransport, SseEmitter sseEmitter) {
        sseTransport.attach(sseEmitter, exception -> {
            throw new IllegalStateException(exception);
        });

        return sseTransport;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, @Nullable Object>> getBufferedEvents(SseTransport sseTransport) {
        List<Map<String, @Nullable Object>> events = new ArrayList<>();
        SseEmitter recordingSseEmitter = mock(SseEmitter.class);

        doAnswer(invocation -> events.add(invocation.getArgument(0))).when(recordingSseEmitter)
            .send(any());

        attach(sseTransport, recordingSseEmitter);

        return events;
    }

    private static @Nullable Map<String, @Nullable Object> getFirstBufferedEvent(SseTransport sseTransport) {
        List<Map<String, @Nullable Object>> events = getBufferedEvents(sseTransport);

        return events.isEmpty() ? null : events.getFirst();
    }

    private static ToolDefinition createToolDefinition() {
        return ToolDefinition.builder()
            .name("askUserQuestionTool")
            .description("ask")
            .inputSchema("{}")
            .build();
    }

    private record ToolCallResult(String result, List<String> messages) {
    }
}
