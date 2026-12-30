/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.state.State;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubRunState {

    private AiHubRunState() {
    }

    public static void inject(
        State state, long userId, long workspaceId, String threadId, long environmentId, String tenantId,
        @Nullable String login) {

        Map<String, Object> stateMap = state.getState();

        stateMap.remove(AiHubStateKeys.AUTHENTICATED_LOGIN);

        if (login != null) {
            stateMap.put(AiHubStateKeys.AUTHENTICATED_LOGIN, login);
        }

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, userId);
        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, workspaceId);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, threadId);
        state.set(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID, environmentId);
        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, tenantId);
    }

    public static long resolveEnvironmentId(@Nullable Long rawEnvironmentId) {
        return rawEnvironmentId != null && rawEnvironmentId >= 0 && rawEnvironmentId < Environment.values().length
            ? rawEnvironmentId
            : 0L;
    }
}
