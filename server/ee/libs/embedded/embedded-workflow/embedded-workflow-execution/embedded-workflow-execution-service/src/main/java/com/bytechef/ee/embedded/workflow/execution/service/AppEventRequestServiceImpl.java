/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.service;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import com.bytechef.ee.embedded.workflow.execution.repository.AppEventRequestRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppEventRequestServiceImpl implements AppEventRequestService {

    private final AppEventRequestRepository appEventRequestRepository;

    @SuppressFBWarnings("EI")
    public AppEventRequestServiceImpl(AppEventRequestRepository appEventRequestRepository) {
        this.appEventRequestRepository = appEventRequestRepository;
    }

    @Override
    public AppEventRequest create(AppEventRequest appEventRequest) {
        return appEventRequestRepository.save(appEventRequest);
    }

    @Override
    public int deleteAppEventRequestsLastUsedBefore(Instant lastUsedBefore) {
        return appEventRequestRepository.deleteAllLastUsedBeforeWithoutJobStatus(
            lastUsedBefore, Job.Status.CREATED.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppEventRequest> fetchAppEventRequest(
        long connectedUserId, long appEventId, String idempotencyKey) {

        return appEventRequestRepository.findByConnectedUserIdAndAppEventIdAndIdempotencyKey(
            connectedUserId, appEventId, idempotencyKey);
    }

    @Override
    public boolean updateLastUsedDate(long id, Instant lastUsedDate) {
        return appEventRequestRepository.updateLastUsedDate(id, lastUsedDate) == 1;
    }
}
