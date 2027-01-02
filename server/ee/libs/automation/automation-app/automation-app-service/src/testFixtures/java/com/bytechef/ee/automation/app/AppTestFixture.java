/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppTestFixture {

    public static final int INSTANCE_PROJECT_VERSION = 1000;
    public static final int PROJECT_VERSION = 1;
    public static final long USER_ID = 1L;

    private static final AtomicInteger COUNTER = new AtomicInteger();

    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final JdbcTemplate jdbcTemplate;

    @SuppressFBWarnings("EI2")
    public AppTestFixture(
        AppInstanceService appInstanceService, AppService appService, AppVersionService appVersionService,
        JdbcTemplate jdbcTemplate) {

        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public long createPublishedProject() {
        return createPublishedProject(1L);
    }

    public long createPublishedProject(long workspaceId) {
        long projectId = 100L + COUNTER.incrementAndGet();

        jdbcTemplate.update(
            "INSERT INTO project (id, workspace_id, uuid) VALUES (?, ?, ?)", projectId, workspaceId,
            String.valueOf(UUID.randomUUID()));

        return projectId;
    }

    public long createApp(long projectId, AppKind kind, AppNeeds needs) {
        App app = new App();

        app.setKind(kind);
        app.setName("app-" + COUNTER.incrementAndGet());
        app.setOwnerUserId(USER_ID);
        app.setProjectId(projectId);

        long appId = appService.create(app)
            .getId();

        appService.updateNeeds(appId, needs);
        appService.acceptNeeds(appId);

        publish(appId, needs);

        return appId;
    }

    public AppInstance insertAppInstance(long appId, Environment environment, AppHostingTarget hostingTarget) {
        App app = appService.getApp(appId);

        if (appVersionService.fetchAppVersion(appId, INSTANCE_PROJECT_VERSION)
            .isEmpty()) {

            publish(appId, app.getNeeds(), INSTANCE_PROJECT_VERSION);
        }

        long projectDeploymentId = insertProjectDeployment(
            jdbcTemplate, app.getProjectId(), environment, "Deployment " + COUNTER.incrementAndGet(),
            INSTANCE_PROJECT_VERSION);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setOwnerUserId(USER_ID);
        appInstance.setProjectDeploymentId(projectDeploymentId);
        appInstance.setUserAuthMode(
            hostingTarget == AppHostingTarget.BYTECHEF ? AppUserAuthMode.REQUIRED : AppUserAuthMode.NONE);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        return appInstanceService.create(appInstance);
    }

    public AppInstanceService.RotatedKey insertAppInstanceWithKey(long appId, Environment environment) {
        AppInstance appInstance = insertAppInstance(appId, environment, AppHostingTarget.VERCEL);

        return appInstanceService.rotateSecretKey(appInstance.getId());
    }

    public static AppDataTable confirmTable(
        AppDataTableService appDataTableService, long appInstanceId, AppDataTableBindingDTO binding) {

        return confirmTable(appDataTableService, appInstanceId, binding, Map.of());
    }

    public static AppDataTable confirmTable(
        AppDataTableService appDataTableService, long appInstanceId, AppDataTableBindingDTO binding,
        Map<String, ColumnType> columns) {

        for (AppDataTable appDataTable : appDataTableService.getConfirmedRows(appInstanceId)) {
            if (Objects.equals(appDataTable.getKey(), binding.key())) {
                appDataTableService.withdraw(appInstanceId, binding.key(), appDataTable.getNeedHash());
            }
        }

        return appDataTableService.confirm(
            appInstanceId, binding.key(), toTableNeed(binding, columns), binding.dataTableId(), Map.of());
    }

    public static AppConnection confirmConnection(
        AppConnectionService appConnectionService, long appInstanceId, String bindingKey, ConnectionNeed need,
        long connectionId) {

        for (AppConnection appConnection : appConnectionService.getConfirmedRows(appInstanceId)) {
            if (Objects.equals(appConnection.getBindingKey(), bindingKey)) {
                appConnectionService.withdraw(appInstanceId, bindingKey, appConnection.getNeedHash());
            }
        }

        return appConnectionService.confirm(appInstanceId, bindingKey, need, connectionId);
    }

    public static AppWorkflow confirmWorkflow(
        AppWorkflowService appWorkflowService, long appInstanceId, String workflowKey, WorkflowNeed need,
        long projectDeploymentId) {

        for (AppWorkflow appWorkflow : appWorkflowService.getConfirmedRows(appInstanceId)) {
            if (Objects.equals(appWorkflow.getWorkflowKey(), workflowKey)) {
                appWorkflowService.withdraw(appInstanceId, workflowKey, appWorkflow.getNeedHash());
            }
        }

        return appWorkflowService.confirm(appInstanceId, workflowKey, need, projectDeploymentId);
    }

    public static TableNeed toTableNeed(AppDataTableBindingDTO binding) {
        return toTableNeed(binding, Map.of());
    }

    private static TableNeed toTableNeed(AppDataTableBindingDTO binding, Map<String, ColumnType> columns) {
        return new TableNeed(
            "table", columns, binding.operations(), binding.ownerColumn(), binding.writableColumns(),
            binding.serverSetValues());
    }

    public void nameConfirmedNeeds(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        long appId = appInstance.getAppId();
        int projectVersion = Objects.requireNonNull(appInstance.getProjectVersion(), "projectVersion");

        AppVersion appVersion = appVersionService.fetchAppVersion(appId, projectVersion)
            .orElseThrow();

        AppNeeds needs = appVersion.getNeeds();

        Map<String, ApiCollectionNeed> apiCollections = new HashMap<>(needs.apiCollections());
        Map<String, ConnectionNeed> connections = new HashMap<>(needs.connections());
        Map<String, TableNeed> tables = new HashMap<>(needs.tables());
        Map<String, WorkflowNeed> workflows = new HashMap<>(needs.workflows());

        readNeeds(
            "SELECT \"key\", need FROM app_api_collection WHERE app_instance_id = ? ORDER BY id", appInstanceId,
            ApiCollectionNeed.class, apiCollections);
        readNeeds(
            "SELECT binding_key, need FROM app_connection WHERE app_instance_id = ? ORDER BY id", appInstanceId,
            ConnectionNeed.class, connections);
        readNeeds(
            "SELECT \"key\", need FROM app_data_table WHERE app_instance_id = ? ORDER BY id", appInstanceId,
            TableNeed.class, tables);
        readNeeds(
            "SELECT workflow_key, need FROM app_workflow WHERE app_instance_id = ? ORDER BY id", appInstanceId,
            WorkflowNeed.class, workflows);

        jdbcTemplate.update(
            "UPDATE app_version SET needs = ? WHERE app_id = ? AND project_version = ?",
            JsonUtils.write(new AppNeeds(workflows, tables, connections, apiCollections)), appId, projectVersion);
    }

    private <T> void readNeeds(String sql, long appInstanceId, Class<T> needClass, Map<String, T> needs) {
        jdbcTemplate.query(
            sql,
            resultSet -> {
                needs.put(resultSet.getString(1), JsonUtils.read(resultSet.getString(2), needClass));
            },
            appInstanceId);
    }

    public AppInstance confirmAndSwitchOn(long appInstanceId) {
        return appInstanceService.updateEnabled(appInstanceId, true);
    }

    public long createProjectDeployment(long projectId, Environment environment) {
        return insertProjectDeployment(
            jdbcTemplate, projectId, environment, "Deployment " + COUNTER.incrementAndGet(), PROJECT_VERSION);
    }

    public static long insertProjectDeployment(
        JdbcTemplate jdbcTemplate, long projectId, Environment environment, String name) {

        return insertProjectDeployment(jdbcTemplate, projectId, environment, name, PROJECT_VERSION);
    }

    public static long insertProjectDeployment(
        JdbcTemplate jdbcTemplate, long projectId, Environment environment, String name, int projectVersion) {

        SimpleJdbcInsert simpleJdbcInsert = new SimpleJdbcInsert(jdbcTemplate)
            .withTableName("project_deployment")
            .usingColumns("project_id", "project_version", "name", "enabled", "environment")
            .usingGeneratedKeyColumns("id");

        Number projectDeploymentId = simpleJdbcInsert.executeAndReturnKey(
            Map.of(
                "project_id", projectId, "project_version", projectVersion, "name", name, "enabled", true,
                "environment", environment.ordinal()));

        return projectDeploymentId.longValue();
    }

    public long deploy(long projectId, Environment environment) {
        long projectDeploymentId = createProjectDeployment(projectId, environment);

        for (AppVersion appVersion : appVersionService.getProjectAppVersions(projectId, PROJECT_VERSION)) {
            App app = appService.getApp(appVersion.getAppId());

            AppInstance appInstance = new AppInstance();

            appInstance.setAppId(app.getId());
            appInstance.setHostingTarget(
                app.getKind() == AppKind.BYTECHEF ? AppHostingTarget.BYTECHEF : AppHostingTarget.SELF_HOSTED);
            appInstance.setOwnerUserId(USER_ID);
            appInstance.setProjectDeploymentId(projectDeploymentId);
            appInstance.setUserAuthMode(AppUserAuthMode.NONE);
            appInstance.setVisibility(ResourceVisibility.WORKSPACE);

            appInstanceService.create(appInstance);
        }

        return projectDeploymentId;
    }

    public void deleteProjectDeployments() {
        jdbcTemplate.update("DELETE FROM project_deployment");
    }

    public AppInstance getAppInstance(long appId, long projectDeploymentId) {
        return appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .orElseThrow();
    }

    public AppVersion publish(long appId, AppNeeds needs) {
        return publish(appId, needs, PROJECT_VERSION);
    }

    public AppVersion publish(long appId, AppNeeds needs, int projectVersion) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setNeeds(needs);
        appVersion.setProjectVersion(projectVersion);

        return appVersionService.create(appVersion);
    }
}
