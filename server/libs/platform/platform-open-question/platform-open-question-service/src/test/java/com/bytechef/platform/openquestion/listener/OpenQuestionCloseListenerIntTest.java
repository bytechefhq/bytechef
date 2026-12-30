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

package com.bytechef.platform.openquestion.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.event.JobDeletedEvent;
import com.bytechef.platform.openquestion.config.OpenQuestionIntTestConfiguration;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.repository.OpenQuestionRepository;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(classes = OpenQuestionIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
public class OpenQuestionCloseListenerIntTest {

    private static final String ANSWER_MESSAGE_ID = "answer1";
    private static final long JOB_ID = 1L;
    private static final long OTHER_JOB_ID = 2L;
    private static final String OTHER_TENANT_ID = "000002";
    private static final String TENANT_ID = "000001";
    private static final JobResumeId TENANT_JOB_RESUME_ID = JobResumeId.of(TENANT_ID, JOB_ID);

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private OpenQuestionRepository openQuestionRepository;

    @Autowired
    private OpenQuestionService openQuestionService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @BeforeEach
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public void beforeEach() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        for (String tenantId : List.of(TENANT_ID, OTHER_TENANT_ID)) {
            String databaseSchema = TenantContext.callWithTenantId(tenantId, TenantContext::getCurrentDatabaseSchema);

            jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS " + databaseSchema);
            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS " + databaseSchema +
                    ".open_question (LIKE public.open_question INCLUDING ALL)");
        }
    }

    @AfterEach
    public void afterEach() {
        for (String tenantId : List.of(TenantContext.DEFAULT_TENANT_ID, TENANT_ID, OTHER_TENANT_ID)) {
            TenantContext.runWithTenantId(tenantId, () -> openQuestionRepository.deleteAll());
        }
    }

    @Test
    public void testClickClosesEveryRowOfTheQuestion() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);
        OpenQuestion otherChannelOpenQuestion = createOpenQuestion(JOB_ID, token);

        publishAndCommit(new JobResumedEvent(token));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(otherChannelOpenQuestion, null, true);
    }

    @Test
    public void testPageAnswerWithAnotherTokenOfTheSameSuspendClosesTheQuestion() {
        JobResumeId jobResumeId = createJobResumeId(JOB_ID);

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(jobResumeId));

        String pageToken = approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(2));

        assertThat(pageToken).isNotEqualTo(openQuestion.getResumeId());

        publishAndCommit(new JobResumedEvent(pageToken));

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testExpiryWithAnUnsignedTokenClosesTheQuestion() {
        JobResumeId jobResumeId = createJobResumeId(JOB_ID);

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(jobResumeId));

        publishAndCommit(new JobResumedEvent(jobResumeId.toString()));

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testLateExpiryClosesAQuestionWhoseTokenIsNoLongerValid() {
        JobResumeId jobResumeId = createJobResumeId(JOB_ID);

        String expiredToken = approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofMinutes(-15));

        assertThat(approvalTokens.resolveJobResumeId(expiredToken)).isEmpty();

        OpenQuestion openQuestion = createOpenQuestion(
            JOB_ID, expiredToken, Instant.now()
                .minus(Duration.ofMinutes(15)));

        publishAndCommit(new JobResumedEvent(jobResumeId.toString()));

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testAnswerLeavesTheQuestionOfAnotherJobOpen() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        publishAndCommit(new JobResumedEvent(token));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @Test
    public void testApprovalInFrontOfAQueuedQuestionLeavesTheQuestionOpen() {
        OpenQuestion queuedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));

        publishAndCommit(new JobResumedEvent(toSignedToken(createJobResumeId(JOB_ID))));

        assertOpenQuestion(queuedOpenQuestion, null, false);
    }

    @Test
    public void testLostAnswerIsClosedWithItsMessage() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        openQuestionService.claim(openQuestion.getId(), ANSWER_MESSAGE_ID);

        publishAndCommit(new JobResumedEvent(token));

        assertOpenQuestion(openQuestion, ANSWER_MESSAGE_ID, true);
    }

    @Test
    public void testAnswerMessageIsKeptWhenTheTypedAnswerClosesBeforeTheListener() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        openQuestionService.close(openQuestion.getId(), ANSWER_MESSAGE_ID);

        publishAndCommit(new JobResumedEvent(token));
        publishAndCommit(new StopJobEvent(JOB_ID));

        assertOpenQuestion(openQuestion, ANSWER_MESSAGE_ID, true);
    }

    @Test
    public void testAnswerMessageIsKeptWhenItIsClaimedWhileTheListenerRuns() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        OpenQuestionService claimedOpenQuestionService = mock(
            OpenQuestionService.class, invocation -> {
                Object result = invocation.getMethod()
                    .invoke(openQuestionService, invocation.getArguments());

                if (result instanceof List<?>) {
                    openQuestionService.claim(openQuestion.getId(), ANSWER_MESSAGE_ID);
                }

                return result;
            });

        OpenQuestionCloseListener openQuestionCloseListener = new OpenQuestionCloseListener(
            approvalTokens, claimedOpenQuestionService);

        openQuestionCloseListener.onJobResumed(new JobResumedEvent(token));

        assertOpenQuestion(openQuestion, ANSWER_MESSAGE_ID, true);
    }

    @Test
    public void testClosedWaitsCloseOnlyTheirQuestions() {
        JobResumeId jobResumeId = createJobResumeId(JOB_ID);
        JobResumeId queuedJobResumeId = createJobResumeId(JOB_ID);

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(jobResumeId));
        OpenQuestion queuedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(queuedJobResumeId));
        OpenQuestion restartedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        openQuestionService.claim(queuedOpenQuestion.getId(), ANSWER_MESSAGE_ID);

        publishAndCommit(
            new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString(), queuedJobResumeId.toString())));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(queuedOpenQuestion, ANSWER_MESSAGE_ID, true);
        assertOpenQuestion(restartedOpenQuestion, null, false);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @Test
    public void testJobClosedOutsideATransactionClosesItsQuestions() {
        JobResumeId jobResumeId = createJobResumeId(JOB_ID);

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(jobResumeId));

        applicationEventPublisher.publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testCancelWithADelayInFrontClosesTheQueuedQuestion() {
        OpenQuestion queuedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion claimedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        openQuestionService.claim(claimedOpenQuestion.getId(), ANSWER_MESSAGE_ID);

        publishAndCommit(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        assertOpenQuestion(queuedOpenQuestion, null, true);
        assertOpenQuestion(claimedOpenQuestion, ANSWER_MESSAGE_ID, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @Test
    public void testDeletedJobClosesItsQuestions() {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        publishAndCommit(new JobDeletedEvent(JOB_ID));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @Test
    public void testStopOfARunningJobClosesItsQuestions() {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion claimedOpenQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        openQuestionService.claim(claimedOpenQuestion.getId(), ANSWER_MESSAGE_ID);

        applicationEventPublisher.publishEvent(new StopJobEvent(JOB_ID));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(claimedOpenQuestion, ANSWER_MESSAGE_ID, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    public void testEndOfAJobClosesItsQuestions(Job.Status status) {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(
            OTHER_JOB_ID, toSignedToken(createJobResumeId(OTHER_JOB_ID)));

        applicationEventPublisher.publishEvent(new JobStatusApplicationEvent(JOB_ID, status));

        assertOpenQuestion(openQuestion, null, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, mode = EnumSource.Mode.EXCLUDE, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    public void testJobThatDidNotEndLeavesItsQuestionsOpen(Job.Status status) {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));

        applicationEventPublisher.publishEvent(new JobStatusApplicationEvent(JOB_ID, status));

        assertOpenQuestion(openQuestion, null, false);
    }

    @ParameterizedTest
    @MethodSource("tenantEvents")
    public void testEventClosesOnlyTheQuestionsOfItsTenant(Object event) {
        String token = toSignedToken(TENANT_JOB_RESUME_ID);

        OpenQuestion openQuestion = TenantContext.callWithTenantId(
            TENANT_ID, () -> createOpenQuestion(JOB_ID, token));
        OpenQuestion otherTenantOpenQuestion = TenantContext.callWithTenantId(
            OTHER_TENANT_ID, () -> createOpenQuestion(JOB_ID, token));
        OpenQuestion defaultTenantOpenQuestion = createOpenQuestion(JOB_ID, token);

        TenantContext.runWithTenantId(TENANT_ID, () -> publishAndCommit(event));

        TenantContext.runWithTenantId(TENANT_ID, () -> assertOpenQuestion(openQuestion, null, true));
        TenantContext.runWithTenantId(
            OTHER_TENANT_ID, () -> assertOpenQuestion(otherTenantOpenQuestion, null, false));

        assertOpenQuestion(defaultTenantOpenQuestion, null, false);
    }

    @Test
    public void testSuspendedJobLeavesItsQuestionsOpen() {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));

        publishAndCommit(JobStatusApplicationEvent.suspended(JOB_ID));

        assertOpenQuestion(openQuestion, null, false);
    }

    @Test
    public void testJobWithoutQuestionsClosesNothing() {
        OpenQuestionService emptyOpenQuestionService = mock(OpenQuestionService.class);

        when(emptyOpenQuestionService.getJobOpenQuestions(JOB_ID)).thenReturn(List.of());

        OpenQuestionCloseListener openQuestionCloseListener = new OpenQuestionCloseListener(
            approvalTokens, emptyOpenQuestionService);

        callEndHandlers(openQuestionCloseListener);

        verify(emptyOpenQuestionService, times(3)).getJobOpenQuestions(JOB_ID);
        verify(emptyOpenQuestionService, never()).closeJobOpenQuestions(anyLong());
    }

    @Test
    public void testRolledBackAnswerAndStopCloseNothing() {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        JobResumeId jobResumeId = approvalTokens.resolveJobResumeId(token)
            .orElseThrow();

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            applicationEventPublisher.publishEvent(new JobResumedEvent(token));
            applicationEventPublisher.publishEvent(
                new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
            applicationEventPublisher.publishEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));
            applicationEventPublisher.publishEvent(new StopJobEvent(JOB_ID));

            transactionStatus.setRollbackOnly();
        });

        assertOpenQuestion(openQuestion, null, false);
    }

    @Test
    public void testFailedCloseIsLoggedWithoutTheTokenAndTheOtherRowsAreClosed(CapturedOutput capturedOutput) {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion failingOpenQuestion = createOpenQuestion(JOB_ID, token);
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        OpenQuestionService failingOpenQuestionService = mock(OpenQuestionService.class);

        when(failingOpenQuestionService.getJobOpenQuestions(JOB_ID))
            .thenReturn(List.of(failingOpenQuestion, openQuestion));
        doThrow(new IllegalStateException(token)).when(failingOpenQuestionService)
            .closeKeepingAnswerMessage(failingOpenQuestion.getId());

        OpenQuestionCloseListener openQuestionCloseListener = new OpenQuestionCloseListener(
            approvalTokens, failingOpenQuestionService);

        assertThatCode(() -> openQuestionCloseListener.onJobResumed(new JobResumedEvent(token)))
            .doesNotThrowAnyException();

        verify(failingOpenQuestionService).closeKeepingAnswerMessage(openQuestion.getId());

        assertThat(capturedOutput).contains("Could not close the open question " + failingOpenQuestion.getId())
            .doesNotContain(token);
    }

    @Test
    public void testFailedLookupIsLoggedWithoutTheToken(CapturedOutput capturedOutput) {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestionService failingOpenQuestionService = mock(OpenQuestionService.class);

        when(failingOpenQuestionService.getJobOpenQuestions(anyLong())).thenThrow(new IllegalStateException(token));

        OpenQuestionCloseListener openQuestionCloseListener = new OpenQuestionCloseListener(
            approvalTokens, failingOpenQuestionService);

        assertThatCode(() -> {
            openQuestionCloseListener.onJobResumed(new JobResumedEvent(token));
            callEndHandlers(openQuestionCloseListener);
        }).doesNotThrowAnyException();

        assertThat(capturedOutput).contains("Could not look up the open questions of job " + JOB_ID)
            .doesNotContain(token);
    }

    @Test
    public void testFailedCloseOfAJobIsLoggedWithoutTheToken(CapturedOutput capturedOutput) {
        String token = toSignedToken(createJobResumeId(JOB_ID));

        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, token);

        OpenQuestionService failingOpenQuestionService = mock(OpenQuestionService.class);

        when(failingOpenQuestionService.getJobOpenQuestions(JOB_ID)).thenReturn(List.of(openQuestion));
        doThrow(new IllegalStateException(token)).when(failingOpenQuestionService)
            .closeJobOpenQuestions(JOB_ID);

        OpenQuestionCloseListener openQuestionCloseListener = new OpenQuestionCloseListener(
            approvalTokens, failingOpenQuestionService);

        assertThatCode(() -> callEndHandlers(openQuestionCloseListener)).doesNotThrowAnyException();

        verify(failingOpenQuestionService, times(2)).closeJobOpenQuestions(JOB_ID);

        assertThat(capturedOutput).contains("Could not close the open questions of job " + JOB_ID)
            .doesNotContain(token);
    }

    @Test
    public void testUnreadableTokenIsLoggedWithoutTheToken(CapturedOutput capturedOutput) {
        OpenQuestion openQuestion = createOpenQuestion(JOB_ID, toSignedToken(createJobResumeId(JOB_ID)));

        publishAndCommit(new JobResumedEvent("v1.1.unreadable.signature"));
        publishAndCommit(new JobResumedEvent("unreadable"));

        assertOpenQuestion(openQuestion, null, false);

        assertThat(capturedOutput).contains("the resume id of the event is not readable")
            .doesNotContain("v1.1.unreadable.signature");
    }

    private void assertOpenQuestion(OpenQuestion openQuestion, @Nullable String answerMessageId, boolean closed) {
        OpenQuestion storedOpenQuestion = openQuestionRepository.findById(openQuestion.getId())
            .orElseThrow();

        assertThat(storedOpenQuestion.getAnswerMessageId()).isEqualTo(answerMessageId);
        assertThat(storedOpenQuestion.isClosed()).isEqualTo(closed);
    }

    private static void callEndHandlers(OpenQuestionCloseListener openQuestionCloseListener) {
        openQuestionCloseListener.onJobApprovalClosed(new JobApprovalClosedEvent(JOB_ID, Set.of()));
        openQuestionCloseListener.onJobStatus(new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));
        openQuestionCloseListener.onStopJob(new StopJobEvent(JOB_ID));
    }

    private static JobResumeId createJobResumeId(long jobId) {
        return JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);
    }

    private OpenQuestion createOpenQuestion(long jobId, String resumeId) {
        return createOpenQuestion(
            jobId, resumeId, Instant.now()
                .plus(Duration.ofHours(1)));
    }

    private OpenQuestion createOpenQuestion(long jobId, String resumeId, Instant expiresAt) {
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("slack");
        openQuestion.setConnectionId(2L);
        openQuestion.setConversationId("C1");
        openQuestion.setExpiresAt(expiresAt);
        openQuestion.setJobId(jobId);
        openQuestion.setMessageId("question1");
        openQuestion.setResumeId(resumeId);

        return openQuestionService.create(openQuestion);
    }

    private void publishAndCommit(Object event) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(
            transactionStatus -> applicationEventPublisher.publishEvent(event));
    }

    private static Stream<Object> tenantEvents() {
        return Stream.of(
            new JobApprovalClosedEvent(JOB_ID, Set.of(TENANT_JOB_RESUME_ID.toString())),
            new JobResumedEvent(TENANT_JOB_RESUME_ID.toString()),
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED),
            new StopJobEvent(JOB_ID));
    }

    private String toSignedToken(JobResumeId jobResumeId) {
        return approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1));
    }
}
