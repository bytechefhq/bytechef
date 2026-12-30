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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.JobRestartGuard;
import com.bytechef.platform.workflow.execution.TriggerOutputs;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
public class TriggerDeliveryFacadeImpl implements TriggerDeliveryFacade {

    private static final Logger log = LoggerFactory.getLogger(TriggerDeliveryFacadeImpl.class);

    private static final Pattern CONSTRAINT_NAME_PATTERN = Pattern.compile("^[^\"\\n]*\"([\\w.]+)(?:\"| ON )");
    private static final int MAX_TRIES = 3;

    private final JobFacade jobFacade;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final ObjectProvider<JobRestartGuard> jobRestartGuardProvider;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;
    private final TriggerDeliveryJobFacade triggerDeliveryJobFacade;
    private final TriggerDeliveryService triggerDeliveryService;
    private final TriggerExecutionService triggerExecutionService;
    private final TriggerFileStorage triggerFileStorage;

    @SuppressFBWarnings("EI")
    public TriggerDeliveryFacadeImpl(
        JobFacade jobFacade, JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        ObjectProvider<JobRestartGuard> jobRestartGuardProvider, JobResumeFacade jobResumeFacade, JobService jobService,
        TriggerDeliveryJobFacade triggerDeliveryJobFacade, TriggerDeliveryService triggerDeliveryService,
        TriggerExecutionService triggerExecutionService, TriggerFileStorage triggerFileStorage) {

        this.jobFacade = jobFacade;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.jobRestartGuardProvider = jobRestartGuardProvider;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
        this.triggerDeliveryJobFacade = triggerDeliveryJobFacade;
        this.triggerDeliveryService = triggerDeliveryService;
        this.triggerExecutionService = triggerExecutionService;
        this.triggerFileStorage = triggerFileStorage;
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public boolean createJobs(TriggerExecution triggerExecution, String deliveryId) {
        WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

        OptionalLong createdTriggerExecutionIdOptional = fetchTriggerExecutionId(
            workflowExecutionId, deliveryId);

        if (createdTriggerExecutionIdOptional.isPresent()) {
            finishRepeat(triggerExecution, createdTriggerExecutionIdOptional.getAsLong(), deliveryId);

            return false;
        }

        List<JobParametersDTO> jobParametersDTOs = getJobParametersDTOs(triggerExecution);

        if (jobParametersDTOs.isEmpty()) {
            boolean completed = completeWithoutJobs(triggerExecution, triggerExecution.getOutput(), deliveryId);

            if (!completed) {
                finishRepeat(triggerExecution, Validate.notNull(triggerExecution.getId(), "id"), deliveryId);
            }

            return completed;
        }

        List<Long> initialJobIds = triggerExecution.getJobIds();
        TriggerExecution.Status initialStatus = triggerExecution.getStatus();

        List<Long> jobIds = null;

        for (int tryNumber = 1; jobIds == null; tryNumber++) {
            try {
                jobIds = triggerDeliveryJobFacade.createJobs(triggerExecution, deliveryId, jobParametersDTOs);
            } catch (RuntimeException exception) {
                triggerExecution.setJobIds(initialJobIds);
                triggerExecution.setStatus(initialStatus);

                RuntimeException tryException = withoutDeliveryId(exception, triggerExecution);

                createdTriggerExecutionIdOptional = fetchTriggerExecutionIdAfterFailure(
                    workflowExecutionId, deliveryId, tryException);

                if (createdTriggerExecutionIdOptional.isPresent()) {
                    finishRepeat(triggerExecution, createdTriggerExecutionIdOptional.getAsLong(), deliveryId);

                    return false;
                }

                if (tryNumber == MAX_TRIES) {
                    throw tryException;
                }

                log.warn(
                    "Try {} of {} to create the runs of trigger execution id={} failed", tryNumber, MAX_TRIES,
                    triggerExecution.getId(), tryException);
            }
        }

        for (long jobId : jobIds) {
            startJob(jobId);
        }

        return true;
    }

    @Override
    public boolean failTriggerExecution(TriggerExecution triggerExecution, String deliveryId) {
        return triggerDeliveryJobFacade.updateUnlessJobsCreated(triggerExecution, deliveryId);
    }

    @Override
    public OptionalLong fetchTriggerExecutionId(WorkflowExecutionId workflowExecutionId, String deliveryId) {
        return triggerDeliveryService.fetchTriggerDelivery(workflowExecutionId, deliveryId)
            .stream()
            .mapToLong(TriggerDelivery::getTriggerExecutionId)
            .findFirst();
    }

    @Override
    public boolean hasFailedJobs(WorkflowExecutionId workflowExecutionId, String deliveryId) {
        OptionalLong createdTriggerExecutionIdOptional = fetchTriggerExecutionId(workflowExecutionId, deliveryId);

        if (createdTriggerExecutionIdOptional.isEmpty()) {
            return false;
        }

        List<Job> failedJobs = getFailedJobs(createdTriggerExecutionIdOptional.getAsLong());

        return !failedJobs.isEmpty();
    }

    private boolean completeWithoutJobs(
        TriggerExecution triggerExecution, @Nullable FileEntry outputFileEntry, String deliveryId) {

        List<Long> initialJobIds = triggerExecution.getJobIds();
        FileEntry initialOutputFileEntry = triggerExecution.getOutput();
        TriggerExecution.Status initialStatus = triggerExecution.getStatus();

        triggerExecution.setJobIds(List.of());
        triggerExecution.setOutput(outputFileEntry);
        triggerExecution.setStatus(TriggerExecution.Status.COMPLETED);

        boolean completed = false;

        try {
            completed = triggerDeliveryJobFacade.updateUnlessJobsCreated(triggerExecution, deliveryId);
        } finally {
            if (!completed) {
                triggerExecution.setJobIds(initialJobIds);
                triggerExecution.setOutput(initialOutputFileEntry);
                triggerExecution.setStatus(initialStatus);
            }
        }

        return completed;
    }

    private void deleteOutputFileQuietly(FileEntry outputFileEntry, long triggerExecutionId) {
        try {
            triggerFileStorage.deleteTriggerExecutionOutput(outputFileEntry);
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to delete the output file of trigger execution id={}, which repeats a delivery",
                triggerExecutionId, exception);
        }
    }

