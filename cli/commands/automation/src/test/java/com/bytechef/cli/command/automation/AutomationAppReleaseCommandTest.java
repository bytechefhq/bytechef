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
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class AutomationAppReleaseCommandTest {

    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String APP_PATH = "/api/automation/v1/apps/42";
    private static final String INSTANCE_PATH = "/api/automation/v1/app-instances/7";
    private static final String RELEASES_PATH = "/api/automation/v1/app-instances/7/releases";
    private static final String DEPLOYMENT_APPS_PATH = "/api/automation/v1/project-deployments/15/apps";

    private static final String APP =
        """
            {"id":42,"uuid":"app-uuid","name":"my-app","instances":[{"id":7,"uuid":"instance-uuid","appId":42,"workspaceId":1,"environment":"%1$s","name":"Main","projectDeploymentId":15,"enabled":true}]}""";

    private static final String NEW_APP =
        """
            {"id":42,"uuid":"app-uuid","name":"my-app","projectId":5,"kind":"STANDALONE","instances":[]}""";

    private static final String APP_WITH_TWO_INSTANCES =
        """
            {"id":42,"uuid":"app-uuid","name":"my-app","instances":[{"id":7,"appId":42,"workspaceId":1,"environment":"%1$s","name":"Main","enabled":true},{"id":8,"appId":42,"workspaceId":1,"environment":"%1$s","name":"Partner","enabled":true}]}""";

    private static final String VERSION =
        """
            {"id":70,"appId":42,"projectVersion":3,"gitRef":"main","gitCommitSha":"0123456789abcdef0123456789abcdef01234567","createdBy":"ci","createdDate":"2026-01-01T00:00:00Z"}""";

    private static final String DEPLOYMENT =
        "{\"id\":90,\"appInstanceId\":7,\"appVersion\":" + VERSION + ",\"provider\":\"EXTERNAL\","
            + "\"url\":\"https://my-app.example\",\"status\":\"READY\",\"current\":true,\"createdBy\":\"ci\","
            + "\"createdDate\":\"2026-01-01T00:00:00Z\",\"finishedDate\":\"2026-01-01T00:00:00Z\"}";

    private static final String CANCEL_PATH = "/api/automation/v1/app-instances/7/releases/90/cancel";

    private static final String PROVIDER_DEPLOYMENT =
        "{\"id\":90,\"appInstanceId\":7,\"appVersion\":" + VERSION + ",\"provider\":\"VERCEL\","
            + "\"url\":%2$s,\"status\":\"%1$s\",\"errorMessage\":%3$s,\"current\":false,\"createdBy\":\"ci\","
            + "\"createdDate\":\"2026-01-01T00:00:00Z\"}";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();

    private static String providerDeployment(String status) {
        return String.format(PROVIDER_DEPLOYMENT, status, "null", "null");
    }

    private AutomationAppReleaseCommand command(Path workingDirectory) {
        AutomationAppReleaseCommand automationAppReleaseCommand = new AutomationAppReleaseCommand();

        automationAppReleaseCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppReleaseCommand.setEnvironmentVariables(Map.of());
        automationAppReleaseCommand.setWorkingDirectory(workingDirectory);
        automationAppReleaseCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        return automationAppReleaseCommand;
    }

    private JsonNode printedJson() throws IOException {
        return OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));
    }

    private Path ciDirectory() throws IOException {
        return Files.createDirectory(tempDir.resolve("ci"));
    }

    private static List<Path> filesIn(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(Files::isRegularFile)
                .toList();
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testRecordWorksInProduction(String environment) throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, environment)),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            Path ciDirectory = ciDirectory();

            command(ciDirectory).releaseRecord(
                COMMIT, "https://my-app.example", 42L, null, 7L, null, stub.host(), "btc_x", environment, "json");

            RoutedStubApi.Request request = stub.lastRequest("POST", RELEASES_PATH)
                .orElseThrow();
            JsonNode body = OBJECT_MAPPER.readTree(request.body());
            JsonNode result = printedJson();

            assertEquals(environment, request.environment());
            assertEquals(COMMIT, body.get("gitCommitSha")
                .asText());
            assertEquals("https://my-app.example", body.get("url")
                .asText());
            assertEquals(90, result.get("id")
                .asLong());
            assertEquals(7, result.get("instanceId")
                .asLong());
            assertEquals(3, result.get("projectVersion")
                .asInt());
            assertEquals("READY", result.get("status")
                .asText());
            assertTrue(result.get("current")
                .asBoolean());
            assertTrue(stub.requests()
                .stream()
                .allMatch(recorded -> environment.equals(recorded.environment())));
            assertTrue(filesIn(tempDir).isEmpty(), filesIn(tempDir).toString());
        }
    }

    @Test
    void testRecordOfAnotherCommitThanTheVersionsSaysSo() throws Exception {
        String otherCommit = COMMIT.replace('0', 'f');
        String release =
            "{\"id\":90,\"appInstanceId\":7,\"status\":\"READY\",\"gitCommitSha\":\"" + otherCommit
                + "\",\"appVersion\":{\"id\":70,\"appId\":42,\"projectVersion\":3,\"gitCommitSha\":\"" + COMMIT
                + "\"}}";

        try (RoutedStubApi stub = RoutedStubApi.startWithSequences(
            Map.of("GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION"))),
            Map.of(
                "POST " + RELEASES_PATH,
                List.of(RoutedStubApi.response(201, DEPLOYMENT), RoutedStubApi.response(201, release))))) {

            Path ciDirectory = ciDirectory();

            command(ciDirectory).releaseRecord(
                COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals("", stderr.toString(StandardCharsets.UTF_8));

            command(ciDirectory).releaseRecord(
                otherCommit, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertTrue(stderr.toString(StandardCharsets.UTF_8)
                .contains("commit " + otherCommit + " was recorded, but version 3"),
                stderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testRetryThatFailsAtOnceExitsWith1() throws Exception {
        String release =
            "{\"id\":91,\"appInstanceId\":7,\"status\":\"FAILED\",\"errorMessage\":\"The version has no commit\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "POST " + RELEASES_PATH + "/retry", RoutedStubApi.response(201, release)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRetry(
                    42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("The version has no commit"), cliException.getMessage());
            assertEquals("FAILED", printedJson().get("status")
                .asText());
        }
    }

    @Test
    void testRecordWithOnlyAnAppIdUsesTheSingleInstanceOfTheEnvironment() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            command(ciDirectory()).releaseRecord(
                COMMIT, null, 42L, null, null, null, stub.host(), "btc_x", "PRODUCTION", "json");

            JsonNode body = OBJECT_MAPPER.readTree(stub.lastRequest("POST", RELEASES_PATH)
                .orElseThrow()
                .body());

            assertEquals(COMMIT, body.get("gitCommitSha")
                .asText());
            assertFalse(body.hasNonNull("url"));
        }
    }

    @Test
    void testRecordOfAnAppWithSeveralInstancesNeedsAnInstanceId() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP_WITH_TWO_INSTANCES, "STAGING"))))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, null, null, stub.host(), "btc_x", "STAGING", "json"));

            assertTrue(cliException.getMessage()
                .contains("--instance-id"), cliException.getMessage());
            assertTrue(stub.lastRequest("POST", RELEASES_PATH)
                .isEmpty());
        }
    }

    @Test
    void testRecordOfAnInstanceOfAnotherEnvironmentIsRefusedBeforeRecording() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, NEW_APP),
                "GET " + INSTANCE_PATH,
                RoutedStubApi.response(
                    404, "{\"code\":\"APP_INSTANCE_NOT_FOUND\",\"message\":\"App instance 7 not found\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertTrue(cliException.getMessage()
                .contains("no instance 7 in PRODUCTION"), cliException.getMessage());
            assertTrue(stub.lastRequest("POST", RELEASES_PATH)
                .isEmpty());
        }
    }

    @Test
    void testRecordInALinkedDirectoryUsesTheLinkedInstance() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "DEVELOPMENT")),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            Path appDirectory = tempDir.resolve("app");

            AppLinkFile.write(appDirectory, new AppLink(42, "instance-uuid", 7, 1, "DEVELOPMENT", stub.host()));

            command(appDirectory).releaseRecord(
                COMMIT, null, null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", "json");

            assertEquals("DEVELOPMENT", stub.lastRequest("POST", RELEASES_PATH)
                .orElseThrow()
                .environment());
        }
    }

    @Test
    void testRecordShowsTheServersRefusal() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "POST " + RELEASES_PATH,
                RoutedStubApi.response(
                    400,
                    "{\"code\":\"APP_DEPLOYMENT_URL_INVALID\",\"message\":\"The URL is not valid\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    "def456", "my-app.example", 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(1, countRequests(stub, "POST", RELEASES_PATH));
            assertTrue(cliException.getMessage()
                .contains("APP_DEPLOYMENT_URL_INVALID"), cliException.getMessage());
        }
    }

    @Test
    void testRecordForbiddenNamesTheDeployRole() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "POST " + RELEASES_PATH,
                RoutedStubApi.response(403, "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("role in PRODUCTION"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("APP_DEPLOY"), cliException.getMessage());
        }
    }

    @Test
    void testRecordOnAnInstanceHostedInAnotherWorkspaceReadsTheInstance() throws Exception {
        String forbidden = "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}";
        String hostedInstance =
            "{\"id\":7,\"appId\":42,\"workspaceId\":2,\"environment\":\"PRODUCTION\",\"name\":\"Partner\","
                + "\"status\":\"ACTIVE\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(403, forbidden),
                "GET " + INSTANCE_PATH, RoutedStubApi.response(200, hostedInstance),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            command(ciDirectory()).releaseRecord(
                COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals(COMMIT, OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", RELEASES_PATH)
                    .orElseThrow()
                    .body())
                .get("gitCommitSha")
                .asText());
        }
    }

    @Test
    void testRecordOnAnInstanceOfARemovedAppReadsTheInstance() throws Exception {
        String removed = "{\"code\":\"APP_NOT_FOUND\",\"message\":\"App 42 not found\"}";
        String hostedInstance =
            "{\"id\":7,\"appId\":42,\"workspaceId\":2,\"environment\":\"PRODUCTION\",\"name\":\"Partner\","
                + "\"status\":\"ACTIVE\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(404, removed),
                "GET " + INSTANCE_PATH, RoutedStubApi.response(200, hostedInstance),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            command(ciDirectory()).releaseRecord(
                COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals(COMMIT, OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", RELEASES_PATH)
                    .orElseThrow()
                    .body())
                .get("gitCommitSha")
                .asText());
        }
    }

    @Test
    void testRecordReportsAServerErrorReadingTheHostedInstance() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH,
                RoutedStubApi.response(403, "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}"),
                "GET " + INSTANCE_PATH,
                RoutedStubApi.response(503, "{\"code\":\"UNAVAILABLE\",\"message\":\"Try later\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(1, cliException.exitCode());
            assertEquals("Request failed (HTTP 503): UNAVAILABLE: Try later.", cliException.getMessage());
            assertEquals(0, countRequests(stub, "POST", RELEASES_PATH));
        }
    }

    @Test
    void testRecordReportsTheForbiddenAppWhenTheHostedInstanceIsNotFound() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH,
                RoutedStubApi.response(403, "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}"),
                "GET " + INSTANCE_PATH, RoutedStubApi.response(404, "{\"code\":\"NOT_FOUND\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .startsWith("Not allowed (HTTP 403): ACCESS_DENIED: Access Denied."), cliException.getMessage());
        }
    }

    @Test
    void testRecordOfAnInstanceOfAnotherAppIsRefusedWhenTheAppCannotBeRead() throws Exception {
        String forbidden = "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}";
        String otherAppInstance =
            "{\"id\":7,\"appId\":43,\"workspaceId\":2,\"environment\":\"PRODUCTION\",\"name\":\"Partner\","
                + "\"status\":\"ACTIVE\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(403, forbidden),
                "GET " + INSTANCE_PATH, RoutedStubApi.response(200, otherAppInstance)))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("App 42 has no instance 7"), cliException.getMessage());
            assertEquals(0, countRequests(stub, "POST", RELEASES_PATH));
        }
    }

    @Test
    void testReleaseListWorksInProduction() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[" + DEPLOYMENT + "]")))) {

            command(ciDirectory()).releaseList(42L, null, 7L, null, null, stub.host(), "btc_x", "PRODUCTION", "json");

            JsonNode result = printedJson();

            assertEquals("PRODUCTION", stub.lastRequest("GET", RELEASES_PATH)
                .orElseThrow()
                .environment());
            assertEquals(1, result.size());
            assertEquals(3, result.get(0)
                .get("projectVersion")
                .asInt());
            assertEquals(COMMIT, result.get(0)
                .get("commit")
                .asText());
            assertTrue(stub.requests()
                .stream()
                .allMatch(recorded -> "GET".equals(recorded.method())));
        }
    }

    @Test
    void testReleaseListRendersATable() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "STAGING")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[" + DEPLOYMENT + "]")))) {

            command(ciDirectory()).releaseList(42L, null, 7L, null, null, stub.host(), "btc_x", "STAGING", "table");

            String rendered = stdout.toString(StandardCharsets.UTF_8);

            assertTrue(rendered.contains("VERSION"), rendered);
            assertTrue(rendered.contains("READY"), rendered);
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testCancelWithAReleaseIdWorksInProduction(String environment) throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, environment)),
                "POST " + CANCEL_PATH, RoutedStubApi.response(200, providerDeployment("CANCELED"))))) {

            command(ciDirectory()).releaseCancel(
                90L, 42L, null, 7L, null, stub.host(), "btc_x", environment, "json");

            assertEquals("CANCELED", printedJson().get("status")
                .asText());
            assertEquals(0, countRequests(stub, "GET", RELEASES_PATH));
        }
    }

    @Test
    void testCancelWithoutAnIdCancelsTheOneReleaseInProgress() throws Exception {
        String deployments = "[" + providerDeployment("BUILDING") + ","
            + DEPLOYMENT.replace("\"id\":90", "\"id\":89") + "]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, deployments),
                "POST " + CANCEL_PATH, RoutedStubApi.response(200, providerDeployment("CANCELED"))))) {

            command(ciDirectory()).releaseCancel(
                null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals(1, countRequests(stub, "POST", CANCEL_PATH));
            assertEquals("CANCELED", printedJson().get("status")
                .asText());
        }
    }

    @Test
    void testCancelWithoutAnIdAndNothingInProgressFails() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[" + DEPLOYMENT + "]")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseCancel(
                    null, 42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(3, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("in progress"), cliException.getMessage());
        }
    }

    @Test
    void testCommandsAreRegisteredWithTheShell() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT),
                "POST " + CANCEL_PATH, RoutedStubApi.response(200, providerDeployment("CANCELED"))))) {

            String[] connection = {
                "--app-id", "42", "--host", stub.host(), "--token", "btc_x", "--environment", "PRODUCTION"
            };

            assertEquals(
                0,
                execute(connection, "automation", "app", "release", "list", "--instance-id", "7", "--limit", "5"));
            assertEquals(
                0,
                execute(
                    connection, "automation", "app", "release", "record", "--instance-id",
                    "7", "--url", "https://my-app.example", "--commit", COMMIT));
            assertEquals(
                0,
                execute(
                    connection, "automation", "app", "release", "cancel", "--release-id", "90",
                    "--instance-id", "7"));

            assertEquals(1, countRequests(stub, "POST", RELEASES_PATH));
            assertEquals(1, countRequests(stub, "POST", CANCEL_PATH));
            assertEquals(1, countRequests(stub, "GET", RELEASES_PATH));
            assertEquals("limit=5", stub.lastRequest("GET", RELEASES_PATH)
                .orElseThrow()
                .query());
        }
    }

    @Test
    void testListsSendTheGivenLimit() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[" + DEPLOYMENT + "]")))) {

            Path ciDirectory = ciDirectory();

            command(ciDirectory).releaseList(42L, null, 7L, 7, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals("limit=7", stub.lastRequest("GET", RELEASES_PATH)
                .orElseThrow()
                .query());
        }
    }

    @Test
    void testListsWithoutALimitLeaveTheDefaultToTheServer() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH, RoutedStubApi.response(200, "[" + DEPLOYMENT + "]")))) {

            Path ciDirectory = ciDirectory();

            command(ciDirectory).releaseList(42L, null, 7L, null, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertNull(stub.lastRequest("GET", RELEASES_PATH)
                .orElseThrow()
                .query());
        }
    }

    @Test
    void testListWithALimitTheServerRefusesShowsItsError() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "GET " + RELEASES_PATH,
                RoutedStubApi.response(
                    400,
                    "{\"code\":\"APP_LIST_LIMIT_INVALID\",\"message\":\"The limit must be from 1 to 200\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseList(
                    42L, null, 7L, 201, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertEquals(1, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("APP_LIST_LIMIT_INVALID"), cliException.getMessage());
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testEveryCommandNamesTheProfilesEnvironmentOn401(String environment) throws Exception {
        String unauthorized = "{\"code\":\"UNAUTHORIZED\",\"message\":\"Bad key\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, environment)),
                "GET " + RELEASES_PATH, RoutedStubApi.response(401, unauthorized),
                "POST " + RELEASES_PATH, RoutedStubApi.response(401, unauthorized)))) {

            for (CliException cliException : failuresOfEveryCommand(stub, environment)) {
                assertEquals(2, cliException.exitCode());
                assertTrue(cliException.getMessage()
                    .contains("created in " + environment), cliException.getMessage());
                assertTrue(cliException.getMessage()
                    .contains("--environment " + environment), cliException.getMessage());
                assertFalse(cliException.getMessage()
                    .contains("DEVELOPMENT"), cliException.getMessage());
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testEveryCommandNamesTheEnvironmentAndThePermissionOn403(String environment) throws Exception {
        String forbidden = "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, environment)),
                "GET " + RELEASES_PATH, RoutedStubApi.response(403, forbidden),
                "POST " + RELEASES_PATH, RoutedStubApi.response(403, forbidden)))) {

            List<CliException> cliExceptions = failuresOfEveryCommand(stub, environment);
            List<String> requiredPermissions = List.of("APP_VIEW", "APP_DEPLOY");

            for (int index = 0; index < cliExceptions.size(); index++) {
                String message = cliExceptions.get(index)
                    .getMessage();

                assertEquals(2, cliExceptions.get(index)
                    .exitCode());
                assertTrue(message.contains("role in " + environment), message);
                assertTrue(message.contains("needs the " + requiredPermissions.get(index) + " permission"), message);
                assertFalse(message.contains("DEVELOPMENT"), message);
            }
        }
    }

    @Test
    void testReadingTheAppToFindTheInstanceNamesTheEnvironmentAndAppViewOn403() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH,
                RoutedStubApi.response(403, "{\"code\":\"ACCESS_DENIED\",\"message\":\"Access Denied\"}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseList(
                    42L, null, null, null, null, stub.host(), "btc_x", "STAGING", "json"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("role in STAGING"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("APP_VIEW"), cliException.getMessage());
        }
    }

    @Test
    void testRecordWithAProjectDeploymentUsesTheAppsInstanceInThatDeployment() throws Exception {
        String deploymentApps =
            "[{\"id\":6,\"appId\":41,\"environment\":\"PRODUCTION\"},{\"id\":7,\"appId\":42,"
                + "\"environment\":\"PRODUCTION\",\"projectDeploymentId\":15}]";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH, RoutedStubApi.response(200, deploymentApps),
                "POST " + RELEASES_PATH, RoutedStubApi.response(201, DEPLOYMENT)))) {

            command(ciDirectory()).releaseRecord(
                COMMIT, null, 42L, 15L, null, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals(1, countRequests(stub, "POST", RELEASES_PATH));
            assertEquals(0, countRequests(stub, "GET", APP_PATH));
            assertEquals(COMMIT, printedJson().get("commit")
                .asText());
        }
    }

    @Test
    void testAProjectDeploymentWithoutTheAppIsRefused() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + DEPLOYMENT_APPS_PATH,
                RoutedStubApi.response(200, "[{\"id\":6,\"appId\":41,\"environment\":\"PRODUCTION\"}]")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(ciDirectory()).releaseList(
                    42L, 15L, null, null, null, stub.host(), "btc_x", "PRODUCTION", "json"));

            assertTrue(cliException.getMessage()
                .contains("has no instance of app 42"), cliException.getMessage());
        }
    }

    @Test
    void testRetryStartsTheReleaseAgain() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, String.format(APP, "PRODUCTION")),
                "POST " + RELEASES_PATH + "/retry", RoutedStubApi.response(200, providerDeployment("QUEUED"))))) {

            command(ciDirectory()).releaseRetry(42L, null, 7L, null, stub.host(), "btc_x", "PRODUCTION", "json");

            assertEquals(1, countRequests(stub, "POST", RELEASES_PATH + "/retry"));
            assertEquals("QUEUED", printedJson().get("status")
                .asText());
        }
    }

    private List<CliException> failuresOfEveryCommand(RoutedStubApi stub, String environment) throws IOException {
        Path ciDirectory = ciDirectory();

        return List.of(
            assertThrows(
                CliException.class,
                () -> command(ciDirectory).releaseList(
                    42L, null, 7L, null, null, stub.host(), "btc_x", environment, "json")),
            assertThrows(
                CliException.class,
                () -> command(ciDirectory).releaseRecord(
                    COMMIT, null, 42L, null, 7L, null, stub.host(), "btc_x", environment, "json")));
    }

    private static int execute(String[] connection, String... arguments) {
        return CliApplication.execute(
            Stream.concat(Stream.of(arguments), Stream.of(connection))
                .toArray(String[]::new));
    }

    private static long countRequests(RoutedStubApi stub, String method, String path) {
        return stub.requests()
            .stream()
            .filter(request -> method.equals(request.method()) && path.equals(request.path()))
            .count();
    }

    @Test
    void testRecordInADirectoryLinkedToThePreviewOfAnAppNotDeployedIsRefused() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + APP_PATH, RoutedStubApi.response(200, NEW_APP)))) {

            Path appDirectory = tempDir.resolve("app");

            AppLinkFile.write(appDirectory, new AppLink(42, "preview-uuid", 9, 1, "DEVELOPMENT", stub.host()));

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(appDirectory).releaseRecord(
                    COMMIT, null, null, null, null, null, stub.host(), "btc_x", "DEVELOPMENT", "json"));

            assertTrue(cliException.getMessage()
                .contains("no instance in DEVELOPMENT"), cliException.getMessage());
            assertEquals(1, stub.requests()
                .size());
        }
    }
}
