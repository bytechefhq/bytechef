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
import com.bytechef.cli.client.automationapp.api.AppReleaseApi;
import com.bytechef.cli.client.automationapp.model.AppDeploymentModel;
import com.bytechef.cli.client.automationapp.model.AppDeploymentStatusModel;
import com.bytechef.cli.client.automationapp.model.AppReleaseRecordInputModel;
import com.bytechef.cli.client.automationapp.model.AppVersionModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationAppReleaseCommand {

    static final String DEPLOY_PERMISSION = "APP_DEPLOY";
    static final String VIEW_PERMISSION = "APP_VIEW";

    private static final Set<AppDeploymentStatusModel> IN_PROGRESS_STATUSES = Set.of(
        AppDeploymentStatusModel.QUEUED, AppDeploymentStatusModel.BUILDING);

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private PrintStream err = System.err;
    private PrintStream out = System.out;

    @Command(
        name = "automation app release cancel",
        description = "Cancel a release of the app in a project deployment that is still in progress. Without "
            + "--release-id it cancels the one release in progress.")
    public void releaseCancel(
        @Option(longName = "release-id") Long releaseId,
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
        long appInstanceId = resolveInstanceId(appId, projectDeploymentId, instanceId, config);
        AppReleaseApi appReleaseApi = AutomationClientFactory.appReleaseApi(config);
        long canceledReleaseId = releaseId == null
            ? findReleaseInProgress(appReleaseApi, appInstanceId, config) : releaseId;
        AppDeploymentModel appDeploymentModel;

        try {
            appDeploymentModel = appReleaseApi.cancelAppInstanceRelease(appInstanceId, canceledReleaseId, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), DEPLOY_PERMISSION);
        }

        new OutputRenderer(out).render(
            toReleaseSummary(AppCommandSupport.required(appDeploymentModel, "the canceled release")), output);
    }

    @Command(
        name = "automation app release record",
        description = "Record that a commit of the app was released where you host it, for the app in a project "
            + "deployment.")
    public void releaseRecord(
        @Option(
            longName = "commit", required = true,
            description = "The git commit that was released. One other than the version's is recorded and shown.") String commit,
        @Option(
            longName = "url", description = "Where the released app is served, an http or https URL.") String url,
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
        long appInstanceId = resolveInstanceId(appId, projectDeploymentId, instanceId, config);
        AppReleaseRecordInputModel appReleaseRecordInputModel = new AppReleaseRecordInputModel();

        appReleaseRecordInputModel.setGitCommitSha(commit);
        appReleaseRecordInputModel.setUrl(url);

        AppDeploymentModel appDeploymentModel;

        try {
            appDeploymentModel = AutomationClientFactory.appReleaseApi(config)
                .recordAppInstanceRelease(appInstanceId, appReleaseRecordInputModel, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), DEPLOY_PERMISSION);
        }

        new OutputRenderer(out).render(
            toReleaseSummary(AppCommandSupport.required(appDeploymentModel, "the recorded release")), output);

        printCommitDifference(appDeploymentModel);
    }

    @Command(
        name = "automation app release retry",
        description = "Release the version the project deployment is on now again, on the app's connected host.")
    public void releaseRetry(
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
        long appInstanceId = resolveInstanceId(appId, projectDeploymentId, instanceId, config);
        AppDeploymentModel appDeploymentModel;

        try {
            appDeploymentModel = AutomationClientFactory.appReleaseApi(config)
                .retryAppInstanceRelease(appInstanceId, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), DEPLOY_PERMISSION);
        }

        new OutputRenderer(out).render(
            toReleaseSummary(AppCommandSupport.required(appDeploymentModel, "the started release")), output);

        if (appDeploymentModel.getStatus() == AppDeploymentStatusModel.FAILED) {
            String errorMessage = appDeploymentModel.getErrorMessage();

            throw new CliException(
                1, "The release failed at once" + (errorMessage == null ? "." : ": " + errorMessage));
        }
    }

    @Command(
        name = "automation app release list",
        description = "List the newest releases of the app in a project deployment, newest first.")
    public void releaseList(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "project-deployment") Long projectDeploymentId,
        @Option(longName = "instance-id") Long instanceId,
        @Option(
            longName = "limit",
            description = "The most to list, newest first, from 1 to 200. Defaults to 50.") Integer limit,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        long appInstanceId = resolveInstanceId(appId, projectDeploymentId, instanceId, config);
        List<AppDeploymentModel> appDeploymentModels;

        try {
            appDeploymentModels = AppCommandSupport.required(
                AutomationClientFactory.appReleaseApi(config)
                    .getAppInstanceReleases(appInstanceId, null, limit),
                "the releases of app instance " + appInstanceId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), VIEW_PERMISSION);
        }

        new OutputRenderer(out).render(
            appDeploymentModels.stream()
                .map(AutomationAppReleaseCommand::toReleaseSummary)
                .toList(),
            output);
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

    private void printCommitDifference(AppDeploymentModel appDeploymentModel) {
        AppVersionModel appVersionModel = appDeploymentModel.getAppVersion();
        String releasedCommit = appDeploymentModel.getGitCommitSha();
        String versionCommit = appVersionModel == null ? null : appVersionModel.getGitCommitSha();

        if (releasedCommit != null && versionCommit != null && !releasedCommit.equals(versionCommit)) {
            err.println(
                "Notice: commit " + releasedCommit + " was recorded, but version " + appVersionModel.getProjectVersion()
                    + " of the project was published with commit " + versionCommit + ".");
        }
    }

    private long resolveInstanceId(Long appId, Long projectDeploymentId, Long instanceId, CliConfig config) {
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);

        return AppCommandSupport.resolveDeployedInstanceId(
            appLocation, projectDeploymentId, instanceId, config);
    }

    private static long findReleaseInProgress(AppReleaseApi appReleaseApi, long appInstanceId, CliConfig config) {
        List<AppDeploymentModel> appDeploymentModels;

        try {
            appDeploymentModels = AppCommandSupport.required(
                appReleaseApi.getAppInstanceReleases(appInstanceId, null, null),
                "the releases of app instance " + appInstanceId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(), VIEW_PERMISSION);
        }

        List<Long> inProgressReleaseIds = appDeploymentModels.stream()
            .filter(appDeploymentModel -> IN_PROGRESS_STATUSES.contains(appDeploymentModel.getStatus()))
            .map(AppDeploymentModel::getId)
            .toList();

        if (inProgressReleaseIds.isEmpty()) {
            throw new CliException(3, "App instance " + appInstanceId + " has no release in progress to cancel.");
        }

        if (inProgressReleaseIds.size() > 1) {
            throw new CliException(
                1, "App instance " + appInstanceId + " has several releases in progress ("
                    + inProgressReleaseIds.stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining(", "))
                    + "). Pass --release-id to say which one to cancel.");
        }

        return inProgressReleaseIds.getFirst();
    }

    private static ReleaseSummary toReleaseSummary(AppDeploymentModel appDeploymentModel) {
        AppVersionModel appVersionModel = appDeploymentModel.getAppVersion();
        String commit = appDeploymentModel.getGitCommitSha();

        if (commit == null && appVersionModel != null) {
            commit = appVersionModel.getGitCommitSha();
        }

        return new ReleaseSummary(
            appDeploymentModel.getId(), appDeploymentModel.getAppInstanceId(),
            appVersionModel == null ? null : appVersionModel.getProjectVersion(), commit,
            AppCommandSupport.valueOf(appDeploymentModel.getStatus()),
            AppCommandSupport.valueOf(appDeploymentModel.getProvider()), appDeploymentModel.getUrl(),
            appDeploymentModel.getErrorMessage(), appDeploymentModel.getCurrent(), appDeploymentModel.getCreatedBy(),
            AppCommandSupport.valueOf(appDeploymentModel.getCreatedDate()),
            AppCommandSupport.valueOf(appDeploymentModel.getFinishedDate()));
    }

    public record ReleaseSummary(
        Long id, Long instanceId, Integer projectVersion, String commit, String status, String provider, String url,
        String errorMessage, Boolean current, String createdBy, String createdDate, String finishedDate) {
    }
}
