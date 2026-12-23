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

package com.bytechef.platform.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.config.ApprovalFormFacadeIntTestConfiguration;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException.Reason;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = ApprovalFormFacadeIntTestConfiguration.class)
class ApprovalFormFacadeIntTest {

    private static final long JOB_ID = 42L;
    private static final long TASK_EXECUTION_ID = 7L;
    private static final String SIGNING_SECRET = EncodingUtils.base64EncodeToString("0123456789abcdef0123456789abcdef");
    private static final String TENANT_ID = "000001";

    private final ApprovalTokens approvalTokens = new ApprovalTokensImpl(
        Clock.systemUTC(), SIGNING_SECRET, List.of(), Duration.ofHours(1), Duration.ofSeconds(30), false);

    private final List<String> transactionTenantIds = new ArrayList<>();

    private final TransactionOperations transactionOperations = new TransactionOperations() {

        @Override
        public <T> T execute(TransactionCallback<T> transactionCallback) {
            transactionTenantIds.add(TenantContext.getCurrentTenantId());

            return transactionCallback.doInTransaction(new SimpleTransactionStatus());
        }
    };

    private final JobService jobService = mock(JobService.class);
    private final TaskExecution taskExecution = mock(TaskExecution.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskStateFacade taskStateFacade = mock(TaskStateFacade.class);
    private final UserService userService = mock(UserService.class);

    private ApprovalFormFacade approvalFormFacade;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private TaskStateFacade persistentTaskStateFacade;

    @BeforeEach
    void setUp() {
        approvalFormFacade = new ApprovalFormFacadeImpl(
            approvalTokensProvider(), jobService, taskExecutionService, taskStateFacade, transactionOperations,
            userServiceProvider());
    }

    @Test
    void testFetchAccountEmailReturnsTheEmailOfAnActivatedUser() {
        when(userService.fetchUserByLogin("ana")).thenReturn(Optional.of(user("ana@example.com", true)));

        assertThat(approvalFormFacade.fetchAccountEmail("ana")).contains("ana@example.com");
    }

    @Test
    void testFetchAccountEmailIsEmptyForADeactivatedOrMissingUser() {
        when(userService.fetchUserByLogin("ana")).thenReturn(Optional.of(user("ana@example.com", false)));
        when(userService.fetchUserByLogin("bob")).thenReturn(Optional.empty());

        assertThat(approvalFormFacade.fetchAccountEmail("ana")).isEmpty();
        assertThat(approvalFormFacade.fetchAccountEmail("bob")).isEmpty();
    }

    @Test
    void testFetchAccountEmailIsEmptyWithoutAUserService() {
        ApprovalFormFacade approvalFormFacadeWithoutUsers = new ApprovalFormFacadeImpl(
            approvalTokensProvider(), jobService, taskExecutionService, taskStateFacade, transactionOperations,
            new StaticListableBeanFactory().getBeanProvider(UserService.class));

        assertThat(approvalFormFacadeWithoutUsers.fetchAccountEmail("ana")).isEmpty();
    }

    @Test
    void testGetApprovalFormOpensItsTransactionUnderTheTenantOfTheResumeId() {
        JobResumeId jobResumeId = TenantContext.callWithTenantId(TENANT_ID, () -> JobResumeId.of(JOB_ID));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(mock(Job.class)));

        assertThat(approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)).isEmpty();
        assertThat(transactionTenantIds).containsExactly(TENANT_ID);
    }

    @Test
    void testGetApprovalFormIsEmptyForAMissingJob() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)).isEmpty();
    }

    @Test
    void testGetApprovalFormReadsTheSuspendStoredInTheTaskState() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        persistentTaskStateFacade.save(
            jobResumeId,
            new Suspend(
                Map.of(MetadataConstants.APPROVAL_FORM_PARAMETERS, Map.of("formTitle", "Refund order 42")), null));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of()).when(taskExecution)
            .getMetadata();

        ApprovalFormFacade persistentApprovalFormFacade = new ApprovalFormFacadeImpl(
            approvalTokensProvider(), jobService, taskExecutionService, persistentTaskStateFacade,
            platformTransactionManager, userServiceProvider());

        Map<String, ?> approvalForm = persistentApprovalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)
            .orElseThrow();

        assertThat(approvalForm).isEqualTo(Map.of("formTitle", "Refund order 42", "respondentsRestricted", false));

        persistentTaskStateFacade.delete(jobResumeId);
    }

    @Test
    void testApprovalWaitingBehindAnotherSuspendIsNotYetPaused() {
        JobResumeId activeJobResumeId = JobResumeId.of(JOB_ID);
        JobResumeId queuedJobResumeId = JobResumeId.of(JOB_ID);

        Job job = stoppedJob(activeJobResumeId);

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, activeJobResumeId.toString(),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID, MetadataConstants.QUEUED_SUSPENDS,
                List.of(Map.of(MetadataConstants.JOB_RESUME_ID, queuedJobResumeId.toString()))));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        String signedQueuedToken = approvalTokens.toSignedToken(queuedJobResumeId.toString(), Duration.ofHours(1));

        assertThat(approvalFormFacade.isNotYetPaused(signedQueuedToken, null)).isTrue();
        assertThat(approvalFormFacade.isNotYetPaused(JobResumeId.of(JOB_ID)
            .toString(), null)).isFalse();
    }

    @Test
    void testQueuedRequestWithAListIsShownAsQueuedOnlyToAListedAccount() {
        JobResumeId activeJobResumeId = JobResumeId.of(JOB_ID);
        JobResumeId queuedJobResumeId = JobResumeId.of(JOB_ID);

        long queuedTaskExecutionId = 8L;

        Job job = stoppedJob(activeJobResumeId);

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, activeJobResumeId.toString(),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID, MetadataConstants.QUEUED_SUSPENDS,
                List.of(
                    Map.of(
                        MetadataConstants.JOB_RESUME_ID, queuedJobResumeId.toString(),
                        MetadataConstants.TASK_EXECUTION_RESUME_ID, queuedTaskExecutionId))));

        Suspend suspend = new Suspend(
            Map.of(
                MetadataConstants.QUESTION_RESUME, true, MetadataConstants.RESPONDENTS,
                List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"))),
            null);

        TaskExecution queuedTaskExecution = mock(TaskExecution.class);

        doReturn(Map.of(MetadataConstants.SUSPEND, suspend)).when(queuedTaskExecution)
            .getMetadata();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
        when(taskExecutionService.fetchTaskExecution(queuedTaskExecutionId))
            .thenReturn(Optional.of(queuedTaskExecution));

        String signedQueuedToken = approvalTokens.toSignedToken(queuedJobResumeId.toString(), Duration.ofHours(1));

        assertThatThrownBy(() -> approvalFormFacade.isNotYetPaused(signedQueuedToken, null))
            .isInstanceOfSatisfying(
                ApprovalFormAccessException.class,
                exception -> assertThat(exception.getReason()).isEqualTo(Reason.UNAUTHORIZED));
        assertThatThrownBy(() -> approvalFormFacade.isNotYetPaused(signedQueuedToken, "bob@example.com"))
            .isInstanceOfSatisfying(
                ApprovalFormAccessException.class,
                exception -> assertThat(exception.getReason()).isEqualTo(Reason.FORBIDDEN));
        assertThat(approvalFormFacade.isNotYetPaused(signedQueuedToken, "Ana@example.com")).isTrue();
    }

    @Test
    void testApprovalOfARunThatStillWorksIsNotYetPaused() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        String signedToken = approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job(Job.Status.STARTED, Map.of())));

        assertThat(approvalFormFacade.fetchApprovalForm(signedToken, null)).isEmpty();
        assertThat(approvalFormFacade.isNotYetPaused(signedToken, null)).isTrue();
    }

    @Test
    void testApprovalWhoseRunPausedSinceTheFormWasReadIsNotYetPaused() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));

        assertThat(approvalFormFacade.isNotYetPaused(jobResumeId.toString(), null)).isTrue();
    }

    @Test
    void testDecidedApprovalIsNotAwaitingItsPauseWhileTheRunContinues() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(
            Optional.of(
                job(
                    Job.Status.STARTED,
                    Map.of(
                        MetadataConstants.JOB_RESUME_ID, jobResumeId.toString(),
                        MetadataConstants.CONSUMED_JOB_RESUME_ID, jobResumeId.toString()))));

        assertThat(approvalFormFacade.isNotYetPaused(jobResumeId.toString(), null)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testApprovalOfARunThatEndedIsNotAwaitingItsPause(Job.Status status) {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job(status, Map.of())));

        assertThat(approvalFormFacade.isNotYetPaused(JobResumeId.of(JOB_ID)
            .toString(), null)).isFalse();
    }

    @Test
    void testApprovalOfAMissingJobIsNotAwaitingItsPause() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(approvalFormFacade.isNotYetPaused(JobResumeId.of(JOB_ID)
            .toString(), null)).isFalse();
    }

    @Test
    void testGetApprovalFormRejectsAResumeIdThatDoesNotMatch() {
        JobResumeId storedJobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(storedJobResumeId)));

        JobResumeId otherJobResumeId = JobResumeId.of(JOB_ID);

        assertThat(approvalFormFacade.fetchApprovalForm(otherJobResumeId.toString(), null)).isEmpty();

        verify(taskExecutionService, never()).getTaskExecution(anyLong());
    }

    @Test
    void testGetApprovalFormReturnsTheParametersStoredWithTheSuspend() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of("model", "agent model")).when(taskExecution)
            .getParameters();
        doReturn(Map.of()).when(taskExecution)
            .getMetadata();
        when(taskStateFacade.<Suspend>fetchUnlockedValue(jobResumeId)).thenReturn(
            Optional.of(
                new Suspend(
                    Map.of(MetadataConstants.APPROVAL_FORM_PARAMETERS, Map.of("formTitle", "Refund order 42")),
                    null)));

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)
            .orElseThrow();

        assertThat(approvalForm).isEqualTo(Map.of("formTitle", "Refund order 42", "respondentsRestricted", false));
    }

    @Test
    void testGetApprovalFormFallsBackToTheTaskParameters() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of("formTitle", "Approve the invoice")).when(taskExecution)
            .getParameters();
        doReturn(Map.of()).when(taskExecution)
            .getMetadata();
        when(taskStateFacade.<Suspend>fetchUnlockedValue(jobResumeId)).thenReturn(
            Optional.of(new Suspend(Map.of("formUrl", "https://example.com/resume/abc"), null)));

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)
            .orElseThrow();

        assertThat(approvalForm).isEqualTo(Map.of("formTitle", "Approve the invoice", "respondentsRestricted", false));
    }

    @Test
    void testGetApprovalFormLeavesOutWhoCanAnswer() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);
        List<Map<String, String>> respondents = List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of("formTitle", "Approve the invoice", "respondents", respondents, "respondentConnectionIds",
            List.of(10L), "respondentPlaces", List.of("BYTECHEF"), "respondentsRestricted", true))
                .when(taskExecution)
                .getParameters();

        Suspend suspend = new Suspend(
            Map.of(
                "formUrl", "https://example.com/resume/abc", MetadataConstants.RESPONDENTS, respondents,
                MetadataConstants.RESPONDENT_CONNECTION_IDS, List.of(10L)),
            null);

        doReturn(Map.of(MetadataConstants.SUSPEND, suspend)).when(taskExecution)
            .getMetadata();
        when(taskStateFacade.<Suspend>fetchUnlockedValue(jobResumeId)).thenReturn(Optional.of(suspend));

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(
            jobResumeId.toString(), "ana@example.com")
            .orElseThrow();

        assertThat(approvalForm).isEqualTo(Map.of("formTitle", "Approve the invoice", "respondentsRestricted", true));
    }

    @Test
    void testRestrictedFormIsReadOnlyByAListedAccount() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubRestrictedForm(
            jobResumeId, List.of(
                Map.of("place", "BYTECHEF", "id", "ana@example.com"), Map.of("place", "SLACK", "id", "U1")));

        assertRefused(jobResumeId, null, Reason.UNAUTHORIZED);
        assertRefused(jobResumeId, "bob@example.com", Reason.FORBIDDEN);
        assertRefused(jobResumeId, "U1", Reason.FORBIDDEN);
        assertRefused(jobResumeId, "", Reason.FORBIDDEN);

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), "Ana@example.com")
            .orElseThrow();

        assertThat(approvalForm)
            .isEqualTo(Map.of("formTitle", "Salary of Ana", "respondentsRestricted", true));
    }

    @Test
    void testEmptyOrUnreadableListShowsTheFormToNobody() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        for (Object respondents : List.of(List.of(), "ana@example.com", List.of("ana@example.com"))) {
            stubRestrictedForm(jobResumeId, respondents);

            assertRefused(jobResumeId, null, Reason.UNAUTHORIZED);
            assertRefused(jobResumeId, "ana@example.com", Reason.FORBIDDEN);
        }
    }

    @Test
    void testListThatOnlyTheTaskStateHoldsShowsTheFormToNobody() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubRestrictedForm(jobResumeId, List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")));

        doReturn(Map.of()).when(taskExecution)
            .getMetadata();

        assertRefused(jobResumeId, null, Reason.UNAUTHORIZED);
        assertRefused(jobResumeId, "ana@example.com", Reason.FORBIDDEN);
    }

    @Test
    void testListThatOnlyTheTaskParametersHoldShowsTheFormToNobody() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubStoppedJobWithTaskParameters(jobResumeId);

        for (Object respondents : List.of(
            List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")), List.of(), "ana@example.com")) {

            doReturn(Map.of("formTitle", "Salary of Ana", "respondents", respondents)).when(taskExecution)
                .getParameters();

            assertRefused(jobResumeId, null, Reason.UNAUTHORIZED);
            assertRefused(jobResumeId, "ana@example.com", Reason.FORBIDDEN);
        }
    }

    @Test
    void testRestrictedFormIsRefusedForTheAccountOfAnotherTenant() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubRestrictedForm(jobResumeId, List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")));

        String currentTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(TENANT_ID);

        try {
            assertRefused(jobResumeId, "ana@example.com", Reason.FORBIDDEN);
        } finally {
            TenantContext.setCurrentTenantId(currentTenantId);
        }
    }

    @Test
    void testOpenFormIsShownToEverybody() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubStoppedJobWithTaskParameters(jobResumeId);

        for (String accountEmail : new String[] {
            null, "", "bob@example.com"
        }) {
            Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), accountEmail)
                .orElseThrow();

            assertThat(approvalForm).isEqualTo(Map.of("formTitle", "Approve order", "respondentsRestricted", false));
        }
    }

    @Test
    void testGetApprovalFormForSignedToken() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubStoppedJobWithTaskParameters(jobResumeId);

        String signedToken = approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1));

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(signedToken, null)
            .orElseThrow();

        assertThat(approvalForm)
            .extractingByKey("formTitle")
            .isEqualTo("Approve order");

        verify(jobService).fetchJob(JOB_ID);
    }

    @Test
    void testGetApprovalFormRejectsTamperedSignedToken() {
        String signedToken = approvalTokens.toSignedToken(
            JobResumeId.of(JOB_ID)
                .toString(),
            Duration.ofHours(1));

        int signatureStart = signedToken.lastIndexOf('.') + 1;
        char replacement = signedToken.charAt(signatureStart) == 'A' ? 'B' : 'A';

        String tamperedToken =
            signedToken.substring(0, signatureStart) + replacement + signedToken.substring(signatureStart + 1);

        assertThatThrownBy(() -> approvalFormFacade.fetchApprovalForm(tamperedToken, null))
            .isInstanceOf(IllegalArgumentException.class);

        verify(jobService, never()).fetchJob(anyLong());
    }

    @Test
    void testGetApprovalFormForLegacyUnsignedToken() {
        JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

        stubStoppedJobWithTaskParameters(jobResumeId);

        Map<String, ?> approvalForm = approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), null)
            .orElseThrow();

        assertThat(approvalForm)
            .extractingByKey("formTitle")
            .isEqualTo("Approve order");
    }

    private void assertRefused(JobResumeId jobResumeId, String accountEmail, Reason reason) {
        assertThatThrownBy(() -> approvalFormFacade.fetchApprovalForm(jobResumeId.toString(), accountEmail))
            .isInstanceOfSatisfying(
                ApprovalFormAccessException.class, exception -> {
                    assertThat(exception.getReason()).isEqualTo(reason);
                    assertThat(exception).hasNoCause();
                    assertThat(exception.getMessage()).doesNotContain("Salary", "example.com");
                });
    }

    private ObjectProvider<ApprovalTokens> approvalTokensProvider() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("approvalTokens", approvalTokens);

        return beanFactory.getBeanProvider(ApprovalTokens.class);
    }

    private ObjectProvider<UserService> userServiceProvider() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("userService", userService);

        return beanFactory.getBeanProvider(UserService.class);
    }

    private static User user(String email, boolean activated) {
        User user = new User();

        user.setActivated(activated);
        user.setEmail(email);

        return user;
    }

    private void stubRestrictedForm(JobResumeId jobResumeId, Object respondents) {
        Suspend suspend = new Suspend(
            Map.of(
                MetadataConstants.APPROVAL_FORM_PARAMETERS, Map.of("formTitle", "Salary of Ana"),
                MetadataConstants.RESPONDENTS, respondents),
            null);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of(MetadataConstants.SUSPEND, suspend)).when(taskExecution)
            .getMetadata();
        when(taskStateFacade.<Suspend>fetchUnlockedValue(jobResumeId)).thenReturn(Optional.of(suspend));
    }

    private void stubStoppedJobWithTaskParameters(JobResumeId jobResumeId) {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(stoppedJob(jobResumeId)));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
        doReturn(Map.of("formTitle", "Approve order")).when(taskExecution)
            .getParameters();
        doReturn(Map.of()).when(taskExecution)
            .getMetadata();
        when(taskStateFacade.<Suspend>fetchUnlockedValue(jobResumeId)).thenReturn(Optional.empty());
    }

    private static Job job(Job.Status status, Map<String, Object> metadata) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);
        job.setMetadata(metadata);

        return job;
    }

    private static Job stoppedJob(JobResumeId storedJobResumeId) {
        return job(
            Job.Status.STOPPED,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, storedJobResumeId.toString(),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID));
    }
}
