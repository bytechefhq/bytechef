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

import com.bytechef.cli.client.automation.model.ProjectBasicModel;
import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.model.AppHostingTargetModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceModel;
import com.bytechef.cli.client.automationapp.model.AppModel;
import com.bytechef.cli.client.automationapp.model.AppPreviewModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Overrides;
import com.bytechef.cli.core.config.ProfileResolver;
import com.bytechef.cli.core.error.CliException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What every app command shares: the profile resolution (DEVELOPMENT-only for commands that change an app), finding the
 * app instance through {@code .bytechef/app.json}, and locating the env file in the app directory.
 *
 * @author Ivica Cardic
 */
final class AppCommandSupport {

    static final String MANAGE_PERMISSION = "APP_MANAGE";

    private AppCommandSupport() {
    }

    static CliConfig resolve(
        Path configPath, Map<String, String> environmentVariables, String profile, String host, String token,
        String environment, Long workspaceId) {

        Environment environmentOverride = Environment.parse(environment, "--environment");
        ProfileResolver profileResolver = new ProfileResolver(configPath, environmentVariables);

        return profileResolver.resolve(new Overrides(host, token, environmentOverride, workspaceId, profile));
    }

    static CliConfig resolveDevelopment(
        Path configPath, Map<String, String> environmentVariables, String profile, String host, String token,
        String environment, Long workspaceId) {

        CliConfig config = resolve(configPath, environmentVariables, profile, host, token, environment, workspaceId);

        if (config.environment() != Environment.DEVELOPMENT) {
            throw new CliException(
                1, "This command changes an app and runs in DEVELOPMENT only, but the resolved environment is "
                    + config.environment()
                    + ". Use a DEVELOPMENT profile with an automation API key created in DEVELOPMENT (bytechef "
                    + "configure --profile dev --environment DEVELOPMENT --token <key> --host <url> --workspace-id "
                    + "<id>), then pass --profile dev.");
        }

        return config;
    }

    static long requireWorkspaceId(CliConfig config) {
        Long workspaceId = config.workspaceId();

        if (workspaceId == null) {
            throw new CliException(
                4, "No workspace configured. Pass --workspace-id or store one with 'bytechef configure "
                    + "--workspace-id <id>'.");
        }

        return workspaceId;
    }

