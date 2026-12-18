/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.configuration.facade.EnvironmentConnectionFacade;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.NotFoundException;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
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
@ContextConfiguration(classes = ConnectionApiControllerIntTest.ConnectionApiControllerIntTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(ConnectionApiController.class)
class ConnectionApiControllerIntTest {

    private static final long API_KEY_ID = 1L;
    private static final long OTHER_WORKSPACE_ID = 200L;
    private static final long WORKSPACE_ID = 100L;

    @MockitoBean
    private EnvironmentConnectionFacade environmentConnectionFacade;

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
    void testCreateConnection() throws Exception {
        when(
            environmentConnectionFacade.createConnection(
                WORKSPACE_ID, Environment.STAGING, "name", "acme", null, AuthorizationType.BEARER_TOKEN,
                Map.of("token", "value"))).thenReturn(5L);

        mockMvc
            .perform(
                post("/v1/connections")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                            {"workspaceId": 100, "name": "name", "componentName": "acme",
                            "authorizationType": "BEARER_TOKEN", "parameters": {"token": "value"}}
                            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    void testCreateConnectionInAnotherWorkspaceIsForbidden() throws Exception {
        mockMvc
            .perform(
                post("/v1/connections")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                            {"workspaceId": %s, "name": "name", "componentName": "acme"}"""
                            .formatted(OTHER_WORKSPACE_ID)))
            .andExpect(status().isForbidden());

        verifyNoInteractions(environmentConnectionFacade);
    }

    @Test
    void testDeleteConnection() throws Exception {
        mockMvc
            .perform(delete("/v1/connections/{id}", 5L))
            .andExpect(status().isNoContent());

        verify(environmentConnectionFacade).deleteConnection(WORKSPACE_ID, Environment.STAGING, 5L);
    }

    @Test
    void testDeleteConnectionOutsideTheScopeIsNotFound() throws Exception {
        doThrow(new NotFoundException("missing", new AbstractErrorType(Object.class, 1) {}))
            .when(environmentConnectionFacade)
            .deleteConnection(WORKSPACE_ID, Environment.STAGING, 5L);

        mockMvc
            .perform(delete("/v1/connections/{id}", 5L))
            .andExpect(status().isNotFound());
    }

    @Test
    void testDeleteConnectionWithAnEmbeddedApiKeyIsForbidden() throws Exception {
        authenticate(PlatformType.EMBEDDED);

        mockMvc
            .perform(delete("/v1/connections/{id}", 5L))
            .andExpect(status().isForbidden());

        verifyNoInteractions(environmentConnectionFacade);
    }

    private static void authenticate(PlatformType platformType) {
        TestSecurityContextHolder.setAuthentication(
            new TestApiKeyAuthenticationToken(API_KEY_ID, platformType, Environment.STAGING.ordinal()));
    }

    @Configuration
    @Import({
        GlobalResponseEntityExceptionHandler.class, JacksonConfiguration.class, ConnectionApiController.class
    })
    static class ConnectionApiControllerIntTestConfiguration {
    }
}
