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

package com.bytechef.platform.workflow.task.dispatcher.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
class SubflowChildJobLauncherIntTest {

    private static final String CHILD_WORKFLOW = "subflow-child-job-launcher-child";
    private static final String PARENT_WORKFLOW = "subflow-child-job-launcher-parent";
    private static final String TRIGGER_NAME = "newWorkflowCall";

    private final List<Long> childJobIds = new CopyOnWriteArrayList<>();
    private ChildJobPrincipalFactory childJobPrincipalFactory;
    private JobFacade jobFacade;
    private JobService jobService;
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, new JsonMapper()));
        taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

        jobFacade = new JobFacadeImpl(
            event -> {}, new ContextServiceImpl(new InMemoryContextRepository()), jobService, taskExecutionService,
            taskFileStorage, workflowService);

        childJobPrincipalFactory = new RecordingChildJobPrincipalFactory(jobFacade, childJobIds);
    }

    @Test
    void testLaunchCreatesAChildJobWithTheInputsUnderTheTriggerNameLinkedToTheParentTask() {
        Job parentJob = createParentJob(Map.of("custom", "kept"));
        TaskExecution taskExecution = createTaskExecution(parentJob);

        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, parentJob, taskExecution,
            new Subflow(encodeWorkflowId(CHILD_WORKFLOW), TRIGGER_NAME), Map.of("message", "hello"));

        assertThat(childJobIds).hasSize(1);

        Job childJob = jobService.getJob(childJobIds.getFirst());

        assertThat(childJob.getWorkflowId()).isEqualTo(encodeWorkflowId(CHILD_WORKFLOW));
        assertThat(childJob.getParentTaskExecutionId()).isEqualTo(taskExecution.getId());

        Map<String, Object> childInputs = new HashMap<>(childJob.getInputs());

        assertThat(childInputs)
            .containsEntry(TRIGGER_NAME, Map.of("message", "hello"))
            .containsEntry(JobInputConstants.TRIGGER_NAME_INPUT, TRIGGER_NAME);

        Map<String, Object> childMetadata = new HashMap<>(childJob.getMetadata());

        assertThat(childMetadata).containsEntry("custom", "kept");
    }

    @Test
    void testLaunchLeavesTheParentAgentLinksOffTheChildJob() {
        Map<String, Object> metadata = new HashMap<>();

        for (String agentLinkKey : SubflowRequestConstants.AGENT_LINK_KEYS) {
            metadata.put(agentLinkKey, "parent-link");
        }

        Job parentJob = createParentJob(metadata);

        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, parentJob, createTaskExecution(parentJob),
            new Subflow(encodeWorkflowId(CHILD_WORKFLOW), TRIGGER_NAME), Map.of());

        Job childJob = jobService.getJob(childJobIds.getFirst());

        Map<String, Object> childMetadata = new HashMap<>(childJob.getMetadata());

        assertThat(childMetadata)
            .doesNotContainKeys(SubflowRequestConstants.AGENT_LINK_KEYS.toArray(String[]::new));
    }

    @Test
    void testLaunchFromAPausableTestRunLinksEveryChildJobToTheRootJob() {
        Job rootJob = createParentJob(
            Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true, MetadataConstants.PAUSABLE_TEST_RUN, true));

        Job childJob = launchChildJob(rootJob);
        Job grandchildJob = launchChildJob(childJob);

        for (Job job : List.of(childJob, grandchildJob)) {
            assertThat(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)).isEqualTo(true);
            assertThat(job.getMetadata(MetadataConstants.TEST_RUN_ROOT_JOB_ID))
                .isInstanceOfSatisfying(
                    Number.class, rootJobId -> assertThat(rootJobId.longValue()).isEqualTo(rootJob.getId()));
        }
    }

    @Test
    void testLaunchFromAStreamedRunTellsEveryChildJobWhichRunIsStreamed() {
        Job rootJob = createParentJob(Map.of(MetadataConstants.STREAMED_EXECUTION, true));

        Job childJob = launchChildJob(rootJob);
        Job grandchildJob = launchChildJob(childJob);

        for (Job job : List.of(childJob, grandchildJob)) {
            assertThat(job.getMetadata(MetadataConstants.STREAM_JOB_ID))
                .isInstanceOfSatisfying(
                    Number.class, streamJobId -> assertThat(streamJobId.longValue()).isEqualTo(rootJob.getId()));
        }
    }

    @Test
    void testLaunchFromARunThatIsNotStreamedNamesNoStreamedRun() {
        Job childJob = launchChildJob(createParentJob(Map.of()));

        assertThat(childJob.getMetadata()).doesNotContainKey(MetadataConstants.STREAM_JOB_ID);
    }

    @Test
    void testLaunchFromAPausedTestRunLeavesTheSuspendOfTheParentOffTheChildJob() {
        Job childJob = launchChildJob(
            createParentJob(
                Map.of(
                    MetadataConstants.EDITOR_ENVIRONMENT, true, MetadataConstants.PAUSABLE_TEST_RUN, true,
                    MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.TASK_EXECUTION_RESUME_ID, 7,
                    MetadataConstants.QUEUED_SUSPENDS, List.of(), MetadataConstants.APPROVAL_RESUME, false)));

        assertThat(childJob.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)).isEqualTo(true);
        assertThat(childJob.getMetadata())
            .doesNotContainKeys(
                MetadataConstants.JOB_RESUME_ID, MetadataConstants.TASK_EXECUTION_RESUME_ID,
                MetadataConstants.QUEUED_SUSPENDS, MetadataConstants.APPROVAL_RESUME);
    }

    @Test
    void testLaunchFromAPausedRunLeavesItsWaitingStateOffTheChildJob() {
        Job childJob = launchChildJob(
            createParentJob(
                Map.of(
                    MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.TASK_EXECUTION_RESUME_ID, 7,
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, "resume-0", MetadataConstants.CONSUMED_APPROVAL_IDS,
                    List.of("approval-0"), MetadataConstants.LAST_RESUMED_TASK_EXECUTION_ID, 6,
                    SuspendedJobs.WAIT_FOR_APPROVAL, true, MetadataConstants.RESTARTED_BY, "user-1")));

        assertThat(childJob.getMetadata())
            .doesNotContainKeys(
                MetadataConstants.JOB_RESUME_ID, MetadataConstants.TASK_EXECUTION_RESUME_ID,
                MetadataConstants.CONSUMED_JOB_RESUME_ID, MetadataConstants.CONSUMED_APPROVAL_IDS,
                MetadataConstants.LAST_RESUMED_TASK_EXECUTION_ID, SuspendedJobs.WAIT_FOR_APPROVAL);
        assertThat(childJob.getMetadata(MetadataConstants.RESTARTED_BY)).isEqualTo("user-1");
    }

    @Test
    void testLaunchFromARunThatCannotPauseSetsNoRootJob() {
        Job childJob = launchChildJob(createParentJob(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        assertThat(childJob.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)).isNull();
        assertThat(childJob.getMetadata(MetadataConstants.TEST_RUN_ROOT_JOB_ID)).isNull();
    }

    @Test
    void testLaunchLeavesTheTestRunWorkflowIdOffTheChildJob() {
        Job parentJob = createParentJob(
            Map.of(MetadataConstants.TEST_RUN_WORKFLOW_ID, "workflow1", MetadataConstants.TEST_RUN_ENVIRONMENT_ID, 1L));

        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, parentJob, createTaskExecution(parentJob),
            new Subflow(encodeWorkflowId(CHILD_WORKFLOW), TRIGGER_NAME), Map.of());

        Job childJob = jobService.getJob(childJobIds.getFirst());

        assertThat(childJob.getMetadata(MetadataConstants.TEST_RUN_WORKFLOW_ID)).isNull();
        assertThat(childJob.getMetadata(MetadataConstants.TEST_RUN_ENVIRONMENT_ID))
            .isInstanceOfSatisfying(
                Number.class, environmentId -> assertThat(environmentId.longValue()).isEqualTo(1L));
    }

    @Test
    void testLaunchThrowsWithoutCreatingAJobWhenTheSubflowWorkflowIdIsEmpty() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(parentJob);
        Subflow subflow = new Subflow("", TRIGGER_NAME);

        assertThatThrownBy(
            () -> SubflowChildJobLauncher.launch(
                childJobPrincipalFactory, parentJob, taskExecution, subflow, Map.of("message", "hello")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("empty workflow ID");

        assertThat(childJobIds).isEmpty();
    }

    private Job launchChildJob(Job parentJob) {
        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, parentJob, createTaskExecution(parentJob),
            new Subflow(encodeWorkflowId(CHILD_WORKFLOW), TRIGGER_NAME), Map.of());

        return jobService.getJob(childJobIds.getLast());
    }

    private Job createParentJob(Map<String, ?> metadata) {
        long parentJobId = jobFacade.createJob(
            new JobParametersDTO(encodeWorkflowId(PARENT_WORKFLOW), Map.of(), metadata));

        return jobService.getJob(parentJobId);
    }

    private TaskExecution createTaskExecution(Job parentJob) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(parentJob.getId())
            .workflowTask(new WorkflowTask(Map.of("name", "callChild", "type", "subflow/v1")))
            .build();

        return taskExecutionService.create(taskExecution);
    }

    private static String encodeWorkflowId(String workflowName) {
        return EncodingUtils.base64EncodeToString(workflowName.getBytes(StandardCharsets.UTF_8));
    }

    private static final class RecordingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        private final List<Long> childJobIds;
        private final JobFacade jobFacade;

        private RecordingChildJobPrincipalFactory(JobFacade jobFacade, List<Long> childJobIds) {
            this.childJobIds = childJobIds;
            this.jobFacade = jobFacade;
        }

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            long childJobId = jobFacade.createJob(jobParametersDTO);

            childJobIds.add(childJobId);

            return childJobId;
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            throw new UnsupportedOperationException();
        }
    }
}
