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

import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Marks every {@link ApprovalTask} of a resumed job's identifier as {@link ApprovalTask.Status#COMPLETED}. Runs after
 * the resume transaction commits so the job state transition is durable before the task status flips. A missing
 * approval task is a normal outcome — not every resumed job has a backing approval-task row — and is silently ignored.
 *
 * @author Ivica Cardic
 */
@Component
public class ApprovalTaskCompletionListener {

    private static final Logger log = LoggerFactory.getLogger(ApprovalTaskCompletionListener.class);

    private final ApprovalTaskService approvalTaskService;
    private final ApprovalTokens approvalTokens;

    @SuppressFBWarnings("EI")
    public ApprovalTaskCompletionListener(ApprovalTaskService approvalTaskService, ApprovalTokens approvalTokens) {
        this.approvalTaskService = approvalTaskService;
        this.approvalTokens = approvalTokens;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onJobResumed(JobResumedEvent event) {
        String token = event.jobResumeId();

        Optional<JobResumeId> jobResumeIdOptional = approvalTokens.resolveJobResumeIdForComparison(token);

        if (jobResumeIdOptional.isEmpty()) {
            log.warn("Could not read the resume id of a resumed job, its approval tasks stay open");

            return;
        }

        JobResumeId jobResumeId = jobResumeIdOptional.get();

        for (ApprovalTask approvalTask : approvalTaskService.getUnresolvedApprovalTasks(jobResumeId.getJobId())) {
            if (!isAnswered(approvalTask, token, jobResumeId)) {
                continue;
            }

            approvalTask.complete();

            try {
                approvalTaskService.resolve(approvalTask);

                if (log.isDebugEnabled()) {
                    log.debug("Marked approval task id={} as COMPLETED after job resume", approvalTask.getId());
                }
            } catch (RuntimeException runtimeException) {
                log.warn(
                    "Could not complete approval task {} after its job was resumed", approvalTask.getId(),
                    runtimeException);
            }
        }
    }

    private boolean isAnswered(ApprovalTask approvalTask, String token, JobResumeId jobResumeId) {
        String approvalTaskToken = approvalTask.getJobResumeId();

        if (approvalTaskToken == null) {
            return false;
        }

        if (approvalTaskToken.equals(token)) {
            return true;
        }

        return approvalTokens.resolveJobResumeId(approvalTaskToken)
            .filter(jobResumeId::equals)
            .isPresent();
    }
}
