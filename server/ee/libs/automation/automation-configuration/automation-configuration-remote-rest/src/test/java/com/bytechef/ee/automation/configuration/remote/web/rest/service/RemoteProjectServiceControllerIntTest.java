/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.web.rest.service;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = RemoteProjectServiceControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(RemoteProjectServiceController.class)
class RemoteProjectServiceControllerIntTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @Test
    void testFetchWorkflowProject() throws Exception {
        Project project = Project.builder()
            .id(7L)
            .name("rules project")
            .workspaceId(42L)
            .build();

        when(projectService.fetchWorkflowProject("workflow-1")).thenReturn(Optional.of(project));

        mockMvc
            .perform(get("/remote/project-service/fetch-workflow-project/workflow-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(7))
            .andExpect(jsonPath("$.workspaceId").value(42));
    }

    @Test
    void testFetchWorkflowProjectOutsideAnyProject() throws Exception {
        when(projectService.fetchWorkflowProject("workflow-1")).thenReturn(Optional.empty());

        mockMvc
            .perform(get("/remote/project-service/fetch-workflow-project/workflow-1"))
            .andExpect(status().isNoContent());
    }

    @Configuration
    @Import(RemoteProjectServiceController.class)
    static class RemoteControllerTestConfiguration {
    }
}
