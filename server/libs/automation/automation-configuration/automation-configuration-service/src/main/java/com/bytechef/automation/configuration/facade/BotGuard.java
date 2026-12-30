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
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBotToken;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Component
public class BotGuard {

    private static final String AGENT_VIEW = "AGENT_VIEW";
    private static final List<BotType> BOT_TYPES = List.of(
        new BotType(
            "microsoftTeamsBot", 1, "microsoftTeamsBot/v1/newMessage", "Microsoft Teams bot",
            ProjectDeploymentErrorType.TEAMS_BOT_IN_USE, BotGuard::getMicrosoftTeamsAppId),
        new BotType(
            DiscordBot.COMPONENT_NAME, DiscordBot.COMPONENT_VERSION, DiscordBot.TRIGGER_TYPE, "Discord bot",
            ProjectDeploymentErrorType.DISCORD_BOT_IN_USE, BotGuard::getDiscordBotId));
    private static final String CLIENT_ID = "clientId";
    private static final Logger log = LoggerFactory.getLogger(BotGuard.class);
    private static final Set<ProjectDeploymentOwner> OWNERS_WITHOUT_TRIGGERS = EnumSet.of(
        ProjectDeploymentOwner.A2A_SERVER, ProjectDeploymentOwner.API_COLLECTION, ProjectDeploymentOwner.MCP_SERVER);
    private static final String WORKFLOW_VIEW = "WORKFLOW_VIEW";

    private final ConnectionService connectionService;
    private final TransactionTemplate nestedTransactionTemplate;
    private final ObjectProvider<PermissionService> permissionServiceProvider;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public BotGuard(
        ConnectionService connectionService, ObjectProvider<PermissionService> permissionServiceProvider,
        PlatformTransactionManager platformTransactionManager, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        ProjectOwnershipService projectOwnershipService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.connectionService = connectionService;
        this.nestedTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.permissionServiceProvider = permissionServiceProvider;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;

        this.nestedTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
    }

    void checkBotNotInUse(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        for (BotType botType : BOT_TYPES) {
            checkBotNotInUse(projectDeploymentWorkflow, botType);
        }
    }

    private void checkBotNotInUse(ProjectDeploymentWorkflow projectDeploymentWorkflow, BotType botType) {
        Set<Long> connectionIds = getBotConnectionIds(projectDeploymentWorkflow, botType);
        long projectDeploymentId = projectDeploymentWorkflow.getProjectDeploymentId();

        if (connectionIds.isEmpty() || !projectDeploymentService.isProjectDeploymentEnabled(projectDeploymentId)) {
            return;
        }

        checkBotsNotInUse(
            projectDeploymentId, Map.of(projectDeploymentWorkflow.getWorkflowId(), connectionIds),
            projectDeploymentWorkflowService.getProjectDeploymentWorkflows(projectDeploymentId), botType);
    }

    void checkBotsNotInUse(long projectDeploymentId, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {
        for (BotType botType : BOT_TYPES) {
            checkBotsNotInUse(projectDeploymentId, projectDeploymentWorkflows, botType);
        }
    }

    private void checkBotsNotInUse(
        long projectDeploymentId, List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, BotType botType) {

        Map<String, Set<Long>> botConnectionIds = new HashMap<>();

        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflows) {
            Set<Long> connectionIds = getBotConnectionIds(projectDeploymentWorkflow, botType);

            if (!connectionIds.isEmpty()) {
                botConnectionIds.put(projectDeploymentWorkflow.getWorkflowId(), connectionIds);
            }
        }

        if (!botConnectionIds.isEmpty()) {
            checkBotsNotInUse(projectDeploymentId, botConnectionIds, projectDeploymentWorkflows, botType);
        }
    }

