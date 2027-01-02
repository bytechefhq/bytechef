/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.AnswerWay;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Option;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Question;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.ai.tool.QuestionSuspension;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatRequestReader {

    private static final Logger log = LoggerFactory.getLogger(AppChatRequestReader.class);

    private static final String DESCRIPTION = "description";
    private static final String HEADER = "header";
    private static final String LABEL = "label";
    private static final String MULTI_SELECT = "multiSelect";
    private static final String OPTIONS = "options";
    private static final String QUESTION = "question";
    private static final String QUESTIONS = "questions";

    private final AppConversationService appConversationService;
    private final ApprovalTaskFacade approvalTaskFacade;
    private final ApprovalTokens approvalTokens;
    private final TaskExecutionService taskExecutionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AppChatRequestReader(
        AppConversationService appConversationService, ApprovalTaskFacade approvalTaskFacade,
        ApprovalTokens approvalTokens, TaskExecutionService taskExecutionService, UserService userService) {

        this.appConversationService = appConversationService;
        this.approvalTaskFacade = approvalTaskFacade;
        this.approvalTokens = approvalTokens;
        this.taskExecutionService = taskExecutionService;
        this.userService = userService;
    }

    public static Optional<String> fetchFingerprint(Job job) {
        return fetchJobResumeId(job)
            .map(JobResumeId::parse)
            .map(AppChatRequestReader::toFingerprint);
    }

    public static Optional<String> fetchJobResumeId(Job job) {
        return Optional.ofNullable(job.getMetadata(MetadataConstants.JOB_RESUME_ID))
            .filter(String.class::isInstance)
            .map(String.class::cast);
    }

    public static String toFingerprint(JobResumeId jobResumeId) {
        String uuid = jobResumeId.getUuidAsString();

        return AppHashes.toSha256(uuid.getBytes(StandardCharsets.UTF_8));
    }

    public AppConversationRequestDecider readDecider(AppConversationMessage answer, Job job) {
        return readDecider(answer, job, readTaskMetadata(job));
    }

    public Optional<AppConversationRequest> read(AppConversationMessage answer, Job job) {
        Optional<String> fingerprintOptional = fetchFingerprint(job);

        if (fingerprintOptional.isEmpty() || !isWaitingForPerson(job)) {
            return Optional.empty();
        }

        TaskExecution taskExecution = fetchTaskExecution(job)
            .orElse(null);

        if (taskExecution == null) {
            return Optional.empty();
        }

        Map<String, ?> taskMetadata = taskExecution.getMetadata();

        boolean approval = JobSuspends.isAwaitingApproval(job);

        AppConversationRequestContent content = approval
            ? toApprovalContent(taskExecution) : toQuestionContent(taskExecution);

        return Optional.of(
            new AppConversationRequest(
                answer.getId(), approval ? AppConversationRequestKind.APPROVAL : AppConversationRequestKind.QUESTION,
                readDecider(answer, job, taskMetadata), content, fingerprintOptional.get(),
                SuspendUtils.extractSuspendExpiresAt(taskMetadata)));
    }

    static boolean isWaitingForPerson(Job job) {
        return !JobSuspends.isAwaitingSubflow(job) &&
            (JobSuspends.isAwaitingApproval(job) || JobSuspends.isAwaitingQuestion(job) ||
                JobSuspends.isAwaitingQuestionInStream(job));
    }

    private Optional<String> fetchEmail(AppConversationMessage answer) {
        return appConversationService.fetchUserId(answer.getConversationId())
            .flatMap(userService::fetchUser)
            .filter(User::isActivated)
            .map(User::getEmail);
    }

    private Optional<TaskExecution> fetchTaskExecution(Job job) {
        Long taskExecutionId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        return taskExecutionId == null ? Optional.empty() : taskExecutionService.fetchTaskExecution(taskExecutionId);
    }

    private static Map<?, ?> getFormParameters(TaskExecution taskExecution) {
        Map<?, ?> continueParameters = SuspendUtils.extractContinueParameters(taskExecution.getMetadata());

        if (continueParameters != null &&
            continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS) instanceof Map<?, ?> formParameters) {

            return formParameters;
        }

        Map<String, ?> parameters = taskExecution.getParameters();

        return parameters == null ? Map.of() : parameters;
    }

    private static @Nullable String getText(Map<?, ?> map, String key) {
        return map.get(key) instanceof String text ? StringUtils.trimToNull(text) : null;
    }

    private boolean isAsked(Job job, List<Respondent> respondents) {
        List<String> emails = respondents.stream()
            .filter(respondent -> respondent.place() == Place.BYTECHEF)
            .map(Respondent::id)
            .toList();

        if (emails.isEmpty()) {
            return false;
        }

        Optional<String> tokenOptional = ApprovalFormUrls.buildResumeToken(
            fetchJobResumeId(job).orElse(null), approvalTokens);

        try {
            return tokenOptional.isPresent() &&
                approvalTaskFacade.fetchRespondentApprovalTasks(
                    tokenOptional.get(), emails) == RespondentApprovalTasks.CREATED;
        } catch (RuntimeException runtimeException) {
            log.warn("Could not read the approval tasks of job {}", job.getId(), runtimeException);

            return false;
        }
    }

    private AppConversationRequestDecider readDecider(
        AppConversationMessage answer, Job job, Map<String, ?> taskMetadata) {

        if (SuspendUtils.isApprovalReviewerRequired(taskMetadata)) {
            return AppConversationRequestDecider.ADMINISTRATOR;
        }

        Optional<List<Respondent>> respondentsOptional;

        try {
            respondentsOptional = SuspendUtils.extractRespondents(taskMetadata);
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn("Could not read who can answer in job {}", job.getId(), illegalArgumentException);

            return AppConversationRequestDecider.SOMEONE_ELSE;
        }

        if (respondentsOptional.isEmpty()) {
            return AppConversationRequestDecider.PERSON;
        }

        List<Respondent> respondents = respondentsOptional.get();

        boolean listed = fetchEmail(answer)
            .filter(email -> Respondents.matches(respondents, Place.BYTECHEF, email))
            .isPresent();

        if (listed) {
            return AppConversationRequestDecider.PERSON;
        }

        return isAsked(job, respondents)
            ? AppConversationRequestDecider.SOMEONE_ELSE_ASKED : AppConversationRequestDecider.SOMEONE_ELSE;
    }

    private Map<String, ?> readTaskMetadata(Job job) {
        return fetchTaskExecution(job)
            .<Map<String, ?>>map(TaskExecution::getMetadata)
            .orElse(Map.of());
    }

    private static AppConversationRequestContent toApprovalContent(TaskExecution taskExecution) {
        Map<?, ?> formParameters = getFormParameters(taskExecution);

        boolean needsForm = formParameters.get(ApprovalChannelFunction.INPUTS) instanceof Collection<?> inputs &&
            !inputs.isEmpty();

        return new AppConversationRequestContent(
            getText(formParameters, ApprovalChannelFunction.FORM_TITLE),
            getText(formParameters, ApprovalChannelFunction.FORM_DESCRIPTION), needsForm, List.of(), null);
    }

    private static List<Option> toOptions(@Nullable Object value) {
        List<Option> options = new ArrayList<>();

        if (value instanceof Collection<?> optionCollection) {
            for (Object optionObject : optionCollection) {
                if (optionObject instanceof Map<?, ?> optionMap && optionMap.get(LABEL) instanceof String label) {
                    options.add(new Option(label, getText(optionMap, DESCRIPTION)));
                }
            }
        }

        return options;
    }

    private static AppConversationRequestContent toQuestionContent(TaskExecution taskExecution) {
        Map<?, ?> continueParameters = SuspendUtils.extractContinueParameters(taskExecution.getMetadata());

        if (continueParameters != null &&
            Boolean.TRUE.equals(continueParameters.get(MetadataConstants.STREAMING_RESUME))) {

            List<Question> questions = toQuestions(continueParameters.get(QUESTIONS));

            return new AppConversationRequestContent(
                null, null, questions.isEmpty(), questions, AnswerWay.IN_STREAM);
        }

        Optional<QuestionSuspension> questionSuspensionOptional = continueParameters == null
            ? Optional.empty() : QuestionSuspension.from(toStringKeys(continueParameters));

        if (questionSuspensionOptional.isPresent()) {
            QuestionSuspension questionSuspension = questionSuspensionOptional.get();

            List<Question> questions = questionSuspension.questions()
                .stream()
                .map(AppChatRequestReader::toQuestion)
                .toList();

            return new AppConversationRequestContent(null, null, false, questions, AnswerWay.FIELDS);
        }

        Map<?, ?> formParameters = getFormParameters(taskExecution);

        return new AppConversationRequestContent(
            getText(formParameters, ApprovalChannelFunction.FORM_TITLE),
            getText(formParameters, ApprovalChannelFunction.FORM_DESCRIPTION), true, List.of(), null);
    }

    private static Question toQuestion(QuestionSuspension.Question question) {
        List<Option> options = question.options()
            .stream()
            .map(option -> new Option(option.label(), option.description()))
            .toList();

        return new Question(null, question.question(), options, question.multiSelect());
    }

    private static List<Question> toQuestions(@Nullable Object value) {
        List<Question> questions = new ArrayList<>();

        if (value instanceof Collection<?> questionCollection) {
            for (Object questionObject : questionCollection) {
                if (questionObject instanceof Map<?, ?> questionMap &&
                    questionMap.get(QUESTION) instanceof String question) {

                    questions.add(
                        new Question(
                            getText(questionMap, HEADER), question, toOptions(questionMap.get(OPTIONS)),
                            Boolean.TRUE.equals(questionMap.get(MULTI_SELECT))));
                }
            }
        }

        return questions;
    }

    private static Map<String, Object> toStringKeys(Map<?, ?> map) {
        Map<String, Object> stringKeyMap = new HashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            stringKeyMap.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        return stringKeyMap;
    }
}
