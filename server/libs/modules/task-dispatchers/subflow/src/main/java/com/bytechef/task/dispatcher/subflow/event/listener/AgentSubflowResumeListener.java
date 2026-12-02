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

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Hands the end of a sub-workflow job that an agent launched back to that agent: a child of a batch is recorded in the
 * agent's batch ledger, which resumes the agent once the whole batch has finished; a legacy child without a request id
 * resumes the agent at once.
 *
 * @author Ivica Cardic
 */
public class AgentSubflowResumeListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(AgentSubflowResumeListener.class);

    private final AgentJobResumer agentJobResumer;
    private final JobService jobService;

    @SuppressFBWarnings("EI2")
    public AgentSubflowResumeListener(
        ApplicationEventPublisher eventPublisher, JobFacade jobFacade, JobService jobService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        this(
            new AgentJobResumer(
                new AgentJobFailer(eventPublisher, jobService), jobFacade, jobService,
                new SubflowOutcomeReader(jobService, taskExecutionService, taskFileStorage)),
            jobService);
    }

    @SuppressFBWarnings("EI2")
    AgentSubflowResumeListener(AgentJobResumer agentJobResumer, JobService jobService) {
        this.agentJobResumer = agentJobResumer;
        this.jobService = jobService;
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (!(applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent)) {
            return;
        }

        Job.Status status = jobStatusApplicationEvent.getStatus();

        if (status != Job.Status.COMPLETED && status != Job.Status.FAILED && status != Job.Status.CANCELLED &&
            status != Job.Status.STOPPED) {

            return;
        }

        if (status == Job.Status.STOPPED && jobStatusApplicationEvent.isSuspended()) {
            return;
        }

        Job subflowJob = jobService.getJob(jobStatusApplicationEvent.getJobId());

        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(subflowJob.getMetadata());

        if (agentSubflowLinkOptional.isEmpty()) {
            return;
        }

        AgentSubflowLink agentSubflowLink = agentSubflowLinkOptional.get();

        long agentJobId = agentSubflowLink.agentJobId();

        boolean recorded;

        try {
            recorded = agentJobResumer.record(
                agentJobId, agentSubflowLink.agentJobResumeId(), agentSubflowLink.requestId(), subflowJob.getId(),
                status, null);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to hand sub-workflow job {} {} (request {}) back to agent job {}", subflowJob.getId(), status,
                agentSubflowLink.requestId(), agentJobId, exception);

            return;
        }

        if (recorded && log.isDebugEnabled()) {
            log.debug(
                "Handed sub-workflow job {} {} back to agent job {}", subflowJob.getId(), status, agentJobId);
        }
    }
}
