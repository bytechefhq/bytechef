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
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class AutomationAppNeedsCommandTest {

    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String DRAFT_PATH = "/api/automation/v1/apps/42/draft";

    private static final String NEEDS_PATH = "/api/automation/v1/apps/42/draft/needs";

    private static final String COMMIT_PATH = "/api/automation/v1/apps/42/draft/commit";

    private static final String PREVIEW_PATH = "/api/automation/v1/apps/42/preview";

    private static final String CHOICES_PATH = "/api/automation/v1/apps/42/preview/choices";

    private static final String USER_AUTH_PATH = "/api/automation/v1/apps/42/preview/user-auth";

    private static final String DEPLOYMENT_APPS_PATH = "/api/automation/v1/project-deployments/15/apps";

    private static final String CONFIRMED_NEEDS_PATH = "/api/automation/v1/app-instances/7/confirmed-needs";

    private static final String DRAFT =
        """
            {"appId":42,"kind":"STANDALONE","accepted":false,"needsAccepted":false,"gitCommitSha":"0123456789abcdef0123456789abcdef01234567",\
            "needs":{"tables":{"orders":{"tableName":"orders","columns":{"total":"NUMBER"},\
            "operations":["READ"]}},"connections":{"crm":{"componentName":"hubspot","connectionVersion":1}}}}""";

    private static final String PREVIEW =
        """
            {"appInstance":{"id":9,"appId":42,"environment":"DEVELOPMENT"},"workflowProjectDeploymentId":3,\
            "choices":{"appInstanceId":9,"needs":[{"kind":"TABLE","key":"orders","fillingId":11},\
            {"kind":"WORKFLOW","key":"onboard","fillingId":3}]},"missingNeeds":["crm"]}""";

    private static final String CONFIRMED =
        """
            {"appInstanceId":7,"needs":[{"kind":"TABLE","key":"orders","fillingId":11,"usedByLiveVersion":false}]}""";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();

    private AutomationAppNeedsCommand command() {
        return command("");
    }

    private AutomationAppNeedsCommand command(String input) {
        AutomationAppNeedsCommand automationAppNeedsCommand = new AutomationAppNeedsCommand();

        automationAppNeedsCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppNeedsCommand.setEnvironmentVariables(Map.of());
        automationAppNeedsCommand.setWorkingDirectory(tempDir);
        automationAppNeedsCommand.setInput(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
        automationAppNeedsCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        return automationAppNeedsCommand;
    }

    private JsonNode printedJson() throws IOException {
        return OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));
    }

    private static JsonNode body(RoutedStubApi stub, String method, String path) throws IOException {
        return OBJECT_MAPPER.readTree(
            stub.lastRequest(method, path)
                .orElseThrow()
                .body());
    }

    @Test
    void testNeedsSetSendsTheFileAndConnectionsUnaccepted() throws Exception {
        Path needsFile = Files.writeString(
            tempDir.resolve("needs.json"),
            """
                {"tables":{"orders":{"tableName":"orders","columns":{"total":"NUMBER"},"operations":["READ"]}}}""");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            command().needsSet(
                needsFile.toString(), "crm=hubspot:1", false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                "json");

            JsonNode body = body(stub, "PUT", NEEDS_PATH);

            assertFalse(body.get("accept")
                .asBoolean());
            assertEquals("orders", body.at("/needs/tables/orders/tableName")
                .asText());
            assertEquals("hubspot", body.at("/needs/connections/crm/componentName")
                .asText());
            assertEquals(1, body.at("/needs/connections/crm/connectionVersion")
                .asInt());
            assertEquals("DEVELOPMENT", stub.lastRequest("PUT", NEEDS_PATH)
                .orElseThrow()
                .environment());
            assertFalse(printedJson().get("needsAccepted")
                .asBoolean());
        }
    }

    @Test
    void testNeedsSetSendsTheLinksOfTheFile() throws Exception {
        String needs = """
            {"tables":{"orders":{"tableName":"orders","columns":{"customer":"LINK"},"links":{"customer":\
            {"tableName":"customers","columns":{"name":"STRING"},"labelColumn":"name"}}}}}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, "{\"appId\":42,\"needs\":" + needs + "}")))) {

            command(needs).needsSet("-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertEquals("customers", body(stub, "PUT", NEEDS_PATH).at("/needs/tables/orders/links/customer/tableName")
                .asText());
            assertEquals("name", printedJson().at("/needs/tables/orders/links/customer/labelColumn")
                .asText());
        }
    }

    @Test
    void testFileWithoutAgentsNamesTheKeptOnes() throws Exception {
        String draft = """
            {"appId":42,"needs":{"agents":{"helper":{"projectUuid":"p-1","workflowUuid":"a-1","label":"Helper"}}},\
            "keptAgents":["helper","writer"]}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, draft)))) {

            command("{\"tables\":{}}").needsSet(
                "-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode body = body(stub, "PUT", NEEDS_PATH);

            assertTrue(body.has("needs"));
            assertFalse(body.get("needs")
                .has("agents"), body.toString());
            assertEquals("helper", printedJson().at("/keptAgents/0")
                .asText());
            assertEquals("Helper", printedJson().at("/needs/agents/helper/label")
                .asText());

            String notice = stderr.toString(StandardCharsets.UTF_8);

            assertEquals("Notice: the file does not mention agents. The app keeps: helper, writer.", notice.trim());
        }
    }

    @Test
    void testConnectionsWithoutAFileKeepTheAgents() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, "{\"appId\":42,\"keptAgents\":[\"helper\"]}")))) {

            command().needsSet(
                null, "crm=hubspot:1", false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertFalse(body(stub, "PUT", NEEDS_PATH).get("needs")
                .has("agents"));
            assertEquals("helper", printedJson().at("/keptAgents/0")
                .asText());
        }
    }

    @Test
    void testFileWithEmptyAgentsSendsThem() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            command("{\"agents\":{}}").needsSet(
                "-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode agents = body(stub, "PUT", NEEDS_PATH).at("/needs/agents");

            assertTrue(agents.isObject());
            assertTrue(agents.isEmpty());
            assertEquals("", stderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testFileWithAgentsSendsThem() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            command("{\"agents\":{\"helper\":{\"projectUuid\":\"p-1\",\"workflowUuid\":\"a-1\"}}}").needsSet(
                "-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode agent = body(stub, "PUT", NEEDS_PATH).at("/needs/agents/helper");

            assertEquals("p-1", agent.get("projectUuid")
                .asText());
            assertEquals("a-1", agent.get("workflowUuid")
                .asText());
        }
    }

    @Test
    void testUnknownFieldOfAnAgentIsRefused() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command("{\"agents\":{\"helper\":{\"projectDeploymentId\":1}}}").needsSet(
                    "-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json"));

            assertTrue(cliException.getMessage()
                .contains("the key 'projectDeploymentId' is not known"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testConfirmSendsTheDeploymentOfAnAgent() throws Exception {
        String deploymentApps =
            "[{\"id\":7,\"appId\":42,\"environment\":\"PRODUCTION\",\"projectDeploymentId\":15}]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "POST " + CONFIRMED_NEEDS_PATH, RoutedStubApi.response(
                    200, "{\"needs\":[{\"kind\":\"AGENT\",\"key\":\"helper\",\"fillingId\":12}]}")))) {

            command().confirm(
                15L, 4, null, "helper=8", null, null, "helper=12", 42L, null, stub.host(), "btc_x", "PRODUCTION",
                "json");

            JsonNode choices = body(stub, "POST", CONFIRMED_NEEDS_PATH).get("choices");

            assertEquals(12, choices.at("/agentProjectDeploymentIds/helper")
                .asLong());
            assertEquals(8, choices.at("/projectDeployments/helper")
                .asLong());
            assertEquals("AGENT", printedJson().at("/0/kind")
                .asText());
        }
    }

    @Test
    void testPreviewSetSendsTheDeploymentOfAnAgent() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + CHOICES_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            command().previewSet(
                null, null, null, null, "helper=12", 3L, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                "json");

            assertEquals(12, body(stub, "PUT", CHOICES_PATH).at("/choices/agentProjectDeploymentIds/helper")
                .asLong());
        }
    }

    @Test
    void testPreviewSetRefusesAnAgentDeploymentThatIsNotANumber() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().previewSet(
                    null, null, null, null, "helper=x", null, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                    "json"));

            assertEquals("Invalid --agent-deployment: 'x' of 'helper' is not an id.", cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testNeedsSetWithAcceptReadsStandardInput() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            command("{\"connections\":{\"crm\":{\"componentName\":\"hubspot\",\"connectionVersion\":2}}}").needsSet(
                "-", null, true, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode body = body(stub, "PUT", NEEDS_PATH);

            assertTrue(body.get("accept")
                .asBoolean());
            assertEquals(2, body.at("/needs/connections/crm/connectionVersion")
                .asInt());
        }
    }

    @Test
    void testNeedsSetRefusesAMalformedConnectionBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().needsSet(
                    null, "crm=hubspot", false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json"));

            assertTrue(cliException.getMessage()
                .contains("key=component:version"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testNeedsSetIsRefusedOutsideDevelopmentBeforeAnyRequest() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().needsSet(
                    null, "crm=hubspot:1", true, 42L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertTrue(cliException.getMessage()
                .contains("DEVELOPMENT only"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testNeedsListShowsTheDraft() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + DRAFT_PATH, RoutedStubApi.response(200, DRAFT)))) {

            command().needsList(42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode result = printedJson();

            assertEquals(COMMIT, result.get("gitCommitSha")
                .asText());
            assertEquals("hubspot", result.at("/needs/connections/crm/componentName")
                .asText());
        }
    }

    @Test
    void testCommitSetSendsTheRefAndSha() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "PUT " + COMMIT_PATH,
                RoutedStubApi.response(200,
                    "{\"gitRef\":\"main\",\"gitCommitSha\":\"" + COMMIT + "\",\"needsAccepted\":true}")))) {

            command().commitSet(COMMIT, "main", 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode body = body(stub, "PUT", COMMIT_PATH);

            assertEquals("main", body.get("gitRef")
                .asText());
            assertEquals(COMMIT, body.get("gitCommitSha")
                .asText());
            assertEquals(COMMIT, printedJson().get("gitCommitSha")
                .asText());
        }
    }

    @Test
    void testPreviewSetOfOnlyTheSignInSkipsTheChoices() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + USER_AUTH_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            command().previewSet(
                null, null, null, null, null, null, "required", 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertEquals("REQUIRED", body(stub, "PUT", USER_AUTH_PATH).get("userAuthMode")
                .asText());
            assertTrue(stub.lastRequest("GET", PREVIEW_PATH)
                .isEmpty());
        }
    }

    @Test
    void testPreviewSetThatSavesOnlyTheChoicesSaysSo() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PREVIEW_PATH, RoutedStubApi.response(200, PREVIEW),
                "PUT " + CHOICES_PATH, RoutedStubApi.response(200, PREVIEW),
                "PUT " + USER_AUTH_PATH, RoutedStubApi.response(500, "{}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command().previewSet(
                    null, null, "crm=12", null, null, null, "required", 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("The choices were saved, the sign-in was not"), cliException.getMessage());
        }
    }

    @Test
    void testCommitSetWithoutARefSaysThatVercelNeedsOne() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "PUT " + COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}")))) {

            command().commitSet(COMMIT, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertTrue(stderr.toString(StandardCharsets.UTF_8)
                .contains("app 42 has no git ref"), stderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testPreviewSetRefusesAnIdThatIsNotANumber() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().previewSet(
                    "orders=abc", null, null, null, null, null, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                    "json"));

            assertTrue(cliException.getMessage()
                .contains("is not an id"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testConfirmFillsTheNeedsOfTheAppInTheProjectDeployment() throws Exception {
        String deploymentApps =
            "[{\"id\":7,\"appId\":42,\"environment\":\"PRODUCTION\",\"projectDeploymentId\":15}]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "POST " + CONFIRMED_NEEDS_PATH, RoutedStubApi.response(200, CONFIRMED)))) {

            command().confirm(
                15L, 4, "orders=11", null, null, null, null, 42L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            JsonNode body = body(stub, "POST", CONFIRMED_NEEDS_PATH);

            assertEquals(4, body.get("projectVersion")
                .asInt());
            assertEquals(11, body.at("/choices/tables/orders")
                .asLong());
            assertEquals("PRODUCTION", stub.lastRequest("POST", CONFIRMED_NEEDS_PATH)
                .orElseThrow()
                .environment());
            assertEquals("TABLE", printedJson().at("/0/kind")
                .asText());
        }
    }

    @Test
    void testCommandsAreRegisteredWithTheShell() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DRAFT_PATH, RoutedStubApi.response(200, DRAFT),
                "PUT " + COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "PUT " + USER_AUTH_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            String[] connection = {
                "--app-id", "42", "--host", stub.host(), "--token", "btc_x", "--environment", "DEVELOPMENT"
            };

            assertEquals(0, execute(connection, "automation", "app", "needs", "list"));
            assertEquals(0, execute(connection, "automation", "app", "commit", "set", "--sha", COMMIT));
            assertEquals(0, execute(connection, "automation", "app", "preview", "set", "--sign-in", "NONE"));
            assertEquals(1, stub.requests()
                .stream()
                .filter(request -> COMMIT_PATH.equals(request.path()))
                .count());
        }
    }

    @Test
    void testChoicesCanBeRepeatedButNotForTheSameKey() throws Exception {
        String deploymentApps =
            "[{\"id\":7,\"appId\":42,\"environment\":\"DEVELOPMENT\",\"projectDeploymentId\":15}]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "GET " + PREVIEW_PATH, RoutedStubApi.response(200, PREVIEW),
                "POST " + CONFIRMED_NEEDS_PATH, RoutedStubApi.response(200, CONFIRMED),
                "PUT " + CHOICES_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            String[] connection = {
                "--app-id", "42", "--host", stub.host(), "--token", "btc_x", "--environment", "DEVELOPMENT"
            };
            String[] confirm = {
                "automation", "app", "confirm", "--project-deployment", "15", "--version", "4"
            };
            String[] previewSet = {
                "automation", "app", "preview", "set"
            };
            String[] sameKey = {
                "--table", "orders=11", "--table", "orders=12"
            };

            PrintStream originalErrorStream = System.err;

            System.setErr(new PrintStream(stderr, true, StandardCharsets.UTF_8));

            try {
                assertEquals(1, execute(connection, concat(previewSet, sameKey)));
                assertEquals(1, execute(connection, concat(confirm, sameKey)));
            } finally {
                System.setErr(originalErrorStream);
            }

            String error = "Invalid --table: the key 'orders' is listed twice.";
            String errors = stderr.toString(StandardCharsets.UTF_8);

            assertTrue(errors.indexOf(error) != errors.lastIndexOf(error), errors);
            assertTrue(stub.lastRequest("PUT", CHOICES_PATH)
                .isEmpty());
            assertTrue(stub.lastRequest("POST", CONFIRMED_NEEDS_PATH)
                .isEmpty());

            String[] choices = {
                "--table", "orders=11,notes=12", "--table", "stock=13", "--connection", "crm=5", "--connection",
                "erp=6",
                "--deployment", "notify=7", "--deployment", "approve=8", "--api-collection", "one=9",
                "--api-collection", "two=10", "--agent-deployment", "notify=14", "--agent-deployment", "writer=15"
            };

            assertEquals(0, execute(connection, concat(previewSet, choices)));
            assertEquals(0, execute(connection, concat(confirm, choices)));

            JsonNode expectedChoices = OBJECT_MAPPER.readTree(
                """
                    {"tables":{"orders":11,"notes":12,"stock":13},"connections":{"crm":5,"erp":6},\
                    "projectDeployments":{"notify":7,"approve":8},"apiCollections":{"one":9,"two":10},\
                    "agentProjectDeploymentIds":{"notify":14,"writer":15}}""");

            assertChoicesSent(stub, expectedChoices, 1);

            String[] choicesWithEqualsSign = {
                "--table=orders=11,notes=12", "--table=stock=13", "--connection=crm=5", "--connection=erp=6",
                "--deployment=notify=7", "--deployment=approve=8", "--api-collection=one=9", "--api-collection=two=10",
                "--agent-deployment=notify=14", "--agent-deployment=writer=15"
            };

            assertEquals(0, execute(connection, concat(previewSet, choicesWithEqualsSign)));
            assertEquals(0, execute(connection, concat(confirm, choicesWithEqualsSign)));

            assertChoicesSent(stub, expectedChoices, 2);
        }
    }

    @Test
    void testNeedsSetTakesRepeatedConnections() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            String[] connection = {
                "--app-id", "42", "--host", stub.host(), "--token", "btc_x", "--environment", "DEVELOPMENT"
            };

            assertEquals(
                0,
                execute(
                    connection, "automation", "app", "needs", "set", "--connection", "crm=hubspot:1", "--connection",
                    "chat=slack:1"));

            JsonNode body = body(stub, "PUT", NEEDS_PATH);

            assertEquals("hubspot", body.at("/needs/connections/crm/componentName")
                .asText());
            assertEquals("slack", body.at("/needs/connections/chat/componentName")
                .asText());

            assertEquals(
                0,
                execute(
                    connection, "automation", "app", "needs", "set", "--connection=mail=gmail:1",
                    "--connection=files=dropbox:1"));

            body = body(stub, "PUT", NEEDS_PATH);

            assertEquals("gmail", body.at("/needs/connections/mail/componentName")
                .asText());
            assertEquals("dropbox", body.at("/needs/connections/files/componentName")
                .asText());
        }
    }

    private static void assertChoicesSent(RoutedStubApi stub, JsonNode expectedChoices, int callCount)
        throws Exception {

        assertEquals(expectedChoices, body(stub, "PUT", CHOICES_PATH).get("choices"));
        assertEquals(expectedChoices, body(stub, "POST", CONFIRMED_NEEDS_PATH).get("choices"));
        assertEquals(callCount, countRequests(stub, "PUT", CHOICES_PATH));
        assertEquals(callCount, countRequests(stub, "POST", CONFIRMED_NEEDS_PATH));
    }

    private static long countRequests(RoutedStubApi stub, String method, String path) {
        return stub.requests()
            .stream()
            .filter(request -> method.equals(request.method()) && path.equals(request.path()))
            .count();
    }

    private static String[] concat(String[] first, String[] second) {
        return Stream.concat(Stream.of(first), Stream.of(second))
            .toArray(String[]::new);
    }

    private static int execute(String[] connection, String... arguments) {
        return CliApplication.execute(
            Stream.concat(Stream.of(arguments), Stream.of(connection))
                .toArray(String[]::new));
    }

    @Test
    void testPreviewSetSendsOnlyTheChoicesPassedAndKeepsTheWorkflowDeployment() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PREVIEW_PATH, RoutedStubApi.response(200, PREVIEW),
                "PUT " + CHOICES_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            command().previewSet(
                null, null, "crm=12", null, null, null, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            JsonNode body = body(stub, "PUT", CHOICES_PATH);

            assertEquals(12, body.at("/choices/connections/crm")
                .asLong());
            assertTrue(body.at("/choices/tables/orders")
                .isMissingNode(), body.toString());
            assertTrue(body.at("/choices/projectDeployments/onboard")
                .isMissingNode(), body.toString());
            assertEquals(3, body.get("workflowProjectDeploymentId")
                .asLong());
            assertEquals(9, printedJson().get("instanceId")
                .asLong());
            assertEquals("crm", printedJson().at("/missingNeeds/0")
                .asText());
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "connection | {\"connection\":{\"crm\":{\"componentName\":\"hubspot\",\"connectionVersion\":1}}}",
        "conectionVersion | {\"connections\":{\"crm\":{\"componentName\":\"hubspot\",\"conectionVersion\":1}}}"
    })
    void testNeedsSetRefusesAMisspelledKeyBeforeAnyRequest(String misspelledKey, String needs) throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("PUT " + NEEDS_PATH, RoutedStubApi.response(200, DRAFT)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(needs).needsSet(
                    "-", null, true, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("'" + misspelledKey + "'"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testNeedsSetSendsTheTableOfAStandaloneApp() throws Exception {
        String needs = """
            {"tables":{"orders":{"tableName":"orders","columns":{"title":"STRING","owner":"STRING"},\
            "operations":["READ","CREATE"],"ownerColumn":"owner","writableColumns":["title"],\
            "serverSetValues":{"created":{"type":"NOW"}},"links":{}}}}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "PUT " + NEEDS_PATH,
                RoutedStubApi.response(200, "{\"appId\":42,\"kind\":\"STANDALONE\",\"needs\":" + needs + "}")))) {

            command(needs).needsSet("-", null, false, 42L, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertEquals(OBJECT_MAPPER.readTree(needs)
                .at("/tables/orders"), body(stub, "PUT", NEEDS_PATH).at("/needs/tables/orders"));
            assertEquals("STANDALONE", printedJson().get("kind")
                .asText());
        }
    }

    @Test
    void testPreviewSetSendsTheTableOfAStandaloneApp() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PREVIEW_PATH, RoutedStubApi.response(200, PREVIEW),
                "PUT " + CHOICES_PATH, RoutedStubApi.response(200, PREVIEW)))) {

            command().previewSet(
                "orders=11", null, null, null, null, null, null, 42L, null, stub.host(), "btc_x", "DEVELOPMENT",
                "json");

            assertEquals(
                OBJECT_MAPPER.readTree("{\"orders\":11}"), body(stub, "PUT", CHOICES_PATH).at("/choices/tables"));
            assertEquals(11, printedJson().at("/choices/0/fillingId")
                .asLong());
        }
    }

    @Test
    void testConfirmWarnsAboutTheTablesOfAStandaloneApp() throws Exception {
        String confirmed = """
            {"appInstanceId":7,"needs":[\
            {"kind":"TABLE","key":"feedback","fillingId":12,"usedByLiveVersion":false,\
            "need":{"tableName":"feedback","operations":["CREATE"]}},\
            {"kind":"TABLE","key":"requests","fillingId":13,"usedByLiveVersion":true,\
            "need":{"tableName":"requests","operations":["READ"],"ownerColumn":"owner"}},\
            {"kind":"CONNECTION","key":"crm","fillingId":3,"usedByLiveVersion":true,"need":{}}]}""";

        confirm(confirmed, "SELF_HOSTED", "NONE");

        assertEquals(
            """
                Warning: table 'feedback' (data table 12): Whoever the app lets in can add rows to this table.
                Warning: table 'requests' (data table 13, used by the live version): This table needs sign-in, which \
                is switched off for this app.
                """,
            stderr.toString(StandardCharsets.UTF_8));
        assertEquals(3, printedJson().size());
    }

    @Test
    void testConfirmDescribesWhatTheLiveVersionNeeds() throws Exception {
        confirm(
            """
                {"needs":[\
                {"kind":"TABLE","key":"requests","fillingId":13,"usedByLiveVersion":true,\
                "need":{"tableName":"requests","operations":["READ"]},\
                "liveNeeds":[{"tableName":"requests","operations":["READ"],"ownerColumn":"owner"}]},\
                {"kind":"TABLE","key":"requests","fillingId":14,"usedByLiveVersion":false,\
                "need":{"tableName":"requests","operations":["READ"]},"liveNeeds":[]}]}""",
            "SELF_HOSTED", "NONE");

        assertEquals(
            """
                Warning: table 'requests' (data table 13, used by the live version): This table needs sign-in, which \
                is switched off for this app.
                Warning: table 'requests' (data table 14): Whoever the app lets in can see these rows.
                """,
            stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testConfirmWarnsAboutNoTableOfAnAppRunByByteChef() throws Exception {
        confirm(
            """
                {"needs":[{"kind":"TABLE","key":"orders","fillingId":11,"need":{"operations":["READ"]}}]}""",
            "BYTECHEF", "REQUIRED");

        assertEquals("", stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    void testConfirmSucceedsWhenTheAppCannotBeReadAfterwards() throws Exception {
        confirm(CONFIRMED, null, null);

        assertEquals("TABLE", printedJson().at("/0/kind")
            .asText());
        assertEquals(
            "Notice: the needs were confirmed, but who reaches the tables could not be checked: the app could not be "
                + "read (HTTP 599).\n",
            stderr.toString(StandardCharsets.UTF_8));
    }

    private void confirm(String confirmed, String hostingTarget, String userAuthMode) throws Exception {
        String deploymentApps =
            "[{\"id\":7,\"appId\":42,\"environment\":\"PRODUCTION\",\"projectDeploymentId\":15}]";
        Map<String, RoutedStubApi.Response> routes = new HashMap<>(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "POST " + CONFIRMED_NEEDS_PATH, RoutedStubApi.response(200, confirmed)));

        if (hostingTarget != null) {
            routes.put(
                "GET /api/automation/v1/app-instances/7",
                RoutedStubApi.response(
                    200, "{\"id\":7,\"hostingTarget\":\"" + hostingTarget + "\",\"userAuthMode\":\"" + userAuthMode
                        + "\"}"));
        }

        try (RoutedStubApi stub = RoutedStubApi.start(routes)) {
            command().confirm(
                15L, 4, "orders=11", null, null, null, null, 42L, null, stub.host(), "btc_x", "PRODUCTION", "json");
        }
    }
}
