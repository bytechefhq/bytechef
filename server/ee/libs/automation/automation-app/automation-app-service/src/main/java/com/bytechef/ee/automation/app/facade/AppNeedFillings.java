/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeedRules.MissingNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppNeedFillings {

    static final String AGENT = AppNeedRules.AGENT;
    static final String API_COLLECTION = AppNeedRules.API_COLLECTION;
    static final String CONNECTION = AppNeedRules.CONNECTION;
    static final String TABLE = AppNeedRules.TABLE;
    static final String WORKFLOW = AppNeedRules.WORKFLOW;

    private final AppAgentResolver appAgentResolver;
    private final AppAgentService appAgentService;
    private final AppApiCollectionResolver appApiCollectionResolver;
    private final AppApiCollectionService appApiCollectionService;
    private final AppBindableApiCollections appBindableApiCollections;
    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppConnectionService appConnectionService;
    private final AppDataTableService appDataTableService;
    private final AppLinkedTables appLinkedTables;
    private final AppProjectAccess appProjectAccess;
    private final AppWorkflowService appWorkflowService;
    private final ConnectionService connectionService;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final PermissionService permissionService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    AppNeedFillings(
        AppAgentResolver appAgentResolver, AppAgentService appAgentService,
        AppApiCollectionResolver appApiCollectionResolver, AppApiCollectionService appApiCollectionService,
        AppBindableApiCollections appBindableApiCollections,
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppConnectionService appConnectionService,
        AppDataTableService appDataTableService, AppLinkedTables appLinkedTables, AppProjectAccess appProjectAccess,
        AppWorkflowService appWorkflowService, ConnectionService connectionService,
        ObjectProvider<DataTableService> dataTableServiceProvider, PermissionService permissionService,
        ProjectDeploymentService projectDeploymentService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.appAgentResolver = appAgentResolver;
        this.appAgentService = appAgentService;
        this.appApiCollectionResolver = appApiCollectionResolver;
        this.appApiCollectionService = appApiCollectionService;
        this.appBindableApiCollections = appBindableApiCollections;
        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appConnectionService = appConnectionService;
        this.appDataTableService = appDataTableService;
        this.appLinkedTables = appLinkedTables;
        this.appProjectAccess = appProjectAccess;
        this.appWorkflowService = appWorkflowService;
        this.connectionService = connectionService;
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.permissionService = permissionService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    void checkConfirmed(App app, AppInstance appInstance, AppNeeds needs) {
        List<String> missingNeeds = getMissingNeeds(appInstance, needs);

        if (!missingNeeds.isEmpty()) {
            throw newNotConfirmedException(app, missingNeeds);
        }

        confirmFittingNeeds(appInstance, needs);
    }

    void checkTableConflicts(AppInstance appInstance, AppNeeds needs) {
        checkTableConflicts(needs, getConfirmedNeeds(appInstance.getId()));
    }

    void confirmFittingNeeds(AppInstance appInstance, AppNeeds needs) {
        long appInstanceId = appInstance.getId();
        UUID appProjectUuid = UUID.fromString(appInstance.getProjectUuid());
        ConfirmedNeeds confirmedNeeds = getConfirmedNeeds(appInstanceId);

        confirmFitting(
            needs.apiCollections(), confirmedNeeds.apiCollections(), AppNeedRules::match, AppNeedRules::hash,
            (key, need, confirmed) -> appApiCollectionService.confirm(
                appInstanceId, key, need, Objects.requireNonNull(confirmed.fillingId())));
        confirmFitting(
            needs.connections(), confirmedNeeds.connections(), AppNeedRules::match, AppNeedRules::hash,
            (key, need, confirmed) -> appConnectionService.confirm(
                appInstanceId, key, need, Objects.requireNonNull(confirmed.fillingId())));
        confirmFitting(
            needs.tables(), confirmedNeeds.tables(), AppNeedRules::match, AppNeedRules::hash,
            (key, need, confirmed) -> appDataTableService.confirm(
                appInstanceId, key, need, Objects.requireNonNull(confirmed.fillingId()),
                AppNeedRules.getLinkedDataTableIds(need, confirmed)));
        confirmFitting(
            needs.workflows(), confirmedNeeds.workflows(),
            (need, rows) -> AppNeedRules.match(need, rows, appProjectUuid), AppNeedRules::hash,
            (key, need, confirmed) -> appWorkflowService.confirm(appInstanceId, key, need, confirmed.fillingId()));
        confirmFitting(
            needs.agents(), confirmedNeeds.agents(),
            (need, rows) -> AppNeedRules.match(need, rows, appProjectUuid), AppNeedRules::hash,
            (key, need, confirmed) -> appAgentService.confirm(appInstanceId, key, need, confirmed.fillingId()));
    }

    void copy(long sourceAppInstanceId, long targetAppInstanceId) {
        for (AppApiCollection row : appApiCollectionService.getConfirmedRows(sourceAppInstanceId)) {
            appApiCollectionService.confirm(
                targetAppInstanceId, row.getKey(), readNeed(row.getNeed(), ApiCollectionNeed.class),
                row.getApiCollectionId());
        }

        for (AppConnection row : appConnectionService.getConfirmedRows(sourceAppInstanceId)) {
            appConnectionService.confirm(
                targetAppInstanceId, row.getBindingKey(), readNeed(row.getNeed(), ConnectionNeed.class),
                row.getConnectionId());
        }

        for (AppDataTable row : appDataTableService.getConfirmedRows(sourceAppInstanceId)) {
            appDataTableService.confirm(
                targetAppInstanceId, row.getKey(), readNeed(row.getNeed(), TableNeed.class), row.getDataTableId(),
                row.getLinkedDataTableIds());
        }

        for (AppWorkflow row : appWorkflowService.getConfirmedRows(sourceAppInstanceId)) {
            appWorkflowService.confirm(
                targetAppInstanceId, row.getWorkflowKey(), readNeed(row.getNeed(), WorkflowNeed.class),
                row.getProjectDeploymentId());
        }

        for (AppAgent row : appAgentService.getConfirmedRows(sourceAppInstanceId)) {
            appAgentService.confirm(
                targetAppInstanceId, row.getAgentKey(), readNeed(row.getNeed(), AgentNeed.class),
                row.getProjectDeploymentId());
        }
    }

    void fill(
        App app, AppInstance appInstance, AppNeeds needs, AppNeedChoices choices,
        @Nullable Integer projectVersion) {

        checkChoiceKeys(needs, choices);

        UUID appProjectUuid = UUID.fromString(appInstance.getProjectUuid());
        ConfirmedNeeds confirmedNeeds = getConfirmedNeeds(appInstance.getId());
        long appInstanceId = appInstance.getId();

        List<String> missingNeeds = new ArrayList<>();

        for (Map.Entry<String, TableNeed> entry : needs.tables()
            .entrySet()) {

            String key = entry.getKey();
            TableNeed need = entry.getValue();
            Long dataTableId = choices.tableIds()
                .get(key);

            Optional<Confirmed<TableNeed>> confirmedNeed = AppNeedRules.match(
                need, getRows(confirmedNeeds.tables(), key));

            if (dataTableId != null) {
                Map<String, Long> linkedDataTableIds = checkTable(
                    appInstance, need, dataTableId, confirmedNeed.orElse(null), true);

                appDataTableService.confirm(appInstanceId, key, need, dataTableId, linkedDataTableIds);
            } else if (confirmedNeed.isEmpty() || hasMovedLink(appInstance, need, confirmedNeed.get())) {
                missingNeeds.add(TABLE + " " + key);
            }
        }

        for (Map.Entry<String, ConnectionNeed> entry : needs.connections()
            .entrySet()) {

            String key = entry.getKey();
            ConnectionNeed need = entry.getValue();
            Long connectionId = choices.connectionIds()
                .get(key);

            if (connectionId != null) {
                checkConnection(appInstance, need, connectionId);

                appConnectionService.confirm(appInstanceId, key, need, connectionId);
            } else if (AppNeedRules.match(need, getRows(confirmedNeeds.connections(), key))
                .isEmpty()) {

                missingNeeds.add(CONNECTION + " " + key);
            }
        }

        for (Map.Entry<String, ApiCollectionNeed> entry : needs.apiCollections()
            .entrySet()) {

            String key = entry.getKey();
            ApiCollectionNeed need = entry.getValue();
            Long apiCollectionId = choices.apiCollectionIds()
                .get(key);

            if (apiCollectionId != null) {
                checkApiCollection(appInstance, apiCollectionId);

                appApiCollectionService.confirm(appInstanceId, key, need, apiCollectionId);
            } else if (AppNeedRules.match(need, getRows(confirmedNeeds.apiCollections(), key))
                .isEmpty()) {

                missingNeeds.add("API collection " + key);
            }
        }

        for (Map.Entry<String, WorkflowNeed> entry : needs.workflows()
            .entrySet()) {

            String key = entry.getKey();
            WorkflowNeed need = entry.getValue();
            Long projectDeploymentId = choices.projectDeploymentIds()
                .get(key);
            boolean sameProject = Objects.equals(need.projectUuid(), appProjectUuid);

            if (sameProject) {
                if (projectDeploymentId != null) {
                    throw new ConfigurationException(
                        "Workflow '%s' belongs to the app's own project and takes no deployment".formatted(key),
                        AppErrorType.APP_NEEDS_INVALID);
                }

                if (AppNeedRules.match(need, getRows(confirmedNeeds.workflows(), key), appProjectUuid)
                    .isEmpty()) {

                    appWorkflowService.confirm(appInstanceId, key, need, null);
                }
            } else if (projectDeploymentId != null) {
                checkWorkflow(app, appInstance, need, projectDeploymentId);

                appWorkflowService.confirm(appInstanceId, key, need, projectDeploymentId);
            } else if (AppNeedRules.match(need, getRows(confirmedNeeds.workflows(), key), appProjectUuid)
                .isEmpty()) {

                missingNeeds.add(WORKFLOW + " " + key);
            }
        }

        for (Map.Entry<String, AgentNeed> entry : needs.agents()
            .entrySet()) {

            String key = entry.getKey();
            AgentNeed need = entry.getValue();
            Long projectDeploymentId = choices.agentProjectDeploymentIds()
                .get(key);
            boolean sameProject = Objects.equals(need.projectUuid(), appProjectUuid);

            if (sameProject && projectDeploymentId != null) {
                throw new ConfigurationException(
                    "Agent '%s' belongs to the app's own project and takes no deployment".formatted(key),
                    AppErrorType.APP_NEEDS_INVALID);
            }

            if (projectDeploymentId != null) {
                checkAgent(app, appInstance, key, need, projectDeploymentId);

                appAgentService.confirm(appInstanceId, key, need, projectDeploymentId);
            } else if (AppNeedRules.match(need, getRows(confirmedNeeds.agents(), key), appProjectUuid)
                .isEmpty()) {

                if (sameProject) {
                    checkAgentOfVersion(app, key, need, projectVersion);

                    appAgentService.confirm(appInstanceId, key, need, null);
                } else {
                    missingNeeds.add(AGENT + " " + key);
                }
            }
        }

        if (projectVersion != null && !missingNeeds.isEmpty()) {
            throw newNotConfirmedException(app, missingNeeds);
        }

        checkTableConflicts(needs, getConfirmedNeeds(appInstanceId));
    }

    public ConfirmedNeeds getConfirmedNeeds(long appInstanceId) {
        Map<String, List<Confirmed<AgentNeed>>> agents = new LinkedHashMap<>();

        for (AppAgent row : appAgentService.getConfirmedRows(appInstanceId)) {
            addRow(agents, row.getAgentKey(), toConfirmed(row));
        }

        Map<String, List<Confirmed<ApiCollectionNeed>>> apiCollections = new LinkedHashMap<>();

        for (AppApiCollection row : appApiCollectionService.getConfirmedRows(appInstanceId)) {
            addRow(apiCollections, row.getKey(), toConfirmed(row));
        }

        Map<String, List<Confirmed<ConnectionNeed>>> connections = new LinkedHashMap<>();

        for (AppConnection row : appConnectionService.getConfirmedRows(appInstanceId)) {
            addRow(connections, row.getBindingKey(), toConfirmed(row));
        }

        Map<String, List<Confirmed<TableNeed>>> tables = new LinkedHashMap<>();

        for (AppDataTable row : appDataTableService.getConfirmedRows(appInstanceId)) {
            addRow(tables, row.getKey(), toConfirmed(row));
        }

        Map<String, List<Confirmed<WorkflowNeed>>> workflows = new LinkedHashMap<>();

        for (AppWorkflow row : appWorkflowService.getConfirmedRows(appInstanceId)) {
            addRow(workflows, row.getWorkflowKey(), toConfirmed(row));
        }

        return new ConfirmedNeeds(workflows, tables, connections, apiCollections, agents);
    }

    ConfirmedNeedsDTO getConfirmedNeedsDTO(AppInstance appInstance, List<AppNeeds> liveNeeds) {
        long appInstanceId = appInstance.getId();
        UUID appProjectUuid = UUID.fromString(appInstance.getProjectUuid());
        ConfirmedNeeds confirmedNeeds = getConfirmedNeeds(appInstanceId);

        List<ConfirmedNeedDTO> confirmedNeedDTOs = new ArrayList<>();

        for (AppApiCollection row : appApiCollectionService.getConfirmedRows(appInstanceId)) {
            confirmedNeedDTOs.add(
                toConfirmedNeedDTO(
                    API_COLLECTION, row.getKey(), row.getNeedHash(), row.getNeed(), row.getApiCollectionId(),
                    getLiveUse(
                        liveNeeds, AppNeeds::apiCollections, confirmedNeeds.apiCollections(), row.getKey(),
                        toConfirmed(row), AppNeedRules::match),
                    List.of()));
        }

        for (AppConnection row : appConnectionService.getConfirmedRows(appInstanceId)) {
            confirmedNeedDTOs.add(
                toConfirmedNeedDTO(
                    CONNECTION, row.getBindingKey(), row.getNeedHash(), row.getNeed(), row.getConnectionId(),
                    getLiveUse(
                        liveNeeds, AppNeeds::connections, confirmedNeeds.connections(), row.getBindingKey(),
                        toConfirmed(row), AppNeedRules::match),
                    List.of()));
        }

        for (AppDataTable row : appDataTableService.getConfirmedRows(appInstanceId)) {
            Confirmed<TableNeed> confirmed = toConfirmed(row);

            confirmedNeedDTOs.add(
                toConfirmedNeedDTO(
                    TABLE, row.getKey(), row.getNeedHash(), row.getNeed(), row.getDataTableId(),
                    getLiveUse(
                        liveNeeds, AppNeeds::tables, confirmedNeeds.tables(), row.getKey(), confirmed,
                        AppNeedRules::match),
                    appLinkedTables.getMovedLinkColumns(
                        appInstance.getWorkspaceId(), appInstance.getEnvironmentId(), confirmed.need(), confirmed)));
        }

        for (AppWorkflow row : appWorkflowService.getConfirmedRows(appInstanceId)) {
            confirmedNeedDTOs.add(
                toConfirmedNeedDTO(
                    WORKFLOW, row.getWorkflowKey(), row.getNeedHash(), row.getNeed(), row.getProjectDeploymentId(),
                    getLiveUse(
                        liveNeeds, AppNeeds::workflows, confirmedNeeds.workflows(), row.getWorkflowKey(),
                        toConfirmed(row), (need, rows) -> AppNeedRules.match(need, rows, appProjectUuid)),
                    List.of()));
        }

        for (AppAgent row : appAgentService.getConfirmedRows(appInstanceId)) {
            confirmedNeedDTOs.add(
                toConfirmedNeedDTO(
                    AGENT, row.getAgentKey(), row.getNeedHash(), row.getNeed(), row.getProjectDeploymentId(),
                    getLiveUse(
                        liveNeeds, AppNeeds::agents, confirmedNeeds.agents(), row.getAgentKey(), toConfirmed(row),
                        (need, rows) -> AppNeedRules.match(need, rows, appProjectUuid)),
                    List.of()));
        }

        return new ConfirmedNeedsDTO(appInstanceId, confirmedNeedDTOs);
    }

    public List<String> getMissingNeeds(AppInstance appInstance, AppNeeds needs) {
        return getMissingNeeds(
            getConfirmedNeeds(appInstance.getId()), needs, UUID.fromString(appInstance.getProjectUuid()),
            appInstance.getWorkspaceId(), appInstance.getEnvironmentId());
    }

    public List<MissingNeedDTO> getMissingNeedDTOs(AppInstance appInstance, AppNeeds needs) {
        List<MissingNeed> missingNeeds = findMissingNeeds(
            getConfirmedNeeds(appInstance.getId()), needs, UUID.fromString(appInstance.getProjectUuid()),
            appInstance.getWorkspaceId(), appInstance.getEnvironmentId());

        return missingNeeds.stream()
            .map(missingNeed -> new MissingNeedDTO(
                missingNeed.kind(), missingNeed.key(), missingNeed.needHash(),
                JsonUtils.readMap(JsonUtils.write(missingNeed.need())), missingNeed.label(),
                missingNeed.linkColumn()))
            .toList();
    }

    public List<String> getMissingNeeds(
        ConfirmedNeeds confirmedNeeds, AppNeeds needs, UUID appProjectUuid, long workspaceId, long environmentId) {

        return findMissingNeeds(confirmedNeeds, needs, appProjectUuid, workspaceId, environmentId).stream()
            .map(MissingNeed::label)
            .toList();
    }

    Optional<Map<String, Long>> fetchFittingLinkedTables(
        AppInstance appInstance, TableNeed need, Confirmed<TableNeed> confirmed) {

        long dataTableId = Objects.requireNonNull(confirmed.fillingId());

        try {
            return Optional.of(checkTable(appInstance, need, dataTableId, confirmed, false));
        } catch (ConfigurationException configurationException) {
            return Optional.empty();
        }
    }

    boolean fitsShape(AppInstance appInstance, String kind, Object need, @Nullable Long fillingId) {
        try {
            switch (kind) {
                case AGENT -> checkAgentShape(appInstance, (AgentNeed) need, fillingId);
                case CONNECTION ->
                    checkConnectionShape(appInstance, (ConnectionNeed) need, Objects.requireNonNull(fillingId));
                case API_COLLECTION -> checkApiCollectionShape(appInstance, Objects.requireNonNull(fillingId));
                case WORKFLOW -> {
                    if (fillingId != null) {
                        checkWorkflowShape(appInstance, (WorkflowNeed) need, fillingId);
                    }
                }
                default -> throw new IllegalArgumentException("Unknown kind of need " + kind);
            }
        } catch (ConfigurationException configurationException) {
            return false;
        }

        return true;
    }

    static ConflictException newNotConfirmedException(App app, List<String> missingNeeds) {
        return new ConflictException(
            "App '%s' needs what nobody with APP_MANAGE confirmed and filled here: %s".formatted(
                app.getName(), String.join(", ", missingNeeds)),
            AppErrorType.APP_NEEDS_NOT_CONFIRMED);
    }

    static <T> T readNeed(String need, Class<T> needClass) {
        return JsonUtils.read(need, needClass);
    }

    private static <T> void addRow(Map<String, List<Confirmed<T>>> rows, String key, Confirmed<T> confirmed) {
        rows.computeIfAbsent(key, rowKey -> new ArrayList<>())
            .add(confirmed);
    }

    void checkAgent(
        App app, AppInstance appInstance, String key, AgentNeed need, long projectDeploymentId) {

        boolean agentVisible = projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .flatMap(projectDeployment -> projectService.fetchProject(projectDeployment.getProjectId()))
            .filter(project -> Objects.equals(project.getUuid(), String.valueOf(need.projectUuid())))
            .filter(project -> Objects.equals(project.getWorkspaceId(), app.getWorkspaceId()))
            .filter(appProjectAccess::isAgentVisible)
            .isPresent();

        if (!agentVisible || appAgentResolver
            .resolve(appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, need)
            .isEmpty()) {

            throw new ConfigurationException(
                ("Deployment %s cannot run the agent %s for the app: it must be a switched-on %s deployment that runs "
                    + "this agent, of a project whose agents you can see").formatted(
                        projectDeploymentId, AppNeedNormalizer.toAgentName(key, need), appInstance.getEnvironment()),
                AppErrorType.APP_AGENT_NOT_BINDABLE);
        }
    }

    private void checkAgentOfVersion(App app, String key, AgentNeed need, @Nullable Integer projectVersion) {
        if (projectVersion == null) {
            return;
        }

        projectWorkflowService.fetchProjectWorkflow(app.getProjectId(), projectVersion, need.workflowUuid())
            .filter(projectWorkflow -> projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT)
            .orElseThrow(() -> AppNeedNormalizer.newAgentNotBindableException(
                key, need, "there is no such agent in version %s of the project".formatted(projectVersion)));
    }

    private void checkAgentShape(AppInstance appInstance, AgentNeed need, @Nullable Long projectDeploymentId) {
        boolean fitting;

        if (projectDeploymentId == null) {
            fitting = Objects.equals(String.valueOf(need.projectUuid()), appInstance.getProjectUuid());
        } else {
            fitting = isDeploymentOfProject(appInstance, need.projectUuid(), projectDeploymentId);
        }

        if (!fitting) {
            throw new ConfigurationException(
                "Deployment %s does not run the project of the agent %s in the workspace and environment of app instance %s"
                    .formatted(projectDeploymentId, need.workflowUuid(), appInstance.getId()),
                AppErrorType.APP_AGENT_NOT_BINDABLE);
        }
    }

    private void checkApiCollection(AppInstance appInstance, long apiCollectionId) {
        boolean bindable = appBindableApiCollections
            .getVisibleBindableApiCollections(appInstance.getWorkspaceId(), appInstance.getEnvironment())
            .stream()
            .anyMatch(bindableApiCollection -> Objects.equals(
                bindableApiCollection.apiCollection()
                    .getId(),
                apiCollectionId));

        if (!bindable) {
            throw new ConfigurationException(
                "API collection %s cannot fill a need of app instance %s".formatted(
                    apiCollectionId, appInstance.getId()),
                AppErrorType.APP_API_COLLECTION_NOT_BINDABLE);
        }
    }

    private static void checkChoiceKeys(AppNeeds needs, AppNeedChoices choices) {
        checkChoiceKeys("a table", needs.tables(), choices.tableIds());
        checkChoiceKeys("a connection", needs.connections(), choices.connectionIds());
        checkChoiceKeys("a workflow", needs.workflows(), choices.projectDeploymentIds());
        checkChoiceKeys("an API collection", needs.apiCollections(), choices.apiCollectionIds());
        checkChoiceKeys("an agent", needs.agents(), choices.agentProjectDeploymentIds());
    }

    private static void checkChoiceKeys(String kindWithArticle, Map<String, ?> needs, Map<String, Long> choices) {
        for (String key : choices.keySet()) {
            if (!needs.containsKey(key)) {
                throw new ConfigurationException(
                    "The app does not need %s '%s'".formatted(kindWithArticle, key), AppErrorType.APP_NEEDS_INVALID);
            }
        }
    }

    private void checkConnection(AppInstance appInstance, ConnectionNeed need, long connectionId) {
        Optional<Connection> connection = connectionService.fetchConnection(connectionId)
            .filter(curConnection -> Objects.equals(curConnection.getComponentName(), need.componentName()))
            .filter(curConnection -> curConnection.getConnectionVersion() == need.connectionVersion());

        if (connection.isEmpty() ||
            !appConnectionService.isBindable(appInstance.getWorkspaceId(), appInstance.getEnvironment(), connectionId)
            ||
            !permissionService.hasResourceScope(connectionId, "Connection", "CONNECTION_EDIT")) {

            throw new ConfigurationException(
                "Connection %s cannot fill a need of app instance %s: it must be a %s connection the caller may edit in the workspace and environment"
                    .formatted(connectionId, appInstance.getId(), need.componentName()),
                AppErrorType.APP_CONNECTION_NOT_BINDABLE);
        }
    }

    private void checkApiCollectionShape(AppInstance appInstance, long apiCollectionId) {
        boolean bindable = appApiCollectionResolver
            .getBindableApiCollections(appInstance.getWorkspaceId(), appInstance.getEnvironment())
            .stream()
            .anyMatch(apiCollection -> Objects.equals(apiCollection.getId(), apiCollectionId));

        if (!bindable) {
            throw new ConfigurationException(
                "API collection %s is not in the workspace and environment of app instance %s".formatted(
                    apiCollectionId, appInstance.getId()),
                AppErrorType.APP_API_COLLECTION_NOT_BINDABLE);
        }
    }

    private void checkConnectionShape(AppInstance appInstance, ConnectionNeed need, long connectionId) {
        Optional<Connection> connection = connectionService.fetchConnection(connectionId)
            .filter(curConnection -> Objects.equals(curConnection.getComponentName(), need.componentName()))
            .filter(curConnection -> curConnection.getConnectionVersion() == need.connectionVersion());

        if (connection.isEmpty() ||
            !appConnectionService.isBindable(appInstance.getWorkspaceId(), appInstance.getEnvironment(),
                connectionId)) {

            throw new ConfigurationException(
                "Connection %s is not a %s connection of the workspace and environment of app instance %s".formatted(
                    connectionId, need.componentName(), appInstance.getId()),
                AppErrorType.APP_CONNECTION_NOT_BINDABLE);
        }
    }

    private Map<String, Long> checkTable(
        AppInstance appInstance, TableNeed need, long dataTableId,
        @Nullable Confirmed<TableNeed> confirmed, boolean chosen) {

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            throw AppDataTableBindingRules.newNotFoundException(dataTableId);
        }

        DataTableInfo dataTableInfo = AppDataTableBindingRules.getBindableDataTableInfo(
            appInstance, dataTableService, dataTableId);

        boolean rightsNeeded = chosen && !AppInstanceAccessChecks.isByteChef(appInstance);

        if (rightsNeeded && !isTableAllowed(need, dataTableId)) {
            throw AppDataTableBindingRules.newNotFoundException(dataTableId);
        }

        AppDataTableBindingRules.checkColumns(dataTableInfo, need.columns());

        AppDataTableBindingRules.normalize(
            dataTableInfo, new AppDataTableBindingDTO(
                "need", dataTableId, need.operations(), need.ownerColumn(), need.writableColumns(),
                need.serverSetValues()));

        if (chosen) {
            checkDeleteClearsNoLinks(appInstance, need, dataTableService, dataTableInfo);
        }

        return appLinkedTables.resolve(
            appInstance.getWorkspaceId(), appInstance.getEnvironmentId(), dataTableInfo, need, confirmed, chosen,
            linkedDataTableId -> !rightsNeeded || hasDataTableScope(linkedDataTableId, "DATA_TABLE_VIEW"));
    }

    private boolean hasDataTableScope(long dataTableId, String scope) {
        return permissionService.hasResourceScope(dataTableId, "DataTable", scope);
    }

    private boolean isTableAllowed(TableNeed need, long dataTableId) {
        if (!hasDataTableScope(dataTableId, "DATA_TABLE_VIEW")) {
            return false;
        }

        Set<AppDataTableOperation> operations = need.operations();

        boolean writing = operations.stream()
            .anyMatch(operation -> operation != AppDataTableOperation.READ);

        return !writing || hasDataTableScope(dataTableId, "DATA_TABLE_EDIT");
    }

    private static void checkDeleteClearsNoLinks(
        AppInstance appInstance, TableNeed need, DataTableService dataTableService, DataTableInfo dataTableInfo) {

        Set<AppDataTableOperation> operations = need.operations();

        if (!operations.contains(AppDataTableOperation.DELETE)) {
            return;
        }

        List<DataTableLinkColumn> linksToDataTable = dataTableService.getLinksTo(
            dataTableInfo.id(), appInstance.getEnvironmentId());

        for (DataTableLinkColumn linkToDataTable : linksToDataTable) {
            if (linkToDataTable.getOnDelete() != LinkDeleteRule.BLOCK) {
                throw new ConfigurationException(
                    ("Rows of data table '%s' cannot be deleted by an app, because a link column of another table "
                        + "that points to it would be cleared").formatted(dataTableInfo.name()),
                    AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
            }
        }
    }

    private void checkTableConflicts(AppNeeds needs, ConfirmedNeeds confirmedNeeds) {
        Map<Long, List<AppDataTableBindingDTO>> bindingsByTable = new HashMap<>();
        Map<Long, String> ownedKeysByTable = new HashMap<>();
        Map<String, Confirmed<TableNeed>> confirmedNeedsByKey = new LinkedHashMap<>();

        for (Map.Entry<String, TableNeed> entry : needs.tables()
            .entrySet()) {

            TableNeed need = entry.getValue();

            Optional<Confirmed<TableNeed>> confirmedNeed = AppNeedRules.match(
                need, getRows(confirmedNeeds.tables(), entry.getKey()));

            if (confirmedNeed.isEmpty()) {
                continue;
            }

            long dataTableId = Objects.requireNonNull(confirmedNeed.get()
                .fillingId());

            AppDataTableBindingDTO binding = new AppDataTableBindingDTO(
                entry.getKey(), dataTableId, need.operations(), need.ownerColumn(), need.writableColumns(),
                need.serverSetValues());

            List<AppDataTableBindingDTO> bindingsOfTable = bindingsByTable.computeIfAbsent(
                dataTableId, key -> new ArrayList<>());

            AppDataTableBindingRules.checkOwnerColumnConflicts(binding, bindingsOfTable);

            bindingsOfTable.add(binding);

            if (need.ownerColumn() != null) {
                ownedKeysByTable.put(dataTableId, entry.getKey());
            }

            confirmedNeedsByKey.put(entry.getKey(), confirmedNeed.get());
        }

        checkLinkedOwnerColumns(needs, confirmedNeedsByKey, ownedKeysByTable);
    }

    private static void checkLinkedOwnerColumns(
        AppNeeds needs, Map<String, Confirmed<TableNeed>> confirmedNeedsByKey, Map<Long, String> ownedKeysByTable) {

        Map<String, TableNeed> tableNeeds = needs.tables();

        for (Map.Entry<String, Confirmed<TableNeed>> entry : confirmedNeedsByKey.entrySet()) {
            TableNeed need = tableNeeds.get(entry.getKey());

            Map<String, Long> linkedDataTableIds = AppNeedRules.getLinkedDataTableIds(need, entry.getValue());

            for (Map.Entry<String, Long> linkedDataTableId : linkedDataTableIds.entrySet()) {
                String ownedKey = ownedKeysByTable.get(linkedDataTableId.getValue());

                if (ownedKey != null) {
                    throw new ConfigurationException(
                        "The link column '%s' of '%s' links to a table of which '%s' shows only own rows".formatted(
                            linkedDataTableId.getKey(), entry.getKey(), ownedKey),
                        AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
                }
            }
        }
    }

    void checkWorkflow(App app, AppInstance appInstance, WorkflowNeed need, long projectDeploymentId) {
        ConfigurationException notBindableException = new ConfigurationException(
            ("Deployment %s cannot run the workflow %s for the app: it must be a switched-on %s deployment, in the "
                + "app's workspace, of a project the caller can see, and must run that workflow").formatted(
                    projectDeploymentId, need.workflowUuid(), appInstance.getEnvironment()),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);

        Optional<ProjectDeployment> projectDeployment = projectDeploymentService.fetchProjectDeployment(
            projectDeploymentId);

        if (projectDeployment.isEmpty()) {
            throw notBindableException;
        }

        Optional<Project> project = projectService.fetchProject(projectDeployment.get()
            .getProjectId())
            .filter(curProject -> Objects.equals(curProject.getUuid(), String.valueOf(need.projectUuid())))
            .filter(curProject -> Objects.equals(curProject.getWorkspaceId(), appInstance.getWorkspaceId()))
            .filter(appProjectAccess::isProjectAccessible);

        if (project.isEmpty()) {
            throw notBindableException;
        }

        Optional<CallableWorkflow> callableWorkflow = appCallableWorkflowResolver.resolve(
            appInstance.getWorkspaceId(), appInstance.getEnvironment(), projectDeploymentId, need.workflowUuid());

        if (callableWorkflow.isEmpty()) {
            throw notBindableException;
        }

        if (app.getKind() == AppKind.BYTECHEF) {
            AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(callableWorkflow.get()
                .inputSchema()));
        }
    }

    private void checkWorkflowShape(AppInstance appInstance, WorkflowNeed need, long projectDeploymentId) {
        if (!isDeploymentOfProject(appInstance, need.projectUuid(), projectDeploymentId)) {
            throw new ConfigurationException(
                "Deployment %s does not run the project of the workflow %s in the workspace and environment of app instance %s"
                    .formatted(projectDeploymentId, need.workflowUuid(), appInstance.getId()),
                AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
        }
    }

    private boolean isDeploymentOfProject(AppInstance appInstance, UUID projectUuid, long projectDeploymentId) {
        return projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .filter(projectDeployment -> projectDeployment.getEnvironment() == appInstance.getEnvironment())
            .flatMap(projectDeployment -> projectService.fetchProject(projectDeployment.getProjectId()))
            .filter(project -> Objects.equals(project.getUuid(), String.valueOf(projectUuid)))
            .filter(project -> Objects.equals(project.getWorkspaceId(), appInstance.getWorkspaceId()))
            .isPresent();
    }

    private static <T> void confirmFitting(
        Map<String, T> needs, Map<String, List<Confirmed<T>>> confirmedNeeds,
        BiFunction<T, List<Confirmed<T>>, Optional<Confirmed<T>>> match, Function<T, String> toIdentity,
        NeedConfirmer<T> needConfirmer) {

        for (Map.Entry<String, T> entry : needs.entrySet()) {
            String key = entry.getKey();
            T need = entry.getValue();

            Optional<Confirmed<T>> fittingNeed = match.apply(need, getRows(confirmedNeeds, key));

            if (fittingNeed.isEmpty()) {
                continue;
            }

            Confirmed<T> confirmed = fittingNeed.get();

            String needIdentity = toIdentity.apply(need);

            if (!Objects.equals(needIdentity, toIdentity.apply(confirmed.need()))) {
                needConfirmer.confirm(key, need, confirmed);
            }
        }
    }

    private List<MissingNeed> findMissingNeeds(
        ConfirmedNeeds confirmedNeeds, AppNeeds needs, UUID appProjectUuid, long workspaceId, long environmentId) {

        List<MissingNeed> missingNeeds = AppNeedRules.missingNeeds(
            needs, confirmedNeeds, appProjectUuid,
            (need, confirmed) -> appLinkedTables.findMovedLinkColumn(workspaceId, environmentId, need, confirmed));

        if (missingNeeds.isEmpty()) {
            checkTableConflicts(needs, confirmedNeeds);
        }

        return missingNeeds;
    }

    private boolean hasMovedLink(AppInstance appInstance, TableNeed need, Confirmed<TableNeed> confirmed) {
        String movedLinkColumn = appLinkedTables.findMovedLinkColumn(
            appInstance.getWorkspaceId(), appInstance.getEnvironmentId(), need, confirmed);

        return movedLinkColumn != null;
    }

    private static Confirmed<AgentNeed> toConfirmed(AppAgent row) {
        return new Confirmed<>(readNeed(row.getNeed(), AgentNeed.class), row.getProjectDeploymentId());
    }

    private static Confirmed<ApiCollectionNeed> toConfirmed(AppApiCollection row) {
        return new Confirmed<>(readNeed(row.getNeed(), ApiCollectionNeed.class), row.getApiCollectionId());
    }

    private static Confirmed<ConnectionNeed> toConfirmed(AppConnection row) {
        return new Confirmed<>(readNeed(row.getNeed(), ConnectionNeed.class), row.getConnectionId());
    }

    private static Confirmed<TableNeed> toConfirmed(AppDataTable row) {
        return new Confirmed<>(
            readNeed(row.getNeed(), TableNeed.class), row.getDataTableId(), row.getLinkedDataTableIds());
    }

    private static Confirmed<WorkflowNeed> toConfirmed(AppWorkflow row) {
        return new Confirmed<>(readNeed(row.getNeed(), WorkflowNeed.class), row.getProjectDeploymentId());
    }

    private static <T> List<Confirmed<T>> getRows(Map<String, List<Confirmed<T>>> rows, String key) {
        return rows.getOrDefault(key, List.of());
    }

    private static <T> LiveUse getLiveUse(
        List<AppNeeds> liveNeeds, Function<AppNeeds, Map<String, T>> toNeedsOfKind,
        Map<String, List<Confirmed<T>>> confirmedNeeds, String key, Confirmed<T> row,
        BiFunction<T, List<Confirmed<T>>, Optional<Confirmed<T>>> match) {

        List<Confirmed<T>> rows = getRows(confirmedNeeds, key);
        List<Confirmed<T>> otherRows = new ArrayList<>(rows);

        otherRows.remove(row);

        Set<Map<String, ?>> usedLiveNeeds = new LinkedHashSet<>();
        boolean coveredByOtherRow = true;

        for (AppNeeds needs : liveNeeds) {
            Map<String, T> needsOfKind = toNeedsOfKind.apply(needs);

            T liveNeed = needsOfKind.get(key);

            if (liveNeed == null) {
                continue;
            }

            Optional<Confirmed<T>> matchedRow = match.apply(liveNeed, rows);

            if (!matchedRow.equals(Optional.of(row))) {
                continue;
            }

            usedLiveNeeds.add(JsonUtils.readMap(JsonUtils.write(liveNeed)));

            coveredByOtherRow = coveredByOtherRow && match.apply(liveNeed, otherRows)
                .filter(otherRow -> AppNeedRules.isSameFilling(liveNeed, otherRow, row))
                .isPresent();
        }

        return new LiveUse(List.copyOf(usedLiveNeeds), !usedLiveNeeds.isEmpty() && coveredByOtherRow);
    }

    private static ConfirmedNeedDTO toConfirmedNeedDTO(
        String kind, String key, String needHash, String need, @Nullable Long fillingId, LiveUse liveUse,
        List<String> movedLinkColumns) {

        return new ConfirmedNeedDTO(
            kind, key, needHash, JsonUtils.readMap(need), fillingId, liveUse.used(), liveUse.coveredByOtherRow(),
            movedLinkColumns, liveUse.liveNeeds());
    }

    @FunctionalInterface
    private interface NeedConfirmer<T> {

        void confirm(String key, T need, Confirmed<T> confirmed);
    }

    private record LiveUse(List<Map<String, ?>> liveNeeds, boolean coveredByOtherRow) {

        boolean used() {
            return !liveNeeds.isEmpty();
        }
    }
}
