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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBotToken;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class DiscordBotFacadeImpl implements DiscordBotFacade {

    private static final String ALLOW_DIRECT_MESSAGES = "allowDirectMessages";
    private static final String GUILD_ID = "guildId";
    private static final Logger log = LoggerFactory.getLogger(DiscordBotFacadeImpl.class);

    private final BotGuard botGuard;
    private final ConnectionService connectionService;
    private final Evaluator evaluator;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<TenantService> tenantServiceProvider;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public DiscordBotFacadeImpl(
        BotGuard botGuard, ConnectionService connectionService, Evaluator evaluator,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectWorkflowService projectWorkflowService, ObjectProvider<TenantService> tenantServiceProvider,
        WorkflowService workflowService) {

        this.botGuard = botGuard;
        this.connectionService = connectionService;
        this.evaluator = evaluator;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectWorkflowService = projectWorkflowService;
        this.tenantServiceProvider = tenantServiceProvider;
        this.workflowService = workflowService;
    }

    @Override
    public DiscordBots getDiscordBots() {
        List<DiscordBot> discordBots = new ArrayList<>();
        Set<String> unreadableTenantIds = new HashSet<>();

        for (String tenantId : getTenantIds()) {
            try {
                discordBots.addAll(
                    TenantContext.callWithTenantId(
                        tenantId, () -> getTenantDiscordBots(tenantId, unreadableTenantIds)));
            } catch (RuntimeException exception) {
                Class<? extends RuntimeException> exceptionClass = exception.getClass();

                log.warn(
                    "Unable to read the Discord bots of tenant {}: {}", tenantId, exceptionClass.getSimpleName());

                unreadableTenantIds.add(tenantId);
            }
        }

        return new DiscordBots(discordBots, unreadableTenantIds);
    }

    private static String getBotId(String tenantId, Connection connection) {
        String botId = null;

        try {
            Map<String, ?> parameters = connection.getParameters();

            botId = DiscordBotToken.getBotId(parameters.get(DiscordBot.TOKEN));
        } catch (RuntimeException exception) {
            Class<? extends RuntimeException> exceptionClass = exception.getClass();

            log.warn("Unable to read a Discord connection: {}", exceptionClass.getSimpleName());
        }

        return botId == null ? tenantId + ":" + connection.getId() : botId;
    }

    private List<DiscordBot> getConnectionDiscordBots(
        String tenantId, Connection connection, ProjectDeploymentWorkflow projectDeploymentWorkflow) {

        List<DiscordBot> discordBots = new ArrayList<>();
        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.ofEnabled(workflow)) {
            if (Objects.equals(workflowTrigger.getType(), DiscordBot.TRIGGER_TYPE) &&
                isConnected(projectDeploymentWorkflow, workflowTrigger.getName(), connection.getId())) {

                discordBots.add(toDiscordBot(tenantId, connection, projectDeploymentWorkflow, workflowTrigger));
            }
        }

        return discordBots;
    }

    private List<DiscordBot> getTenantDiscordBots(String tenantId, Set<String> unreadableTenantIds) {
        Set<DiscordBot> discordBots = new LinkedHashSet<>();

        List<Connection> connections = connectionService.getConnections(
            DiscordBot.COMPONENT_NAME, DiscordBot.COMPONENT_VERSION, PlatformType.AUTOMATION);

        for (Connection connection : connections) {
            List<ProjectDeploymentWorkflow> projectDeploymentWorkflows =
                projectDeploymentWorkflowService.getConnectionProjectDeploymentWorkflows(connection.getId());

            for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
                try {
                    if (projectDeploymentWorkflow.isEnabled() &&
                        botGuard.isDeploymentActive(projectDeploymentWorkflow)) {

                        discordBots.addAll(getConnectionDiscordBots(tenantId, connection, projectDeploymentWorkflow));
                    }
                } catch (RuntimeException exception) {
                    Class<? extends RuntimeException> exceptionClass = exception.getClass();

                    log.warn(
                        "Unable to read the Discord bot of project deployment {} in tenant {}: {}",
                        projectDeploymentWorkflow.getProjectDeploymentId(), tenantId, exceptionClass.getSimpleName());

                    unreadableTenantIds.add(tenantId);
                }
            }
        }

        return List.copyOf(discordBots);
    }

    private List<String> getTenantIds() {
        TenantService tenantService = tenantServiceProvider.getIfAvailable();

        return tenantService == null ? List.of(TenantContext.getCurrentTenantId()) : tenantService.getTenantIds();
    }

    private static boolean isConnected(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, String triggerName, Long connectionId) {

        return projectDeploymentWorkflow.getConnections()
            .stream()
            .anyMatch(connection -> Objects.equals(connection.getWorkflowNodeName(), triggerName) &&
                Objects.equals(connection.getConnectionId(), connectionId));
    }

    private DiscordBot toDiscordBot(
        String tenantId, Connection connection, ProjectDeploymentWorkflow projectDeploymentWorkflow,
        WorkflowTrigger workflowTrigger) {

        Map<String, ?> parameters = workflowTrigger.evaluateParameters(
            projectDeploymentWorkflow.getInputs(), evaluator);
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(
            projectDeploymentWorkflow.getWorkflowId());

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeploymentWorkflow.getProjectDeploymentId(),
            projectWorkflow.getUuidAsString(), workflowTrigger.getName());

        return new DiscordBot(
            tenantId, getBotId(tenantId, connection), workflowExecutionId.toString(), connection.getId(),
            StringUtils.stripToNull(MapUtils.getString(parameters, GUILD_ID)),
            MapUtils.getBoolean(parameters, ALLOW_DIRECT_MESSAGES, true));
    }
}
