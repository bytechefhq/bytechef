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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class AutomationAppCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String INSTANCE =
        """
            {"id":7,"uuid":"instance-uuid","appId":42,"appName":"my-app","workspaceId":1,"environment":"DEVELOPMENT","name":"Development","projectDeploymentId":15,"enabled":true,"url":"https://my-app.example","userAuthMode":"REQUIRED"}""";

    private static final String SECOND_INSTANCE =
        """
            {"id":8,"uuid":"second-instance-uuid","appId":42,"appName":"my-app","workspaceId":1,"environment":"DEVELOPMENT","name":"Partner","projectDeploymentId":16,"enabled":true,"url":"https://partner.example","userAuthMode":"NONE"}""";

    private static final String APP_WITH_TWO_INSTANCES =
        """
            {"id":42,"uuid":"app-uuid","name":"my-app","workspaceId":1,"status":"ACTIVE","instances":[""" + INSTANCE
            + ","
            + SECOND_INSTANCE + "]}";

    private static final String APP = """
        {"id":42,"uuid":"app-uuid","name":"my-app","workspaceId":1,"status":"ACTIVE","instances":[""" + INSTANCE + "]}";

    private static final String CREATED_APP =
        """
            {"id":42,"uuid":"app-uuid","name":"my-app","projectId":5,"workspaceId":1,"kind":"STANDALONE","status":"DRAFT","instances":[]}""";

    private static final String PREVIEW_INSTANCE =
        """
            {"id":9,"uuid":"preview-uuid","appId":42,"appName":"my-app","workspaceId":1,"environment":"DEVELOPMENT","name":"my-app","enabled":true,"hostingTarget":"SELF_HOSTED","userAuthMode":"OPTIONAL"}""";

    private static final String PREVIEW =
        "{\"appInstance\":" + PREVIEW_INSTANCE + ",\"missingNeeds\":[]}";

    private static final String SECRET_KEY = "bca_secret_value_never_printed";

    private static final String APPS_PATH = "/api/automation/v1/apps";

    private static final String PROJECTS_PATH = "/api/automation/v1/projects";

    private static final String PROJECT_PATH = "/api/automation/v1/projects/5";

    private static final String PREVIEW_PATH = "/api/automation/v1/apps/42/preview";

    private static final String PREVIEW_KEY_PATH = "/api/automation/v1/apps/42/preview/secret-key";

    private static final String DEPLOYMENT_APPS_PATH = "/api/automation/v1/project-deployments/15/apps";

    private static final String INSTANCES_PATH = "/api/automation/v1/app-instances";

    private static final String BINDINGS =
        """
            [{"id":1,"appId":42,"bindingKey":"crm","connectionId":12,"connectionName":"HubSpot prod","componentName":"hubspot","connectionVersion":1,"actionNames":["createContact"],"toolNames":["searchContacts"],"proxyEnabled":true,"proxyAllowedMethods":["GET"]}]""";

    private static final String BINDABLE_CONNECTIONS =
        """
            [{"id":12,"name":"HubSpot prod","componentName":"hubspot","connectionVersion":1,"componentVersion":3,"usable":true}]""";

    private static final String WORKFLOW_BINDINGS =
        """
            [{"id":3,"appId":42,"workflowKey":"onboard-customer","projectDeploymentId":7,"projectDeploymentName":"Onboarding","workflowUuid":"wf-uuid","workflowName":"Onboard customer","available":true}]""";

    private static final String ROTATED_KEY = "bca_rotated_value_never_printed";

    private static final String ROTATED =
        "{\"appInstance\":" + PREVIEW_INSTANCE + ",\"secretKey\":\"" + ROTATED_KEY + "\"}";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

    @FunctionalInterface
    interface RefusedInvocation {

        void run(Commands commands, String host) throws Exception;
    }

    record Commands(AutomationAppCommand app, AutomationAppInstanceCommand instance) {
    }

    private Commands commands(Path workingDirectory) {
        AutomationAppInstanceCommand automationAppInstanceCommand = new AutomationAppInstanceCommand();

        automationAppInstanceCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppInstanceCommand.setEnvironmentVariables(Map.of());
        automationAppInstanceCommand.setWorkingDirectory(workingDirectory);

        return new Commands(command(workingDirectory), automationAppInstanceCommand);
    }

    private AutomationAppCommand command(Path workingDirectory) {
        AutomationAppCommand automationAppCommand = new AutomationAppCommand();

        automationAppCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppCommand.setEnvironmentVariables(Map.of());
        automationAppCommand.setWorkingDirectory(workingDirectory);
        automationAppCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        return automationAppCommand;
    }

    private String printed() {
        return stdout.toString(StandardCharsets.UTF_8) + stderr.toString(StandardCharsets.UTF_8);
    }

    private static Path linkedAppDirectory(Path appDirectory, String host) throws IOException {
        AppLinkFile.write(appDirectory, new AppLink(42, "instance-uuid", 7, 1, "DEVELOPMENT", host));

        return appDirectory;
    }

    private static final String AGENTS =
        """
            [{"key":"helper","workflowUuid":"a-1","projectDeploymentId":12,"usedAsWorkflow":false,\
            "abilities":{"state":"AVAILABLE","label":"Order helper","tools":[{"label":"Send an email"}]}},\
            {"key":"gone","workflowUuid":"a-2","usedAsWorkflow":false,\
            "abilities":{"state":"UNAVAILABLE","label":"Old helper"}},\
            {"key":"secret","workflowUuid":"a-3","projectDeploymentId":13,"usedAsWorkflow":false,\
            "abilities":{"state":"HIDDEN","label":"Secret helper"}},\
            {"key":"broken","workflowUuid":"a-5","usedAsWorkflow":false,\
            "abilities":{"state":"UNREADABLE","label":"Broken helper"}},\
            {"key":"onboard-customer","workflowUuid":"a-4","usedAsWorkflow":true,\
            "abilities":{"state":"AVAILABLE","label":"Onboarding"}}]""";

    private static final String API_COLLECTION_BINDINGS =
        """
            [{"id":5,"appId":42,"apiCollectionId":9,"name":"Orders API","contextPath":"orders","collectionVersion":2,"projectId":3,"projectName":"Orders","available":true}]""";

    private static Map<String, RoutedStubApi.Response> statusRoutes(int bindableStatus, String bindableBody) {
        return Map.of(
            "GET " + APPS_PATH + "/42", RoutedStubApi.response(200, APP),
            "GET " + INSTANCES_PATH + "/7", RoutedStubApi.response(200, INSTANCE),
            "GET " + INSTANCES_PATH + "/7/connections", RoutedStubApi.response(200, BINDINGS),
            "GET " + INSTANCES_PATH + "/7/bindable-connections", RoutedStubApi.response(bindableStatus, bindableBody),
            "GET " + INSTANCES_PATH + "/7/agents", RoutedStubApi.response(200, AGENTS),
            "GET " + INSTANCES_PATH + "/7/workflows", RoutedStubApi.response(200, WORKFLOW_BINDINGS),
            "GET " + INSTANCES_PATH + "/7/api-collections", RoutedStubApi.response(200, API_COLLECTION_BINDINGS),
            "GET " + INSTANCES_PATH + "/7/confirmed-needs", RoutedStubApi.response(200, "{\"needs\":[]}"));
    }

    private static Map<String, RoutedStubApi.Response> previewRoutes(String app) {
        return Map.of(
            "GET " + APPS_PATH + "/42", RoutedStubApi.response(200, app),
            "GET " + PREVIEW_PATH, RoutedStubApi.response(200, PREVIEW),
            "GET " + INSTANCES_PATH + "/9", RoutedStubApi.response(200, PREVIEW_INSTANCE),
            "GET " + INSTANCES_PATH + "/9/connections", RoutedStubApi.response(200, "[]"),
            "GET " + INSTANCES_PATH + "/9/bindable-connections", RoutedStubApi.response(200, "[]"),
            "GET " + INSTANCES_PATH + "/9/agents", RoutedStubApi.response(200, "[]"),
            "GET " + INSTANCES_PATH + "/9/workflows", RoutedStubApi.response(200, "[]"),
            "GET " + INSTANCES_PATH + "/9/api-collections", RoutedStubApi.response(200, "[]"),
            "GET " + APPS_PATH + "/42/draft", RoutedStubApi.response(200, "{\"appId\":42}"));
    }

    private static Map<String, RoutedStubApi.Response> createRoutes() {
        return createRoutes(false);
    }

    private static Map<String, RoutedStubApi.Response> createRoutes(boolean codeWorkflow) {
        return Map.of(
            "GET " + PROJECTS_PATH,
            RoutedStubApi.response(
                200, "[{\"id\":5,\"name\":\"Orders\",\"codeWorkflow\":" + codeWorkflow + ",\"lastVersion\":1}]"),
            "GET " + PROJECT_PATH,
            RoutedStubApi.response(
                200, "{\"id\":5,\"name\":\"Orders\",\"codeWorkflow\":" + codeWorkflow + ",\"lastVersion\":1,"
                    + "\"versions\":[{\"version\":1,\"status\":\"DRAFT\"}],\"workflows\":[]}"),
            "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
            "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED));
    }

    @Test
    void testCreateIsRefusedOutsideDevelopmentBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            createRoutes())) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "PRODUCTION", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("DEVELOPMENT only"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testDevelopmentIsRequiredWhenTheEnvironmentComesFromTheEnvironmentVariable() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            createRoutes())) {

            AutomationAppCommand automationAppCommand = command(tempDir);

            automationAppCommand.setEnvironmentVariables(Map.of("BYTECHEF_ENVIRONMENT", "STAGING"));

            CliException cliException = assertThrows(
                CliException.class,
                () -> automationAppCommand.create(
                    "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", null, 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("STAGING"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testCreateOfAStandaloneAppPrintsThePreviewKeyOnceAndWritesNoFile() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            command(tempDir).create(
                "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", null, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(42, result.get("id")
                .asLong());
            assertEquals(5, result.get("projectId")
                .asLong());
            assertEquals("STANDALONE", result.get("kind")
                .asText());
            assertEquals(9, result.get("previewInstanceId")
                .asLong());
            assertEquals(ROTATED_KEY, result.get("secretKey")
                .asText());
            assertEquals(
                List.of("POST " + APPS_PATH, "POST " + PREVIEW_KEY_PATH, "GET " + PROJECT_PATH),
                stub.requests()
                    .stream()
                    .map(request -> request.method() + " " + request.path())
                    .toList());
            assertFalse(Files.exists(tempDir.resolve(".env.local")));
            assertFalse(Files.exists(AppLinkFile.pathIn(tempDir)));
        }
    }

    @Test
    void testCreateOfAnAppRunByByteChefSendsItsKind() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            command(tempDir).create(
                "5", "my-app", null, "BYTECHEF", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                "json");

            JsonNode requestBody = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", APPS_PATH)
                    .orElseThrow()
                    .body());

            assertEquals("BYTECHEF", requestBody.get("kind")
                .asText());
            assertTrue(stub.lastRequest("POST", PREVIEW_KEY_PATH)
                .isEmpty());
        }
    }

    @Test
    void testCreateRefusesAnUnknownHostingTargetBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            createRoutes())) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "NETLIFY", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("VERCEL, SELF_HOSTED or BYTECHEF"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testListSendsTheWorkspaceAndTheDevelopmentHeader() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APPS_PATH, RoutedStubApi.response(200, "[" + APP + "]")))) {

            command(tempDir).appList(null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            RoutedStubApi.Request request = stub.lastRequest("GET", APPS_PATH)
                .orElseThrow();

            assertEquals("workspaceId=1", request.query());
            assertEquals("DEVELOPMENT", request.environment());
            assertTrue(stdout.toString(StandardCharsets.UTF_8)
                .contains("my-app"));
        }
    }

    @Test
    void testListIsRegisteredWithTheShell() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APPS_PATH, RoutedStubApi.response(200, "[]")))) {

            int exitCode = CliApplication.execute(
                "automation", "app", "list", "--host", stub.host(), "--token", "btc_x", "--environment",
                "DEVELOPMENT", "--workspace-id", "1");

            assertEquals(0, exitCode);
            assertTrue(stub.lastRequest("GET", APPS_PATH)
                .isPresent());
        }
    }

    @Test
    void testListAndStatusWorkInProduction() throws Exception {
        String productionInstance = INSTANCE.replace("DEVELOPMENT", "PRODUCTION");
        String productionApp = APP.replace("DEVELOPMENT", "PRODUCTION");

        Map<String, RoutedStubApi.Response> routes = new HashMap<>(statusRoutes(200, BINDABLE_CONNECTIONS));

        routes.put("GET " + APPS_PATH, RoutedStubApi.response(200, "[" + productionApp + "]"));
        routes.put("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, productionApp));
        routes.put("GET " + INSTANCES_PATH + "/7", RoutedStubApi.response(200, productionInstance));

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            int exitCode = CliApplication.execute(
                "automation", "app", "list", "--host", stub.host(), "--token", "btc_x", "--environment",
                "PRODUCTION", "--workspace-id", "1");

            assertEquals(0, exitCode);
            assertEquals("PRODUCTION", stub.lastRequest("GET", APPS_PATH)
                .orElseThrow()
                .environment());

            Path workingDirectory = Files.createDirectories(tempDir.resolve("unlinked"));

            command(workingDirectory).status(42L, null, null, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals("PRODUCTION", result.get("app")
                .get("environment")
                .asText());
            assertEquals(7, result.get("app")
                .get("instanceId")
                .asLong());
            assertTrue(stub.requests()
                .stream()
                .allMatch(request -> "GET".equals(request.method()) && "PRODUCTION".equals(request.environment())));
        }
    }

    @Test
    void testListAndStatusNameTheProfilesEnvironmentWhenTheKeyIsRefused() throws Exception {
        String unauthorized = "{\"code\":\"UNAUTHORIZED\",\"message\":\"Invalid key\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APPS_PATH, RoutedStubApi.response(401, unauthorized),
                "GET " + APPS_PATH + "/42", RoutedStubApi.response(401, unauthorized)))) {

            CliException listException = assertThrows(
                CliException.class,
                () -> command(tempDir).appList(null, stub.host(), "btc_x", "PRODUCTION", 1L, "json"));
            CliException statusException = assertThrows(
                CliException.class,
                () -> command(tempDir).status(42L, null, null, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json"));

            assertTrue(listException.getMessage()
                .contains("created in PRODUCTION"), listException.getMessage());
            assertTrue(statusException.getMessage()
                .contains("created in PRODUCTION"), statusException.getMessage());
        }
    }

    static Stream<Arguments> mutationsRefusedOutsideDevelopment() {
        return Stream.of(
            refused(
                "app create",
                (commands, host) -> commands.app()
                    .create("5", "my-app", null, "VERCEL", null, false, null, host, "btc_x", "STAGING", 1L,
                        "json")),
            refused(
                "app link",
                (commands, host) -> commands.app()
                    .link(42L, null, null, null, host, "btc_x", "PRODUCTION", 1L, "json")),
            refused(
                "app key rotate",
                (commands, host) -> commands.app()
                    .keyRotate(null, null, true, null, null, host, "btc_x", "PRODUCTION", 1L, "json")));
    }

    private static Arguments refused(String name, RefusedInvocation refusedInvocation) {
        return Arguments.of(Named.of(name, refusedInvocation));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mutationsRefusedOutsideDevelopment")
    void testMutationsAreRefusedLocallyOutsideDevelopment(RefusedInvocation refusedInvocation) throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + INSTANCES_PATH + "/7/secret-key", RoutedStubApi.response(200, ROTATED)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());
            Commands commands = commands(appDirectory);

            CliException cliException = assertThrows(
                CliException.class, () -> refusedInvocation.run(commands, stub.host()));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("DEVELOPMENT only"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
            assertFalse(Files.exists(appDirectory.resolve(".env.local")));
            assertFalse(Files.exists(appDirectory.resolve(".env.partner")));
        }
    }

    @Test
    void testStatusFindsTheAppByWalkingUpAndRendersJson() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());
            Path nestedDirectory = Files.createDirectories(appDirectory.resolve("src/routes"));

            command(nestedDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));
            JsonNode connection = result.get("connections")
                .get(0);
            JsonNode workflow = result.get("workflows")
                .get(0);

            assertEquals(42, result.get("app")
                .get("id")
                .asLong());
            assertEquals("crm", connection.get("bindingKey")
                .asText());
            assertEquals(3, connection.get("componentVersion")
                .asInt());
            assertEquals("createContact", connection.get("actions")
                .get(0)
                .asText());
            assertEquals("onboard-customer", workflow.get("workflowKey")
                .asText());
            assertTrue(workflow.get("available")
                .asBoolean());
        }
    }

    @Test
    void testStatusShowsTheAgentsWithoutTheirTools() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode agents = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .get("agents");

            assertEquals(4, agents.size());
            assertEquals("helper", agents.at("/0/key")
                .asText());
            assertEquals("Order helper", agents.at("/0/label")
                .asText());
            assertEquals(12, agents.at("/0/projectDeploymentId")
                .asLong());
            assertTrue(agents.at("/0/available")
                .asBoolean());
            assertFalse(agents.at("/1/available")
                .asBoolean());
            assertTrue(agents.at("/2/available")
                .isNull());
            assertTrue(agents.at("/3/available")
                .isNull());

            stdout.reset();

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.contains("AGENT KEY"), rendered);
            assertTrue(rendered.contains("Order helper"), rendered);
            assertTrue(rendered.contains("not shown"), rendered);
            assertFalse(rendered.contains("Send an email"), rendered);
        }
    }

    @Test
    void testStatusOfAnAppWithoutAgentsSaysNone() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(APP))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, 9L, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.matches("(?s).*Agents\\R\\(none\\).*"), rendered);
        }
    }

    @Test
    void testStatusShowsApiCollectionsAndEndpoints() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode apiCollection = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .get("apiCollections")
                .get(0);

            assertEquals(9, apiCollection.get("apiCollectionId")
                .asLong());
            assertEquals("Orders API", apiCollection.get("name")
                .asText());
            assertEquals("v2/orders", apiCollection.get("path")
                .asText());
            assertTrue(apiCollection.get("available")
                .asBoolean());

            stdout.reset();

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.contains("API collections"), rendered);
            assertTrue(rendered.contains("v2/orders"), rendered);
        }
    }

    @Test
    void testStatusShowsNoComponentVersionWhenTheLookupIsForbidden() throws Exception {
        String forbidden = """
            {"code":"ACCESS_DENIED","message":"Access Denied"}""";

        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(403, forbidden))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertTrue(result.get("connections")
                .get(0)
                .get("componentVersion")
                .isNull());
            assertTrue(
                stderr.toString(StandardCharsets.UTF_8)
                    .contains("Notice: connection versions are not shown"),
                stderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testStatusPrintsNoVersionNoticeWhenTheLookupIsAllowed() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertFalse(
                stderr.toString(StandardCharsets.UTF_8)
                    .contains("connection versions are not shown"),
                stderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testStatusTableOutputShowsBothBindingKinds() throws Exception {
        String forbidden = """
            {"code":"ACCESS_DENIED","message":"Access Denied"}""";

        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(403, forbidden))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.contains("BINDING KEY"), rendered);
            assertTrue(rendered.contains("crm"), rendered);
            assertTrue(rendered.contains("none"), rendered);
            assertTrue(rendered.contains("onboard-customer"), rendered);
        }
    }

    @Test
    void testStatusRefusesAnAppJsonWrittenForAnotherHost() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), "http://other.example");

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("another ByteChef target"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testStatusWithoutAppJsonOrAppIdSaysWhatToDo() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("--app-id"), cliException.getMessage());
        }
    }

    @Test
    void testLinkRefusesWhenAppJsonAlreadyExistsBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, APP)))) {

            linkedAppDirectory(tempDir, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).link(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("app.json"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testCreateWithAnUnreadableReplySaysTheAppMayExistWithoutTheKey() throws Exception {
        String unreadable = "{\"id\":\"" + SECRET_KEY + "\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + APPS_PATH, RoutedStubApi.response(201, unreadable)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("bytechef automation app list"), cliException.getMessage());
            assertFalse(cliException.getMessage()
                .contains(SECRET_KEY), cliException.getMessage());
            assertFalse(printed().contains(SECRET_KEY));
            assertFalse(Files.exists(tempDir.resolve(".env.local")));
            assertFalse(Files.exists(AppLinkFile.pathIn(tempDir)));
        }
    }

    @Test
    void testCreateOnAnUnreachableHostSaysTheRequestDidNotReachByteChef() throws Exception {
        String host;

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            host = stub.host();
        }

        CliException cliException = assertThrows(
            CliException.class,
            () -> command(tempDir).create(
                "5", "my-app", null, "VERCEL", null, false, null, host, "btc_x", "DEVELOPMENT", 1L, "json"));

        assertEquals(1, cliException.exitCode());
        assertTrue(cliException.getMessage()
            .startsWith("Cannot reach ByteChef: "), cliException.getMessage());
        assertFalse(cliException.getMessage()
            .contains("app list"), cliException.getMessage());
    }

    @Test
    void testCreateSurfacesAServerErrorAndWritesNothing() throws Exception {
        String serverError = """
            {"code":"INTERNAL_ERROR","message":"Something broke."}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + APPS_PATH, RoutedStubApi.response(500, serverError)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("HTTP 500"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("INTERNAL_ERROR"), cliException.getMessage());
            assertFalse(Files.exists(tempDir.resolve(".env.local")));
            assertFalse(Files.exists(AppLinkFile.pathIn(tempDir)));
        }
    }

    @Test
    void testCreateForbiddenNamesTheAdminRole() throws Exception {
        String forbidden = """
            {"code":"ACCESS_DENIED","message":"Access Denied"}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + APPS_PATH, RoutedStubApi.response(403, forbidden)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("workspace admin role in DEVELOPMENT"), cliException.getMessage());
        }
    }

    @Test
    void testStatusNamesAMalformedAppJsonOnce() throws Exception {
        Path appDirectory = Files.createDirectories(tempDir.resolve("app/.bytechef"));

        Files.writeString(appDirectory.resolve("app.json"), "{not json");

        try (RoutedStubApi stub = RoutedStubApi.start(statusRoutes(200, BINDABLE_CONNECTIONS))) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory.getParent()).status(
                    null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            String message = cliException.getMessage();

            assertTrue(message.startsWith("Cannot read "), message);
            assertEquals(message.indexOf("Cannot read"), message.lastIndexOf("Cannot read"), message);
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testStatusShowsEveryInstanceWithItsSignInMode() throws Exception {
        Map<String, RoutedStubApi.Response> routes = new HashMap<>(statusRoutes(200, BINDABLE_CONNECTIONS));

        routes.put("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, APP_WITH_TWO_INSTANCES));

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));
            JsonNode instances = result.get("instances");

            assertEquals(2, instances.size());
            assertEquals(7, instances.get(0)
                .get("id")
                .asLong());
            assertEquals("REQUIRED", instances.get(0)
                .get("userAuthMode")
                .asText());
            assertEquals("Partner", instances.get(1)
                .get("name")
                .asText());
            assertEquals("NONE", instances.get(1)
                .get("userAuthMode")
                .asText());
            assertEquals("REQUIRED", result.get("app")
                .get("userAuthMode")
                .asText());

            stdout.reset();

            command(appDirectory).status(null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.contains("Instances"), rendered);
            assertTrue(rendered.contains("SIGN-IN"), rendered);
            assertTrue(rendered.contains("Partner"), rendered);
            assertTrue(rendered.contains("NONE"), rendered);
        }
    }

    @Test
    void testStatusNarrowsToTheInstanceNamedByInstanceId() throws Exception {
        Map<String, RoutedStubApi.Response> routes = new HashMap<>();

        routes.put(
            "GET " + APPS_PATH + "/42",
            RoutedStubApi.response(200, APP_WITH_TWO_INSTANCES.replace("DEVELOPMENT", "PRODUCTION")));
        routes.put(
            "GET " + INSTANCES_PATH + "/8",
            RoutedStubApi.response(200, SECOND_INSTANCE.replace("DEVELOPMENT", "PRODUCTION")));
        routes.put("GET " + INSTANCES_PATH + "/8/connections", RoutedStubApi.response(200, "[]"));
        routes.put("GET " + INSTANCES_PATH + "/8/bindable-connections", RoutedStubApi.response(200, "[]"));
        routes.put("GET " + INSTANCES_PATH + "/8/agents", RoutedStubApi.response(200, "[]"));
        routes.put("GET " + INSTANCES_PATH + "/8/workflows", RoutedStubApi.response(200, "[]"));
        routes.put("GET " + INSTANCES_PATH + "/8/api-collections", RoutedStubApi.response(200, "[]"));
        routes.put("GET " + INSTANCES_PATH + "/8/confirmed-needs", RoutedStubApi.response(200, "{\"needs\":[]}"));

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            Path workingDirectory = Files.createDirectories(tempDir.resolve("unlinked"));

            command(workingDirectory).status(42L, null, 8L, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(8, result.get("app")
                .get("instanceId")
                .asLong());
            assertEquals("NONE", result.get("app")
                .get("userAuthMode")
                .asText());
        }
    }

    @Test
    void testSeveralInstancesSuggestTheDeploymentOrTheInstanceId() throws Exception {
        String productionApp = APP_WITH_TWO_INSTANCES.replace("DEVELOPMENT", "PRODUCTION");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, productionApp)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).status(42L, null, null, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json"));

            String message = cliException.getMessage();

            assertTrue(message.contains("--instance-id"), message);
            assertTrue(message.contains("--project-deployment"), message);
            assertFalse(message.contains("app link"), message);
        }
    }

    @Test
    void testInstanceIdOfAnotherAppIsRefusedWithTheInstancesOfThisApp() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APPS_PATH + "/42", RoutedStubApi.response(200, APP_WITH_TWO_INSTANCES),
                "GET " + INSTANCES_PATH + "/99",
                RoutedStubApi.response(
                    404, "{\"code\":\"APP_INSTANCE_NOT_FOUND\",\"message\":\"App instance 99 not found\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).status(42L, null, 99L, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            String message = cliException.getMessage();

            assertEquals(1, cliException.exitCode());
            assertTrue(message.contains("no instance 99"), message);
            assertTrue(message.contains("instance 8 Partner"), message);
        }
    }

    @Test
    void testLinkWithInstanceIdLinksThatInstance() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, APP_WITH_TWO_INSTANCES)))) {

            command(tempDir).link(42L, null, 8L, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            AppLink appLink = AppLinkFile.read(tempDir);

            assertEquals(8, appLink.instanceId());
            assertEquals("second-instance-uuid", appLink.uuid());
        }
    }

    @Test
    void testAppIdOverridesALinkFileWrittenForAnotherEnvironment() throws Exception {
        String productionApp = APP.replace("DEVELOPMENT", "PRODUCTION");

        Map<String, RoutedStubApi.Response> routes = new HashMap<>(statusRoutes(200, BINDABLE_CONNECTIONS));

        routes.put("GET " + APPS_PATH + "/42", RoutedStubApi.response(200, productionApp));

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).status(42L, null, null, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(7, result.get("app")
                .get("instanceId")
                .asLong());
        }
    }

    @Test
    void testCreateByProjectNameUsesTheExistingProject() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[{\"id\":4,\"name\":\"Other\"},"
                    + "{\"id\":5,\"name\":\"Orders\"}]"),
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            command(tempDir).create(
                "Orders", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(5, result.get("projectId")
                .asLong());
            assertTrue(stub.requests()
                .stream()
                .noneMatch(request -> "POST".equals(request.method()) && request.path()
                    .endsWith("/projects")));
        }
    }

    @Test
    void testCreateWithAnEnvFileWritesThePreviewKeyWithoutPrintingIt() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            command(tempDir).create(
                "5", "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                "json");

            assertTrue(Files.readString(tempDir.resolve(".env.local"))
                .contains("BYTECHEF_APP_KEY=" + ROTATED_KEY));
            assertFalse(printed().contains(ROTATED_KEY), printed());
        }
    }

    @Test
    void testCreateRefusesToReplaceTheKeyOfAnotherApp() throws Exception {
        Path envFile = Files.writeString(tempDir.resolve(".env.local"), "OTHER=1\nBYTECHEF_APP_KEY=old\n");

        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("--overwrite"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
            assertEquals("OTHER=1\nBYTECHEF_APP_KEY=old\n", Files.readString(envFile));

            command(tempDir).create(
                "5", "my-app", null, "VERCEL", ".env.local", true, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                "json");

            assertTrue(Files.readString(envFile)
                .contains("BYTECHEF_APP_KEY=" + ROTATED_KEY));
        }
    }

    @Test
    void testCreateFillsAnEmptyKeyOfTheEnvFile() throws Exception {
        Path envFile = Files.writeString(tempDir.resolve(".env.local"), "BYTECHEF_APP_KEY=\n");

        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            command(tempDir).create(
                "5", "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                "json");

            assertTrue(Files.readString(envFile)
                .contains("BYTECHEF_APP_KEY=" + ROTATED_KEY));
        }
    }

    @Test
    void testCreateWithAnEnvFileInADirectoryLinkedToAnotherAppIsRefused() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).create(
                    "5", "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("links this directory to another app"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testKeyRotateOfThePreviewPrintsTheKeyOnce() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            command(appDirectory).keyRotate(
                null, null, true, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(42, result.get("id")
                .asLong());
            assertEquals(9, result.get("instanceId")
                .asLong());
            assertEquals(ROTATED_KEY, result.get("secretKey")
                .asText());
            assertFalse(Files.exists(appDirectory.resolve(".env.local")));
        }
    }

    @Test
    void testKeyRotateIntoAnEnvFileWritesItInTheAppDirectoryAndNeverPrintsTheKey() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());
            Path nestedDirectory = Files.createDirectories(appDirectory.resolve("src/routes"));

            Files.writeString(appDirectory.resolve(".env.local"), "OTHER=1\nBYTECHEF_APP_KEY=old\n");

            command(nestedDirectory).keyRotate(
                null, null, true, ".env.local", null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(
                "OTHER=1\nBYTECHEF_APP_KEY=" + ROTATED_KEY + "\nBYTECHEF_URL=" + stub.host() + "\n",
                Files.readString(appDirectory.resolve(".env.local")));
            assertFalse(Files.exists(nestedDirectory.resolve(".env.local")));
            assertFalse(printed().contains(ROTATED_KEY), printed());

            if (appDirectory.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix")) {

                assertEquals(
                    PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(appDirectory.resolve(".env.local")));
            }
        }
    }

    @Test
    void testKeyRotateWriteFailureNamesTheNextStepWithoutTheKey() throws Exception {
        String unwritableKey = "{\"appInstance\":" + INSTANCE + ",\"secretKey\":\"bca_split\\nkey\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, unwritableKey)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).keyRotate(
                    null, null, true, ".env.local", null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("run the command again"), cliException.getMessage());
            assertFalse(cliException.getMessage()
                .contains("bca_split"), cliException.getMessage());
            assertFalse(printed().contains("bca_split"), printed());
        }
    }

    @Test
    void testKeyRotateRefusesADirectoryEnvFileBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            Files.createDirectories(appDirectory.resolve("env-dir/inside"));

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).keyRotate(
                    null, null, true, "env-dir", null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("is a directory"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testKeyRotateNeedsEitherThePreviewOrAProjectDeployment() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException neither = assertThrows(
                CliException.class,
                () -> command(tempDir).keyRotate(
                    42L, null, false, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));
            CliException both = assertThrows(
                CliException.class,
                () -> command(tempDir).keyRotate(
                    42L, 15L, true, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertTrue(neither.getMessage()
                .contains("--preview or --project-deployment"), neither.getMessage());
            assertTrue(both.getMessage()
                .contains("--preview or --project-deployment"), both.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testKeyRotateOfAProjectDeploymentWorksInProduction() throws Exception {
        String deploymentApps =
            "[{\"id\":6,\"appId\":41,\"environment\":\"PRODUCTION\"},{\"id\":7,\"appId\":42,"
                + "\"environment\":\"PRODUCTION\",\"projectDeploymentId\":15}]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "POST " + INSTANCES_PATH + "/7/secret-key",
                RoutedStubApi.response(200, ROTATED.replace(PREVIEW_INSTANCE, INSTANCE))))) {

            command(tempDir).keyRotate(
                42L, 15L, false, null, null, stub.host(), "btc_x", "PRODUCTION", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(ROTATED_KEY, result.get("secretKey")
                .asText());
            assertEquals("PRODUCTION", stub.lastRequest("POST", INSTANCES_PATH + "/7/secret-key")
                .orElseThrow()
                .environment());
        }
    }

    @Test
    void testKeyRotateWithAnUnreadableReplySaysTheKeyMayBeRotatedWithoutTheKey() throws Exception {
        String unreadable = "{\"appInstance\":{\"id\":\"" + ROTATED_KEY + "\"},\"secretKey\":\"" + ROTATED_KEY + "\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, unreadable)))) {

            Path appDirectory = linkedAppDirectory(tempDir.resolve("app"), stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).keyRotate(
                    null, null, true, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("may already be rotated"), cliException.getMessage());
            assertFalse(cliException.getMessage()
                .contains(ROTATED_KEY), cliException.getMessage());
            assertFalse(printed().contains(ROTATED_KEY));
        }
    }

    @Test
    void testLinkOfANewAppLinksItsPreviewWithoutAKey() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(CREATED_APP))) {
            command(tempDir).link(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(new AppLink(42, "preview-uuid", 9, 1, "DEVELOPMENT", stub.host()), AppLinkFile.read(tempDir));
            assertFalse(Files.exists(tempDir.resolve(".env.local")));
        }
    }

    @Test
    void testLinkOfADeployedAppStillLinksItsPreview() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(APP))) {
            command(tempDir).link(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(9, AppLinkFile.read(tempDir)
                .instanceId());
        }
    }

    @Test
    void testLinkWithTheInstanceIdOfThePreviewLinksIt() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(CREATED_APP))) {
            command(tempDir).link(42L, null, 9L, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(9, AppLinkFile.read(tempDir)
                .instanceId());
        }
    }

    @Test
    void testLinkWithAProjectDeploymentLinksItsInstance() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, "[" + INSTANCE + "]")))) {

            command(tempDir).link(42L, 15L, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(new AppLink(42, "instance-uuid", 7, 1, "DEVELOPMENT", stub.host()), AppLinkFile.read(tempDir));
        }
    }

    @Test
    void testLinkOfAnAppTheServerRefusesWritesNothing() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PREVIEW_PATH,
                RoutedStubApi.response(404, "{\"code\":\"APP_NOT_FOUND\",\"message\":\"App 42 not found\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).link(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json"));

            assertTrue(cliException.getMessage()
                .contains("APP_NOT_FOUND"), cliException.getMessage());
            assertFalse(Files.exists(AppLinkFile.pathIn(tempDir)));
        }
    }

    @Test
    void testStatusOfANewAppShowsItsPreview() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(CREATED_APP))) {
            command(tempDir).status(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            JsonNode result = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

            assertEquals(9, result.get("app")
                .get("instanceId")
                .asLong());
            assertEquals(0, result.get("instances")
                .size());
        }
    }

    @Test
    void testStatusOfADeployedAppShowsThePreviewUnlessADeploymentIsNamed() throws Exception {
        Map<String, RoutedStubApi.Response> routes = new HashMap<>(statusRoutes(200, BINDABLE_CONNECTIONS));

        routes.putAll(previewRoutes(APP));
        routes.put("GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, "[" + INSTANCE + "]"));

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            command(tempDir).status(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(9, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .at("/app/instanceId")
                .asLong());

            stdout.reset();

            command(tempDir).status(42L, 15L, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(7, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .at("/app/instanceId")
                .asLong());
        }
    }

    @Test
    void testStatusWithTheInstanceIdOfThePreviewShowsIt() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(previewRoutes(CREATED_APP))) {
            command(tempDir).status(42L, null, 9L, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(9, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .at("/app/instanceId")
                .asLong());
        }
    }

    @Test
    void testStatusRefusesAnAppIdOfAnotherWorkspaceAfterFetchingOnlyThePreview() throws Exception {
        String otherWorkspacePreview = PREVIEW.replace("\"workspaceId\":1", "\"workspaceId\":2");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + PREVIEW_PATH, RoutedStubApi.response(200, otherWorkspacePreview)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).status(42L, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("is in workspace 2"), cliException.getMessage());
            assertEquals(List.of("GET " + PREVIEW_PATH), stub.requests()
                .stream()
                .map(request -> request.method() + " " + request.path())
                .toList());
        }
    }

    @Test
    void testCreateByProjectNameIgnoresTheCaseLikeTheServer() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[{\"id\":5,\"name\":\"Sales\"}]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":6}"),
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            command(tempDir).create(
                "sales", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(5, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .get("projectId")
                .asLong());
            assertTrue(stub.lastRequest("POST", PROJECTS_PATH)
                .isEmpty());
        }
    }

    @Test
    void testCreateRefusesAProjectNameThatSeveralProjectsHave() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(
                    200, "[{\"id\":5,\"name\":\"Sales\"},{\"id\":8,\"name\":\"sales\"},"
                        + "{\"id\":9,\"name\":\"Other\"}]"),
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "Sales", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("5, 8"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("--project"), cliException.getMessage());
            assertTrue(stub.requests()
                .stream()
                .allMatch(request -> "GET".equals(request.method())));
        }
    }

    @Test
    void testCreateNamesTheCreatedProjectWhenTheAppIsRefused() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":5}"),
                "POST " + APPS_PATH,
                RoutedStubApi.response(403, "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "Sales", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("ACCESS_DENIED"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("Project 5 'Sales' was created"), cliException.getMessage());
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {
        403, 500, 200
    })
    void testCreateNamesTheCreatedProjectAndAppWhenTheKeyFails(int status) throws Exception {
        String body = status == 200 ? "{\"appInstance\":{\"id\":9}}"
            : "{\"code\":\"KEY_REFUSED\",\"message\":\"No key\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":5}"),
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(status, body)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "Sales", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            String message = cliException.getMessage();

            assertTrue(message.contains("Project 5 'Sales' was created"), message);
            assertTrue(message.contains("App 42 'my-app' was created"), message);
            assertTrue(message.contains("bytechef automation app key rotate --app-id 42 --preview"), message);
            assertFalse(printed().contains("null"), printed());
        }
    }

    @Test
    void testCreateWithAnUnwritableEnvFileDoesNotSpeakOfAPreviousKey() throws Exception {
        String unwritableKey = "{\"appInstance\":" + PREVIEW_INSTANCE + ",\"secretKey\":\"bca_split\\nkey\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, unwritableKey)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            String message = cliException.getMessage();

            assertFalse(message.contains("previous key"), message);
            assertFalse(message.contains("bca_split"), message);
            assertTrue(message.contains("App 42 'my-app' was created"), message);
            assertTrue(
                message.contains("bytechef automation app key rotate --app-id 42 --preview --env-file .env.local"),
                message);
        }
    }

    @Test
    void testCreateRefusesAnEnvFileForAnAppRunByByteChefBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "5", "my-app", null, "BYTECHEF", ".env.local", false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L,
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("--env-file"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testCreatePrintsTheProjectIdAndTheCommandThatAppliesWorkflowsToIt() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            command(tempDir).create(
                "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(5, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .get("projectId")
                .asLong());

            String hint = stderr.toString(StandardCharsets.UTF_8);

            assertTrue(
                hint.contains(
                    "'bytechef automation workflow apply bytechef/workflows/<project> --project-id 5 --workspace-id 1 "
                        + "--host " + stub.host() + " --environment DEVELOPMENT'"),
                hint);
            assertTrue(hint.contains("--token"), hint);
            assertFalse(hint.contains("btc_x"), hint);
        }
    }

    @Test
    void testCreateLeavesFlagsThatWereNotPassedOutOfTheCommand() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            AutomationAppCommand automationAppCommand = command(tempDir);

            automationAppCommand.setEnvironmentVariables(
                Map.of(
                    "BYTECHEF_HOST", stub.host(), "BYTECHEF_TOKEN", "btc_x", "BYTECHEF_ENVIRONMENT", "DEVELOPMENT"));
            automationAppCommand.create(
                "5", "my-app", null, "VERCEL", null, false, null, null, null, null, null, "json");

            String hint = stderr.toString(StandardCharsets.UTF_8);

            assertTrue(
                hint.contains(
                    "'bytechef automation workflow apply bytechef/workflows/<project> --project-id 5'"),
                hint);
            assertFalse(hint.contains("--token"), hint);
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "5", "Orders"
    })
    void testCreateInACodeWorkflowProjectDoesNotPointToWorkflowApply(String project) throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes(true))) {
            command(tempDir).create(
                project, "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            String hint = stderr.toString(StandardCharsets.UTF_8);

            assertFalse(hint.contains("workflow apply"), hint);
            assertTrue(
                hint.contains(
                    "'bytechef automation project deploy --project-file <file> --app-id 42 --app-commit <sha> "
                        + "--workspace-id 1 --host " + stub.host() + " --environment DEVELOPMENT'"),
                hint);
            assertFalse(hint.contains("btc_x"), hint);
        }
    }

    @Test
    void testCreateSucceedsWithoutACommandWhenTheProjectCannotBeRead() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECT_PATH, RoutedStubApi.response(500, "{}"),
                "POST " + APPS_PATH, RoutedStubApi.response(201, CREATED_APP),
                "POST " + PREVIEW_KEY_PATH, RoutedStubApi.response(200, ROTATED)))) {

            command(tempDir).create(
                "5", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x", "DEVELOPMENT", 1L, "json");

            assertEquals(42, OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
                .get("id")
                .asLong());

            String hint = stderr.toString(StandardCharsets.UTF_8);

            assertTrue(hint.contains("The app is in project 5."), hint);
            assertFalse(hint.contains("workflow apply"), hint);
        }
    }

    @Test
    void testCreateRefusesAProjectIdThatIsTooLargeBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(createRoutes())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).create(
                    "99999999999999999999", "my-app", null, "VERCEL", null, false, null, stub.host(), "btc_x",
                    "DEVELOPMENT",
                    1L, "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("--project 99999999999999999999 is not a project id"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }
}
