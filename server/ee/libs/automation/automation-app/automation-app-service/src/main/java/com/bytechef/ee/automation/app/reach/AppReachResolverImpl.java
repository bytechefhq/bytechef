/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.reach;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReach.ApiCollectionReach;
import com.bytechef.ee.automation.app.reach.AppReach.ConnectionReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReach.WorkflowReach;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppReachResolverImpl implements AppReachResolver {

    private final AppAgentService appAgentService;
    private final AppApiCollectionService appApiCollectionService;
    private final AppConnectionService appConnectionService;
    private final AppDataTableService appDataTableService;
    private final AppLiveVersions appLiveVersions;
    private final AppService appService;
    private final AppWorkflowService appWorkflowService;

    @SuppressFBWarnings("EI")
    public AppReachResolverImpl(
        AppAgentService appAgentService, AppApiCollectionService appApiCollectionService,
        AppConnectionService appConnectionService, AppDataTableService appDataTableService,
        AppLiveVersions appLiveVersions, AppService appService, AppWorkflowService appWorkflowService) {

        this.appAgentService = appAgentService;
        this.appApiCollectionService = appApiCollectionService;
        this.appConnectionService = appConnectionService;
        this.appDataTableService = appDataTableService;
        this.appLiveVersions = appLiveVersions;
        this.appService = appService;
        this.appWorkflowService = appWorkflowService;
    }

    @Override
    public AppReach getReach(AppInstance appInstance) {
        App app = appService.getApp(appInstance.getAppId());

        if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance)) {
            throw newDisabledException();
        }

        List<AppNeeds> liveNeeds = getLiveNeeds(app, appInstance);
        long appInstanceId = appInstance.getId();

        ConfirmedRows<AgentNeed> agentRows = new ConfirmedRows<>();
        boolean agentNeeded = liveNeeds.stream()
            .map(AppNeeds::agents)
            .anyMatch(agentNeeds -> !agentNeeds.isEmpty());

        if (agentNeeded) {
            for (AppAgent row : appAgentService.getConfirmedRows(appInstanceId)) {
                agentRows.add(
                    row.getAgentKey(),
                    new Confirmed<>(readNeed(row.getNeed(), AgentNeed.class), row.getProjectDeploymentId()),
                    row.getId());
            }
        }

        ConfirmedRows<ApiCollectionNeed> apiCollectionRows = new ConfirmedRows<>();

        for (AppApiCollection row : appApiCollectionService.getConfirmedRows(appInstanceId)) {
            apiCollectionRows.add(
                row.getKey(),
                new Confirmed<>(readNeed(row.getNeed(), ApiCollectionNeed.class), row.getApiCollectionId()),
                row.getId());
        }

        ConfirmedRows<ConnectionNeed> connectionRows = new ConfirmedRows<>();

        for (AppConnection row : appConnectionService.getConfirmedRows(appInstanceId)) {
            connectionRows.add(
                row.getBindingKey(),
                new Confirmed<>(readNeed(row.getNeed(), ConnectionNeed.class), row.getConnectionId()), row.getId());
        }

        ConfirmedRows<TableNeed> tableRows = new ConfirmedRows<>();

        for (AppDataTable row : appDataTableService.getConfirmedRows(appInstanceId)) {
            tableRows.add(
                row.getKey(),
                new Confirmed<>(
                    readNeed(row.getNeed(), TableNeed.class), row.getDataTableId(), row.getLinkedDataTableIds()),
                row.getId());
        }

        ConfirmedRows<WorkflowNeed> workflowRows = new ConfirmedRows<>();

        for (AppWorkflow row : appWorkflowService.getConfirmedRows(appInstanceId)) {
            workflowRows.add(
                row.getWorkflowKey(),
                new Confirmed<>(readNeed(row.getNeed(), WorkflowNeed.class), row.getProjectDeploymentId()),
                row.getId());
        }

        UUID appProjectUuid = UUID.fromString(appInstance.getProjectUuid());
        Long ownProjectDeploymentId = appInstance.isPreview()
            ? appInstance.getWorkflowProjectDeploymentId() : appInstance.getProjectDeploymentId();

        List<AgentReach> agents = new ArrayList<>();
        List<ApiCollectionReach> apiCollections = new ArrayList<>();
        List<ConnectionReach> connections = new ArrayList<>();
        List<TableReach> tables = new ArrayList<>();
        List<WorkflowReach> workflows = new ArrayList<>();

        for (AppNeeds needs : liveNeeds) {
            for (Map.Entry<String, AgentNeed> entry : needs.agents()
                .entrySet()) {

                String key = entry.getKey();
                AgentNeed need = entry.getValue();
                boolean sameProject = Objects.equals(need.projectUuid(), appProjectUuid);

                agentRows
                    .match(key, need, (agentNeed, rows) -> AppNeedRules.match(agentNeed, rows, appProjectUuid))
                    .ifPresent(row -> agents.add(
                        new AgentReach(
                            row.id(), key, need, sameProject ? ownProjectDeploymentId : row.fillingId())));
            }

            for (Map.Entry<String, ApiCollectionNeed> entry : needs.apiCollections()
                .entrySet()) {

                String key = entry.getKey();
                ApiCollectionNeed need = entry.getValue();

                apiCollectionRows.match(key, need, AppNeedRules::match)
                    .ifPresent(row -> apiCollections.add(
                        new ApiCollectionReach(row.id(), key, need, Objects.requireNonNull(row.fillingId()))));
            }

            for (Map.Entry<String, ConnectionNeed> entry : needs.connections()
                .entrySet()) {

                String key = entry.getKey();
                ConnectionNeed need = entry.getValue();

                connectionRows.match(key, need, AppNeedRules::match)
                    .ifPresent(row -> connections.add(
                        new ConnectionReach(row.id(), key, need, Objects.requireNonNull(row.fillingId()))));
            }

            for (Map.Entry<String, TableNeed> entry : needs.tables()
                .entrySet()) {

                String key = entry.getKey();
                TableNeed need = entry.getValue();

                tableRows.match(key, need, AppNeedRules::match)
                    .ifPresent(row -> tables.add(
                        new TableReach(
                            row.id(), key, need, Objects.requireNonNull(row.fillingId()),
                            row.linkedDataTableIds())));
            }

            for (Map.Entry<String, WorkflowNeed> entry : needs.workflows()
                .entrySet()) {

                String key = entry.getKey();
                WorkflowNeed need = entry.getValue();
                boolean sameProject = Objects.equals(need.projectUuid(), appProjectUuid);

                workflowRows
                    .match(
                        key, need, (workflowNeed, rows) -> AppNeedRules.match(workflowNeed, rows, appProjectUuid))
                    .ifPresent(row -> workflows.add(
                        new WorkflowReach(
                            row.id(), key, need, sameProject ? ownProjectDeploymentId : row.fillingId())));
            }
        }

        return new AppReach(apiCollections, connections, tables, workflows, agents);
    }

    private List<AppNeeds> getLiveNeeds(App app, AppInstance appInstance) {
        if (appInstance.isPreview()) {
            AppNeeds acceptedNeeds = app.getAcceptedNeeds();

            return List.of(acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds);
        }

        List<AppVersion> liveAppVersions = appLiveVersions.getLiveAppVersions(appInstance);

        if (liveAppVersions.isEmpty()) {
            throw newDisabledException();
        }

        return liveAppVersions.stream()
            .map(AppVersion::getNeeds)
            .toList();
    }

    private static ConfigurationException newDisabledException() {
        return new ConfigurationException("App is disabled", AppErrorType.APP_DISABLED);
    }

    private static <T> T readNeed(String need, Class<T> needClass) {
        return JsonUtils.read(need, needClass);
    }

    private static final class ConfirmedRows<T> {

        private final Map<String, List<ConfirmedRow<T>>> rowsByKey = new HashMap<>();

        void add(String key, Confirmed<T> confirmed, long id) {
            rowsByKey.computeIfAbsent(key, rowKey -> new ArrayList<>())
                .add(new ConfirmedRow<>(confirmed, id));
        }

        Optional<ConfirmedRow<T>> match(
            String key, T need, BiFunction<T, List<Confirmed<T>>, Optional<Confirmed<T>>> matchFunction) {

            List<ConfirmedRow<T>> rows = rowsByKey.getOrDefault(key, List.of());

            List<Confirmed<T>> confirmedNeeds = rows.stream()
                .map(ConfirmedRow::confirmed)
                .toList();

            return matchFunction.apply(need, confirmedNeeds)
                .flatMap(confirmed -> rows.stream()
                    .filter(row -> Objects.equals(row.confirmed(), confirmed))
                    .findFirst());
        }
    }

    private record ConfirmedRow<T>(Confirmed<T> confirmed, long id) {

        @Nullable
        Long fillingId() {
            return confirmed.fillingId();
        }

        Map<String, Long> linkedDataTableIds() {
            return confirmed.linkedDataTableIds();
        }
    }
}
