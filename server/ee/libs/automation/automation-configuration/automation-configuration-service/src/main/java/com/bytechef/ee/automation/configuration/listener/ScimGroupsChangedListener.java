/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.listener;

import com.bytechef.ee.automation.configuration.service.ScimGroupMembershipReconciler;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ScimGroupsChangedListener {

    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler;
    private final WorkspaceScopeCache workspaceScopeCache;

    @SuppressFBWarnings("EI")
    public ScimGroupsChangedListener(
        ScimGroupMembershipReconciler scimGroupMembershipReconciler, WorkspaceScopeCache workspaceScopeCache) {

        this.scimGroupMembershipReconciler = scimGroupMembershipReconciler;
        this.workspaceScopeCache = workspaceScopeCache;
    }

    @Async("workerExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onScimGroupsChanged(ScimGroupsChangedEvent scimGroupsChangedEvent) {
        if (scimGroupsChangedEvent.deleted()) {
            workspaceScopeCache.evictAllWorkspaceScopeCache();
        }

        scimGroupMembershipReconciler.reconcileIdentityProvider(scimGroupsChangedEvent.identityProviderId());
    }
}
