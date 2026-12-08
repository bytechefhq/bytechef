/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.job;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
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
@ConditionalOnAiHub
public class AiHubToolApprovalExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(AiHubToolApprovalExpiryJob.class);

    private final AiHubChatService aiHubChatService;
    private final TenantService tenantService;
    private final AiHubToolApprovalService aiHubToolApprovalService;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalExpiryJob(
        AiHubChatService aiHubChatService, TenantService tenantService,
        AiHubToolApprovalService aiHubToolApprovalService) {

        this.aiHubChatService = aiHubChatService;
        this.tenantService = tenantService;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
    }

    @Scheduled(cron = "0 0 * * * ?")
    @SchedulerLock(name = "aiHubToolApprovalExpiry", lockAtLeastFor = "PT5M", lockAtMostFor = "PT50M")
    public void expirePendingApprovals() {
        if (!tenantService.isMultiTenantEnabled()) {
            expirePendingApprovalsOfCurrentTenant();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, this::expirePendingApprovalsOfCurrentTenant);
            } catch (RuntimeException exception) {
                log.error("AI Hub tool approval expiry failed for tenant {}", tenantId, exception);
            }
        }
    }

    private void expirePendingApprovalsOfCurrentTenant() {
        for (AiHubToolApproval aiHubToolApproval : aiHubToolApprovalService.getExpiredPendingApprovals()) {
            try {
                Optional<AiHubToolApproval> expiredApprovalOptional =
                    aiHubToolApprovalService.expirePending(aiHubToolApproval.getId());

                expiredApprovalOptional.ifPresent(aiHubChatService::appendToolApprovalNotice);
            } catch (RuntimeException exception) {
                log.warn("Failed to expire AI Hub tool approval id={}", aiHubToolApproval.getId(), exception);
            }
        }
    }
}
