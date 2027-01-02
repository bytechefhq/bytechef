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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.jackson.config.JacksonConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.access.AccessDeniedException;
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
        JacksonConfiguration.class, AppAgentApiController.class, EnvironmentModelConverter.class
    })
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppAgentApiController.class)
@WithMockUser
class AppAgentApiControllerIntTest {

    private static final UUID PROJECT_UUID = UUID.fromString("6f1d3c1e-58a4-4c1f-9a4d-1f1c2d3e4f50");

    @MockitoBean
    private AppAgentFacade appAgentFacade;

    @MockitoBean
    private AppInstanceFacade appInstanceFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetAppInstanceAgentsMapsEveryField() throws Exception {
        Tool tool = new Tool(
            Kind.TOOL, "Slack: Send message", "slack", "sendMessage", Approval.MAY_ASK, Block.MAY, "Researcher",
            1, State.AVAILABLE);

        AppAgentAbilitiesDTO abilities = new AppAgentAbilitiesDTO(
            State.AVAILABLE, Source.DEPLOYED, "Order helper", true, true, true, true, List.of(tool));

        when(appAgentFacade.getAppInstanceAgents(30L)).thenReturn(
            List.of(
                new AppAgentDTO("helper", PROJECT_UUID, "Orders", "agent-1", 12L, true, abilities),
                new AppAgentDTO(
                    "secret", PROJECT_UUID, null, "agent-2", null, false, AppAgentAbilitiesDTO.hidden("Secret"))));

        mockMvc.perform(get("/v1/app-instances/30/agents").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].key").value("helper"))
            .andExpect(jsonPath("$[0].projectUuid").value(PROJECT_UUID.toString()))
            .andExpect(jsonPath("$[0].projectName").value("Orders"))
            .andExpect(jsonPath("$[0].workflowUuid").value("agent-1"))
            .andExpect(jsonPath("$[0].projectDeploymentId").value(12))
            .andExpect(jsonPath("$[0].usedAsWorkflow").value(true))
            .andExpect(jsonPath("$[0].abilities.state").value("AVAILABLE"))
            .andExpect(jsonPath("$[0].abilities.source").value("DEPLOYED"))
            .andExpect(jsonPath("$[0].abilities.label").value("Order helper"))
            .andExpect(jsonPath("$[0].abilities.chatMemory").value(true))
            .andExpect(jsonPath("$[0].abilities.mayAskByItself").value(true))
            .andExpect(jsonPath("$[0].abilities.notesAndSkillChangesOff").value(true))
            .andExpect(jsonPath("$[0].abilities.rulesRead").value(true))
            .andExpect(jsonPath("$[0].abilities.tools[0].kind").value("TOOL"))
            .andExpect(jsonPath("$[0].abilities.tools[0].label").value("Slack: Send message"))
            .andExpect(jsonPath("$[0].abilities.tools[0].componentName").value("slack"))
            .andExpect(jsonPath("$[0].abilities.tools[0].name").value("sendMessage"))
            .andExpect(jsonPath("$[0].abilities.tools[0].approval").value("MAY_ASK"))
            .andExpect(jsonPath("$[0].abilities.tools[0].block").value("MAY"))
            .andExpect(jsonPath("$[0].abilities.tools[0].viaAgent").value("Researcher"))
            .andExpect(jsonPath("$[0].abilities.tools[0].state").value("AVAILABLE"))
            .andExpect(jsonPath("$[1].usedAsWorkflow").value(false))
            .andExpect(jsonPath("$[1].abilities.state").value("HIDDEN"))
            .andExpect(jsonPath("$[1].abilities.label").value("Secret"))
            .andExpect(jsonPath("$[1].abilities.tools").isEmpty());

        InOrder inOrder = inOrder(appInstanceFacade, appAgentFacade);

        inOrder.verify(appInstanceFacade)
            .requireAppInstanceInEnvironment(30L, "PRODUCTION");
        inOrder.verify(appAgentFacade)
            .getAppInstanceAgents(30L);
    }

    @Test
    void testGetAppInstanceBindableAgentsMapsEveryField() throws Exception {
        when(appAgentFacade.getBindableAgents(30L)).thenReturn(
            List.of(
                new AppBindableAgentDTO(
                    12L, "Orders live", 5L, PROJECT_UUID.toString(), "Orders", "agent-1", "Order helper")));

        mockMvc.perform(get("/v1/app-instances/30/bindable-agents"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].projectDeploymentId").value(12))
            .andExpect(jsonPath("$[0].projectDeploymentName").value("Orders live"))
            .andExpect(jsonPath("$[0].projectId").value(5))
            .andExpect(jsonPath("$[0].projectUuid").value(PROJECT_UUID.toString()))
            .andExpect(jsonPath("$[0].projectName").value("Orders"))
            .andExpect(jsonPath("$[0].workflowUuid").value("agent-1"))
            .andExpect(jsonPath("$[0].label").value("Order helper"));

        InOrder inOrder = inOrder(appInstanceFacade, appAgentFacade);

        inOrder.verify(appInstanceFacade)
            .requireAppInstanceInEnvironment(30L, (String) null);
        inOrder.verify(appAgentFacade)
            .getBindableAgents(30L);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "agents", "bindable-agents"
    })
    void testInstanceOfAnotherEnvironmentIs404(String route) throws Exception {
        doThrow(new ConfigurationException("App instance 30 not found", AppErrorType.APP_INSTANCE_NOT_FOUND))
            .when(appInstanceFacade)
            .requireAppInstanceInEnvironment(30L, "STAGING");

        mockMvc.perform(get("/v1/app-instances/30/" + route).header("X-Environment", "STAGING"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_INSTANCE_NOT_FOUND"));

        verifyNoInteractions(appAgentFacade);
    }

    @Test
    void testAccessDeniedIs403() throws Exception {
        when(appAgentFacade.getAppInstanceAgents(30L)).thenThrow(new AccessDeniedException("Access Denied"));
        when(appAgentFacade.getBindableAgents(30L)).thenThrow(new AccessDeniedException("Access Denied"));

        for (String route : List.of("agents", "bindable-agents")) {
            mockMvc.perform(get("/v1/app-instances/30/" + route))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
    }
}
