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

package com.bytechef.platform.workflow.test.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.constant.JobInputConstants;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class TestChildJobPrincipalFactoryTest {

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobService jobService = mock(JobService.class);
    private final TestChildJobPrincipalFactory testChildJobPrincipalFactory = new TestChildJobPrincipalFactory(
        jobFacade, jobService);

    @BeforeEach
    void beforeEach() {
        when(jobFacade.createJob(any(JobParametersDTO.class))).thenReturn(9L);
    }

    @Test
    void testCreateChildJobGivesTheChildTheParentVariables() {
        mockParentJob(Map.of("trigger_1", "value", JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x")));

        long childJobId = testChildJobPrincipalFactory.createChildJob(
            1L, new JobParametersDTO("child", 5L, Map.of("inputs", Map.of("name", "a"))));

        assertThat(childJobId).isEqualTo(9L);

        JobParametersDTO jobParametersDTO = captureCreatedJob();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("child");
        assertThat(jobParametersDTO.getParentTaskExecutionId()).isEqualTo(5L);
        assertThat(jobParametersDTO.getInputs())
            .containsEntry("inputs", Map.of("name", "a"))
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x"))
            .doesNotContainKey("trigger_1");
    }

    @Test
    void testCreatePrincipalLinkedJobGivesTheJobTheReferenceJobVariables() {
        mockParentJob(Map.of(JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x")));

        testChildJobPrincipalFactory.createPrincipalLinkedJob(1L, new JobParametersDTO("child", Map.of()));

        assertThat(captureCreatedJob().getInputs())
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("API_URL", "https://x"));
    }

    @Test
    void testCreateChildJobWithoutParentVariablesKeepsTheGivenParameters() {
        mockParentJob(Map.of("trigger_1", "value"));

        JobParametersDTO jobParametersDTO = new JobParametersDTO("child", Map.of("inputs", Map.of()));

        testChildJobPrincipalFactory.createChildJob(1L, jobParametersDTO);

        verify(jobFacade).createJob(jobParametersDTO);
    }

    private JobParametersDTO captureCreatedJob() {
        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor = ArgumentCaptor.forClass(
            JobParametersDTO.class);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture());

        return jobParametersDTOArgumentCaptor.getValue();
    }

    private void mockParentJob(Map<String, ?> inputs) {
        Job parentJob = new Job(1L);

        parentJob.setInputs(inputs);

        when(jobService.getJob(1L)).thenReturn(parentJob);
    }
}