    private OptionalLong fetchTriggerExecutionIdAfterFailure(
        WorkflowExecutionId workflowExecutionId, String deliveryId, RuntimeException tryException) {

        try {
            return fetchTriggerExecutionId(workflowExecutionId, deliveryId);
        } catch (RuntimeException exception) {
            tryException.addSuppressed(exception);

            return OptionalLong.empty();
        }
    }

    private void finishRepeat(
        TriggerExecution triggerExecution, long createdTriggerExecutionId, String deliveryId) {

        long triggerExecutionId = Validate.notNull(triggerExecution.getId(), "id");

        log.debug(
            "Trigger execution id={} repeats the delivery whose runs trigger execution id={} created",
            triggerExecutionId, createdTriggerExecutionId);

        if (createdTriggerExecutionId == triggerExecutionId) {
            finishRepeatedCompletion(triggerExecution, triggerExecutionId);
        } else {
            restartFailedJobs(triggerExecution, createdTriggerExecutionId);
            finishRepeatedDelivery(triggerExecution, triggerExecutionId, deliveryId);
        }
    }

    private void finishRepeatedCompletion(TriggerExecution triggerExecution, long triggerExecutionId) {
        List<TriggerExecution> storedTriggerExecutions = triggerExecutionService.getTriggerExecutions(
            List.of(triggerExecutionId));

        FileEntry outputFileEntry = triggerExecution.getOutput();

        boolean outputStored = storedTriggerExecutions.stream()
            .anyMatch(storedTriggerExecution -> isSameFile(outputFileEntry, storedTriggerExecution.getOutput()));

        if (outputFileEntry != null && !outputStored) {
            deleteOutputFileQuietly(outputFileEntry, triggerExecutionId);
        }

        for (TriggerExecution storedTriggerExecution : storedTriggerExecutions) {
            for (long jobId : storedTriggerExecution.getJobIds()) {
                startJobIfCreated(jobId);
            }
        }
    }

    private void finishRepeatedDelivery(
        TriggerExecution triggerExecution, long triggerExecutionId, String deliveryId) {

        FileEntry outputFileEntry = triggerExecution.getOutput();

        if (completeWithoutJobs(triggerExecution, null, deliveryId) && outputFileEntry != null) {
            deleteOutputFileQuietly(outputFileEntry, triggerExecutionId);
        }
    }

    private List<Job> getFailedJobs(long triggerExecutionId) {
        return triggerExecutionService.getTriggerExecutions(List.of(triggerExecutionId))
            .stream()
            .flatMap(triggerExecution -> triggerExecution.getJobIds()
                .stream())
            .flatMap(jobId -> jobService.fetchJob(jobId)
                .stream())
            .filter(job -> job.getStatus() == Job.Status.FAILED)
            .toList();
    }