    static List<ProjectBasicModel> getProjects(CliConfig config, long workspaceId) {
        try {
            List<ProjectBasicModel> projectBasicModels = AutomationClientFactory.projectApi(config)
                .getProjects(workspaceId);

            return projectBasicModels == null ? List.of() : projectBasicModels;
        } catch (com.bytechef.cli.client.automation.ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
    }

    static List<ProjectBasicModel> getProjectsNamed(CliConfig config, long workspaceId, String name) {
        return getProjects(config, workspaceId)
            .stream()
            .filter(projectBasicModel -> name.equalsIgnoreCase(projectBasicModel.getName()))
            .toList();
    }

    static void refuseExistingAppLink(Path workingDirectory) {
        Optional<Path> appDirectory = AppLinkFile.findAppDirectory(workingDirectory);

        if (appDirectory.isPresent()) {
            throw new CliException(
                1, AppLinkFile.pathIn(appDirectory.get()) + " already links " + appDirectory.get() + " to an app. "
                    + "One directory holds one app: run 'bytechef automation app status' to see it, or run this "
                    + "command in a directory outside it.");
        }
    }

    static AppLocation locateApp(Path workingDirectory, Long appId, CliConfig config) {
        Optional<Path> appDirectory = AppLinkFile.findAppDirectory(workingDirectory);

        if (appDirectory.isEmpty()) {
            if (appId == null) {
                throw new CliException(
                    1, "No .bytechef/app.json in " + workingDirectory + " or any parent directory. Pass --app-id, "
                        + "or run 'bytechef automation app link --app-id <id>' in the app's directory.");
            }

            return new AppLocation(appId, workingDirectory, null, null, null);
        }

        AppLink appLink = readAppLink(appDirectory.get());

        if (appId != null && appId.longValue() != appLink.id()) {
            return new AppLocation(appId, workingDirectory, appLink.id(), null, appLink.instanceId());
        }

        List<String> differences = profileDifferences(appLink, config);

        if (!differences.isEmpty()) {
            if (appId != null) {
                return new AppLocation(appId, workingDirectory, appLink.id(), null, appLink.instanceId());
            }

            throw new CliException(
                1, AppLinkFile.pathIn(appDirectory.get()) + " was written for another ByteChef target: "
                    + String.join(", ", differences) + ". Use the profile the app was created with, or pass "
                    + "--app-id.");
        }

        return new AppLocation(
            appLink.id(), appDirectory.get(), appLink.id(), appLink.instanceId(), appLink.instanceId());
    }

    static long resolveDeployedInstanceId(
        AppLocation appLocation, Long projectDeploymentId, Long requestedInstanceId, CliConfig config) {

        if (projectDeploymentId != null || requestedInstanceId != null) {
            return toInstanceId(
                getNamedInstance(appLocation.appId(), projectDeploymentId, requestedInstanceId, config),
                appLocation.appId());
        }

        long appId = appLocation.appId();
        Long linkedInstanceId = appLocation.isLinked() ? appLocation.instanceId() : null;
        AppModel appModel;

        try {
            appModel = required(
                AutomationClientFactory.appApi(config)
                    .getApp(appId, null),
                "app " + appId);
        } catch (ApiException exception) {
            if (linkedInstanceId != null && isNotReadable(exception)) {
                Optional<AppInstanceModel> linkedInstance = fetchInstance(appId, linkedInstanceId, config)
                    .filter(appInstanceModel -> appInstanceModel.getProjectDeploymentId() != null);

                if (linkedInstance.isPresent()) {
                    return linkedInstanceId;
                }
            }

            throw toViewException(exception, config);
        }

        List<AppInstanceModel> instances = instancesIn(appModel, config.environment());

        if (findInstance(instances, linkedInstanceId).isPresent()) {
            return linkedInstanceId;
        }

        return toInstanceId(chooseInstance(instances, appId, config), appId);
    }

    static long resolveShownInstanceId(
        AppLocation appLocation, Long projectDeploymentId, Long requestedInstanceId, CliConfig config) {

        boolean named = projectDeploymentId != null || requestedInstanceId != null;

        if (!named && appLocation.isLinked()) {
            return appLocation.instanceId();
        }

        if (!named && config.environment() != Environment.DEVELOPMENT) {
            return resolveDeployedInstanceId(appLocation, null, null, config);
        }

        return toInstanceId(
            getPreviewOrNamedInstance(appLocation.appId(), projectDeploymentId, requestedInstanceId, config),
            appLocation.appId());
    }

    static AppInstanceModel getPreviewOrNamedInstance(
        long appId, Long projectDeploymentId, Long requestedInstanceId, CliConfig config) {

        AppInstanceModel appInstanceModel = projectDeploymentId == null && requestedInstanceId == null
            ? getPreviewInstance(appId, config)
            : getNamedInstance(appId, projectDeploymentId, requestedInstanceId, config);

        Long workspaceId = config.workspaceId();

        if (workspaceId != null && !workspaceId.equals(appInstanceModel.getWorkspaceId())) {
            throw new CliException(
                1, "App " + appId + " is in workspace " + appInstanceModel.getWorkspaceId() + ", but the profile names "
                    + "workspace " + workspaceId + ". Pass --workspace-id " + appInstanceModel.getWorkspaceId()
                    + " or another profile.");
        }

        return appInstanceModel;
    }

    private static AppInstanceModel getNamedInstance(
        long appId, Long projectDeploymentId, Long requestedInstanceId, CliConfig config) {

        if (projectDeploymentId == null) {
            return getRequestedInstance(appId, requestedInstanceId, config);
        }

        if (requestedInstanceId != null) {
            throw new CliException(1, "Pass either --project-deployment or --instance-id, not both.");
        }

        List<AppInstanceModel> appInstanceModels;

        try {
            appInstanceModels = required(
                AutomationClientFactory.appInstanceApi(config)
                    .getProjectDeploymentApps(projectDeploymentId, null),
                "the apps of project deployment " + projectDeploymentId);
        } catch (ApiException exception) {
            throw toViewException(exception, config);
        }

        for (AppInstanceModel appInstanceModel : appInstanceModels) {
            if (Long.valueOf(appId)
                .equals(appInstanceModel.getAppId())) {

                return appInstanceModel;
            }
        }

        throw new CliException(
            1, "Project deployment " + projectDeploymentId + " has no instance of app " + appId + " in "
                + config.environment() + ". The deployment's version may not have the app: publish the project "
                + "with the app and move the deployment to that version.");
    }

    private static AppInstanceModel getPreviewInstance(long appId, CliConfig config) {
        try {
            AppPreviewModel appPreviewModel = required(
                AutomationClientFactory.appPreviewApi(config)
                    .getAppPreview(appId, null),
                "the preview of app " + appId);

            return required(appPreviewModel.getAppInstance(), "the preview of app " + appId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), MANAGE_PERMISSION);
        }
    }

