/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.util;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubStateKeys {

    public static final String AUTHENTICATED_USER_ID = "__authenticatedUserId";

    public static final String VERIFIED_WORKSPACE_ID = "__verifiedWorkspaceId";

    public static final String VERIFIED_THREAD_ID = "__verifiedThreadId";

    public static final String VERIFIED_ENVIRONMENT_ID = "__verifiedEnvironmentId";

    public static final String VERIFIED_OWNER_USER_ID = "__verifiedOwnerUserId";

    public static final String VERIFIED_TENANT_ID = "bytechef.aiHub.verifiedTenantId";

    public static final String USER_SELECTED_LLM_PROVIDER_KEY = "userSelectedLlmProvider";

    public static final String USER_SELECTED_LLM_MODEL_KEY = "userSelectedLlmModel";

    public static final String ENVIRONMENT_ID = "environmentId";

    public static final String WORKSPACE_ID = "workspaceId";

    public static final String USER_ID = "userId";

    public static final String THREAD_ID = "threadId";

    private AiHubStateKeys() {
    }
}
