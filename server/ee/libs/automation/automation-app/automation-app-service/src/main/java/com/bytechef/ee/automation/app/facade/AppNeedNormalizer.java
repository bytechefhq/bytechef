/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.util.AppBindingKeys;
import com.bytechef.ee.automation.app.util.AppProxyMethods;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppNeedNormalizer {

    private static final int MAX_LABEL_LENGTH = 255;
    private static final String NO_SUCH_AGENT = "there is no such agent in the project";

    private final AppProjectAccess appProjectAccess;
    private final CallableWorkflowChecker callableWorkflowChecker;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;

    AppNeedNormalizer(
        AppProjectAccess appProjectAccess, CallableWorkflowChecker callableWorkflowChecker,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        this.appProjectAccess = appProjectAccess;
        this.callableWorkflowChecker = callableWorkflowChecker;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
    }

    private static void checkKeys(String kind, Map<String, ?> needs) {
        checkKeys(kind, needs.keySet());
    }

    AgentNeed checkAgent(App app, String key, AgentNeed need) {
        UUID projectUuid = need.projectUuid();
        String workflowUuid = normalizeAgentUuid(key, need);

        Project project = getProject(app, projectUuid);

        if (!appProjectAccess.isProjectAccessible(project)) {
            throw newProjectNotFoundException(projectUuid);
        }

        if (!appProjectAccess.isAgentVisible(project)) {
            throw newAgentNotBindableException(
                key, need, "you do not have the right to see the agents of its project (AGENT_VIEW)");
        }

        return fetchAgentProjectWorkflow(app, project, workflowUuid)
            .map(projectWorkflow -> withCurrentLabel(new AgentNeed(projectUuid, workflowUuid, null), projectWorkflow))
            .orElseThrow(() -> newAgentNotBindableException(key, need, NO_SUCH_AGENT));
    }

    void checkWorkflow(App app, WorkflowNeed need) {
        String workflowUuid = normalizeWorkflowUuid(need.workflowUuid());
        Project appProject = projectService.getProject(app.getProjectId());

        checkWorkflow(app, appProject, need.projectUuid(), workflowUuid);
    }

    AppNeeds normalize(App app, AppNeeds needs) {
        return normalize(app, needs, RemovalCheck.ALL);
    }

    AppNeeds normalizeImported(App app, AppNeeds needs) {
        return normalize(app, needs, RemovalCheck.NONE);
    }

    AppNeeds normalizeKeepingRemoved(App app, AppNeeds needs) {
        return normalize(app, needs, RemovalCheck.KEEP_REMOVED);
    }

    private AppNeeds normalize(App app, AppNeeds needs, RemovalCheck removalCheck) {
        AppInstanceByteChefRules.checkNeeds(app, needs);

        checkKeys("Workflow", needs.workflows());
        checkKeys("Data table", needs.tables());
        checkKeys("Connection", needs.connections());
        checkKeys("API collection", needs.apiCollections());
        checkKeys("Agent", needs.agents());

        return new AppNeeds(
            normalizeWorkflows(app, needs.workflows(), removalCheck),
            AppDataTableBindingRules.normalizeNeeds(needs.tables()),
            normalizeConnections(needs.connections()), normalizeApiCollections(needs.apiCollections()),
            normalizeAgents(app, needs.agents(), removalCheck));
    }

    private static void checkInputSchemaClosed(Map<String, ?> inputSchema) {
        AppWorkflowSchemas.checkClosedObjectSchema(new HashMap<>(inputSchema));
    }

    static void checkKeys(String kind, Collection<String> needKeys) {
        Map<String, String> keys = new HashMap<>();

        for (String key : needKeys) {
            if (!AppBindingKeys.isValidKey(key)) {
                throw new ConfigurationException(
                    "%s key must match %s".formatted(kind, AppBindingKeys.keyPattern()),
                    AppErrorType.APP_BINDING_KEY_INVALID);
            }

            String flatKey = AppBindingKeys.toFlatKey(key);

            String collidingKey = keys.put(flatKey, key);

            if (collidingKey != null) {
                throw new ConfigurationException(
                    "%s keys '%s' and '%s' collide: both normalize to '%s'".formatted(
                        kind, collidingKey, key, flatKey),
                    AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
            }
        }
    }

    private void checkProjectWorkflow(App app, Project project, String workflowUuid) {
        String workflowId = projectWorkflowService.fetchProjectWorkflow(
            project.getId(), project.getLastProjectVersion(), workflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .orElseThrow(() -> newNotCallableException(workflowUuid, "it is not in the draft of the app's project"));

        CallableWorkflowCheck callableWorkflowCheck = callableWorkflowChecker.check(workflowId);

        if (!callableWorkflowCheck.callable()) {
            throw newNotCallableException(workflowUuid, String.join(", ", callableWorkflowCheck.problems()));
        }

        if (app.getKind() == AppKind.BYTECHEF) {
            AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(callableWorkflowCheck.inputSchema()));
        }
    }

    private void checkWorkflow(App app, Project appProject, UUID projectUuid, String workflowUuid) {
        if (Objects.equals(String.valueOf(projectUuid), appProject.getUuid())) {
            checkProjectWorkflow(app, appProject, workflowUuid);
        } else {
            checkProjectAccessible(app, projectUuid);
        }
    }

    private void checkProjectAccessible(App app, UUID projectUuid) {
        Project project = getProject(app, projectUuid);

        if (!appProjectAccess.isProjectAccessible(project)) {
            throw newProjectNotFoundException(projectUuid);
        }
    }

    private void checkStoredAgent(Project appProject, String key, AgentNeed storedNeed) {
        if (!Objects.equals(String.valueOf(storedNeed.projectUuid()), appProject.getUuid())) {
            return;
        }

        if (fetchDraftAgent(appProject, storedNeed.workflowUuid()).isEmpty()) {
            throw newAgentNotBindableException(key, storedNeed, NO_SUCH_AGENT);
        }
    }

    private Optional<ProjectWorkflow> fetchAgentProjectWorkflow(App app, Project project, String workflowUuid) {
        if (Objects.equals(project.getId(), app.getProjectId())) {
            return fetchDraftAgent(project, workflowUuid);
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(
            project.getId(), workflowUuid);

        return projectWorkflows.stream()
            .filter(AppNeedNormalizer::isAgent)
            .max(Comparator.comparingInt(ProjectWorkflow::getProjectVersion));
    }

    private Optional<ProjectWorkflow> fetchDraftAgent(Project project, String workflowUuid) {
        return projectWorkflowService
            .fetchProjectWorkflow(project.getId(), project.getLastProjectVersion(), workflowUuid)
            .filter(AppNeedNormalizer::isAgent);
    }

    private Project getProject(App app, UUID projectUuid) {
        Project project;

        try {
            project = projectService.getProject(projectUuid);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newProjectNotFoundException(projectUuid);
        }

        if (!Objects.equals(project.getWorkspaceId(), app.getWorkspaceId())) {
            throw newProjectNotFoundException(projectUuid);
        }

        return project;
    }

    private static boolean isAgent(ProjectWorkflow projectWorkflow) {
        return projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT;
    }

    private boolean isKeptUnchecked(Project appProject, WorkflowNeed storedNeed, RemovalCheck removalCheck) {
        if (!Objects.equals(String.valueOf(storedNeed.projectUuid()), appProject.getUuid())) {
            return true;
        }

        if (removalCheck != RemovalCheck.KEEP_REMOVED) {
            return false;
        }

        Optional<ProjectWorkflow> projectWorkflow = projectWorkflowService.fetchProjectWorkflow(
            appProject.getId(), appProject.getLastProjectVersion(), storedNeed.workflowUuid());

        return projectWorkflow.isEmpty();
    }

    private static boolean isStored(WorkflowNeed need, @Nullable WorkflowNeed storedNeed) {
        WorkflowNeed needAsStored = JsonUtils.read(JsonUtils.write(need), WorkflowNeed.class);

        return needAsStored.equals(storedNeed);
    }

    static ConfigurationException newAgentNotBindableException(String key, AgentNeed need, String reason) {
        return new ConfigurationException(
            "Agent %s cannot be used by an app: %s".formatted(toAgentName(key, need), reason),
            AppErrorType.APP_AGENT_NOT_BINDABLE);
    }

    private static ConfigurationException newInvalidException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_NEEDS_INVALID);
    }

    private static ConfigurationException newNotCallableException(String workflowUuid, String reason) {
        return new ConfigurationException(
            "Workflow %s cannot be called by an app: %s".formatted(workflowUuid, reason),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
    }

    private static ConfigurationException newProjectNotFoundException(UUID projectUuid) {
        return new ConfigurationException(
            "Project %s not found".formatted(projectUuid), AppErrorType.APP_PROJECT_NOT_FOUND);
    }

    private Map<String, AgentNeed> normalizeAgents(
        App app, Map<String, AgentNeed> agentNeeds, RemovalCheck removalCheck) {

        if (agentNeeds.isEmpty()) {
            return Map.of();
        }

        AppNeeds storedNeeds = app.getNeeds();

        Map<String, AgentNeed> storedAgentNeeds = storedNeeds.agents();
        Map<String, AgentNeed> normalizedNeeds = new LinkedHashMap<>();
        Project appProject = projectService.getProject(app.getProjectId());

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            AgentNeed need = entry.getValue();
            AgentNeed storedNeed = storedAgentNeeds.get(entry.getKey());

            AgentNeed normalizedNeed = new AgentNeed(
                need.projectUuid(), normalizeAgentUuid(entry.getKey(), need),
                StringUtils.left(need.label(), MAX_LABEL_LENGTH));

            if (removalCheck == RemovalCheck.NONE) {
                normalizedNeed = withLabelOfAnotherProject(app, normalizedNeed);
            } else {
                if (storedNeed == null || !AppNeedRules.isWithin(normalizedNeed, storedNeed)) {
                    normalizedNeed = checkAgent(app, entry.getKey(), normalizedNeed);
                } else {
                    if (removalCheck == RemovalCheck.ALL) {
                        checkStoredAgent(appProject, entry.getKey(), storedNeed);
                    }

                    normalizedNeed = storedNeed;
                }
            }

            normalizedNeeds.put(entry.getKey(), normalizedNeed);
        }

        return normalizedNeeds;
    }

    private static Map<String, ApiCollectionNeed> normalizeApiCollections(
        Map<String, ApiCollectionNeed> apiCollectionNeeds) {

        Map<String, ApiCollectionNeed> normalizedNeeds = new LinkedHashMap<>();

        for (Map.Entry<String, ApiCollectionNeed> entry : apiCollectionNeeds.entrySet()) {
            ApiCollectionNeed need = entry.getValue();

            if (StringUtils.isBlank(need.name())) {
                throw newInvalidException("API collection '%s' needs a name".formatted(entry.getKey()));
            }

            normalizedNeeds.put(
                entry.getKey(),
                new ApiCollectionNeed(need.name(), normalizeNames(entry.getKey(), "endpoint", need.endpoints())));
        }

        return normalizedNeeds;
    }

    private static Map<String, ConnectionNeed> normalizeConnections(Map<String, ConnectionNeed> connectionNeeds) {
        Map<String, ConnectionNeed> normalizedNeeds = new LinkedHashMap<>();

        for (Map.Entry<String, ConnectionNeed> entry : connectionNeeds.entrySet()) {
            ConnectionNeed need = entry.getValue();

            if (StringUtils.isBlank(need.componentName())) {
                throw newInvalidException("Connection '%s' needs a component".formatted(entry.getKey()));
            }

            normalizedNeeds.put(
                entry.getKey(),
                new ConnectionNeed(
                    need.componentName(), need.connectionVersion(),
                    normalizeNames(entry.getKey(), "action", need.actionNames()),
                    normalizeNames(entry.getKey(), "tool", need.toolNames()), need.proxyEnabled(),
                    normalizeProxyMethods(need)));
        }

        return normalizedNeeds;
    }

    private static List<String> normalizeNames(String key, String role, List<String> names) {
        for (String name : names) {
            if (StringUtils.isBlank(name)) {
                throw newInvalidException("'%s' has an empty %s".formatted(key, role));
            }
        }

        return names.stream()
            .distinct()
            .toList();
    }

    private static List<String> normalizeProxyMethods(ConnectionNeed need) {
        try {
            return AppProxyMethods.normalize(need.proxyEnabled(), need.proxyAllowedMethods());
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newInvalidException(String.valueOf(illegalArgumentException.getMessage()));
        }
    }

    private Map<String, WorkflowNeed> normalizeWorkflows(
        App app, Map<String, WorkflowNeed> workflowNeeds, RemovalCheck removalCheck) {

        if (workflowNeeds.isEmpty()) {
            return Map.of();
        }

        AppNeeds storedNeeds = app.getNeeds();
        Map<String, WorkflowNeed> storedWorkflowNeeds = storedNeeds.workflows();

        Project appProject = projectService.getProject(app.getProjectId());

        Map<String, WorkflowNeed> normalizedNeeds = new LinkedHashMap<>();

        for (Map.Entry<String, WorkflowNeed> entry : workflowNeeds.entrySet()) {
            WorkflowNeed need = entry.getValue();

            String workflowUuid = normalizeWorkflowUuid(need.workflowUuid());
            Map<String, ?> inputSchema = need.inputSchema();

            WorkflowNeed normalizedNeed = new WorkflowNeed(
                need.projectUuid(), workflowUuid, inputSchema, need.outputSchema());

            boolean stored = isStored(normalizedNeed, storedWorkflowNeeds.get(entry.getKey()));

            if (removalCheck != RemovalCheck.NONE &&
                !(stored && isKeptUnchecked(appProject, normalizedNeed, removalCheck))) {

                checkWorkflow(app, appProject, need.projectUuid(), workflowUuid);
            }

            if (inputSchema != null && app.getKind() == AppKind.BYTECHEF) {
                checkInputSchemaClosed(inputSchema);
            }

            normalizedNeeds.put(entry.getKey(), normalizedNeed);
        }

        return normalizedNeeds;
    }

    private static String normalizeAgentUuid(String key, AgentNeed need) {
        return parseUuid(need.workflowUuid())
            .orElseThrow(() -> newAgentNotBindableException(key, need, NO_SUCH_AGENT));
    }

    private static String normalizeWorkflowUuid(String workflowUuid) {
        return parseUuid(workflowUuid)
            .orElseThrow(() -> newNotCallableException(workflowUuid, "it is not a uuid"));
    }

    private static Optional<String> parseUuid(@Nullable String workflowUuid) {
        if (workflowUuid == null) {
            return Optional.empty();
        }

        try {
            UUID uuid = UUID.fromString(workflowUuid);

            String normalizedUuid = uuid.toString();

            return normalizedUuid.equalsIgnoreCase(workflowUuid) ? Optional.of(normalizedUuid) : Optional.empty();
        } catch (IllegalArgumentException illegalArgumentException) {
            return Optional.empty();
        }
    }

    static String toAgentName(String key, AgentNeed need) {
        return need.label() == null ? "'%s'".formatted(key) : "'%s' (%s)".formatted(key, need.label());
    }

    private AgentNeed withCurrentLabel(AgentNeed need, ProjectWorkflow projectWorkflow) {
        String label = workflowService.fetchWorkflow(projectWorkflow.getWorkflowId())
            .map(Workflow::getLabel)
            .orElse(null);

        return new AgentNeed(need.projectUuid(), need.workflowUuid(), StringUtils.left(label, MAX_LABEL_LENGTH));
    }

    private AgentNeed withLabelOfAnotherProject(App app, AgentNeed need) {
        Project project;

        try {
            project = getProject(app, need.projectUuid());
        } catch (ConfigurationException configurationException) {
            return need;
        }

        if (Objects.equals(project.getId(), app.getProjectId()) || !appProjectAccess.isAgentVisible(project)) {
            return need;
        }

        return fetchAgentProjectWorkflow(app, project, need.workflowUuid())
            .map(projectWorkflow -> withCurrentLabel(need, projectWorkflow))
            .orElse(need);
    }

    private enum RemovalCheck {
        ALL, KEEP_REMOVED, NONE
    }
}