    private static AppInstanceModel getRequestedInstance(long appId, long requestedInstanceId, CliConfig config) {
        List<AppInstanceModel> instances;

        try {
            AppModel appModel = required(
                AutomationClientFactory.appApi(config)
                    .getApp(appId, null),
                "app " + appId);

            instances = instancesIn(appModel, config.environment());
        } catch (ApiException exception) {
            if (isNotReadable(exception)) {
                return fetchInstance(appId, requestedInstanceId, config)
                    .orElseThrow(() -> toViewException(exception, config));
            }

            throw toViewException(exception, config);
        }

        Optional<AppInstanceModel> deployedInstance = findInstance(instances, requestedInstanceId);

        if (deployedInstance.isPresent()) {
            return deployedInstance.get();
        }

        return fetchInstance(appId, requestedInstanceId, config)
            .orElseThrow(() -> noInstanceException(appId, requestedInstanceId, instances, config));
    }

    private static Optional<AppInstanceModel> fetchInstance(long appId, long instanceId, CliConfig config) {
        AppInstanceModel appInstanceModel;

        try {
            appInstanceModel = AutomationClientFactory.appInstanceApi(config)
                .getAppInstance(instanceId, null);
        } catch (ApiException exception) {
            if (isNotReadable(exception)) {
                return Optional.empty();
            }

            throw toViewException(exception, config);
        }

        if (appInstanceModel == null) {
            return Optional.empty();
        }

        Environment environment = config.environment();

        if (!Long.valueOf(appId)
            .equals(appInstanceModel.getAppId()) ||
            !environment.name()
                .equals(valueOf(appInstanceModel.getEnvironment()))) {

            throw noInstanceException(appId, instanceId, List.of(), config);
        }

        return Optional.of(appInstanceModel);
    }

    private static AppInstanceModel chooseInstance(List<AppInstanceModel> instances, long appId, CliConfig config) {
        Environment environment = config.environment();
        Long configWorkspaceId = config.workspaceId();

        List<AppInstanceModel> candidates = instances.stream()
            .filter(appInstanceModel -> configWorkspaceId == null ||
                configWorkspaceId.equals(appInstanceModel.getWorkspaceId()))
            .toList();

        String scope = environment + (configWorkspaceId == null ? "" : " in workspace " + configWorkspaceId);

        if (candidates.isEmpty()) {
            throw new CliException(
                1, "App " + appId + " has no instance in " + scope + ". Publish its project and deploy it there first."
                    + (environment == Environment.DEVELOPMENT
                        ? " The app's preview has no URL, no deployment settings and no releases." : ""));
        }

        if (candidates.size() > 1) {
            throw new CliException(
                1, "App " + appId + " has several instances in " + scope + " (" + describeInstances(candidates)
                    + "). Pass --project-deployment with the deployment, or --instance-id with one of them.");
        }

        return candidates.getFirst();
    }

