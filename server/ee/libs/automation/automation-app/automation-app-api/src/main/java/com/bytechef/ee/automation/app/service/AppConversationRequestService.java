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
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConversationRequestService {

    boolean changeState(long id, AppConversationRequestState fromState, AppConversationRequestState toState);

    int closeOpenRequests(long messageId, Instant openedBefore);

    int closeOpenRequests(long messageId, AppConversationRequestState state);

    boolean closeRequest(long messageId, String fingerprint);

    int closeOtherRequests(long messageId, String fingerprint);

    Optional<AppConversationRequest> fetchRequest(long messageId, String publicId);

    List<AppConversationRequest> getRequests(Collection<Long> messageIds);

    boolean hasRequest(long messageId, String fingerprint);

    AppConversationRequest open(AppConversationRequest appConversationRequest);

    boolean reopen(long id, AppConversationRequestState fromState, AppConversationRequestDecider decider);

    boolean reopenRequest(long messageId, String fingerprint, Instant decidedBefore);
}
