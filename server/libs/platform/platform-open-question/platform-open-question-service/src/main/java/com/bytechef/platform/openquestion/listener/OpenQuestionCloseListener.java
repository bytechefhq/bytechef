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

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.event.JobDeletedEvent;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @author Ivica Cardic
 */
@Component
public class OpenQuestionCloseListener {

    private static final Set<Job.Status> END_STATUSES = EnumSet.of(
        Job.Status.CANCELLED, Job.Status.COMPLETED, Job.Status.FAILED, Job.Status.STOPPED);

    private static final Logger log = LoggerFactory.getLogger(OpenQuestionCloseListener.class);

    private final ApprovalTokens approvalTokens;
    private final OpenQuestionService openQuestionService;

    @SuppressFBWarnings("EI")
    public OpenQuestionCloseListener(ApprovalTokens approvalTokens, OpenQuestionService openQuestionService) {
        this.approvalTokens = approvalTokens;
        this.openQuestionService = openQuestionService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobDeleted(JobDeletedEvent event) {
        closeJobOpenQuestions(event.jobId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onJobResumed(JobResumedEvent event) {
        Optional<JobResumeId> jobResumeIdOptional = fetchJobResumeId(event.jobResumeId());

        if (jobResumeIdOptional.isEmpty()) {
            log.warn("Could not close the open questions of a resumed job: the resume id of the event is not readable");

            return;
        }

        JobResumeId jobResumeId = jobResumeIdOptional.get();

        for (OpenQuestion openQuestion : getJobOpenQuestions(jobResumeId.getJobId())) {
            if (isExpired(openQuestion) || isAskedBySuspend(openQuestion, jobResumeId)) {
                close(openQuestion);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobApprovalClosed(JobApprovalClosedEvent event) {
        for (OpenQuestion openQuestion : getJobOpenQuestions(event.jobId())) {
            if (isAskedByAnySuspend(openQuestion, event.jobResumeIds())) {
                close(openQuestion);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobStatus(JobStatusApplicationEvent event) {
        if (END_STATUSES.contains(event.getStatus())) {
            closeJobOpenQuestions(event.getJobId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStopJob(StopJobEvent event) {
        closeJobOpenQuestions(event.getJobId());
    }

    private void close(OpenQuestion openQuestion) {
        try {
            openQuestionService.closeKeepingAnswerMessage(openQuestion.getId());
        } catch (Exception exception) {
            log.warn(
                "Could not close the open question {} of job {}: {}", openQuestion.getId(),
                openQuestion.getJobId(), getClassName(exception));
        }
    }

    private void closeJobOpenQuestions(long jobId) {
        List<OpenQuestion> openQuestions = getJobOpenQuestions(jobId);

        if (openQuestions.isEmpty()) {
            return;
        }

        try {
            openQuestionService.closeJobOpenQuestions(jobId);
        } catch (Exception exception) {
            log.warn("Could not close the open questions of job {}: {}", jobId, getClassName(exception));
        }
    }

    private Optional<JobResumeId> fetchJobResumeId(String token) {
        if (approvalTokens.looksLikeSignedToken(token)) {
            return approvalTokens.resolveJobResumeId(token);
        }

        try {
            return Optional.of(JobResumeId.parse(token));
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    private static String getClassName(Exception exception) {
        Class<? extends Exception> exceptionClass = exception.getClass();

        return exceptionClass.getName();
    }

    private List<OpenQuestion> getJobOpenQuestions(long jobId) {
        try {
            return openQuestionService.getJobOpenQuestions(jobId);
        } catch (Exception exception) {
            log.warn("Could not look up the open questions of job {}: {}", jobId, getClassName(exception));

            return List.of();
        }
    }

    private boolean isAskedByAnySuspend(OpenQuestion openQuestion, Set<String> jobResumeIds) {
        return approvalTokens.resolveJobResumeId(openQuestion.getResumeId())
            .filter(jobResumeId -> jobResumeIds.stream()
                .anyMatch(jobResumeId::matches))
            .isPresent();
    }

    private boolean isAskedBySuspend(OpenQuestion openQuestion, JobResumeId jobResumeId) {
        return approvalTokens.resolveJobResumeId(openQuestion.getResumeId())
            .filter(jobResumeId::equals)
            .isPresent();
    }

    private static boolean isExpired(OpenQuestion openQuestion) {
        Instant expiresAt = openQuestion.getExpiresAt();

        return expiresAt.isBefore(Instant.now());
    }
}
