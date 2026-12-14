/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteComponentRuleServiceClientTest {

    private static final String ENABLED_COMPONENT_RULES_URL =
        "http://configuration-app/remote/component-rule-service/get-enabled-component-rules/slack";

    private static final String COMPONENT_RULES_JSON = """
        [
          {
            "id": 7,
            "componentName": "slack",
            "toolName": "sendMessage",
            "workspaceId": 3,
            "phase": "BEFORE",
            "ruleAction": "BLOCK",
            "condition": "inputParameters.channel == 'general'",
            "description": "No posts to general",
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
            ],
            "version": 2
          }
        ]
        """;

    private MockRestServiceServer mockRestServiceServer;
    private RemoteComponentRuleServiceClient remoteComponentRuleServiceClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteComponentRuleServiceClient = new RemoteComponentRuleServiceClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testGetEnabledComponentRulesOfAWorkspace() {
        mockRestServiceServer.expect(requestTo(ENABLED_COMPONENT_RULES_URL + "?workspaceId=3"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(COMPONENT_RULES_JSON, MediaType.APPLICATION_JSON));

        List<ComponentRule> componentRules = remoteComponentRuleServiceClient.getEnabledComponentRules("slack", 3L);

        assertThat(componentRules).hasSize(1);

        ComponentRule componentRule = componentRules.getFirst();

        assertThat(componentRule.getId()).isEqualTo(7L);
        assertThat(componentRule.getComponentName()).isEqualTo("slack");
        assertThat(componentRule.getToolName()).isEqualTo("sendMessage");
        assertThat(componentRule.getWorkspaceId()).isEqualTo(3L);
        assertThat(componentRule.getPhase()).isEqualTo(RulePhase.BEFORE);
        assertThat(componentRule.getRuleAction()).isEqualTo(RuleAction.BLOCK);
        assertThat(componentRule.getCondition()).isEqualTo("inputParameters.channel == 'general'");
        assertThat(componentRule.isEnabled()).isTrue();
        assertThat(componentRule.isStrict()).isTrue();
        assertThat(componentRule.getApprovalChannels())
            .containsExactly(
                new ComponentRuleApprovalChannel("discord", 1, "approvalRequest", Map.of("channelId", "9"), 5L));

        mockRestServiceServer.verify();
    }

    @Test
    void testGetEnabledComponentRulesWithoutAWorkspaceSendsNoWorkspaceId() {
        mockRestServiceServer.expect(requestTo(ENABLED_COMPONENT_RULES_URL))
            .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(remoteComponentRuleServiceClient.getEnabledComponentRules("slack", null)).isEmpty();

        mockRestServiceServer.verify();
    }
}
