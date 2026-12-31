/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.job;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.configuration.service.ScimGroupMembershipReconciler;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ScimGroupMembershipReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ScimGroupMembershipReconciliationJob.class);

    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public ScimGroupMembershipReconciliationJob(
        ScimGroupMembershipReconciler scimGroupMembershipReconciler, TenantService tenantService) {

        this.scimGroupMembershipReconciler = scimGroupMembershipReconciler;
        this.tenantService = tenantService;
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT1H")
    public void reconcileScimGroupMemberships() {
        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, scimGroupMembershipReconciler::reconcileAll);
            } catch (RuntimeException runtimeException) {
                log.warn("Could not check the SCIM group roles of tenant {}", tenantId, runtimeException);
            }
        }
    }
}
