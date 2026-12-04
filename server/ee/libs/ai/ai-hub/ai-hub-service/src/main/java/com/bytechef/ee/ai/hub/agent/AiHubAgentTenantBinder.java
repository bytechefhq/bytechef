/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.state.State;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.tenant.TenantContext;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AiHubAgentTenantBinder {

    private static final Logger log = LoggerFactory.getLogger(AiHubAgentTenantBinder.class);

    private AiHubAgentTenantBinder() {
    }

    static void runWithTenant(String agentId, @Nullable State state, Runnable action) {
        String tenantId = fetchTenantId(state);

        if (tenantId == null) {
            log.warn(
                "Agent '{}': turn state carries no '{}'; leaving the agent thread on the ambient tenant '{}'.",
                agentId, AiHubStateKeys.VERIFIED_TENANT_ID, TenantContext.getCurrentTenantId());

            action.run();

            return;
        }

        String previousTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(tenantId);

        try {
            action.run();
        } finally {
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    private static @Nullable String fetchTenantId(@Nullable State state) {
        Object value = state == null ? null : state.get(AiHubStateKeys.VERIFIED_TENANT_ID);

        if (value == null) {
            return null;
        }

        String tenantId = value.toString();

        if (tenantId.isBlank()) {
            return null;
        }

        return tenantId;
    }
}
