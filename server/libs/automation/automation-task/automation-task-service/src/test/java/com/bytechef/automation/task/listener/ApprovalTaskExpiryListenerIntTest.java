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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.task.config.AutomationTaskIntTestConfiguration;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTask.Status;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationTaskIntTestConfiguration.class)
class ApprovalTaskExpiryListenerIntTest {

    @Autowired
    private ApprovalTaskService approvalTaskService;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ApprovalTaskExpiryListener approvalTaskExpiryListener;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.update("DELETE FROM approval_task");

        approvalTaskExpiryListener = new ApprovalTaskExpiryListener(approvalTaskService, approvalTokens);
    }

    @Test
    void testOnJobApprovalClosedExpiresTheTasksOfTheClosedApprovals() {
        JobResumeId closedJobResumeId = jobResumeId(42L);
        JobResumeId closedQueuedJobResumeId = jobResumeId(42L);
        long closedApprovalTaskId = createApprovalTask(signedToken(closedJobResumeId), Status.OPEN);
        long closedQueuedApprovalTaskId = createApprovalTask(signedToken(closedQueuedJobResumeId), Status.IN_PROGRESS);
        long otherJobApprovalTaskId = createApprovalTask(signedToken(jobResumeId(43L)), Status.OPEN);

        approvalTaskExpiryListener.onJobApprovalClosed(
            new JobApprovalClosedEvent(42L, Set.of(closedJobResumeId.toString(), closedQueuedJobResumeId.toString())));

        assertThat(getStatus(closedApprovalTaskId)).isEqualTo(Status.EXPIRED);
        assertThat(getStatus(closedQueuedApprovalTaskId)).isEqualTo(Status.EXPIRED);
        assertThat(getStatus(otherJobApprovalTaskId)).isEqualTo(Status.OPEN);
    }

    @Test
    void testOnJobApprovalClosedReadsOnlyTheTokensOfThatJob() {
        JobResumeId closedJobResumeId = jobResumeId(42L);
        String otherToken = signedToken(jobResumeId(43L));

        long closedApprovalTaskId = createApprovalTask(42L, signedToken(closedJobResumeId), Status.OPEN);

        createApprovalTask(43L, otherToken, Status.OPEN);

        ApprovalTokens watchedApprovalTokens = mock(
            ApprovalTokens.class, AdditionalAnswers.delegatesTo(approvalTokens));

        ApprovalTaskExpiryListener watchedApprovalTaskExpiryListener = new ApprovalTaskExpiryListener(
            approvalTaskService, watchedApprovalTokens);

        watchedApprovalTaskExpiryListener.onJobApprovalClosed(closedEvent(closedJobResumeId));

        assertThat(getStatus(closedApprovalTaskId)).isEqualTo(Status.EXPIRED);

        verify(watchedApprovalTokens, never()).resolveJobResumeId(otherToken);
    }

    @Test
    void testOnJobApprovalClosedLeavesANewApprovalOfARestartedJobOpen() {
        JobResumeId closedJobResumeId = jobResumeId(42L);
        long closedApprovalTaskId = createApprovalTask(signedToken(closedJobResumeId), Status.OPEN);
        long newApprovalTaskId = createApprovalTask(signedToken(jobResumeId(42L)), Status.OPEN);

        approvalTaskExpiryListener.onJobApprovalClosed(closedEvent(closedJobResumeId));

        assertThat(getStatus(closedApprovalTaskId)).isEqualTo(Status.EXPIRED);
        assertThat(getStatus(newApprovalTaskId)).isEqualTo(Status.OPEN);
    }

    @Test
    void testOnJobApprovalClosedLeavesAResolvedTaskAlone() {
        JobResumeId closedJobResumeId = jobResumeId(42L);
        long approvalTaskId = createApprovalTask(signedToken(closedJobResumeId), Status.COMPLETED);

        approvalTaskExpiryListener.onJobApprovalClosed(closedEvent(closedJobResumeId));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.COMPLETED);
    }

    @Test
    void testOnJobApprovalClosedSkipsATaskWithAnUnreadableResumeToken() {
        long approvalTaskId = createApprovalTask("v1.1.garbage.signature", Status.OPEN);

        approvalTaskExpiryListener.onJobApprovalClosed(closedEvent(jobResumeId(42L)));

        assertThat(getStatus(approvalTaskId)).isEqualTo(Status.OPEN);
    }

    private static JobApprovalClosedEvent closedEvent(JobResumeId jobResumeId) {
        return new JobApprovalClosedEvent(jobResumeId.getJobId(), Set.of(jobResumeId.toString()));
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

    private static JobResumeId jobResumeId(long jobId) {
        return JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);
    }

    private String signedToken(JobResumeId jobResumeId) {
        return approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1));
    }
}
