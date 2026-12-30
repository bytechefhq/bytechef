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

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DiscordBotFacadeTest {

    private static final String TOKEN = "MTExMTExMTExMQ.first.secret";
    private static final String WORKFLOW_UUID = "4f1c4b0e-8f53-4c41-9c33-5d4c2b8a1f10";

    private final BotGuard botGuard = mock(BotGuard.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService = mock(
        ProjectDeploymentWorkflowService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    @BeforeEach
    void beforeEach() {
        when(botGuard.isDeploymentActive(any())).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("public"));
    }

    @Test
    void testListsAPublishedAgentsBot() {
        mockConnection(TOKEN);
        mockDeploymentWorkflow(Map.of(), "");

        assertThat(getDiscordBots()).containsExactly(createDiscordBot("public", "1111111111", null, true));
    }

    @Test
    void testSkipsADisabledWorkflowAndADisabledDeployment() {
        mockConnection(TOKEN);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mockDeploymentWorkflow(Map.of(), "");

        projectDeploymentWorkflow.setEnabled(false);

        assertThat(getDiscordBots()).isEmpty();

        projectDeploymentWorkflow.setEnabled(true);

        when(botGuard.isDeploymentActive(projectDeploymentWorkflow)).thenReturn(false);

        assertThat(getDiscordBots()).isEmpty();
    }

    @Test
    void testReadsTheSettingsWithTheDeploymentsInputs() {
        mockConnection(TOKEN);
        mockDeploymentWorkflow(
            Map.of("server", "g1", "direct", false),
            "\"guildId\": \"${server}\", \"allowDirectMessages\": \"${direct}\"");

        assertThat(getDiscordBots()).containsExactly(createDiscordBot("public", "1111111111", "g1", false));
    }

    @Test
    void testAnEmptyServerMeansEveryServer() {
        mockConnection(TOKEN);
        mockDeploymentWorkflow(Map.of(), "\"guildId\": \"\"");

        assertThat(getDiscordBots()).containsExactly(createDiscordBot("public", "1111111111", null, true));
    }

    @Test
    void testATokenThatDoesNotDecodeCountsAsItsOwnBot() {
        mockConnection("%%%");
        mockDeploymentWorkflow(Map.of(), "");

        assertThat(getDiscordBots()).containsExactly(createDiscordBot("public", "public:21", null, true));
    }

    @Test
    void testListsBotsOfEveryTenant() {
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002", "000003"));

        List<String> readTenantIds = new ArrayList<>();
        Connection connection = createConnection(TOKEN);

        when(connectionService.getConnections("discord", 1, PlatformType.AUTOMATION)).thenAnswer(invocation -> {
            String tenantId = TenantContext.getCurrentTenantId();

            readTenantIds.add(tenantId);

            if ("000002".equals(tenantId)) {
                throw new IllegalStateException("Unreadable");
            }

            return List.of(connection);
        });
        mockDeploymentWorkflow(Map.of(), "");

        DiscordBots discordBots = createDiscordBotFacade(tenantService).getDiscordBots();

        assertThat(readTenantIds).containsExactly("000001", "000002", "000003");
        assertThat(discordBots.bots()).extracting(DiscordBot::tenantId)
            .containsExactly("000001", "000003");
        assertThat(discordBots.unreadableTenantIds()).isEqualTo(Set.of("000002"));
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("public");
    }

    @Test
    void testABrokenWorkflowDoesNotHideTheOtherBots() {
        mockConnection(TOKEN);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mockDeploymentWorkflow(Map.of(), "");
        ProjectDeploymentWorkflow brokenProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        brokenProjectDeploymentWorkflow.setEnabled(true);
        brokenProjectDeploymentWorkflow.setProjectDeploymentId(6L);
        brokenProjectDeploymentWorkflow.setWorkflowId("broken");

        when(workflowService.getWorkflow("broken")).thenThrow(new IllegalStateException("Broken"));
        when(projectDeploymentWorkflowService.getConnectionProjectDeploymentWorkflows(21L))
            .thenReturn(List.of(brokenProjectDeploymentWorkflow, projectDeploymentWorkflow));

        DiscordBots discordBots = createDiscordBotFacade(tenantService).getDiscordBots();

        assertThat(discordBots.bots()).containsExactly(createDiscordBot("public", "1111111111", null, true));
        assertThat(discordBots.unreadableTenantIds()).isEqualTo(Set.of("public"));
    }

    @Test
    void testAConnectionOfAnotherStepIsNotABot() {
        Connection connection = createConnection("MjIyMjIyMjIyMg.x.y");

        connection.setId(22L);

        when(connectionService.getConnections("discord", 1, PlatformType.AUTOMATION)).thenReturn(List.of(connection));

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mockDeploymentWorkflow(Map.of(), "");

        projectDeploymentWorkflow.setConnections(
            List.of(
                new ProjectDeploymentWorkflowConnection(21L, "discord", "trigger_1"),
                new ProjectDeploymentWorkflowConnection(22L, "discord", "discord_1")));

        when(projectDeploymentWorkflowService.getConnectionProjectDeploymentWorkflows(22L))
            .thenReturn(List.of(projectDeploymentWorkflow));

        assertThat(getDiscordBots()).isEmpty();
    }

    @Test
    void testReadsTheCurrentTenantWithoutATenantService() {
        mockConnection(TOKEN);
        mockDeploymentWorkflow(Map.of(), "");

        DiscordBots discordBots = createDiscordBotFacade(null).getDiscordBots();

        assertThat(discordBots.bots()).hasSize(1);
    }

    private static Connection createConnection(String token) {
        Connection connection = new Connection();

        connection.setId(21L);
        connection.setParameters(Map.of("token", token));

        return connection;
    }

    private static DiscordBot createDiscordBot(
        String tenantId, String botId, String guildId, boolean allowDirectMessages) {

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 5L, WORKFLOW_UUID, "trigger_1");

        return new DiscordBot(tenantId, botId, workflowExecutionId.toString(), 21, guildId, allowDirectMessages);
    }

    private DiscordBotFacadeImpl createDiscordBotFacade(TenantService tenantService) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (tenantService != null) {
            beanFactory.addBean("tenantService", tenantService);
        }

        ObjectProvider<TenantService> tenantServiceProvider = beanFactory.getBeanProvider(TenantService.class);

        return new DiscordBotFacadeImpl(
            botGuard, connectionService, SpelEvaluator.create(), projectDeploymentWorkflowService,
            projectWorkflowService, tenantServiceProvider, workflowService);
    }

    private List<DiscordBot> getDiscordBots() {
        DiscordBots discordBots = createDiscordBotFacade(tenantService).getDiscordBots();

        assertThat(discordBots.unreadableTenantIds()).isEmpty();

        return discordBots.bots();
    }

    private void mockConnection(String token) {
        Connection connection = createConnection(token);

        when(connectionService.getConnections("discord", 1, PlatformType.AUTOMATION)).thenReturn(List.of(connection));
    }

    private ProjectDeploymentWorkflow mockDeploymentWorkflow(Map<String, ?> inputs, String parameters) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(
            List.of(new ProjectDeploymentWorkflowConnection(21L, "discord", "trigger_1")));
        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setInputs(inputs);
        projectDeploymentWorkflow.setProjectDeploymentId(5L);
        projectDeploymentWorkflow.setWorkflowId("w1");

        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getUuidAsString()).thenReturn(WORKFLOW_UUID);
        when(projectDeploymentWorkflowService.getConnectionProjectDeploymentWorkflows(21L))
            .thenReturn(List.of(projectDeploymentWorkflow, projectDeploymentWorkflow));
        when(projectWorkflowService.getWorkflowProjectWorkflow("w1")).thenReturn(projectWorkflow);

        String definition = """
            {
                "triggers": [
                    {"name": "trigger_1", "type": "discord/v1/newAgentMessage", "parameters": {{parameters}}},
                    {"name": "trigger_2", "type": "discord/v1/newMessage"}
                ],
                "tasks": []
            }""".replace("{{parameters}", "{" + parameters);

        when(workflowService.getWorkflow("w1")).thenReturn(new Workflow("w1", definition, Workflow.Format.JSON));

        return projectDeploymentWorkflow;
    }
}