    static AppHostingTargetModel parseHostingTarget(String hostingTarget) {
        try {
            return AppHostingTargetModel.fromValue(hostingTarget);
        } catch (IllegalArgumentException exception) {
            throw new CliException(1,
                "Unknown --hosting-target '" + hostingTarget + "'. Use VERCEL, SELF_HOSTED or BYTECHEF.");
        }
    }

    static CliException toCreateException(ApiException exception) {
        return AutomationClientFactory.toCliException(exception, AutomationClientFactory.MANAGE_APPS_FORBIDDEN_HINT);
    }

    static AutomationAppInstanceCommand.AppInstanceSummary toInstanceSummary(AppInstanceModel appInstanceModel) {
        return new AutomationAppInstanceCommand.AppInstanceSummary(
            appInstanceModel.getId(), appInstanceModel.getName(), valueOf(appInstanceModel.getEnvironment()),
            appInstanceModel.getWorkspaceId(), appInstanceModel.getEnabled(),
            valueOf(appInstanceModel.getUserAuthMode()), appInstanceModel.getUrl());
    }

    static List<AutomationAppInstanceCommand.AppInstanceSummary> toInstanceSummaries(
        List<AppInstanceModel> appInstanceModels) {

        return nullToEmptyInstances(appInstanceModels).stream()
            .map(AppCommandSupport::toInstanceSummary)
            .toList();
    }

    @SuppressFBWarnings(
        value = {
            "PATH_TRAVERSAL_IN", "PATH_TRAVERSAL_OUT"
        }, justification = "The env file path is chosen by the CLI user on purpose.")
    static Path resolveEnvFile(Path appDirectory, String envFile) {
        Path resolvedPath = appDirectory.resolve(envFile);

        Path absolutePath = resolvedPath.toAbsolutePath();

        Path envFilePath = absolutePath.normalize();
        Path directory = envFilePath.getParent();

        if (Files.isSymbolicLink(envFilePath)) {
            throw new CliException(
                1, "The env file " + envFilePath + " is a symbolic link, which the CLI will not write through. Point "
                    + "--env-file at the real file or replace the link with a regular file.");
        }

        if (directory == null || !Files.isDirectory(directory)) {
            throw new CliException(
                1, "The directory of the env file " + envFilePath + " does not exist. Create it, or pass --env-file "
                    + "with a path in an existing directory.");
        }

        if (Files.isDirectory(envFilePath)) {
            throw new CliException(
                1, "The env file " + envFilePath + " is a directory. Pass --env-file with the path of a file.");
        }

        if (!Files.isWritable(directory) || Files.exists(envFilePath) && !Files.isWritable(envFilePath)) {
            throw new CliException(
                1, "The env file " + envFilePath + " cannot be written: check the permissions of the file and of its "
                    + "directory, or pass --env-file with a path you can write.");
        }

        return envFilePath;
    }

    static void warnWhenNotGitIgnored(Path envFile, PrintStream err) {
        if (EnvFile.gitIgnoreStatus(envFile) == EnvFile.GitIgnoreStatus.NOT_IGNORED) {
            err.println(
                "Warning: " + envFile + " is not git-ignored. Add it to .gitignore so the app key is never "
                    + "committed.");
        }
    }

    static String normalizeHost(String host) {
        return ProfileResolver.normalizeHost(host);
    }

    static <T> T required(T value, String description) {
        if (value == null) {
            throw new CliException(1, "ByteChef returned an empty response for " + description + ".");
        }

        return value;
    }