    @SuppressWarnings("unchecked")
    private List<JobParametersDTO> getJobParametersDTOs(TriggerExecution triggerExecution) {
        List<?> runOutputs = getRunOutputs(triggerExecution);

        WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        long jobPrincipalId = workflowExecutionId.getJobPrincipalId();
        String workflowUuid = workflowExecutionId.getWorkflowUuid();

        Map<String, Object> inputMap = (Map<String, Object>) jobPrincipalAccessor.getInputMap(
            jobPrincipalId, workflowUuid);
        String workflowId = jobPrincipalAccessor.getWorkflowId(jobPrincipalId, workflowUuid);
        Map<String, ?> metadataMap = jobPrincipalAccessor.getMetadataMap(jobPrincipalId);

        List<JobParametersDTO> jobParametersDTOs = new ArrayList<>();

        for (Object runOutput : runOutputs) {
            jobParametersDTOs.add(
                new JobParametersDTO(
                    workflowId, TriggerOutputs.toJobInputs(inputMap, triggerExecution.getName(), runOutput),
                    metadataMap));
        }

        return jobParametersDTOs;
    }

    private List<?> getRunOutputs(TriggerExecution triggerExecution) {
        FileEntry outputFileEntry = triggerExecution.getOutput();

        Object output = outputFileEntry == null
            ? null : triggerFileStorage.readTriggerExecutionOutput(outputFileEntry);

        return TriggerOutputs.toRunOutputs(triggerExecution.isBatch(), output);
    }

    private boolean isCompleted(TriggerExecution triggerExecution) {
        long triggerExecutionId = Validate.notNull(triggerExecution.getId(), "id");

        return triggerExecutionService.getTriggerExecutions(List.of(triggerExecutionId))
            .stream()
            .anyMatch(
                storedTriggerExecution -> storedTriggerExecution.getStatus() == TriggerExecution.Status.COMPLETED);
    }

    private boolean isWorkflowEnabled(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        return jobPrincipalAccessor.isWorkflowEnabled(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }

    private void restartFailedJob(Job job, WorkflowExecutionId workflowExecutionId) {
        long jobId = Validate.notNull(job.getId(), "id");

        try {
            Optional<String> refusalReasonOptional = jobRestartGuardProvider.stream()
                .map(jobRestartGuard -> jobRestartGuard.fetchRefusalReason(job, workflowExecutionId))
                .flatMap(Optional::stream)
                .findFirst();

            if (refusalReasonOptional.isPresent()) {
                log.info(
                    "A repeated delivery does not restart failed job id={}: {}", jobId, refusalReasonOptional.get());

                return;
            }

            jobResumeFacade.restartFailedJobKeepingRestarter(jobId, job.getStartDate());

            log.info("A repeated delivery restarted failed job id={}", jobId);
        } catch (JobRestartRejectedException exception) {
            log.info("A repeated delivery does not restart failed job id={}: {}", jobId, exception.getReason());
        } catch (RuntimeException exception) {
            log.error("A repeated delivery failed to restart failed job id={}", jobId, exception);
        }
    }

    private void restartFailedJobs(TriggerExecution triggerExecution, long createdTriggerExecutionId) {
        List<Job> failedJobs = getFailedJobs(createdTriggerExecutionId);

        if (failedJobs.isEmpty() || isCompleted(triggerExecution)) {
            return;
        }

        List<?> runOutputs = getRunOutputs(triggerExecution);

        if (runOutputs.isEmpty()) {
            return;
        }

        WorkflowExecutionId workflowExecutionId = triggerExecution.getWorkflowExecutionId();

        if (!isWorkflowEnabled(workflowExecutionId)) {
            log.info(
                "A repeated delivery does not restart the failed jobs of trigger execution id={}: the workflow is " +
                    "disabled",
                createdTriggerExecutionId);

            return;
        }

        for (Job failedJob : failedJobs) {
            restartFailedJob(failedJob, workflowExecutionId);
        }
    }

    private void startJob(long jobId) {
        try {
            jobFacade.startCreatedJob(jobId);
        } catch (RuntimeException exception) {
            log.warn("Failed to send the start event of job id={}", jobId, exception);
        }
    }

    private void startJobIfCreated(long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId)
            .filter(job -> job.getStatus() == Job.Status.CREATED);

        if (jobOptional.isPresent()) {
            startJob(jobId);
        }
    }

    private static String getConstraintName(DuplicateKeyException exception) {
        Throwable cause = exception.getMostSpecificCause();

        Matcher matcher = CONSTRAINT_NAME_PATTERN.matcher(String.valueOf(cause.getMessage()));

        return matcher.find() ? matcher.group(1) : "unknown";
    }

    private static boolean isSameFile(@Nullable FileEntry fileEntry, @Nullable FileEntry storedFileEntry) {
        return fileEntry != null && storedFileEntry != null &&
            Objects.equals(fileEntry.getUrl(), storedFileEntry.getUrl());
    }

    private static RuntimeException withoutDeliveryId(RuntimeException exception, TriggerExecution triggerExecution) {
        if (exception instanceof DuplicateKeyException duplicateKeyException) {
            return new IllegalStateException(
                "The runs of trigger execution id=%s conflict with existing rows, constraint: %s".formatted(
                    triggerExecution.getId(), getConstraintName(duplicateKeyException)));
        }

        return exception;
    }
}
