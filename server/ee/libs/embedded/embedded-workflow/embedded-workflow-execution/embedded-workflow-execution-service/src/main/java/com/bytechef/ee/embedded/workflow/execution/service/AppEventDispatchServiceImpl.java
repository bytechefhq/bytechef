/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.service;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.ee.embedded.workflow.execution.repository.AppEventDispatchRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppEventDispatchServiceImpl implements AppEventDispatchService {

    private final AppEventDispatchRepository appEventDispatchRepository;

    public AppEventDispatchServiceImpl(AppEventDispatchRepository appEventDispatchRepository) {
        this.appEventDispatchRepository = appEventDispatchRepository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AppEventDispatch create(long appEventRequestId, WorkflowExecutionId workflowExecutionId, long jobId) {
        return appEventDispatchRepository.save(
            new AppEventDispatch(appEventRequestId, workflowExecutionId, jobId, Instant.now()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppEventDispatch> fetchAppEventDispatch(
        long appEventRequestId, WorkflowExecutionId workflowExecutionId) {

        PlatformType platformType = workflowExecutionId.getType();

        return appEventDispatchRepository
            .findByAppEventRequestIdAndTypeAndJobPrincipalIdAndWorkflowUuidAndTriggerName(
                appEventRequestId, platformType.ordinal(), workflowExecutionId.getJobPrincipalId(),
                workflowExecutionId.getWorkflowUuid(), workflowExecutionId.getTriggerName());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppEventDispatch> getDispatchesToStart(Instant startRequestedBefore, int limit) {
        return appEventDispatchRepository.findAllByJobStatusAndStartRequestedDateBefore(
            Job.Status.CREATED.ordinal(), startRequestedBefore, limit);
    }

    @Override
    public void updateStartRequestedDate(long id, Instant startRequestedDate) {
        appEventDispatchRepository.updateStartRequestedDate(id, startRequestedDate);
    }
}
