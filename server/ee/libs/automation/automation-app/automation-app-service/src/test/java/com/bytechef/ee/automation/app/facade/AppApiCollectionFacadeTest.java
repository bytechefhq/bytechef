/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppApiCollectionBindingDTO;
import com.bytechef.ee.automation.app.dto.AppBindableApiCollectionDTO;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppApiCollectionFacadeTest {

    private static final long APP_ID = 1L;
    private static final long APP_INSTANCE_ID = 11L;
    private static final long WORKSPACE_ID = 7L;

    @Mock
    private ApiCollectionService apiCollectionService;

    @Mock
    private AppApiCollectionResolver appApiCollectionResolver;

    @Mock
    private AppApiCollectionService appApiCollectionService;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ResourceVisibilityResolver resourceVisibilityResolver;

    private AppApiCollectionFacadeImpl appApiCollectionFacade;

    @BeforeEach
    void beforeEach() {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setAppId(APP_ID);
        appInstance.setWorkspaceId(WORKSPACE_ID);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setProjectDeploymentId(90L);

        lenient().when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(appInstance);

        appApiCollectionFacade = new AppApiCollectionFacadeImpl(
            apiCollectionService, appApiCollectionResolver, appApiCollectionService,
            new AppBindableApiCollectionsImpl(
                appApiCollectionResolver,
                new AppProjectVisibilityImpl(projectDeploymentService, projectService, resourceVisibilityResolver),
                projectDeploymentService, projectService),
            appInstanceService, projectDeploymentService, projectService);
    }

    @Test
    void testBindingsReportUnavailable() {
        ApiCollection disabledApiCollection = apiCollection(21L, 11L);

        stubDeployment(11L, 3L, false);

        when(appApiCollectionService.getBindings(APP_INSTANCE_ID))
            .thenReturn(List.of(binding(5L, 21L), binding(6L, 22L)));
        when(apiCollectionService.fetchApiCollection(21L)).thenReturn(Optional.of(disabledApiCollection));
        when(apiCollectionService.fetchApiCollection(22L)).thenReturn(Optional.empty());
        when(appApiCollectionResolver.resolve(eq(WORKSPACE_ID), eq(Environment.PRODUCTION), anyLong()))
            .thenReturn(Optional.empty());

        assertThat(appApiCollectionFacade.getApiCollectionBindings(APP_INSTANCE_ID)).containsExactly(
            new AppApiCollectionBindingDTO(5L, APP_INSTANCE_ID, 21L, "CRM 21", "crm-21", 2, 3L, "Project 3", false, 11L,
                4),
            new AppApiCollectionBindingDTO(6L, APP_INSTANCE_ID, 22L, "#22", null, 0, 0L, null, false, null, null));
    }

    @Test
    void testBindableApiCollectionsLeaveOutInvisibleProjects() {
        ApiCollection visibleApiCollection = apiCollection(21L, 11L);
        ApiCollection hiddenApiCollection = apiCollection(22L, 12L);

        stubDeployment(11L, 3L, false);
        stubDeployment(12L, 4L, true);
        stubVisibleProjects(3L);

        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(visibleApiCollection, hiddenApiCollection));

        assertThat(appApiCollectionFacade.getBindableApiCollections(APP_INSTANCE_ID)).containsExactly(
            new AppBindableApiCollectionDTO(21L, "CRM 21", "crm-21", 2, 3L, "Project 3", false));
    }

    @Test
    void testEveryFacadeMethodIsGated() throws Exception {
        Map<String, String> expectedExpressions = Map.of(
            "getApiCollectionBindings", "@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')",
            "getBindableApiCollections", "@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')");

        Method[] facadeMethods = AppApiCollectionFacade.class.getDeclaredMethods();

        assertThat(facadeMethods).hasSameSizeAs(expectedExpressions.entrySet());

        for (Method facadeMethod : facadeMethods) {
            Method implementationMethod = AppApiCollectionFacadeImpl.class.getMethod(
                facadeMethod.getName(), facadeMethod.getParameterTypes());

            PreAuthorize preAuthorize = Objects.requireNonNull(
                implementationMethod.getAnnotation(PreAuthorize.class), facadeMethod.getName());

            assertThat(preAuthorize.value()).isEqualTo(expectedExpressions.get(facadeMethod.getName()));
        }
    }

    private void stubDeployment(long projectDeploymentId, long projectId, boolean enabled) {
        Project project = project(projectId);
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnabled(enabled);
        projectDeployment.setId(projectDeploymentId);
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(4);

        lenient().when(projectDeploymentService.fetchProjectDeployment(projectDeploymentId))
            .thenReturn(Optional.of(projectDeployment));
        lenient().when(projectService.fetchProject(projectId))
            .thenReturn(Optional.of(project));
    }

    private void stubVisibleProjects(Long... projectIds) {
        when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(WORKSPACE_ID), any()))
            .thenReturn(Set.of(projectIds));
    }

    private static ApiCollection apiCollection(long id, long projectDeploymentId) {
        ApiCollection apiCollection = new ApiCollection();

        apiCollection.setCollectionVersion(2);
        apiCollection.setContextPath("crm-" + id);
        apiCollection.setId(id);
        apiCollection.setName("CRM " + id);
        apiCollection.setProjectDeploymentId(projectDeploymentId);

        return apiCollection;
    }

    private static AppApiCollection binding(long id, long apiCollectionId) {
        AppApiCollection appApiCollection = new AppApiCollection();

        appApiCollection.setApiCollectionId(apiCollectionId);
        appApiCollection.setAppInstanceId(APP_INSTANCE_ID);
        appApiCollection.setId(id);

        return appApiCollection;
    }

    private static Project project(long id) {
        Project project = mock(Project.class);

        lenient().when(project.getId())
            .thenReturn(id);
        lenient().when(project.getName())
            .thenReturn("Project " + id);
        lenient().when(project.getVisibility())
            .thenReturn(ResourceVisibility.WORKSPACE);
        lenient().when(project.getCreatedBy())
            .thenReturn("alice");

        return project;
    }
}
