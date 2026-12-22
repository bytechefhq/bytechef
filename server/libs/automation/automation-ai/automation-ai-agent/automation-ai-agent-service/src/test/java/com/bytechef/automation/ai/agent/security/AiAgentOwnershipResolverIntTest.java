/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.agent.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.ai.agent.config.AutomationAiAgentIntTestConfiguration;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.repository.AiAgentChannelRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentElementRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolver;
import com.bytechef.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationAiAgentIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class AiAgentOwnershipResolverIntTest {

    private static final long CALLER_WORKSPACE_ID = 42L;
    private static final long FOREIGN_WORKSPACE_ID = 99L;
    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired
    private AiAgentChannelOwnershipResolver aiAgentChannelOwnershipResolver;

    @Autowired
    private AiAgentChannelRepository aiAgentChannelRepository;

    @Autowired
    private AiAgentElementOwnershipResolver aiAgentElementOwnershipResolver;

    @Autowired
    private AiAgentElementRepository aiAgentElementRepository;

    @Autowired
    private AiAgentOwnershipResolver aiAgentOwnershipResolver;

    @Autowired
    private AiAgentRepository aiAgentRepository;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        aiAgentElementRepository.deleteAll();
        aiAgentChannelRepository.deleteAll();
        aiAgentRepository.deleteAll();
    }

    @Test
    void testResourceTypes() {
        assertThat(aiAgentOwnershipResolver.resourceType()).isEqualTo("AiAgent");
        assertThat(aiAgentChannelOwnershipResolver.resourceType()).isEqualTo("AiAgentChannel");
        assertThat(aiAgentElementOwnershipResolver.resourceType()).isEqualTo("AiAgentElement");
    }

    @Test
    void testAgentResolvesToItsOwnWorkspace() {
        AiAgent callerAgent = saveAgent(CALLER_WORKSPACE_ID);
        AiAgent foreignAgent = saveAgent(FOREIGN_WORKSPACE_ID);

        assertThat(workspaceId(aiAgentOwnershipResolver, callerAgent.getId())).isEqualTo(CALLER_WORKSPACE_ID);
        assertThat(workspaceId(aiAgentOwnershipResolver, foreignAgent.getId())).isEqualTo(FOREIGN_WORKSPACE_ID);
    }

    @Test
    void testChannelResolvesToItsAgentsWorkspace() {
        AiAgentChannel callerChannel = saveChannel(saveAgent(CALLER_WORKSPACE_ID));
        AiAgentChannel foreignChannel = saveChannel(saveAgent(FOREIGN_WORKSPACE_ID));

        assertThat(workspaceId(aiAgentChannelOwnershipResolver, callerChannel.getId()))
            .isEqualTo(CALLER_WORKSPACE_ID);
        assertThat(workspaceId(aiAgentChannelOwnershipResolver, foreignChannel.getId()))
            .isEqualTo(FOREIGN_WORKSPACE_ID);
    }

    @Test
    void testElementResolvesToItsAgentsWorkspace() {
        AiAgentElement callerElement = saveElement(saveAgent(CALLER_WORKSPACE_ID));
        AiAgentElement foreignElement = saveElement(saveAgent(FOREIGN_WORKSPACE_ID));

        assertThat(workspaceId(aiAgentElementOwnershipResolver, callerElement.getId()))
            .isEqualTo(CALLER_WORKSPACE_ID);
        assertThat(workspaceId(aiAgentElementOwnershipResolver, foreignElement.getId()))
            .isEqualTo(FOREIGN_WORKSPACE_ID);
    }

    @Test
    void testWorkspacelessAgentIsUnknown() {
        AiAgent agent = saveAgent(null);

        assertIsUnknown(aiAgentOwnershipResolver, agent.getId());
        assertIsUnknown(aiAgentChannelOwnershipResolver, saveChannel(agent).getId());
        assertIsUnknown(aiAgentElementOwnershipResolver, saveElement(agent).getId());
    }

    @Test
    void testUnknownIdIsUnknown() {
        assertIsUnknown(aiAgentOwnershipResolver, UNKNOWN_ID);
        assertIsUnknown(aiAgentChannelOwnershipResolver, UNKNOWN_ID);
        assertIsUnknown(aiAgentElementOwnershipResolver, UNKNOWN_ID);
    }

    @Test
    void testWorkspacelessAgentIsDeniedThroughTheEvaluator() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("user", null, List.of()));

        PermissionServiceImpl permissionService = new PermissionServiceImpl(
            mock(CurrentUserResolver.class), mock(ProjectRepository.class),
            List.of(aiAgentOwnershipResolver, aiAgentChannelOwnershipResolver, aiAgentElementOwnershipResolver),
            List.of(), mock(ResourceVisibilityResolver.class));

        AiAgent ownedAgent = saveAgent(CALLER_WORKSPACE_ID);
        AiAgent workspacelessAgent = saveAgent(null);

        assertThat(permissionService.hasResourceScope(ownedAgent.getId(), "AiAgent", "AGENT_EDIT")).isTrue();
        assertThat(permissionService.hasResourceScope(workspacelessAgent.getId(), "AiAgent", "AGENT_EDIT")).isFalse();

        assertThat(permissionService.hasResourceScope(
            saveChannel(ownedAgent).getId(), "AiAgentChannel", "AGENT_EDIT")).isTrue();
        assertThat(permissionService.hasResourceScope(
            saveChannel(workspacelessAgent).getId(), "AiAgentChannel", "AGENT_EDIT")).isFalse();

        assertThat(permissionService.hasResourceScope(
            saveElement(ownedAgent).getId(), "AiAgentElement", "AGENT_EDIT")).isTrue();
        assertThat(permissionService.hasResourceScope(
            saveElement(workspacelessAgent).getId(), "AiAgentElement", "AGENT_EDIT")).isFalse();
    }

    private static void assertIsUnknown(ResourceOwnershipResolver resourceOwnershipResolver, long id) {
        ResourceOwnershipResolver.ResourceOwner resourceOwner = resourceOwnershipResolver.resolveOwner(id);

        assertThat(resourceOwner.workspaceId()).isEmpty();
    }

    private static long workspaceId(ResourceOwnershipResolver resourceOwnershipResolver, long id) {
        ResourceOwnershipResolver.ResourceOwner resourceOwner = resourceOwnershipResolver.resolveOwner(id);

        return resourceOwner.workspaceId()
            .orElseThrow();
    }

    private AiAgent saveAgent(@Nullable Long workspaceId) {
        AiAgent agent = new AiAgent();

        String name = "agent_" + UUID.randomUUID();

        agent.setName(name.substring(0, 32));
        agent.setProjectWorkflowUuid(UUID.randomUUID());
        agent.setTitle("Agent");
        agent.setUuid(UUID.randomUUID());
        agent.setWorkspaceId(workspaceId);

        return aiAgentRepository.save(agent);
    }

    private AiAgentChannel saveChannel(AiAgent agent) {
        AiAgentChannel channel = new AiAgentChannel(agent.getId(), "webhook");

        channel.setNodeName("webhook_1");

        return aiAgentChannelRepository.save(channel);
    }

    private AiAgentElement saveElement(AiAgent agent) {
        AiAgentElement element = new AiAgentElement(agent.getId(), AiAgentElement.KIND_TOOL);

        element.setNodeName("tool_1");

        return aiAgentElementRepository.save(element);
    }
}
