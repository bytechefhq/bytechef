/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppConfirmedNeedsFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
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
    classes = {
        JacksonConfiguration.class, AppNeedApiController.class, EnvironmentModelConverter.class
    })
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppNeedApiController.class)
@WithMockUser
class AppNeedApiControllerIntTest {

    @MockitoBean
    private AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @MockitoBean
    private AppInstanceFacade appInstanceFacade;

    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetAppMissingNeedsListsWhatTheVersionStillNeeds() throws Exception {
        when(appConfirmedNeedsFacade.getMissingNeeds(30L, 2)).thenReturn(
            List.of(
                new MissingNeedDTO(
                    "connection", "crm", "hash-3", Map.of("componentName", "hubspot"), "Connection crm",
                    null)));

        mockMvc
            .perform(
                get("/v1/app-instances/30/missing-needs").header("X-Environment", "PRODUCTION")
                    .param("projectVersion", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].kind").value("CONNECTION"))
            .andExpect(jsonPath("$[0].key").value("crm"))
            .andExpect(jsonPath("$[0].needHash").value("hash-3"))
            .andExpect(jsonPath("$[0].need.componentName").value("hubspot"))
            .andExpect(jsonPath("$[0].label").value("Connection crm"));
    }

    @Test
    void testGetAppMissingNeedsNamesAnAgent() throws Exception {
        when(appConfirmedNeedsFacade.getMissingNeeds(30L, 2)).thenReturn(
            List.of(
                new MissingNeedDTO(
                    "agent", "helper", "hash-5", Map.of("workflowUuid", "agent-1"), "Agent helper", null)));

        mockMvc
            .perform(
                get("/v1/app-instances/30/missing-needs").header("X-Environment", "PRODUCTION")
                    .param("projectVersion", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].kind").value("AGENT"))
            .andExpect(jsonPath("$[0].key").value("helper"));
    }

    @Test
    void testGetAppMissingNeedsNamesTheLinkColumnThatPointsElsewhere() throws Exception {
        when(appConfirmedNeedsFacade.getMissingNeeds(30L, 2)).thenReturn(
            List.of(
                new MissingNeedDTO(
                    "table", "orders", "hash-4", Map.of("tableName", "orders"), "Table orders", "customer")));

        mockMvc
            .perform(
                get("/v1/app-instances/30/missing-needs").header("X-Environment", "PRODUCTION")
                    .param("projectVersion", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].linkColumn").value("customer"));
    }

    @Test
    void testGetAppConfirmedNeedsReturnsTheConfirmedNeeds() throws Exception {
        when(appConfirmedNeedsFacade.getConfirmedNeeds(30L)).thenReturn(confirmedNeedsDto());

        mockMvc.perform(get("/v1/app-instances/30/confirmed-needs").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appInstanceId").value(30))
            .andExpect(jsonPath("$.needs[0].kind").value("TABLE"))
            .andExpect(jsonPath("$.needs[0].usedByLiveVersion").value(true))
            .andExpect(jsonPath("$.needs[0].need.ownerColumn").doesNotExist())
            .andExpect(jsonPath("$.needs[0].liveNeeds.length()").value(1))
            .andExpect(jsonPath("$.needs[0].liveNeeds[0].ownerColumn").value("requester"))
            .andExpect(jsonPath("$.needs[1].usedByLiveVersion").value(false))
            .andExpect(jsonPath("$.needs[1].liveNeeds").isEmpty());
    }

    @Test
    void testConfirmAppNeedsChecksTheEnvironmentBeforeConfirming() throws Exception {
        AppNeedChoices choices = new AppNeedChoices(
            Map.of(), Map.of("crm", 6L), Map.of("lookup", 8L), Map.of(), Map.of("helper", 12L));

        when(appConfirmedNeedsFacade.confirm(30L, 2, choices)).thenReturn(confirmedNeedsDto());

        mockMvc
            .perform(
                post("/v1/app-instances/30/confirmed-needs").header("X-Environment", "PRODUCTION")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"projectVersion": 2, "choices": {"connections": {"crm": 6},
                         "projectDeployments": {"lookup": 8}, "agentProjectDeploymentIds": {"helper": 12}}}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appInstanceId").value(30))
            .andExpect(jsonPath("$.needs[0].liveNeeds[0].ownerColumn").value("requester"));

        InOrder inOrder = inOrder(appInstanceFacade, appConfirmedNeedsFacade);

        inOrder.verify(appInstanceFacade)
            .requireAppInstanceInEnvironment(30L, Environment.PRODUCTION);
        inOrder.verify(appConfirmedNeedsFacade)
            .confirm(30L, 2, choices);
    }

    @Test
    void testNeedsOfAnInstanceOfAnotherEnvironmentAre404() throws Exception {
        doThrow(new ConfigurationException("App instance 30 not found", AppErrorType.APP_INSTANCE_NOT_FOUND))
            .when(appInstanceFacade)
            .requireAppInstanceInEnvironment(30L, Environment.STAGING);

        mockMvc.perform(get("/v1/app-instances/30/confirmed-needs").header("X-Environment", "STAGING"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_INSTANCE_NOT_FOUND"));

        verifyNoInteractions(appConfirmedNeedsFacade);
    }

    @Test
    void testGetAppMissingNeedsWithoutAProjectVersionIs400() throws Exception {
        mockMvc.perform(get("/v1/app-instances/30/missing-needs").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(appConfirmedNeedsFacade);
    }

    private static ConfirmedNeedsDTO confirmedNeedsDto() {
        return new ConfirmedNeedsDTO(
            30L,
            List.of(
                new ConfirmedNeedDTO(
                    "table", "requests", "hash-1", Map.of("tableName", "requests"), 4L, true, false, List.of(),
                    List.of(Map.of("tableName", "requests", "ownerColumn", "requester"))),
                new ConfirmedNeedDTO("table", "orders", "hash-2", Map.of("tableName", "orders"), 5L, false, false,
                    List.of("customer"), List.of())));
    }
}
