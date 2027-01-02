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
import com.bytechef.cli.client.automation.api.ProjectDeploymentApi;
import com.bytechef.cli.client.automation.api.ProjectWorkflowApi;
import com.bytechef.cli.client.automation.api.WorkflowApi;
import com.bytechef.cli.client.automation.model.ApplyProjectWorkflowDefinitionRequestModel;
import com.bytechef.cli.client.automation.model.ApplyProjectWorkflowDefinitionResponseModel;
import com.bytechef.cli.client.automation.model.CreateProjectRequestModel;
import com.bytechef.cli.client.automation.model.CreateProjectResponseModel;
import com.bytechef.cli.client.automation.model.CreateProjectWorkflowRequestModel;
import com.bytechef.cli.client.automation.model.ProjectBasicModel;
import com.bytechef.cli.client.automation.model.ProjectModel;
import com.bytechef.cli.client.automation.model.ProjectVersionModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowBasicModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowDefinitionModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowSummaryModel;
import com.bytechef.cli.client.automation.model.ProjectWorkflowVersionModel;
import com.bytechef.cli.client.automation.model.WorkflowKindModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.http.HttpFailures;
import com.bytechef.cli.core.output.OutputRenderer;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationWorkflowCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private PrintStream out = System.out;
    private PrintStream err = System.err;

    @Command(
        name = "automation workflow apply",
        description = "Apply the workflow files of a project directory to their DEVELOPMENT DRAFTs, creating the "
            + "project, unless --project-id names one, and the workflows on the first apply. Exit 1: a definition was "
            + "refused; exit 2: a human must decide.")
    public void apply(
        @Argument(
            index = 0, description = "The project directory, such as bytechef/workflows/orders.") String directory,
        @Option(longName = "file", description = "Apply only this workflow file of the directory.") String file,
        @Option(
            longName = "create-new",
            description = "Create the workflow of the file given with --file even when ByteChef has a leftover "
                + "workflow with the same label, or create it again when ByteChef no longer has it. Needs --file "
                + "when the directory holds more than one workflow file.",
            defaultValue = "false") boolean createNew,
        @Option(
            longName = "replace",
            description = "Overwrite the ByteChef version of the workflow of the file given with --file, discarding "
                + "the edits made to it in ByteChef: when this checkout never applied or exported it, and also "
                + "over a version conflict. Needs --file when the directory holds more than one workflow file.",
            defaultValue = "false") boolean replace,
        @Option(
            longName = "project-id",
            description = "Use this existing project of the workspace when project.json has no projectId, such as the "
                + "one 'automation app create' made, instead of creating one.") Long projectId,
        @Option(
            longName = "workspace-id",
            description = "The workspace of the project to create, or of --project-id, when project.json has no "
                + "projectId.") Long workspaceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        VisualProject visualProject = openProject(directory, workingDirectory, config);
        List<String> fileNames = file == null
            ? workflowFileNames(visualProject) : List.of(checkFileName(file, visualProject, true));
        WorkflowFiles.ProjectFile projectFile = visualProject.projectFile();

        if ((replace || createNew) && file == null && fileNames.size() > 1) {
            String flag = replace ? "--replace" : "--create-new";

            throw new CliException(
                1, flag + " acts on one workflow file, but " + visualProject.directoryArgument() + " holds "
                    + fileNames.size() + ". Pass --file with the file it is for, such as 'bytechef automation "
                    + "workflow apply " + visualProject.directoryArgument() + " --file " + fileNames.getFirst() + " "
                    + flag + "'.");
        }

        if (projectFile.projectId() == null && projectId == null && workspaceId == null) {
            throw new CliException(
                2, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " has no projectId. Pass --project-id <id> "
                    + "to use an existing project, such as the one 'bytechef automation app create' made. Without it "
                    + "apply creates the project '" + visualProject.projectName() + "': ask which workspace it "
                    + "belongs to, then rerun with --workspace-id <id>.");
        }

        if (projectFile.projectId() != null && projectId != null && !projectFile.projectId()
            .equals(projectId)) {

            throw new CliException(
                2, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " already has projectId "
                    + projectFile.projectId() + ", not " + projectId + ". Nothing was changed. Leave out --project-id "
                    + "to apply to project " + projectFile.projectId() + ", or ask which project the files belong to.");
        }

        ApplyRun applyRun = new ApplyRun(
            visualProject, AutomationClientFactory.projectWorkflowApi(config), config, createNew, replace);

        if (projectFile.projectId() == null) {
            if (projectId == null) {
                applyRun.createProject(workspaceId);
            } else {
                applyRun.useProject(projectId);
            }
        }

        if (fileNames.isEmpty()) {
            out.println("No workflow files in " + visualProject.directoryArgument() + ".");
        }

        List<String> decisions = new ArrayList<>();
        List<String> refusals = new ArrayList<>();
        boolean onlyNotFoundRefusals = true;

        for (String fileName : fileNames) {
            Outcome outcome;

            try {
                outcome = applyRun.applyFile(fileName);
            } catch (CliException cliException) {
                err.println(visualProject.display(fileName) + ": " + cliException.getMessage());

                outcome = switch (cliException.exitCode()) {
                    case 2 -> Outcome.DECISION;
                    case 3 -> Outcome.NOT_FOUND;
                    default -> Outcome.REFUSED;
                };
            }

            if (outcome == Outcome.DECISION) {
                decisions.add(fileName);
            } else if (outcome == Outcome.REFUSED || outcome == Outcome.NOT_FOUND) {
                refusals.add(fileName);

                if (outcome == Outcome.REFUSED) {
                    onlyNotFoundRefusals = false;
                }
            }
        }

        if (file == null) {
            applyRun.reportUntracked();
        }

        if (!decisions.isEmpty() || !refusals.isEmpty()) {
            int exitCode = onlyNotFoundRefusals ? 3 : 1;

            throw new CliException(decisions.isEmpty() ? exitCode : 2, notAppliedMessage(decisions, refusals));
        }
    }

    @Command(
        name = "automation workflow export",
        description = "Write a DEVELOPMENT DRAFT workflow's definition into its file and record its version. Refuses "
            + "to overwrite a file that differs from it without --overwrite (exit 2).")
    public void export(
        @Argument(
            index = 0, description = "The project directory, such as bytechef/workflows/orders.") String directory,
        @Option(
            longName = "file", required = true, description = "The workflow file, such as orders.json.") String file,
        @Option(
            longName = "overwrite", description = "Replace the file even when it differs from the ByteChef version.",
            defaultValue = "false") boolean overwrite,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        VisualProject visualProject = openProject(directory, workingDirectory, config);
        String fileName = checkFileName(file, visualProject, false);
        String display = visualProject.display(fileName);
        WorkflowFiles.ProjectFile projectFile = visualProject.projectFile();
        Long projectId = projectFile.projectId();

        if (projectId == null) {
            throw new CliException(
                1, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " has no projectId, so there is nothing "
                    + "to export. Run 'bytechef automation workflow apply " + visualProject.directoryArgument()
                    + " --project-id <id>' first, or with --workspace-id <id> to create a project.");
        }

        String workflowUuid = projectFile.workflow(fileName)
            .workflowUuid();

        if (workflowUuid == null) {
            throw new CliException(
                1, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " has no workflowUuid for " + fileName
                    + ". To export a ByteChef workflow into it, add \"" + fileName
                    + "\": {\"workflowUuid\": \"<uuid>\"} under workflows in project.json.");
        }

        ProjectWorkflowDefinitionModel projectWorkflowDefinitionModel;

        try {
            projectWorkflowDefinitionModel = AppCommandSupport.required(
                AutomationClientFactory.projectWorkflowApi(config)
                    .getProjectWorkflow(projectId, workflowUuid, null),
                "workflow " + workflowUuid);
        } catch (ApiException exception) {
            if (exception.getCode() == 404) {
                throw new CliException(
                    2, display + ": project " + projectId + " has no DRAFT workflow with uuid " + workflowUuid
                        + ". Nothing was written. Ask first: check workflowUuid for " + fileName + " in project.json, "
                        + "or create the workflow again with 'bytechef automation workflow apply "
                        + visualProject.directoryArgument() + " --file " + fileName + " --create-new'.");
            }

            throw AutomationClientFactory.toCliException(exception);
        }

        int version = AppCommandSupport.required(
            projectWorkflowDefinitionModel.getVersion(), "the version of workflow " + workflowUuid);
        String workflowId = AppCommandSupport.required(
            projectWorkflowDefinitionModel.getWorkflowId(), "the DRAFT id of workflow " + workflowUuid);
        JsonNode serverDefinition;

        try {
            serverDefinition = WorkflowFiles.parseJson(
                AppCommandSupport.required(
                    projectWorkflowDefinitionModel.getDefinition(), "the definition of workflow " + workflowUuid));
        } catch (IOException exception) {
            throw new CliException(
                1, "ByteChef returned a definition of workflow " + workflowUuid + " that is not JSON: "
                    + exception.getMessage() + ".");
        }

        Path workflowFile = visualProject.projectDirectory()
            .resolve(fileName);
        boolean unchanged = false;

        if (Files.exists(workflowFile)) {
            Optional<JsonNode> localDefinition = readLocalDefinition(workflowFile, display, overwrite);

            unchanged = localDefinition.isPresent() && serverDefinition.equals(localDefinition.get());

            if (!unchanged && !overwrite) {
                throw new CliException(
                    2, display + " differs from workflow " + workflowUuid + " in ByteChef (version " + version
                        + "), and exporting would overwrite it. Nothing was written. Ask first: apply or commit the "
                        + "file's changes, or rerun export with --overwrite to replace the file with the ByteChef "
                        + "version.");
            }
        }

        if (!unchanged) {
            try {
                WorkflowFiles.writeAtomically(workflowFile, WorkflowFiles.toJson(serverDefinition));
            } catch (IOException exception) {
                throw new CliException(1, "Could not write " + display + ": " + exception.getMessage());
            }
        }

        WorkflowFiles.AppliedFile applied = visualProject.applied()
            .withVersion(workflowUuid, workflowId, version);

        writeApplied(visualProject, applied, err);

        if (unchanged) {
            out.println(
                display + " already matches workflow " + workflowUuid + " (version " + version
                    + "); recorded the version in " + visualProject.appliedFile() + ".");
        } else {
            out.println("Exported workflow " + workflowUuid + " (version " + version + ") to " + display + ".");
        }
    }

    @Command(
        name = "automation workflow list", description = "List the workflows of a project's draft version.")
    public void projectWorkflowList(
        @Option(longName = "project-id", required = true) Long projectId,
        @Option(longName = "output", defaultValue = "json") String output,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectApi projectApi = AutomationClientFactory.projectApi(config);
        ProjectModel projectModel;

        try {
            projectModel = AppCommandSupport.required(projectApi.getProject(projectId), "project " + projectId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        List<ProjectWorkflowBasicModel> workflows = projectModel.getWorkflows();

        new OutputRenderer(out).render(workflows == null ? List.of() : workflows, output);
    }

    @Command(
        name = "automation workflow delete",
        description = "Delete a workflow from the draft version of its project. Published versions keep it.")
    public void projectWorkflowDelete(
        @Option(longName = "id", required = true) String id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        WorkflowApi workflowApi = AutomationClientFactory.workflowApi(config);

        try {
            workflowApi.deleteWorkflow(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Workflow " + id + " deleted.");
    }

    @Command(
        name = "automation workflow run",
        description = "Run an enabled workflow of an enabled project deployment and print the execution id.")
    public void projectWorkflowRun(
        @Option(longName = "project-deployment-id", required = true) Long projectDeploymentId,
        @Option(
            longName = "workflow-id", required = true,
            description = "The workflowId shown by 'bytechef automation project-deployment get'.") String workflowId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            new OutputRenderer(out).renderJson(
                AppCommandSupport.required(
                    projectDeploymentApi.createWorkflowExecution(projectDeploymentId, workflowId),
                    "the started workflow execution"));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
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

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The project directory is supplied by the CLI user on purpose.")
    static VisualProject openProject(String directory, Path workingDirectory, CliConfig config) {
        if (directory == null || directory.isBlank()) {
            throw new CliException(1, "Pass the project directory, such as bytechef/workflows/orders.");
        }

        Path resolvedDirectory = workingDirectory.resolve(directory);
        Path absoluteDirectory = resolvedDirectory.toAbsolutePath();
        Path projectDirectory = absoluteDirectory.normalize();
        String directoryArgument = directory.strip();

        while (directoryArgument.length() > 1 && directoryArgument.endsWith("/")) {
            directoryArgument = directoryArgument.substring(0, directoryArgument.length() - 1);
        }

        if (!Files.isDirectory(projectDirectory)) {
            throw new CliException(1, "The project directory " + directoryArgument + " does not exist.");
        }

        Environment environment = config.environment();

        if (environment != Environment.DEVELOPMENT) {
            throw new CliException(
                2, "Visual workflows are applied, exported and published in DEVELOPMENT only, but the resolved "
                    + "environment is " + environment + ". Pass --environment DEVELOPMENT, or --profile with a "
                    + "DEVELOPMENT profile whose token is an automation API key created in DEVELOPMENT.");
        }

        WorkflowFiles.ProjectFile projectFile;

        try {
            projectFile = WorkflowFiles.readProjectFile(projectDirectory);
        } catch (IOException exception) {
            throw new CliException(1, exception.getMessage());
        }

        Path appliedFile = WorkflowFiles.appliedFilePath(
            WorkflowFiles.findRepositoryRoot(projectDirectory, workingDirectory));
        VisualProject visualProject;

        try {
            visualProject = new VisualProject(
                directoryArgument, projectDirectory, projectFile, appliedFile,
                WorkflowFiles.readAppliedFile(appliedFile));
        } catch (IOException exception) {
            throw new CliException(1, exception.getMessage());
        }

        checkTarget(visualProject, config);

        return visualProject;
    }

    static void writeApplied(VisualProject visualProject, WorkflowFiles.AppliedFile applied, PrintStream err) {
        Path appliedFile = visualProject.appliedFile();
        boolean existed = Files.exists(appliedFile);

        try {
            WorkflowFiles.writeAppliedFile(appliedFile, applied);
        } catch (IOException exception) {
            throw new CliException(
                1, "Could not write " + appliedFile + ": " + exception.getMessage() + ". It records the versions "
                    + "this checkout applied; fix the cause and export the workflows again.");
        }

        if (!existed && EnvFile.gitIgnoreStatus(appliedFile) == EnvFile.GitIgnoreStatus.NOT_IGNORED) {
            err.println(
                "Warning: " + appliedFile + " is not git-ignored. Add .bytechef/applied.json to .gitignore: it is "
                    + "this checkout's apply state and is never committed.");
        }
    }

    private static void checkTarget(VisualProject visualProject, CliConfig config) {
        WorkflowFiles.ProjectFile projectFile = visualProject.projectFile();
        boolean holdsIds = projectFile.projectId() != null || projectFile.workflows()
            .values()
            .stream()
            .anyMatch(workflowEntry -> workflowEntry.workflowUuid() != null);
        String host = AppCommandSupport.normalizeHost(config.host());
        String bytechefUrl = projectFile.bytechefUrl();
        String environment = projectFile.environment();
        boolean hostDiffers = bytechefUrl == null ? holdsIds : !AppCommandSupport.normalizeHost(bytechefUrl)
            .equals(host);
        boolean environmentDiffers = environment == null ? holdsIds : !Environment.DEVELOPMENT.name()
            .equals(environment);

        if (!hostDiffers && !environmentDiffers) {
            return;
        }

        String fileTarget = (bytechefUrl == null ? "no bytechefUrl" : bytechefUrl) + " "
            + (environment == null ? "(no environment)" : "(" + environment + ")");

        throw new CliException(
            2, visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + " holds ids from " + fileTarget
                + ", but the profile points at " + host + " (DEVELOPMENT). Use the profile for "
                + (bytechefUrl == null ? "that host" : bytechefUrl) + " (--profile <name>, or --host <url>). To use "
                + "these workflows on " + host + " instead, ask first, then remove projectId and every workflowUuid "
                + "from project.json and run 'bytechef automation workflow apply " + visualProject.directoryArgument()
                + " --project-id <id>', or with --workspace-id <id> to create a project.");
    }

    private static String checkFileName(String file, VisualProject visualProject, boolean mustExist) {
        String fileName = file.strip();

        if (fileName.contains("/") || fileName.contains("\\") || !fileName.endsWith(".json") ||
            fileName.equals(WorkflowFiles.PROJECT_FILE_NAME) || fileName.startsWith(".")) {

            throw new CliException(
                1, "Pass --file with the name of a workflow file in " + visualProject.directoryArgument()
                    + ", such as orders.json.");
        }

        if (mustExist && !Files.isRegularFile(
            visualProject.projectDirectory()
                .resolve(fileName))) {

            throw new CliException(1, visualProject.display(fileName) + " does not exist.");
        }

        return fileName;
    }

    private static List<String> workflowFileNames(VisualProject visualProject) {
        try (Stream<Path> paths = Files.list(visualProject.projectDirectory())) {
            return paths.filter(Files::isRegularFile)
                .map(path -> String.valueOf(path.getFileName()))
                .filter(fileName -> fileName.endsWith(".json") && !fileName.startsWith(".") &&
                    !fileName.equals(WorkflowFiles.PROJECT_FILE_NAME))
                .sorted()
                .toList();
        } catch (IOException exception) {
            throw new CliException(
                1, "Cannot list " + visualProject.directoryArgument() + ": " + exception.getMessage());
        }
    }

    private static Optional<JsonNode> readLocalDefinition(Path file, String display, boolean overwrite) {
        String content;

        try {
            content = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            if (overwrite) {
                return Optional.empty();
            }

            Class<? extends IOException> exceptionType = exception.getClass();

            throw new CliException(
                1, "Could not read " + display + " (" + exceptionType.getSimpleName() + "), so export cannot tell "
                    + "whether it differs from ByteChef. Nothing was written. Fix the file's permissions, or rerun "
                    + "export with --overwrite to replace it.");
        }

        try {
            return Optional.of(WorkflowFiles.parseJson(content));
        } catch (IOException exception) {
            if (overwrite) {
                return Optional.empty();
            }

            throw new CliException(
                1, display + " is not valid JSON" + jsonLocation(exception) + ", so export cannot tell whether it "
                    + "differs from ByteChef. Nothing was written. Fix the file, or rerun export with --overwrite to "
                    + "replace it with the ByteChef version.");
        }
    }

    private static String jsonLocation(IOException exception) {
        if (!(exception.getCause() instanceof JsonProcessingException jsonProcessingException)) {
            return "";
        }

        JsonLocation location = jsonProcessingException.getLocation();

        if (location == null) {
            return "";
        }

        return " at line " + location.getLineNr() + ", column " + location.getColumnNr();
    }

    private static String label(JsonNode definition, String fileName) {
        JsonNode labelNode = definition.path("label");

        if (labelNode.isTextual() && !labelNode.asText()
            .isBlank()) {

            return labelNode.asText();
        }

        return fileName.substring(0, fileName.length() - ".json".length());
    }

    private static String notAppliedMessage(List<String> decisions, List<String> refusals) {
        List<String> parts = new ArrayList<>();

        if (!decisions.isEmpty()) {
            parts.add("needs a human decision: " + String.join(", ", decisions));
        }

        if (!refusals.isEmpty()) {
            parts.add("refused, fix and apply again: " + String.join(", ", refusals));
        }

        return "Not applied (" + String.join("; ", parts) + "). See the lines above.";
    }

    static CliException toConflictCliException(ApiException exception, String request) {
        return toConflictCliException(exception, request, "Nothing was saved.");
    }

    static CliException toConflictCliException(ApiException exception, String request, String outcome) {
        if (exception.getCode() != 409) {
            return AutomationClientFactory.toCliException(exception);
        }

        JsonNode problem = problemOf(exception);
        String reason = problemReason(problem);

        return new CliException(
            2, "ByteChef refused " + request + " (" + (reason.isEmpty() ? "HTTP 409" : reason) + "): "
                + problemDetail(problem, "conflict") + ". " + outcome + " Ask before going on.");
    }

    private static String problemReason(JsonNode problem) {
        return problem.path("reason")
            .asText("");
    }

    private static String problemDetail(JsonNode problem, String fallback) {
        String detail = problem.path("detail")
            .asText("");

        while (detail.endsWith(".")) {
            detail = detail.substring(0, detail.length() - 1);
        }

        return detail.isEmpty() ? fallback : detail;
    }

    private static List<String> problemList(JsonNode problem) {
        List<String> problems = new ArrayList<>();

        for (JsonNode problemNode : problem.path("problems")) {
            problems.add(problemNode.asText());
        }

        return problems;
    }

    private static JsonNode problemOf(ApiException exception) {
        String responseBody = exception.getResponseBody();

        if (responseBody == null || responseBody.isBlank()) {
            return WorkflowFiles.emptyObject();
        }

        try {
            return WorkflowFiles.parseJson(responseBody);
        } catch (IOException ioException) {
            return WorkflowFiles.emptyObject();
        }
    }

    private enum Outcome {

        APPLIED, REFUSED, NOT_FOUND, DECISION
    }

    record VisualProject(
        String directoryArgument, Path projectDirectory, WorkflowFiles.ProjectFile projectFile, Path appliedFile,
        WorkflowFiles.AppliedFile applied) {

        String display(String fileName) {
            return directoryArgument + "/" + fileName;
        }

        String projectName() {
            Path fileName = projectDirectory.getFileName();

            return fileName == null ? "project" : fileName.toString();
        }
    }

    private record CreatedWorkflow(String workflowUuid, String workflowId, int version) {
    }

    private record DraftWorkflow(String workflowId, int version) {
    }

    private final class ApplyRun {

        private final VisualProject visualProject;
        private final ProjectWorkflowApi projectWorkflowApi;
        private final CliConfig config;
        private final boolean createNew;
        private final boolean replace;
        private final Set<String> reportedLeftovers = new HashSet<>();
        private WorkflowFiles.ProjectFile projectFile;
        private WorkflowFiles.AppliedFile applied;
        private List<ProjectWorkflowSummaryModel> drafts;

        ApplyRun(
            VisualProject visualProject, ProjectWorkflowApi projectWorkflowApi, CliConfig config, boolean createNew,
            boolean replace) {

            this.visualProject = visualProject;
            this.projectWorkflowApi = projectWorkflowApi;
            this.config = config;
            this.createNew = createNew;
            this.replace = replace;
            this.projectFile = visualProject.projectFile();
            this.applied = visualProject.applied();
        }

        void useProject(long projectId) {
            long workspaceId = AppCommandSupport.requireWorkspaceId(config);
            ProjectBasicModel projectBasicModel = AppCommandSupport.getProjects(config, workspaceId)
                .stream()
                .filter(curProjectBasicModel -> Objects.equals(curProjectBasicModel.getId(), projectId))
                .findFirst()
                .orElseThrow(() -> new CliException(
                    3, "Workspace " + workspaceId + " has no project " + projectId + ". Nothing was written. Run "
                        + "'bytechef automation project list --workspace-id " + workspaceId + "' for the ids."));
            String projectLabel = "project " + projectId + " '" + projectBasicModel.getName() + "'";

            refuseCodeWorkflowProject(projectBasicModel.getCodeWorkflow(), projectLabel);
            checkProject(projectId, projectLabel);

            projectFile = projectFile.withTarget(
                AppCommandSupport.normalizeHost(config.host()), Environment.DEVELOPMENT.name(), projectId);

            writeProjectFile(
                "Could not write " + visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ": %s. Nothing was "
                    + "applied.");

            out.println(
                "Using " + projectLabel + " in workspace " + workspaceId + "; wrote "
                    + visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ".");
        }

        private void refuseCodeWorkflowProject(Boolean codeWorkflow, String projectLabel) {
            if (Boolean.TRUE.equals(codeWorkflow)) {
                throw new CliException(
                    2, "The workflows of " + projectLabel + " are code workflows, so workflow files cannot be applied "
                        + "to it. Nothing was written. Change its file and run 'bytechef automation project deploy', "
                        + "or pass the id of another project.");
            }
        }

        private void checkProject(long projectId, String projectLabel) {
            ProjectModel projectModel;

            try {
                projectModel = AppCommandSupport.required(
                    AutomationClientFactory.projectApi(config)
                        .getProject(projectId),
                    projectLabel);
            } catch (ApiException exception) {
                throw AutomationClientFactory.toCliException(exception);
            }

            refuseCodeWorkflowProject(projectModel.getCodeWorkflow(), projectLabel);

            Integer lastVersion = projectModel.getLastVersion();
            List<ProjectVersionModel> projectVersionModels = projectModel.getVersions();
            boolean draft = projectVersionModels != null && projectVersionModels.stream()
                .anyMatch(
                    projectVersionModel -> Objects.equals(projectVersionModel.getVersion(), lastVersion) &&
                        projectVersionModel.getStatus() == ProjectVersionModel.StatusEnum.DRAFT);

            if (!draft) {
                throw new CliException(
                    2, "The last version " + lastVersion + " of " + projectLabel + " is not a DRAFT, so workflow files "
                        + "cannot be applied to it. Nothing was written. Ask before going on.");
            }
        }

        private void refuseSameNamedProject(long workspaceId, String projectName) {
            List<ProjectBasicModel> projectBasicModels = AppCommandSupport.getProjectsNamed(
                config, workspaceId, projectName);

            if (projectBasicModels.isEmpty()) {
                return;
            }

            List<ProjectBasicModel> usableProjectBasicModels = projectBasicModels.stream()
                .filter(projectBasicModel -> !Boolean.TRUE.equals(projectBasicModel.getCodeWorkflow()))
                .toList();
            String projectIds = projectBasicModels.stream()
                .map(
                    projectBasicModel -> projectBasicModel.getId()
                        + (Boolean.TRUE.equals(projectBasicModel.getCodeWorkflow()) ? " (code workflows)" : ""))
                .collect(Collectors.joining(", "));
            String way = "Rename the directory to create a project with another name.";

            if (!usableProjectBasicModels.isEmpty()) {
                String usableProjectId = usableProjectBasicModels.size() == 1
                    ? String.valueOf(
                        usableProjectBasicModels.getFirst()
                            .getId())
                    : "<id>";

                way = "To apply the files to an existing project, such as the one of the app, ask first, then run "
                    + "'bytechef automation workflow apply " + visualProject.directoryArgument() + " --project-id "
                    + usableProjectId + "'. " + way;
            }

            throw new CliException(
                2, "Workspace " + workspaceId + " already has a project named '" + projectName + "': " + projectIds
                    + ". Nothing was written. " + way);
        }

        void createProject(long workspaceId) {
            String projectName = visualProject.projectName();

            refuseSameNamedProject(workspaceId, projectName);

            CreateProjectRequestModel createProjectRequestModel = new CreateProjectRequestModel();

            createProjectRequestModel.setName(projectName);
            createProjectRequestModel.setWorkspaceId(workspaceId);

            long projectId;

            try {
                CreateProjectResponseModel createProjectResponseModel = AppCommandSupport.required(
                    projectWorkflowApi.createProject(createProjectRequestModel, null), "the created project");

                projectId = AppCommandSupport.required(
                    createProjectResponseModel.getProjectId(), "the id of the created project");
            } catch (ApiException exception) {
                if (exception.getCode() == 0 && !HttpFailures.isUnreachable(exception)) {
                    throw HttpFailures.noUsableReply("bytechef automation project list --workspace-id " + workspaceId);
                }

                throw toConflictCliException(exception, "creating project '" + projectName + "'");
            }

            projectFile = projectFile.withTarget(
                AppCommandSupport.normalizeHost(config.host()), Environment.DEVELOPMENT.name(), projectId);

            writeProjectFile(
                "Created project " + projectId + " but could not write "
                    + visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ": %s. Set \"projectId\": " + projectId
                    + ", \"bytechefUrl\" and \"environment\" in it before running apply again, or a second project "
                    + "is created.");

            out.println(
                "Created project " + projectId + " '" + projectName + "' in workspace " + workspaceId + "; wrote "
                    + visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ".");
        }

        Outcome applyFile(String fileName) {
            String display = visualProject.display(fileName);
            String content;
            JsonNode definition;

            try {
                content = Files.readString(
                    visualProject.projectDirectory()
                        .resolve(fileName),
                    StandardCharsets.UTF_8);
                definition = WorkflowFiles.parseJson(content);
            } catch (IOException exception) {
                err.println(display + " is not valid JSON (" + exception.getMessage() + "). Fix the file and run apply "
                    + "again.");

                return Outcome.REFUSED;
            }

            if (!definition.isObject()) {
                err.println(display + " must hold a workflow definition object. Fix the file and run apply again.");

                return Outcome.REFUSED;
            }

            WorkflowFiles.WorkflowEntry workflowEntry = projectFile.workflow(fileName);
            WorkflowKindModel workflowKindModel;

            try {
                workflowKindModel = workflowEntry.kind() == null ? null : WorkflowKindModel.fromValue(
                    workflowEntry.kind());
            } catch (IllegalArgumentException exception) {
                err.println(
                    visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ": unknown kind '" + workflowEntry.kind()
                        + "' for " + fileName + ". Use API_ENDPOINT, APP_CALLABLE or SCHEDULED.");

                return Outcome.REFUSED;
            }

            String label = label(definition, fileName);
            String workflowUuid = workflowEntry.workflowUuid();
            DraftWorkflow baseDraftWorkflow;

            if (workflowUuid != null) {
                WorkflowFiles.AppliedWorkflow appliedWorkflow = applied.recorded(workflowUuid);

                if (replace || appliedWorkflow == null) {
                    Optional<DraftWorkflow> serverDraftWorkflow = fetchDraftWorkflow(workflowUuid);

                    if (serverDraftWorkflow.isEmpty()) {
                        if (!createNew) {
                            printMissing(fileName, workflowUuid);

                            return Outcome.DECISION;
                        }

                        CreatedWorkflow createdWorkflow = createWorkflow(fileName, label, workflowUuid);

                        workflowUuid = createdWorkflow.workflowUuid();
                        baseDraftWorkflow = new DraftWorkflow(createdWorkflow.workflowId(), createdWorkflow.version());
                    } else if (replace) {
                        baseDraftWorkflow = serverDraftWorkflow.get();
                    } else {
                        DraftWorkflow draftWorkflow = serverDraftWorkflow.get();

                        err.println(
                            display + ": workflow " + workflowUuid + " exists in ByteChef (version "
                                + draftWorkflow.version() + "), but this checkout never applied or exported it (no "
                                + "entry in " + visualProject.appliedFile() + " records its DRAFT), so applying would "
                                + "replace the ByteChef version. Nothing was saved. Ask first, then run 'bytechef "
                                + "automation workflow export " + visualProject.directoryArgument() + " --file "
                                + fileName + "' to take the ByteChef version into the file, or run "
                                + applyCommand(fileName, "--replace") + " to overwrite it.");

                        return Outcome.DECISION;
                    }
                } else {
                    baseDraftWorkflow = new DraftWorkflow(appliedWorkflow.workflowId(), appliedWorkflow.version());
                }
            } else {
                if (!createNew) {
                    Optional<ProjectWorkflowSummaryModel> leftover = findLeftover(label);

                    if (leftover.isPresent()) {
                        String leftoverUuid = leftover.get()
                            .getWorkflowUuid();

                        reportedLeftovers.add(leftoverUuid);

                        err.println(
                            display + ": project " + projectFile.projectId() + " already has a workflow labelled '"
                                + label + "' (uuid " + leftoverUuid + ") that project.json does not list; it may be "
                                + "left over from a failed apply. Nothing was created. Ask first, then run "
                                + applyCommand(fileName, "--create-new")
                                + " to create another, or set \"workflowUuid\": \"" + leftoverUuid
                                + "\" for " + fileName + " in project.json to apply onto it.");

                        return Outcome.DECISION;
                    }
                }

                CreatedWorkflow createdWorkflow = createWorkflow(fileName, label, null);

                workflowUuid = createdWorkflow.workflowUuid();
                baseDraftWorkflow = new DraftWorkflow(createdWorkflow.workflowId(), createdWorkflow.version());
            }

            return applyDefinition(
                fileName, content, label, workflowUuid, baseDraftWorkflow, workflowKindModel, false);
        }

        void reportUntracked() {
            for (Map.Entry<String, WorkflowFiles.WorkflowEntry> entry : projectFile.workflows()
                .entrySet()) {

                String fileName = entry.getKey();

                if (!Files.exists(
                    visualProject.projectDirectory()
                        .resolve(fileName))) {

                    String workflowUuid = entry.getValue()
                        .workflowUuid();

                    err.println(
                        "Notice: " + visualProject.display(fileName) + " is gone, but project.json still lists it"
                            + (workflowUuid == null ? "" : " as workflow " + workflowUuid) + "; the workflow in "
                            + "ByteChef was not deleted. Ask before deleting it there, then remove the entry from "
                            + "project.json.");
                }
            }

            if (projectFile.projectId() == null) {
                return;
            }

            for (ProjectWorkflowSummaryModel draft : drafts()) {
                String workflowUuid = draft.getWorkflowUuid();

                if (workflowUuid == null || reportedLeftovers.contains(workflowUuid) ||
                    projectFile.fileNameOf(workflowUuid) != null) {

                    continue;
                }

                err.println(
                    "Notice: project " + projectFile.projectId() + " has workflow '" + draft.getLabel() + "' (uuid "
                        + workflowUuid + ") that no file in " + visualProject.directoryArgument() + " applies; it was "
                        + "not deleted.");
            }
        }

        private Outcome applyDefinition(
            String fileName, String content, String label, String workflowUuid, DraftWorkflow baseDraftWorkflow,
            WorkflowKindModel workflowKindModel, boolean recreated) {

            String display = visualProject.display(fileName);
            ApplyProjectWorkflowDefinitionRequestModel applyRequestModel =
                new ApplyProjectWorkflowDefinitionRequestModel();

            applyRequestModel.setDefinition(content);
            applyRequestModel.setExpectedWorkflowId(baseDraftWorkflow.workflowId());
            applyRequestModel.setKind(workflowKindModel);
            applyRequestModel.setVersion(baseDraftWorkflow.version());

            ApplyProjectWorkflowDefinitionResponseModel applyResponseModel;

            try {
                applyResponseModel = AppCommandSupport.required(
                    projectWorkflowApi.applyProjectWorkflowDefinition(
                        projectFile.projectId(), workflowUuid, applyRequestModel, null),
                    "the applied workflow " + workflowUuid);
            } catch (ApiException exception) {
                return handleApplyFailure(
                    exception, fileName, content, label, workflowUuid, baseDraftWorkflow, workflowKindModel,
                    recreated);
            }

            int version = AppCommandSupport.required(
                applyResponseModel.getVersion(), "the version of workflow " + workflowUuid);
            String workflowId = AppCommandSupport.required(
                applyResponseModel.getWorkflowId(), "the DRAFT id of workflow " + workflowUuid);

            applied = applied.withVersion(workflowUuid, workflowId, version);

            writeApplied(visualProject, applied, err);

            out.println("Applied " + display + " to workflow " + workflowUuid + " (version " + version + ").");

            List<String> warnings = applyResponseModel.getWarnings();

            if (warnings != null) {
                for (String warning : warnings) {
                    err.println("Warning: " + display + ": " + warning);
                }
            }

            return Outcome.APPLIED;
        }

        private Outcome handleApplyFailure(
            ApiException exception, String fileName, String content, String label, String workflowUuid,
            DraftWorkflow baseDraftWorkflow, WorkflowKindModel workflowKindModel, boolean recreated) {

            String display = visualProject.display(fileName);
            int status = exception.getCode();
            JsonNode problem = problemOf(exception);

            if (status == 404 && createNew && !recreated) {
                CreatedWorkflow createdWorkflow = createWorkflow(fileName, label, workflowUuid);

                return applyDefinition(
                    fileName, content, label, createdWorkflow.workflowUuid(),
                    new DraftWorkflow(createdWorkflow.workflowId(), createdWorkflow.version()), workflowKindModel,
                    true);
            }

            if (status == 404) {
                printMissing(fileName, workflowUuid);

                return Outcome.DECISION;
            }

            String reason = problemReason(problem);
            String draftWorkflowId = problem.path("workflowId")
                .asText("");

            if (status == 409 && "VERSION_CONFLICT".equals(reason) && !draftWorkflowId.isEmpty() &&
                !draftWorkflowId.equals(baseDraftWorkflow.workflowId())) {

                err.println(
                    display + ": project " + projectFile.projectId() + " was published in ByteChef since this "
                        + "checkout last applied or exported workflow " + workflowUuid + " (its DRAFT is now "
                        + draftWorkflowId + ", not " + baseDraftWorkflow.workflowId() + "), so the DRAFT may hold an "
                        + "edit made in ByteChef. Nothing was saved. Ask first, then keep the ByteChef version with "
                        + "'bytechef automation workflow export " + visualProject.directoryArgument() + " --file "
                        + fileName + " --overwrite', or overwrite it with 'bytechef automation workflow apply "
                        + visualProject.directoryArgument() + " --file " + fileName + " --replace'.");

                return Outcome.DECISION;
            }

            if (status == 409 && "VERSION_CONFLICT".equals(reason)) {
                err.println(
                    display + ": workflow " + workflowUuid + " changed in ByteChef since version "
                        + baseDraftWorkflow.version()
                        + ", which this checkout last applied or exported ("
                        + problemDetail(problem, "version conflict") + "). Nothing was saved. Ask first, then keep the "
                        + "ByteChef edit with 'bytechef automation workflow export "
                        + visualProject.directoryArgument() + " --file " + fileName + " --overwrite', or overwrite "
                        + "it with 'bytechef automation workflow apply " + visualProject.directoryArgument()
                        + " --file " + fileName + " --replace'.");

                return Outcome.DECISION;
            }

            if (status == 409) {
                err.println(
                    display + ": ByteChef refused the save (" + (reason.isEmpty() ? "HTTP 409" : reason) + "): "
                        + problemDetail(problem, "conflict") + ". Nothing was saved. Ask before going on.");

                return Outcome.DECISION;
            }

            if (status == 422) {
                err.println(
                    display + ": ByteChef refused the definition (" + (reason.isEmpty() ? "HTTP 422" : reason) + "): "
                        + problemDetail(problem, "the definition was refused") + ". Fix the file and run apply "
                        + "again.");

                for (String problemText : problemList(problem)) {
                    err.println(display + ": " + problemText);
                }

                return Outcome.REFUSED;
            }

            throw AutomationClientFactory.toCliException(exception);
        }

        private CreatedWorkflow createWorkflow(String fileName, String label, String previousWorkflowUuid) {
            CreateProjectWorkflowRequestModel createRequestModel = new CreateProjectWorkflowRequestModel();

            createRequestModel.setLabel(label);

            ProjectWorkflowVersionModel projectWorkflowVersionModel;

            try {
                projectWorkflowVersionModel = AppCommandSupport.required(
                    projectWorkflowApi.createProjectWorkflow(projectFile.projectId(), createRequestModel, null),
                    "the created workflow");
            } catch (ApiException exception) {
                if (exception.getCode() == 0 && !HttpFailures.isUnreachable(exception)) {
                    throw HttpFailures.noUsableReply(
                        "bytechef automation workflow list --project-id " + projectFile.projectId());
                }

                throw toConflictCliException(exception, "creating workflow '" + label + "'");
            }

            String workflowUuid = AppCommandSupport.required(
                projectWorkflowVersionModel.getWorkflowUuid(), "the uuid of the created workflow");
            int version = AppCommandSupport.required(
                projectWorkflowVersionModel.getVersion(), "the version of the created workflow");
            String workflowId = AppCommandSupport.required(
                projectWorkflowVersionModel.getWorkflowId(), "the DRAFT id of the created workflow");
            WorkflowFiles.WorkflowEntry workflowEntry = projectFile.workflow(fileName);

            projectFile = projectFile.withWorkflow(fileName, workflowEntry.withWorkflowUuid(workflowUuid));

            writeProjectFile(
                "Created workflow " + workflowUuid + " for " + fileName + " but could not write "
                    + visualProject.display(WorkflowFiles.PROJECT_FILE_NAME) + ": %s. Set \"workflowUuid\": \""
                    + workflowUuid + "\" for " + fileName + " in it before running apply again.");

            if (previousWorkflowUuid != null) {
                applied = applied.without(previousWorkflowUuid);
            }

            applied = applied.withVersion(workflowUuid, workflowId, version);

            writeApplied(visualProject, applied, err);

            out.println(
                "Created workflow " + workflowUuid + " '" + label + "' for " + visualProject.display(fileName) + ".");

            return new CreatedWorkflow(workflowUuid, workflowId, version);
        }

        private Optional<DraftWorkflow> fetchDraftWorkflow(String workflowUuid) {
            try {
                ProjectWorkflowDefinitionModel projectWorkflowDefinitionModel = AppCommandSupport.required(
                    projectWorkflowApi.getProjectWorkflow(projectFile.projectId(), workflowUuid, null),
                    "workflow " + workflowUuid);

                return Optional.of(
                    new DraftWorkflow(
                        AppCommandSupport.required(
                            projectWorkflowDefinitionModel.getWorkflowId(), "the DRAFT id of workflow " + workflowUuid),
                        AppCommandSupport.required(
                            projectWorkflowDefinitionModel.getVersion(), "the version of workflow " + workflowUuid)));
            } catch (ApiException exception) {
                if (exception.getCode() == 404) {
                    return Optional.empty();
                }

                throw AutomationClientFactory.toCliException(exception);
            }
        }

        private Optional<ProjectWorkflowSummaryModel> findLeftover(String label) {
            for (ProjectWorkflowSummaryModel draft : drafts()) {
                String workflowUuid = draft.getWorkflowUuid();

                if (label.equals(draft.getLabel()) && workflowUuid != null &&
                    projectFile.fileNameOf(workflowUuid) == null) {

                    return Optional.of(draft);
                }
            }

            return Optional.empty();
        }

        private List<ProjectWorkflowSummaryModel> drafts() {
            if (drafts == null) {
                try {
                    List<ProjectWorkflowSummaryModel> projectWorkflowSummaryModels =
                        projectWorkflowApi.getProjectWorkflows(projectFile.projectId(), null);

                    drafts = projectWorkflowSummaryModels == null ? List.of() : projectWorkflowSummaryModels;
                } catch (ApiException exception) {
                    throw AutomationClientFactory.toCliException(exception);
                }
            }

            return drafts;
        }

        private void printMissing(String fileName, String workflowUuid) {
            err.println(
                visualProject.display(fileName) + ": project " + projectFile.projectId() + " has no DRAFT workflow "
                    + "with uuid " + workflowUuid + " (deleted in ByteChef, or project.json points elsewhere). "
                    + "Nothing was saved. Ask first, then run " + applyCommand(fileName, "--create-new")
                    + " to create it again.");
        }

        private String applyCommand(String fileName, String flag) {
            return "'bytechef automation workflow apply " + visualProject.directoryArgument() + " --file " + fileName
                + " " + flag + "'";
        }

        private void writeProjectFile(String failureMessage) {
            try {
                WorkflowFiles.writeProjectFile(visualProject.projectDirectory(), projectFile);
            } catch (IOException exception) {
                throw new CliException(1, failureMessage.replace("%s", String.valueOf(exception.getMessage())));
            }
        }
    }
}
