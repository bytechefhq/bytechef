/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppBindableWorkflowDTO;
import com.bytechef.ee.automation.app.dto.AppCallableWorkflowDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowBindingDTO;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.BindableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppWorkflowFacadeTest {

    private static final String FIRST_UUID = "0b0f3a3e-0000-4000-8000-000000000001";
    private static final String PROJECT_UUID = "44444444-4444-4444-8444-444444444444";
    private static final String SECOND_UUID = "0b0f3a3e-0000-4000-8000-000000000002";

    @Mock
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppWorkflowService appWorkflowService;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ResourceVisibilityResolver resourceVisibilityResolver;

    private AppInstance appInstance;
    private AppWorkflowFacadeImpl appWorkflowFacade;

    @BeforeEach
    void beforeEach() {
        appInstance = new AppInstance();

        appInstance.setId(1L);
        appInstance.setAppId(2L);
        appInstance.setWorkspaceId(7L);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setProjectDeploymentId(90L);

        appWorkflowFacade = new AppWorkflowFacadeImpl(
            appCallableWorkflowResolver, appInstanceService,
            new AppProjectVisibilityImpl(projectDeploymentService, projectService, resourceVisibilityResolver),
            appWorkflowService, projectDeploymentService);
    }

    @Test
    void testGetWorkflowBindingsMarksUnresolvableBindingsUnavailable() {
        AppWorkflow resolvable = appWorkflow(5L, "approve_refund", 11L, FIRST_UUID);
        AppWorkflow unresolvable = appWorkflow(6L, "cancel_order", 12L, SECOND_UUID);

        when(appInstanceService.getAppInstance(1L)).thenReturn(appInstance);
        when(appWorkflowService.getBindings(1L)).thenReturn(List.of(resolvable, unresolvable));
        when(appCallableWorkflowResolver.resolve(7L, Environment.PRODUCTION, 11L, FIRST_UUID))
            .thenReturn(Optional.of(callableWorkflow("Approve refund", null)));
        when(appCallableWorkflowResolver.resolve(7L, Environment.PRODUCTION, 12L, SECOND_UUID))
            .thenReturn(Optional.empty());
        when(projectDeploymentService.fetchProjectDeployment(11L))
            .thenReturn(Optional.of(projectDeployment(11L, 3L, "Refunds")));
        when(projectDeploymentService.fetchProjectDeployment(12L)).thenReturn(Optional.empty());

        List<AppWorkflowBindingDTO> bindings = appWorkflowFacade.getWorkflowBindings(1L);

        assertThat(bindings).containsExactly(
            new AppWorkflowBindingDTO(5L, 1L, "approve_refund", 11L, FIRST_UUID, "Refunds", "Approve refund", true),
            new AppWorkflowBindingDTO(6L, 1L, "cancel_order", 12L, SECOND_UUID, null, null, false));
    }

    @Test
    void testGetBindableWorkflowsLeavesOutProjectsTheCallerCannotSee() {
        Project visibleProject = project(3L, "Refund project", ResourceVisibility.WORKSPACE, "alice");
        Project hiddenProject = project(4L, "Secret project", ResourceVisibility.PRIVATE, "bob");

        BindableWorkflow visibleWorkflow = new BindableWorkflow(
            projectDeployment(11L, 3L, "Refunds"), visibleProject, FIRST_UUID,
            callableWorkflow("Approve refund", "Approves a refund"), false);
        BindableWorkflow hiddenWorkflow = new BindableWorkflow(
            projectDeployment(12L, 4L, "Secrets"), hiddenProject, SECOND_UUID, callableWorkflow("Leak", null), false);

        when(appInstanceService.getAppInstance(1L)).thenReturn(appInstance);
        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.PRODUCTION))
            .thenReturn(List.of(visibleWorkflow, hiddenWorkflow));
        when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(7L), any())).thenReturn(Set.of(3L));

        List<AppBindableWorkflowDTO> bindableWorkflows = appWorkflowFacade.getBindableWorkflows(1L);

        assertThat(bindableWorkflows).containsExactly(
            new AppBindableWorkflowDTO(
                11L, "Refunds", "Refund project", FIRST_UUID, "Approve refund", "Approves a refund"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<VisibilityRecord>> recordsCaptor = ArgumentCaptor.forClass(Collection.class);

        verify(resourceVisibilityResolver).filterVisibleIds(eq("Project"), eq(7L), recordsCaptor.capture());

        assertThat(recordsCaptor.getValue()).containsExactly(
            new VisibilityRecord(3L, ResourceVisibility.WORKSPACE, "alice"),
            new VisibilityRecord(4L, ResourceVisibility.PRIVATE, "bob"));
    }

    @Test
    void testAgentIsNotOfferedButStillResolves() {
        Project project = project(3L, "Refund project", ResourceVisibility.WORKSPACE, "alice");
        BindableWorkflow agent = new BindableWorkflow(
            projectDeployment(11L, 3L, "Refunds"), project, FIRST_UUID, callableWorkflow("Helper", null), true);

        when(appInstanceService.getAppInstance(1L)).thenReturn(appInstance);
        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.PRODUCTION)).thenReturn(List.of(agent));
        lenient().when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(7L), any()))
            .thenReturn(Set.of(3L));
        when(appWorkflowService.getBindings(1L)).thenReturn(List.of(appWorkflow(5L, "helper", 11L, FIRST_UUID)));
        when(appCallableWorkflowResolver.resolve(7L, Environment.PRODUCTION, 11L, FIRST_UUID))
            .thenReturn(Optional.of(callableWorkflow("Helper", null)));

        assertThat(appWorkflowFacade.getBindableWorkflows(1L)).isEmpty();
        assertThat(appWorkflowFacade.getWorkflowBindings(1L))
            .extracting(AppWorkflowBindingDTO::available)
            .containsExactly(true);
    }

    @Test
    void testCallableWorkflowsLeaveAgentsOut() {
        Project project = project(3L, "Refund project", ResourceVisibility.WORKSPACE, "alice");

        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.DEVELOPMENT)).thenReturn(List.of(
            new BindableWorkflow(
                projectDeployment(11L, 3L, "Refunds"), project, FIRST_UUID, callableWorkflow("Helper", null), true)));
        lenient().when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(7L), any()))
            .thenReturn(Set.of(3L));

        assertThat(appWorkflowFacade.getCallableWorkflows(7L, null)).isEmpty();
    }

    @Test
    void testGetBindableWorkflowsDoesNotAskTheResolverWhenThereAreNone() {
        when(appInstanceService.getAppInstance(1L)).thenReturn(appInstance);
        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.PRODUCTION)).thenReturn(List.of());

        assertThat(appWorkflowFacade.getBindableWorkflows(1L)).isEmpty();

        verifyNoInteractions(resourceVisibilityResolver);
    }

    @Test
    void testGetCallableWorkflowsListsDevelopmentWorkflowsOfVisibleProjects() {
        Project visibleProject = project(3L, "Refund project", ResourceVisibility.WORKSPACE, "alice");
        Project hiddenProject = project(4L, "Secret project", ResourceVisibility.PRIVATE, "bob");

        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.DEVELOPMENT)).thenReturn(List.of(
            new BindableWorkflow(
                projectDeployment(11L, 3L, "Refunds"), visibleProject, FIRST_UUID,
                new CallableWorkflow("wf-2", "trigger_1", "Approve refund", null, "{}", null, Map.of()), false),
            new BindableWorkflow(
                projectDeployment(12L, 4L, "Secrets"), hiddenProject, SECOND_UUID, callableWorkflow("Leak", null),
                false)));
        when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(7L), any())).thenReturn(Set.of(3L));

        assertThat(appWorkflowFacade.getCallableWorkflows(7L, null)).containsExactly(
            new AppCallableWorkflowDTO(11L, FIRST_UUID, "Approve refund", 3L, PROJECT_UUID, "Refund project", "{}"));
    }

    @Test
    void testGetCallableWorkflowsKeepsOnlyTheGivenProject() {
        Project refunds = project(3L, "Refund project", ResourceVisibility.WORKSPACE, "alice");
        Project orders = project(4L, "Order project", ResourceVisibility.WORKSPACE, "alice");

        when(appCallableWorkflowResolver.getBindableWorkflows(7L, Environment.DEVELOPMENT)).thenReturn(List.of(
            new BindableWorkflow(
                projectDeployment(11L, 3L, "Refunds"), refunds, FIRST_UUID, callableWorkflow("Refund", null), false),
            new BindableWorkflow(
                projectDeployment(12L, 4L, "Orders"), orders, SECOND_UUID, callableWorkflow("Order", null), false)));
        when(resourceVisibilityResolver.filterVisibleIds(eq("Project"), eq(7L), any())).thenReturn(Set.of(3L, 4L));

        assertThat(appWorkflowFacade.getCallableWorkflows(7L, 4L))
            .extracting(AppCallableWorkflowDTO::workflowUuid)
            .containsExactly(SECOND_UUID);
    }

    @Test
    void testEveryFacadeMethodIsGated() throws Exception {
        Map<String, String> expectedExpressions = Map.of(
            "getWorkflowBindings", "@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')",
            "getBindableWorkflows", "@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')",
            "getCallableWorkflows",
            "hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', " +
                "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)");

        Method[] facadeMethods = AppWorkflowFacade.class.getDeclaredMethods();

        assertThat(facadeMethods).hasSameSizeAs(expectedExpressions.entrySet());

        for (Method facadeMethod : facadeMethods) {
            Method implementationMethod = AppWorkflowFacadeImpl.class.getMethod(
                facadeMethod.getName(), facadeMethod.getParameterTypes());

            PreAuthorize preAuthorize = Objects.requireNonNull(
                implementationMethod.getAnnotation(PreAuthorize.class), facadeMethod.getName());

            assertThat(preAuthorize.value()).isEqualTo(expectedExpressions.get(facadeMethod.getName()));
        }
    }

    private static AppWorkflow appWorkflow(long id, String workflowKey, long projectDeploymentId, String workflowUuid) {
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setAppInstanceId(1L);
        appWorkflow.setId(id);
        appWorkflow.setProjectDeploymentId(projectDeploymentId);
        appWorkflow.setWorkflowKey(workflowKey);

        WorkflowNeed need = new WorkflowNeed(UUID.randomUUID(), workflowUuid, null, null);

        appWorkflow.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));

        return appWorkflow;
    }

    private static CallableWorkflow callableWorkflow(String label, String description) {
        return new CallableWorkflow("wf-2", "trigger_1", label, description, null, null, Map.of());
    }

    private static Project project(long id, String name, ResourceVisibility visibility, String createdBy) {
        Project project = mock(Project.class);

        lenient().when(project.getId())
            .thenReturn(id);
        lenient().when(project.getName())
            .thenReturn(name);
        lenient().when(project.getUuid())
            .thenReturn(PROJECT_UUID);
        lenient().when(project.getVisibility())
            .thenReturn(visibility);
        lenient().when(project.getCreatedBy())
            .thenReturn(createdBy);

        return project;
    }

    private static ProjectDeployment projectDeployment(long id, long projectId, String name) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(id);
        projectDeployment.setName(name);
        projectDeployment.setProjectId(projectId);

        return projectDeployment;
    }
}
