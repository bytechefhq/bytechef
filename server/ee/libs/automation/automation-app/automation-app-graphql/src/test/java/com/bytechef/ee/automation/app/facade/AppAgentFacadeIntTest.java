/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.userId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppAgentFacadeIntTest {

    @Autowired
    private AiAgentService aiAgentService;

    @Autowired
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppAgentFacade appAgentFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private CustomRoleScopeResolver customRoleScopeResolver;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    class AppView {

        @Test
        void testViewerCanGetAppAgents() {
            authenticate(VIEWER);

            assertThat(appAgentFacade.getAppAgents(APP)).isEmpty();
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetAppAgents() {
            authenticate(OUTSIDER);

            assertErrorType(() -> appAgentFacade.getAppAgents(APP), AppErrorType.APP_NOT_FOUND);
        }

        @Test
        void testViewerCanGetAppInstanceAgents() {
            authenticate(VIEWER);

            assertThat(appAgentFacade.getAppInstanceAgents(APP_INSTANCE)).isEmpty();
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetAppInstanceAgents() {
            authenticate(OUTSIDER);

            assertErrorType(() -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE),
                AppErrorType.APP_INSTANCE_NOT_FOUND);
        }
    }

    @Nested
    class CustomRole {

        private static final long CUSTOM_ROLE = 9L;

        @Test
        void testAppViewIsEnoughToGetWorkspaceAgents() {
            authenticateWithScopes("APP_VIEW");

            assertThat(appAgentFacade.getWorkspaceAgents(WORKSPACE_A, null)).isEmpty();
            assertThatThrownBy(() -> appAgentFacade.getWorkspaceAgentDeployments(WORKSPACE_A, null))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testDeploymentViewIsEnoughToGetWorkspaceAgentDeployments() {
            authenticateWithScopes("DEPLOYMENT_VIEW");

            assertThat(appAgentFacade.getWorkspaceAgentDeployments(WORKSPACE_A, null)).isEmpty();
        }

        @Test
        void testAppUseAloneIsDenied() {
            authenticateWithScopes("APP_USE");

            assertThatThrownBy(() -> appAgentFacade.getAppAgents(APP)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getAppAgents(APP, Map.of()))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE, 5, AppNeedChoices.empty()))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getBindableAgents(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getWorkspaceAgents(WORKSPACE_A, null))
                .isInstanceOf(AccessDeniedException.class);
        }

        private void authenticateWithScopes(String... scopes) {
            when(workspaceUserRepository.findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId(VIEWER), WORKSPACE_A))
                .thenReturn(Optional.of(WorkspaceUser.forCustomRole(userId(VIEWER), WORKSPACE_A, CUSTOM_ROLE)));
            when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE)).thenReturn(Optional.of(Set.of(scopes)));

            authenticate(VIEWER);
        }
    }

    @Nested
    class AppViewOfAVersion {

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetAppInstanceAgents() {
            authenticate(OUTSIDER);

            assertErrorType(
                () -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE, 5, AppNeedChoices.empty()),
                AppErrorType.APP_INSTANCE_NOT_FOUND);
        }

        @Test
        void testViewerIsAnsweredForAVersionOfTheAppOnly() {
            authenticate(VIEWER);

            assertErrorType(
                () -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE, 5, AppNeedChoices.empty()),
                AppErrorType.APP_VERSION_NOT_FOUND);
        }
    }

    @Nested
    class AppManage {

        @Test
        void testViewerIsDeniedGetBindableAgents() {
            authenticate(VIEWER);

            assertThatThrownBy(() -> appAgentFacade.getBindableAgents(APP_INSTANCE))
                .isInstanceOf(AccessDeniedException.class);

            verify(appCallableWorkflowResolver, never()).getBindableWorkflows(anyLong(), any());
        }

        @Test
        void testWorkspaceAdminCanGetBindableAgents() {
            authenticate(WORKSPACE_ADMIN);

            assertThat(appAgentFacade.getBindableAgents(APP_INSTANCE)).isEmpty();

            verify(appCallableWorkflowResolver).getBindableWorkflows(WORKSPACE_A, Environment.PRODUCTION);
        }
    }

    @Nested
    class AppViewInDevelopment {

        @Test
        void testViewerCanGetWorkspaceAgents() {
            authenticate(VIEWER);

            assertThat(appAgentFacade.getWorkspaceAgents(WORKSPACE_A, null)).isEmpty();

            verify(aiAgentService).getAgents(WORKSPACE_A);
        }

        @Test
        void testProductionViewerCanGetWorkspaceAgentsBecauseTheGuardIsDevelopment() {
            authenticate(PRODUCTION_VIEWER);

            assertThat(appAgentFacade.getWorkspaceAgents(WORKSPACE_A, null)).isEmpty();
        }

        @Test
        void testMemberOfAnotherWorkspaceIsDeniedGetWorkspaceAgents() {
            authenticate(OUTSIDER);

            assertThatThrownBy(() -> appAgentFacade.getWorkspaceAgents(WORKSPACE_A, null))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> appAgentFacade.getWorkspaceAgentDeployments(WORKSPACE_A, null))
                .isInstanceOf(AccessDeniedException.class);

            verify(aiAgentService, never()).getAgents(anyLong());
        }
    }
}
