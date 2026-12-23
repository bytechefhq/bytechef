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

package com.bytechef.platform.job.sync.executor;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
public class SyncChildJobPrincipalFactory implements ChildJobPrincipalFactory {

    private final ChildJobPrincipalFactory childJobPrincipalFactory;
    private final ContextService contextService;
    private final ApplicationEventPublisher coordinatorEventPublisher;
    private final JobFacadeFactory jobFacadeFactory;
    private final JobService jobService;
    private final Supplier<PrincipalJobFacade> principalJobFacadeSupplier;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public SyncChildJobPrincipalFactory(
        ChildJobPrincipalFactory childJobPrincipalFactory, ContextService contextService,
        ApplicationEventPublisher coordinatorEventPublisher, JobFacadeFactory jobFacadeFactory, JobService jobService,
        Supplier<PrincipalJobFacade> principalJobFacadeSupplier, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage, WorkflowService workflowService) {

        this.childJobPrincipalFactory = childJobPrincipalFactory;
        this.contextService = contextService;
        this.coordinatorEventPublisher = coordinatorEventPublisher;
        this.jobFacadeFactory = jobFacadeFactory;
        this.jobService = jobService;
        this.principalJobFacadeSupplier = principalJobFacadeSupplier;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.workflowService = workflowService;
    }

    @Override
    public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
        Optional<ChildJobTarget> childJobTargetOptional = fetchChildJobTarget(parentJobId, jobParametersDTO);

        if (childJobTargetOptional.isEmpty()) {
            JobFacade jobFacade = createJobFacade(jobService);

            return jobFacade.createJob(
                ChildJobVariables.withParentVariables(jobService.getJob(parentJobId), jobParametersDTO));
        }

        ChildJobTarget childJobTarget = childJobTargetOptional.get();
        PrincipalJobFacade principalJobFacade = principalJobFacadeSupplier.get();

        JobFacade jobFacade = createJobFacade(
            new JobServiceWrapper(
                childJobParametersDTO -> principalJobFacade.createSyncJob(
                    childJobParametersDTO, childJobTarget.jobPrincipalId(), PlatformType.AUTOMATION)));

        return jobFacade.createJob(withWorkflowId(jobParametersDTO, childJobTarget.workflowId()));
    }

    @Override
    public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
        return childJobPrincipalFactory.createPrincipalLinkedJob(referenceJobId, jobParametersDTO);
    }

    @Override
    public Optional<ChildJobTarget> fetchPrincipalLinkedTarget(long referenceJobId, String workflowId) {
        return childJobPrincipalFactory.fetchPrincipalLinkedTarget(referenceJobId, workflowId);
    }

    private JobFacade createJobFacade(JobService jobService) {
        return jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, jobService, taskExecutionService, taskFileStorage,
            workflowService);
    }

    private Optional<ChildJobTarget> fetchChildJobTarget(long parentJobId, JobParametersDTO jobParametersDTO) {
        Map<String, ?> metadata = jobParametersDTO.getMetadata();

        if (Boolean.TRUE.equals(metadata.get(MetadataConstants.EDITOR_ENVIRONMENT))) {
            return Optional.empty();
        }

        return childJobPrincipalFactory.fetchPrincipalLinkedTarget(parentJobId, jobParametersDTO.getWorkflowId());
    }

    private static JobParametersDTO withWorkflowId(JobParametersDTO jobParametersDTO, String workflowId) {
        return new JobParametersDTO(
            workflowId, jobParametersDTO.getParentTaskExecutionId(), jobParametersDTO.getInputs(),
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(),
            jobParametersDTO.getMetadata());
    }
}