    static String valueOf(Object value) {
        return value == null ? null : value.toString();
    }

    static List<String> nullToEmpty(List<String> values) {
        return values == null ? List.of() : values;
    }

    static CliException withNote(CliException exception, String note) {
        return new CliException(exception.exitCode(), exception.getMessage() + note);
    }

    private static List<AppInstanceModel> nullToEmptyInstances(List<AppInstanceModel> appInstanceModels) {
        return appInstanceModels == null ? List.of() : appInstanceModels;
    }

    private static String describeInstances(List<AppInstanceModel> candidates) {
        List<String> descriptions = new ArrayList<>();

        for (AppInstanceModel candidate : candidates) {
            descriptions.add("instance " + candidate.getId() + " " + candidate.getName());
        }

        return String.join(", ", descriptions);
    }

    private static AppLink readAppLink(Path appDirectory) {
        try {
            return AppLinkFile.read(appDirectory);
        } catch (IOException exception) {
            throw new CliException(1, exception.getMessage());
        }
    }

    private static List<String> profileDifferences(AppLink appLink, CliConfig config) {
        List<String> differences = new ArrayList<>();

        if (!normalizeHost(appLink.host()).equals(normalizeHost(config.host()))) {
            differences.add("host " + appLink.host() + " (profile: " + config.host() + ")");
        }

        Environment environment = config.environment();

        if (!environment.name()
            .equals(appLink.environment())) {

            differences.add("environment " + appLink.environment() + " (profile: " + environment + ")");
        }

        Long workspaceId = config.workspaceId();

        if (workspaceId != null && workspaceId.longValue() != appLink.workspaceId()) {
            differences.add("workspace " + appLink.workspaceId() + " (profile: " + workspaceId + ")");
        }

        return differences;
    }

    private static List<AppInstanceModel> instancesIn(AppModel appModel, Environment environment) {
        List<AppInstanceModel> instances = new ArrayList<>();

        for (AppInstanceModel appInstanceModel : nullToEmptyInstances(appModel.getInstances())) {
            if (environment.name()
                .equals(valueOf(appInstanceModel.getEnvironment()))) {

                instances.add(appInstanceModel);
            }
        }

        return instances;
    }

    private static Optional<AppInstanceModel> findInstance(List<AppInstanceModel> instances, Long instanceId) {
        return instances.stream()
            .filter(appInstanceModel -> instanceId != null && instanceId.equals(appInstanceModel.getId()))
            .findFirst();
    }

    private static boolean isNotReadable(ApiException exception) {
        return exception.getCode() == 403 || exception.getCode() == 404;
    }

    private static CliException noInstanceException(
        long appId, long instanceId, List<AppInstanceModel> instances, CliConfig config) {

        Environment environment = config.environment();
        String known = instances.isEmpty() ? "" : " Its instances in " + environment + ": "
            + describeInstances(instances) + ".";

        return new CliException(
            1, "App " + appId + " has no instance " + instanceId + " in " + environment + "." + known);
    }

    private static long toInstanceId(AppInstanceModel appInstanceModel, long appId) {
        return required(appInstanceModel.getId(), "the id of the instance of app " + appId);
    }

    private static CliException toViewException(ApiException exception, CliConfig config) {
        return AutomationClientFactory.toCliException(
            exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
    }

    /**
     * Where the app was found. {@code linkedAppId} is the id in the {@code .bytechef/app.json} above the working
     * directory, or null when there is none; it differs from {@code appId} when {@code --app-id} names another app.
     * {@code instanceId} is the instance of that file, set only when the file's app is the one addressed.
     */
    record AppLocation(long appId, Path appDirectory, Long linkedAppId, Long instanceId, Long linkedInstanceId) {

        boolean isLinked() {
            return linkedAppId != null && linkedAppId.longValue() == appId && instanceId != null;
        }
    }
}
