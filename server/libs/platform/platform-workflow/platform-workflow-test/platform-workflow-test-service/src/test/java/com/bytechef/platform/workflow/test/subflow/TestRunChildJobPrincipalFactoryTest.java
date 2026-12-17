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

package com.bytechef.platform.workflow.test.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class TestRunChildJobPrincipalFactoryTest {

    private static final long AGENT_JOB_ID = 1L;
    private static final long CHILD_JOB_ID = 2L;
    private static final long SUSPENDED_TASK_EXECUTION_ID = 7L;

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobService jobService = mock(JobService.class);
    private final TestRunChildJobPrincipalFactory testRunChildJobPrincipalFactory =
        new TestRunChildJobPrincipalFactory(jobFacade, jobService);

    @Test
    void testAgentChildBelongsToTheRunOfItsAgent() {
        mockAgentJob(
            Map.of(
                MetadataConstants.EDITOR_ENVIRONMENT, true, MetadataConstants.PAUSABLE_TEST_RUN, true,
                MetadataConstants.SYNC_EXECUTION, true, MetadataConstants.TASK_EXECUTION_RESUME_ID,
                SUSPENDED_TASK_EXECUTION_ID, MetadataConstants.TEST_RUN_ENVIRONMENT_ID, 3L));

        JobParametersDTO childJobParametersDTO = createPrincipalLinkedJob();

        assertThat(childJobParametersDTO.getWorkflowId()).isEqualTo("workflow-1");
        assertThat(childJobParametersDTO.getParentTaskExecutionId()).isEqualTo(SUSPENDED_TASK_EXECUTION_ID);
        assertThat(childJobParametersDTO.getInputs()).isEqualTo(Map.of("newWorkflowCall", Map.of("amount", 5)));
        assertThat(childJobParametersDTO.getMetadata()).isEqualTo(
            Map.of(
                "link", "kept", MetadataConstants.EDITOR_ENVIRONMENT, true, MetadataConstants.PAUSABLE_TEST_RUN, true,
                MetadataConstants.SYNC_EXECUTION, true, MetadataConstants.TEST_RUN_ENVIRONMENT_ID, 3L,
                MetadataConstants.TEST_RUN_ROOT_JOB_ID, AGENT_JOB_ID));
    }

    @Test
    void testAgentChildOfACalledWorkflowKeepsTheRootOfTheRun() {
        mockAgentJob(
            Map.of(
                MetadataConstants.PAUSABLE_TEST_RUN, true, MetadataConstants.TASK_EXECUTION_RESUME_ID,
                SUSPENDED_TASK_EXECUTION_ID, MetadataConstants.TEST_RUN_ROOT_JOB_ID, 99L));

        Map<String, ?> metadata = createPrincipalLinkedJob().getMetadata();

        assertThat(metadata.get(MetadataConstants.TEST_RUN_ROOT_JOB_ID)).isEqualTo(99L);
    }

    @Test
    void testAgentChildNeedsTheSuspendedTaskOfItsAgent() {
        mockAgentJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThatThrownBy(this::createPrincipalLinkedJob).hasMessageContaining("Agent job 1");

        verify(jobFacade, never()).createJob(any());
    }

    @Test
    void testAgentChildGetsTheVariablesOfItsAgent() {
        mockAgentJob(
            Map.of(MetadataConstants.TASK_EXECUTION_RESUME_ID, SUSPENDED_TASK_EXECUTION_ID),
            Map.of("trigger_1", "value", JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x")));

        assertThat(createPrincipalLinkedJob().getInputs()).isEqualTo(
            Map.of(
                "newWorkflowCall", Map.of("amount", 5), JobInputConstants.VARIABLES_INPUT,
                Map.of("API_URL", "https://x")));
    }

    @Test
    void testChildJobGetsTheVariablesOfItsParent() {
        mockAgentJob(
            Map.of(),
            Map.of("trigger_1", "value", JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x")));

        when(jobFacade.createJob(any())).thenReturn(CHILD_JOB_ID);

        long childJobId = testRunChildJobPrincipalFactory.createChildJob(
            AGENT_JOB_ID, new JobParametersDTO("child", 5L, Map.of("inputs", Map.of("name", "a"))));

        assertThat(childJobId).isEqualTo(CHILD_JOB_ID);

        JobParametersDTO childJobParametersDTO = captureCreatedJob();

        assertThat(childJobParametersDTO.getWorkflowId()).isEqualTo("child");
        assertThat(childJobParametersDTO.getParentTaskExecutionId()).isEqualTo(5L);
        assertThat(childJobParametersDTO.getInputs()).isEqualTo(
            Map.of(
                "inputs", Map.of("name", "a"), JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x")));
    }

    @Test
    void testChildJobIsCreatedAsRequested() {
        mockAgentJob(Map.of());

        JobParametersDTO jobParametersDTO = createJobParametersDTO();

        when(jobFacade.createJob(jobParametersDTO)).thenReturn(CHILD_JOB_ID);

        assertThat(testRunChildJobPrincipalFactory.createChildJob(AGENT_JOB_ID, jobParametersDTO))
            .isEqualTo(CHILD_JOB_ID);
    }

    private static JobParametersDTO createJobParametersDTO() {
        return new JobParametersDTO(
            "workflow-1", null, Map.of("newWorkflowCall", Map.of("amount", 5)), null, null, List.of(),
            Map.of("link", "kept"));
    }

    private JobParametersDTO createPrincipalLinkedJob() {
        when(jobFacade.createJob(any())).thenReturn(CHILD_JOB_ID);

        assertThat(testRunChildJobPrincipalFactory.createPrincipalLinkedJob(AGENT_JOB_ID, createJobParametersDTO()))
            .isEqualTo(CHILD_JOB_ID);

        return captureCreatedJob();
    }

    private JobParametersDTO captureCreatedJob() {
        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobFacade).createJob(jobParametersArgumentCaptor.capture());

        return jobParametersArgumentCaptor.getValue();
    }

    private void mockAgentJob(Map<String, ?> metadata) {
        mockAgentJob(metadata, Map.of());
    }

    private void mockAgentJob(Map<String, ?> metadata, Map<String, ?> inputs) {
        Map<String, Object> jobMetadata = new HashMap<>(metadata);

        jobMetadata.put(MetadataConstants.JOB_RESUME_ID, "agent-resume-id");

        Job agentJob = new Job();

        agentJob.setId(AGENT_JOB_ID);
        agentJob.setInputs(inputs);
        agentJob.setMetadata(jobMetadata);

        when(jobService.getJob(AGENT_JOB_ID)).thenReturn(agentJob);
    }
}
