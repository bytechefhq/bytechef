/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ee.ai.hub.approval.AiHubToolApproval;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalFacade;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.approval.AiHubToolApprovalRuleFacade;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubRestrictedUserRejectionTest {

    private final WorkspaceAccessChecker permissionService = mock(WorkspaceAccessChecker.class);

    @BeforeEach
    void authenticateRestrictedUser() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        AiHubWorkspaceAccessTestSupport.RestrictedAuthentication authentication =
            mock(AiHubWorkspaceAccessTestSupport.RestrictedAuthentication.class);

        when(authentication.isAuthenticated()).thenReturn(true);

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testVerifyViewerRefusesARestrictedUserBeforeTheRoleLookup() {
        assertThatThrownBy(() -> AiHubWorkspaceAccessTestSupport.workspaceAccess(permissionService)
            .verifyViewer(7L))
                .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(permissionService);
    }

    @Test
    void testToolApprovalResolutionRefusesARestrictedUser() {
        AiHubToolApprovalFacade toolApprovalFacade = mock(AiHubToolApprovalFacade.class);

        AiHubToolApprovalGraphQlController controller =
            new AiHubToolApprovalGraphQlController(
                toolApprovalFacade, AiHubWorkspaceAccessTestSupport.workspaceAccess(permissionService));

        assertThatThrownBy(() -> controller.resolveAiHubToolApproval(7L, 42L, true, null))
            .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(toolApprovalFacade, permissionService);
    }

    @Test
    void testToolApprovalRuleEntryPointsRefuseARestrictedUser() {
        AiHubToolApprovalRuleFacade toolApprovalRuleFacade = mock(AiHubToolApprovalRuleFacade.class);

        AiHubToolApprovalRuleGraphQlController controller =
            new AiHubToolApprovalRuleGraphQlController(
                toolApprovalRuleFacade,
                AiHubWorkspaceAccessTestSupport.workspaceAccess(mock(WorkspaceAccessChecker.class)));

        assertThatThrownBy(() -> controller.aiHubToolApprovalRules(7L))
            .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(controller::aiHubToolApprovalDefaultToolNames)
            .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> controller.createAiHubToolApprovalRule(
            7L, AiHubToolApproval.ToolKind.CATALOG, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> controller.deleteAiHubToolApprovalRule(7L, 42L))
            .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(toolApprovalRuleFacade);
    }
}
