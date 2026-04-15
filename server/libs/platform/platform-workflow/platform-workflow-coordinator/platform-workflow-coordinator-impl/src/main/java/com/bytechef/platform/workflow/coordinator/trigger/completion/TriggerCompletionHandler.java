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

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution.Status;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Component
public class TriggerCompletionHandler {

    private static final Logger log = LoggerFactory.getLogger(TriggerCompletionHandler.class);

    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final PrincipalJobFacade principalJobFacade;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;
    private final TriggerStateFacade triggerStateFacade;

    @SuppressFBWarnings("EI")
    public TriggerCompletionHandler(
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, PrincipalJobFacade principalJobFacade,
        TriggerExecutionService triggerExecutionService, TriggerFileStorage triggerFileStorage,
        TriggerStateFacade triggerStateFacade) {

        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.principalJobFacade = principalJobFacade;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerFileStorage = triggerFileStorage;
        this.triggerStateFacade = triggerStateFacade;
    }

    @SuppressWarnings("unchecked")
    public void handle(TriggerExecution triggerExecution) {
        Assert.notNull(triggerExecution, "'triggerExecution' must not be null");
        Assert.notNull(triggerExecution.getId(), "'triggerExecution.id' must not be null");

        if (log.isDebugEnabled()) {
            log.debug("handle: triggerExecution={}", triggerExecution);
        }

        WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

        Map<String, Object> inputMap = (Map<String, Object>) getInputMap(workflowExecutionId);
        String workflowId = getWorkflowId(workflowExecutionId);
        Map<String, ?> metadataMap = getMetadataMap(workflowExecutionId);

        jobPrincipalAccessorRegistry.getJobPrincipalAccessor(workflowExecutionId.getType())
            .validateConnectionsForJob(
                workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());

        triggerExecution.setStatus(Status.COMPLETED);

        if (triggerExecution.getId() == null) {
            triggerExecutionService.create(triggerExecution);
        } else {
            triggerExecutionService.update(triggerExecution);
        }

        if (triggerExecution.getState() != null) {
            triggerStateFacade.save(workflowExecutionId, triggerExecution.getState());
        }

        Object output = triggerExecution.getOutput() == null
            ? null
            : triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput());

        if (output == null) {
            triggerExecution.addJobId(
                createJob(
                    workflowId,
                    withTriggerInputs(inputMap, triggerExecution.getName(), Map.of()),
                    workflowExecutionId.getJobPrincipalId(), metadataMap, workflowExecutionId.getType()));
        } else if (!triggerExecution.isBatch() && output instanceof Collection<?> triggerOutputValues) {
            for (Object triggerOutputValue : triggerOutputValues) {
                triggerExecution.addJobId(
                    createJob(
                        workflowId,
                        withTriggerInputs(inputMap, triggerExecution.getName(), triggerOutputValue),
                        workflowExecutionId.getJobPrincipalId(), metadataMap, workflowExecutionId.getType()));
            }
        } else if (triggerExecution.isBatch()) {
            if (output instanceof Collection<?> collection && !collection.isEmpty()) {
                triggerExecution.addJobId(
                    createJob(
                        workflowId,
                        withTriggerInputs(inputMap, triggerExecution.getName(), output),
                        workflowExecutionId.getJobPrincipalId(), metadataMap, workflowExecutionId.getType()));
            }
        } else {
            triggerExecution.addJobId(
                createJob(
                    workflowId,
                    withTriggerInputs(inputMap, triggerExecution.getName(), output),
                    workflowExecutionId.getJobPrincipalId(), metadataMap, workflowExecutionId.getType()));
        }

        triggerExecutionService.update(triggerExecution);

        if (log.isDebugEnabled()) {
            log.debug(
                "Trigger id={}, type='{}', name='{}' completed",
                triggerExecution.getId(), triggerExecution.getType(), triggerExecution.getName());
        }
    }

    private long createJob(
        String workflowId, Map<String, ?> inputMap, long jobPrincipalId, Map<String, ?> metadataMap,
        PlatformType type) {

        return principalJobFacade.createJob(
            new JobParametersDTO(workflowId, inputMap, metadataMap), jobPrincipalId, type);
    }

    private Map<String, ?> getInputMap(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor =
            jobPrincipalAccessorRegistry.getJobPrincipalAccessor(workflowExecutionId.getType());

        return jobPrincipalAccessor.getInputMap(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }

    private String getWorkflowId(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        return jobPrincipalAccessor.getWorkflowId(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }

    private Map<String, ?> getMetadataMap(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        return jobPrincipalAccessor.getMetadataMap(workflowExecutionId.getJobPrincipalId());
    }

    private static Map<String, ?> withTriggerInputs(
        Map<String, Object> inputMap, String triggerName, Object triggerOutputValue) {

        return MapUtils.concat(
            inputMap,
            Map.of(triggerName, triggerOutputValue, JobInputConstants.TRIGGER_NAME_INPUT, triggerName));
    }
}
