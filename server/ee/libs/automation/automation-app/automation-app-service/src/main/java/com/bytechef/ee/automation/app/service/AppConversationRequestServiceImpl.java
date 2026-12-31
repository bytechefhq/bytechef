/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.repository.AppConversationRequestRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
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
public class AppConversationRequestServiceImpl implements AppConversationRequestService {

    private final AppConversationRequestRepository appConversationRequestRepository;

    @SuppressFBWarnings("EI")
    public AppConversationRequestServiceImpl(AppConversationRequestRepository appConversationRequestRepository) {
        this.appConversationRequestRepository = appConversationRequestRepository;
    }

    @Override
    public boolean changeState(long id, AppConversationRequestState fromState, AppConversationRequestState toState) {
        return appConversationRequestRepository.updateState(
            id, fromState.ordinal(), toState.ordinal(), Instant.now()) == 1;
    }

    @Override
    public int closeOpenRequests(long messageId, Instant openedBefore) {
        return appConversationRequestRepository.updateAllOpenBefore(messageId, openedBefore, Instant.now());
    }

    @Override
    public int closeOpenRequests(long messageId, AppConversationRequestState state) {
        return appConversationRequestRepository.updateAllOpen(messageId, state.ordinal(), Instant.now());
    }

    @Override
    public boolean closeRequest(long messageId, String fingerprint) {
        return appConversationRequestRepository.updateOpen(messageId, fingerprint, Instant.now()) == 1;
    }

    @Override
    public int closeOtherRequests(long messageId, String fingerprint) {
        return appConversationRequestRepository.updateOthersOpen(messageId, fingerprint, Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversationRequest> fetchRequest(long messageId, String publicId) {
        return appConversationRequestRepository.findByMessageIdAndPublicId(messageId, publicId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationRequest> getRequests(Collection<Long> messageIds) {
        return messageIds.isEmpty() ? List.of() : appConversationRequestRepository.findAllByMessageIds(messageIds);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasRequest(long messageId, String fingerprint) {
        return appConversationRequestRepository.existsByMessageIdAndFingerprint(messageId, fingerprint);
    }

    @Override
    public AppConversationRequest open(AppConversationRequest appConversationRequest) {
        return appConversationRequestRepository.save(appConversationRequest);
    }

    @Override
    public boolean reopen(long id, AppConversationRequestState fromState, AppConversationRequestDecider decider) {
        return appConversationRequestRepository.updateReopened(id, fromState.ordinal(), decider.ordinal()) == 1;
    }

    @Override
    public boolean reopenRequest(long messageId, String fingerprint, Instant decidedBefore) {
        return appConversationRequestRepository.updateDecidedReopened(messageId, fingerprint, decidedBefore) == 1;
    }
}
