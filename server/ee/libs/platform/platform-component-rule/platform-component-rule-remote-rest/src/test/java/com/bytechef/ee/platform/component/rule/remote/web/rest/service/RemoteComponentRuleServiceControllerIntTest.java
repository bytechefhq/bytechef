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

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import java.util.List;
import java.util.Map;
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
@ContextConfiguration(classes = RemoteComponentRuleServiceControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(controllers = RemoteComponentRuleServiceController.class, properties = "bytechef.edition=ee")
class RemoteComponentRuleServiceControllerIntTest {

    @MockitoBean
    private ComponentRuleService componentRuleService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetEnabledComponentRulesOfAWorkspace() throws Exception {
        when(componentRuleService.getEnabledComponentRules("slack", 3L))
            .thenReturn(List.of(createComponentRule()));

        mockMvc
            .perform(
                get("/remote/component-rule-service/get-enabled-component-rules/slack")
                    .param("workspaceId", "3")
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    """
                        [
                          {
                            "id": 7,
                            "componentName": "slack",
                            "toolName": "sendMessage",
                            "workspaceId": 3,
                            "phase": "BEFORE",
                            "ruleAction": "BLOCK",
                            "condition": "true",
                            "enabled": true,
                            "strict": true,
                            "approvalChannels": [
                              {
                                "componentName": "discord",
                                "componentVersion": 1,
                                "clusterElementName": "approvalRequest",
                                "parameters": {"channelId": "9"},
                                "connectionId": 5
                              }
                            ]
                          }
                        ]
                        """));
    }

    @Test
    void testGetEnabledComponentRulesWithoutAWorkspace() throws Exception {
        when(componentRuleService.getEnabledComponentRules("slack", null))
            .thenReturn(List.of());

        mockMvc
            .perform(
                get("/remote/component-rule-service/get-enabled-component-rules/slack")
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().json("[]"));
    }

    private static ComponentRule createComponentRule() {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setId(7L);
        componentRule.setApprovalChannels(
            List.of(new ComponentRuleApprovalChannel("discord", 1, "approvalRequest", Map.of("channelId", "9"), 5L)));
        componentRule.setComponentName("slack");
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(3L);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.BLOCK);
        componentRule.setCondition("true");
        componentRule.setStrict(true);

        return componentRule;
    }

    @Configuration
    @Import(RemoteComponentRuleServiceController.class)
    static class RemoteControllerTestConfiguration {
    }
}
