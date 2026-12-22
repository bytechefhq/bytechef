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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppApiCollectionDTO;
import com.bytechef.ee.automation.app.dto.AppApiEndpointDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.ApiCollectionReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppApiExecutionFacadeTest {

    private static final long APP_ID = 5L;
    private static final long APP_INSTANCE_ID = 15L;
    private static final String TENANT_ID = "public";
    private static final long WORKSPACE_ID = 7L;

    private final ApiCollectionEndpointService apiCollectionEndpointService = mock(ApiCollectionEndpointService.class);
    private final ApiCollectionService apiCollectionService = mock(ApiCollectionService.class);
    private final AppApiCollectionResolver appApiCollectionResolver = mock(AppApiCollectionResolver.class);
    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final AppReachResolver appReachResolver = mock(AppReachResolver.class);
    private final AppService appService = mock(AppService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService =
        mock(ProjectDeploymentWorkflowService.class);
    private final ExternalInvocationRecorder toolExecutionRecorder = mock(ExternalInvocationRecorder.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private AppApiExecutionFacade appApiExecutionFacade;

    @BeforeEach
    void beforeEach() {
        appApiExecutionFacade = new AppApiExecutionFacadeImpl(
            apiCollectionEndpointService, apiCollectionService, appApiCollectionResolver, appInstanceService,
            appReachResolver, appService, projectDeploymentWorkflowService, toolExecutionRecorder, workflowService);

        SecurityContextHolder.getContext()
            .setAuthentication(
                new TestingAuthenticationToken(
                    new AppPrincipal(TENANT_ID, APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.DEVELOPMENT), null));

        when(appService.getApp(APP_ID)).thenReturn(app(AppStatus.ACTIVE));
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance());
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCallableCollectionsExcludeUnavailable() {
        ApiCollection crmApiCollection = apiCollection(21L, "crm");
        ApiCollection billingApiCollection = apiCollection(22L, "billing");
        ApiCollection supportApiCollection = apiCollection(23L, "support");

        when(appReachResolver.getReach(any())).thenReturn(reach(21L, 22L, 23L));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 21L))
            .thenReturn(Optional.of(crmApiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 22L))
            .thenReturn(Optional.empty());
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 23L))
            .thenReturn(Optional.of(supportApiCollection));
        when(apiCollectionService.fetchApiCollection(22L)).thenReturn(Optional.of(billingApiCollection));

        assertThat(appApiExecutionFacade.getCallableApiCollections())
            .containsExactly(crmApiCollection, supportApiCollection);
        assertThat(appApiExecutionFacade.getUnavailableApiCollections()).containsExactly(billingApiCollection);

        verify(appReachResolver, times(2)).getReach(any());
    }

    @Test
    void testDisabledAppThrows() {
        when(appService.getApp(APP_ID)).thenReturn(app(AppStatus.SUSPENDED));

        assertThatThrownBy(() -> appApiExecutionFacade.getCallableApiCollections())
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_DISABLED.getErrorKey());
        assertThatThrownBy(() -> appApiExecutionFacade.getApiCollections())
            .isInstanceOf(ConfigurationException.class);
        assertThatThrownBy(
            () -> appApiExecutionFacade.recordApiCall("crm", "getContact", () -> "called", called -> 200))
                .isInstanceOf(ConfigurationException.class);

        verify(appReachResolver, never()).getReach(any());
    }

    @Test
    void testSchemasNullWhenTriggerUnreadable() {
        ApiCollection crmApiCollection = apiCollection(21L, "crm");

        when(appReachResolver.getReach(any())).thenReturn(
            new AppReach(
                List.of(
                    apiCollectionReach(21L, "getContact", "createContact", "deleteContact"), apiCollectionReach(99L)),
                List.of(), List.of(), List.of()));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 21L))
            .thenReturn(Optional.of(crmApiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 99L))
            .thenReturn(Optional.empty());
        when(apiCollectionService.fetchApiCollection(99L)).thenReturn(Optional.empty());
        when(apiCollectionEndpointService.getApiEndpoints(21L)).thenReturn(
            List.of(
                endpoint("getContact", HttpMethod.GET, "contacts/{id}", 31L),
                endpoint("createContact", HttpMethod.POST, "contacts", 32L),
                endpoint("deleteContact", HttpMethod.DELETE, "contacts/{id}", 33L)));
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(31L))
            .thenReturn(projectDeploymentWorkflow("getContactWorkflow"));
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(32L))
            .thenReturn(projectDeploymentWorkflow("createContactWorkflow"));
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(33L))
            .thenReturn(projectDeploymentWorkflow("deleteContactWorkflow"));
        when(workflowService.fetchWorkflow("getContactWorkflow")).thenAnswer(invocation -> Optional.of(
            workflow(
                Map.of(
                    "request", Map.of("body", "{\"type\": \"object\"}"),
                    "response", Map.of("success", "{\"type\": \"string\"}")))));
        when(workflowService.fetchWorkflow("createContactWorkflow")).thenAnswer(invocation -> Optional.of(
            workflow(Map.of("request", Map.of("body", "not json"), "response", "not a map"))));
        when(workflowService.fetchWorkflow("deleteContactWorkflow")).thenReturn(Optional.empty());

        List<AppApiCollectionDTO> appApiCollectionDTOs = appApiExecutionFacade.getApiCollections();

        assertThat(appApiCollectionDTOs).hasSize(2);

        AppApiCollectionDTO crmApiCollectionDTO = appApiCollectionDTOs.getFirst();

        assertThat(crmApiCollectionDTO.available()).isTrue();
        assertThat(crmApiCollectionDTO.contextPath()).isEqualTo("crm");
        assertThat(crmApiCollectionDTO.collectionVersion()).isEqualTo(1);
        assertThat(crmApiCollectionDTO.endpoints())
            .containsExactly(
                new AppApiEndpointDTO(
                    "getContact", "GET", "contacts/{id}", Map.of("body", Map.of("type", "object")),
                    Map.of("success", Map.of("type", "string"))),
                new AppApiEndpointDTO("createContact", "POST", "contacts", null, null),
                new AppApiEndpointDTO("deleteContact", "DELETE", "contacts/{id}", null, null));

        AppApiCollectionDTO missingApiCollectionDTO = appApiCollectionDTOs.get(1);

        assertThat(missingApiCollectionDTO)
            .isEqualTo(new AppApiCollectionDTO(99L, "#99", null, 0, false, List.of()));
    }

    @Test
    void testOnlyTheNamedEndpointsAreListedAndCallable() {
        ApiCollection crmApiCollection = apiCollection(21L, "crm");
        ApiCollection billingApiCollection = apiCollection(22L, "billing");

        when(appReachResolver.getReach(any())).thenReturn(
            new AppReach(
                List.of(
                    apiCollectionReach(21L, "getContact"), apiCollectionReach(21L, "createContact"),
                    apiCollectionReach(22L)),
                List.of(), List.of(), List.of()));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 21L))
            .thenReturn(Optional.of(crmApiCollection));
        when(appApiCollectionResolver.resolve(WORKSPACE_ID, Environment.DEVELOPMENT, 22L))
            .thenReturn(Optional.of(billingApiCollection));
        when(apiCollectionEndpointService.getApiEndpoints(21L)).thenReturn(
            List.of(
                endpoint("getContact", HttpMethod.GET, "contacts/{id}", 31L),
                endpoint("createContact", HttpMethod.POST, "contacts", 32L),
                endpoint("deleteContact", HttpMethod.DELETE, "contacts/{id}", 33L)));
        when(apiCollectionEndpointService.getApiEndpoints(22L)).thenReturn(
            List.of(endpoint("listInvoices", HttpMethod.GET, "invoices", 34L)));
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(anyLong()))
            .thenReturn(projectDeploymentWorkflow("workflow"));
        when(workflowService.fetchWorkflow("workflow")).thenReturn(Optional.empty());

        List<AppApiCollectionDTO> appApiCollectionDTOs = appApiExecutionFacade.getApiCollections();

        assertThat(appApiCollectionDTOs).hasSize(2);
        assertThat(
            appApiCollectionDTOs.getFirst()
                .endpoints())
                    .extracting(AppApiEndpointDTO::name)
                    .containsExactly("getContact", "createContact");
        assertThat(
            appApiCollectionDTOs.get(1)
                .endpoints()).isEmpty();

        assertThat(appApiExecutionFacade.isEndpointCallable(21L, "getContact")).isTrue();
        assertThat(appApiExecutionFacade.isEndpointCallable(21L, "createContact")).isTrue();
        assertThat(appApiExecutionFacade.isEndpointCallable(21L, "deleteContact")).isFalse();
        assertThat(appApiExecutionFacade.isEndpointCallable(22L, "listInvoices")).isFalse();
        assertThat(appApiExecutionFacade.isEndpointCallable(23L, "getContact")).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRecordApiCallRecordsWorkflowChosenErrorStatusAsError() {
        when(toolExecutionRecorder.recordWithErrorMessage(any(ExternalInvocationEvent.Builder.class),
            any(Supplier.class),
            any(Function.class)))
                .thenAnswer(invocation -> ((Supplier<Object>) invocation.getArgument(1)).get());

        Integer status = appApiExecutionFacade.recordApiCall("crm", "getContact", () -> 503, Integer::intValue);

        assertThat(status).isEqualTo(503);

        ArgumentCaptor<Function<Object, String>> errorMessageOfArgumentCaptor = ArgumentCaptor.forClass(Function.class);

        verify(toolExecutionRecorder).recordWithErrorMessage(
            any(ExternalInvocationEvent.Builder.class), any(Supplier.class), errorMessageOfArgumentCaptor.capture());

        Function<Object, String> errorMessageOf = errorMessageOfArgumentCaptor.getValue();

        assertThat(errorMessageOf.apply(503)).isEqualTo("HTTP 503");
        assertThat(errorMessageOf.apply(404)).isEqualTo("HTTP 404");
        assertThat(errorMessageOf.apply(400)).isEqualTo("HTTP 400");
        assertThat(errorMessageOf.apply(399)).isNull();
        assertThat(errorMessageOf.apply(201)).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRecordApiCallRecordsTheCallingApp() {
        when(toolExecutionRecorder.recordWithErrorMessage(any(ExternalInvocationEvent.Builder.class),
            any(Supplier.class),
            any(Function.class)))
                .thenAnswer(invocation -> ((Supplier<Object>) invocation.getArgument(1)).get());

        String result = appApiExecutionFacade.recordApiCall("crm", "getContact", () -> "called", called -> 200);

        assertThat(result).isEqualTo("called");

        ArgumentCaptor<ExternalInvocationEvent.Builder> builderArgumentCaptor =
            ArgumentCaptor.forClass(ExternalInvocationEvent.Builder.class);

        verify(toolExecutionRecorder).recordWithErrorMessage(builderArgumentCaptor.capture(), any(Supplier.class),
            any(Function.class));

        ExternalInvocationEvent externalInvocationEvent = builderArgumentCaptor.getValue()
            .build();

        assertThat(externalInvocationEvent.source()).isEqualTo(ExternalInvocationSource.APP_API);
        assertThat(externalInvocationEvent.kind()).isEqualTo(ExternalInvocationKind.WORKFLOW);
        assertThat(externalInvocationEvent.invocationName()).isEqualTo("getContact");
        assertThat(externalInvocationEvent.operationName()).isEqualTo("crm");
        assertThat(externalInvocationEvent.appId()).isEqualTo(APP_ID);
        assertThat(externalInvocationEvent.appInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(externalInvocationEvent.workspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(externalInvocationEvent.environment()).isEqualTo(Environment.DEVELOPMENT.ordinal());
        assertThat(externalInvocationEvent.type()).isEqualTo(PlatformType.AUTOMATION);
    }

    private static ApiCollection apiCollection(long id, String contextPath) {
        ApiCollection apiCollection = new ApiCollection();

        apiCollection.setCollectionVersion(1);
        apiCollection.setContextPath(contextPath);
        apiCollection.setId(id);
        apiCollection.setName(contextPath);

        return apiCollection;
    }

    private static App app(AppStatus status) {
        App app = new App();

        app.setId(APP_ID);
        app.setStatus(status);
        app.setProjectId(1L);
        app.setWorkspaceId(WORKSPACE_ID);

        return app;
    }

    private static AppInstance appInstance() {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(APP_ID);
        appInstance.setEnvironment(Environment.DEVELOPMENT);
        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setEnabled(true);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        return appInstance;
    }

    private static AppReach reach(long... apiCollectionIds) {
        List<ApiCollectionReach> apiCollectionReaches = new ArrayList<>();

        for (long apiCollectionId : apiCollectionIds) {
            apiCollectionReaches.add(apiCollectionReach(apiCollectionId));
        }

        return new AppReach(apiCollectionReaches, List.of(), List.of(), List.of());
    }

    private static ApiCollectionReach apiCollectionReach(long apiCollectionId, String... endpointNames) {
        return new ApiCollectionReach(
            apiCollectionId, "collection" + apiCollectionId,
            new ApiCollectionNeed("collection" + apiCollectionId, List.of(endpointNames)), apiCollectionId);
    }

    private static ApiCollectionEndpoint endpoint(
        String name, HttpMethod httpMethod, String path, long projectDeploymentWorkflowId) {

        ApiCollectionEndpoint apiCollectionEndpoint = new ApiCollectionEndpoint();

        apiCollectionEndpoint.setHttpMethod(httpMethod);
        apiCollectionEndpoint.setName(name);
        apiCollectionEndpoint.setPath(path);
        apiCollectionEndpoint.setProjectDeploymentWorkflowId(projectDeploymentWorkflowId);

        return apiCollectionEndpoint;
    }

    private static ProjectDeploymentWorkflow projectDeploymentWorkflow(String workflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    private static Workflow workflow(Map<String, ?> triggerParameters) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions(eq(WorkflowExtConstants.TRIGGERS), eq(WorkflowTrigger.class), any()))
            .thenReturn(
                List.of(
                    new WorkflowTrigger(
                        Map.of(
                            "name", "trigger_1", "type", "apiPlatform/v1/newApiRequest", "parameters",
                            triggerParameters))));

        return workflow;
    }
}
