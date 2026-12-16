/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.dto.AppApiCollectionBindingDTO;
import com.bytechef.ee.automation.app.dto.AppBindableApiCollectionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService.BindResult;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.exception.ConfigurationException;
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
import org.mockito.InOrder;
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
    private AppAuditPublisher appAuditPublisher;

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

        lenient().when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(appInstance);

        appApiCollectionFacade = new AppApiCollectionFacadeImpl(
            apiCollectionService, appApiCollectionResolver, appApiCollectionService, appAuditPublisher,
            new AppBindableApiCollectionsImpl(
                appApiCollectionResolver,
                new AppProjectVisibilityImpl(projectDeploymentService, projectService, resourceVisibilityResolver),
                projectDeploymentService, projectService),
            appInstanceService, projectDeploymentService, projectService);
    }

    @Test
    void testBindingToATerminatedInstanceIsRefused() {
        AppInstance terminatedAppInstance = new AppInstance();

        terminatedAppInstance.setId(APP_INSTANCE_ID);
        terminatedAppInstance.setAppId(APP_ID);
        terminatedAppInstance.setWorkspaceId(WORKSPACE_ID);
        terminatedAppInstance.setEnvironment(Environment.PRODUCTION);
        terminatedAppInstance.setStatus(AppInstanceStatus.TERMINATED);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(terminatedAppInstance);

        assertThatThrownBy(() -> appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, 21L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_INSTANCE_TERMINATED.getErrorKey());

        verify(appApiCollectionService, never()).bind(anyLong(), anyLong());
    }

    @Test
    void testApiCollectionBindingRefusedForByteChef() {
        AppInstance byteChefAppInstance = new AppInstance();

        byteChefAppInstance.setId(APP_INSTANCE_ID);
        byteChefAppInstance.setAppId(APP_ID);
        byteChefAppInstance.setWorkspaceId(WORKSPACE_ID);
        byteChefAppInstance.setEnvironment(Environment.PRODUCTION);
        byteChefAppInstance.setHostingTarget(AppHostingTarget.BYTECHEF);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(byteChefAppInstance);

        assertThatThrownBy(() -> appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, 21L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey());

        verify(appApiCollectionService, never()).bind(anyLong(), anyLong());
    }

    @Test
    void testBindPublishesAudit() {
        ApiCollection apiCollection = apiCollection(21L, 11L);

        stubDeployment(11L, 3L, true);
        stubVisibleProjects(3L);

        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(apiCollection));
        when(appApiCollectionService.bind(APP_INSTANCE_ID, 21L)).thenReturn(new BindResult(binding(5L, 21L), true));
        when(apiCollectionService.fetchApiCollection(21L)).thenReturn(Optional.of(apiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.PRODUCTION, 21L))
            .thenReturn(Optional.of(apiCollection));

        AppApiCollectionBindingDTO binding = appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, 21L);

        assertThat(binding).isEqualTo(
            new AppApiCollectionBindingDTO(5L, APP_INSTANCE_ID, 21L, "CRM 21", "crm-21", 2, 3L, "Project 3", true, 11L,
                4));

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_API_COLLECTION_BOUND, APP_ID,
            Map.of("appInstanceId", APP_INSTANCE_ID, "apiCollectionId", 21L, "name", "CRM 21"));
    }

    @Test
    void testBindApiCollectionLocksTheInstanceBeforeWriting() {
        ApiCollection apiCollection = apiCollection(21L, 11L);

        stubDeployment(11L, 3L, true);
        stubVisibleProjects(3L);

        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(apiCollection));
        when(appApiCollectionService.bind(APP_INSTANCE_ID, 21L)).thenReturn(new BindResult(binding(5L, 21L), true));
        when(apiCollectionService.fetchApiCollection(21L)).thenReturn(Optional.of(apiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.PRODUCTION, 21L))
            .thenReturn(Optional.of(apiCollection));

        appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, 21L);

        InOrder lockOrder = inOrder(appInstanceService, appApiCollectionService);

        lockOrder.verify(appInstanceService)
            .lockAppInstance(APP_INSTANCE_ID);
        lockOrder.verify(appApiCollectionService)
            .bind(APP_INSTANCE_ID, 21L);
    }

    @Test
    void testUnbindApiCollectionLocksTheInstanceBeforeWriting() {
        when(appApiCollectionService.unbind(APP_INSTANCE_ID, 21L)).thenReturn(true);

        appApiCollectionFacade.unbindApiCollection(APP_INSTANCE_ID, 21L);

        InOrder lockOrder = inOrder(appInstanceService, appApiCollectionService);

        lockOrder.verify(appInstanceService)
            .lockAppInstance(APP_INSTANCE_ID);
        lockOrder.verify(appApiCollectionService)
            .unbind(APP_INSTANCE_ID, 21L);
    }

    @Test
    void testRebindDoesNotPublishAudit() {
        ApiCollection apiCollection = apiCollection(21L, 11L);

        stubDeployment(11L, 3L, true);
        stubVisibleProjects(3L);

        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(apiCollection));
        when(appApiCollectionService.bind(APP_INSTANCE_ID, 21L)).thenReturn(new BindResult(binding(5L, 21L), false));
        when(apiCollectionService.fetchApiCollection(21L)).thenReturn(Optional.of(apiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.PRODUCTION, 21L))
            .thenReturn(Optional.of(apiCollection));

        AppApiCollectionBindingDTO binding = appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, 21L);

        assertThat(binding.id()).isEqualTo(5L);

        verify(appAuditPublisher, never()).publish(any(), anyLong(), any());
    }

    @Test
    void testBindRefusesCollectionNotBindable() {
        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(apiCollection(22L, 12L)));

        assertNotBindable(21L);
    }

    @Test
    void testBindRefusesInvisibleProject() {
        stubDeployment(11L, 3L, true);
        stubVisibleProjects();

        when(appApiCollectionResolver.getBindableApiCollections(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(List.of(apiCollection(21L, 11L)));

        assertNotBindable(21L);
    }

    @Test
    void testUnbindPublishesOnlyWhenDeleted() {
        when(appApiCollectionService.unbind(APP_INSTANCE_ID, 21L)).thenReturn(true);
        when(appApiCollectionService.unbind(APP_INSTANCE_ID, 22L)).thenReturn(false);

        appApiCollectionFacade.unbindApiCollection(APP_INSTANCE_ID, 21L);
        appApiCollectionFacade.unbindApiCollection(APP_INSTANCE_ID, 22L);

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_API_COLLECTION_UNBOUND, APP_ID,
            Map.of("appInstanceId", APP_INSTANCE_ID, "apiCollectionId", 21L));
        verify(appAuditPublisher, never()).publish(
            eq(AppAuditEvent.APP_API_COLLECTION_UNBOUND), eq(APP_ID),
            eq(Map.of("appInstanceId", APP_INSTANCE_ID, "apiCollectionId", 22L)));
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
            "getApiCollectionBindings", "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')",
            "getBindableApiCollections", "hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')",
            "bindApiCollection", "hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')",
            "unbindApiCollection", "hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')");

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

    private void assertNotBindable(long apiCollectionId) {
        assertThatThrownBy(() -> appApiCollectionFacade.bindApiCollection(APP_INSTANCE_ID, apiCollectionId))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_API_COLLECTION_NOT_BINDABLE.getErrorKey());

        verify(appApiCollectionService, never()).bind(anyLong(), anyLong());
        verify(appAuditPublisher, never()).publish(any(AppAuditEvent.class), anyLong(), anyMap());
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
