/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppEventJobFacadeImpl implements AppEventJobFacade {

    private static final String APP_EVENT_ID = "appEventId";
    private static final Logger log = LoggerFactory.getLogger(AppEventJobFacadeImpl.class);

    private final AppEventDispatchService appEventDispatchService;
    private final Evaluator evaluator;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final PrincipalJobFacade principalJobFacade;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppEventJobFacadeImpl(
        AppEventDispatchService appEventDispatchService, Evaluator evaluator,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, PrincipalJobFacade principalJobFacade,
        TriggerExecutionService triggerExecutionService, TriggerFileStorage triggerFileStorage,
        WorkflowService workflowService) {

        this.appEventDispatchService = appEventDispatchService;
        this.evaluator = evaluator;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.principalJobFacade = principalJobFacade;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerFileStorage = triggerFileStorage;
        this.workflowService = workflowService;
    }

    // The dispatch row is written before the first file, so of two transactions for the same request and trigger only
    // one gets as far as writing files.
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OptionalLong createJob(
        long appEventRequestId, long appEventId, WorkflowExecutionId workflowExecutionId, Object payload) {

        Instant startDate = Instant.now();

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        long jobPrincipalId = workflowExecutionId.getJobPrincipalId();

        String workflowId = jobPrincipalAccessor.getWorkflowId(jobPrincipalId, workflowExecutionId.getWorkflowUuid());

        Optional<WorkflowTrigger> workflowTriggerOptional = WorkflowTrigger
            .fetch(workflowService.getWorkflow(workflowId), workflowExecutionId.getTriggerName())
            .filter(workflowTrigger -> isEventSelected(workflowTrigger, appEventId));

        if (workflowTriggerOptional.isEmpty()) {
            log.info(
                "Trigger name='{}' of workflow id={} does not select App Event id={} any more, so no run is created",
                workflowExecutionId.getTriggerName(), workflowId, appEventId);

            return OptionalLong.empty();
        }

        Map<String, ?> inputMap = jobPrincipalAccessor.getInputMap(
            jobPrincipalId, workflowExecutionId.getWorkflowUuid());

        JobParametersDTO jobParametersDTO = new JobParametersDTO(
            workflowId, withTriggerInputs(inputMap, workflowExecutionId.getTriggerName(), payload),
            jobPrincipalAccessor.getMetadataMap(jobPrincipalId));

        long jobId = principalJobFacade.createJobWithoutStarting(
            jobParametersDTO, jobPrincipalId, workflowExecutionId.getType(),
            createdJobId -> appEventDispatchService.create(appEventRequestId, workflowExecutionId, createdJobId));

        createTriggerExecution(
            workflowExecutionId, workflowTriggerOptional.get(), inputMap, payload, jobId, startDate);

        return OptionalLong.of(jobId);
    }

    private void createTriggerExecution(
        WorkflowExecutionId workflowExecutionId, WorkflowTrigger workflowTrigger, Map<String, ?> inputMap,
        Object payload, long jobId, Instant startDate) {

        TriggerExecution triggerExecution = TriggerExecution.builder()
            .startDate(startDate)
            .workflowExecutionId(workflowExecutionId)
            .workflowTrigger(workflowTrigger)
            .build();

        triggerExecution = triggerExecutionService.create(triggerExecution.evaluate(inputMap, evaluator));

        FileEntry outputFileEntry = triggerFileStorage.storeTriggerExecutionOutput(
            Validate.notNull(triggerExecution.getId(), "id"), payload);

        deleteOutputFileOnRollback(outputFileEntry);

        triggerExecution.addJobId(jobId);
        triggerExecution.setEndDate(Instant.now());
        triggerExecution.setOutput(outputFileEntry);
        triggerExecution.setStatus(TriggerExecution.Status.COMPLETED);

        triggerExecutionService.update(triggerExecution);
    }

    private void deleteOutputFileOnRollback(FileEntry outputFileEntry) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                // With an unknown outcome the file is kept: the commit may have succeeded and the run then needs it.
                if (status == STATUS_ROLLED_BACK) {
                    deleteOutputFileQuietly(outputFileEntry);
                }
            }
        });
    }

    private void deleteOutputFileQuietly(FileEntry outputFileEntry) {
        try {
            triggerFileStorage.deleteTriggerExecutionOutput(outputFileEntry);
        } catch (RuntimeException exception) {
            log.warn("Failed to delete the trigger output file of an App Event run that was not created", exception);
        }
    }

    private static boolean isEventSelected(WorkflowTrigger workflowTrigger, long appEventId) {
        Map<String, ?> parameters = workflowTrigger.getParameters();

        String selectedAppEventId = String.valueOf(parameters.get(APP_EVENT_ID));

        return workflowTrigger.isEnabled() && selectedAppEventId.equals(String.valueOf(appEventId));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> withTriggerInputs(Map<String, ?> inputMap, String triggerName, Object payload) {
        return MapUtils.concat(
            (Map<String, Object>) inputMap,
            Map.of(triggerName, payload, JobInputConstants.TRIGGER_NAME_INPUT, triggerName));
    }
}
