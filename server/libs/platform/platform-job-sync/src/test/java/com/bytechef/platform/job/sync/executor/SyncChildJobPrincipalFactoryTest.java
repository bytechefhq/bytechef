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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory.ChildJobTarget;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class SyncChildJobPrincipalFactoryTest {

    private static final long CHILD_JOB_ID = 2L;
    private static final long PARENT_JOB_ID = 1L;
    private static final long PARENT_TASK_EXECUTION_ID = 10L;

    private final ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);
    private final ApplicationEventPublisher coordinatorEventPublisher = mock(ApplicationEventPublisher.class);
    private final JobService jobService = mock(JobService.class);
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private SyncChildJobPrincipalFactory syncChildJobPrincipalFactory;

    @BeforeEach
    void beforeEach() {
        when(workflowService.getWorkflow(any())).thenReturn(mock(Workflow.class));

        Job job = new Job();

        job.setId(CHILD_JOB_ID);

        when(jobService.create(any(), any())).thenReturn(job);
        when(jobService.getJob(PARENT_JOB_ID)).thenReturn(new Job());
        when(principalJobFacade.createSyncJob(any(), anyLong(), any())).thenReturn(job);

        syncChildJobPrincipalFactory = new SyncChildJobPrincipalFactory(
            childJobPrincipalFactory, mock(ContextService.class), coordinatorEventPublisher,
            new JobFacadeFactoryImpl(), jobService, () -> principalJobFacade, mock(TaskExecutionService.class),
            mock(TaskFileStorage.class), workflowService);
    }

    @Test
    void testCreateChildJobStartsTheDeployedVersionUnderItsPrincipal() {
        when(childJobPrincipalFactory.fetchPrincipalLinkedTarget(PARENT_JOB_ID, "latest"))
            .thenReturn(Optional.of(new ChildJobTarget(42L, "deployed")));

        long childJobId = syncChildJobPrincipalFactory.createChildJob(
            PARENT_JOB_ID, createJobParameters(Map.of(MetadataConstants.SYNC_EXECUTION, true)));

        assertThat(childJobId).isEqualTo(CHILD_JOB_ID);

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createSyncJob(
            jobParametersDTOArgumentCaptor.capture(), eq(42L), eq(PlatformType.AUTOMATION));

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("deployed");
        assertThat(jobParametersDTO.getParentTaskExecutionId()).isEqualTo(PARENT_TASK_EXECUTION_ID);
        assertThat(jobParametersDTO.getInputs()).isEqualTo(Map.of("text", "hi"));
        assertThat(jobParametersDTO.getMetadata()).isEqualTo(Map.of(MetadataConstants.SYNC_EXECUTION, true));

        verify(coordinatorEventPublisher).publishEvent(any(StartJobEvent.class));
        verify(childJobPrincipalFactory, never()).createChildJob(anyLong(), any());
    }

    @Test
    void testCreateChildJobStartsAnUnlinkedJobWhenTheCallerHasNoPrincipal() {
        when(childJobPrincipalFactory.fetchPrincipalLinkedTarget(PARENT_JOB_ID, "latest"))
            .thenReturn(Optional.empty());

        syncChildJobPrincipalFactory.createChildJob(PARENT_JOB_ID, createJobParameters(Map.of()));

        verify(jobService).create(any(), any());
        verify(coordinatorEventPublisher).publishEvent(any(StartJobEvent.class));
        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testCreateChildJobInTheEditorLooksUpNoPrincipal() {
        syncChildJobPrincipalFactory.createChildJob(
            PARENT_JOB_ID, createJobParameters(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        verify(jobService).create(any(), any());
        verifyNoInteractions(childJobPrincipalFactory, principalJobFacade);
    }

    @Test
    void testCreateChildJobInTheEditorPassesTheVariablesOfTheParent() {
        Map<String, String> variables = Map.of("REGION", "eu");

        Job parentJob = new Job();

        parentJob.setInputs(Map.of(JobInputConstants.VARIABLES_INPUT, variables, "parentInput", "value"));

        when(jobService.getJob(PARENT_JOB_ID)).thenReturn(parentJob);

        syncChildJobPrincipalFactory.createChildJob(
            PARENT_JOB_ID, createJobParameters(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobService).create(jobParametersDTOArgumentCaptor.capture(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getInputs())
            .isEqualTo(Map.of("text", "hi", JobInputConstants.VARIABLES_INPUT, variables));
        assertThat(jobParametersDTO.getParentTaskExecutionId()).isEqualTo(PARENT_TASK_EXECUTION_ID);
    }

    private static JobParametersDTO createJobParameters(Map<String, Object> metadata) {
        return new JobParametersDTO(
            "latest", PARENT_TASK_EXECUTION_ID, Map.of("text", "hi"), null, null, List.of(), metadata);
    }
}
