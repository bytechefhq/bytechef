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

package com.bytechef.cli.command.automation;

import com.bytechef.cli.client.automation.model.CreateProjectRequestModel;
import com.bytechef.cli.client.automation.model.CreateProjectResponseModel;
import com.bytechef.cli.client.automation.model.ProjectBasicModel;
import com.bytechef.cli.client.automation.model.ProjectModel;
import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.api.AppAgentApi;
import com.bytechef.cli.client.automationapp.api.AppApi;
import com.bytechef.cli.client.automationapp.api.AppApiCollectionBindingApi;
import com.bytechef.cli.client.automationapp.api.AppInstanceApi;
import com.bytechef.cli.client.automationapp.api.AppWorkflowBindingApi;
import com.bytechef.cli.client.automationapp.model.AppAgentAbilitiesModel;
import com.bytechef.cli.client.automationapp.model.AppAgentModel;
import com.bytechef.cli.client.automationapp.model.AppAgentStateModel;
import com.bytechef.cli.client.automationapp.model.AppApiCollectionBindingModel;
import com.bytechef.cli.client.automationapp.model.AppBindableConnectionModel;
import com.bytechef.cli.client.automationapp.model.AppBindingModel;
import com.bytechef.cli.client.automationapp.model.AppHostingTargetModel;
import com.bytechef.cli.client.automationapp.model.AppInputModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceSecretKeyModel;
import com.bytechef.cli.client.automationapp.model.AppKindModel;
import com.bytechef.cli.client.automationapp.model.AppModel;
import com.bytechef.cli.client.automationapp.model.AppWorkflowBindingModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.http.HttpFailures;
import com.bytechef.cli.core.output.OutputRenderer;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationAppCommand {

    private static final String EXISTING_LINK_HINT =
        "Run 'bytechef automation app status' to see the linked app, or delete the file to link another app.";

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private PrintStream out = System.out;
    private PrintStream err = System.err;

    @Command(
        name = "automation app create",
        description = "Create an app in a project, in DEVELOPMENT, and the project when no project has that name. A "
            + "standalone app's preview key is printed once: store it, it is not shown again.")
    public void create(
        @Option(
            longName = "project", required = true,
            description = "The project's id, or its name in the workspace. A number is always an id.") String project,
        @Option(longName = "name", required = true) String name,
        @Option(longName = "description") String description,
        @Option(longName = "hosting-target", defaultValue = "VERCEL") String hostingTarget,
        @Option(
            longName = "env-file",
            description = "Write BYTECHEF_URL and the preview's BYTECHEF_APP_KEY to this file instead of printing the "
                + "key.") String envFile,
        @Option(
            longName = "overwrite",
            description = "With --env-file, replace the key of another app that the file already has, also in a "
                + "directory linked to another app.",
            defaultValue = "false") boolean overwrite,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);

        AppHostingTargetModel hostingTargetModel = AppCommandSupport.parseHostingTarget(hostingTarget);

        if (envFile != null && hostingTargetModel == AppHostingTargetModel.BYTECHEF) {
            throw new CliException(
                1, "--env-file does not work with --hosting-target BYTECHEF: ByteChef runs the app and gives it its "
                    + "key.");
        }

        Path envFilePath = envFile == null ? null : AppCommandSupport.resolveEnvFile(workingDirectory, envFile);

        if (envFilePath != null && !overwrite) {
            checkNoOtherApp(envFilePath);
        }

        AppKindModel appKindModel =
            hostingTargetModel == AppHostingTargetModel.BYTECHEF ? AppKindModel.BYTECHEF : AppKindModel.STANDALONE;
        ProjectReference projectReference = resolveProject(config, project);
        long projectId = projectReference.id();
        String createdProject = projectReference.created()
            ? " Project " + projectId + " '" + project.trim() + "' was created." : "";

        AppInputModel appInputModel = new AppInputModel();

        appInputModel.setName(name);
        appInputModel.setDescription(description);
        appInputModel.setKind(appKindModel);

        long createdAppId;

        try {
            createdAppId = createApp(config, projectId, appInputModel);
        } catch (CliException exception) {
            throw AppCommandSupport.withNote(
                exception,
                createdProject.isEmpty()
                    ? "" : createdProject + " Pass --project " + projectId + " when you run the command again.");
        }

        Long previewInstanceId = null;
        String secretKey = null;

        if (appKindModel == AppKindModel.STANDALONE) {
            try {
                AppInstanceSecretKeyModel appInstanceSecretKeyModel = rotatePreviewKey(config, createdAppId);
                AppInstanceModel appInstanceModel = appInstanceSecretKeyModel.getAppInstance();

                previewInstanceId = appInstanceModel == null ? null : appInstanceModel.getId();
                secretKey = AppCommandSupport.required(
                    appInstanceSecretKeyModel.getSecretKey(), "the preview key of app " + createdAppId);

                if (envFilePath != null) {
                    writeEnvFile(config, envFilePath, secretKey, "The key of the preview was created", "");

                    secretKey = null;
                }
            } catch (CliException exception) {
                throw AppCommandSupport.withNote(
                    exception,
                    createdProject + " App " + createdAppId + " '" + name + "' was created, so do not create it again. "
                        + "Get a key for its preview with 'bytechef automation app key rotate --app-id " + createdAppId
                        + " --preview" + (envFile == null ? "" : " --env-file " + envFile) + "'.");
            }
        }

        new OutputRenderer(out).render(
            new AppCreatedResult(
                createdAppId, name, projectId, appKindModel.getValue(), previewInstanceId, secretKey,
                envFilePath == null ? null : envFilePath.toString()),
            output);

        String passedFlags = (workspaceId == null ? "" : " --workspace-id " + workspaceId)
            + (profile == null ? "" : " --profile " + profile) + (host == null ? "" : " --host " + host)
            + (environment == null ? "" : " --environment " + environment);

        err.println(
            "The app is in project " + projectId + "."
                + toNextStep(config, projectReference, createdAppId, passedFlags, token != null));
    }

    @Command(
        name = "automation app link",
        description = "Write .bytechef/app.json for the app's preview in the current directory, in DEVELOPMENT; no key. "
            + "--project-deployment or --instance-id links the app of a project deployment instead.")
    public void link(
        @Option(longName = "app-id", required = true) Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);

        AppCommandSupport.refuseExistingAppLink(workingDirectory);

        AppInstanceModel appInstanceModel = AppCommandSupport.getPreviewOrNamedInstance(
            appId, projectDeploymentId, instanceId, config);
        long linkedInstanceId =
            AppCommandSupport.required(appInstanceModel.getId(), "the id of the instance of app " + appId);
        long instanceWorkspaceId = AppCommandSupport.required(
            appInstanceModel.getWorkspaceId(), "the workspace of the instance of app " + appId);

        AppLink appLink = new AppLink(
            appId, appInstanceModel.getUuid(), linkedInstanceId, instanceWorkspaceId,
            Environment.DEVELOPMENT.name(),
            AppCommandSupport.normalizeHost(config.host()));

        try {
            AppLinkFile.write(workingDirectory, appLink);
        } catch (FileAlreadyExistsException exception) {
            throw new CliException(1, AppLinkFile.pathIn(workingDirectory) + " already exists. " + EXISTING_LINK_HINT);
        } catch (IOException exception) {
            throw new CliException(
                1, "Could not write " + AppLinkFile.pathIn(workingDirectory) + ": " + exception.getMessage());
        }

        new OutputRenderer(out).render(appLink, output);
    }

    @Command(
        name = "automation app list",
        description = "List the workspace's apps with their instances in the environment of the profile.")
    public void appList(
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        long resolvedWorkspaceId = AppCommandSupport.requireWorkspaceId(config);
        AppApi appApi = AutomationClientFactory.appApi(config);

        try {
            new OutputRenderer(out).render(appApi.getApps(resolvedWorkspaceId, null), output);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
        }
    }

    @Command(
        name = "automation app status",
        description = "Show the app's deployed instances with their sign-in mode, and the connections, workflows, "
            + "agents, data tables and API collections of one instance with their availability: in DEVELOPMENT the "
            + "preview, unless --project-deployment or --instance-id names another.")
    public void status(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        long resolvedAppId = appLocation.appId();
        AppApi appApi = AutomationClientFactory.appApi(config);
        long resolvedInstanceId = AppCommandSupport.resolveShownInstanceId(
            appLocation, projectDeploymentId, instanceId, config);
        AppInstanceApi appInstanceApi = AutomationClientFactory.appInstanceApi(config);
        AppAgentApi appAgentApi = AutomationClientFactory.appAgentApi(config);
        AppWorkflowBindingApi appWorkflowBindingApi = AutomationClientFactory.appWorkflowBindingApi(config);
        AppApiCollectionBindingApi appApiCollectionBindingApi =
            AutomationClientFactory.appApiCollectionBindingApi(config);
        AppStatusResult appStatusResult;

        try {
            AppModel appModel = AppCommandSupport.required(appApi.getApp(resolvedAppId, null), "app " + resolvedAppId);
            AppInstanceModel appInstanceModel = AppCommandSupport.required(
                appInstanceApi.getAppInstance(resolvedInstanceId, null), "app instance " + resolvedInstanceId);
            Map<Long, Integer> componentVersions = componentVersions(appInstanceApi, resolvedInstanceId, err);

            List<ConnectionBindingStatus> connections = AppCommandSupport
                .required(appInstanceApi.getAppInstanceBindings(resolvedInstanceId, null), "the connection bindings")
                .stream()
                .map(appBindingModel -> toConnectionBindingStatus(appBindingModel, componentVersions))
                .toList();
            List<WorkflowBindingStatus> workflows = AppCommandSupport.required(
                appWorkflowBindingApi.getAppInstanceWorkflowBindings(resolvedInstanceId, null), "the workflow bindings")
                .stream()
                .map(AutomationAppCommand::toWorkflowBindingStatus)
                .toList();

            List<AgentStatus> agents = AppCommandSupport.required(
                appAgentApi.getAppInstanceAgents(resolvedInstanceId, null), "the agents")
                .stream()
                .filter(appAgentModel -> !Boolean.TRUE.equals(appAgentModel.getUsedAsWorkflow()))
                .map(AutomationAppCommand::toAgentStatus)
                .toList();

            List<ApiCollectionBindingStatus> apiCollections = AppCommandSupport.required(
                appApiCollectionBindingApi.getAppInstanceApiCollectionBindings(resolvedInstanceId, null),
                "the API collection bindings")
                .stream()
                .map(AutomationAppCommand::toApiCollectionBindingStatus)
                .toList();

            appStatusResult = new AppStatusResult(
                toAppSummary(appModel, appInstanceModel),
                AppCommandSupport.toInstanceSummaries(appModel.getInstances()),
                connections, workflows, agents, apiCollections,
                AppTableStatuses.read(config, resolvedAppId, appInstanceModel, err));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
        }

        if ("table".equalsIgnoreCase(output)) {
            renderStatusTable(appStatusResult);
        } else {
            new OutputRenderer(out).renderJson(appStatusResult);
        }
    }

    @Command(
        name = "automation app key rotate",
        description = "Rotate the key of the app's preview (--preview, DEVELOPMENT) or of the app in a project "
            + "deployment (--project-deployment, any environment) and print the new key once, or write it to "
            + "--env-file without printing it.")
    public void keyRotate(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "preview", defaultValue = "false") boolean preview,
        @Option(
            longName = "env-file",
            description = "Write BYTECHEF_URL and BYTECHEF_APP_KEY to this file instead of printing the key.") String envFile,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        if (preview == (projectDeploymentId != null)) {
            throw new CliException(1, "Pass either --preview or --project-deployment <id>.");
        }

        CliConfig config = preview
            ? AppCommandSupport.resolveDevelopment(
                configPath, environmentVariables, profile, host, token, environment, workspaceId)
            : AppCommandSupport.resolve(
                configPath, environmentVariables, profile, host, token, environment, workspaceId);
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        Path envFilePath =
            envFile == null ? null : AppCommandSupport.resolveEnvFile(appLocation.appDirectory(), envFile);
        AppInstanceSecretKeyModel appInstanceSecretKeyModel;

        if (preview) {
            appInstanceSecretKeyModel = rotatePreviewKey(config, appLocation.appId());
        } else {
            long instanceId = AppCommandSupport.resolveDeployedInstanceId(
                appLocation, projectDeploymentId, null, config);

            try {
                appInstanceSecretKeyModel = AppCommandSupport.required(
                    AutomationClientFactory.appInstanceApi(config)
                        .rotateAppInstanceSecretKey(instanceId, null),
                    "the rotated key");
            } catch (ApiException exception) {
                if (exception.getCode() == 0 && !HttpFailures.isUnreachable(exception)) {
                    throw new CliException(
                        1, "ByteChef gave no usable reply to rotating the key of app " + appLocation.appId()
                            + " in project deployment " + projectDeploymentId + ". The key may already be rotated: "
                            + "run 'bytechef automation app key rotate --app-id " + appLocation.appId()
                            + " --project-deployment " + projectDeploymentId + "' again.");
                }

                throw AutomationClientFactory.toCliException(
                    exception, AutomationClientFactory.MANAGE_APPS_FORBIDDEN_HINT);
            }
        }

        AppInstanceModel appInstanceModel = appInstanceSecretKeyModel.getAppInstance();
        Long instanceId = appInstanceModel == null ? null : appInstanceModel.getId();
        String secretKey = AppCommandSupport.required(appInstanceSecretKeyModel.getSecretKey(), "the rotated key");

        if (envFilePath != null) {
            writeEnvFile(
                config, envFilePath, secretKey, "The key of app " + appLocation.appId() + " was rotated",
                " The previous key no longer works: run the command again.");

            new OutputRenderer(out).render(
                new AppKeyRotatedResult(appLocation.appId(), instanceId, null, envFilePath.toString()), output);

            return;
        }

        new OutputRenderer(out).render(
            new AppKeyRotatedResult(appLocation.appId(), instanceId, secretKey, null), output);
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }

    void setWorkingDirectory(Path workingDirectory) {
        this.workingDirectory = workingDirectory;
    }

    void setOutput(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    private static Map<Long, Integer> componentVersions(
        AppInstanceApi appInstanceApi, long instanceId, PrintStream err) throws ApiException {

        Map<Long, Integer> componentVersions = new HashMap<>();

        try {
            for (AppBindableConnectionModel connection : AppCommandSupport.required(
                appInstanceApi.getAppInstanceBindableConnections(instanceId, null, null),
                "the bindable connections")) {
                componentVersions.put(connection.getId(), connection.getComponentVersion());
            }
        } catch (ApiException exception) {
            if (exception.getCode() != 403) {
                throw exception;
            }

            err.println(
                "Notice: connection versions are not shown: your role may not list the connections the instance "
                    + "can bind (HTTP 403).");
        }

        return componentVersions;
    }

    private static AppSummary toAppSummary(AppModel appModel, AppInstanceModel appInstanceModel) {
        return new AppSummary(
            appModel.getId(), appModel.getName(), AppCommandSupport.valueOf(appModel.getStatus()),
            appInstanceModel.getId(), appInstanceModel.getUuid(), appInstanceModel.getEnabled(),
            AppCommandSupport.valueOf(appInstanceModel.getEnvironment()), appInstanceModel.getWorkspaceId(),
            appInstanceModel.getUrl(), AppCommandSupport.valueOf(appInstanceModel.getUserAuthMode()));
    }

    private static ConnectionBindingStatus toConnectionBindingStatus(
        AppBindingModel appBindingModel, Map<Long, Integer> componentVersions) {

        return new ConnectionBindingStatus(
            appBindingModel.getBindingKey(), appBindingModel.getConnectionId(), appBindingModel.getConnectionName(),
            appBindingModel.getComponentName(), componentVersions.get(appBindingModel.getConnectionId()),
            AppCommandSupport.nullToEmpty(appBindingModel.getActionNames()),
            AppCommandSupport.nullToEmpty(appBindingModel.getToolNames()),
            Boolean.TRUE.equals(appBindingModel.getProxyEnabled()),
            AppCommandSupport.nullToEmpty(appBindingModel.getProxyAllowedMethods()));
    }

    private static AgentStatus toAgentStatus(AppAgentModel appAgentModel) {
        AppAgentAbilitiesModel abilities = AppCommandSupport.required(
            appAgentModel.getAbilities(), "what the agent " + appAgentModel.getKey() + " can do");

        AppAgentStateModel state = abilities.getState();

        return new AgentStatus(
            appAgentModel.getKey(), abilities.getLabel(), appAgentModel.getProjectDeploymentId(),
            appAgentModel.getWorkflowUuid(),
            state == AppAgentStateModel.HIDDEN || state == AppAgentStateModel.UNREADABLE
                ? null : state == AppAgentStateModel.AVAILABLE);
    }

    private static WorkflowBindingStatus toWorkflowBindingStatus(AppWorkflowBindingModel appWorkflowBindingModel) {
        return new WorkflowBindingStatus(
            appWorkflowBindingModel.getWorkflowKey(), appWorkflowBindingModel.getProjectDeploymentId(),
            appWorkflowBindingModel.getProjectDeploymentName(), appWorkflowBindingModel.getWorkflowUuid(),
            appWorkflowBindingModel.getWorkflowName(), Boolean.TRUE.equals(appWorkflowBindingModel.getAvailable()));
    }

    private static String toAvailabilityCell(Boolean available) {
        if (available == null) {
            return "not shown";
        }

        return available ? "yes" : "no";
    }

    private static ApiCollectionBindingStatus toApiCollectionBindingStatus(
        AppApiCollectionBindingModel appApiCollectionBindingModel) {

        return new ApiCollectionBindingStatus(
            appApiCollectionBindingModel.getApiCollectionId(), appApiCollectionBindingModel.getName(),
            "v" + appApiCollectionBindingModel.getCollectionVersion() + "/"
                + appApiCollectionBindingModel.getContextPath(),
            appApiCollectionBindingModel.getProjectName(),
            Boolean.TRUE.equals(appApiCollectionBindingModel.getAvailable()));
    }

    private static String cell(Object value) {
        return value == null ? "" : value.toString();
    }

    private void renderStatusTable(AppStatusResult appStatusResult) {
        OutputRenderer outputRenderer = new OutputRenderer(out);
        AppSummary appSummary = appStatusResult.app();

        outputRenderer.message(
            "App " + appSummary.id() + " " + appSummary.name() + ", instance " + appSummary.instanceId() + " ("
                + (Boolean.TRUE.equals(appSummary.instanceEnabled()) ? "on" : "off") + ", " + appSummary.environment()
                + ", sign-in "
                + cell(appSummary.userAuthMode()) + ")");
        outputRenderer.message("");
        outputRenderer.message("Instances");

        if (appStatusResult.instances()
            .isEmpty()) {

            outputRenderer.message("(none)");
        } else {
            AutomationAppInstanceCommand.renderInstancesTable(outputRenderer, appStatusResult.instances());
        }

        outputRenderer.message("");
        outputRenderer.message("Connections");

        if (appStatusResult.connections()
            .isEmpty()) {

            outputRenderer.message("(none)");
        } else {
            List<List<String>> rows = new ArrayList<>();

            for (ConnectionBindingStatus connection : appStatusResult.connections()) {
                rows.add(
                    List.of(
                        cell(connection.bindingKey()),
                        cell(connection.connectionId()) + " " + cell(connection.connectionName()),
                        cell(connection.componentName()),
                        connection.componentVersion() == null ? "none" : cell(connection.componentVersion()),
                        String.join(",", connection.actions()), String.join(",", connection.tools()),
                        connection.proxyEnabled() ? String.join(",", connection.proxyMethods()) : "off"));
            }

            outputRenderer.renderTable(
                List.of("BINDING KEY", "CONNECTION", "COMPONENT", "VERSION", "ACTIONS", "TOOLS", "PROXY"), rows);
        }

        outputRenderer.message("");
        outputRenderer.message("Workflows");

        if (appStatusResult.workflows()
            .isEmpty()) {

            outputRenderer.message("(none)");
        } else {
            List<List<String>> rows = new ArrayList<>();

            for (WorkflowBindingStatus workflow : appStatusResult.workflows()) {
                rows.add(
                    List.of(
                        cell(workflow.workflowKey()), cell(workflow.projectDeploymentId()),
                        cell(workflow.workflowName()), cell(workflow.workflowUuid()),
                        workflow.available() ? "yes" : "no"));
            }

            outputRenderer.renderTable(
                List.of("WORKFLOW KEY", "DEPLOYMENT", "WORKFLOW", "WORKFLOW UUID", "AVAILABLE"), rows);
        }

        outputRenderer.message("");
        outputRenderer.message("Agents");

        renderAgents(outputRenderer, appStatusResult.agents());

        outputRenderer.message("");
        outputRenderer.message("Data tables");

        renderDataTables(outputRenderer, appStatusResult.tables());

        outputRenderer.message("");
        outputRenderer.message("API collections");

        if (appStatusResult.apiCollections()
            .isEmpty()) {

            outputRenderer.message("(none)");

            return;
        }

        List<List<String>> apiCollectionRows = new ArrayList<>();

        for (ApiCollectionBindingStatus apiCollection : appStatusResult.apiCollections()) {
            apiCollectionRows.add(
                List.of(
                    cell(apiCollection.apiCollectionId()), cell(apiCollection.name()), cell(apiCollection.path()),
                    cell(apiCollection.projectName()), apiCollection.available() ? "yes" : "no"));
        }

        outputRenderer.renderTable(List.of("ID", "API COLLECTION", "PATH", "PROJECT", "AVAILABLE"), apiCollectionRows);
    }

    private static void renderAgents(OutputRenderer outputRenderer, List<AgentStatus> agents) {
        if (agents.isEmpty()) {
            outputRenderer.message("(none)");

            return;
        }

        List<List<String>> rows = new ArrayList<>();

        for (AgentStatus agent : agents) {
            rows.add(
                List.of(
                    cell(agent.key()), cell(agent.projectDeploymentId()), cell(agent.label()),
                    cell(agent.workflowUuid()), toAvailabilityCell(agent.available())));
        }

        outputRenderer.renderTable(
            List.of("AGENT KEY", "DEPLOYMENT", "AGENT", "WORKFLOW UUID", "AVAILABLE"), rows);
    }

    private static void renderDataTables(
        OutputRenderer outputRenderer, List<AppTableStatuses.DataTableStatus> tables) {

        if (tables == null) {
            outputRenderer.message("(not shown)");

            return;
        }

        if (tables.isEmpty()) {
            outputRenderer.message("(none)");

            return;
        }

        List<List<String>> rows = new ArrayList<>();
        List<String> remarks = new ArrayList<>();

        for (AppTableStatuses.DataTableStatus table : tables) {
            String dataTable = cell(table.dataTableId()) + " " + cell(table.dataTableName());

            rows.add(
                List.of(cell(table.key()), cell(table.tableName()), dataTable.trim(), toFilledText(table)));

            if (table.problem() != null) {
                remarks.add("Problem: table '" + table.key() + "': " + table.problem());
            }

            for (String warning : table.warnings()) {
                remarks.add("Warning: table '" + table.key() + "': " + warning);
            }
        }

        outputRenderer.renderTable(List.of("TABLE KEY", "NEEDS", "DATA TABLE", "FILLED"), rows);

        remarks.forEach(outputRenderer::message);
    }

    private static String toFilledText(AppTableStatuses.DataTableStatus table) {
        if (!table.filled()) {
            return "no";
        }

        return table.checked() ? "yes" : "not checked";
    }

    private static long createApp(CliConfig config, long projectId, AppInputModel appInputModel) {
        AppApi appApi = AutomationClientFactory.appApi(config);

        try {
            AppModel appModel = AppCommandSupport.required(
                appApi.createApp(projectId, appInputModel, null), "the created app");

            return AppCommandSupport.required(appModel.getId(), "the created app id");
        } catch (ApiException exception) {
            if (exception.getCode() == 0 && !HttpFailures.isUnreachable(exception)) {
                throw new CliException(
                    1, "ByteChef gave no usable reply to the create request. The request may have reached ByteChef: "
                        + "run 'bytechef automation app list' before retrying.");
            }

            throw AppCommandSupport.toCreateException(exception);
        }
    }

    private void checkNoOtherApp(Path envFilePath) {
        String next =
            " Nothing was created. Run the command in the new app's directory, pass another --env-file, or pass "
                + "--overwrite to replace the key.";

        try {
            if (EnvFile.hasAppKey(envFilePath)) {
                throw new CliException(
                    1, envFilePath + " already has a " + EnvFile.BYTECHEF_APP_KEY + ", which a new app would replace."
                        + next);
            }
        } catch (IOException exception) {
            throw new CliException(1, "Cannot read " + envFilePath + ": " + exception.getMessage() + "." + next);
        }

        Optional<Path> linkedDirectory = AppLinkFile.findAppDirectory(workingDirectory);

        if (linkedDirectory.isPresent()) {
            throw new CliException(
                1, AppLinkFile.pathIn(linkedDirectory.get()) + " links this directory to another app." + next);
        }
    }

    private void writeEnvFile(
        CliConfig config, Path envFilePath, String secretKey, String outcome, String nextStep) {

        try {
            EnvFile.writeBytechefValues(envFilePath, AppCommandSupport.normalizeHost(config.host()), secretKey);
        } catch (IOException | IllegalArgumentException exception) {
            throw new CliException(
                1, outcome + ", but " + envFilePath + " could not be written (" + exception.getMessage() + ")."
                    + nextStep);
        }

        AppCommandSupport.warnWhenNotGitIgnored(envFilePath, err);
    }

    private static AppInstanceSecretKeyModel rotatePreviewKey(CliConfig config, long appId) {
        try {
            return AppCommandSupport.required(
                AutomationClientFactory.appPreviewApi(config)
                    .rotateAppPreviewSecretKey(appId, null),
                "the preview key of app " + appId);
        } catch (ApiException exception) {
            if (exception.getCode() == 0 && !HttpFailures.isUnreachable(exception)) {
                throw new CliException(
                    1, "ByteChef gave no usable reply to rotating the preview key of app " + appId + ". The key may "
                        + "already be rotated: run 'bytechef automation app key rotate --app-id " + appId
                        + " --preview' again.");
            }

            throw AutomationClientFactory.toCliException(
                exception, AutomationClientFactory.MANAGE_APPS_FORBIDDEN_HINT);
        }
    }

    private static String toNextStep(
        CliConfig config, ProjectReference projectReference, long appId, String passedFlags, boolean tokenPassed) {

        Optional<Boolean> codeWorkflow = projectReference.codeWorkflow() == null
            ? readCodeWorkflow(config, projectReference.id()) : Optional.of(projectReference.codeWorkflow());

        if (codeWorkflow.isEmpty()) {
            return "";
        }

        String nextStep = codeWorkflow.get()
            ? " Its workflows are code workflows: deploy its file with 'bytechef automation project deploy "
                + "--project-file <file> --app-id " + appId + " --app-commit <sha>" + passedFlags + "'."
            : " Apply the project's visual workflow files with 'bytechef automation workflow apply "
                + "bytechef/workflows/<project> --project-id " + projectReference.id() + passedFlags + "'.";

        return tokenPassed ? nextStep + " Pass --token again, or use a profile." : nextStep;
    }

    private static Optional<Boolean> readCodeWorkflow(CliConfig config, long projectId) {
        try {
            ProjectModel projectModel = AutomationClientFactory.projectApi(config)
                .getProject(projectId);

            return Optional.ofNullable(projectModel)
                .map(ProjectModel::getCodeWorkflow);
        } catch (com.bytechef.cli.client.automation.ApiException exception) {
            return Optional.empty();
        }
    }

    private static ProjectReference resolveProject(CliConfig config, String project) {
        String trimmedProject = project.trim();

        if (trimmedProject.matches("\\d+")) {
            try {
                return new ProjectReference(Long.parseLong(trimmedProject), false, null);
            } catch (NumberFormatException exception) {
                throw new CliException(
                    1, "--project " + trimmedProject + " is not a project id: the number is too large. Run 'bytechef "
                        + "automation project list' for the ids.");
            }
        }

        long workspaceId = AppCommandSupport.requireWorkspaceId(config);
        List<ProjectBasicModel> projectBasicModels = AppCommandSupport.getProjectsNamed(
            config, workspaceId, trimmedProject);
        List<Long> projectIds = projectBasicModels.stream()
            .map(projectBasicModel -> AppCommandSupport.required(
                projectBasicModel.getId(), "the id of project " + trimmedProject))
            .toList();

        if (projectIds.size() > 1) {
            throw new CliException(
                1, "Workspace " + workspaceId + " has several projects named '" + trimmedProject + "' ("
                    + String.join(
                        ", ",
                        projectIds.stream()
                            .map(String::valueOf)
                            .toList())
                    + "). Pass --project with the id of one of them.");
        }

        if (!projectIds.isEmpty()) {
            ProjectBasicModel projectBasicModel = projectBasicModels.getFirst();

            return new ProjectReference(projectIds.getFirst(), false, projectBasicModel.getCodeWorkflow());
        }

        CreateProjectRequestModel createProjectRequestModel = new CreateProjectRequestModel();

        createProjectRequestModel.setName(trimmedProject);
        createProjectRequestModel.setWorkspaceId(workspaceId);

        try {
            CreateProjectResponseModel createProjectResponseModel = AppCommandSupport.required(
                AutomationClientFactory.projectWorkflowApi(config)
                    .createProject(createProjectRequestModel, null),
                "the created project");

            return new ProjectReference(
                AppCommandSupport.required(
                    createProjectResponseModel.getProjectId(), "the id of the created project"),
                true, false);
        } catch (com.bytechef.cli.client.automation.ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
    }

    public record AgentStatus(
        String key, String label, Long projectDeploymentId, String workflowUuid, Boolean available) {
    }

    public record AppCreatedResult(
        long id, String name, long projectId, String kind, Long previewInstanceId, String secretKey,
        String envFile) {
    }

    public record AppKeyRotatedResult(long id, Long instanceId, String secretKey, String envFile) {
    }

    public record AppStatusResult(
        AppSummary app, List<AutomationAppInstanceCommand.AppInstanceSummary> instances,
        List<ConnectionBindingStatus> connections, List<WorkflowBindingStatus> workflows, List<AgentStatus> agents,
        List<ApiCollectionBindingStatus> apiCollections, List<AppTableStatuses.DataTableStatus> tables) {

        public AppStatusResult {
            instances = List.copyOf(instances);
            connections = List.copyOf(connections);
            workflows = List.copyOf(workflows);
            agents = List.copyOf(agents);
            apiCollections = List.copyOf(apiCollections);
            tables = tables == null ? null : List.copyOf(tables);
        }
    }

    public record ApiCollectionBindingStatus(
        Long apiCollectionId, String name, String path, String projectName, boolean available) {
    }

    public record AppSummary(
        Long id, String name, String status, Long instanceId, String uuid, Boolean instanceEnabled, String environment,
        Long workspaceId, String url, String userAuthMode) {
    }

    public record ConnectionBindingStatus(
        String bindingKey, Long connectionId, String connectionName, String componentName, Integer componentVersion,
        List<String> actions, List<String> tools, boolean proxyEnabled, List<String> proxyMethods) {

        public ConnectionBindingStatus {
            actions = List.copyOf(actions);
            tools = List.copyOf(tools);
            proxyMethods = List.copyOf(proxyMethods);
        }
    }

    public record WorkflowBindingStatus(
        String workflowKey, Long projectDeploymentId, String projectDeploymentName, String workflowUuid,
        String workflowName, boolean available) {
    }

    private record ProjectReference(long id, boolean created, Boolean codeWorkflow) {
    }
}
