/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.facade.AppPreviewFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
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
        JacksonConfiguration.class, AppPreviewApiController.class, EnvironmentModelConverter.class
    })
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppPreviewApiController.class)
@WithMockUser
class AppPreviewApiControllerIntTest {

    @MockitoBean
    private AppPreviewFacade appPreviewFacade;

    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetAppPreviewReturnsTheInstanceTheChoicesAndWhatIsMissing() throws Exception {
        when(appPreviewFacade.getPreview(1L)).thenReturn(previewDto());

        mockMvc.perform(get("/v1/apps/1/preview").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appInstance.id").value(30))
            .andExpect(jsonPath("$.workflowProjectDeploymentId").value(12))
            .andExpect(jsonPath("$.choices.needs[0].kind").value("API_COLLECTION"))
            .andExpect(jsonPath("$.choices.needs[0].fillingId").value(4))
            .andExpect(jsonPath("$.choices.needs[1].kind").value("TABLE"))
            .andExpect(jsonPath("$.missingNeeds[0]").value("Connection crm"));
    }

    @Test
    void testSetAppPreviewChoicesPassesTheChoicesAndTheWorkflowDeployment() throws Exception {
        AppNeedChoices choices = new AppNeedChoices(
            Map.of("orders", 5L), Map.of("crm", 6L), Map.of("lookup", 12L), Map.of());

        AppPreviewChoices previewChoices = new AppPreviewChoices(choices, 12L, false, "shown-needs-hash");

        when(appPreviewFacade.setChoices(1L, previewChoices)).thenReturn(previewDto());

        mockMvc
            .perform(
                put("/v1/apps/1/preview/choices").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"choices\":{\"tables\":{\"orders\":5},\"connections\":{\"crm\":6},"
                            + "\"projectDeployments\":{\"lookup\":12}},\"workflowProjectDeploymentId\":12,"
                            + "\"acceptedNeedsSha256\":\"shown-needs-hash\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appInstance.id").value(30));

        verify(appPreviewFacade).setChoices(1L, previewChoices);
    }

    @Test
    void testSetAppPreviewChoicesWithoutAHashOrAWorkflowDeploymentClearsTheDeployment() throws Exception {
        AppPreviewChoices previewChoices = new AppPreviewChoices(AppNeedChoices.empty(), null, false, null);

        when(appPreviewFacade.setChoices(1L, previewChoices)).thenReturn(previewDto());

        mockMvc
            .perform(
                put("/v1/apps/1/preview/choices").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"choices\":{}}"))
            .andExpect(status().isOk());

        verify(appPreviewFacade).setChoices(1L, previewChoices);
    }

    @Test
    void testUpdateAppPreviewUserAuthPassesTheMode() throws Exception {
        when(appPreviewFacade.updateUserAuth(1L, AppUserAuthMode.REQUIRED)).thenReturn(previewDto());

        mockMvc
            .perform(
                put("/v1/apps/1/preview/user-auth").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userAuthMode\":\"REQUIRED\"}"))
            .andExpect(status().isOk());

        verify(appPreviewFacade).updateUserAuth(eq(1L), eq(AppUserAuthMode.REQUIRED));
    }

    @Test
    void testRotateAppPreviewSecretKeyReturnsTheKeyOnce() throws Exception {
        when(appPreviewFacade.rotateKey(1L))
            .thenReturn(new AppSecretKeyDTO(appInstanceDto(Environment.DEVELOPMENT), "rotated"));

        mockMvc.perform(post("/v1/apps/1/preview/secret-key").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.secretKey").value("rotated"))
            .andExpect(jsonPath("$.appInstance.id").value(30));
    }

    @Test
    void testPreviewRoutesOutsideDevelopmentAre403() throws Exception {
        mockMvc.perform(get("/v1/apps/1/preview").header("X-Environment", "PRODUCTION"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("APP_OPERATION_DEVELOPMENT_ONLY"));
        mockMvc.perform(post("/v1/apps/1/preview/secret-key").header("X-Environment", "STAGING"))
            .andExpect(status().isForbidden());

        verifyNoInteractions(appPreviewFacade);
    }

    private static AppPreviewDTO previewDto() {
        return new AppPreviewDTO(
            appInstanceDto(Environment.DEVELOPMENT), 12L, confirmedNeedsDto(), List.of("Connection crm"));
    }

    private static AppInstanceDTO appInstanceDto(Environment environment) {
        return new AppInstanceDTO(
            30L, "instance-uuid-30", new AppInstanceDTO.AppSummary(1L, "Sales", "desc", null, false, AppStatus.ACTIVE),
            7L, environment, environment.name(), 3L, 31L, true, true, 2, ResourceVisibility.WORKSPACE,
            AppHostingTarget.VERCEL, null, "hint1234", null, AppUserAuthMode.NONE, Map.of(), null, null, Map.of(),
            "admin", Instant.EPOCH, "admin", Instant.EPOCH, 0);
    }

    private static ConfirmedNeedsDTO confirmedNeedsDto() {
        return new ConfirmedNeedsDTO(
            30L,
            List.of(
                new ConfirmedNeedDTO("apiCollection", "catalog", "hash-1", Map.of("name", "Catalog"), 4L, true, false,
                    List.of(), List.of(Map.of("name", "Catalog"))),
                new ConfirmedNeedDTO("table", "orders", "hash-2", Map.of("tableName", "orders"), 5L, false, false,
                    List.of("customer"), List.of())));
    }
}
