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

    public static final String SERVER_KEY_PREFIX = "__";

    public static final String AUTHENTICATED_USER_ID = SERVER_KEY_PREFIX + "authenticatedUserId";

    public static final String VERIFIED_WORKSPACE_ID = SERVER_KEY_PREFIX + "verifiedWorkspaceId";

    public static final String VERIFIED_THREAD_ID = SERVER_KEY_PREFIX + "verifiedThreadId";

    public static final String VERIFIED_ENVIRONMENT_ID = SERVER_KEY_PREFIX + "verifiedEnvironmentId";

    public static final String VERIFIED_TENANT_ID = SERVER_KEY_PREFIX + "verifiedTenantId";

    public static final String CHAT_OWNER_USER_ID = SERVER_KEY_PREFIX + "chatOwnerUserId";

    public static final String SYSTEM_MESSAGE = SERVER_KEY_PREFIX + "systemMessage";

    public static final String APPLIED_SKILLS = SERVER_KEY_PREFIX + "appliedSkills";

    public static final String USER_SELECTED_LLM_PROVIDER_KEY = "userSelectedLlmProvider";

    public static final String USER_SELECTED_LLM_MODEL_KEY = "userSelectedLlmModel";

    public static final String USER_SELECTED_REASONING_EFFORT_KEY = "userSelectedReasoningEffort";

    public static final String SELECTED_SKILL_IDS_KEY = "selectedSkillIds";

    public static final String ENVIRONMENT_ID = "environmentId";

    public static final String WORKSPACE_ID = "workspaceId";

    public static final String THREAD_ID = "threadId";

    private AiHubStateKeys() {
    }
}
