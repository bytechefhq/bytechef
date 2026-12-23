/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.config.Customizer.withDefaults;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectPublishResultDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.ee.automation.security.web.configurer.AutomationApiKeySecurityConfigurer;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.domain.TenantKey;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    JacksonConfiguration.class, ProjectWorkflowPublicApiController.class,
    ProjectWorkflowPublicApiControllerIntTest.SecurityTestConfiguration.class
})
@TestPropertySource(properties = {
    "bytechef.edition=ee", "openapi.openAPIDefinition.base-path.automation=/api/automation"
})
@WebMvcTest(ProjectWorkflowPublicApiController.class)
class ProjectWorkflowPublicApiControllerIntTest {

    private static final String BASE_PATH = "/api/automation/v1";
    private static final String DEFINITION = "{\"label\":\"Orders sync\",\"tasks\":[]}";
    private static final String DEVELOPMENT_KEY = TenantKey.of()
        .toString();
    private static final long DEVELOPMENT_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final String OTHER_WORKFLOW_UUID = "7d9f1c1e-55a4-4f0e-9c1e-2b6f0c3f8a11";
    private static final long PRODUCTION_ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    private static final long PROJECT_ID = 42L;
    private static final long USER_ID = 5L;
    private static final String WORKFLOW_ID = "workflow-3";
    private static final String WORKFLOW_UUID = "1b4e28ba-2fa1-11d2-883f-0016d3cca427";
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private ApiKeyService apiKeyService;

    @MockitoBean
    private AuthorityService authorityService;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private ProjectFacade projectFacade;

    @MockitoBean
    private ProjectWorkflowFacade projectWorkflowFacade;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @BeforeEach
    void beforeEach() {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(Environment.DEVELOPMENT);
        apiKey.setId(9L);
        apiKey.setSecretKey(DEVELOPMENT_KEY);
        apiKey.setType(PlatformType.AUTOMATION);
        apiKey.setUserId(USER_ID);

        when(apiKeyService.fetchApiKey(DEVELOPMENT_KEY, DEVELOPMENT_ENVIRONMENT_ID)).thenReturn(Optional.of(apiKey));
        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(9L)).thenReturn(Optional.of(WORKSPACE_ID));
        when(permissionService.getMyWorkspaceRole(WORKSPACE_ID)).thenReturn("EDITOR");

        User user = new User();

