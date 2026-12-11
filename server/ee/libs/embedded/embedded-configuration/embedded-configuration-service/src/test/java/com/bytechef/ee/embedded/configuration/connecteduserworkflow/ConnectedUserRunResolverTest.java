/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserRunResolverTest {

    private static final ConnectedUserRun CONNECTED_USER_RUN = new ConnectedUserRun(
        42L, "user-1", Environment.PRODUCTION, null);

    private final ActionContextAware actionContext = mock(ActionContextAware.class);
    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver = mock(
        ConnectedUserProjectDeploymentResolver.class);
    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private ConnectedUserRunResolver connectedUserRunResolver;

    @BeforeEach
    void beforeEach() {
        connectedUserRunResolver = new ConnectedUserRunResolverImpl(
            connectedUserProjectDeploymentResolver, connectedUserProjectService, connectedUserService,
            projectDeploymentService, projectWorkflowService, workflowService);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testConnectedUserAuthenticationWithoutWorkflowResolvesThatUser() {
        stubConnectedUser();

        setAuthentication(ConnectedUserRunAuthentication.of(CONNECTED_USER_RUN));

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(actionContext);

        assertThat(connectedUserRun).contains(CONNECTED_USER_RUN);
    }

    @Test
    void testAdminAuthenticationWithoutWorkflowResolvesNothing() {
        setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
    }

    @Test
    void testNoAuthenticationWithoutWorkflowResolvesNothing() {
        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
    }

    @Test
    void testConnectedUserAuthenticationWithoutAConnectedUserResolvesNothing() {
        setConnectedUserAuthentication(0L);

        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
        verifyNoInteractions(connectedUserService);
    }

    @Test
    void testConnectedUserAuthenticationWithANegativeConnectedUserIdResolvesNothing() {
        setConnectedUserAuthentication(-1L);

        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
        verifyNoInteractions(connectedUserService);
    }

    @Test
    void testOtherPlatformTypeWithoutWorkflowResolvesTheAuthenticatedUser() {
        stubConnectedUser();

        setAuthentication(ConnectedUserRunAuthentication.of(CONNECTED_USER_RUN));

        when(actionContext.getPlatformType()).thenReturn(PlatformType.EMBEDDED);

        assertThat(connectedUserRunResolver.resolve(actionContext)).contains(CONNECTED_USER_RUN);
        verifyNoInteractions(workflowService);
    }

    @Test
    void testWorkflowRunIgnoresTheSecurityContext() {
        setAuthentication(ConnectedUserRunAuthentication.of(CONNECTED_USER_RUN));

        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getWorkflowId()).thenReturn("workflow-1");

        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
    }

    @Test
    void testRunOutsideAWorkflowDoesNotCheckTheFixedTarget() {
        stubConnectedUser();

        setAuthentication(ConnectedUserRunAuthentication.of(CONNECTED_USER_RUN));

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(actionContext);

        assertThat(connectedUserRun).contains(CONNECTED_USER_RUN);

        verifyNoInteractions(workflowService);
    }

    private static void setConnectedUserAuthentication(long connectedUserId) {
        Authentication authentication = mock(
            Authentication.class, withSettings().extraInterfaces(ConnectedUserAuthentication.class));

        when(authentication.isAuthenticated()).thenReturn(true);
        when(((ConnectedUserAuthentication) authentication).connectedUserId()).thenReturn(connectedUserId);

        setAuthentication(authentication);
    }

    private static void setAuthentication(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(authentication);
    }

    private void stubConnectedUser() {
        ConnectedUser connectedUser = new ConnectedUser();

        connectedUser.setEnvironment(Environment.PRODUCTION);
        connectedUser.setExternalId("user-1");

        when(connectedUserService.getConnectedUser(42L)).thenReturn(connectedUser);
    }
}
