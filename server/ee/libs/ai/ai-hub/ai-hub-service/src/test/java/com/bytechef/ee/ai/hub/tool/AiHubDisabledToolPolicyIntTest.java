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
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.repository.AiHubDisabledToolRepository;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolServiceImpl;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import({
    AiHubDisabledToolServiceImpl.class, PostgreSQLContainerConfiguration.class
})
public class AiHubDisabledToolPolicyIntTest {

    private static final long OTHER_USER_ID = 4L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;

    private static final List<ClusterElementToolCallback> TOOL_CALLBACKS = List.of(
        toolCallback("slack", "sendMessage"), toolCallback("slack", "listChannels"),
        toolCallback("gmail", "sendMessage"));

    @Autowired
    private AiHubDisabledToolRepository aiHubDisabledToolRepository;

    @Autowired
    private AiHubDisabledToolService aiHubDisabledToolService;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    private AiHubDisabledToolPolicy aiHubDisabledToolPolicy;

    @BeforeEach
    public void beforeEach() {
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
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", "sendMessage", false);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactly("slack_sendMessage");
    }

    @Test
    public void testADisabledComponentTurnsAllItsToolsOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", null, false);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactlyInAnyOrder(
            "slack_sendMessage", "slack_listChannels");
    }

    @Test
    public void testTurningAComponentBackOnKeepsItsDisabledToolsOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", "sendMessage", false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", null, true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).containsExactly("slack_sendMessage");

        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", "sendMessage", true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testTurningOffTwiceStoresOneRow() {
        for (int index = 0; index < 2; index++) {
            aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", null, false);
            aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", "sendMessage", false);
        }

        assertThat(aiHubDisabledToolService.getDisabledTools(USER_ID, WORKSPACE_ID, null))
            .extracting(AiHubDisabledTool::getToolName)
            .containsExactlyInAnyOrder(null, "sendMessage");
    }

    @Test
    public void testADisabledMcpServerLeavesTheOtherServersOn() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, THREAD_ID, "mcpClient", "11", false);

        assertThat(isMcpServerDisabled(THREAD_ID, 11L)).isTrue();
        assertThat(isMcpServerDisabled(THREAD_ID, 12L)).isFalse();
        assertThat(isMcpServerDisabled("thread-2", 11L)).isFalse();
    }

    @Test
    public void testADisabledMcpClientTurnsEveryServerOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "mcpClient", null, false);

        assertThat(isMcpServerDisabled(THREAD_ID, 11L)).isTrue();
        assertThat(isMcpServerDisabled(THREAD_ID, 12L)).isTrue();
    }

    @Test
    public void testAnEarlierMcpToolsSwitchKeepsEveryServerOff() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "mcpClient", "mcpTools", false);

        assertThat(isMcpServerDisabled(THREAD_ID, 11L)).isTrue();
        assertThat(isMcpServerDisabled(THREAD_ID, 12L)).isTrue();
    }

    private boolean isMcpServerDisabled(String threadId, long connectionId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .userId(USER_ID)
            .workspaceId(WORKSPACE_ID)
            .conversationId(threadId)
            .build();

        return aiHubDisabledToolPolicy.isMcpServerDisabled(invocationContext, connectionId);
    }

    @Test
    public void testSwitchesApplyOnlyToTheirUserAndWorkspace() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "slack", null, false);

        assertThat(disabledToolNames(OTHER_USER_ID, WORKSPACE_ID)).isEmpty();
        assertThat(disabledToolNames(USER_ID, OTHER_WORKSPACE_ID)).isEmpty();
    }

    @Test
    public void testAChatSwitchAppliesOnlyToThatChat() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, THREAD_ID, "slack", null, false);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID, THREAD_ID)).containsExactlyInAnyOrder(
            "slack_sendMessage", "slack_listChannels");
        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID, "thread-2")).isEmpty();
        assertThat(disabledToolNames(OTHER_USER_ID, WORKSPACE_ID, THREAD_ID)).isEmpty();
        assertThat(aiHubDisabledToolService.getDisabledTools(USER_ID, WORKSPACE_ID, null)).isEmpty();
    }

    @Test
    public void testAChatCannotTurnOnWhatIsOffInAllChats() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "gmail", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, THREAD_ID, "gmail", null, true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID, THREAD_ID)).containsExactly("gmail_sendMessage");
    }

    @Test
    public void testTurningAComponentOnInAllChatsKeepsItOffInTheChat() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "gmail", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, THREAD_ID, "gmail", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "gmail", null, true);

        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID)).isEmpty();
        assertThat(disabledToolNames(USER_ID, WORKSPACE_ID, THREAD_ID)).containsExactly("gmail_sendMessage");
    }

    @Test
    public void testDeletingAChatDeletesItsSwitches() {
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, THREAD_ID, "slack", null, false);
        aiHubDisabledToolService.updateEnabled(USER_ID, WORKSPACE_ID, null, "gmail", null, false);

        applicationEventPublisher.publishEvent(new AiHubChatDeletedEvent(1L, THREAD_ID));

        assertThat(aiHubDisabledToolRepository.findAll())
            .extracting(AiHubDisabledTool::getComponentName)
            .containsExactly("gmail");
    }

    private Set<String> disabledToolNames(long userId, long workspaceId) {
        return disabledToolNames(userId, workspaceId, null);
    }

    private Set<String> disabledToolNames(long userId, long workspaceId, @Nullable String threadId) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .userId(userId)
            .workspaceId(workspaceId)
            .conversationId(threadId)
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
