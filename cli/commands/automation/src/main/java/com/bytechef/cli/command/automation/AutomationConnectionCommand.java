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

import com.bytechef.cli.client.automation.api.ConnectionApi;
import com.bytechef.cli.client.automation.model.ConnectionAuthorizationTypeModel;
import com.bytechef.cli.client.automation.model.CreateConnectionRequestModel;
import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.api.WorkspaceConnectionApi;
import com.bytechef.cli.client.automationapp.model.AppWorkspaceConnectionModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * Creates and deletes connections in the environment of the API key, and lists the workspace's connections in
 * DEVELOPMENT for the coding-agent loop: which ones exist, whether the caller can use them, and which are virtual
 * AI-provider connections. Never prints parameters or credentials.
 *
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationConnectionCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private InputStream in = System.in;
    private PrintStream out = System.out;

    @Command(
        name = "automation connection list",
        description = "List the workspace's DEVELOPMENT connections: component, credential status, whether you can "
            + "use it, and whether it is an AI provider connection.")
    public void workspaceConnectionList(
        @Option(longName = "component-name") String componentName,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        long resolvedWorkspaceId = AppCommandSupport.requireWorkspaceId(config);
        WorkspaceConnectionApi workspaceConnectionApi = AutomationClientFactory.workspaceConnectionApi(config);
        List<AppWorkspaceConnectionModel> connections;

        try {
            connections = workspaceConnectionApi.getWorkspaceConnections(resolvedWorkspaceId, componentName, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        new OutputRenderer(out).render(connections, output);
    }

    @Command(
        name = "automation connection create",
        description = "Create a connection in the environment of the API key. Authorization types that need a "
            + "sign-in in the browser are refused.")
    public void workspaceConnectionCreate(
        @Option(longName = "name", required = true) String name,
        @Option(longName = "component-name", required = true) String componentName,
        @Option(
            longName = "connection-version",
            description = "Defaults to the version of the latest component version.") Integer connectionVersion,
        @Option(
            longName = "authorization-type",
            description = "Such as API_KEY. Optional when the component has only one.") String authorizationType,
        @Option(
            longName = "parameters-file",
            description = "A JSON file with the connection parameters, or - for standard input.") String parametersFile,
        @Option(longName = "workspace-id") Long workspaceId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, workspaceId);
        CreateConnectionRequestModel createConnectionRequestModel = new CreateConnectionRequestModel()
            .workspaceId(AppCommandSupport.requireWorkspaceId(config))
            .name(name)
            .componentName(componentName)
            .connectionVersion(connectionVersion)
            .authorizationType(parseAuthorizationType(authorizationType))
            .parameters(readParameters(parametersFile));
        ConnectionApi connectionApi = AutomationClientFactory.connectionApi(config);

        try {
            new OutputRenderer(out).renderJson(
                AppCommandSupport.required(
                    connectionApi.createConnection(createConnectionRequestModel), "the created connection"));
        } catch (com.bytechef.cli.client.automation.ApiException exception) {
            throw AutomationClientFactory.toCreateCliException(exception, "bytechef automation connection list");
        }
    }

    @Command(
        name = "automation connection delete",
        description = "Delete a connection of the environment of the API key. Refused while something uses it.")
    public void workspaceConnectionDelete(
        @Option(longName = "id", required = true) Long id,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        ConnectionApi connectionApi = AutomationClientFactory.connectionApi(config);

        try {
            connectionApi.deleteConnection(id);
        } catch (com.bytechef.cli.client.automation.ApiException exception) {
            throw AutomationClientFactory.toCliException(exception);
        }

        out.println("Connection " + id + " deleted.");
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

    private static ConnectionAuthorizationTypeModel parseAuthorizationType(String authorizationType) {
        if (authorizationType == null) {
            return null;
        }

        try {
            return ConnectionAuthorizationTypeModel.fromValue(authorizationType.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new CliException(
                1, "Unknown --authorization-type " + authorizationType + ". Use one of "
                    + Arrays.toString(ConnectionAuthorizationTypeModel.values()) + ".");
        }
    }

    private Map<String, Object> readParameters(String parametersFile) {
        if (parametersFile == null) {
            return Map.of();
        }

        return JsonFiles.read("--parameters-file", parametersFile, in, new TypeReference<>() {});
    }
}
