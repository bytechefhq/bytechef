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

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.ai.constant.AiAgentSseEventType.ASK_USER_QUESTION;
import static com.bytechef.platform.ai.constant.AiAgentSseEventType.EVENT_TYPE;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.AiAgentToolContext.SseTransport;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.agent.tools.AskUserQuestionTool;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * Provides a tool that enables the AI agent to ask the user clarifying questions during execution. When invoked, the
 * tool sends an {@code ask_user_question} SSE event to the chat client.
 *
 * <p>
 * When the action context has a resume URL, the event carries it and the tool suspends the agent's workflow task. The
 * tool call then returns the suspended tool result (see {@link ToolSuspension}), which halts the agent's tool-calling
 * loop; when the client POSTs the user's answers to the resume URL, the agent re-enters the loop with those answers as
 * the tool call's result. The suspend allows a streaming resume, so the client can stream the agent's continued answer
 * from that request.
 *
 * <p>
 * Without a resume URL (for example, the AI agent testing panel, which runs the action without a job) or in a workflow
 * editor test run (whose in-memory job cannot be resumed through the resume URL), the questions are still shown, but
 * nothing can carry the answers back to this tool call, so the model is told to end its turn and read the answers from
 * the user's next message. In a run that was not started from a chat (for example, by a schedule) nobody sees the
 * questions, so the tool neither shows them nor suspends, and tells the model to decide itself or to finish without the
 * action. When the questions cannot be delivered, or no SSE transport is present in the {@link ToolContext} (for
 * example, the non-streaming chat action), the tool does not suspend and tells the model to proceed without asking.
 *
 * @author Ivica Cardic
 */
public class AiAgentUtilsAskUserQuestionTool {

    private static final Logger log = LoggerFactory.getLogger(AiAgentUtilsAskUserQuestionTool.class);

    static final String NO_CHAT_RESULT =
        "The questions cannot be shown: this run was not started from a chat, so nobody can answer them here. Do not " +
            "call this tool again. If you are replying to a person, such as in a messaging app, ask in your reply " +
            "and end your turn. Otherwise decide yourself and state the assumptions you made; when an action needs " +
            "an answer you do not have, finish without that action and say what was missing.";

    static final String NO_EVENT_TRANSPORT_RESULT =
        "The user cannot be asked questions in this context. Do not call " +
            "this tool again; proceed using your best judgment and state the assumptions you made in your response.";

    static final String NO_RESUME_URL_RESULT =
        "The questions were shown to the user, but their answers cannot be returned to this tool call. Do not " +
            "assume any answers; end your response now, and the user will answer in their next message.";

    static final String QUESTIONS_NOT_DELIVERED_RESULT =
        "The questions could not be delivered to the user. Do not call this tool again; proceed using your best " +
            "judgment and state the assumptions you made in your response.";

    static final Duration SUSPEND_TIMEOUT = Duration.ofDays(30);

    private static final String QUESTIONS = "questions";
    private static final ThreadLocal<ToolInvocation> TOOL_INVOCATION_HOLDER = new ThreadLocal<>();

    private AiAgentUtilsAskUserQuestionTool() {
    }

    public static ClusterElementDefinition<ToolCallbackProviderFunction> of(JobService jobService) {
        return ComponentDsl.<ToolCallbackProviderFunction>clusterElement("askUserQuestionTool")
            .title("Ask User Question Tool")
            .description(
                "Ask the user clarifying questions to gather preferences, clarify instructions, or get decisions. " +
                    "Requires the Chat Stream action and a run started from a chat; with the non-streaming Chat " +
                    "action, or in a run started by another trigger, the agent proceeds without asking.")
            .type(TOOLS)
            .object(
                () -> (inputParameters, connectionParameters, context) -> createToolCallbackProvider(jobService));
    }

    private static ToolCallbackProvider createToolCallbackProvider(JobService jobService) {
        AskUserQuestionTool askUserQuestionTool = AskUserQuestionTool.builder()
            .questionHandler(AiAgentUtilsAskUserQuestionTool::askQuestions)
            .answersValidation(false)
            .build();

        List<ToolCallback> toolCallbacks = Arrays.stream(ToolCallbacks.from(askUserQuestionTool))
            .<ToolCallback>map(toolCallback -> new ToolContextAwareToolCallback(toolCallback, jobService))
            .toList();

        return ToolCallbackProvider.from(toolCallbacks);
    }

