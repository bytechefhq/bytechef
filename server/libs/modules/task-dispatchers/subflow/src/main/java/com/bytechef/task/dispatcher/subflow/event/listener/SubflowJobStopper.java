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

package com.bytechef.task.dispatcher.subflow.event.listener;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Stops a sub-workflow job of an agent that no longer waits on it, by the path the child's state needs, as
 * {@link JobResumeFacade#cancelSubflowWait} does for the children of a cancelled job: a child stopped on any suspend
 * whose resume id is unspent (an approval, its own sub-workflows, or a plain suspend such as a wait) is cancelled
 * through {@link JobResumeFacade#cancelSuspendedJob} (which cascades to its own children), a running one gets a stop,
 * an ended one is left. The cancel goes first and checks the child's state in its own transaction, so a child that
 * suspends while it is being stopped is still cancelled rather than sent a stop it cannot take.
 * <p>
 * A resume of the child can race its cancel: the cancel then loses the versioned update. The child is read again and
 * the cancel or stop is retried a bounded number of times, so the cancel is not lost.
 *
 * @author Ivica Cardic
 */
class SubflowJobStopper {

    private static final Logger log = LoggerFactory.getLogger(SubflowJobStopper.class);

    private final JobFacade jobFacade;
    private final ObjectProvider<JobResumeFacade> jobResumeFacadeProvider;
    private final JobService jobService;

    @SuppressFBWarnings("EI2")
    SubflowJobStopper(
        JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService) {

        this.jobFacade = jobFacade;
        this.jobResumeFacadeProvider = jobResumeFacadeProvider;
        this.jobService = jobService;
    }

    /**
     * Stops the child job. It never throws, so one child that cannot be stopped does not keep its siblings running.
     */
    void stop(long agentJobId, long childJobId) {
        AtomicInteger attemptCount = new AtomicInteger();
        AtomicReference<OptimisticLockingFailureException> lastExceptionReference = new AtomicReference<>();

        try {
            boolean stopped = VersionedWriteRetries.retry(
                () -> "stopping sub-workflow job " + childJobId + " of agent job " + agentJobId, attempt -> {
                    attemptCount.set(attempt);

                    try {
                        stopOnce(agentJobId, childJobId);

                        return true;
                    } catch (OptimisticLockingFailureException exception) {
                        lastExceptionReference.set(exception);

                        return false;
                    }
                });

            if (!stopped && attemptCount.get() == VersionedWriteRetries.MAX_ATTEMPTS) {
                log.warn(
                    "Sub-workflow job {} of agent job {} kept changing while it was stopped; gave up after {} attempts",
                    childJobId, agentJobId, attemptCount.get(), lastExceptionReference.get());
            }
        } catch (RuntimeException exception) {
            log.error("Failed to stop sub-workflow job {} of agent job {}", childJobId, agentJobId, exception);
        }
    }

    private void stopOnce(long agentJobId, long childJobId) {
        JobResumeFacade jobResumeFacade = jobResumeFacadeProvider.getIfAvailable();

        if (jobResumeFacade != null && cancelSuspendedJob(jobResumeFacade, childJobId)) {
            return;
        }

        Job childJob = jobService.getJob(childJobId);

        Job.Status childJobStatus = childJob.getStatus();

        if (childJobStatus == Job.Status.CREATED || childJobStatus == Job.Status.STARTED) {
            log.info("Stopping sub-workflow job {} of agent job {}", childJobId, agentJobId);

            jobFacade.stopJob(childJobId);
        } else if (jobResumeFacade == null && SuspendedJobs.isSuspended(childJob)) {
            log.warn(
                "Sub-workflow job {} of agent job {} is suspended and cannot be cancelled here (no JobResumeFacade)",
                childJobId, agentJobId);
        }
    }

    private static boolean cancelSuspendedJob(JobResumeFacade jobResumeFacade, long childJobId) {
        try {
            return jobResumeFacade.cancelSuspendedJob(childJobId);
        } catch (UnsupportedOperationException exception) {
            log.warn("This node cannot cancel suspended sub-workflow job {}; sending it a stop instead", childJobId);

            return false;
        }
    }
}
