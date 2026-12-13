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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.CliApplication;
import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Drives the project, project deployment, workflow and connection commands end to end against a stub server.
 *
 * @author Ivica Cardic
 */
class AutomationResourceCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String PREFIX = "/api/automation/v1";

    @TempDir
    Path tempDir;

    @Test
    void testProjectList() throws Exception {
        RoutedStubApi.Request request = execute(
            "GET", "/projects", 200, "[]", "automation", "project", "list", "--workspace-id", "1");

        assertEquals("workspaceId=1", request.query());
        assertEquals("STAGING", request.environment());
    }

    @Test
    void testProjectListWithoutAWorkspaceReturnsExitCode4() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            AutomationProjectCommand automationProjectCommand = new AutomationProjectCommand();

            automationProjectCommand.setConfigPath(tempDir.resolve("no-config"));
            automationProjectCommand.setEnvironmentVariables(Map.of());

            CliException cliException = assertThrows(
                CliException.class,
                () -> automationProjectCommand.workspaceProjectList(null, "json", null, stub.host(), "btc_x",
                    "STAGING"));

            assertEquals(4, cliException.exitCode());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testProjectGet() throws Exception {
        execute("GET", "/projects/3", 200, "{\"id\":3}", "automation", "project", "get", "--id", "3");
    }

    @Test
    void testProjectDelete() throws Exception {
        execute("DELETE", "/projects/3", 204, "", "automation", "project", "delete", "--id", "3");
    }

    @Test
    void testProjectDeployDoesNotEnableByDefault() throws Exception {
        RoutedStubApi.Request request = execute(
            "POST", "/projects/deploy", 204, "", "automation", "project", "deploy", "--workspace-id", "1",
            "--project-file", projectFile());

        assertEquals("enable=false", request.query());
    }

    @Test
    void testProjectDeployEnable() throws Exception {
        RoutedStubApi.Request request = execute(
            "POST", "/projects/deploy", 204, "", "automation", "project", "deploy", "--workspace-id", "1",
            "--project-file", projectFile(), "--enable");

        assertEquals("enable=true", request.query());
    }

    @Test
    void testProjectDeploymentList() throws Exception {
        RoutedStubApi.Request request = execute(
            "GET", "/project-deployments", 200, "[]", "automation", "project-deployment", "list", "--workspace-id",
            "1", "--project-id", "3");

        assertEquals("workspaceId=1&projectId=3", request.query());
    }

    @Test
    void testProjectDeploymentGet() throws Exception {
        execute(
            "GET", "/project-deployments/7", 200, "{\"id\":7}", "automation", "project-deployment", "get", "--id",
            "7");
    }

    @Test
    void testProjectDeploymentCreateSendsTheWorkflowsOfTheFile() throws Exception {
        Path workflowsFile = tempDir.resolve("workflows.json");

        Files.writeString(
            workflowsFile,
            """
                [{"workflowUuid":"u-orders","inputs":{"limit":5},
                  "connections":[{"connectionId":12,"workflowNodeName":"crm_1","workflowConnectionKey":"hubspot"}]}]""");

        RoutedStubApi.Request request = execute(
            "POST", "/project-deployments", 200, "{\"id\":7}", "automation", "project-deployment", "create",
            "--workspace-id", "1", "--project-id", "3", "--project-version", "2", "--name", "Orders", "--enable",
            "--workflows-file", workflowsFile.toString());
        JsonNode body = OBJECT_MAPPER.readTree(request.body());

        assertEquals(
            OBJECT_MAPPER.readTree(
                """
                    {"workspaceId":1,"projectId":3,"projectVersion":2,"name":"Orders","enabled":true,"workflows":[
                      {"workflowUuid":"u-orders","inputs":{"limit":5},"connections":[
                        {"connectionId":12,"workflowNodeName":"crm_1","workflowConnectionKey":"hubspot"}]}]}"""),
            body);
    }

    @Test
    void testProjectDeploymentCreateIsDisabledByDefault() throws Exception {
        RoutedStubApi.Request request = execute(
            "POST", "/project-deployments", 200, "{\"id\":7}", "automation", "project-deployment", "create",
            "--workspace-id", "1", "--project-id", "3");
        JsonNode body = OBJECT_MAPPER.readTree(request.body());
        JsonNode enabled = body.get("enabled");

        assertFalse(enabled.asBoolean());
        assertFalse(body.has("projectVersion"));
    }

    @Test
    void testProjectDeploymentUpdateVersion() throws Exception {
        RoutedStubApi.Request request = execute(
            "PUT", "/project-deployments/7/version", 200, "{\"id\":7}", "automation", "project-deployment",
            "update-version", "--id", "7", "--project-version", "3");
        JsonNode body = OBJECT_MAPPER.readTree(request.body());
        JsonNode projectVersion = body.get("projectVersion");

        assertEquals(3, projectVersion.asInt());
    }

    @Test
    void testProjectDeploymentEnable() throws Exception {
        execute(
            "POST", "/project-deployments/7/enable", 204, "", "automation", "project-deployment", "enable", "--id",
            "7");
    }

    @Test
    void testProjectDeploymentDisable() throws Exception {
        execute(
            "POST", "/project-deployments/7/disable", 204, "", "automation", "project-deployment", "disable", "--id",
            "7");
    }

    @Test
    void testProjectDeploymentDelete() throws Exception {
        execute(
            "DELETE", "/project-deployments/7", 204, "", "automation", "project-deployment", "delete", "--id", "7");
    }

    @Test
    void testWorkflowListRendersTheWorkflowsOfTheProject() throws Exception {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        AutomationWorkflowCommand automationWorkflowCommand = new AutomationWorkflowCommand();

        automationWorkflowCommand.setConfigPath(tempDir.resolve("no-config"));
        automationWorkflowCommand.setEnvironmentVariables(Map.of());
        automationWorkflowCommand.setOutput(printStream(stdout), printStream(stdout));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PREFIX + "/projects/3",
                RoutedStubApi.response(
                    200, "{\"id\":3,\"workflows\":[{\"id\":\"w-1\",\"uuid\":\"u-1\",\"label\":\"Orders\"}]}")))) {

            automationWorkflowCommand.projectWorkflowList(3L, "json", null, stub.host(), "btc_x", "STAGING");
        }

        assertEquals(
            OBJECT_MAPPER.readTree("[{\"id\":\"w-1\",\"uuid\":\"u-1\",\"label\":\"Orders\"}]"),
            OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8)));
    }

    @Test
    void testWorkflowDelete() throws Exception {
        execute("DELETE", "/workflows/w-1", 204, "", "automation", "workflow", "delete", "--id", "w-1");
    }

    @Test
    void testWorkflowRun() throws Exception {
        execute(
            "POST", "/project-deployments/7/workflows/w-1/executions", 200, "{\"id\":42}", "automation", "workflow",
            "run", "--project-deployment-id", "7", "--workflow-id", "w-1");
    }

    @Test
    void testConnectionCreateReadsTheParametersFromStandardInput() throws Exception {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        AutomationConnectionCommand automationConnectionCommand = connectionCommand(
            "{\"token\":\"not-printed\"}", stdout);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREFIX + "/connections", RoutedStubApi.response(200, "{\"id\":12}")))) {

            automationConnectionCommand.workspaceConnectionCreate(
                "Store", "shopify", 1, "bearer_token", "-", 1L, null, stub.host(), "btc_x", "STAGING");

            RoutedStubApi.Request request = stub.lastRequest("POST", PREFIX + "/connections")
                .orElseThrow();

            assertEquals(
                OBJECT_MAPPER.readTree(
                    """
                        {"workspaceId":1,"name":"Store","componentName":"shopify","connectionVersion":1,
                         "authorizationType":"BEARER_TOKEN","parameters":{"token":"not-printed"}}"""),
                OBJECT_MAPPER.readTree(request.body()));
        }

        String printed = stdout.toString(StandardCharsets.UTF_8);

        assertTrue(printed.contains("12"), printed);
        assertFalse(printed.contains("not-printed"), printed);
    }

    @Test
    void testConnectionCreateRefusesInvalidParametersWithoutPrintingThem() throws Exception {
        AutomationConnectionCommand automationConnectionCommand = connectionCommand(
            "{\"token\": not-printed}", new ByteArrayOutputStream());

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> automationConnectionCommand.workspaceConnectionCreate(
                    "Store", "shopify", null, null, "-", 1L, null, stub.host(), "btc_x", "STAGING"));
            String message = cliException.getMessage();

            assertEquals(1, cliException.exitCode());
            assertTrue(message.contains("--parameters-file"), message);
            assertFalse(message.contains("not-printed"), message);
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testConnectionCreateRefusesAnUnknownAuthorizationType() throws Exception {
        AutomationConnectionCommand automationConnectionCommand = connectionCommand("{}", new ByteArrayOutputStream());

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> automationConnectionCommand.workspaceConnectionCreate(
                    "Store", "shopify", null, "PASSWORD", null, 1L, null, stub.host(), "btc_x", "STAGING"));
            String message = cliException.getMessage();

            assertEquals(1, cliException.exitCode());
            assertTrue(message.contains("API_KEY"), message);
        }
    }

    @Test
    void testConnectionDelete() throws Exception {
        execute("DELETE", "/connections/12", 204, "", "automation", "connection", "delete", "--id", "12");
    }

    @Test
    void testARefusalCarriesTheDetailOfTheServer() throws Exception {
        AutomationConnectionCommand automationConnectionCommand = connectionCommand("{}", new ByteArrayOutputStream());

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "DELETE " + PREFIX + "/connections/12",
                RoutedStubApi.response(400, "{\"status\":400,\"detail\":\"Connection 12 is in use.\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> automationConnectionCommand.workspaceConnectionDelete(12L, null, stub.host(), "btc_x",
                    "STAGING"));
            String message = cliException.getMessage();

            assertEquals(1, cliException.exitCode());
            assertTrue(message.contains("Connection 12 is in use."), message);
        }
    }

    @Test
    void testConnectionCreateUnreadableReplyNamesTheListToCheck() throws Exception {
        AutomationConnectionCommand automationConnectionCommand = connectionCommand("{}", new ByteArrayOutputStream());

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREFIX + "/connections", RoutedStubApi.response(200, "<html>proxy</html>")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> automationConnectionCommand.workspaceConnectionCreate(
                    "Store", "shopify", null, null, "-", 1L, null, stub.host(), "btc_x", "STAGING"));

            assertEquals(1, cliException.exitCode());
            assertEquals(
                "ByteChef gave no usable reply. The request may have reached ByteChef: run 'bytechef automation "
                    + "connection list' before retrying.",
                cliException.getMessage());
        }
    }

    @Test
    void testConnectionCreateToAnUnreachableHostSaysItWasNotReached() throws Exception {
        AutomationConnectionCommand automationConnectionCommand = connectionCommand("{}", new ByteArrayOutputStream());
        String host;

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            host = stub.host();
        }

        CliException cliException = assertThrows(
            CliException.class,
            () -> automationConnectionCommand.workspaceConnectionCreate(
                "Store", "shopify", null, null, "-", 1L, null, host, "btc_x", "STAGING"));

        assertEquals(1, cliException.exitCode());
        assertTrue(cliException.getMessage()
            .startsWith("Cannot reach ByteChef: "), cliException.getMessage());
    }

    @Test
    void testProjectDeploymentCreateNamesAnUnknownFieldOfTheWorkflowsFile() throws Exception {
        Path workflowsFile = tempDir.resolve("workflows.json");

        Files.writeString(workflowsFile, "[{\"workflowUid\":\"u-orders\"}]");

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> projectDeploymentCommand(new ByteArrayOutputStream()).projectDeploymentCreate(
                    3L, null, null, null, workflowsFile.toString(), false, 1L, null, stub.host(), "btc_x", "STAGING"));

            assertEquals(1, cliException.exitCode());
            assertEquals("Invalid --workflows-file: unknown field '[0].workflowUid'.", cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testProjectDeploymentCreateUnreadableReplyNamesTheListToCheck() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREFIX + "/project-deployments", RoutedStubApi.response(201, "{\"id\":")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> projectDeploymentCommand(new ByteArrayOutputStream()).projectDeploymentCreate(
                    3L, null, null, null, null, false, 1L, null, stub.host(), "btc_x", "STAGING"));

            assertEquals(1, cliException.exitCode());
            assertEquals(
                "ByteChef gave no usable reply. The request may have reached ByteChef: run 'bytechef automation "
                    + "project-deployment list --project-id 3' before retrying.",
                cliException.getMessage());
        }
    }

    @Test
    void testProjectDeploymentGetOfAnEmptyReplyFails() throws Exception {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + PREFIX + "/project-deployments/7", RoutedStubApi.response(200, "")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> projectDeploymentCommand(stdout).projectDeploymentGet(7L, null, stub.host(), "btc_x", "STAGING"));

            assertEquals(1, cliException.exitCode());
            assertEquals("ByteChef returned an empty response for project deployment 7.", cliException.getMessage());
            assertEquals("", stdout.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testProjectGetOfAnEmptyReplyFails() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + PREFIX + "/projects/3", RoutedStubApi.response(200, "")))) {

            AutomationProjectCommand automationProjectCommand = new AutomationProjectCommand();

            automationProjectCommand.setConfigPath(tempDir.resolve("no-config"));
            automationProjectCommand.setEnvironmentVariables(Map.of());

            CliException cliException = assertThrows(
                CliException.class,
                () -> automationProjectCommand.workspaceProjectGet(3L, null, stub.host(), "btc_x", "STAGING"));

            assertEquals("ByteChef returned an empty response for project 3.", cliException.getMessage());
        }
    }

    private AutomationProjectDeploymentCommand projectDeploymentCommand(ByteArrayOutputStream stdout) {
        AutomationProjectDeploymentCommand automationProjectDeploymentCommand =
            new AutomationProjectDeploymentCommand();

        automationProjectDeploymentCommand.setConfigPath(tempDir.resolve("no-config"));
        automationProjectDeploymentCommand.setEnvironmentVariables(Map.of());
        automationProjectDeploymentCommand.setOutput(printStream(stdout));

        return automationProjectDeploymentCommand;
    }

    private AutomationConnectionCommand connectionCommand(String standardInput, ByteArrayOutputStream stdout) {
        AutomationConnectionCommand automationConnectionCommand = new AutomationConnectionCommand();

        automationConnectionCommand.setConfigPath(tempDir.resolve("no-config"));
        automationConnectionCommand.setEnvironmentVariables(Map.of());
        automationConnectionCommand.setInput(
            new ByteArrayInputStream(standardInput.getBytes(StandardCharsets.UTF_8)));
        automationConnectionCommand.setOutput(printStream(stdout));

        return automationConnectionCommand;
    }

    private static RoutedStubApi.Request execute(
        String method, String path, int status, String responseBody, String... command) throws Exception {

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(method + " " + PREFIX + path, RoutedStubApi.response(status, responseBody)))) {

            List<String> arguments = new ArrayList<>(List.of(command));

            arguments.addAll(List.of("--host", stub.host(), "--token", "btc_x", "--environment", "STAGING"));

            int exitCode = CliApplication.execute(arguments.toArray(new String[0]));

            assertEquals(0, exitCode, () -> "requests: " + stub.requests());

            return stub.lastRequest(method, PREFIX + path)
                .orElseThrow();
        }
    }

    private static PrintStream printStream(ByteArrayOutputStream outputStream) {
        return new PrintStream(outputStream, true, StandardCharsets.UTF_8);
    }

    private String projectFile() throws IOException {
        Path projectFile = tempDir.resolve("project.js");

        Files.writeString(projectFile, "// project");

        return projectFile.toString();
    }
}
