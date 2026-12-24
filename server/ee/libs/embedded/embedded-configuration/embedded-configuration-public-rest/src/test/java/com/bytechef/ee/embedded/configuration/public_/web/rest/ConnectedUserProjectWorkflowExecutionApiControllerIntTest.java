/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.public_.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionPageDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowExecutionFacade;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.EmbeddedConfigurationPublicRestSharedMocks;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.EmbeddedConfigurationPublicRestTestConfiguration;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.WithMockConnectedUser;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = EmbeddedConfigurationPublicRestTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(ConnectedUserProjectWorkflowApiController.class)
@EmbeddedConfigurationPublicRestSharedMocks
class ConnectedUserProjectWorkflowExecutionApiControllerIntTest {

    private static final String EXTERNAL_USER_ID = "ext-user-1";
    private static final String WORKFLOW_UUID = "workflow-uuid-1";

    @MockitoBean
    private AutomationProjectFacade automationProjectFacade;

    @Autowired
    private ConnectedUserWorkflowExecutionFacade connectedUserWorkflowExecutionFacade;

    @MockitoBean
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() {
        when(environmentService.getEnvironment(any()))
            .thenReturn(Environment.PRODUCTION);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testExecutionsRefusesOtherUsersWorkflow() throws Exception {
        when(connectedUserWorkflowExecutionFacade.getWorkflowExecutions(EXTERNAL_USER_ID, Environment.PRODUCTION,
            WORKFLOW_UUID, 0))
                .thenThrow(
                    new ConfigurationException("There is no such workflow", WorkflowErrorType.WORKFLOW_NOT_FOUND));

        mockMvc.perform(get("/v1/automation/workflows/{workflowUuid}/executions", WORKFLOW_UUID))
            .andExpect(status().isNotFound());
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testExecutionsMapsPageAndPassesPageNumber() throws Exception {
        when(connectedUserWorkflowExecutionFacade.getWorkflowExecutions(EXTERNAL_USER_ID, Environment.PRODUCTION,
            WORKFLOW_UUID, 1))
                .thenReturn(
                    new ConnectedUserWorkflowExecutionPageDTO(
                        List.of(
                            new ConnectedUserWorkflowExecutionDTO(
                                12L, "FAILED", Instant.parse("2026-12-02T08:00:00Z"),
                                Instant.parse("2026-12-02T08:00:05Z"),
                                "the run did not finish"),
                            new ConnectedUserWorkflowExecutionDTO(
                                11L, "COMPLETED", Instant.parse("2026-12-01T08:00:00Z"),
                                Instant.parse("2026-12-01T08:00:02Z"), null)),
                        3));

        mockMvc.perform(
            get("/v1/automation/workflows/{workflowUuid}/executions", WORKFLOW_UUID)
                .param("page", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalPages").value(3))
            .andExpect(jsonPath("$.content.length()").value(2))
            .andExpect(jsonPath("$.content[0].id").value(12))
            .andExpect(jsonPath("$.content[0].status").value("FAILED"))
            .andExpect(jsonPath("$.content[0].error").value("the run did not finish"))
            .andExpect(jsonPath("$.content[1].id").value(11))
            .andExpect(jsonPath("$.content[1].status").value("COMPLETED"))
            .andExpect(jsonPath("$.content[1].error").doesNotExist());

        verify(connectedUserWorkflowExecutionFacade).getWorkflowExecutions(
            eq(EXTERNAL_USER_ID), eq(Environment.PRODUCTION), eq(WORKFLOW_UUID), eq(1));
    }
}
