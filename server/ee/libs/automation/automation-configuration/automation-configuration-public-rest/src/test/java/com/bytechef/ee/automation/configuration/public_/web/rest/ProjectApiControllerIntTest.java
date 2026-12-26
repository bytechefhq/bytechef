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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectFacade;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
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
@ContextConfiguration(classes = ProjectApiControllerIntTest.ProjectApiControllerIntTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest({
    ProjectApiController.class, WorkflowApiController.class
})
class ProjectApiControllerIntTest {

    private static final long API_KEY_ID = 1L;
    private static final long OTHER_WORKSPACE_ID = 200L;
    private static final long WORKSPACE_ID = 100L;

    @MockitoBean
    private EnvironmentProjectFacade environmentProjectFacade;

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
    void testDeleteProject() throws Exception {
        mockMvc
            .perform(delete("/v1/projects/{id}", 1L))
            .andExpect(status().isNoContent());

        verify(environmentProjectFacade).deleteProject(WORKSPACE_ID, Environment.STAGING, 1L);
    }

    @Test
    void testDeleteWorkflow() throws Exception {
        mockMvc
            .perform(delete("/v1/workflows/{id}", "workflow"))
            .andExpect(status().isNoContent());

        verify(environmentProjectFacade).deleteWorkflow(WORKSPACE_ID, "workflow");
    }

    @Test
    void testGetProject() throws Exception {
        when(environmentProjectFacade.getProject(WORKSPACE_ID, 1L)).thenReturn(createProject());
        when(environmentProjectFacade.getProjectWorkflows(WORKSPACE_ID, 1L)).thenReturn(List.of());

        mockMvc
            .perform(get("/v1/projects/{id}", 1L))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.codeWorkflow").value(true))
            .andExpect(jsonPath("$.lastPublishedVersion").value(1))
            .andExpect(jsonPath("$.lastVersion").value(2))
            .andExpect(jsonPath("$.uuid").value("44444444-4444-4444-8444-444444444444"))
            .andExpect(jsonPath("$.versions[?(@.version == 1)].status").value("PUBLISHED"))
            .andExpect(jsonPath("$.versions[?(@.version == 2)].status").value("DRAFT"));
    }

    @Test
    void testGetProjects() throws Exception {
        when(environmentProjectFacade.getProjects(WORKSPACE_ID)).thenReturn(List.of(createProject()));

        mockMvc
            .perform(get("/v1/projects").param("workspaceId", String.valueOf(WORKSPACE_ID)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].codeWorkflow").value(true))
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].name").value("project"));
    }

    @Test
    void testGetProjectsOfAnotherWorkspaceIsForbidden() throws Exception {
        mockMvc
            .perform(get("/v1/projects").param("workspaceId", String.valueOf(OTHER_WORKSPACE_ID)))
            .andExpect(status().isForbidden());

        verifyNoInteractions(environmentProjectFacade);
    }

    private static ProjectDTO createProject() {
        ProjectDTO.Builder builder = ProjectDTO.builder();

        return builder
            .codeWorkflow(true)
            .id(1L)
            .lastProjectVersion(2)
            .name("project")
            .projectVersions(
                List.of(new ProjectVersion(1, 1, Instant.EPOCH, "first"), new ProjectVersion(2)))
            .uuid("44444444-4444-4444-8444-444444444444")
            .workspaceId(WORKSPACE_ID)
            .build();
    }

    private static void authenticate(PlatformType platformType) {
        TestSecurityContextHolder.setAuthentication(
            new TestApiKeyAuthenticationToken(API_KEY_ID, platformType, Environment.STAGING.ordinal()));
    }

    @Configuration
    @Import({
        GlobalResponseEntityExceptionHandler.class, JacksonConfiguration.class, ProjectApiController.class,
        WorkflowApiController.class
    })
    static class ProjectApiControllerIntTestConfiguration {
    }
}
