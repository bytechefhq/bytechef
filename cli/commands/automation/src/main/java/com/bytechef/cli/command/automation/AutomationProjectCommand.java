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

import com.bytechef.cli.client.automation.ApiException;
import com.bytechef.cli.client.automation.api.ProjectApi;
import com.bytechef.cli.client.automation.api.ProjectCodeWorkflowApi;
import com.bytechef.cli.client.automation.api.ProjectWorkflowApi;
import com.bytechef.cli.client.automation.model.ProjectBasicModel;
import com.bytechef.cli.client.automation.model.ProjectModel;
import com.bytechef.cli.client.automation.model.ProjectPullResultModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowSummaryModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowVersionModel;
import com.bytechef.cli.client.automation.model.PublishProjectRequestModel;
import com.bytechef.cli.client.automation.model.PublishProjectResponseModel;
import com.bytechef.cli.client.automationapp.model.AppCommitModel;
import com.bytechef.cli.client.automationapp.model.AppModel;
import com.bytechef.cli.client.automationapp.model.AppPublishReviewModel;
import com.bytechef.cli.client.automationapp.model.AppPublishReviewStateModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Overrides;
import com.bytechef.cli.core.config.ProfileResolver;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import com.bytechef.cli.core.skeleton.Skeleton;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * Commands for reading and deleting projects, deploying a code-based project, pulling a project from git and publishing
 * the project of a visual workflow directory via the public API.
 *
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationProjectCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private PrintStream out = System.out;
    private PrintStream err = System.err;

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The project file path is supplied by the CLI user on purpose.")
    @Command(name = "automation project deploy", description = "Deploy a code-based project.")
    public void deploy(
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "project-file", required = true) String projectFile,
        @Option(
            longName = "enable",
            description = "Make the published project live in the environment: create and enable its deployment, or "
                + "move the existing one to the published version and enable it.",
            defaultValue = "false") boolean enable,
        @Option(
            longName = "allow-outdated-content",
            description = "Deploy the last accepted version of each app that changed since it was accepted, and leave "
                + "the changes out: lists each one and acknowledges exactly those.",
            defaultValue = "false") boolean allowOutdatedContent,
        @Option(
            longName = "project-id",
            description = "The project the file defines, when its name cannot be read from the file. Only used to look "
                + "up the project's apps.") Long projectId,
        @Option(
            longName = "app-commit",
            description = "Set the git commit of the app linked in this directory, or of --app-id, before deploying. "
                + "DEVELOPMENT only. The app must be in the project the file defines.") String appCommit,
        @Option(
            longName = "app-ref",
            description = "The git branch or tag of --app-commit. The ref the app already has is kept when it is not "
                + "passed.") String appRef,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        File file = new File(projectFile);

        if (!file.exists()) {
            throw new CliException(1, "Project file not found: " + projectFile);
        }

        CliConfig config = resolve(profile, host, token, environment, workspaceId);

        long resolvedWorkspaceId = AppCommandSupport.requireWorkspaceId(config);

        String commitNote = setAppCommit(
            config, appId, appCommit, appRef, appModel -> checkAppProject(config, appModel, file));

        List<String> acknowledgedContentKeys;

        try {
            acknowledgedContentKeys = acknowledgedContentKeysOfFile(
                config, resolvedWorkspaceId, file, projectId, allowOutdatedContent);
        } catch (CliException exception) {
            throw AppCommandSupport.withNote(exception, commitNote);
        }

        ProjectCodeWorkflowApi projectCodeWorkflowApi = AutomationClientFactory.projectCodeWorkflowApi(config);

        try {
            projectCodeWorkflowApi.deployProject(resolvedWorkspaceId, file, null, enable, acknowledgedContentKeys);
        } catch (ApiException exception) {
            throw AppCommandSupport.withNote(AutomationClientFactory.toCliException(exception), commitNote);
        }

        System.out.println("Project deployed.");
    }

    @Command(
        name = "automation project init",
        description = "Write a JavaScript, Python or Java project skeleton to deploy with 'automation project deploy'.")
    public void projectInit(
        @Option(longName = "java", description = "write a Java Gradle project", defaultValue = "false") boolean java,
        @Option(longName = "js", description = "write a JavaScript file", defaultValue = "false") boolean javascript,
        @Option(longName = "name", shortName = 'n', description = "project name", required = true) String name,
        @Option(
            longName = "output-path", shortName = 'o', description = "where to write the generated files",
            required = true) String outputPath,
        @Option(longName = "python", description = "write a Python file", defaultValue = "false") boolean python,
        @Option(longName = "version", shortName = 'v', defaultValue = "1") int version) {

        List<Path> paths = Skeleton.writeCodeWorkflow(
            Skeleton.CodeWorkflow.PROJECT, Skeleton.language(java, javascript, python), name, outputPath, version);

        for (Path path : paths) {
            out.println(path);
        }
    }

    @Command(name = "automation project pull", description = "Pull a project from its git repository.")
    public void pull(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = resolve(profile, host, token, environment, null);
        ProjectPullResultModel projectPullResultModel;

        try {
            projectPullResultModel = AppCommandSupport.required(
                AutomationClientFactory.projectGitApi(config)
                    .pullProjectFromGit(id),
                "the result of the pull of project " + id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Project pulled from git.");

        List<String> publishBlockers = projectPullResultModel.getPublishBlockers();

        if (publishBlockers == null || publishBlockers.isEmpty()) {
            return;
        }

        for (String publishBlocker : publishBlockers) {
            err.println(publishBlocker + ".");
        }

        throw new CliException(
            2, "The pulled content was saved but not published. Accept or finish what is listed above, then publish.");
    }

    @Command(
        name = "automation project publish",
        description = "Publish the DEVELOPMENT project of a visual workflow directory and record the new DRAFT "
            + "versions. Exit 2 when a workflow changed in ByteChef since this checkout last applied or exported it.")
    public void publish(
        @Argument(
            index = 0, description = "The project directory, such as bytechef/workflows/orders.") String directory,
        @Option(longName = "description", description = "The description of the published version.") String description,
        @Option(
            longName = "allow-outdated-content",
            description = "Publish the last accepted version of each app that changed since it was accepted, and leave "
                + "the changes out: lists each one and acknowledges exactly those.",
            defaultValue = "false") boolean allowOutdatedContent,
        @Option(
            longName = "allow-missing-workflows",
            description = "Publish apps that need workflows and agents the version does not have: lists each app and "
                + "acknowledges exactly those.",
            defaultValue = "false") boolean allowMissingWorkflows,
        @Option(
            longName = "app-commit",
            description = "Set the git commit of the app linked in this directory, or of --app-id, before publishing. "
                + "DEVELOPMENT only. The app must be in the project.") String appCommit,
        @Option(
            longName = "app-ref",
            description = "The git branch or tag of --app-commit. The ref the app already has is kept when it is not "
                + "passed.") String appRef,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        AutomationWorkflowCommand.VisualProject visualProject = AutomationWorkflowCommand.openProject(
            directory, workingDirectory, config);
        WorkflowFiles.ProjectFile projectFile = visualProject.projectFile();
        Long projectId = projectFile.projectId();

        if (projectId == null) {
            throw new CliException(
                1, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " has no projectId, so there is nothing "
                    + "to publish. Run 'bytechef automation workflow apply " + visualProject.directoryArgument()
                    + " --project-id <id>' first, or with --workspace-id <id> to create a project.");
        }

        ProjectWorkflowApi projectWorkflowApi = AutomationClientFactory.projectWorkflowApi(config);
        List<ProjectWorkflowSummaryModel> drafts;

        try {
            drafts = projectWorkflowApi.getProjectWorkflows(projectId, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        int decisions = checkDrafts(visualProject, drafts == null ? List.of() : drafts);

        if (decisions > 0) {
            throw new CliException(
                2, "Nothing was published: " + decisions + " workflow file(s) need a human decision. See the lines "
                    + "above.");
        }

        String commitNote = setAppCommit(
            config, appId, appCommit, appRef, appModel -> checkAppProject(appModel, projectId));

        PublishProjectRequestModel publishProjectRequestModel = new PublishProjectRequestModel();

        publishProjectRequestModel.setDescription(description);

        try {
            publishProjectRequestModel.setAcknowledgedContentKeys(
                acknowledgedContentKeys(config, projectId, allowOutdatedContent, allowMissingWorkflows));
        } catch (CliException exception) {
            throw AppCommandSupport.withNote(exception, commitNote);
        }

        PublishProjectResponseModel publishProjectResponseModel;

        try {
            publishProjectResponseModel = AppCommandSupport.required(
                projectWorkflowApi.publishProject(projectId, null, publishProjectRequestModel),
                "the published project");
        } catch (ApiException exception) {
            String request = "publishing project " + projectId;

            if (commitNote.isEmpty()) {
                throw AutomationWorkflowCommand.toConflictCliException(exception, request);
            }

            if (exception.getCode() == 409) {
                throw AutomationWorkflowCommand.toConflictCliException(
                    exception, request, "Nothing was published." + commitNote);
            }

            throw AppCommandSupport.withNote(AutomationClientFactory.toCliException(exception), commitNote);
        }

        out.println("Published project " + projectId + " as version " + publishProjectResponseModel.getProjectVersion()
            + ".");

        WorkflowFiles.AppliedFile applied = visualProject.applied();
        List<ProjectWorkflowVersionModel> newDrafts = AppCommandSupport.required(
            publishProjectResponseModel.getWorkflows(), "the new DRAFT workflows of project " + projectId);

        for (ProjectWorkflowVersionModel newDraft : newDrafts) {
            String workflowUuid = AppCommandSupport.required(
                newDraft.getWorkflowUuid(), "the uuid of a new DRAFT workflow");
            int version = AppCommandSupport.required(
                newDraft.getVersion(), "the version of the new DRAFT of workflow " + workflowUuid);
            String workflowId = AppCommandSupport.required(
                newDraft.getWorkflowId(), "the id of the new DRAFT of workflow " + workflowUuid);
            String fileName = projectFile.fileNameOf(workflowUuid);
            String newDraftDescription = "workflow " + workflowUuid + " has the new DRAFT " + workflowId + " (version "
                + version + ")";

            if (fileName == null) {
                err.println(
                    "Notice: " + newDraftDescription + ", but no file in " + visualProject.directoryArgument()
                        + " tracks it; its version was not recorded.");

                continue;
            }

            applied = applied.withVersion(workflowUuid, workflowId, version);

            out.println(visualProject.display(fileName) + ": " + newDraftDescription + ".");
        }

        AutomationWorkflowCommand.writeApplied(visualProject, applied, err);
    }

    @Command(name = "automation project list", description = "List the projects of the workspace.")
    public void workspaceProjectList(
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        long resolvedWorkspaceId = AppCommandSupport.requireWorkspaceId(config);
        ProjectApi projectApi = AutomationClientFactory.projectApi(config);
        List<ProjectBasicModel> projects;

        try {
            projects = projectApi.getProjects(resolvedWorkspaceId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        new OutputRenderer(out).render(projects, output);
    }

    @Command(
        name = "automation project get",
        description = "Get a project by id, with its versions and the workflows of its draft version.")
    public void workspaceProjectGet(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectApi projectApi = AutomationClientFactory.projectApi(config);

        try {
            new OutputRenderer(out).renderJson(AppCommandSupport.required(projectApi.getProject(id), "project " + id));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "automation project delete",
        description = "Delete a project and its deployments in the environment of the API key. Refused while the "
            + "project is deployed to another environment.")
    public void workspaceProjectDelete(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectApi projectApi = AutomationClientFactory.projectApi(config);

        try {
            projectApi.deleteProject(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Project " + id + " deleted.");
    }

    void setWorkingDirectory(Path workingDirectory) {
        this.workingDirectory = workingDirectory;
    }

    void setOutput(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    private int checkDrafts(
        AutomationWorkflowCommand.VisualProject visualProject, List<ProjectWorkflowSummaryModel> drafts) {

        WorkflowFiles.ProjectFile projectFile = visualProject.projectFile();
        WorkflowFiles.AppliedFile applied = visualProject.applied();
        Map<String, ProjectWorkflowSummaryModel> draftsByUuid = new HashMap<>();
        int decisions = 0;

        for (ProjectWorkflowSummaryModel draft : drafts) {
            if (draft.getWorkflowUuid() != null && draft.getVersion() != null && draft.getWorkflowId() != null) {
                draftsByUuid.put(draft.getWorkflowUuid(), draft);
            }
        }

        for (Map.Entry<String, WorkflowFiles.WorkflowEntry> entry : projectFile.workflows()
            .entrySet()) {

            String fileName = entry.getKey();
            String display = visualProject.display(fileName);
            String workflowUuid = entry.getValue()
                .workflowUuid();

            if (workflowUuid == null || !draftsByUuid.containsKey(workflowUuid)) {
                err.println(
                    "Notice: " + display + " was never applied to project " + projectFile.projectId()
                        + (workflowUuid == null ? "" : " (it has no workflow " + workflowUuid + ")")
                        + "; publish does not include it.");

                continue;
            }

            WorkflowFiles.AppliedWorkflow appliedWorkflow = applied.recorded(workflowUuid);
            ProjectWorkflowSummaryModel draft = draftsByUuid.get(workflowUuid);
            int draftVersion = draft.getVersion();
            String draftWorkflowId = draft.getWorkflowId();
            String exportCommand = "'bytechef automation workflow export " + visualProject.directoryArgument()
                + " --file " + fileName;
            String applyCommand = "'bytechef automation workflow apply " + visualProject.directoryArgument()
                + " --file " + fileName + " --replace'";

            if (appliedWorkflow == null) {
                err.println(
                    display + ": this checkout never applied or exported workflow " + workflowUuid + " (version "
                        + draftVersion + " in ByteChef), so publishing would publish a version this repository may "
                        + "not have. Ask first, then take it with " + exportCommand + "', or overwrite it with "
                        + applyCommand + ", before publishing.");

                decisions++;
            } else if (!draftWorkflowId.equals(appliedWorkflow.workflowId())) {
                err.println(
                    display + ": project " + projectFile.projectId() + " was published in ByteChef since this "
                        + "checkout last applied or exported workflow " + workflowUuid + " (its DRAFT is now "
                        + draftWorkflowId + ", not " + appliedWorkflow.workflowId() + "), so publishing could "
                        + "publish an edit this repository does not have. Ask first, then take it with "
                        + exportCommand + " --overwrite', or overwrite it with " + applyCommand + ".");

                decisions++;
            } else if (appliedWorkflow.version() != draftVersion) {
                err.println(
                    display + ": workflow " + workflowUuid + " changed in ByteChef since version "
                        + appliedWorkflow.version()
                        + ", which this checkout last applied or exported (now " + draftVersion + "), so publishing "
                        + "would publish an edit this repository does not have. Ask first, then take it with "
                        + exportCommand + " --overwrite', or overwrite it with " + applyCommand + ".");

                decisions++;
            }
        }

        return decisions;
    }

    private List<String> acknowledgedContentKeysOfFile(
        CliConfig config, long workspaceId, File projectFile, Long projectId, boolean allowOutdatedContent) {

        Long reviewedProjectId = projectId;

        if (reviewedProjectId == null) {
            String projectName = readProjectName(projectFile);

            if (projectName == null) {
                String unreadable = "The project name in " + projectFile.getName() + " cannot be read, so ";

                if (allowOutdatedContent) {
                    throw new CliException(
                        1,
                        unreadable + "--allow-outdated-content cannot list the project's apps. Nothing was deployed. "
                            + "Pass --project-id <id>.");
                }

                err.println(
                    "Notice: " + unreadable + "apps that are left out of the version are not listed. Pass --project-id "
                        + "<id> to list them.");

                return List.of();
            }

            reviewedProjectId = findProjectId(config, workspaceId, projectName, allowOutdatedContent);
        }

        if (reviewedProjectId == null) {
            return List.of();
        }

        return acknowledgedContentKeys(config, reviewedProjectId, allowOutdatedContent, false);
    }

    private Long findProjectId(CliConfig config, long workspaceId, String projectName, boolean required) {
        List<ProjectBasicModel> projects;

        try {
            projects = AutomationClientFactory.projectApi(config)
                .getProjects(workspaceId);
        } catch (ApiException exception) {
            if (required) {
                throw AutomationClientFactory.toCliException(exception);
            }

            printReviewNotice(exception.getCode());

            return null;
        }

        for (ProjectBasicModel project : projects == null ? List.<ProjectBasicModel>of() : projects) {
            if (projectName.equalsIgnoreCase(project.getName())) {
                return project.getId();
            }
        }

        return null;
    }

    private List<String> acknowledgedContentKeys(
        CliConfig config, long projectId, boolean allowOutdatedContent, boolean allowMissingWorkflows) {

        List<AppPublishReviewModel> appPublishReviewModels;

        try {
            appPublishReviewModels = AutomationClientFactory.appApi(config)
                .getProjectAppPublishReview(projectId, null);
        } catch (com.bytechef.cli.client.automationapp.ApiException exception) {
            if (allowOutdatedContent || allowMissingWorkflows) {
                throw AutomationClientFactory.toCliException(exception);
            }

            printReviewNotice(exception.getCode());

            return List.of();
        }

        List<String> contentKeys = new ArrayList<>();

        for (AppPublishReviewModel appPublishReviewModel : appPublishReviewModels == null
            ? List.<AppPublishReviewModel>of() : appPublishReviewModels) {

            AppPublishReviewStateModel state = appPublishReviewModel.getState();
            String appLabel = "app " + appPublishReviewModel.getAppId() + " '" + appPublishReviewModel.getName() + "'";

            if (state == AppPublishReviewStateModel.LEFT_OUT) {
                err.println(
                    "Notice: " + appLabel + " is left out of the version, because no version of it was accepted yet.");

                continue;
            }

            String contentKey = appPublishReviewModel.getContentKey();
            boolean allowed = (state == AppPublishReviewStateModel.CHANGED && allowOutdatedContent) ||
                ((state == AppPublishReviewStateModel.WORKFLOW_MISSING ||
                    state == AppPublishReviewStateModel.AGENT_MISSING) && allowMissingWorkflows);

            if (!allowed || contentKey == null) {
                continue;
            }

            contentKeys.add(contentKey);

            String details = appPublishReviewModel.getDetails() == null
                ? "" : " (" + appPublishReviewModel.getDetails() + ")";

            if (state == AppPublishReviewStateModel.CHANGED) {
                out.println(
                    "Publishing the last accepted version of " + appLabel + ". The changes made since are left out"
                        + details + ".");

                if (Boolean.TRUE.equals(appPublishReviewModel.getNeedsAcceptedAfterSource())) {
                    err.println(
                        "Warning: the needs of " + appLabel + " were accepted after its screen, so its last accepted "
                            + "version may not fit together.");
                }
            } else {
                String missingNeed = state == AppPublishReviewStateModel.AGENT_MISSING ? "an agent" : "a workflow";

                out.println(
                    "Publishing " + appLabel + " although " + missingNeed + " it needs is missing" + details + ".");
            }
        }

        return contentKeys;
    }

    private void printReviewNotice(int status) {
        if (status != 404) {
            err.println(
                "Notice: the apps of the project could not be read"
                    + (status == 0 ? "" : " (HTTP " + status + ")")
                    + ", so apps that are left out of the version are not listed.");
        }
    }

    private String setAppCommit(
        CliConfig config, Long appId, String appCommit, String appRef, Consumer<AppModel> appProjectChecker) {

        if (appCommit == null) {
            if (appRef != null) {
                throw new CliException(1, "--app-ref needs --app-commit. Nothing was saved.");
            }

            return "";
        }

        if (config.environment() != Environment.DEVELOPMENT) {
            throw new CliException(
                1, "--app-commit works in DEVELOPMENT only, but the resolved environment is " + config.environment()
                    + ". Nothing was saved.");
        }

        long resolvedAppId = AppCommandSupport.locateApp(workingDirectory, appId, config)
            .appId();

        try {
            appProjectChecker.accept(
                AppCommandSupport.required(
                    AutomationClientFactory.appApi(config)
                        .getApp(resolvedAppId, null),
                    "app " + resolvedAppId));
        } catch (com.bytechef.cli.client.automationapp.ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.VIEW_PERMISSION);
        }

        AppCommitModel appCommitModel = AutomationAppNeedsCommand.setCommit(config, resolvedAppId, appRef, appCommit);

        out.println("Set the commit of app " + resolvedAppId + " to " + appCommitModel.getGitCommitSha() + ".");

        AutomationAppNeedsCommand.warnWithoutRef(err, resolvedAppId, appCommitModel);

        return " The commit of app " + resolvedAppId + " stays set to " + appCommitModel.getGitCommitSha() + ".";
    }

    private static void checkAppProject(AppModel appModel, long projectId) {
        if (!Long.valueOf(projectId)
            .equals(appModel.getProjectId())) {

            throw new CliException(
                1, "App " + appModel.getId() + " belongs to project " + appModel.getProjectId() + ", not to project "
                    + projectId + ". Nothing was saved.");
        }
    }

    private static void checkAppProject(CliConfig config, AppModel appModel, File projectFile) {
        if (!Objects.equals(appModel.getWorkspaceId(), config.workspaceId())) {
            throw new CliException(
                1, "App " + appModel.getId() + " is in workspace " + appModel.getWorkspaceId() + ", not in workspace "
                    + config.workspaceId() + ". Nothing was saved.");
        }

        String projectName = readProjectName(projectFile);
        String commitCommand = "'bytechef automation app commit set --app-id " + appModel.getId() + " --sha <sha>'";

        if (projectName == null) {
            throw new CliException(
                1,
                "The project name in " + projectFile.getName() + " cannot be read, so --app-commit cannot check that "
                    + "app " + appModel.getId() + " is in that project. Nothing was saved. Run " + commitCommand
                    + " first, then deploy without --app-commit.");
        }

        long projectId = AppCommandSupport.required(
            appModel.getProjectId(), "the project of app " + appModel.getId());
        ProjectModel projectModel;

        try {
            projectModel = AppCommandSupport.required(
                AutomationClientFactory.projectApi(config)
                    .getProject(projectId),
                "project " + projectId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        if (!projectName.equalsIgnoreCase(projectModel.getName())) {
            throw new CliException(
                1, "App " + appModel.getId() + " is in project '" + projectModel.getName() + "', but "
                    + projectFile.getName() + " seems to define project '" + projectName + "'. Nothing was saved. If "
                    + "it is the same project, run " + commitCommand + " first, then deploy without --app-commit.");
        }
    }

    private static String readProjectName(File projectFile) {
        try {
            return ProjectNameReader.read(projectFile.getName(), Files.readString(projectFile.toPath()))
                .orElse(null);
        } catch (IOException exception) {
            return null;
        }
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }

    private CliConfig resolve(String profile, String host, String token, String environment, Long workspaceId) {
        return new ProfileResolver(configPath, environmentVariables).resolve(
            new Overrides(
                host, token, Environment.parse(environment, "--environment"), workspaceId, profile));
    }
}
