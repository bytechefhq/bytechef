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

import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.api.AppInstanceApi;
import com.bytechef.cli.client.automationapp.model.AppInstanceDeploymentSettingsUpdateModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceUpdateModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * Lists the instances of an app, and updates the URL and the deployment settings of the instance a project deployment
 * has, in every environment. The app's preview has neither.
 *
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationAppInstanceCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private PrintStream out = System.out;

    @Command(
        name = "automation app instance list",
        description = "List the app's instances in the environment of the profile with their sign-in mode.")
    public void instanceList(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        AppInstanceApi appInstanceApi = AutomationClientFactory.appInstanceApi(config);
        List<AppInstanceSummary> appInstanceSummaries;

        try {
            appInstanceSummaries = AppCommandSupport.toInstanceSummaries(
                AppCommandSupport.required(
                    appInstanceApi.getAppInstances(appLocation.appId(), null),
                    "the instances of app " + appLocation.appId()));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
        }

        OutputRenderer outputRenderer = new OutputRenderer(out);

        if ("table".equalsIgnoreCase(output)) {
            if (appInstanceSummaries.isEmpty()) {
                outputRenderer.message("(no results)");
            } else {
                renderInstancesTable(outputRenderer, appInstanceSummaries);
            }
        } else {
            outputRenderer.renderJson(appInstanceSummaries);
        }
    }

    @Command(
        name = "automation app instance update",
        description = "Set the URL of the app in a project deployment, in any environment. The URL is where the app "
            + "runs; sign-in registers its callback from it. The app's preview has no URL.")
    public void instanceUpdate(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(
            longName = "url", required = true,
            description = "Where the app runs, for example https://my-app.example.com.") String url,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);

        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        long appInstanceId = AppCommandSupport.resolveDeployedInstanceId(
            appLocation, projectDeploymentId, instanceId, config);
        AppInstanceUpdateModel appInstanceUpdateModel = new AppInstanceUpdateModel();

        appInstanceUpdateModel.setUrl(url);

        AppInstanceModel appInstanceModel;

        try {
            appInstanceModel = AppCommandSupport.required(
                AutomationClientFactory.appInstanceApi(config)
                    .updateAppInstance(appInstanceId, appInstanceUpdateModel, null),
                "the updated app instance");
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AppCommandSupport.MANAGE_PERMISSION);
        }

        new OutputRenderer(out).render(AppCommandSupport.toInstanceSummary(appInstanceModel), output);
    }

    @Command(
        name = "automation app instance deployment-settings set",
        description = "Set the connection and the provider settings the app in a project deployment is released with, in "
            + "any environment. The settings replace the stored ones; repeat --setting for each.")
    public void deploymentSettingsSet(
        CommandContext commandContext,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(
            longName = "connection-id", required = true,
            description = "The connection of the hosting provider to deploy with.") Long connectionId,
        @Option(
            longName = "setting",
            description = "A provider setting as key=value, for example teamId=team_1. Repeat it for each setting.") String setting,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        List<String> settings = commandContext.parsedInput()
            .options()
            .stream()
            .filter(commandOption -> "setting".equals(commandOption.longName()))
            .map(CommandOption::value)
            .filter(Objects::nonNull)
            .toList();

        deploymentSettingsSet(
            settings, appId, projectDeploymentId, instanceId, connectionId, profile, host, token, environment, output);
    }

    @Command(
        name = "automation app instance deployment-settings clear",
        description = "Remove the connection and the provider settings the app in a project deployment is released with, "
            + "in any environment. ByteChef cannot release it until they are set again.")
    public void deploymentSettingsClear(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        AppInstanceDeploymentSettingsUpdateModel appInstanceDeploymentSettingsUpdateModel =
            new AppInstanceDeploymentSettingsUpdateModel();

        appInstanceDeploymentSettingsUpdateModel.setSettings(new LinkedHashMap<>());

        updateDeploymentSettings(
            config, appId, projectDeploymentId, instanceId, appInstanceDeploymentSettingsUpdateModel, output);
    }

    @Command(
        name = "automation app instance deployment-settings get",
        description = "Show the connection and the provider settings the app in a project deployment is released with, "
            + "in any environment.")
    public void deploymentSettingsGet(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        long appInstanceId = AppCommandSupport.resolveDeployedInstanceId(
            appLocation, projectDeploymentId, instanceId, config);
        AppInstanceModel appInstanceModel;

        try {
            appInstanceModel = AppCommandSupport.required(
                AutomationClientFactory.appInstanceApi(config)
                    .getAppInstance(appInstanceId, null),
                "app instance " + appInstanceId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
        }

        new OutputRenderer(out).render(toDeploymentSettingsResult(appInstanceModel), output);
    }

    void deploymentSettingsSet(
        List<String> settings, Long appId, Long projectDeploymentId, Long instanceId, Long connectionId,
        String profile, String host, String token, String environment, String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);

        if (connectionId == null) {
            throw new CliException(1, "--connection-id is required.");
        }

        AppInstanceDeploymentSettingsUpdateModel appInstanceDeploymentSettingsUpdateModel =
            new AppInstanceDeploymentSettingsUpdateModel();

        appInstanceDeploymentSettingsUpdateModel.setConnectionId(connectionId);
        appInstanceDeploymentSettingsUpdateModel.setSettings(parseSettings(settings));

        updateDeploymentSettings(
            config, appId, projectDeploymentId, instanceId, appInstanceDeploymentSettingsUpdateModel, output);
    }

    static void renderInstancesTable(OutputRenderer outputRenderer, List<AppInstanceSummary> appInstanceSummaries) {
        List<List<String>> rows = new ArrayList<>();

        for (AppInstanceSummary appInstanceSummary : appInstanceSummaries) {
            rows.add(
                List.of(
                    cell(appInstanceSummary.id()), cell(appInstanceSummary.name()),
                    cell(appInstanceSummary.environment()), cell(appInstanceSummary.workspaceId()),
                    cell(appInstanceSummary.enabled()), cell(appInstanceSummary.userAuthMode()),
                    cell(appInstanceSummary.url())));
        }

        outputRenderer.renderTable(
            List.of("ID", "INSTANCE", "ENVIRONMENT", "WORKSPACE", "ENABLED", "SIGN-IN", "URL"), rows);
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

    void setOutput(PrintStream out) {
        this.out = out;
    }

    private void updateDeploymentSettings(
        CliConfig config, Long appId, Long projectDeploymentId, Long instanceId,
        AppInstanceDeploymentSettingsUpdateModel appInstanceDeploymentSettingsUpdateModel, String output) {

        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        long appInstanceId = AppCommandSupport.resolveDeployedInstanceId(
            appLocation, projectDeploymentId, instanceId, config);
        AppInstanceModel appInstanceModel;

        try {
            appInstanceModel = AppCommandSupport.required(
                AutomationClientFactory.appInstanceApi(config)
                    .updateAppInstanceDeploymentSettings(appInstanceId, appInstanceDeploymentSettingsUpdateModel, null),
                "the updated app instance");
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AppCommandSupport.MANAGE_PERMISSION);
        }

        new OutputRenderer(out).render(toDeploymentSettingsResult(appInstanceModel), output);
    }

    private static Map<String, String> parseSettings(List<String> settings) {
        Map<String, String> parsedSettings = new LinkedHashMap<>();

        for (String setting : settings) {
            int separatorIndex = setting.indexOf('=');
            String key = separatorIndex < 0 ? "" : setting.substring(0, separatorIndex)
                .strip();

            if (key.isEmpty()) {
                throw new CliException(
                    1, "A --setting argument is not key=value with a non-blank key, for example --setting "
                        + "teamId=team_1. Its value is not shown.");
            }

            if (parsedSettings.containsKey(key)) {
                throw new CliException(1, "--setting gives '" + key + "' more than once; give each key once.");
            }

            parsedSettings.put(key, setting.substring(separatorIndex + 1));
        }

        return parsedSettings;
    }

    private static DeploymentSettingsResult toDeploymentSettingsResult(AppInstanceModel appInstanceModel) {
        Map<String, Object> deploymentSettings = appInstanceModel.getDeploymentSettings();

        return new DeploymentSettingsResult(
            appInstanceModel.getId(), AppCommandSupport.valueOf(appInstanceModel.getHostingTarget()),
            appInstanceModel.getDeploymentConnectionId(),
            deploymentSettings == null ? Map.of() : deploymentSettings);
    }

    private static String cell(Object value) {
        return value == null ? "" : value.toString();
    }

    public record DeploymentSettingsResult(
        Long instanceId, String hostingTarget, Long connectionId, Map<String, Object> settings) {

        public DeploymentSettingsResult {
            settings = Collections.unmodifiableMap(new LinkedHashMap<>(settings));
        }
    }

    public record AppInstanceSummary(
        Long id, String name, String environment, Long workspaceId, Boolean enabled, String userAuthMode, String url) {
    }
}
