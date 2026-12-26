/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = EnvironmentFacadeAuthorizationIntTest.EnvironmentFacadeAuthorizationIntTestConfiguration.class,
    properties = "bytechef.edition=ee")
@MockitoBean(types = {
    ComponentConnectionFacade.class, ConnectionDefinitionService.class, ProjectCodeWorkflowService.class,
    ProjectDeploymentWorkflowService.class, ProjectOwnershipService.class, ProjectWorkflowFacade.class,
    WorkflowService.class
})
class EnvironmentFacadeAuthorizationIntTest {

    private static final Environment ENVIRONMENT = Environment.STAGING;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private EnvironmentConnectionFacade environmentConnectionFacade;

    @Autowired
    private EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade;

    @Autowired
    private EnvironmentProjectFacade environmentProjectFacade;

    @Autowired
    private PermissionService permissionService;

    @MockitoBean
    private ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoBean
    private ProjectDeploymentService projectDeploymentService;

    @MockitoBean
    private ProjectFacade projectFacade;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private ProjectWorkflowService projectWorkflowService;

    @MockitoBean
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @BeforeEach
    void beforeEach() {
        reset(permissionService);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCallerWithoutTheScopeIsDeniedBeforeAnyLookup() {
        assertDenied("PROJECT_DELETE", () -> environmentProjectFacade.deleteProject(WORKSPACE_ID, ENVIRONMENT, 1L));
        assertDenied("WORKFLOW_DELETE", () -> environmentProjectFacade.deleteWorkflow(WORKSPACE_ID, "workflow"));
        assertDenied("WORKFLOW_VIEW", () -> environmentProjectFacade.getProject(WORKSPACE_ID, 1L));
        assertDenied("WORKFLOW_VIEW", () -> environmentProjectFacade.getProjectWorkflows(WORKSPACE_ID, 1L));
        assertDenied("WORKFLOW_VIEW", () -> environmentProjectFacade.getProjects(WORKSPACE_ID));
        assertDeniedInEnvironment(
            "DEPLOYMENT_CREATE",
            () -> environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, ENVIRONMENT, 1L, null, null, null, false, List.of()));
        assertDeniedInEnvironment(
            "DEPLOYMENT_EDIT",
            () -> environmentProjectDeploymentFacade.createWorkflowExecution(
                WORKSPACE_ID, ENVIRONMENT, 1L, "workflow"));
        assertDeniedInEnvironment(
            "DEPLOYMENT_DELETE",
            () -> environmentProjectDeploymentFacade.deleteProjectDeployment(WORKSPACE_ID, ENVIRONMENT, 1L));
        assertDeniedInEnvironment(
            "DEPLOYMENT_EDIT",
            () -> environmentProjectDeploymentFacade.enableProjectDeployment(WORKSPACE_ID, ENVIRONMENT, 1L, true));
        assertDeniedInEnvironment(
            "DEPLOYMENT_CREATE",
            () -> environmentProjectDeploymentFacade.updateProjectDeploymentVersion(
                WORKSPACE_ID, ENVIRONMENT, 1L, 1, List.of()));
        assertDeniedInEnvironment(
            "DEPLOYMENT_VIEW",
            () -> environmentProjectDeploymentFacade.getProjectDeployment(WORKSPACE_ID, ENVIRONMENT, 1L));
        assertDeniedInEnvironment(
            "DEPLOYMENT_VIEW",
            () -> environmentProjectDeploymentFacade.getProjectDeployments(WORKSPACE_ID, ENVIRONMENT, null));
        assertDeniedInEnvironment(
            "CONNECTION_CREATE",
            () -> environmentConnectionFacade.createConnection(
                WORKSPACE_ID, ENVIRONMENT, "name", "acme", null, null, Map.of()));
        assertDeniedInEnvironment(
            "CONNECTION_DELETE",
            () -> environmentConnectionFacade.deleteConnection(WORKSPACE_ID, ENVIRONMENT, 1L));

        verifyNoInteractions(
            projectDeploymentFacade, projectDeploymentService, projectFacade, projectService, projectWorkflowService,
            workspaceConnectionFacade);
    }

    @Test
    void testCallerWithTheScopePassesTheGate() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "WORKFLOW_VIEW")).thenReturn(true);

        environmentProjectFacade.getProjects(WORKSPACE_ID);

        verify(projectFacade).getWorkspaceProjects(null, null, false, null, null, null, WORKSPACE_ID);
    }

    private void assertDenied(String scope, ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).isInstanceOf(AccessDeniedException.class);

        verify(permissionService, atLeastOnce())
            .hasResourceScope(WORKSPACE_ID, "Workspace", scope);

        reset(permissionService);
    }

    private void assertDeniedInEnvironment(String scope, ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).isInstanceOf(AccessDeniedException.class);

        verify(permissionService, atLeastOnce())
            .hasWorkspaceScope(WORKSPACE_ID, scope, ENVIRONMENT);

        reset(permissionService);
    }

    @SpringBootConfiguration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        EnvironmentConnectionFacadeImpl.class, EnvironmentProjectDeploymentFacadeImpl.class,
        EnvironmentProjectFacadeImpl.class
    })
    static class EnvironmentFacadeAuthorizationIntTestConfiguration {

        @Bean("permissionService")
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}
