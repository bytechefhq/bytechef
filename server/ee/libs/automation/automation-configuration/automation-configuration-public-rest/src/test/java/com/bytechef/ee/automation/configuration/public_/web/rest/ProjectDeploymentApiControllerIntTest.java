/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectDeploymentFacade;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = ProjectDeploymentApiControllerIntTest.ProjectDeploymentApiControllerIntTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(ProjectDeploymentApiController.class)
class ProjectDeploymentApiControllerIntTest {

    private static final long API_KEY_ID = 1L;
    private static final long OTHER_WORKSPACE_ID = 200L;
    private static final long WORKSPACE_ID = 100L;

    @MockitoBean
    private EnvironmentProjectDeploymentFacade environmentProjectDeploymentFacade;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @BeforeEach
    void beforeEach() {
        when(workspaceApiKeyService.fetchApiKeyWorkspaceId(API_KEY_ID)).thenReturn(Optional.of(WORKSPACE_ID));

        authenticate(PlatformType.AUTOMATION);
    }

    @Test
    void testCreateProjectDeployment() throws Exception {
        List<WorkflowConfigurationDTO> workflowConfigurations = List.of(
            new WorkflowConfigurationDTO(
                "uuid", Map.of("channel", "general"),
                List.of(new ProjectDeploymentWorkflowConnection(5L, "slack", "slack_1"))));

        when(
            environmentProjectDeploymentFacade.createProjectDeployment(
                WORKSPACE_ID, Environment.STAGING, 1L, 2, null, null, true, workflowConfigurations)).thenReturn(10L);
        when(environmentProjectDeploymentFacade.getProjectDeployment(WORKSPACE_ID, Environment.STAGING, 10L))
            .thenReturn(createProjectDeployment());

        mockMvc
            .perform(
                post("/v1/project-deployments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                            {"workspaceId": 100, "projectId": 1, "projectVersion": 2, "enabled": true,
                            "workflows": [{"workflowUuid": "uuid", "inputs": {"channel": "general"},
                            "connections": [{"connectionId": 5, "workflowConnectionKey": "slack",
                            "workflowNodeName": "slack_1"}]}]}
                            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(10))
            .andExpect(jsonPath("$.environment").value("STAGING"))
            .andExpect(jsonPath("$.workflows[0].connections[0].connectionId").value(5))
            .andExpect(jsonPath("$.workflows[0].webhookUrl").value("http://localhost/webhook"));
    }

    @Test
    void testCreateProjectDeploymentInAnotherWorkspaceIsForbidden() throws Exception {
        mockMvc
            .perform(
                post("/v1/project-deployments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"workspaceId\": %s, \"projectId\": 1}".formatted(OTHER_WORKSPACE_ID)))
            .andExpect(status().isForbidden());

        verifyNoInteractions(environmentProjectDeploymentFacade);
    }

    @Test
    void testCreateWorkflowExecution() throws Exception {
        when(
            environmentProjectDeploymentFacade.createWorkflowExecution(
                WORKSPACE_ID, Environment.STAGING, 10L, "workflow")).thenReturn(99L);

        mockMvc
            .perform(post("/v1/project-deployments/{id}/workflows/{workflowId}/executions", 10L, "workflow"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(99));
    }

    @Test
    void testDeleteProjectDeployment() throws Exception {
        mockMvc
            .perform(delete("/v1/project-deployments/{id}", 10L))
            .andExpect(status().isNoContent());

        verify(environmentProjectDeploymentFacade).deleteProjectDeployment(WORKSPACE_ID, Environment.STAGING, 10L);
    }

    @Test
    void testEnableAndDisableProjectDeployment() throws Exception {
        mockMvc
            .perform(post("/v1/project-deployments/{id}/enable", 10L))
            .andExpect(status().isNoContent());
        mockMvc
            .perform(post("/v1/project-deployments/{id}/disable", 10L))
            .andExpect(status().isNoContent());

        verify(environmentProjectDeploymentFacade).enableProjectDeployment(
            WORKSPACE_ID, Environment.STAGING, 10L, true);
        verify(environmentProjectDeploymentFacade).enableProjectDeployment(
            WORKSPACE_ID, Environment.STAGING, 10L, false);
    }

    @Test
    void testGetProjectDeployments() throws Exception {
        when(environmentProjectDeploymentFacade.getProjectDeployments(WORKSPACE_ID, Environment.STAGING, 1L))
            .thenReturn(List.of(createProjectDeployment()));

        mockMvc
            .perform(
                get("/v1/project-deployments")
                    .param("workspaceId", String.valueOf(WORKSPACE_ID))
                    .param("projectId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].projectVersion").value(2));
    }

    @Test
    void testGetProjectDeploymentsOfAnotherWorkspaceIsForbidden() throws Exception {
        mockMvc
            .perform(get("/v1/project-deployments").param("workspaceId", String.valueOf(OTHER_WORKSPACE_ID)))
            .andExpect(status().isForbidden());

        verifyNoInteractions(environmentProjectDeploymentFacade);
    }

    @Test
    void testUpdateProjectDeploymentVersion() throws Exception {
        when(environmentProjectDeploymentFacade.getProjectDeployment(WORKSPACE_ID, Environment.STAGING, 10L))
            .thenReturn(createProjectDeployment());

        mockMvc
            .perform(
                put("/v1/project-deployments/{id}/version", 10L)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"projectVersion\": 2}"))
            .andExpect(status().isOk());

        verify(environmentProjectDeploymentFacade).updateProjectDeploymentVersion(
            WORKSPACE_ID, Environment.STAGING, 10L, 2, List.of());
    }

    private static ProjectDeploymentDTO createProjectDeployment() {
        ProjectDeploymentDTO.Builder builder = ProjectDeploymentDTO.builder();

        return builder
            .enabled(true)
            .environment(Environment.STAGING)
            .id(10L)
            .name("deployment")
            .projectDeploymentWorkflows(
                List.of(
                    new ProjectDeploymentWorkflowDTO(
                        List.of(new ProjectDeploymentWorkflowConnection(5L, "slack", "slack_1")), null, null,
                        Map.of("channel", "general"), true, 11L, null, null, null, null, null, 10L,
                        "http://localhost/webhook", 0, "workflow", "uuid")))
            .projectId(1L)
            .projectVersion(2)
            .build();
    }

    private static void authenticate(PlatformType platformType) {
        TestSecurityContextHolder.setAuthentication(
            new TestApiKeyAuthenticationToken(API_KEY_ID, platformType, Environment.STAGING.ordinal()));
    }

    @Configuration
    @Import({
        GlobalResponseEntityExceptionHandler.class, JacksonConfiguration.class, ProjectDeploymentApiController.class
    })
    static class ProjectDeploymentApiControllerIntTestConfiguration {
    }
}
