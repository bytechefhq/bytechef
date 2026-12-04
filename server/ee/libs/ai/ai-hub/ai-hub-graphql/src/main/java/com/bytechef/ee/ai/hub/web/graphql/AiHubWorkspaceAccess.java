/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnAiHub
class AiHubWorkspaceAccess {

    private static final String VIEWER_ROLE = "VIEWER";

    private final WorkspaceAccessChecker workspaceAccessChecker;

    @SuppressFBWarnings("EI")
    AiHubWorkspaceAccess(WorkspaceAccessChecker workspaceAccessChecker) {
        this.workspaceAccessChecker = workspaceAccessChecker;
    }

    void rejectRestrictedUser() {
        if (NonPlatformUserAuthentication.isCurrent()) {
            throw new ForbiddenException("The current user cannot use the AI Hub");
        }
    }

    boolean hasWorkspaceScope(long workspaceId, String scope) {
        return workspaceAccessChecker.hasWorkspaceScope(workspaceId, scope);
    }

    void verifyViewer(long workspaceId) {
        rejectRestrictedUser();

        if (!workspaceAccessChecker.hasWorkspaceRole(workspaceId, VIEWER_ROLE)) {
            throw new ForbiddenException("Workspace is not accessible to the current user");
        }
    }
}
