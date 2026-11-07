/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.web.rest.service;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = RemoteComponentRuleSettingsServiceControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(controllers = RemoteComponentRuleSettingsServiceController.class, properties = "bytechef.edition=ee")
class RemoteComponentRuleSettingsServiceControllerIntTest {

    private static final String SETTINGS_JSON = """
        {"observeMode": true, "approvalExpiresInHours": 24}""";
    private static final String SETTINGS_PATH = "/remote/component-rule-settings-service/get-settings";

    @MockitoBean
    private ComponentRuleSettingsService componentRuleSettingsService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetSettingsOfAWorkspace() throws Exception {
        when(componentRuleSettingsService.getSettings(3L)).thenReturn(new ComponentRuleSettings(true, 24));

        mockMvc
            .perform(
                get(SETTINGS_PATH).param("workspaceId", "3")
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().json(SETTINGS_JSON));
    }

    @Test
    void testGetSettingsWithoutAWorkspace() throws Exception {
        when(componentRuleSettingsService.getSettings(null)).thenReturn(new ComponentRuleSettings(true, 24));

        mockMvc
            .perform(get(SETTINGS_PATH).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().json(SETTINGS_JSON));
    }

    @Configuration
    @Import(RemoteComponentRuleSettingsServiceController.class)
    static class RemoteControllerTestConfiguration {
    }
}
