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
import com.bytechef.cli.client.automation.api.ProjectDeploymentApi;
import com.bytechef.cli.client.automation.model.CreateProjectDeploymentRequestModel;
import com.bytechef.cli.client.automation.model.ProjectDeploymentModel;
import com.bytechef.cli.client.automation.model.UpdateProjectDeploymentVersionRequestModel;
import com.bytechef.cli.client.automation.model.WorkflowConfigurationModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.output.OutputRenderer;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * Commands for the project deployments of the environment the API key belongs to.
 *
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationProjectDeploymentCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private InputStream in = System.in;
    private PrintStream out = System.out;

    @Command(name = "automation project-deployment list", description = "List the project deployments.")
    public void projectDeploymentList(
        @Option(longName = "project-id") Long projectId,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        long resolvedWorkspaceId = AppCommandSupport.requireWorkspaceId(config);
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);
        List<ProjectDeploymentModel> projectDeployments;

        try {
            projectDeployments = projectDeploymentApi.getProjectDeployments(resolvedWorkspaceId, projectId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        new OutputRenderer(out).render(projectDeployments, output);
    }

    @Command(name = "automation project-deployment get", description = "Get a project deployment by id.")
    public void projectDeploymentGet(
        @Option(longName = "id", required = true) Long id,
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
                    projectDeploymentApi.getProjectDeployment(id), "project deployment " + id));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "automation project-deployment create",
        description = "Deploy a published project version. A workflow that still needs an input or a connection stays "
            + "disabled in the deployment.")
    public void projectDeploymentCreate(
        @Option(longName = "project-id", required = true) Long projectId,
        @Option(
            longName = "project-version",
            description = "The published version to deploy. Defaults to the last published one.") Integer projectVersion,
        @Option(longName = "name", description = "Defaults to the name of the project.") String name,
        @Option(longName = "description") String description,
        @Option(
            longName = "workflows-file",
            description = "A JSON file with the inputs and connections of the workflows, or - for standard "
                + "input.") String workflowsFile,
        @Option(longName = "enable", description = "Enable the deployment.", defaultValue = "false") boolean enable,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        CreateProjectDeploymentRequestModel createProjectDeploymentRequestModel =
            new CreateProjectDeploymentRequestModel()
                .workspaceId(AppCommandSupport.requireWorkspaceId(config))
                .projectId(projectId)
                .projectVersion(projectVersion)
                .name(name)
                .description(description)
                .enabled(enable)
                .workflows(readWorkflows(workflowsFile));
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            new OutputRenderer(out).renderJson(
                AppCommandSupport.required(
                    projectDeploymentApi.createProjectDeployment(createProjectDeploymentRequestModel),
                    "the created project deployment"));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCreateCliException(
                exception, "bytechef automation project-deployment list --project-id " + projectId);
        }
    }

    @Command(
        name = "automation project-deployment update-version",
        description = "Move a project deployment to a published project version. Its workflows keep their inputs, "
            + "connections and enabled state unless --workflows-file configures them.")
    public void projectDeploymentUpdateVersion(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "project-version", required = true) Integer projectVersion,
        @Option(
            longName = "workflows-file",
            description = "A JSON file with the inputs and connections of the workflows, or - for standard "
                + "input.") String workflowsFile,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        UpdateProjectDeploymentVersionRequestModel updateProjectDeploymentVersionRequestModel =
            new UpdateProjectDeploymentVersionRequestModel()
                .projectVersion(projectVersion)
                .workflows(readWorkflows(workflowsFile));
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            new OutputRenderer(out).renderJson(
                projectDeploymentApi.updateProjectDeploymentVersion(id, updateProjectDeploymentVersionRequestModel));
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }
    }

    @Command(
        name = "automation project-deployment enable",
        description = "Enable a project deployment, which starts its triggers.")
    public void projectDeploymentEnable(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            projectDeploymentApi.enableProjectDeployment(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Project deployment " + id + " enabled.");
    }

    @Command(
        name = "automation project-deployment disable",
        description = "Disable a project deployment, which stops its triggers.")
    public void projectDeploymentDisable(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            projectDeploymentApi.disableProjectDeployment(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Project deployment " + id + " disabled.");
    }

    @Command(
        name = "automation project-deployment delete", description = "Delete a project deployment and its executions.")
    public void projectDeploymentDelete(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ProjectDeploymentApi projectDeploymentApi = AutomationClientFactory.projectDeploymentApi(config);

        try {
            projectDeploymentApi.deleteProjectDeployment(id);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Project deployment " + id + " deleted.");
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }

    void setInput(InputStream in) {
        this.in = in;
    }

    void setOutput(PrintStream out) {
        this.out = out;
    }

    private List<WorkflowConfigurationModel> readWorkflows(String workflowsFile) {
        if (workflowsFile == null) {
            return List.of();
        }

        return JsonFiles.read("--workflows-file", workflowsFile, in, new TypeReference<>() {});
    }
}
