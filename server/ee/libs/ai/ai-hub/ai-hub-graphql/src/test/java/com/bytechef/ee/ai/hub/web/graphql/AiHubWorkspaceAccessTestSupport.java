/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AiHubWorkspaceAccessTestSupport {

    private AiHubWorkspaceAccessTestSupport() {
    }

    static AiHubWorkspaceAccess workspaceAccess(WorkspaceAccessChecker workspaceAccessChecker) {
        return new AiHubWorkspaceAccess(workspaceAccessChecker);
    }

    interface RestrictedAuthentication extends Authentication, NonPlatformUserAuthentication {
    }
}