    private void checkBotsNotInUse(
        long projectDeploymentId, Map<String, Set<Long>> botConnectionIds,
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows, BotType botType) {

        if (isOwnerWithoutTriggers(projectDeploymentId)) {
            return;
        }

        Map<Long, String> botIds = getBotIds(botType);

        for (Map.Entry<String, Set<Long>> entry : botConnectionIds.entrySet()) {
            String workflowId = entry.getKey();
            Set<Long> connectionIds = getSameBotConnectionIds(entry.getValue(), botIds);

            Optional<String> siblingWorkflowIdOptional = projectDeploymentWorkflows.stream()
                .filter(projectDeploymentWorkflow -> !Objects.equals(
                    projectDeploymentWorkflow.getWorkflowId(), workflowId))
                .filter(projectDeploymentWorkflow -> isServedBy(projectDeploymentWorkflow, connectionIds, botType))
                .map(ProjectDeploymentWorkflow::getWorkflowId)
                .findFirst();

            siblingWorkflowIdOptional
                .or(() -> fetchOtherDeploymentWorkflowId(projectDeploymentId, connectionIds, botType))
                .ifPresent(usedByWorkflowId -> {
                    throw new ConfigurationException(
                        getMessage(workflowId, usedByWorkflowId, botType), botType.errorType());
                });
        }
    }

    private Optional<String> fetchOtherDeploymentWorkflowId(
        long projectDeploymentId, Set<Long> connectionIds, BotType botType) {

        return connectionIds.stream()
            .sorted()
            .flatMap(connectionId -> projectDeploymentWorkflowService
                .getConnectionProjectDeploymentWorkflows(connectionId)
                .stream())
            .filter(projectDeploymentWorkflow -> !Objects.equals(
                projectDeploymentWorkflow.getProjectDeploymentId(), projectDeploymentId))
            .filter(projectDeploymentWorkflow -> isServedBy(projectDeploymentWorkflow, connectionIds, botType))
            .filter(this::isDeploymentActive)
            .map(ProjectDeploymentWorkflow::getWorkflowId)
            .findFirst();
    }

    private static @Nullable String getBotId(Connection connection, BotType botType) {
        Function<Connection, @Nullable String> botIdFunction = botType.botIdFunction();

        try {
            return botIdFunction.apply(connection);
        } catch (RuntimeException exception) {
            logUnreadable(exception, botType);

            return null;
        }
    }

    private Map<Long, String> getBotIds(BotType botType) {
        Map<Long, String> botIds = new HashMap<>();

        for (PlatformType platformType : PlatformType.values()) {
            for (Connection connection : getConnections(platformType, botType)) {
                String botId = getBotId(connection, botType);

                if (botId != null) {
                    botIds.put(connection.getId(), botId);
                }
            }
        }

        return botIds;
    }

    private Set<Long> getBotConnectionIds(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, BotType botType) {

        List<ProjectDeploymentWorkflowConnection> connections = projectDeploymentWorkflow.getConnections();

        if (!projectDeploymentWorkflow.isEnabled() || connections.isEmpty()) {
            return Set.of();
        }

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        Set<String> triggerNames = WorkflowTrigger.ofEnabled(workflow)
            .stream()
            .filter(workflowTrigger -> Objects.equals(workflowTrigger.getType(), botType.triggerType()))
            .map(WorkflowTrigger::getName)
            .collect(Collectors.toSet());

        return connections.stream()
            .filter(connection -> triggerNames.contains(connection.getWorkflowNodeName()))
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    }

    private List<Connection> getConnections(PlatformType platformType, BotType botType) {
        try {
            List<Connection> connections = nestedTransactionTemplate.execute(
                transactionStatus -> connectionService.getConnections(
                    botType.componentName(), botType.componentVersion(), platformType));

            return connections == null ? List.of() : connections;
        } catch (RuntimeException exception) {
            logUnreadable(exception, botType);

            return List.of();
        }
    }

    private static @Nullable String getDiscordBotId(Connection connection) {
        Map<String, ?> parameters = connection.getParameters();

        return DiscordBotToken.getBotId(parameters.get(DiscordBot.TOKEN));
    }

    private static @Nullable String getMicrosoftTeamsAppId(Connection connection) {
        Map<String, ?> parameters = connection.getParameters();

        Object clientId = parameters.get(CLIENT_ID);

        return clientId == null
            ? null : StringUtils.stripToNull(StringUtils.lowerCase(clientId.toString(), Locale.ROOT));
    }

