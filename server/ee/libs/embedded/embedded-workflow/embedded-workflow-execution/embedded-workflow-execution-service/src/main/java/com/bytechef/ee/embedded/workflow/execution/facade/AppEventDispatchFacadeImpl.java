/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppEventDispatchFacadeImpl implements AppEventDispatchFacade {

    private static final Logger log = LoggerFactory.getLogger(AppEventDispatchFacadeImpl.class);

    private final AppEventDispatchService appEventDispatchService;
    private final AppEventJobFacade appEventJobFacade;
    private final AppEventRequestService appEventRequestService;
    private final JobFacade jobFacade;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public AppEventDispatchFacadeImpl(
        AppEventDispatchService appEventDispatchService, AppEventJobFacade appEventJobFacade,
        AppEventRequestService appEventRequestService, JobFacade jobFacade, JobService jobService) {

        this.appEventDispatchService = appEventDispatchService;
        this.appEventJobFacade = appEventJobFacade;
        this.appEventRequestService = appEventRequestService;
        this.jobFacade = jobFacade;
        this.jobService = jobService;
    }

    // Propagation.NEVER makes each step commit on its own: a start event may only follow a committed job, and a failed
    // subscriber must not undo the others.
    @Override
    @Transactional(propagation = Propagation.NEVER)
    public AppEventDispatchResultDTO dispatch(AppEventDispatchRequestDTO appEventDispatchRequestDTO) {
        String payloadHash = hashPayload(appEventDispatchRequestDTO.payload());

        AppEventRequest appEventRequest = getOrCreateAppEventRequest(appEventDispatchRequestDTO, payloadHash);

        if (!Objects.equals(appEventRequest.getPayloadHash(), payloadHash)) {
            return new AppEventDispatchResultDTO(true, List.of());
        }

        long appEventRequestId = Validate.notNull(appEventRequest.getId(), "id");

        List<WorkflowExecutionId> failedWorkflowExecutionIds = new ArrayList<>();

        for (WorkflowExecutionId workflowExecutionId : appEventDispatchRequestDTO.workflowExecutionIds()) {
            try {
                startWorkflow(
                    appEventRequestId, appEventDispatchRequestDTO.appEventId(), workflowExecutionId,
                    appEventDispatchRequestDTO.payload());
            } catch (RuntimeException exception) {
                log.error(
                    "App Event id={} could not start the workflow uuid='{}' of {} principal id={}, trigger name='{}'",
                    appEventDispatchRequestDTO.appEventId(), workflowExecutionId.getWorkflowUuid(),
                    workflowExecutionId.getType(), workflowExecutionId.getJobPrincipalId(),
                    workflowExecutionId.getTriggerName(), exception);

                failedWorkflowExecutionIds.add(workflowExecutionId);
            }
        }

        return new AppEventDispatchResultDTO(false, failedWorkflowExecutionIds);
    }

    private AppEventRequest getOrCreateAppEventRequest(
        AppEventDispatchRequestDTO appEventDispatchRequestDTO, String payloadHash) {

        Optional<AppEventRequest> appEventRequestOptional = fetchUsedAppEventRequest(appEventDispatchRequestDTO);

        if (appEventRequestOptional.isPresent()) {
            return appEventRequestOptional.get();
        }

        try {
            return appEventRequestService.create(
                new AppEventRequest(
                    appEventDispatchRequestDTO.connectedUserId(), appEventDispatchRequestDTO.appEventId(),
                    appEventDispatchRequestDTO.idempotencyKey(), payloadHash));
        } catch (DuplicateKeyException duplicateKeyException) {
            // The conflict is not passed on as the cause, because its message contains the idempotency key.
            return fetchUsedAppEventRequest(appEventDispatchRequestDTO)
                .orElseThrow(() -> new IllegalStateException(
                    "The request of App Event id=%s for connected user id=%s was deleted during its dispatch".formatted(
                        appEventDispatchRequestDTO.appEventId(), appEventDispatchRequestDTO.connectedUserId())));
        }
    }

    private Optional<AppEventRequest> fetchUsedAppEventRequest(
        AppEventDispatchRequestDTO appEventDispatchRequestDTO) {

        return appEventRequestService
            .fetchAppEventRequest(
                appEventDispatchRequestDTO.connectedUserId(), appEventDispatchRequestDTO.appEventId(),
                appEventDispatchRequestDTO.idempotencyKey())
            .filter(appEventRequest -> appEventRequestService.updateLastUsedDate(
                Validate.notNull(appEventRequest.getId(), "id"), Instant.now()));
    }

    private void startWorkflow(
        long appEventRequestId, long appEventId, WorkflowExecutionId workflowExecutionId, Object payload) {

        Optional<AppEventDispatch> appEventDispatchOptional = appEventDispatchService.fetchAppEventDispatch(
            appEventRequestId, workflowExecutionId);

        if (appEventDispatchOptional.isPresent()) {
            startJobIfCreated(appEventDispatchOptional.get());

            return;
        }

        OptionalLong jobIdOptional;

        try {
            jobIdOptional = appEventJobFacade.createJob(appEventRequestId, appEventId, workflowExecutionId, payload);
        } catch (DuplicateKeyException duplicateKeyException) {
            AppEventDispatch appEventDispatch = appEventDispatchService
                .fetchAppEventDispatch(appEventRequestId, workflowExecutionId)
                .orElseThrow(() -> new IllegalStateException(
                    "The dispatch of App Event request id=%s was deleted during its start".formatted(
                        appEventRequestId)));

            startJobIfCreated(appEventDispatch);

            return;
        }

        jobIdOptional.ifPresent(jobFacade::startCreatedJob);
    }

    private void startJobIfCreated(AppEventDispatch appEventDispatch) {
        Optional<Job> jobOptional = jobService.fetchJob(appEventDispatch.getJobId());

        if (jobOptional.isEmpty()) {
            return;
        }

        Job job = jobOptional.get();

        if (job.getStatus() == Job.Status.CREATED) {
            jobFacade.startCreatedJob(appEventDispatch.getJobId());
        }
    }

    private static String hashPayload(Object payload) {
        String json = JsonUtils.write(sortObjectKeys(payload));

        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(json.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }

    private static @Nullable Object sortObjectKeys(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, @Nullable Object> sortedMap = new TreeMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                sortedMap.put(String.valueOf(entry.getKey()), sortObjectKeys(entry.getValue()));
            }

            return sortedMap;
        }

        if (value instanceof Collection<?> collection) {
            List<@Nullable Object> sortedItems = new ArrayList<>();

            for (Object item : collection) {
                sortedItems.add(sortObjectKeys(item));
            }

            return sortedItems;
        }

        return value;
    }
}
