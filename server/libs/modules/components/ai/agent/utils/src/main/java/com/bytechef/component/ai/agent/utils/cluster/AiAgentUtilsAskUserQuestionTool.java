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

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_THREAD_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;
import static com.bytechef.platform.ai.constant.AiAgentSseEventType.ASK_USER_QUESTION;
import static com.bytechef.platform.ai.constant.AiAgentSseEventType.EVENT_TYPE;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.AiAgentToolContext.SseTransport;
import com.bytechef.platform.ai.tool.QuestionSuspension;
import com.bytechef.platform.ai.tool.TestRunInteractions;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.constant.ToolConstants;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveredChannel;
import com.bytechef.platform.component.approval.ApprovalChannelDeliveryUtils.DeliveryResult;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.agent.tools.AskUserQuestionTool;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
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

    private static final String ANSWER_EXPIRES_IN = "answerExpiresIn";
    private static final String ANSWER_EXPIRES_IN_UNIT = "answerExpiresInUnit";
    private static final String DAYS = "DAYS";
    private static final int DEFAULT_ANSWER_EXPIRES_IN = 24;
    private static final String HOURS = "HOURS";
    private static final Duration MAX_ANSWER_EXPIRY = Duration.ofDays(365);
    private static final String QUESTIONS = "questions";
    private static final ThreadLocal<ToolInvocation> TOOL_INVOCATION_HOLDER = new ThreadLocal<>();

    private AiAgentUtilsAskUserQuestionTool() {
    }

    public static ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> of(
        ClusterElementDefinitionService clusterElementDefinitionService, JobService jobService,
        ObjectProvider<OpenQuestionService> openQuestionServiceProvider) {

        return ComponentDsl.<MultipleConnectionsToolCallbackProviderFunction>clusterElement("askUserQuestionTool")
            .title("Ask User Question Tool")
            .description(
                "Ask a person clarifying questions. In a streamed chat they appear in the chat. In any other run " +
                    "they go to the channels added under this tool, and the run waits for an answer. Without " +
                    "channels, the agent proceeds without asking.")
            .type(TOOLS)
            .properties(
                integer(ANSWER_EXPIRES_IN)
                    .label("Answer Expires In")
                    .description(
                        "How long a run waits for an answer to questions sent to the channels. When it passes, the " +
                            "agent continues without an answer.")
                    .minValue(1)
                    .defaultValue(DEFAULT_ANSWER_EXPIRES_IN)
                    .required(false),
                string(ANSWER_EXPIRES_IN_UNIT)
                    .label("Answer Expires In Unit")
                    .options(
                        option("Hours", HOURS),
                        option("Days", DAYS))
                    .defaultValue(HOURS)
                    .required(false),
                respondentsProperty())
            .object(
                () -> (
                    inputParameters, connectionParameters, extensions, componentConnections,
                    context) -> createToolCallbackProvider(
                        getApprovalChannels(extensions, componentConnections), getAnswerExpiry(inputParameters),
                        inputParameters, clusterElementDefinitionService, jobService,
                        openQuestionServiceProvider));
    }

    private static ModifiableArrayProperty respondentsProperty() {
        ModifiableArrayProperty respondentsProperty = Respondents.property();

        String description = respondentsProperty.getDescription()
            .orElseThrow();

        return respondentsProperty.description(
            description + " In a streamed chat the agent asks nothing when this is set, because a chat cannot " +
                "recognize the person.");
    }

    private static ToolCallbackProvider createToolCallbackProvider(
        List<ApprovalChannel> approvalChannels, Duration answerExpiry, Parameters inputParameters,
        ClusterElementDefinitionService clusterElementDefinitionService, JobService jobService,
        ObjectProvider<OpenQuestionService> openQuestionServiceProvider) {

        AskUserQuestionTool askUserQuestionTool = AskUserQuestionTool.builder()
            .questionHandler(
                questions -> askQuestions(
                    questions, answerExpiry, inputParameters, clusterElementDefinitionService,
                    openQuestionServiceProvider))
            .answersValidation(false)
            .build();

        List<ToolCallback> toolCallbacks = Arrays.stream(ToolCallbacks.from(askUserQuestionTool))
            .<ToolCallback>map(
                toolCallback -> new ToolContextAwareToolCallback(toolCallback, jobService, approvalChannels))
            .toList();

        return ToolCallbackProvider.from(toolCallbacks);
    }

    private static List<ApprovalChannel> getApprovalChannels(
        Parameters extensions, Map<String, ComponentConnection> componentConnections) {

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        return clusterElementMap.getClusterElements(APPROVAL_CHANNELS)
            .stream()
            .map(clusterElement -> new ApprovalChannel(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName(), clusterElement.getParameters(),
                componentConnections.get(clusterElement.getWorkflowNodeName())))
            .toList();
    }

    private static Duration getAnswerExpiry(Parameters inputParameters) {
        Object answerExpiresIn = inputParameters.get(ANSWER_EXPIRES_IN);

        BigDecimal amount = answerExpiresIn == null
            ? BigDecimal.valueOf(DEFAULT_ANSWER_EXPIRES_IN) : toNumber(answerExpiresIn.toString());

        if (amount.compareTo(BigDecimal.ONE) < 0) {
            return Duration.ofHours(DEFAULT_ANSWER_EXPIRES_IN);
        }

        boolean days = DAYS.equals(inputParameters.get(ANSWER_EXPIRES_IN_UNIT));

        BigDecimal maxAmount = BigDecimal.valueOf(days ? MAX_ANSWER_EXPIRY.toDays() : MAX_ANSWER_EXPIRY.toHours());

        BigDecimal limitedAmount = amount.min(maxAmount);

        return days ? Duration.ofDays(limitedAmount.longValue()) : Duration.ofHours(limitedAmount.longValue());
    }

    private static BigDecimal toNumber(String text) {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException numberFormatException) {
            return BigDecimal.ZERO;
        }
    }

    private static Map<String, String> askQuestions(
        List<AskUserQuestionTool.Question> questions, Duration answerExpiry, Parameters inputParameters,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ObjectProvider<OpenQuestionService> openQuestionServiceProvider) {

        ToolInvocation toolInvocation = TOOL_INVOCATION_HOLDER.get();

        if (toolInvocation == null) {
            throw new IllegalStateException("ToolContext not available");
        }

        AiAgentToolContext aiAgentToolContext = AiAgentToolContext.fetch(toolInvocation.toolContext);

        if (aiAgentToolContext == null ||
            !(aiAgentToolContext.actionContext() instanceof ActionContextAware actionContextAware)) {

            throw new IllegalStateException("ActionContext not available in ToolContext");
        }

        if (actionContextAware.isPausableTestRun()) {
            suspendTestRun(actionContextAware, questions);

            return Map.of();
        }

        if (!toolInvocation.approvalChannels.isEmpty()) {
            if (!askOverChannels(
                questions, toolInvocation.approvalChannels, answerExpiry, () -> Respondents.read(inputParameters),
                clusterElementDefinitionService, openQuestionServiceProvider, actionContextAware)) {

                toolInvocation.result = QUESTIONS_NOT_DELIVERED_RESULT;
            }

            return Map.of();
        }

        String resumeUrl = actionContextAware.isEditorEnvironment() ? null : actionContextAware.getResumeUrl();

        SseTransport sseTransport = aiAgentToolContext.sseTransport();

        if (sseTransport == null) {
            throw new IllegalStateException("SseTransport not available in ToolContext");
        }

        if (inputParameters.containsKey(Respondents.RESPONDENTS)) {
            log.warn(
                "The questions were not sent: Who Can Answer is set, and a chat cannot recognize the person who " +
                    "answers. Remove the list, or ask through a channel in a run that does not come from a chat");

            toolInvocation.result = QUESTIONS_NOT_DELIVERED_RESULT;

            return Map.of();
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

    static boolean askOverChannels(
        List<AskUserQuestionTool.Question> questions, List<ApprovalChannel> approvalChannels, Duration answerExpiry,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ObjectProvider<OpenQuestionService> openQuestionServiceProvider, ActionContextAware actionContextAware) {

        return askOverChannels(
            questions, approvalChannels, answerExpiry, Optional::empty, clusterElementDefinitionService,
            openQuestionServiceProvider, actionContextAware);
    }

    private static boolean askOverChannels(
        List<AskUserQuestionTool.Question> questions, List<ApprovalChannel> approvalChannels, Duration answerExpiry,
        Supplier<Optional<List<Respondent>>> respondentsSupplier,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ObjectProvider<OpenQuestionService> openQuestionServiceProvider, ActionContextAware actionContextAware) {

        QuestionSuspension questionSuspension = toQuestionSuspension(questions);

        List<Map<String, Object>> inputs = questionSuspension.toInputs();

        if (inputs.isEmpty()) {
            log.warn("The questions were not sent because they contain nothing to answer");

            return false;
        }

        Optional<List<Respondent>> respondents;

        try {
            respondents = getReachableRespondents(respondentsSupplier, approvalChannels);
        } catch (IllegalArgumentException exception) {
            log.warn("The questions were not sent: {}", exception.getMessage());

            return false;
        }

        Instant expiresAt = Instant.now()
            .plus(answerExpiry);

        ApprovalLinks approvalLinks = actionContextAware.getApprovalLinks(expiresAt);

        if (approvalLinks == null) {
            log.warn("The questions were not sent because no resume link is available; check the server's public URL");

            return false;
        }

        Map<String, Object> requestParameters = ApprovalChannelDeliveryUtils.toRequestParameters(
            questionSuspension.formTitle(), questionSuspension.formDescription(), expiresAt, approvalLinks);

        requestParameters.put(INPUTS, inputs);
        requestParameters.put(REQUEST_KIND, REQUEST_KIND_QUESTION);
        requestParameters.putAll(Respondents.toRequestParameters(respondents.orElse(null)));

        OpenQuestionService openQuestionService = openQuestionServiceProvider.getIfAvailable();

        Map<ApprovalChannel, OpenQuestion> sendingOpenQuestions = storeSendingOpenQuestions(
            approvalChannels, respondents.isPresent(), approvalLinks.resumeId(), expiresAt, openQuestionService,
            actionContextAware);

        DeliveryResult deliveryResult = ApprovalChannelDeliveryUtils.deliverAll(
            approvalChannels, requestParameters, approvalLinks.formUrl(), 0, clusterElementDefinitionService,
            actionContextAware);

        if (!Respondents.canAnswerAfterDelivery(
            respondents.orElse(null), deliveryResult.deliveredComponentNames())) {

            if (deliveryResult.deliveredCount() > 0) {
                log.warn(Respondents.NOBODY_REACHED_TEXT);
            }

            deleteOpenQuestions(sendingOpenQuestions.values(), openQuestionService);

            return false;
        }

        Map<String, Object> continueParameters = new HashMap<>(questionSuspension.toContinueParameters());

        respondents.ifPresent(
            respondentList -> continueParameters.putAll(
                Respondents.toContinueParameters(
                    respondentList, approvalChannels.stream()
                        .map(ApprovalChannel::componentConnection)
                        .toList())));

        storeOpenQuestions(
            deliveryResult.deliveredChannels(), sendingOpenQuestions, respondents.isPresent(),
            approvalLinks.resumeId(), expiresAt, openQuestionService, actionContextAware);

        actionContextAware.suspend(new Suspend(continueParameters, expiresAt));

        return true;
    }

    private static void deleteOpenQuestions(
        Collection<OpenQuestion> openQuestions, @Nullable OpenQuestionService openQuestionService) {

        if (openQuestionService == null) {
            return;
        }

        for (OpenQuestion openQuestion : openQuestions) {
            try {
                openQuestionService.delete(openQuestion.getId());
            } catch (RuntimeException exception) {
                Class<?> exceptionClass = exception.getClass();

                log.warn(
                    "Could not delete the unsent question {} for {} in job {}: {}", openQuestion.getId(),
                    openQuestion.getComponentName(), openQuestion.getJobId(), exceptionClass.getName());
            }
        }
    }

    private static Map<ApprovalChannel, OpenQuestion> storeSendingOpenQuestions(
        List<ApprovalChannel> approvalChannels, boolean restricted, String resumeId, Instant expiresAt,
        @Nullable OpenQuestionService openQuestionService, ActionContextAware actionContextAware) {

        Map<ApprovalChannel, OpenQuestion> sendingOpenQuestions = new IdentityHashMap<>();
        Long jobId = actionContextAware.getJobId();

        if (jobId == null || openQuestionService == null) {
            return sendingOpenQuestions;
        }

        for (ApprovalChannel approvalChannel : approvalChannels) {
            Map<String, ?> parameters = approvalChannel.parameters();

            String conversationId = StringUtils.trimToNull(
                MapUtils.getString(parameters, ToolConstants.QUESTION_CONVERSATION_ID));

            if (conversationId == null) {
                continue;
            }

            String threadId = StringUtils.trimToNull(MapUtils.getString(parameters, QUESTION_THREAD_ID));

            try {
                OpenQuestion openQuestion = toOpenQuestion(
                    approvalChannel, conversationId, threadId, null, restricted, resumeId, jobId, expiresAt);

                if (openQuestion != null) {
                    sendingOpenQuestions.put(approvalChannel, openQuestionService.create(openQuestion));
                }
            } catch (RuntimeException exception) {
                Class<?> exceptionClass = exception.getClass();

                log.warn(
                    "The question for {} in job {} was not stored before it was sent, so a very quick reply can start "
                        +
                        "a run: {}",
                    approvalChannel.componentName(), jobId, exceptionClass.getName());
            }
        }

        return sendingOpenQuestions;
    }

    private static void storeOpenQuestions(
        List<DeliveredChannel> deliveredChannels, Map<ApprovalChannel, OpenQuestion> sendingOpenQuestions,
        boolean restricted, String resumeId, Instant expiresAt, @Nullable OpenQuestionService openQuestionService,
        ActionContextAware actionContextAware) {

        Long jobId = actionContextAware.getJobId();

        if (jobId == null || openQuestionService == null) {
            return;
        }

        for (DeliveredChannel deliveredChannel : deliveredChannels) {
            ApprovalChannel approvalChannel = deliveredChannel.approvalChannel();
            DeliveryReceipt deliveryReceipt = deliveredChannel.deliveryReceipt();

            if (deliveryReceipt == null) {
                if (sendingOpenQuestions.containsKey(approvalChannel)) {
                    log.info(
                        "The question for {} in job {} was sent without a receipt, so it cannot be answered by typing",
                        approvalChannel.componentName(), jobId);
                }

                continue;
            }

            OpenQuestion sendingOpenQuestion = sendingOpenQuestions.remove(approvalChannel);

            try {
                if (sendingOpenQuestion != null) {
                    openQuestionService.confirmSent(sendingOpenQuestion.getId(), deliveryReceipt.messageId());

                    continue;
                }

                OpenQuestion openQuestion = toOpenQuestion(
                    approvalChannel, deliveryReceipt.conversationId(), deliveryReceipt.threadId(),
                    deliveryReceipt.messageId(), restricted, resumeId, jobId, expiresAt);

                if (openQuestion != null) {
                    openQuestionService.create(openQuestion);
                }
            } catch (RuntimeException exception) {
                Class<?> exceptionClass = exception.getClass();

                log.warn(
                    "The question sent through {} in job {} was not stored, so it cannot be answered with a typed " +
                        "reply: {}",
                    approvalChannel.componentName(), jobId, exceptionClass.getName());
            }
        }

        deleteOpenQuestions(sendingOpenQuestions.values(), openQuestionService);
    }

    private static @Nullable OpenQuestion toOpenQuestion(
        ApprovalChannel approvalChannel, String conversationId, @Nullable String threadId, @Nullable String messageId,
        boolean restricted, String resumeId, long jobId, Instant expiresAt) {

        ComponentConnection componentConnection = approvalChannel.componentConnection();

        if (componentConnection == null) {
            return null;
        }

        String personId = restricted
            ? null : StringUtils.trimToNull(MapUtils.getString(approvalChannel.parameters(), QUESTION_PERSON_ID));

        if (personId == null && !restricted) {
            return null;
        }

        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName(approvalChannel.componentName());
        openQuestion.setConnectionId(componentConnection.connectionId());
        openQuestion.setConversationId(conversationId);
        openQuestion.setExpiresAt(expiresAt);
        openQuestion.setJobId(jobId);
        openQuestion.setMessageId(messageId);
        openQuestion.setPersonId(personId);
        openQuestion.setResumeId(resumeId);
        openQuestion.setThreadId(threadId);

        return openQuestion;
    }

    private static Optional<List<Respondent>> getReachableRespondents(
        Supplier<Optional<List<Respondent>>> respondentsSupplier, List<ApprovalChannel> approvalChannels) {

        Optional<List<Respondent>> respondents = respondentsSupplier.get();

        respondents.ifPresent(
            respondentList -> Respondents.checkBeforeAsking(
                respondentList, approvalChannels.stream()
                    .map(ApprovalChannel::componentName)
                    .toList()));

        return respondents;
    }

    private static QuestionSuspension toQuestionSuspension(List<AskUserQuestionTool.Question> questions) {
        return new QuestionSuspension(
            questions.stream()
                .map(question -> new QuestionSuspension.Question(
                    question.question(),
                    question.options()
                        .stream()
                        .map(option -> new QuestionSuspension.Option(option.label(), option.description()))
                        .toList(),
                    Boolean.TRUE.equals(question.multiSelect())))
                .toList());
    }

    private static void suspendTestRun(
        ActionContextAware actionContextAware, List<AskUserQuestionTool.Question> questions) {

        Map<String, Object> continueParameters = Map.of(
            MetadataConstants.TEST_RUN_INTERACTION, TestRunInteractions.question(toQuestionList(questions)));

        Instant expiresAt = Instant.now()
            .plus(SUSPEND_TIMEOUT);

        actionContextAware.suspend(new Suspend(continueParameters, expiresAt));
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

        eventData.put(QUESTIONS, toQuestionList(questions));

        try {
            sseTransport.send(eventData);

            return true;
        } catch (Exception exception) {
            log.error("Failed to send the ask_user_question event", exception);

            return false;
        }
    }

    private static List<Map<String, Object>> toQuestionList(List<AskUserQuestionTool.Question> questions) {
        return questions.stream()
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
    }

    private static final class ToolInvocation {

        private final List<ApprovalChannel> approvalChannels;
        private final ToolContext toolContext;
        private @Nullable String result;

        private ToolInvocation(ToolContext toolContext, List<ApprovalChannel> approvalChannels) {
            this.approvalChannels = approvalChannels;
            this.toolContext = toolContext;
        }
    }

    static class ToolContextAwareToolCallback implements ToolCallback {

        private final List<ApprovalChannel> approvalChannels;
        private final ToolCallback delegate;
        private final JobService jobService;

        ToolContextAwareToolCallback(ToolCallback delegate, JobService jobService) {
            this(delegate, jobService, List.of());
        }

        ToolContextAwareToolCallback(
            ToolCallback delegate, JobService jobService, List<ApprovalChannel> approvalChannels) {

            this.approvalChannels = List.copyOf(approvalChannels);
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
            if (toolContext == null) {
                return NO_EVENT_TRANSPORT_RESULT;
            }

            ActionContextAware actionContextAware = getActionContextAware(toolContext);

            List<ApprovalChannel> runApprovalChannels = getRunApprovalChannels(actionContextAware);

            boolean pausableTestRun = actionContextAware != null && actionContextAware.isPausableTestRun();

            if (!pausableTestRun && runApprovalChannels.isEmpty() && !hasEventTransport(toolContext)) {
                return NO_EVENT_TRANSPORT_RESULT;
            }

            Suspend suspendBefore = actionContextAware == null ? null : actionContextAware.getSuspend();

            if (ToolSuspension.isSubflowBatch(suspendBefore)) {
                return ToolSuspension.deferredToolResult();
            }

            if (runApprovalChannels.isEmpty() && actionContextAware != null &&
                isStartedOutsideChat(actionContextAware, jobService)) {

                return NO_CHAT_RESULT;
            }

            if (actionContextAware != null && ToolSuspension.mustDefer(actionContextAware)) {
                return ToolSuspension.deferredToolResult();
            }

            ToolInvocation toolInvocation = new ToolInvocation(toolContext, runApprovalChannels);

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

        private List<ApprovalChannel> getRunApprovalChannels(@Nullable ActionContextAware actionContextAware) {
            if (approvalChannels.isEmpty() || actionContextAware == null || actionContextAware.isEditorEnvironment()) {
                return List.of();
            }

            Long jobId = actionContextAware.getJobId();

            if (jobId == null) {
                return List.of();
            }

            Job job = jobService.getJob(jobId);

            Map<String, ?> metadata = job.getMetadata();

            if (MapUtils.getBoolean(metadata, MetadataConstants.STREAMED_EXECUTION, false) ||
                MapUtils.getBoolean(metadata, MetadataConstants.SYNC_EXECUTION, false)) {

                return List.of();
            }

            String triggerName = MapUtils.getString(job.getInputs(), JobInputConstants.TRIGGER_NAME_INPUT);

            return approvalChannels.stream()
                .filter(approvalChannel -> isForTrigger(approvalChannel, triggerName))
                .toList();
        }

        private static boolean isForTrigger(ApprovalChannel approvalChannel, @Nullable String triggerName) {
            String questionTriggerName = MapUtils.getString(
                approvalChannel.parameters(), ToolConstants.QUESTION_TRIGGER_NAME);

            return questionTriggerName == null || questionTriggerName.equals(triggerName);
        }
    }
}