    private String getMessage(String workflowId, String usedByWorkflowId, BotType botType) {
        boolean agent = isAgent(projectWorkflowService.getWorkflowProjectWorkflow(workflowId));
        ProjectWorkflow usedByProjectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(usedByWorkflowId);

        boolean usedByAgent = isAgent(usedByProjectWorkflow);

        if (!isVisible(usedByProjectWorkflow.getProjectId(), usedByAgent)) {
            return ("The %s of this connection already serves another agent or workflow. One bot serves one workflow " +
                "or agent: register another bot for this one.").formatted(botType.title());
        }

        Workflow usedByWorkflow = workflowService.getWorkflow(usedByWorkflowId);

        String name = StringUtils.defaultIfBlank(usedByWorkflow.getLabel(), usedByWorkflowId);

        if (agent && usedByAgent) {
            return ("The %s of this connection already serves agent '%s'. One bot serves one agent: register another " +
                "bot for this agent.").formatted(botType.title(), name);
        }

        return ("The %s of this connection already serves %s '%s'. One bot serves one workflow or agent: register " +
            "another bot for this one.").formatted(botType.title(), usedByAgent ? "agent" : "workflow", name);
    }

    private static Set<Long> getSameBotConnectionIds(Set<Long> connectionIds, Map<Long, String> botIds) {
        Set<String> ownBotIds = connectionIds.stream()
            .map(botIds::get)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        Set<Long> sameBotConnectionIds = new HashSet<>(connectionIds);

        for (Map.Entry<Long, String> entry : botIds.entrySet()) {
            if (ownBotIds.contains(entry.getValue())) {
                sameBotConnectionIds.add(entry.getKey());
            }
        }

        return sameBotConnectionIds;
    }

    private static boolean isAgent(ProjectWorkflow projectWorkflow) {
        return projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT;
    }

    boolean isDeploymentActive(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
        long projectDeploymentId = projectDeploymentWorkflow.getProjectDeploymentId();

        return projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .filter(ProjectDeployment::isEnabled)
            .isPresent() && !isOwnerWithoutTriggers(projectDeploymentId);
    }

    private boolean isOwnerWithoutTriggers(long projectDeploymentId) {
        Map<Long, ProjectDeploymentOwnerReference> ownerReferences =
            projectOwnershipService.getProjectDeploymentOwnerReferences(List.of(projectDeploymentId));

        ProjectDeploymentOwnerReference ownerReference = ownerReferences.get(projectDeploymentId);

        return ownerReference != null && OWNERS_WITHOUT_TRIGGERS.contains(ownerReference.projectDeploymentOwner());
    }

    private boolean isServedBy(
        ProjectDeploymentWorkflow projectDeploymentWorkflow, Set<Long> connectionIds, BotType botType) {

        return getBotConnectionIds(projectDeploymentWorkflow, botType).stream()
            .anyMatch(connectionIds::contains);
    }

    private boolean isVisible(long projectId, boolean agent) {
        if (AutomationAuthorizationContext.isSkipChecks()) {
            return false;
        }

        Set<Long> ownedProjectIds = projectOwnershipService.getOwnedProjectIds(
            List.of(projectId), EnumSet.allOf(ProjectOwner.class));

        if (!ownedProjectIds.isEmpty()) {
            return false;
        }

        PermissionService permissionService = permissionServiceProvider.getIfAvailable();

        return permissionService != null &&
            permissionService.hasWorkspaceScopeForProject(projectId, agent ? AGENT_VIEW : WORKFLOW_VIEW);
    }

    private static void logUnreadable(RuntimeException exception, BotType botType) {
        Class<? extends RuntimeException> exceptionClass = exception.getClass();

        log.warn("Unable to read a connection of a {}: {}", botType.title(), exceptionClass.getSimpleName());
    }

    private record BotType(
        String componentName, int componentVersion, String triggerType, String title,
        ProjectDeploymentErrorType errorType, Function<Connection, @Nullable String> botIdFunction) {
    }
}
