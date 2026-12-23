/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.util.AppBindingKeys;
import com.bytechef.ee.automation.app.util.AppProxyMethods;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import java.util.Collection;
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

    private final AppProjectAccess appProjectAccess;
    private final CallableWorkflowChecker callableWorkflowChecker;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    AppNeedNormalizer(
        AppProjectAccess appProjectAccess, CallableWorkflowChecker callableWorkflowChecker,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService) {

        this.appProjectAccess = appProjectAccess;
        this.callableWorkflowChecker = callableWorkflowChecker;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    private static void checkKeys(String kind, Map<String, ?> needs) {
        checkKeys(kind, needs.keySet());
    }

    void checkWorkflow(App app, WorkflowNeed need) {
        String workflowUuid = normalizeWorkflowUuid(need.workflowUuid());
        Project appProject = projectService.getProject(app.getProjectId());

        checkWorkflow(app, appProject, need.projectUuid(), workflowUuid);
    }

    AppNeeds normalize(App app, AppNeeds needs) {
        return normalize(app, needs, WorkflowCheck.ALL);
    }

    AppNeeds normalizeImported(App app, AppNeeds needs) {
        return normalize(app, needs, WorkflowCheck.NONE);
    }

    AppNeeds normalizeKeepingRemovedWorkflows(App app, AppNeeds needs) {
        return normalize(app, needs, WorkflowCheck.KEEP_REMOVED);
    }

    private AppNeeds normalize(App app, AppNeeds needs, WorkflowCheck workflowCheck) {
        AppInstanceByteChefRules.checkNeeds(app, needs);

        checkKeys("Workflow", needs.workflows());
        checkKeys("Data table", needs.tables());
        checkKeys("Connection", needs.connections());
        checkKeys("API collection", needs.apiCollections());

        return new AppNeeds(
            normalizeWorkflows(app, needs.workflows(), workflowCheck),
            AppDataTableBindingRules.normalizeNeeds(needs.tables()),
            normalizeConnections(needs.connections()), normalizeApiCollections(needs.apiCollections()));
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
        Project project;

        try {
            project = projectService.getProject(projectUuid);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newProjectNotFoundException(projectUuid);
        }

        if (!Objects.equals(project.getWorkspaceId(), app.getWorkspaceId()) ||
            !appProjectAccess.isProjectAccessible(project)) {

            throw newProjectNotFoundException(projectUuid);
        }
    }

    private boolean isKeptUnchecked(Project appProject, WorkflowNeed storedNeed, WorkflowCheck workflowCheck) {
        if (!Objects.equals(String.valueOf(storedNeed.projectUuid()), appProject.getUuid())) {
            return true;
        }

        if (workflowCheck != WorkflowCheck.KEEP_REMOVED) {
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
        App app, Map<String, WorkflowNeed> workflowNeeds, WorkflowCheck workflowCheck) {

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

            if (workflowCheck != WorkflowCheck.NONE &&
                !(stored && isKeptUnchecked(appProject, normalizedNeed, workflowCheck))) {

                checkWorkflow(app, appProject, need.projectUuid(), workflowUuid);
            }

            if (inputSchema != null && app.getKind() == AppKind.BYTECHEF) {
                checkInputSchemaClosed(inputSchema);
            }

            normalizedNeeds.put(entry.getKey(), normalizedNeed);
        }

        return normalizedNeeds;
    }

    private static String normalizeWorkflowUuid(String workflowUuid) {
        try {
            UUID uuid = UUID.fromString(workflowUuid);

            String normalizedWorkflowUuid = uuid.toString();

            if (normalizedWorkflowUuid.equalsIgnoreCase(workflowUuid)) {
                return normalizedWorkflowUuid;
            }
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newNotCallableException(workflowUuid, "it is not a uuid");
        }

        throw newNotCallableException(workflowUuid, "it is not a uuid");
    }

    private enum WorkflowCheck {
        ALL, KEEP_REMOVED, NONE
    }
}