    private static Map<String, String> askQuestions(List<AskUserQuestionTool.Question> questions) {
        ToolInvocation toolInvocation = TOOL_INVOCATION_HOLDER.get();

        if (toolInvocation == null) {
            throw new IllegalStateException("ToolContext not available");
        }

        AiAgentToolContext aiAgentToolContext = AiAgentToolContext.fetch(toolInvocation.toolContext);

        if (aiAgentToolContext == null ||
            !(aiAgentToolContext.actionContext() instanceof ActionContextAware actionContextAware)) {

            throw new IllegalStateException("ActionContext not available in ToolContext");
        }

        String resumeUrl = actionContextAware.isEditorEnvironment() ? null : actionContextAware.getResumeUrl();

        SseTransport sseTransport = aiAgentToolContext.sseTransport();

        if (sseTransport == null) {
            throw new IllegalStateException("SseTransport not available in ToolContext");
        }

        if (!sendQuestionEvent(sseTransport, questions, resumeUrl)) {
            toolInvocation.result = QUESTIONS_NOT_DELIVERED_RESULT;

            return Map.of();
        }

        if (resumeUrl == null) {
            toolInvocation.result = NO_RESUME_URL_RESULT;

            return Map.of();
        }

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(QUESTIONS, questions);
        continueParameters.put(MetadataConstants.STREAMING_RESUME, true);

        Instant expiresAt = Instant.now()
            .plus(SUSPEND_TIMEOUT);

        actionContextAware.suspend(new Suspend(continueParameters, expiresAt));

        return Map.of();
    }

    private static boolean isStartedOutsideChat(ActionContextAware actionContextAware, JobService jobService) {
        Long jobId = actionContextAware.getJobId();

        if (jobId == null || actionContextAware.isEditorEnvironment()) {
            return false;
        }

        Job job = jobService.getJob(jobId);

        return !MapUtils.getBoolean(job.getMetadata(), MetadataConstants.STREAMED_EXECUTION, false);
    }

    private static boolean hasEventTransport(ToolContext toolContext) {
        AiAgentToolContext aiAgentToolContext = AiAgentToolContext.fetch(toolContext);

        return aiAgentToolContext != null && aiAgentToolContext.sseTransport() != null;
    }

    private static @Nullable ActionContextAware getActionContextAware(ToolContext toolContext) {
        AiAgentToolContext aiAgentToolContext = AiAgentToolContext.fetch(toolContext);

        if (aiAgentToolContext != null &&
            aiAgentToolContext.actionContext() instanceof ActionContextAware actionContextAware) {

            return actionContextAware;
        }

        return null;
    }

    private static boolean sendQuestionEvent(
        SseTransport sseTransport, List<AskUserQuestionTool.Question> questions, @Nullable String resumeUrl) {

        Map<String, @Nullable Object> eventData = new LinkedHashMap<>();

        eventData.put(EVENT_TYPE, ASK_USER_QUESTION);

        if (resumeUrl != null) {
            eventData.put("resumeUrl", resumeUrl);
        }

        List<Map<String, Object>> questionList = questions.stream()
            .map(question -> {
                Map<String, Object> questionMap = new LinkedHashMap<>();

                questionMap.put("header", question.header());
                questionMap.put("multiSelect", question.multiSelect());

                List<Map<String, String>> optionList = question.options()
                    .stream()
                    .map(option -> Map.of("description", option.description(), "label", option.label()))
                    .toList();

                questionMap.put("options", optionList);
                questionMap.put("question", question.question());

                return questionMap;
            })
            .toList();

        eventData.put(QUESTIONS, questionList);

        try {
            sseTransport.send(eventData);

            return true;
        } catch (Exception exception) {
            log.error("Failed to send the ask_user_question event", exception);

            return false;
        }
    }

    private static final class ToolInvocation {

        private final ToolContext toolContext;
        private @Nullable String result;

        private ToolInvocation(ToolContext toolContext) {
            this.toolContext = toolContext;
        }
    }

    static class ToolContextAwareToolCallback implements ToolCallback {

        private final ToolCallback delegate;
        private final JobService jobService;

        ToolContextAwareToolCallback(ToolCallback delegate, JobService jobService) {
            this.delegate = delegate;
            this.jobService = jobService;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public String call(String toolInput) {
            return NO_EVENT_TRANSPORT_RESULT;
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            if (toolContext == null || !hasEventTransport(toolContext)) {
                return NO_EVENT_TRANSPORT_RESULT;
            }

            ActionContextAware actionContextAware = getActionContextAware(toolContext);
            Suspend suspendBefore = actionContextAware == null ? null : actionContextAware.getSuspend();

            if (ToolSuspension.isSubflowBatch(suspendBefore)) {
                return ToolSuspension.deferredToolResult();
            }

            if (actionContextAware != null && isStartedOutsideChat(actionContextAware, jobService)) {
                return NO_CHAT_RESULT;
            }

            ToolInvocation toolInvocation = new ToolInvocation(toolContext);

            TOOL_INVOCATION_HOLDER.set(toolInvocation);

            try {
                String result = delegate.call(toolInput, toolContext);

                if (actionContextAware != null && actionContextAware.getSuspend() != suspendBefore) {
                    return ToolSuspension.suspendedToolResult(actionContextAware);
                }

                if (toolInvocation.result != null) {
                    return toolInvocation.result;
                }

                return result;
            } catch (RuntimeException exception) {
                log.warn("Failed to ask the user questions", exception);

                throw exception;
            } finally {
                TOOL_INVOCATION_HOLDER.remove();
            }
        }
    }
}
