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

package com.bytechef.task.dispatcher.agentsubflow.event.listener;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.SubflowJobStopper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Stops the workflows an agent called when the agent is stopped while it waits for them. A stop that reached the
 * coordinator closes the wait of the agent, but does not know its called workflows.
 *
 * @author Ivica Cardic
 */
public class StoppedAgentApplicationEventListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(StoppedAgentApplicationEventListener.class);

    private final JobService jobService;
    private final SubflowJobStopper subflowJobStopper;

    @SuppressFBWarnings("EI2")
    public StoppedAgentApplicationEventListener(
        JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService) {

        this.jobService = jobService;
        this.subflowJobStopper = new SubflowJobStopper(jobFacade, jobResumeFacadeProvider, jobService);
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent) ||
            jobStatusApplicationEvent.getStatus() != Job.Status.STOPPED) {

            return;
        }

        long agentJobId = jobStatusApplicationEvent.getJobId();

        try {
            List<Long> childJobIds = jobStatusApplicationEvent.fetchJobStoppedWhileWaiting()
                .or(() -> jobService.fetchJob(agentJobId))
                .filter(JobSuspends::isStoppedWhileWaiting)
                .map(JobSuspends::fetchRunningSubflowJobIds)
                .orElse(List.of());

            for (long childJobId : childJobIds) {
                subflowJobStopper.stop(agentJobId, childJobId);
            }
        } catch (RuntimeException exception) {
            log.error("Failed to stop the sub-workflows of stopped agent job {}", agentJobId, exception);
        }
    }
}
