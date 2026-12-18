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
import com.bytechef.cli.client.automation.model.ProjectWorkflowSummaryModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowVersionModel;
import com.bytechef.cli.client.automation.model.PublishProjectRequestModel;
import com.bytechef.cli.client.automation.model.PublishProjectResponseModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Overrides;
import com.bytechef.cli.core.config.ProfileResolver;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import com.bytechef.cli.core.skeleton.Skeleton;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        ProjectCodeWorkflowApi projectCodeWorkflowApi = AutomationClientFactory.projectCodeWorkflowApi(config);

        try {
            projectCodeWorkflowApi.deployProject(resolvedWorkspaceId, file, null, enable);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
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

        try {
            AutomationClientFactory.projectGitApi(config)
                .pullProjectFromGit(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        System.out.println("Project pulled from git.");
    }

    @Command(
        name = "automation project publish",
        description = "Publish the DEVELOPMENT project of a visual workflow directory and record the new DRAFT "
            + "versions. Exit 2 when a workflow changed in ByteChef since this checkout last applied or exported it.")
    public void publish(
        @Argument(
            index = 0, description = "The project directory, such as bytechef/workflows/orders.") String directory,
        @Option(longName = "description", description = "The description of the published version.") String description,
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
                    + " --workspace-id <id>' first.");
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

        PublishProjectRequestModel publishProjectRequestModel = new PublishProjectRequestModel();

        publishProjectRequestModel.setDescription(description);

        PublishProjectResponseModel publishProjectResponseModel;

        try {
            publishProjectResponseModel = AppCommandSupport.required(
                projectWorkflowApi.publishProject(projectId, null, publishProjectRequestModel),
                "the published project");
        } catch (ApiException exception) {
            throw AutomationWorkflowCommand.toConflictCliException(exception, "publishing project " + projectId);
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
