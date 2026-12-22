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

package com.bytechef.platform.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.Job.Retry;
import com.bytechef.atlas.execution.domain.Job.Webhook;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class PrincipalJobFacadeTest {

    private static final Map<String, String> VARIABLES = Map.of("API_URL", "https://api");

    private final ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
        ArgumentCaptor.forClass(JobParametersDTO.class);
    private JobFacade jobFacade;
    private JobService jobService;
    private PrincipalJobService principalJobService;
    private ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider;
    private WorkflowService workflowService;
    private WorkflowVariablesResolver workflowVariablesResolver;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void beforeEach() {
        jobFacade = mock(JobFacade.class);
        jobService = mock(JobService.class);
        principalJobService = mock(PrincipalJobService.class);
        workflowService = mock(WorkflowService.class);
        workflowVariablesResolver = mock(WorkflowVariablesResolver.class);
        workflowVariablesResolverObjectProvider = mock(ObjectProvider.class);

        when(workflowVariablesResolverObjectProvider.getIfAvailable()).thenReturn(workflowVariablesResolver);
        when(workflowVariablesResolver.resolveForJobPrincipal(5L, PlatformType.AUTOMATION)).thenReturn(VARIABLES);
    }

    @Test
    void testCreateJobSeedsVariablesAndKeepsTheOtherInputsAndFields() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO(
            "workflow", Map.of("name", "value"), Map.of("metadataKey", "metadataValue"));

        createPrincipalJobFacade().createJob(jobParametersDTO, 5L, PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), any(LongConsumer.class));

        JobParametersDTO seededJobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(seededJobParametersDTO.getInputs()).containsEntry("name", "value")
            .containsEntry(JobInputConstants.VARIABLES_INPUT, VARIABLES);
        assertThat(seededJobParametersDTO.getWorkflowId()).isEqualTo("workflow");
        assertThat(seededJobParametersDTO.getMetadata()).containsEntry("metadataKey", "metadataValue");
    }

    @Test
    void testCreateJobKeepsEveryOtherJobParameter() {
        List<Webhook> webhooks = List.of(new Webhook("job.status", "https://callback", new Retry(1, 2, 3, 4)));

        JobParametersDTO jobParametersDTO = new JobParametersDTO(
            "workflow", 7L, Map.of("name", "value"), "label", 3, webhooks, Map.of("metadataKey", "metadataValue"));

        createPrincipalJobFacade().createJob(jobParametersDTO, 5L, PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), any(LongConsumer.class));

        JobParametersDTO seededJobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(seededJobParametersDTO.getInputs()).isEqualTo(
            Map.of("name", "value", JobInputConstants.VARIABLES_INPUT, VARIABLES));
        assertThat(seededJobParametersDTO.getLabel()).isEqualTo("label");
        assertThat(seededJobParametersDTO.getMetadata()).isEqualTo(Map.of("metadataKey", "metadataValue"));
        assertThat(seededJobParametersDTO.getParentTaskExecutionId()).isEqualTo(7L);
        assertThat(seededJobParametersDTO.getPriority()).isEqualTo(3);
        assertThat(seededJobParametersDTO.getWebhooks()).isEqualTo(webhooks);
        assertThat(seededJobParametersDTO.getWorkflowId()).isEqualTo("workflow");
    }

    @Test
    void testNoJobIsCreatedWhenTheVariablesCannotBeResolved() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO("workflow");
        PrincipalJobFacade principalJobFacade = createPrincipalJobFacade();

        when(principalJobService.fetchJobPrincipalId(100L, PlatformType.AUTOMATION)).thenReturn(Optional.of(5L));
        when(workflowVariablesResolver.resolveForJobPrincipal(5L, PlatformType.AUTOMATION))
            .thenThrow(new IllegalStateException("unreadable"));

        assertThatThrownBy(() -> principalJobFacade.createJob(jobParametersDTO, 5L, PlatformType.AUTOMATION))
            .hasMessage("unreadable");
        assertThatThrownBy(
            () -> principalJobFacade.createPrincipalLinkedJob(jobParametersDTO, 5L, PlatformType.AUTOMATION))
                .hasMessage("unreadable");
        assertThatThrownBy(() -> principalJobFacade.createChildJob(100L, jobParametersDTO, PlatformType.AUTOMATION))
            .hasMessage("unreadable");
        assertThatThrownBy(() -> principalJobFacade.createSyncJob(jobParametersDTO, 5L, PlatformType.AUTOMATION))
            .hasMessage("unreadable");

        verifyNoInteractions(jobFacade, jobService);
    }

    @Test
    void testCallerSuppliedVarsInputIsReplacedNotMerged() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO(
            "workflow", Map.of(JobInputConstants.VARIABLES_INPUT, Map.of("INJECTED", "x", "API_URL", "spoofed")));

        createPrincipalJobFacade().createJob(jobParametersDTO, 5L, PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), any(LongConsumer.class));

        assertThat(jobParametersDTOArgumentCaptor.getValue()
            .getInputs()).containsEntry(JobInputConstants.VARIABLES_INPUT, VARIABLES);
    }

    @Test
    void testCreatePrincipalLinkedJobSeedsVariables() {
        createPrincipalJobFacade().createPrincipalLinkedJob(new JobParametersDTO("workflow"), 5L,
            PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), any(LongConsumer.class));

        assertThat(jobParametersDTOArgumentCaptor.getValue()
            .getInputs()).containsEntry(JobInputConstants.VARIABLES_INPUT, VARIABLES);
    }

    @Test
    void testCreateChildJobSeedsTheParentPrincipalVariables() {
        when(principalJobService.fetchJobPrincipalId(100L, PlatformType.AUTOMATION)).thenReturn(Optional.of(5L));

        createPrincipalJobFacade().createChildJob(
            100L, new JobParametersDTO("child", 7L, Map.of()), PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), any(LongConsumer.class));

        assertThat(jobParametersDTOArgumentCaptor.getValue()
            .getInputs()).containsEntry(JobInputConstants.VARIABLES_INPUT, VARIABLES);
    }

    @Test
    void testCreateChildJobWithoutPrincipalSeedsNoVariables() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO("child", 7L, Map.of());

        when(principalJobService.fetchJobPrincipalId(100L, PlatformType.AUTOMATION)).thenReturn(Optional.empty());

        createPrincipalJobFacade().createChildJob(100L, jobParametersDTO, PlatformType.AUTOMATION);

        verify(jobFacade).createJob(jobParametersDTO);
        verify(workflowVariablesResolver, never()).resolveForJobPrincipal(any(Long.class), any());
    }

    @Test
    void testCreateSyncJobSeedsVariables() {
        Workflow workflow = mock(Workflow.class);
        Job job = new Job();

        job.setId(3L);

        when(workflowService.getWorkflow("workflow")).thenReturn(workflow);
        when(jobService.create(any(JobParametersDTO.class), eq(workflow))).thenReturn(job);

        createPrincipalJobFacade().createSyncJob(new JobParametersDTO("workflow"), 5L, PlatformType.AUTOMATION);

        verify(jobService).create(jobParametersDTOArgumentCaptor.capture(), eq(workflow));

        assertThat(jobParametersDTOArgumentCaptor.getValue()
            .getInputs()).containsEntry(JobInputConstants.VARIABLES_INPUT, VARIABLES);
    }

    @Test
    void testWithoutAResolverTheParametersPassThroughUnchanged() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO("workflow", Map.of("name", "value"));

        when(workflowVariablesResolverObjectProvider.getIfAvailable()).thenReturn(null);

        createPrincipalJobFacade().createJob(jobParametersDTO, 5L, PlatformType.AUTOMATION);

        verify(jobFacade).createJob(eq(jobParametersDTO), any(LongConsumer.class));
    }

    private PrincipalJobFacadeImpl createPrincipalJobFacade() {
        return new PrincipalJobFacadeImpl(
            principalJobService, jobFacade, jobService, workflowService, workflowVariablesResolverObjectProvider);
    }
}
