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

package com.bytechef.automation.task.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.task.config.AutomationTaskIntTestConfiguration;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTask.Status;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationTaskIntTestConfiguration.class)
class ApprovalTaskCompletionListenerIntTest {

    @Autowired
    private ApprovalTaskService approvalTaskService;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ApprovalTaskCompletionListener approvalTaskCompletionListener;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.update("DELETE FROM approval_task");

        approvalTaskCompletionListener = new ApprovalTaskCompletionListener(approvalTaskService, approvalTokens);
    }

    @Test
    void testCompletesTheTaskWhoseTokenTheResumeMatchesExactly() {
        String token = signedToken(7L);

        long approvalTaskId = createApprovalTask(token, Status.OPEN);

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
    }

    @Test
    void testCompletesTheTaskWhenTheResumeCarriesANewlySignedTokenForTheSameJobResumeId() {
        String jobResumeId = jobResumeId(7L);

        long approvalTaskId = createApprovalTask(
            approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1)), Status.IN_PROGRESS);

        approvalTaskCompletionListener.onJobResumed(
            new JobResumedEvent(approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(2))));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
    }

    @Test
    void testLeavesTasksOfOtherJobResumeIdsUnresolved() {
        long approvalTaskId = createApprovalTask(signedToken(8L), Status.OPEN);

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(signedToken(7L)));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.OPEN);
    }

    @Test
    void testLeavesAnExpiredTaskExpired() {
        String token = signedToken(7L);

        long approvalTaskId = createApprovalTask(token, Status.EXPIRED);

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.EXPIRED);
    }

    @Test
    void testAnAnswerCompletesEveryTaskOfTheRequest() {
        String jobResumeId = jobResumeId(7L);

        String token = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        List<Long> approvalTaskIds = List.of(
            createApprovalTask(token, Status.OPEN), createApprovalTask(token, Status.IN_PROGRESS),
            createApprovalTask(token, Status.OPEN),
            createApprovalTask(approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(2)), Status.OPEN));

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(approvalTaskIds).allSatisfy(
            approvalTaskId -> assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED));
    }

    @Test
    void testOnlyTheTokensOfTheResumedJobAreRead() {
        String token = signedToken(7L);
        String otherToken = signedToken(8L);

        long approvalTaskId = createApprovalTask(7L, token, Status.OPEN);
        long otherApprovalTaskId = createApprovalTask(8L, otherToken, Status.OPEN);

        ApprovalTokens watchedApprovalTokens = mock(
            ApprovalTokens.class, AdditionalAnswers.delegatesTo(approvalTokens));

        ApprovalTaskCompletionListener watchedApprovalTaskCompletionListener = new ApprovalTaskCompletionListener(
            approvalTaskService, watchedApprovalTokens);

        watchedApprovalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
        assertThat(getStatus(otherApprovalTaskId)).isEqualTo(Status.OPEN);

        verify(watchedApprovalTokens, never()).resolveJobResumeId(otherToken);
    }

    @Test
    void testATaskIsCompletedWhenTheTokenExpiredSinceTheResume() {
        String jobResumeId = jobResumeId(7L);

        String expiredToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(-1));

        long approvalTaskId = createApprovalTask(7L, expiredToken, Status.OPEN);

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(expiredToken));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
    }

    @Test
    void testATaskOfAnotherRequestStaysOpen() {
        String token = signedToken(7L);

        long approvalTaskId = createApprovalTask(token, Status.OPEN);
        long otherApprovalTaskId = createApprovalTask(signedToken(7L), Status.OPEN);

        approvalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
        assertThat(getStatus(otherApprovalTaskId)).isEqualTo(Status.OPEN);
    }

    @Test
    void testOneTaskThatCannotBeSavedDoesNotKeepTheOthersOpen() {
        String token = signedToken(7L);

        List<Long> approvalTaskIds = List.of(
            createApprovalTask(token, Status.OPEN), createApprovalTask(token, Status.OPEN),
            createApprovalTask(token, Status.OPEN));

        long failingApprovalTaskId = approvalTaskIds.get(1);

        ApprovalTaskService failingApprovalTaskService = mock(
            ApprovalTaskService.class, AdditionalAnswers.delegatesTo(approvalTaskService));

        doThrow(new OptimisticLockingFailureException("changed")).when(failingApprovalTaskService)
            .resolve(argThat(approvalTask -> approvalTask.getId() == failingApprovalTaskId));

        ApprovalTaskCompletionListener failingApprovalTaskCompletionListener = new ApprovalTaskCompletionListener(
            failingApprovalTaskService, approvalTokens);

        failingApprovalTaskCompletionListener.onJobResumed(new JobResumedEvent(token));

        assertThat(approvalTaskIds)
            .extracting(this::getStatus)
            .containsExactly(Status.COMPLETED, Status.OPEN, Status.COMPLETED);
    }

    private long createApprovalTask(String jobResumeId, Status status) {
        return createApprovalTask(null, jobResumeId, status);
    }

    private long createApprovalTask(@Nullable Long jobId, String jobResumeId, Status status) {
        ApprovalTask approvalTask = new ApprovalTask();

        approvalTask.setJobId(jobId);
        approvalTask.setJobResumeId(jobResumeId);
        approvalTask.setName("Approve the order");
        approvalTask.setStatus(status);

        approvalTask = approvalTaskService.create(approvalTask);

        return Objects.requireNonNull(approvalTask.getId());
    }

    private Status getStatus(long approvalTaskId) {
        ApprovalTask approvalTask = approvalTaskService.getApprovalTask(approvalTaskId);

        return approvalTask.getStatus();
    }

    private static String jobResumeId(long jobId) {
        JobResumeId jobResumeId = JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);

        return jobResumeId.toString();
    }

    private String signedToken(long jobId) {
        return approvalTokens.toSignedToken(jobResumeId(jobId), Duration.ofHours(1));
    }
}
