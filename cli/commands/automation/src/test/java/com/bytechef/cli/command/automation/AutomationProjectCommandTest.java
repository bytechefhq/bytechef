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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class AutomationProjectCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TOKEN = "btc_member_key_never_printed";

    private static final String WORKFLOWS_PATH = "/api/automation/v1/projects/12/workflows";

    private static final String PUBLISH_PATH = "/api/automation/v1/projects/12/publish";

    private static final String DIRECTORY = "bytechef/workflows/orders";

    private static final String DRAFTS =
        """
            [{"workflowUuid":"u-orders","workflowId":"w-orders-3","label":"Orders","version":5},\
            {"workflowUuid":"u-extra","workflowId":"w-extra-3","label":"Extra","version":2}]""";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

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

            command(repository).publish(DIRECTORY, "First release", null, stub.host(), TOKEN, "DEVELOPMENT");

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
        Path repository = repository();

        WorkflowFiles.writeAppliedFile(
            WorkflowFiles.appliedFilePath(repository), WorkflowFiles.AppliedFile.empty()
                .withVersion("u-orders", "w-orders-3", 5));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, DRAFTS),
                "POST " + PUBLISH_PATH,
                RoutedStubApi.response(
                    409, "{\"reason\":\"PUBLISH_IN_PROGRESS\",\"detail\":\"Another publish is running.\"}")))) {

            writeProjectFile(repository, stub.host());

            CliException exception = assertThrows(
                CliException.class,
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
                () -> command(repository).publish(DIRECTORY, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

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
        try (StubApi stub = StubApi.start(204, "")) {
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
}
