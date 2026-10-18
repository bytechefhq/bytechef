/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ai.agent.security.AgentAccessRestriction;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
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

    private final ObjectProvider<AgentAccessRestriction> agentAccessRestrictions;
    private final WorkspaceAccessChecker workspaceAccessChecker;

    @SuppressFBWarnings("EI")
    AiHubWorkspaceAccess(
        WorkspaceAccessChecker workspaceAccessChecker, ObjectProvider<AgentAccessRestriction> agentAccessRestrictions) {

        this.agentAccessRestrictions = agentAccessRestrictions;
        this.workspaceAccessChecker = workspaceAccessChecker;
    }

    void rejectRestrictedUser() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        boolean restricted = agentAccessRestrictions.stream()
            .anyMatch(agentAccessRestriction -> agentAccessRestriction.isRestricted(
                securityContext.getAuthentication()));

        if (restricted) {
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
