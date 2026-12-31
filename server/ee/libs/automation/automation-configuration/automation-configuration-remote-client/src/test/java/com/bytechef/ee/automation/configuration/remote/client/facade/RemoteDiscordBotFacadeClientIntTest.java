/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.BotGuard;
import com.bytechef.automation.configuration.facade.DiscordBotFacadeImpl;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.configuration.remote.client.config.AutomationConfigurationIntTestData;
import com.bytechef.ee.automation.configuration.remote.client.config.AutomationConfigurationRemoteClientIntTestConfiguration;
import com.bytechef.ee.automation.configuration.remote.grpc.DiscordBotRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationConfigurationRemoteClientIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
        "spring.liquibase.contexts=configuration,connection,execution,user"
    })
class RemoteDiscordBotFacadeClientIntTest {

    private static final String FIRST_BOT_TOKEN = "MTExMTExMTExMQ.first.secret";
    private static final String SECOND_BOT_TOKEN = "MjIyMjIyMjIyMg.second.secret";
    private static final String TRIGGER_NAME = "trigger_1";

    @Autowired
    private AutomationConfigurationIntTestData automationConfigurationIntTestData;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ObjectProvider<PermissionService> permissionServiceProvider;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private ObjectProvider<TenantService> tenantServiceProvider;

    @Autowired
    private WorkflowService workflowService;

    private InProcessGrpc inProcessGrpc;
    private RemoteDiscordBotFacadeClient remoteDiscordBotFacadeClient;
    private Workspace workspace;

    @BeforeEach
    void beforeEach() throws IOException {
        BotGuard botGuard = new BotGuard(
            connectionService, permissionServiceProvider, platformTransactionManager, projectDeploymentService,
            projectDeploymentWorkflowService, projectOwnershipService, projectWorkflowService, workflowService);

        inProcessGrpc = new InProcessGrpc(
            new DiscordBotRemoteServiceGrpcServer(
                new DiscordBotFacadeImpl(
                    botGuard, connectionService, SpelEvaluator.create(), projectDeploymentWorkflowService,
                    projectWorkflowService, tenantServiceProvider, workflowService)),
            List.of(), List.of());

        remoteDiscordBotFacadeClient = new RemoteDiscordBotFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));

        workspace = automationConfigurationIntTestData.createWorkspace("workspace");
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();

        automationConfigurationIntTestData.deleteAll();
    }

    @Test
    void testGetDiscordBots() {
        DeployedBot firstDeployedBot = deployBot("First", FIRST_BOT_TOKEN, """
            {"guildId": "g1", "allowDirectMessages": false}""");
        DeployedBot secondDeployedBot = deployBot("Second", SECOND_BOT_TOKEN, "{}");

        DiscordBots discordBots = remoteDiscordBotFacadeClient.getDiscordBots();

        assertThat(discordBots.bots()).containsExactlyInAnyOrder(
            new DiscordBot(
                TenantContext.getCurrentTenantId(), "1111111111", firstDeployedBot.workflowExecutionId(),
                firstDeployedBot.connectionId(), "g1", false),
            new DiscordBot(
                TenantContext.getCurrentTenantId(), "2222222222", secondDeployedBot.workflowExecutionId(),
                secondDeployedBot.connectionId(), null, true));
        assertThat(discordBots.unreadableTenantIds()).isEmpty();
    }

    @Test
    void testAnEmptyListStaysEmpty() {
        assertThat(remoteDiscordBotFacadeClient.getDiscordBots()).isEqualTo(new DiscordBots(List.of(), Set.of()));
    }

    @Test
    void testATenantWithABrokenWorkflowIsReportedNextToTheOtherBots() {
        DeployedBot brokenDeployedBot = deployBot("Broken", FIRST_BOT_TOKEN, "{}");
        DeployedBot deployedBot = deployBot("Working", SECOND_BOT_TOKEN, "{}");

        workflowService.delete(List.of(brokenDeployedBot.workflowId()));

        DiscordBots discordBots = remoteDiscordBotFacadeClient.getDiscordBots();

        assertThat(discordBots.bots()).extracting(DiscordBot::workflowExecutionId)
            .containsExactly(deployedBot.workflowExecutionId());
        assertThat(discordBots.unreadableTenantIds()).containsExactly(TenantContext.getCurrentTenantId());
    }

    private DeployedBot deployBot(String name, String token, String triggerParameters) {
        Connection connection = connectionService.create(
            Connection.builder()
                .authorizationType(AuthorizationType.CUSTOM)
                .componentName(DiscordBot.COMPONENT_NAME)
                .connectionVersion(DiscordBot.COMPONENT_VERSION)
                .name(name)
                .parameters(Map.of(DiscordBot.TOKEN, token))
                .type(PlatformType.AUTOMATION)
                .build());

        Project project = automationConfigurationIntTestData.createProject(name, workspace.getId());

        Workflow workflow = workflowService.create(
            """
                {"label": "%s", "triggers": [{"name": "%s", "type": "%s", "parameters": %s}], "tasks": []}"""
                .formatted(name, TRIGGER_NAME, DiscordBot.TRIGGER_TYPE, triggerParameters),
            Workflow.Format.JSON, Workflow.SourceType.JDBC);

        ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
            project.getId(), 1, workflow.getId(), ProjectWorkflowType.AI_AGENT);

        ProjectDeployment projectDeployment = automationConfigurationIntTestData.createProjectDeployment(
            name, project.getId(), 1, Environment.PRODUCTION, List.of());

        projectDeploymentService.updateEnabled(projectDeployment.getId(), true);

        automationConfigurationIntTestData.createProjectDeploymentWorkflow(
            projectDeployment.getId(), workflow.getId(), true, Map.of(),
            List.of(
                new ProjectDeploymentWorkflowConnection(
                    connection.getId(), DiscordBot.COMPONENT_NAME, TRIGGER_NAME)));

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeployment.getId(), projectWorkflow.getUuidAsString(), TRIGGER_NAME);

        return new DeployedBot(connection.getId(), workflow.getId(), workflowExecutionId.toString());
    }

    private record DeployedBot(long connectionId, String workflowId, String workflowExecutionId) {
    }
}
