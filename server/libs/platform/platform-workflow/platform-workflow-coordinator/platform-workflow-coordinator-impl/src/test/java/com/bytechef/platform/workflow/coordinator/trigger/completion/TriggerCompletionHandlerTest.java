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

package com.bytechef.platform.workflow.coordinator.trigger.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TriggerCompletionHandlerTest {

    private static final String TRIGGER_NAME = "trigger1";
    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID =
        WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "workflow-uuid", TRIGGER_NAME);

    @Mock
    private FileEntry fileEntry;

    @Mock
    private JobPrincipalAccessor jobPrincipalAccessor;

    @Mock
    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;

    @Mock
    private PrincipalJobFacade principalJobFacade;

    @Mock
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @Mock
    private TriggerExecution triggerExecution;

    @Mock
    private TriggerExecutionService triggerExecutionService;

    @Mock
    private TriggerFileStorage triggerFileStorage;

    @Mock
    private TriggerStateFacade triggerStateFacade;

    private TriggerCompletionHandler triggerCompletionHandler;

    @BeforeEach
    void setUp() {
        triggerCompletionHandler = new TriggerCompletionHandler(
            jobPrincipalAccessorRegistry, principalJobFacade, triggerDeliveryFacade, triggerExecutionService,
            triggerFileStorage, triggerStateFacade);

        when(triggerExecution.getId()).thenReturn(1L);
        lenient().when(triggerExecution.getWorkflowExecutionId())
            .thenReturn(WORKFLOW_EXECUTION_ID);

        lenient().when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        lenient().doReturn(Map.of("existingKey", "existingValue"))
            .when(jobPrincipalAccessor)
            .getInputMap(1L, "workflow-uuid");
        lenient().when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenReturn("workflow-id");
        lenient().doReturn(Map.of("metaKey", "metaValue"))
            .when(jobPrincipalAccessor)
            .getMetadataMap(1L);
    }

    @Test
    void testHandleNullOutputCreatesSingleJobWithEmptyMap() {
        stubName();
        when(triggerExecution.getOutput()).thenReturn(null);
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        List<JobParametersDTO> jobParametersDTOs = captureCreatedJobs(1);

        assertEquals(Map.of(), jobParametersDTOs.get(0)
            .getInputs()
            .get(TRIGGER_NAME));
    }

    @Test
    void testHandleDeserializedNullOutputCreatesSingleJobWithEmptyMap() {
        stubName();
        stubOutput(null);
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        List<JobParametersDTO> jobParametersDTOs = captureCreatedJobs(1);

        assertEquals(Map.of(), jobParametersDTOs.get(0)
            .getInputs()
            .get(TRIGGER_NAME));
    }

    @Test
    void testHandleNonBatchCollectionFansOutJobPerElement() {
        stubName();
        stubOutput(List.of("first", "second"));
        when(triggerExecution.isBatch()).thenReturn(false);
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        List<JobParametersDTO> jobParametersDTOs = captureCreatedJobs(2);

        assertEquals("first", triggerValue(jobParametersDTOs.get(0)));
        assertEquals("second", triggerValue(jobParametersDTOs.get(1)));
    }

    @Test
    void testHandleNonBatchNonCollectionCreatesSingleJob() {
        stubName();
        stubOutput("singleValue");
        when(triggerExecution.isBatch()).thenReturn(false);
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        List<JobParametersDTO> jobParametersDTOs = captureCreatedJobs(1);

        assertEquals("singleValue", triggerValue(jobParametersDTOs.get(0)));
        assertEquals("existingValue", jobParametersDTOs.get(0)
            .getInputs()
            .get("existingKey"));
    }

    @Test
    void testHandleBatchCollectionCreatesSingleJobWithWholeCollection() {
        List<String> output = List.of("first", "second");

        stubName();
        stubOutput(output);
        when(triggerExecution.isBatch()).thenReturn(true);
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        List<JobParametersDTO> jobParametersDTOs = captureCreatedJobs(1);

        assertEquals(output, triggerValue(jobParametersDTOs.get(0)));
    }

    @Test
    void testHandleBatchEmptyCollectionCreatesNoJob() {
        stubOutput(List.of());
        when(triggerExecution.isBatch()).thenReturn(true);

        triggerCompletionHandler.handle(triggerExecution);

        verify(principalJobFacade, never()).createJob(any(), eq(1L), eq(PlatformType.AUTOMATION));
    }

    @Test
    void testHandleBatchNonCollectionCreatesNoJob() {
        stubOutput("singleValue");
        when(triggerExecution.isBatch()).thenReturn(true);

        triggerCompletionHandler.handle(triggerExecution);

        verify(principalJobFacade, never()).createJob(any(), eq(1L), eq(PlatformType.AUTOMATION));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testHandleWithDeliveryIdLeavesTheRunsToTheDelivery(boolean jobsCreated) {
        stubDeliveryId();
        when(triggerExecution.getState()).thenReturn("state");
        when(triggerDeliveryFacade.createJobs(triggerExecution, "delivery-1")).thenReturn(jobsCreated);

        triggerCompletionHandler.handle(triggerExecution);

        InOrder inOrder = inOrder(triggerStateFacade, triggerDeliveryFacade);

        inOrder.verify(triggerStateFacade)
            .save(WORKFLOW_EXECUTION_ID, "state");
        inOrder.verify(triggerDeliveryFacade)
            .createJobs(triggerExecution, "delivery-1");
        inOrder.verifyNoMoreInteractions();

        verifyNoInteractions(principalJobFacade, triggerExecutionService, triggerFileStorage);
        verifyTriggerExecutionUntouched();
    }

    @Test
    void testHandleWithDeliveryIdPassesTheFailureOn() {
        IllegalStateException exception = new IllegalStateException("Database unavailable");

        stubDeliveryId();
        when(triggerDeliveryFacade.createJobs(triggerExecution, "delivery-1")).thenThrow(exception);

        assertSame(
            exception,
            assertThrows(IllegalStateException.class, () -> triggerCompletionHandler.handle(triggerExecution)));

        verifyNoInteractions(principalJobFacade, triggerExecutionService, triggerStateFacade);
        verifyTriggerExecutionUntouched();
    }

    @Test
    void testHandleWithoutDeliveryIdSavesTheTriggerExecutionAndItsState() {
        stubName();
        when(triggerExecution.getState()).thenReturn("state");
        stubCreateJob();

        triggerCompletionHandler.handle(triggerExecution);

        verify(triggerExecution).addJobId(5L);
        verify(triggerExecutionService, times(2)).update(triggerExecution);
        verify(triggerStateFacade).save(WORKFLOW_EXECUTION_ID, "state");
        verifyNoInteractions(triggerDeliveryFacade);
    }

    private List<JobParametersDTO> captureCreatedJobs(int expectedCount) {
        ArgumentCaptor<JobParametersDTO> captor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade, times(expectedCount))
            .createJob(captor.capture(), eq(1L), eq(PlatformType.AUTOMATION));

        return captor.getAllValues();
    }

    private void stubCreateJob() {
        when(principalJobFacade.createJob(any(), eq(1L), eq(PlatformType.AUTOMATION)))
            .thenReturn(5L);
    }

    private void stubDeliveryId() {
        doReturn(Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, "delivery-1"))
            .when(triggerExecution)
            .getMetadata();
    }

    private void stubName() {
        when(triggerExecution.getName()).thenReturn(TRIGGER_NAME);
    }

    private void stubOutput(Object output) {
        when(triggerExecution.getOutput()).thenReturn(fileEntry);
        when(triggerFileStorage.readTriggerExecutionOutput(fileEntry)).thenReturn(output);
    }

    private void verifyTriggerExecutionUntouched() {
        verify(triggerExecution, never()).addJobId(anyLong());
        verify(triggerExecution, never()).getJobIds();
        verify(triggerExecution, never()).getOutput();
        verify(triggerExecution, never()).getStatus();
        verify(triggerExecution, never()).setStatus(any());
    }

    private static Object triggerValue(JobParametersDTO jobParametersDTO) {
        return jobParametersDTO.getInputs()
            .get(TRIGGER_NAME);
    }
}
