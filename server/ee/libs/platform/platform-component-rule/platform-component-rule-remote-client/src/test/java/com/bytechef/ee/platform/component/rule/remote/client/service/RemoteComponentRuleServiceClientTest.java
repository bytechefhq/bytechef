/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.remote.grpc.ComponentRuleProtoMapper;
import com.bytechef.ee.platform.component.rule.remote.grpc.ComponentRuleRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import io.grpc.StatusRuntimeException;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteComponentRuleServiceClientTest {

    private final ComponentRuleService componentRuleService = mock(ComponentRuleService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteComponentRuleServiceClient remoteComponentRuleServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();

        inProcessGrpc = new InProcessGrpc(
            new ComponentRuleRemoteServiceGrpcServer(componentRuleService, new ComponentRuleProtoMapper(objectMapper)),
            List.of(), List.of());

        remoteComponentRuleServiceClient = new RemoteComponentRuleServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), objectMapper);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetEnabledComponentRulesOfAWorkspace() {
        when(componentRuleService.getEnabledComponentRules("slack", 3L)).thenReturn(List.of(createComponentRule()));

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
        assertThat(componentRule.getDescription()).isEqualTo("No posts to general");
        assertThat(componentRule.isEnabled()).isTrue();
        assertThat(componentRule.isStrict()).isTrue();
        assertThat(componentRule.getApprovalChannels()).containsExactly(createApprovalChannel());
    }

    @Test
    void testGetEnabledComponentRulesWithoutAWorkspaceSendsNoWorkspaceId() {
        when(componentRuleService.getEnabledComponentRules("slack", null)).thenReturn(List.of());

        assertThat(remoteComponentRuleServiceClient.getEnabledComponentRules("slack", null)).isEmpty();

        verify(componentRuleService).getEnabledComponentRules("slack", null);
    }

    @Test
    void testAFailedLookupThrows() {
        when(componentRuleService.getEnabledComponentRules("slack", 3L)).thenThrow(new IllegalStateException("failed"));

        assertThatThrownBy(() -> remoteComponentRuleServiceClient.getEnabledComponentRules("slack", 3L))
            .isInstanceOf(StatusRuntimeException.class);
    }

    private static ComponentRuleApprovalChannel createApprovalChannel() {
        return new ComponentRuleApprovalChannel("discord", 1, "approvalRequest", Map.of("channelId", "9"), 5L);
    }

    private static ComponentRule createComponentRule() {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setApprovalChannels(List.of(createApprovalChannel()));
        componentRule.setComponentName("slack");
        componentRule.setCondition("inputParameters.channel == 'general'");
        componentRule.setDescription("No posts to general");
        componentRule.setEnabled(true);
        componentRule.setId(7L);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.BLOCK);
        componentRule.setStrict(true);
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(3L);

        return componentRule;
    }
}