        user.setActivated(true);
        user.setAuthorityIds(List.of(1L));
        user.setId(USER_ID);
        user.setLogin("member");
        user.setPassword(String.valueOf(UUID.randomUUID()));

        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(user));

        Authority authority = new Authority();

        authority.setId(1L);
        authority.setName("ROLE_USER");

        when(authorityService.fetchAuthority(1L)).thenReturn(Optional.of(authority));
    }

    @Test
    void testCreateProject() throws Exception {
        when(projectFacade.createProject(any())).thenReturn(PROJECT_ID);

        mockMvc
            .perform(
                withDevelopmentKey(post(BASE_PATH + "/projects"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"workspaceId\":7,\"name\":\"Orders\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectId").value(PROJECT_ID));

        ArgumentCaptor<ProjectDTO> projectDTOArgumentCaptor = ArgumentCaptor.forClass(ProjectDTO.class);

        verify(projectFacade).createProject(projectDTOArgumentCaptor.capture());

        ProjectDTO projectDTO = projectDTOArgumentCaptor.getValue();

        assertThat(projectDTO.name()).isEqualTo("Orders");
        assertThat(projectDTO.workspaceId()).isEqualTo(7L);
    }

    @Test
    void testGetProjectWorkflowsReturnsTheDrafts() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();
        ProjectWorkflowDTO otherProjectWorkflowDTO = projectWorkflowDTO(
            OTHER_WORKFLOW_UUID, "workflow-4", "Invoices", 1);

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID))
            .thenReturn(List.of(draftProjectWorkflowDTO, otherProjectWorkflowDTO));

        mockMvc
            .perform(withDevelopmentKey(get(BASE_PATH + "/projects/{projectId}/workflows", PROJECT_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].workflowUuid").value(WORKFLOW_UUID))
            .andExpect(jsonPath("$[0].workflowId").value(WORKFLOW_ID))
            .andExpect(jsonPath("$[0].label").value("Orders sync"))
            .andExpect(jsonPath("$[0].version").value(3))
            .andExpect(jsonPath("$[1].workflowUuid").value(OTHER_WORKFLOW_UUID))
            .andExpect(jsonPath("$[1].workflowId").value("workflow-4"));
    }

    @Test
    void testCreateProjectWorkflow() throws Exception {
        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            PROJECT_ID, 1, WORKFLOW_ID, UUID.fromString(WORKFLOW_UUID));

        when(projectWorkflowFacade.addWorkflow(eq(PROJECT_ID), anyString())).thenReturn(projectWorkflow);
        ProjectWorkflowDTO createdProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflow(WORKFLOW_ID)).thenReturn(createdProjectWorkflowDTO);

        mockMvc
            .perform(
                withDevelopmentKey(post(BASE_PATH + "/projects/{projectId}/workflows", PROJECT_ID))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"label\":\"Orders sync\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workflowUuid").value(WORKFLOW_UUID))
            .andExpect(jsonPath("$.workflowId").value(WORKFLOW_ID))
            .andExpect(jsonPath("$.version").value(3));

        verify(projectWorkflowFacade).addWorkflow(PROJECT_ID, DEFINITION);
    }

    @Test
    void testGetProjectWorkflow() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));

        mockMvc
            .perform(
                withDevelopmentKey(
                    get(BASE_PATH + "/projects/{projectId}/workflows/{workflowUuid}", PROJECT_ID, WORKFLOW_UUID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workflowUuid").value(WORKFLOW_UUID))
            .andExpect(jsonPath("$.workflowId").value(WORKFLOW_ID))
            .andExpect(jsonPath("$.definition").value(DEFINITION))
            .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    void testGetProjectWorkflowUnknownUuidIs404() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));

        mockMvc
            .perform(
                withDevelopmentKey(
                    get(
                        BASE_PATH + "/projects/{projectId}/workflows/{workflowUuid}", PROJECT_ID,
                        OTHER_WORKFLOW_UUID)))
            .andExpect(status().isNotFound())
            .andExpect(
                jsonPath("$.detail").value(
                    "Project %d has no DRAFT workflow with uuid %s".formatted(PROJECT_ID, OTHER_WORKFLOW_UUID)));
    }

    @Test
    void testApplyDefinition() throws Exception {
        String appliedDefinition = "{\"label\":\"Orders sync\",\"tasks\":[{\"name\":\"a\"}]}";

        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));

        ProjectWorkflowDTO appliedProjectWorkflowDTO = projectWorkflowDTO(WORKFLOW_UUID, WORKFLOW_ID, "Orders sync", 4);

        when(
            projectWorkflowFacade.applyWorkflow(
                WORKFLOW_ID, appliedDefinition, 3, WorkflowKind.SCHEDULED, DEVELOPMENT_ENVIRONMENT_ID, null))
                    .thenReturn(
                        new WorkflowApplyResultDTO(appliedProjectWorkflowDTO, List.of("a: connection is missing")));

        mockMvc
            .perform(
                applyDefinition(
                    WORKFLOW_UUID,
                    "{\"definition\":" + quote(appliedDefinition) + ",\"expectedWorkflowId\":\"" + WORKFLOW_ID +
                        "\",\"version\":3,\"kind\":\"SCHEDULED\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workflowUuid").value(WORKFLOW_UUID))
            .andExpect(jsonPath("$.workflowId").value(WORKFLOW_ID))
            .andExpect(jsonPath("$.version").value(4))
            .andExpect(jsonPath("$.warnings.length()").value(1))
            .andExpect(jsonPath("$.warnings[0]").value("a: connection is missing"));
    }

    @Test
    void testApplyDefinitionWithoutKindPassesNoKind() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));
        when(
            projectWorkflowFacade.applyWorkflow(
                WORKFLOW_ID, DEFINITION, 3, null, DEVELOPMENT_ENVIRONMENT_ID, null))
                    .thenReturn(new WorkflowApplyResultDTO(draftProjectWorkflowDTO, List.of()));

        mockMvc
            .perform(applyDefinition(WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.warnings.length()").value(0));

        verify(projectWorkflowFacade).applyWorkflow(
            eq(WORKFLOW_ID), eq(DEFINITION), eq(3), isNull(), eq(DEVELOPMENT_ENVIRONMENT_ID), isNull());
    }

    @Test
    void testApplyDefinitionVersionConflictIs409() throws Exception {
        String message = "Workflow workflow-3 was modified after version 3 was read (current version 4), so nothing " +
            "was written.";

        stubApplyFailure(new WorkflowApplyException(WorkflowApplyException.Reason.VERSION_CONFLICT, message));

        mockMvc
            .perform(applyDefinition(WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.reason").value("VERSION_CONFLICT"))
            .andExpect(jsonPath("$.problems.length()").value(0))
            .andExpect(jsonPath("$.detail").value(message));
    }

    @Test
    void testApplyDefinitionBasedOnAnotherDraftIdIsVersionConflictNamingThePublish() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));

        mockMvc
            .perform(
                applyDefinition(
                    WORKFLOW_UUID,
                    "{\"definition\":" + quote(DEFINITION) + ",\"expectedWorkflowId\":\"workflow-2\"," +
                        "\"version\":3}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.reason").value("VERSION_CONFLICT"))
            .andExpect(jsonPath("$.workflowId").value(WORKFLOW_ID))
            .andExpect(
                jsonPath("$.detail").value(
                    ("Project %d was published since workflow %s was read: its DRAFT is now workflow %s, not " +
                        "workflow-2, so nothing was saved.").formatted(PROJECT_ID, WORKFLOW_UUID, WORKFLOW_ID)));

        verify(projectWorkflowFacade, never()).applyWorkflow(
            anyString(), anyString(), anyInt(), any(), anyLong(), any());
    }

    @Test
    void testApplyDefinitionNotDraftIs409() throws Exception {
        stubApplyFailure(
            new WorkflowApplyException(
                WorkflowApplyException.Reason.NOT_DRAFT, "edit the DRAFT workflow workflow-5 instead"));

        mockMvc
            .perform(applyDefinition(WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").value("NOT_DRAFT"))
            .andExpect(jsonPath("$.detail").value("edit the DRAFT workflow workflow-5 instead"));
    }

    @Test
    void testApplyDefinitionValidationErrorsAre422WithProblems() throws Exception {
        stubApplyFailure(
            new WorkflowApplyException(
                WorkflowApplyException.Reason.VALIDATION, "Nothing was saved: 2 validation error(s)",
                List.of("slack_1: property 'text' is required", "slack_1: property 'channel' is required")));

        mockMvc
            .perform(applyDefinition(WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().is(HttpStatus.UNPROCESSABLE_CONTENT.value()))
            .andExpect(jsonPath("$.status").value(422))
            .andExpect(jsonPath("$.reason").value("VALIDATION"))
            .andExpect(jsonPath("$.detail").value("Nothing was saved: 2 validation error(s)"))
            .andExpect(jsonPath("$.problems.length()").value(2))
            .andExpect(jsonPath("$.problems[0]").value("slack_1: property 'text' is required"))
            .andExpect(jsonPath("$.problems[1]").value("slack_1: property 'channel' is required"));
    }

    @ParameterizedTest
    @EnumSource(value = WorkflowApplyException.Reason.class, names = {
        "KIND", "DISALLOWED_COMPONENTS"
    })
    void testApplyDefinitionKindAndDisallowedComponentProblemsAre422(WorkflowApplyException.Reason reason)
        throws Exception {

        stubApplyFailure(new WorkflowApplyException(reason, "refused", List.of("slack")));

        mockMvc
            .perform(applyDefinition(WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().is(HttpStatus.UNPROCESSABLE_CONTENT.value()))
            .andExpect(jsonPath("$.reason").value(reason.name()))
            .andExpect(jsonPath("$.problems[0]").value("slack"));
    }

    @Test
    void testApplyDefinitionUnknownUuidIs404() throws Exception {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));

        mockMvc
            .perform(
                applyDefinition(OTHER_WORKFLOW_UUID, "{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"))
            .andExpect(status().isNotFound())
            .andExpect(
                jsonPath("$.detail").value(
                    "Project %d has no DRAFT workflow with uuid %s".formatted(PROJECT_ID, OTHER_WORKFLOW_UUID)));

        verify(projectWorkflowFacade, never()).applyWorkflow(
            anyString(), anyString(), anyInt(), any(), anyLong(), any());
    }

    @Test
    void testPublishReturnsNewDraftIdsAndVersions() throws Exception {
        when(
            projectFacade.publishProjectWithDraftWorkflows(
                PROJECT_ID, "first release", false, new ProjectPublishOptions(Set.of("first", "second"))))
                    .thenReturn(
                        new ProjectPublishResultDTO(
                            3,
                            List.of(
                                new ProjectPublishResultDTO.DraftWorkflow(WORKFLOW_UUID, "workflow-7", 1),
                                new ProjectPublishResultDTO.DraftWorkflow(OTHER_WORKFLOW_UUID, "workflow-8", 2))));

        mockMvc
            .perform(
                withDevelopmentKey(post(BASE_PATH + "/projects/{projectId}/publish", PROJECT_ID))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"description\":\"first release\",\"acknowledgedContentKeys\":[\"first\",\"second\"]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectVersion").value(2))
            .andExpect(jsonPath("$.workflows.length()").value(2))
            .andExpect(jsonPath("$.workflows[0].workflowUuid").value(WORKFLOW_UUID))
            .andExpect(jsonPath("$.workflows[0].workflowId").value("workflow-7"))
            .andExpect(jsonPath("$.workflows[0].version").value(1))
            .andExpect(jsonPath("$.workflows[1].workflowUuid").value(OTHER_WORKFLOW_UUID))
            .andExpect(jsonPath("$.workflows[1].workflowId").value("workflow-8"))
            .andExpect(jsonPath("$.workflows[1].version").value(2));

        verify(projectWorkflowFacade, never()).getProjectWorkflows(anyLong());
    }

    @Test
    void testPublishDoesNotTakeUnreadKeys() throws Exception {
        ProjectPublishOptions projectPublishOptions = new ProjectPublishOptions(Set.of("first"), Set.of());

        when(projectFacade.publishProjectWithDraftWorkflows(PROJECT_ID, null, false, projectPublishOptions))
            .thenReturn(new ProjectPublishResultDTO(2, List.of()));

        mockMvc
            .perform(
                withDevelopmentKey(post(BASE_PATH + "/projects/{projectId}/publish", PROJECT_ID))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"acknowledgedContentKeys\":[\"first\"],\"acknowledgedUnreadKeys\":[\"second\"]}"))
            .andExpect(status().isOk());

        verify(projectFacade).publishProjectWithDraftWorkflows(PROJECT_ID, null, false, projectPublishOptions);
    }

    @Test
    void testPublishWithoutBodyPublishesWithoutDescription() throws Exception {
        when(projectFacade.publishProjectWithDraftWorkflows(PROJECT_ID, null, false, ProjectPublishOptions.DEFAULT))
            .thenReturn(new ProjectPublishResultDTO(2, List.of()));

        mockMvc
            .perform(withDevelopmentKey(post(BASE_PATH + "/projects/{projectId}/publish", PROJECT_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.projectVersion").value(1))
            .andExpect(jsonPath("$.workflows.length()").value(0));

        verify(projectFacade).publishProjectWithDraftWorkflows(PROJECT_ID, null, false, ProjectPublishOptions.DEFAULT);
    }

    @Test
    void testRoutesRequireAutomationKeyOfTheRequestEnvironment() throws Exception {
        for (MockHttpServletRequestBuilder request : routes()) {
            mockMvc
                .perform(
                    request.header("Authorization", "Bearer " + DEVELOPMENT_KEY)
                        .header("X-Environment", "PRODUCTION"))
                .andExpect(status().is(HttpStatus.UNAUTHORIZED.value()));
        }

        for (MockHttpServletRequestBuilder request : routes()) {
            mockMvc
                .perform(request.header("X-Environment", "DEVELOPMENT"))
                .andExpect(status().is(HttpStatus.UNAUTHORIZED.value()));
        }

        verify(apiKeyService, times(routes().size())).fetchApiKey(DEVELOPMENT_KEY, PRODUCTION_ENVIRONMENT_ID);
        verify(apiKeyService, never()).fetchApiKey(anyString(), eq(DEVELOPMENT_ENVIRONMENT_ID));
        verifyNoInteractions(projectFacade, projectWorkflowFacade);
    }

    private MockHttpServletRequestBuilder applyDefinition(String workflowUuid, String body) {
        return withDevelopmentKey(
            put(BASE_PATH + "/projects/{projectId}/workflows/{workflowUuid}/definition", PROJECT_ID, workflowUuid))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static ProjectWorkflowDTO projectWorkflowDTO() {
        return projectWorkflowDTO(WORKFLOW_UUID, WORKFLOW_ID, "Orders sync", 3);
    }

    private static ProjectWorkflowDTO projectWorkflowDTO(
        String workflowUuid, String workflowId, String label, int version) {

        ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);

        when(projectWorkflowDTO.getDefinition()).thenReturn(DEFINITION);
        when(projectWorkflowDTO.getId()).thenReturn(workflowId);
        when(projectWorkflowDTO.getLabel()).thenReturn(label);
        when(projectWorkflowDTO.getVersion()).thenReturn(version);
        when(projectWorkflowDTO.getWorkflowUuid()).thenReturn(workflowUuid);

        return projectWorkflowDTO;
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\")
            .replace("\"", "\\\"") + "\"";
    }

    private static List<MockHttpServletRequestBuilder> routes() {
        return List.of(
            post(BASE_PATH + "/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"workspaceId\":7,\"name\":\"Orders\"}"),
            get(BASE_PATH + "/projects/{projectId}/workflows", PROJECT_ID),
            post(BASE_PATH + "/projects/{projectId}/workflows", PROJECT_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"label\":\"Orders sync\"}"),
            get(BASE_PATH + "/projects/{projectId}/workflows/{workflowUuid}", PROJECT_ID, WORKFLOW_UUID),
            put(BASE_PATH + "/projects/{projectId}/workflows/{workflowUuid}/definition", PROJECT_ID, WORKFLOW_UUID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"definition\":" + quote(DEFINITION) + ",\"version\":3}"),
            post(BASE_PATH + "/projects/{projectId}/publish", PROJECT_ID));
    }

    private void stubApplyFailure(WorkflowApplyException workflowApplyException) {
        ProjectWorkflowDTO draftProjectWorkflowDTO = projectWorkflowDTO();

        when(projectWorkflowFacade.getProjectWorkflows(PROJECT_ID)).thenReturn(List.of(draftProjectWorkflowDTO));
        when(
            projectWorkflowFacade.applyWorkflow(
                anyString(), anyString(), anyInt(), any(), anyLong(), any()))
                    .thenThrow(workflowApplyException);
    }

    private static MockHttpServletRequestBuilder withDevelopmentKey(
        MockHttpServletRequestBuilder mockHttpServletRequestBuilder) {

        return mockHttpServletRequestBuilder
            .header("Authorization", "Bearer " + DEVELOPMENT_KEY)
            .header("X-Environment", "DEVELOPMENT");
    }

    @Configuration
    @EnableWebSecurity
    static class SecurityTestConfiguration {

        @Bean
        EnvironmentService environmentService() {
            return () -> List.of(Environment.values());
        }

        @Bean
        SecurityFilterChain securityFilterChain(
            HttpSecurity http, ApiKeyService apiKeyService, AuthorityService authorityService,
            EnvironmentService environmentService, PermissionService permissionService, UserService userService,
            WorkspaceApiKeyService workspaceApiKeyService) throws Exception {

            http
                .authorizeHttpRequests(authorize -> authorize
                    .anyRequest()
                    .authenticated())
                .exceptionHandling(exceptionHandling -> exceptionHandling
                    .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));

            http.with(
                new AutomationApiKeySecurityConfigurer(
                    apiKeyService, environmentService, authorityService, permissionService, userService,
                    workspaceApiKeyService),
                withDefaults());

            return http.build();
        }
    }
}
