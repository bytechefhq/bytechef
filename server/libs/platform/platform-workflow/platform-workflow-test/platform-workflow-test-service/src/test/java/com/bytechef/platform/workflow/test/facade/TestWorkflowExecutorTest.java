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

package com.bytechef.platform.workflow.test.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.job.sync.executor.AwaitedJob;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TestWorkflowExecutorTest {

    private static final long ENVIRONMENT_ID = 10L;
    private static final long JOB_ID = 7L;
    private static final String WORKFLOW_ID = "workflow1";

    @Mock
    private ComponentDefinitionService componentDefinitionService;

    @Mock
    private ContextService contextService;

    @Mock
    private Evaluator evaluator;

    @Mock
    private JobService jobService;

    @Mock
    private JobSyncExecutor jobSyncExecutor;

    @Mock
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Mock
    private TaskExecutionService taskExecutionService;

    @Mock
    private TaskFileStorage taskFileStorage;

    @Mock
    private WorkflowNodeOutputFacade workflowNodeOutputFacade;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    private TestWorkflowExecutor testWorkflowExecutor;

    @BeforeEach
    void beforeEach() {
        testWorkflowExecutor = new TestWorkflowExecutorImpl(
            componentDefinitionService, contextService, evaluator, jobService, jobSyncExecutor,
            taskDispatcherDefinitionService, taskExecutionService, taskFileStorage, workflowService,
            workflowNodeOutputFacade, workflowTestConfigurationService, new InMemoryTaskStateFacade());
    }

    @Test
    void testExecuteSyncTimeLimitedStopsOnTimeout() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(
                WORKFLOW_ID,
                """
                    {"tasks": [{"name": "echo", "type": "testComponent/v1/echo", "parameters": {}}]}
                    """,
                Workflow.Format.JSON));

        Job stoppedJob = new Job();

        stoppedJob.setId(JOB_ID);
        stoppedJob.setStatus(Job.Status.STOPPED);
        stoppedJob.setWorkflowId(WORKFLOW_ID);

        TaskExecution completedTaskExecution = TaskExecution.builder()
            .id(1L)
            .jobId(JOB_ID)
            .status(TaskExecution.Status.COMPLETED)
            .workflowTask(new WorkflowTask(Map.of("name", "echo", "type", "testComponent/v1/echo")))
            .build();

        when(jobSyncExecutor.startJob(any())).thenReturn(JOB_ID);
        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(stoppedJob, true, Duration.ofSeconds(300)));
        when(jobService.getJob(JOB_ID)).thenReturn(stoppedJob);
        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(List.of(completedTaskExecution));
        when(componentDefinitionService.hasComponentDefinition(anyString(), any())).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition(anyString(), any()))
            .thenReturn(mock(ComponentDefinition.class));

        WorkflowTestRunDTO workflowTestRunDTO = testWorkflowExecutor.executeSync(
            WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(workflowTestRunDTO.jobId()).isEqualTo(JOB_ID);
        assertThat(workflowTestRunDTO.timedOut()).isTrue();
        assertThat(workflowTestRunDTO.timeLimitSeconds()).isEqualTo(300);
        assertThat(workflowTestRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.NONE);

        WorkflowTestExecutionDTO workflowTestExecutionDTO = workflowTestRunDTO.workflowTestExecution();

        JobDTO jobDTO = workflowTestExecutionDTO.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
        assertThat(jobDTO.outputs()).isEmpty();
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> assertThat(taskExecutionDTO.status())
                .isEqualTo(TaskExecution.Status.COMPLETED));

        verify(jobSyncExecutor, never()).awaitJob(anyLong(), anyBoolean(), any());
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testExecuteSyncTimeLimitedRefusesPausingStepWithoutStartingJob() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(
                WORKFLOW_ID,
                """
                    {"tasks": [{"name": "approve", "type": "approval/v1/requestApproval", "parameters": {}}]}
                    """,
                Workflow.Format.JSON));

        assertThatThrownBy(() -> testWorkflowExecutor.executeSync(WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, true))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'approve' (approval/v1/requestApproval)");

        verifyNoInteractions(jobSyncExecutor);
    }
}
