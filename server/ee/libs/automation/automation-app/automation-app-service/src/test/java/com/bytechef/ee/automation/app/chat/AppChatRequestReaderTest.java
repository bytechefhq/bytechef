/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.AnswerWay;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Option;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent.Question;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatRequestReaderTest {

    private static final long ANSWER_ID = 71L;
    private static final long CONVERSATION_ID = 3L;
    private static final Instant EXPIRES_DATE = Instant.parse("2027-01-07T10:00:00Z");
    private static final long JOB_ID = 7L;
    private static final long TASK_EXECUTION_ID = 55L;
    private static final long USER_ID = 5L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final ApprovalTaskFacade approvalTaskFacade = mock(ApprovalTaskFacade.class);
    private final ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
    private final Job job = new Job(JOB_ID);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final User user = new User();
    private final UserService userService = mock(UserService.class);

    private final AppChatRequestReader appChatRequestReader = new AppChatRequestReader(
        appConversationService, approvalTaskFacade, approvalTokens, taskExecutionService, userService);

    @BeforeEach
    void beforeEach() {
        answer.setConversationId(CONVERSATION_ID);
        answer.setId(ANSWER_ID);

        user.setActivated(true);
        user.setEmail("ana@example.com");

        when(appConversationService.fetchUserId(CONVERSATION_ID)).thenReturn(Optional.of(USER_ID));
        when(approvalTokens.toSignedTokenIfConfigured(anyString())).thenReturn(Optional.of("token"));
        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any())).thenReturn(Optional.of("token"));
        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    void testApprovalOfATool() {
        stubWait(
            MetadataConstants.APPROVAL_RESUME, Map.of(),
            Map.of("formTitle", "Send the mail?", "formDescription", " To ben@example.com "));

        AppConversationRequest appConversationRequest = read();

        assertThat(appConversationRequest.getKind()).isEqualTo(AppConversationRequestKind.APPROVAL);
        assertThat(appConversationRequest.getDecider()).isEqualTo(AppConversationRequestDecider.PERSON);
        assertThat(appConversationRequest.getExpiresDate()).isEqualTo(EXPIRES_DATE);
        assertThat(appConversationRequest.getFingerprint()).hasSize(64)
            .doesNotContain(String.valueOf(job.getMetadata(MetadataConstants.JOB_RESUME_ID)));
        assertThat(appConversationRequest.getContent()).isEqualTo(
            new AppConversationRequestContent(
                "Send the mail?", "To ben@example.com", false, List.of(), null));
    }

    @Test
    void testFormOfTheWaitWinsOverTheParameters() {
        stubWait(
            MetadataConstants.APPROVAL_RESUME,
            Map.of(MetadataConstants.APPROVAL_FORM_PARAMETERS, Map.of("formTitle", "Shown")),
            Map.of("formTitle", "Not shown"));

        assertThat(readContent().title()).isEqualTo("Shown");
    }

    @Test
    void testApprovalWithFieldsNeedsTheForm() {
        stubWait(
            MetadataConstants.APPROVAL_RESUME, Map.of(),
            Map.of("formTitle", "Trip", "inputs", List.of(Map.of("fieldName", "city"))));

        assertThat(readContent().needsForm()).isTrue();
    }

    @Test
    void testQuestionsInTheStream() {
        stubWait(
            MetadataConstants.STREAMING_RESUME,
            Map.of(
                MetadataConstants.STREAMING_RESUME, true, "questions",
                List.of(
                    Map.of(
                        "header", "Color", "question", "Which color?", "multiSelect", true, "options",
                        List.of(Map.of("label", "Red", "description", "Warm"), Map.of("label", "Blue"))))),
            Map.of());

        assertThat(read().getKind()).isEqualTo(AppConversationRequestKind.QUESTION);
        assertThat(readContent()).isEqualTo(
            new AppConversationRequestContent(
                null, null, false,
                List.of(
                    new Question(
                        "Color", "Which color?", List.of(new Option("Red", "Warm"), new Option("Blue", null)), true)),
                AnswerWay.IN_STREAM));
    }

    @Test
    void testUnreadableQuestionsNeedTheForm() {
        stubWait(
            MetadataConstants.STREAMING_RESUME,
            Map.of(MetadataConstants.STREAMING_RESUME, true, "questions", "Which color?"), Map.of());

        assertThat(readContent().needsForm()).isTrue();
    }

    @Test
    void testAskedQuestionsAreAnsweredWithFields() {
        stubWait(
            MetadataConstants.QUESTION_RESUME,
            Map.of(
                MetadataConstants.QUESTION_RESUME, true, "askedQuestions",
                List.of(
                    Map.of(
                        "question", "Which color?", "multiSelect", false, "options",
                        List.of(Map.of("label", "Red", "description", "Warm"))))),
            Map.of());

        AppConversationRequestContent content = readContent();

        assertThat(content.answerWay()).isEqualTo(AnswerWay.FIELDS);
        assertThat(content.needsForm()).isFalse();
        assertThat(content.questions()).extracting(Question::text)
            .containsExactly("Which color?");
    }

    @Test
    void testQuestionWithoutReadableQuestionsNeedsTheForm() {
        stubWait(MetadataConstants.QUESTION_RESUME, Map.of(), Map.of("formTitle", "The agent has a question"));

        assertThat(readContent()).isEqualTo(
            new AppConversationRequestContent("The agent has a question", null, true, List.of(), null));
    }

    @Test
    void testReviewerIsAnAdministrator() {
        stubWait(
            MetadataConstants.APPROVAL_RESUME, Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true), Map.of());

        assertThat(read().getDecider()).isEqualTo(AppConversationRequestDecider.ADMINISTRATOR);
    }

    static Stream<Arguments> respondents() {
        Respondent ana = new Respondent(Place.BYTECHEF, "ANA@example.com", null);
        Respondent ben = new Respondent(Place.BYTECHEF, "ben@example.com", null);
        Respondent slack = new Respondent(Place.SLACK, "ana@example.com", null);

        return Stream.of(
            Arguments.of(List.of(ben, ana), null, AppConversationRequestDecider.PERSON),
            Arguments.of(
                List.of(ben), RespondentApprovalTasks.CREATED, AppConversationRequestDecider.SOMEONE_ELSE_ASKED),
            Arguments.of(
                List.of(ben), RespondentApprovalTasks.NO_ACCOUNT, AppConversationRequestDecider.SOMEONE_ELSE),
            Arguments.of(List.of(ben), null, AppConversationRequestDecider.SOMEONE_ELSE),
            Arguments.of(
                List.of(slack), RespondentApprovalTasks.CREATED, AppConversationRequestDecider.SOMEONE_ELSE));
    }

    @ParameterizedTest
    @MethodSource("respondents")
    void testListedPeopleDecide(
        List<Respondent> respondents, @Nullable RespondentApprovalTasks respondentApprovalTasks,
        AppConversationRequestDecider decider) {

        if (respondentApprovalTasks == null) {
            when(approvalTaskFacade.fetchRespondentApprovalTasks(anyString(), any())).thenThrow(
                new IllegalStateException("no database"));
        } else {
            when(approvalTaskFacade.fetchRespondentApprovalTasks("token", List.of("ben@example.com"))).thenReturn(
                respondentApprovalTasks);
        }

        stubWait(
            MetadataConstants.APPROVAL_RESUME, Respondents.toContinueParameters(respondents, List.of()), Map.of());

        assertThat(read().getDecider()).isEqualTo(decider);
        assertThat(appChatRequestReader.readDecider(answer, job)).isEqualTo(decider);
    }

    @Test
    void testBlockedPersonIsNotListed() {
        user.setActivated(false);

        stubWait(
            MetadataConstants.APPROVAL_RESUME,
            Respondents.toContinueParameters(
                List.of(new Respondent(Place.BYTECHEF, "ana@example.com", null)), List.of()),
            Map.of());

        assertThat(read().getDecider()).isEqualTo(AppConversationRequestDecider.SOMEONE_ELSE);
    }

    @Test
    void testUnreadableListIsForSomeoneElse() {
        Map<String, Object> continueParameters = new HashMap<>(
            Respondents.toContinueParameters(List.of(new Respondent(Place.BYTECHEF, "ben@example.com", null)),
                List.of()));

        continueParameters.replaceAll((key, value) -> "unreadable");

        stubWait(MetadataConstants.APPROVAL_RESUME, continueParameters, Map.of());

        assertThat(read().getDecider()).isEqualTo(AppConversationRequestDecider.SOMEONE_ELSE);
    }

    @Test
    void testWaitWithoutATaskIsNoRequest() {
        stubWait(MetadataConstants.APPROVAL_RESUME, Map.of(), Map.of());

        when(taskExecutionService.fetchTaskExecution(TASK_EXECUTION_ID)).thenReturn(Optional.empty());

        assertThat(appChatRequestReader.read(answer, job)).isEmpty();
    }

    @Test
    void testRunThatWorksIsNoRequest() {
        stubWait(MetadataConstants.APPROVAL_RESUME, Map.of(), Map.of());

        job.setStatus(Job.Status.STARTED);

        assertThat(appChatRequestReader.read(answer, job)).isEmpty();
    }

    @Test
    void testWaitForACalledRunIsNoRequest() {
        stubWait(MetadataConstants.SUBFLOW_RESUME, Map.of(), Map.of());

        assertThat(appChatRequestReader.read(answer, job)).isEmpty();
    }

    private AppConversationRequest read() {
        return appChatRequestReader.read(answer, job)
            .orElseThrow();
    }

    private AppConversationRequestContent readContent() {
        AppConversationRequest appConversationRequest = read();

        return appConversationRequest.getContent();
    }

    private void stubWait(String wait, Map<String, ?> continueParameters, Map<String, Object> parameters) {
        job.setMetadata(
            Map.of(
                wait, true, MetadataConstants.JOB_RESUME_ID, String.valueOf(JobResumeId.of(JOB_ID)),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID));
        job.setStatus(Job.Status.WAITING);

        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getMetadata()).thenAnswer(
            invocation -> Map.of(MetadataConstants.SUSPEND, new Suspend(continueParameters, EXPIRES_DATE)));
        when(taskExecution.getParameters()).thenAnswer(invocation -> parameters);
        when(taskExecutionService.fetchTaskExecution(TASK_EXECUTION_ID)).thenReturn(Optional.of(taskExecution));
    }
}
