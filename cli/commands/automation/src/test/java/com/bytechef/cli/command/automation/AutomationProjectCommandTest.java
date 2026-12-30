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
import com.fasterxml.jackson.core.type.TypeReference;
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
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class AutomationProjectCommandTest {

    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TOKEN = "btc_member_key_never_printed";

    private static final String WORKFLOWS_PATH = "/api/automation/v1/projects/12/workflows";

    private static final String PUBLISH_PATH = "/api/automation/v1/projects/12/publish";

    private static final String PUBLISH_REVIEW_PATH = "/api/automation/v1/projects/12/app-publish-review";

    private static final String APP_COMMIT_PATH = "/api/automation/v1/apps/42/draft/commit";

    private static final String APP_PATH = "/api/automation/v1/apps/42";

    private static final String APP =
        """
            {"id":42,"name":"Shop","projectId":12,"workspaceId":1,"kind":"STANDALONE","instances":[]}""";

    private static final String PROJECT_PATH = "/api/automation/v1/projects/12";

    private static final String DEPLOY_PATH = "/api/automation/v1/projects/deploy";

    private static final String PUBLISHED = "{\"projectVersion\":3,\"workflows\":[]}";

    private static final String NOT_ACCEPTED =
        """
            {"title":"Error","status":409,"entityClass":"App","errorKey":180,\
            "detail":"Apps changed since they were accepted: 'Shop'. Accept the changes first"}""";

    private static final String REVIEW =
        """
            [{"appId":41,"name":"Portal","state":"CHANGED","details":"The needs changed",\
            "contentKey":"changed-key"},{"appId":42,"name":"Shop","state":"WORKFLOW_MISSING",\
            "details":"Workflow 'pay' is not in the project","contentKey":"missing-key"},\
            {"appId":43,"name":"Kiosk","state":"PUBLISHED"}]""";

    private static final String LEFT_OUT_REVIEW =
        """
            [{"appId":41,"name":"Portal","state":"CHANGED","details":"The needs changed",\
            "contentKey":"changed-key"},{"appId":44,"name":"Chat","state":"LEFT_OUT"}]""";

    private static final String PROJECTS_PATH = "/api/automation/v1/projects";

    private static final String PULL_PATH = "/api/automation/v1/projects/12/git/pull";

    private static final String DIRECTORY = "bytechef/workflows/orders";

    private static final String DRAFTS =
        """
            [{"workflowUuid":"u-orders","workflowId":"w-orders-3","label":"Orders","version":5},\
            {"workflowUuid":"u-extra","workflowId":"w-extra-3","label":"Extra","version":2}]""";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

    @Test
    void testProjectGetShowsTheUuidAWorkflowNeedNames() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECT_PATH,
                RoutedStubApi.response(200, "{\"id\":12,\"uuid\":\"44444444-4444-4444-8444-444444444444\"}")))) {

            AutomationProjectCommand automationProjectCommand = command(tempDir);

            automationProjectCommand.workspaceProjectGet(12L, null, stub.host(), TOKEN, null);
        }

        JsonNode projectNode = OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8));

        assertEquals("44444444-4444-4444-8444-444444444444", projectNode.path("uuid")
            .asText());
    }

    private Path repository() throws IOException {
        Path repository = tempDir.resolve("repository");

        Files.createDirectories(repository.resolve(".git"));
        Files.createDirectories(repository.resolve(DIRECTORY));

        return repository;
    }

    private AutomationProjectCommand command(Path workingDirectory) {
        AutomationProjectCommand automationProjectCommand = new AutomationProjectCommand();

        automationProjectCommand.setConfigPath(tempDir.resolve("no-config"));
        automationProjectCommand.setEnvironmentVariables(Map.of());
        automationProjectCommand.setWorkingDirectory(workingDirectory);
        automationProjectCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        return automationProjectCommand;
    }

    private static void writeProjectFile(Path repository, String host) throws IOException {
        Files.writeString(
            repository.resolve(DIRECTORY + "/project.json"),
            "{\"bytechefUrl\": \"" + host + "\", \"environment\": \"DEVELOPMENT\", \"projectId\": 12, "
                + "\"workflows\": {\"orders.json\": {\"workflowUuid\": \"u-orders\"}}}\n");
    }

    private String printed() {
        return stdout.toString(StandardCharsets.UTF_8) + stderr.toString(StandardCharsets.UTF_8);
    }

    @Test
    void testPublishRecordsNewDraftVersions() throws Exception {
        Path repository = repository();
        Path appliedFile = WorkflowFiles.appliedFilePath(repository);

        WorkflowFiles.writeAppliedFile(
            appliedFile, WorkflowFiles.AppliedFile.empty()
                .withVersion("u-orders", "w-orders-3", 5));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "POST " + PUBLISH_PATH,
                RoutedStubApi.response(
                    200,
                    """
                        {"projectVersion":3,"workflows":[{"workflowUuid":"u-orders","workflowId":"w-orders-4",\
                        "version":1},{"workflowUuid":"u-extra","workflowId":"w-extra-4","version":1}]}""")))) {

            writeProjectFile(repository, stub.host());

            command(repository).publish(
                DIRECTORY, "First release", false, false, null, null, null, null, stub.host(), TOKEN, "DEVELOPMENT");

            JsonNode publishBody = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", PUBLISH_PATH)
                    .orElseThrow()
                    .body());
            WorkflowFiles.AppliedFile applied = WorkflowFiles.readAppliedFile(appliedFile);

            assertEquals("First release", publishBody.get("description")
                .asText());
            assertEquals(new WorkflowFiles.AppliedWorkflow(1, "w-orders-4"), applied.recorded("u-orders"));
            assertEquals(null, applied.version("u-extra"));
            assertTrue(printed().contains("version 3"), printed());
            assertTrue(printed().contains("w-orders-4"), printed());
            assertTrue(printed().contains("u-extra"), printed());
            assertFalse(printed().contains(TOKEN), printed());
        }
    }

    @Test
    void testPublishConflictNeedsAHumanDecision() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "POST " + PUBLISH_PATH,
                RoutedStubApi.response(
                    409, "{\"reason\":\"PUBLISH_IN_PROGRESS\",\"detail\":\"Another publish is running.\"}")))) {

            writeProjectFile(repository, stub.host());

            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, exception.exitCode());
            assertEquals(
                "ByteChef refused publishing project 12 (PUBLISH_IN_PROGRESS): Another publish is running. Nothing "
                    + "was saved. Ask before going on.",
                exception.getMessage());
        }
    }

    @Test
    void testPublishStopsOnWorkflowChangedInByteChef() throws Exception {
        Path repository = repository();
        Path appliedFile = WorkflowFiles.appliedFilePath(repository);

        WorkflowFiles.writeAppliedFile(
            appliedFile, WorkflowFiles.AppliedFile.empty()
                .withVersion("u-orders", "w-orders-3", 4));

        try (RoutedStubApi stub =
            RoutedStubApi.start(Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS)))) {
            writeProjectFile(repository, stub.host());

            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("orders.json"), printed());
            assertTrue(printed().contains("--overwrite"), printed());
            assertTrue(printed().contains("--replace"), printed());
            assertTrue(stub.lastRequest("POST", PUBLISH_PATH)
                .isEmpty());
            assertEquals(4, WorkflowFiles.readAppliedFile(appliedFile)
                .version("u-orders"));
        }
    }

    @Test
    void testPublishStopsWhenTheProjectWasPublishedSinceTheCheckoutRecordedIt() throws Exception {
        Path repository = repository();
        Path appliedFile = WorkflowFiles.appliedFilePath(repository);

        WorkflowFiles.writeAppliedFile(
            appliedFile, WorkflowFiles.AppliedFile.empty()
                .withVersion("u-orders", "w-orders-2", 5));

        try (RoutedStubApi stub =
            RoutedStubApi.start(Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS)))) {
            writeProjectFile(repository, stub.host());

            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("was published in ByteChef since"), printed());
            assertTrue(printed().contains("w-orders-3"), printed());
            assertTrue(printed().contains("--overwrite"), printed());
            assertTrue(printed().contains("--replace"), printed());
            assertTrue(stub.lastRequest("POST", PUBLISH_PATH)
                .isEmpty());
        }
    }

    @Test
    void testPublishTreatsAnEntryWithoutDraftIdAsNeverApplied() throws Exception {
        Path repository = repository();
        Files.createDirectories(repository.resolve(".bytechef"));
        Files.writeString(
            WorkflowFiles.appliedFilePath(repository), "{\"workflows\": {\"u-orders\": {\"version\": 5}}}\n");

        try (RoutedStubApi stub =
            RoutedStubApi.start(Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS)))) {
            writeProjectFile(repository, stub.host());

            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("never applied or exported"), printed());
            assertTrue(stub.lastRequest("POST", PUBLISH_PATH)
                .isEmpty());
        }
    }

    @Test
    void testPublishRefusesProfileMismatchBeforeAnyCall() throws Exception {
        Path repository = repository();

        writeProjectFile(repository, "https://other.example");

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, exception.exitCode());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testPublishWithoutProjectIdFails() throws Exception {
        Path repository = repository();

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(1, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("bytechef automation workflow apply " + DIRECTORY),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testProjectPullHitsGitPullPath() throws Exception {
        try (StubApi stub = StubApi.start(200, "{\"published\":true,\"publishBlockers\":[]}")) {
            int code = CliApplication.execute(
                "automation", "project", "pull", "--id", "5", "--host", stub.host(), "--token", "btc_x",
                "--environment", "PRODUCTION");

            assertEquals(0, code);
            assertTrue(
                stub.lastPath()
                    .startsWith("/api/automation/v1/projects/5/git/pull"),
                stub.lastPath());
        }
    }

    @Test
    void testProjectDeployUploadsFile() throws Exception {
        Path projectFile = tempDir.resolve("project.zip");

        Files.writeString(projectFile, "dummy");

        try (StubApi stub = StubApi.start(204, "")) {
            int code = CliApplication.execute(
                "automation", "project", "deploy", "--workspace-id", "1", "--project-file", projectFile.toString(),
                "--host", stub.host(), "--token", "btc_x", "--environment", "PRODUCTION");

            assertEquals(0, code);
            assertTrue(
                stub.lastPath()
                    .startsWith("/api/automation/v1/projects/deploy"),
                stub.lastPath());
        }
    }

    @Test
    void testProjectDeployMissingFileReturnsExitCode1() {
        int code = CliApplication.execute(
            "automation", "project", "deploy", "--workspace-id", "1", "--project-file", "/no/such/file.zip", "--host",
            "https://h", "--token", "btc_x", "--environment", "PRODUCTION");

        assertEquals(1, code);
    }

    @Test
    void testPublishAcknowledgesExactlyTheAppsOfTheAllowedKind() throws Exception {
        Path repository = publishableRepository();

        String review =
            """
                [{"appId":41,"name":"Portal","state":"CHANGED","details":"The table orders changed.",\
                "contentKey":"changed-key"},{"appId":42,"name":"Shop","state":"WORKFLOW_MISSING",\
                "contentKey":"missing-key"},{"appId":43,"name":"Kiosk","state":"PUBLISHED"}]""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, review),
                "POST " + PUBLISH_PATH,
                RoutedStubApi.response(200, "{\"projectVersion\":3,\"workflows\":[]}")))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, true, false);

            JsonNode publishBody = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", PUBLISH_PATH)
                    .orElseThrow()
                    .body());

            assertEquals(1, publishBody.get("acknowledgedContentKeys")
                .size());
            assertEquals("changed-key", publishBody.get("acknowledgedContentKeys")
                .get(0)
                .asText());
            assertTrue(printed().contains("app 41 'Portal'"), printed());
            assertTrue(printed().contains("The table orders changed."), printed());
            assertFalse(printed().contains("Shop"), printed());
        }
    }

    @Test
    void testPublishAcknowledgesAMissingAgentWithTheMissingWorkflows() throws Exception {
        Path repository = publishableRepository();
        String review = REVIEW.replace(
            "{\"appId\":43,\"name\":\"Kiosk\",\"state\":\"PUBLISHED\"}",
            """
                {"appId":43,"name":"Kiosk","state":"AGENT_MISSING",\
                "details":"Agent 'helper' is not in the draft","contentKey":"agent-key"}""");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, review),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, false, true);

            JsonNode contentKeys = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", PUBLISH_PATH)
                    .orElseThrow()
                    .body())
                .get("acknowledgedContentKeys");

            assertEquals("[\"missing-key\",\"agent-key\"]", contentKeys.toString());
            assertTrue(
                printed().contains(
                    "Publishing app 43 'Kiosk' although an agent it needs is missing (Agent 'helper' is not in the "
                        + "draft)."),
                printed());
            assertTrue(
                printed().contains("Publishing app 42 'Shop' although a workflow it needs is missing"), printed());
        }
    }

    @Test
    void testPublishNamesTheAppsThatAreLeftOut() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, LEFT_OUT_REVIEW),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, false, false);

            assertTrue(printed().contains("app 44 'Chat' is left out of the version"), printed());
            assertFalse(printed().contains("Portal"), printed());
            assertEquals(List.of("POST " + PUBLISH_PATH), writes(stub));
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "404, false", "403, true"
    })
    void testPublishWithoutAnAllowFlagGoesOnWhenTheReviewCannotBeRead(int status, boolean noticed) throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(status, "{}"),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, false, false);

            assertEquals(noticed, printed().contains("the apps of the project could not be read"), printed());
            assertEquals(List.of("POST " + PUBLISH_PATH), writes(stub));
        }
    }

    @Test
    void testPublishWarnsWhenTheNeedsWereAcceptedAfterTheScreen() throws Exception {
        Path repository = publishableRepository();
        String review =
            REVIEW.replace("\"state\":\"CHANGED\"", "\"state\":\"CHANGED\",\"needsAcceptedAfterSource\":true");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, review),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, true, true);

            assertTrue(
                printed().contains("Warning: the needs of app 41 'Portal' were accepted after its screen"), printed());
            assertFalse(printed().contains("Warning: the needs of app 42"), printed());
        }
    }

    @Test
    void testPublishRefusesAnInvalidAppCommitBeforePublishing() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "PUT " + APP_COMMIT_PATH,
                RoutedStubApi.response(
                    400,
                    "{\"code\":\"APP_COMMIT_INVALID\",\"message\":\"A git commit has 40 or 64 characters\"}"),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> publishWithCommit(repository, stub, "0123abc", null));

            assertTrue(cliException.getMessage()
                .contains("APP_COMMIT_INVALID"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("40 or 64 characters"), cliException.getMessage());
            assertEquals(List.of("PUT " + APP_COMMIT_PATH), writes(stub));
        }
    }

    @Test
    void testPublishSendsTheAppRefAndSaysWhenTheAppHasNone() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.startWithSequences(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)),
            Map.of(
                "PUT " + APP_COMMIT_PATH,
                List.of(
                    RoutedStubApi.response(200, "{\"gitRef\":\"main\",\"gitCommitSha\":\"" + COMMIT + "\"}"),
                    RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"))))) {

            writeProjectFile(repository, stub.host());

            publishWithCommit(repository, stub, COMMIT, "main");

            String commitBody = stub.lastRequest("PUT", APP_COMMIT_PATH)
                .orElseThrow()
                .body();

            assertEquals("main", OBJECT_MAPPER.readTree(commitBody)
                .get("gitRef")
                .asText());
            assertFalse(printed().contains("has no git ref"), printed());

            publishWithCommit(repository, stub, COMMIT, null);

            assertTrue(printed().contains("app 42 has no git ref"), printed());
        }
    }

    @Test
    void testAppRefWithoutAnAppCommitIsRefused() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> publishWithCommit(repository, stub, null, "main"));

            assertTrue(cliException.getMessage()
                .contains("--app-ref needs --app-commit"), cliException.getMessage());
            assertEquals(List.of(), writes(stub));
        }
    }

    @Test
    void testDeployAcknowledgesTheChangedAppsAndNamesTheOnesLeftOut() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("shop.js"), "({name: \"Shop project\"})");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(200, "[{\"id\":4,\"name\":\"Other\"},{\"id\":12,\"name\":\"shop project\"}]"),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, LEFT_OUT_REVIEW),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            command(tempDir).deploy(
                1L, projectFile.toString(), false, true, null, null, null, null, null, stub.host(), TOKEN,
                "DEVELOPMENT");

            String query = stub.lastRequest("POST", DEPLOY_PATH)
                .orElseThrow()
                .query();

            assertTrue(query.contains("acknowledgedContentKeys=changed-key"), query);
            assertTrue(printed().contains("last accepted version of app 41 'Portal'"), printed());
            assertTrue(printed().contains("app 44 'Chat' is left out of the version"), printed());
        }
    }

    @Test
    void testDeployOfAFileWithoutAReadableNameNeedsTheProjectIdToAcknowledge() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("shop.jar"), "binary");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, LEFT_OUT_REVIEW),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).deploy(
                    1L, projectFile.toString(), false, true, null, null, null, null, null, stub.host(), TOKEN,
                    "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains("--project-id"), cliException.getMessage());
            assertEquals(List.of(), writes(stub));

            command(tempDir).deploy(
                1L, projectFile.toString(), false, true, 12L, null, null, null, null, stub.host(), TOKEN,
                "DEVELOPMENT");

            assertEquals(List.of("POST " + DEPLOY_PATH), writes(stub));
        }
    }

    @Test
    void testPullThatIsNotPublishedNamesTheApp() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "POST " + PULL_PATH,
                RoutedStubApi.response(
                    200,
                    "{\"published\":false,\"publishBlockers\":[\"App 'Shop': The needs changed since the app was "
                        + "accepted\"]}")))) {

            CliException cliException = assertThrows(
                CliException.class,
                () -> command(tempDir).pull(12L, null, stub.host(), TOKEN, "DEVELOPMENT"));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("not published"), cliException.getMessage());
            assertTrue(printed().contains("App 'Shop': The needs changed"), printed());
        }
    }

    @Test
    void testPublishWithAnAppCommitSetsItBeforePublishing() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "PUT " + APP_COMMIT_PATH,
                RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + PUBLISH_PATH,
                RoutedStubApi.response(200, "{\"projectVersion\":3,\"workflows\":[]}")))) {

            writeProjectFile(repository, stub.host());

            publishWithCommit(repository, stub, COMMIT, null);

            JsonNode commitBody = OBJECT_MAPPER.readTree(
                stub.lastRequest("PUT", APP_COMMIT_PATH)
                    .orElseThrow()
                    .body());

            assertEquals(COMMIT, commitBody.get("gitCommitSha")
                .asText());
            assertTrue(printed().contains("Set the commit of app 42 to " + COMMIT + "."), printed());

            List<String> order = stub.requests()
                .stream()
                .map(RoutedStubApi.Request::path)
                .toList();

            assertTrue(order.indexOf(APP_COMMIT_PATH) < order.indexOf(PUBLISH_PATH), order.toString());
        }
    }

    private Path publishableRepository() throws IOException {
        Path repository = repository();

        WorkflowFiles.writeAppliedFile(
            WorkflowFiles.appliedFilePath(repository), WorkflowFiles.AppliedFile.empty()
                .withVersion("u-orders", "w-orders-3", 5));

        return repository;
    }

    private void publish(
        Path repository, RoutedStubApi stub, boolean allowOutdatedContent, boolean allowMissingWorkflows) {

        command(repository).publish(
            DIRECTORY, null, allowOutdatedContent, allowMissingWorkflows, null, null, null, null, stub.host(), TOKEN,
            "DEVELOPMENT");
    }

    private void publishWithCommit(Path repository, RoutedStubApi stub, String appCommit, String appRef) {
        command(repository).publish(
            DIRECTORY, null, false, false, appCommit, appRef, 42L, null, stub.host(), TOKEN, "DEVELOPMENT");
    }

    private void deploy(RoutedStubApi stub, Path projectFile, String environment) {
        command(tempDir).deploy(
            1L, projectFile.toString(), false, false, null, COMMIT, null, 42L, null, stub.host(), TOKEN, environment);
    }

    private static List<String> writes(RoutedStubApi stub) {
        return stub.requests()
            .stream()
            .filter(request -> !"GET".equals(request.method()))
            .map(request -> request.method() + " " + request.path())
            .toList();
    }

    @ParameterizedTest(name = "outdated {0}, missing {1}")
    @CsvSource({
        "true, false, changed-key", "false, true, missing-key", "true, true, changed-key;missing-key"
    })
    void testPublishAcknowledgesOnlyTheKindsAllowed(
        boolean allowOutdatedContent, boolean allowMissingWorkflows, String expectedKeys) throws Exception {

        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, REVIEW),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            publish(repository, stub, allowOutdatedContent, allowMissingWorkflows);

            JsonNode contentKeys = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", PUBLISH_PATH)
                    .orElseThrow()
                    .body())
                .get("acknowledgedContentKeys");
            List<String> sentKeys = OBJECT_MAPPER.convertValue(contentKeys, new TypeReference<>() {});

            assertEquals(List.of(expectedKeys.split(";")), sentKeys);
            assertEquals(allowOutdatedContent, printed().contains("last accepted"), printed());
            assertEquals(allowOutdatedContent, printed().contains("left out"), printed());
            assertEquals(allowMissingWorkflows, printed().contains("Workflow 'pay' is not in the project"), printed());
        }
    }

    @Test
    void testPublishNeverAcknowledgesUnreadSource() throws Exception {
        Path repository = publishableRepository();

        String review =
            """
                [{"appId":41,"name":"Portal","state":"SOURCE_UNREAD",\
                "details":"Nobody has read the accepted source yet"}]""";
        String refusal =
            """
                {"title":"Error","status":409,"entityClass":"App","errorKey":191,\
                "detail":"Nobody has read the accepted source of these apps yet: 'Portal'. Publish the project from \
                Studio or the chat"}""";

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + PUBLISH_REVIEW_PATH, RoutedStubApi.response(200, review),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(409, refusal)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class, () -> publish(repository, stub, true, true));

            assertTrue(cliException.getMessage()
                .contains("'Portal'. Publish the project from Studio or the chat"), cliException.getMessage());

            JsonNode publishBody = OBJECT_MAPPER.readTree(
                stub.lastRequest("POST", PUBLISH_PATH)
                    .orElseThrow()
                    .body());

            assertEquals(0, publishBody.get("acknowledgedContentKeys")
                .size());
        }
    }

    @Test
    void testPublishRefusedForAnAppShowsTheReasonAndThatNothingWasSaved() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(409, NOT_ACCEPTED)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> publish(repository, stub, false, false));

            assertEquals(2, cliException.exitCode());
            assertTrue(cliException.getMessage()
                .contains("Apps changed since they were accepted: 'Shop'"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("Nothing was saved"), cliException.getMessage());
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {
        409, 500
    })
    void testPublishFailingAfterTheAppCommitWasSetSaysSo(int status) throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(status, NOT_ACCEPTED)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> publishWithCommit(repository, stub, COMMIT, null));

            String message = cliException.getMessage();

            assertFalse(message.contains("Nothing was saved"), message);
            assertTrue(message.contains("The commit of app 42 stays set to " + COMMIT), message);
        }
    }

    @Test
    void testPublishRefusesTheCommitOfAnAppOfAnotherProjectBeforeSaving() throws Exception {
        Path repository = publishableRepository();

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "GET " + APP_PATH, RoutedStubApi.response(200, APP.replace("\"projectId\":12", "\"projectId\":13")),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + PUBLISH_PATH, RoutedStubApi.response(200, PUBLISHED)))) {

            writeProjectFile(repository, stub.host());

            CliException cliException = assertThrows(
                CliException.class,
                () -> publishWithCommit(repository, stub, COMMIT, null));

            assertTrue(cliException.getMessage()
                .contains("App 42 belongs to project 13, not to project 12"), cliException.getMessage());
            assertEquals(List.of(), writes(stub));
        }
    }

    @Test
    void testDeployWithAnAppCommitSetsItBeforeDeploying() throws Exception {
        Path projectFile = Files.writeString(
            tempDir.resolve("shop.js"),
            "({\n    // triggers: [{name: \"onCall\"}]\n    name: \"Shop project\",\n    workflows: []\n})\n");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            deploy(stub, projectFile, "DEVELOPMENT");

            assertEquals(List.of("PUT " + APP_COMMIT_PATH, "POST " + DEPLOY_PATH), writes(stub));
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "other.py | types.SimpleNamespace(name=\"Other\", workflows=[]) | Other",
        "other.js | const old = {name: \"Shop project\"}; ({name: \"Other\", workflows: []}) | define project 'Other'",
        "shop.jar | binary | app commit set", "shop.js | ({workflows: []}) | app commit set"
    })
    void testDeployRefusesTheCommitOfAnAppItCannotMatchBeforeSaving(
        String fileName, String content, String expectedMessage) throws Exception {

        Path projectFile = Files.writeString(tempDir.resolve(fileName), content);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"Shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            CliException cliException = assertThrows(
                CliException.class, () -> deploy(stub, projectFile, "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains(expectedMessage), cliException.getMessage());
            assertEquals(List.of(), writes(stub));
        }
    }

    @Test
    void testDeployRefusesTheCommitOfAnAppOfAnotherWorkspaceBeforeSaving() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("shop.js"), "({name: \"Shop project\"})");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH,
                RoutedStubApi.response(200, APP.replace("\"workspaceId\":1", "\"workspaceId\":2")),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"Shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            CliException cliException = assertThrows(
                CliException.class, () -> deploy(stub, projectFile, "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains("App 42 is in workspace 2, not in workspace 1"), cliException.getMessage());
            assertEquals(List.of(), writes(stub));
        }
    }

    @Test
    void testDeployWithAnAppCommitOutsideDevelopmentIsRefusedBeforeAnyRequest() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("shop.js"), "({name: \"Shop project\"})");

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException cliException = assertThrows(
                CliException.class, () -> deploy(stub, projectFile, "PRODUCTION"));

            assertTrue(cliException.getMessage()
                .contains("--app-commit"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("DEVELOPMENT only"), cliException.getMessage());
            assertTrue(stub.requests()
                .isEmpty());
        }
    }

    @Test
    void testDeployFailingAfterTheAppCommitWasSetSaysSo() throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve("shop.js"), "({name: \"Shop project\"})");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"Shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(409, NOT_ACCEPTED)))) {

            CliException cliException = assertThrows(
                CliException.class, () -> deploy(stub, projectFile, "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains("The commit of app 42 stays set to " + COMMIT), cliException.getMessage());
        }
    }

    private static Stream<Arguments> readableProjectFiles() {
        return Stream.of(
            Arguments.of("quoted keys", "shop.js", "({\"name\": \"Shop project\", \"workflows\": []})"),
            Arguments.of(
                "name after workflows", "shop.js",
                "({workflows: [{name: 'pay', tasks: [{name: 'charge', perform: (input) => "
                    + "`${input.name} name: \"x\"`}]}], name: 'Shop project'})"),
            Arguments.of(
                "comments, strings and regular expressions", "shop.js",
                "/* name: 'A' */ const quote = /[\"'{]/g;\n({ // name: 'B'\n  description: \"name: 'C', {\",\n"
                    + "  workflows: [], name: 'Shop project',\n})"),
            Arguments.of(
                "a variable", "shop.js",
                "const project = {workflows: [], name: \"Shop project\"};\nproject;"),
            Arguments.of("shorthand workflows", "shop.js",
                "const workflows = [];\n({workflows, name: 'Shop project'})"),
            Arguments.of(
                "an unused object before the project", "shop.js",
                "const old = {name: 'Other', workflows: []};\n({name: 'Shop project', workflows: []})"),
            Arguments.of("escaped characters", "shop.js", "({name: \"\\u0053hop project\", workflows: []})"),
            Arguments.of(
                "a Python dictionary", "shop.py",
                "# it's {\n{'workflows': [{'name': 'pay', 'tasks': []}], 'name': 'Shop project'}\n"),
            Arguments.of(
                "a Python namespace", "shop.py",
                "import types\n\n\"\"\"name=\"A\" {\"\"\"\n\ntypes.SimpleNamespace(\n    workflows=["
                    + "{\"name\": \"pay\"}],\n    name=\"Shop project\",\n)\n"),
            Arguments.of(
                "an imported Python namespace", "shop.py",
                "from types import SimpleNamespace\n\n\ndef pay(input):\n    return SimpleNamespace(name='B')\n\n\n"
                    + "SimpleNamespace(name='Shop project', workflows=[SimpleNamespace(name='pay', perform=pay)])\n"),
            Arguments.of(
                "a Python variable on the last line", "shop.py",
                "project = {\n    'name': 'Shop project',\n    'workflows': [],\n}\n\nproject\n"),
            Arguments.of(
                "functions before the project", "shop.js",
                "function pay(input) {\n  if (input.name) { input.name = 'B'; }\n\n  return input.total / 2;\n}\n"
                    + "({name: 'Shop project', workflows: [{name: 'pay', perform: pay}]})"),
            Arguments.of(
                "assignments in a task of the project", "shop.js",
                "({name: 'Shop project', workflows: [{name: 'pay', tasks: [{perform(input) { const p = {}; "
                    + "p.name = 'B'; return {...input, ...p}; }}]}]});"));
    }

    private static Stream<Arguments> unreadableProjectFiles() {
        return Stream.of(
            Arguments.of("a computed name", "shop.js", "({name: PREFIX + ' project', workflows: []})"),
            Arguments.of("a concatenated name", "shop.js", "({name: 'Shop project' + suffix, workflows: []})"),
            Arguments.of("a template with a value", "shop.js", "({name: `Shop ${kind}`, workflows: []})"),
            Arguments.of("a shorthand name", "shop.js", "const name = 'Shop project';\n({name, workflows: []})"),
            Arguments.of("a spread", "shop.js", "({name: 'Shop project', workflows: [], ...overrides})"),
            Arguments.of("a second name", "shop.js", "({name: 'Shop project', workflows: [], name: 'Other'})"),
            Arguments.of(
                "a name set later", "shop.js",
                "const project = {name: 'Shop project', workflows: []};\nproject.name = 'Other';\nproject;"),
            Arguments.of(
                "a Python name set later", "shop.py",
                "project = {'name': 'Shop project', 'workflows': []}\nproject['name'] = 'Other'\nproject\n"),
            Arguments.of(
                "a Python name updated later", "shop.py",
                "project = {'name': 'Shop project', 'workflows': []}\nproject.update(name='Other')\nproject\n"),
            Arguments.of(
                "a computed key", "shop.js", "({name: 'Shop project', workflows: [], ['na' + 'me']: 'Other'})"),
            Arguments.of(
                "only workflow names", "shop.js", "({workflows: [{name: 'Shop project', tasks: []}]})"),
            Arguments.of("an argument beside another", "shop.js",
                "Object.assign({name: 'Shop project', workflows: []}, other)"),
            Arguments.of("a formatted Python name", "shop.py", "{'name': f'Shop project', 'workflows': []}"),
            Arguments.of("an open string", "shop.js", "({name: 'Shop project, workflows: []})"),
            Arguments.of(
                "a spread variable with another name", "shop.js",
                "const base = {name: 'Shop project', workflows: []};\n({...base, name: 'Other'})"),
            Arguments.of(
                "a Python spread with another name", "shop.py",
                "base = {'name': 'Shop project', 'workflows': []}\n{**base, 'name': 'Other'}\n"),
            Arguments.of(
                "a Python merge", "shop.py",
                "base = {'name': 'Shop project', 'workflows': []}\nbase | {'name': 'Other'}\n"),
            Arguments.of(
                "a Python merge in place", "shop.py",
                "base = {'name': 'Shop project', 'workflows': []}\nbase |= {'name': 'Other'}\nbase\n"),
            Arguments.of(
                "a Python copy with another name", "shop.py",
                "base = {'name': 'Shop project', 'workflows': []}\ndict(base, name='Other')\n"),
            Arguments.of(
                "an assignment in a called function", "shop.js",
                "const p = {name: 'Shop project', workflows: []};\n(function () { p.name = 'Other'; })();\np;"),
            Arguments.of(
                "an assignment in a condition", "shop.js",
                "const p = {name: 'Shop project', workflows: []};\nif (x) { p.name = 'Other'; }\np;"),
            Arguments.of(
                "an assignment inside a Python block", "shop.py",
                "p = {'name': 'Shop project', 'workflows': []}\nif x:\n    p['name'] = 'Other'\np\n"),
            Arguments.of(
                "an assignment through another variable", "shop.js",
                "const p = {name: 'Shop project', workflows: []};\nconst q = p;\nq.name = 'Other';\np;"),
            Arguments.of(
                "an assignment in a template", "shop.js",
                "const p = {name: 'Shop project', workflows: []};\nconst t = `${p.name = 'Other'}`;\np;"),
            Arguments.of(
                "a variable changed through globals", "shop.py",
                "p = {'name': 'Shop project', 'workflows': []}\nglobals()['p']['name'] = 'Other'\np\n"),
            Arguments.of(
                "a variable assigned twice", "shop.js",
                "let p = {name: 'Shop project', workflows: []};\np = {name: 'Other', workflows: []};\np;"),
            Arguments.of(
                "a variable assigned in a condition", "shop.py",
                "if x:\n    p = {'name': 'Shop project', 'workflows': []}\np\n"),
            Arguments.of("a getter", "shop.js", "({get name() { return 'Shop project'; }, workflows: []})"),
            Arguments.of("a conditional project", "shop.js", "x ? ({name: 'Shop project'}) : ({workflows: []})"),
            Arguments.of(
                "another last value", "shop.js", "({name: 'Shop project', workflows: []});\nmake('Other');"),
            Arguments.of(
                "a project in a call", "shop.js", "make({name: 'Shop project', workflows: []})"),
            Arguments.of("a property of the project", "shop.js", "({name: 'Shop project', workflows: []}).other"),
            Arguments.of("an ES module", "shop.js", "export default {name: 'Shop project', workflows: []};"),
            Arguments.of(
                "a replaced Python namespace", "shop.py",
                "import types\ntypes.SimpleNamespace = make\ntypes.SimpleNamespace(name='Shop project')\n"),
            Arguments.of(
                "another Python namespace class", "shop.py",
                "from shop import SimpleNamespace\nSimpleNamespace(name='Shop project', workflows=[])\n"),
            Arguments.of(
                "a Python namespace of a dictionary", "shop.py",
                "import types\ntypes.SimpleNamespace(**{'name': 'Other'}, name='Shop project')\n"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("readableProjectFiles")
    void testDeployReadsTheProjectNameOfACorrectFile(String title, String fileName, String content) throws Exception {
        Path projectFile = Files.writeString(tempDir.resolve(fileName), content);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"Shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            deploy(stub, projectFile, "DEVELOPMENT");

            assertEquals(List.of("PUT " + APP_COMMIT_PATH, "POST " + DEPLOY_PATH), writes(stub));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unreadableProjectFiles")
    void testDeployRefusesTheCommitWhenTheProjectNameIsNotCertain(String title, String fileName, String content)
        throws Exception {

        Path projectFile = Files.writeString(tempDir.resolve(fileName), content);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + APP_PATH, RoutedStubApi.response(200, APP),
                "GET " + PROJECT_PATH, RoutedStubApi.response(200, "{\"id\":12,\"name\":\"Shop project\"}"),
                "PUT " + APP_COMMIT_PATH, RoutedStubApi.response(200, "{\"gitCommitSha\":\"" + COMMIT + "\"}"),
                "POST " + DEPLOY_PATH, RoutedStubApi.response(204, "")))) {

            CliException cliException = assertThrows(
                CliException.class, () -> deploy(stub, projectFile, "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains("cannot be read"), cliException.getMessage());
            assertTrue(cliException.getMessage()
                .contains("app commit set --app-id 42"), cliException.getMessage());
            assertEquals(List.of(), writes(stub));
        }
    }
}
