/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.repository.AiHubDisabledToolRepository;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolServiceImpl;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubDisabledToolPolicyIntTest {

    private static final long OTHER_USER_ID = 4L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;

    private static final List<ClusterElementToolCallback> TOOL_CALLBACKS = List.of(
        toolCallback("slack", "sendMessage"), toolCallback("slack", "listChannels"),
        toolCallback("gmail", "sendMessage"));

    @Autowired
    private AiHubDisabledToolRepository aiHubDisabledToolRepository;

    private AiHubDisabledToolPolicy aiHubDisabledToolPolicy;
    private AiHubDisabledToolService aiHubDisabledToolService;

    @BeforeEach
    public void beforeEach() {
        aiHubDisabledToolService = new AiHubDisabledToolServiceImpl(aiHubDisabledToolRepository);

        aiHubDisabledToolPolicy = new AiHubDisabledToolPolicy(aiHubDisabledToolService);
    }

    @AfterEach
    public void afterEach() {
        aiHubDisabledToolRepository.deleteAll();
    }

    @Test
    public void testEveryToolIsOnByDefault() {
        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testADisabledToolLeavesTheOtherToolsOfItsComponentOn() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", "sendMessage", false);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactly("slack_sendMessage");
    }

    @Test
    public void testADisabledComponentTurnsAllItsToolsOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", null, false);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactlyInAnyOrder(
            "slack_sendMessage", "slack_listChannels");
    }

    @Test
    public void testTurningAComponentBackOnKeepsItsDisabledToolsOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", "sendMessage", false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", null, true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactly("slack_sendMessage");

        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", "sendMessage", true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testTurningOffTwiceStoresOneRow() {
        for (int index = 0; index < 2; index++) {
            aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", null, false);
            aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", "sendMessage", false);
        }

        assertThat(aiHubDisabledToolService.getDisabledTools(USER_ID, WORKSPACE_ID))
            .extracting(AiHubDisabledTool::getToolName)
            .containsExactlyInAnyOrder(null, "sendMessage");
    }

    @Test
    public void testSwitchesApplyOnlyToTheirUserAndWorkspace() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, "slack", null, false);

        assertThat(disabledToolNames(OTHER_USER_ID, WORKSPACE_ID)).isEmpty();
        assertThat(disabledToolNames(USER_ID, OTHER_WORKSPACE_ID)).isEmpty();
    }

    private Set<String> disabledToolNames(long userId, long workspaceId) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .userId(userId)
            .workspaceId(workspaceId)
            .build();

        return aiHubDisabledToolPolicy.getDisabledToolNames(agentToolInvocationContext, TOOL_CALLBACKS);
    }

    private static ClusterElementToolCallback toolCallback(String componentName, String clusterElementName) {
        ClusterElementToolCallback clusterElementToolCallback = mock(ClusterElementToolCallback.class);

        when(clusterElementToolCallback.getClusterElementName()).thenReturn(clusterElementName);
        when(clusterElementToolCallback.getComponentName()).thenReturn(componentName);
        when(clusterElementToolCallback.getToolName()).thenReturn(componentName + "_" + clusterElementName);

        return clusterElementToolCallback;
    }
}
