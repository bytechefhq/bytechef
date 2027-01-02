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
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class AutomationWorkflowCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TOKEN = "btc_member_key_never_printed";

    private static final String PROJECTS_PATH = "/api/automation/v1/projects";

    private static final String WORKFLOWS_PATH = PROJECTS_PATH + "/12/workflows";

    private static final String DIRECTORY = "bytechef/workflows/orders";

    private static final String DEFINITION = "{\"label\": \"Orders\", \"tasks\": []}\n";

    @TempDir
    Path tempDir;

    private Path repository;
    private Path projectDirectory;
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

    @BeforeEach
    void setUp() throws IOException {
        repository = tempDir.resolve("repository");
        projectDirectory = repository.resolve(DIRECTORY);

        Files.createDirectories(repository.resolve(".git"));
        Files.createDirectories(projectDirectory);
    }

    private AutomationWorkflowCommand command() {
        AutomationWorkflowCommand automationWorkflowCommand = new AutomationWorkflowCommand();

        automationWorkflowCommand.setConfigPath(tempDir.resolve("no-config"));
        automationWorkflowCommand.setEnvironmentVariables(Map.of());
        automationWorkflowCommand.setWorkingDirectory(repository);
        automationWorkflowCommand.setOutput(
            new PrintStream(stdout, true, StandardCharsets.UTF_8),
            new PrintStream(stderr, true, StandardCharsets.UTF_8));

        return automationWorkflowCommand;
    }

    private void apply(RoutedStubApi stub, String file, boolean createNew, boolean replace, Long workspaceId) {
        command().apply(
            DIRECTORY, file, createNew, replace, null, workspaceId, null, stub.host(), TOKEN, "DEVELOPMENT");
    }

    private void applyToProject(RoutedStubApi stub, long projectId, boolean createNew) {
        command().apply(
            DIRECTORY, null, createNew, false, projectId, 1L, null, stub.host(), TOKEN, "DEVELOPMENT");
    }

    private void export(RoutedStubApi stub, String file, boolean overwrite) {
        command().export(DIRECTORY, file, overwrite, null, stub.host(), TOKEN, "DEVELOPMENT");
    }

    private String printed() {
        return stdout.toString(StandardCharsets.UTF_8) + stderr.toString(StandardCharsets.UTF_8);
    }

    private void writeProjectFile(String host, String workflowsJson) throws IOException {
        Files.writeString(
            projectDirectory.resolve("project.json"),
            "{\"bytechefUrl\": \"" + host + "\", \"environment\": \"DEVELOPMENT\", \"projectId\": 12, "
                + "\"workflows\": " + workflowsJson + "}\n");
    }

    private void writeApplied(String workflowUuid, int version) throws IOException {
        WorkflowFiles.writeAppliedFile(
            appliedFile(), WorkflowFiles.AppliedFile.empty()
                .withVersion(workflowUuid, "id-" + workflowUuid, version));
    }

    private Path appliedFile() {
        return repository.resolve(".bytechef/applied.json");
    }

    private Integer appliedVersion(String workflowUuid) throws IOException {
        return WorkflowFiles.readAppliedFile(appliedFile())
            .version(workflowUuid);
    }

    private WorkflowFiles.ProjectFile projectFile() throws IOException {
        return WorkflowFiles.readProjectFile(projectDirectory);
    }

    private static String json(Map<String, Object> value) throws JsonProcessingException {
        return OBJECT_MAPPER.writeValueAsString(value);
    }

    private static Map<String, Object> summary(String workflowUuid, String label, int version) {
        Map<String, Object> summary = new LinkedHashMap<>();

        summary.put("label", label);
        summary.put("version", version);
        summary.put("workflowId", "id-" + workflowUuid);
        summary.put("workflowUuid", workflowUuid);

        return summary;
    }

    @SafeVarargs
    private static String summaries(Map<String, Object>... summaries) throws JsonProcessingException {
        return OBJECT_MAPPER.writeValueAsString(List.of(summaries));
    }

    private static String applied(String workflowUuid, int version, String... warnings)
        throws JsonProcessingException {

        return json(
            Map.of(
                "version", version, "warnings", List.of(warnings), "workflowId", "id-" + workflowUuid, "workflowUuid",
                workflowUuid));
    }

    private static String definition(String workflowUuid, String definition, int version)
        throws JsonProcessingException {

        return json(
            Map.of(
                "definition", definition, "version", version, "workflowId", "id-" + workflowUuid, "workflowUuid",
                workflowUuid));
    }

    private static String problem(int status, String reason, String detail, String... problems)
        throws JsonProcessingException {

        return json(
            Map.of(
                "detail", detail, "problems", List.of(problems), "reason", reason, "status", status, "title",
                "Refused"));
    }

    private static JsonNode body(RoutedStubApi stub, String method, String path) throws IOException {
        RoutedStubApi.Request request = stub.lastRequest(method, path)
            .orElseThrow(() -> new AssertionError("No " + method + " " + path + " in " + stub.requests()));

        return OBJECT_MAPPER.readTree(request.body());
    }

    private static long count(RoutedStubApi stub, String method, String path) {
        return stub.requests()
            .stream()
            .filter(request -> request.method()
                .equals(method) &&
                request.path()
                    .equals(path))
            .count();
    }

    @Test
    void testApplyRefusesProfileMismatchBeforeAnyCall() throws Exception {
        writeProjectFile("https://other.example", "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("https://other.example"),
                exception.getMessage());
            assertTrue(
                exception.getMessage()
                    .contains("--profile"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyRefusesAnEnvironmentOtherThanDevelopmentBeforeAnyCall() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(
                CliException.class,
                () -> command().apply(DIRECTORY, null, false, false, null, 1L, null, stub.host(), TOKEN, "PRODUCTION"));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--environment DEVELOPMENT"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyWithoutProjectIdNeedsWorkspaceIdBeforeAnyCall() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--workspace-id"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyCreatesTheProjectAndTheWorkflowOnFirstApply() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[{\"id\":3,\"name\":\"Other\"}]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":12}"),
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + WORKFLOWS_PATH,
                RoutedStubApi.response(200, "{\"workflowUuid\":\"u-new\",\"workflowId\":\"w-new\",\"version\":0}"),
                "PUT " + WORKFLOWS_PATH + "/u-new/definition",
                RoutedStubApi.response(200, applied("u-new", 1, "Task 'a' has no connection"))))) {

            apply(stub, null, false, false, 1L);

            JsonNode createProjectBody = body(stub, "POST", PROJECTS_PATH);

            assertEquals(1, createProjectBody.get("workspaceId")
                .asLong());
            assertEquals("orders", createProjectBody.get("name")
                .asText());
            assertEquals("Orders", body(stub, "POST", WORKFLOWS_PATH).get("label")
                .asText());

            JsonNode applyBody = body(stub, "PUT", WORKFLOWS_PATH + "/u-new/definition");

            assertEquals(0, applyBody.get("version")
                .asInt());
            assertEquals("w-new", applyBody.get("expectedWorkflowId")
                .asText());
            assertEquals(OBJECT_MAPPER.readTree(DEFINITION), OBJECT_MAPPER.readTree(applyBody.get("definition")
                .asText()));
            assertEquals(
                new WorkflowFiles.ProjectFile(
                    stub.host(), "DEVELOPMENT", 12L,
                    Map.of("orders.json", new WorkflowFiles.WorkflowEntry("u-new", null))),
                projectFile());
            assertEquals(1, appliedVersion("u-new"));
            assertTrue(printed().contains("Task 'a' has no connection"), printed());

            for (RoutedStubApi.Request request : stub.requests()) {
                assertEquals("DEVELOPMENT", request.environment());
                assertEquals("Bearer " + TOKEN, request.authorization());
            }

            assertFalse(printed().contains(TOKEN), printed());
        }
    }

    @Test
    void testApplyStopsOnLeftoverWorkflowWithSameLabel() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("left", "Orders", 2)))))) {

            writeProjectFile(stub.host(), "{}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("orders.json"), printed());
            assertTrue(printed().contains("left"), printed());
            assertTrue(printed().contains(
                "bytechef automation workflow apply " + DIRECTORY + " --file orders.json --create-new"), printed());
            assertEquals(0, count(stub, "POST", WORKFLOWS_PATH));
            assertEquals(Map.of(), projectFile().workflows());
        }
    }

    @Test
    void testApplyCreateNewCreatesAnotherWorkflowDespiteALeftover() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("left", "Orders", 2))),
                "POST " + WORKFLOWS_PATH,
                RoutedStubApi.response(200, "{\"workflowUuid\":\"u-new\",\"workflowId\":\"w-new\",\"version\":0}"),
                "PUT " + WORKFLOWS_PATH + "/u-new/definition", RoutedStubApi.response(200, applied("u-new", 1))))) {

            writeProjectFile(stub.host(), "{}");

            apply(stub, null, true, false, null);

            assertEquals(1, count(stub, "POST", WORKFLOWS_PATH));
            assertEquals(
                "u-new", projectFile().workflows()
                    .get("orders.json")
                    .workflowUuid());
            assertEquals(1, appliedVersion("u-new"));
        }
    }

    @Test
    void testApplySendsTheAppliedVersionAndTheKind() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 5))),
                "PUT " + WORKFLOWS_PATH + "/u1/definition", RoutedStubApi.response(200, applied("u1", 6))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\", \"kind\": \"APP_CALLABLE\"}}");

            apply(stub, null, false, false, null);

            JsonNode applyBody = body(stub, "PUT", WORKFLOWS_PATH + "/u1/definition");

            assertEquals(5, applyBody.get("version")
                .asInt());
            assertEquals("APP_CALLABLE", applyBody.get("kind")
                .asText());
            assertEquals("id-u1", applyBody.get("expectedWorkflowId")
                .asText());
            assertEquals(6, appliedVersion("u1"));
            assertEquals(0, count(stub, "POST", WORKFLOWS_PATH));
        }
    }

    @Test
    void testApplyWritesVersionAfterEachSuccess() throws Exception {
        Files.writeString(projectDirectory.resolve("billing.json"), "{\"label\": \"Billing\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        WorkflowFiles.writeAppliedFile(
            appliedFile(), WorkflowFiles.AppliedFile.empty()
                .withVersion("u-billing", "id-u-billing", 3)
                .withVersion("u-orders", "id-u-orders", 7));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH,
                RoutedStubApi.response(
                    200, summaries(summary("u-billing", "Billing", 3), summary("u-orders", "Orders", 7))),
                "PUT " + WORKFLOWS_PATH + "/u-billing/definition", RoutedStubApi.response(200, applied("u-billing", 4)),
                "PUT " + WORKFLOWS_PATH + "/u-orders/definition",
                RoutedStubApi.response(
                    422, problem(422, "VALIDATION", "The definition has errors", "Task 'a' has no type"))))) {

            writeProjectFile(
                stub.host(), "{\"billing.json\": {\"workflowUuid\": \"u-billing\"}, \"orders.json\": "
                    + "{\"workflowUuid\": \"u-orders\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(1, exception.exitCode());
            assertEquals(4, appliedVersion("u-billing"));
            assertEquals(7, appliedVersion("u-orders"));
            assertTrue(printed().contains("orders.json"), printed());
            assertTrue(printed().contains("VALIDATION"), printed());
            assertTrue(printed().contains("Task 'a' has no type"), printed());
        }
    }

    @Test
    void testApplyStopsOnVersionConflict() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 6))),
                "PUT " + WORKFLOWS_PATH + "/u1/definition",
                RoutedStubApi.response(
                    409, problem(409, "VERSION_CONFLICT", "Workflow id-u1 was modified after version 5 was read"))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertEquals(5, appliedVersion("u1"));
            assertTrue(printed().contains("orders.json"), printed());
            assertTrue(printed().contains("workflow export"), printed());
            assertTrue(printed().contains("--overwrite"), printed());
            assertTrue(printed().contains("--replace"), printed());
        }
    }

    @Test
    void testApplyStopsWhenTheProjectWasPublishedSinceTheCheckoutRecordedIt() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        WorkflowFiles.writeAppliedFile(
            appliedFile(), WorkflowFiles.AppliedFile.empty()
                .withVersion("u1", "id-a", 5));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 5))),
                "PUT " + WORKFLOWS_PATH + "/u1/definition",
                RoutedStubApi.response(
                    409,
                    json(
                        Map.of(
                            "detail", "Project 12 was published since workflow u1 was read: its DRAFT is now "
                                + "workflow id-b, not id-a, so nothing was saved.",
                            "problems", List.of(), "reason", "VERSION_CONFLICT", "status", 409, "title",
                            "Conflict", "workflowId", "id-b")))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            JsonNode applyBody = body(stub, "PUT", WORKFLOWS_PATH + "/u1/definition");

            assertEquals(2, exception.exitCode());
            assertEquals("id-a", applyBody.get("expectedWorkflowId")
                .asText());
            assertEquals(5, applyBody.get("version")
                .asInt());
            assertTrue(printed().contains("was published in ByteChef since"), printed());
            assertTrue(printed().contains("id-b"), printed());
            assertTrue(printed().contains("--overwrite"), printed());
            assertTrue(printed().contains("--replace"), printed());
            assertEquals(
                new WorkflowFiles.AppliedWorkflow(5, "id-a"), WorkflowFiles.readAppliedFile(appliedFile())
                    .recorded("u1"));
        }
    }

    @Test
    void testApplyTreatsAnEntryWithoutDraftIdAsNeverApplied() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        Files.createDirectories(repository.resolve(".bytechef"));
        Files.writeString(appliedFile(), "{\"workflows\": {\"u1\": {\"version\": 4}}}\n");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 4))),
                "GET " + WORKFLOWS_PATH + "/u1", RoutedStubApi.response(200, definition("u1", DEFINITION, 4))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(
                printed().contains("bytechef automation workflow apply " + DIRECTORY + " --file orders.json --replace"),
                printed());
            assertEquals(0, count(stub, "PUT", WORKFLOWS_PATH + "/u1/definition"));
        }
    }

    @Test
    void testApplyPrintsTheProblemDetailOfARefusedRequest() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 5))),
                "PUT " + WORKFLOWS_PATH + "/u1/definition",
                RoutedStubApi.response(
                    400,
                    json(
                        Map.of(
                            "detail", "Workflow id-u1 is an AI agent workflow; edit it with the agent tools.",
                            "status", 400, "title", "Bad Request")))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(1, exception.exitCode());
            assertEquals(
                "Not applied (refused, fix and apply again: orders.json). See the lines above.",
                exception.getMessage());
            assertTrue(
                printed().contains(
                    DIRECTORY + "/orders.json: Request failed (HTTP 400): Workflow id-u1 is an AI agent workflow; "
                        + "edit it with the agent tools."),
                printed());
            assertFalse(printed().contains(TOKEN), printed());
            assertEquals(5, appliedVersion("u1"));
        }
    }

    @Test
    void testApplyStopsOnAnExistingWorkflowThisCheckoutNeverApplied() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 4))),
                "GET " + WORKFLOWS_PATH + "/u1", RoutedStubApi.response(200, definition("u1", DEFINITION, 4))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("bytechef automation workflow export " + DIRECTORY), printed());
            assertTrue(
                printed().contains("bytechef automation workflow apply " + DIRECTORY + " --file orders.json --replace"),
                printed());
            assertEquals(0, count(stub, "PUT", WORKFLOWS_PATH + "/u1/definition"));
            assertEquals(null, appliedVersion("u1"));
        }
    }

    @Test
    void testApplyReplaceOverwritesTheServerVersion() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 4))),
                "GET " + WORKFLOWS_PATH + "/u1", RoutedStubApi.response(200, definition("u1", DEFINITION, 4)),
                "PUT " + WORKFLOWS_PATH + "/u1/definition", RoutedStubApi.response(200, applied("u1", 5))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            apply(stub, null, false, true, null);

            JsonNode applyBody = body(stub, "PUT", WORKFLOWS_PATH + "/u1/definition");

            assertEquals(4, applyBody.get("version")
                .asInt());
            assertEquals("id-u1", applyBody.get("expectedWorkflowId")
                .asText());
            assertEquals(5, appliedVersion("u1"));
        }
    }

    @Test
    void testApplyStopsOnAUuidTheServerLacks() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("gone", 3);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "PUT " + WORKFLOWS_PATH + "/gone/definition",
                RoutedStubApi.response(404, "{\"detail\":\"Project 12 has no DRAFT workflow with uuid gone\"}")))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"gone\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(printed().contains("gone"), printed());
            assertTrue(printed().contains(
                "bytechef automation workflow apply " + DIRECTORY + " --file orders.json --create-new"), printed());
            assertEquals(0, count(stub, "POST", WORKFLOWS_PATH));
            assertEquals(
                "gone", projectFile().workflows()
                    .get("orders.json")
                    .workflowUuid());
        }
    }

    @Test
    void testApplyCreateNewRecreatesAWorkflowTheServerLacks() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("gone", 3);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "PUT " + WORKFLOWS_PATH + "/gone/definition",
                RoutedStubApi.response(404, "{\"detail\":\"Project 12 has no DRAFT workflow with uuid gone\"}"),
                "POST " + WORKFLOWS_PATH,
                RoutedStubApi.response(200, "{\"workflowUuid\":\"u-new\",\"workflowId\":\"w-new\",\"version\":0}"),
                "PUT " + WORKFLOWS_PATH + "/u-new/definition", RoutedStubApi.response(200, applied("u-new", 1))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"gone\", \"kind\": \"SCHEDULED\"}}");

            apply(stub, null, true, false, null);

            assertEquals(
                new WorkflowFiles.WorkflowEntry("u-new", "SCHEDULED"), projectFile().workflows()
                    .get("orders.json"));
            assertEquals(1, appliedVersion("u-new"));
            assertEquals(null, appliedVersion("gone"));
        }
    }

    @Test
    void testApplyReportsADeletedFileAndAnUntrackedWorkflowWithoutDeletingThem() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH,
                RoutedStubApi.response(
                    200,
                    summaries(
                        summary("u1", "Orders", 5), summary("u-billing", "Billing", 2),
                        summary("u-extra", "Extra", 1))),
                "PUT " + WORKFLOWS_PATH + "/u1/definition", RoutedStubApi.response(200, applied("u1", 6))))) {

            writeProjectFile(
                stub.host(), "{\"billing.json\": {\"workflowUuid\": \"u-billing\"}, \"orders.json\": "
                    + "{\"workflowUuid\": \"u1\"}}");

            apply(stub, null, false, false, null);

            assertTrue(printed().contains("billing.json"), printed());
            assertTrue(printed().contains("u-billing"), printed());
            assertTrue(printed().contains("u-extra"), printed());
            assertTrue(
                stub.requests()
                    .stream()
                    .noneMatch(request -> request.method()
                        .equals("DELETE")),
                String.valueOf(stub.requests()));
            assertTrue(projectFile().workflows()
                .containsKey("billing.json"));
            assertEquals(6, appliedVersion("u1"));
        }
    }

    @Test
    void testApplyOnlyTheNamedFile() throws Exception {
        Files.writeString(projectDirectory.resolve("billing.json"), "{\"label\": \"Billing\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        WorkflowFiles.writeAppliedFile(
            appliedFile(), WorkflowFiles.AppliedFile.empty()
                .withVersion("u-billing", "id-u-billing", 3)
                .withVersion("u-orders", "id-u-orders", 7));

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "PUT " + WORKFLOWS_PATH + "/u-orders/definition",
                RoutedStubApi.response(200, applied("u-orders", 8))))) {

            writeProjectFile(
                stub.host(), "{\"billing.json\": {\"workflowUuid\": \"u-billing\"}, \"orders.json\": "
                    + "{\"workflowUuid\": \"u-orders\"}}");

            apply(stub, "orders.json", false, false, null);

            assertEquals(1, stub.requests()
                .size());
            assertEquals(8, appliedVersion("u-orders"));
            assertEquals(3, appliedVersion("u-billing"));
        }
    }

    @Test
    void testApplyRefusesAFileThatIsNotJson() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), "{\"label\": ");
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, summaries(summary("u1", "Orders", 5)))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(1, exception.exitCode());
            assertTrue(printed().contains("orders.json"), printed());
            assertEquals(0, count(stub, "PUT", WORKFLOWS_PATH + "/u1/definition"));
        }
    }

    @Test
    void testApplyReplaceNeedsFileWhenTheDirectoryHoldsSeveralWorkflowFiles() throws Exception {
        Files.writeString(projectDirectory.resolve("billing.json"), "{\"label\": \"Billing\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, true, null));

            assertEquals(1, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--replace"),
                exception.getMessage());
            assertTrue(
                exception.getMessage()
                    .contains("--file"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyCreateNewNeedsFileWhenTheDirectoryHoldsSeveralWorkflowFiles() throws Exception {
        Files.writeString(projectDirectory.resolve("billing.json"), "{\"label\": \"Billing\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            writeProjectFile(stub.host(), "{}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, true, false, null));

            assertEquals(1, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--create-new"),
                exception.getMessage());
            assertTrue(
                exception.getMessage()
                    .contains("--file"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyReplaceWithFileLeavesAnotherFilesConflictStanding() throws Exception {
        Files.writeString(projectDirectory.resolve("a.json"), "{\"label\": \"A\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("b.json"), "{\"label\": \"B\", \"tasks\": []}\n");
        writeApplied("u-a", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH,
                RoutedStubApi.response(200, summaries(summary("u-a", "A", 6), summary("u-b", "B", 4))),
                "GET " + WORKFLOWS_PATH + "/u-b", RoutedStubApi.response(200, definition("u-b", DEFINITION, 4)),
                "PUT " + WORKFLOWS_PATH + "/u-a/definition",
                RoutedStubApi.response(
                    409, problem(409, "VERSION_CONFLICT", "Workflow id-u-a was modified after version 5 was read")),
                "PUT " + WORKFLOWS_PATH + "/u-b/definition", RoutedStubApi.response(200, applied("u-b", 5))))) {

            writeProjectFile(
                stub.host(), "{\"a.json\": {\"workflowUuid\": \"u-a\"}, \"b.json\": {\"workflowUuid\": \"u-b\"}}");

            CliException firstRun = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, firstRun.exitCode());

            apply(stub, "b.json", false, true, null);

            assertEquals(5, appliedVersion("u-b"));
            assertEquals(1, count(stub, "PUT", WORKFLOWS_PATH + "/u-a/definition"));
            assertEquals(5, body(stub, "PUT", WORKFLOWS_PATH + "/u-a/definition").get("version")
                .asInt());

            CliException thirdRun = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, thirdRun.exitCode());
            assertEquals(5, appliedVersion("u-a"));
            assertEquals(2, count(stub, "PUT", WORKFLOWS_PATH + "/u-a/definition"));
            assertEquals(5, body(stub, "PUT", WORKFLOWS_PATH + "/u-a/definition").get("version")
                .asInt());
        }
    }

    @Test
    void testApplyThroughTheShellParsesTheDirectoryArgument() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            int code = CliApplication.execute(
                "automation", "workflow", "apply", projectDirectory.toString(), "--create-new", "--host", stub.host(),
                "--token", TOKEN, "--environment", "PRODUCTION");

            assertEquals(2, code);
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testExportWritesTheDefinitionAndItsVersion() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"label\":\"Orders\",\"tasks\":[]}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            export(stub, "orders.json", false);

            assertEquals(
                """
                    {
                      "label": "Orders",
                      "tasks": []
                    }
                    """,
                Files.readString(projectDirectory.resolve("orders.json")));
            assertEquals(9, appliedVersion("u1"));
            assertTrue(printed().contains("orders.json"), printed());
        }
    }

    @Test
    void testExportRefusesToOverwriteChangedFile() throws Exception {
        String localDefinition = "{\"label\": \"Orders\", \"tasks\": [{\"name\": \"local\"}]}\n";

        Files.writeString(projectDirectory.resolve("orders.json"), localDefinition);
        writeApplied("u1", 9);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"label\":\"Orders\",\"tasks\":[]}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> export(stub, "orders.json", false));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--overwrite"),
                exception.getMessage());
            assertEquals(localDefinition, Files.readString(projectDirectory.resolve("orders.json")));
            assertEquals(9, appliedVersion("u1"));
        }
    }

    @Test
    void testExportOverwriteReplacesAChangedFile() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), "{\"label\": \"Local\"}\n");
        writeApplied("u1", 5);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"label\":\"Orders\",\"tasks\":[]}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            export(stub, "orders.json", true);

            assertEquals(
                OBJECT_MAPPER.readTree("{\"label\":\"Orders\",\"tasks\":[]}"),
                OBJECT_MAPPER.readTree(Files.readString(projectDirectory.resolve("orders.json"))));
            assertEquals(9, appliedVersion("u1"));
        }
    }

    @Test
    void testExportOfAnUnchangedFileRecordsTheVersionAndKeepsTheFile() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"tasks\":[],\"label\":\"Orders\"}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            export(stub, "orders.json", false);

            assertEquals(DEFINITION, Files.readString(projectDirectory.resolve("orders.json")));
            assertEquals(9, appliedVersion("u1"));
        }
    }

    @Test
    void testExportRefusesProfileMismatchBeforeAnyCall() throws Exception {
        writeProjectFile("https://other.example", "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(CliException.class, () -> export(stub, "orders.json", false));

            assertEquals(2, exception.exitCode());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyKeepsGoingAfterAFailedFileAndKeepsTheDecisionExitCode() throws Exception {
        Files.writeString(projectDirectory.resolve("a.json"), "{\"label\": \"A\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("b.json"), "{\"label\": \"B\", \"tasks\": []}\n");
        Files.writeString(projectDirectory.resolve("c.json"), "{\"label\": \"C\", \"tasks\": []}\n");

        WorkflowFiles.AppliedFile applied = WorkflowFiles.AppliedFile.empty();

        applied = applied.withVersion("ua", "id-ua", 1);
        applied = applied.withVersion("ub", "id-ub", 1);
        applied = applied.withVersion("uc", "id-uc", 1);

        WorkflowFiles.writeAppliedFile(appliedFile(), applied);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH,
                RoutedStubApi.response(200,
                    summaries(summary("ua", "A", 1), summary("ub", "B", 1), summary("uc", "C", 1))),
                "PUT " + WORKFLOWS_PATH + "/ua/definition", RoutedStubApi.response(500, "{\"detail\":\"Boom\"}"),
                "PUT " + WORKFLOWS_PATH + "/ub/definition",
                RoutedStubApi.response(401, "{\"detail\":\"Expired key\"}"),
                "PUT " + WORKFLOWS_PATH + "/uc/definition", RoutedStubApi.response(200, applied("uc", 2))))) {

            writeProjectFile(
                stub.host(),
                "{\"a.json\": {\"workflowUuid\": \"ua\"}, \"b.json\": {\"workflowUuid\": \"ub\"}, "
                    + "\"c.json\": {\"workflowUuid\": \"uc\"}}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertEquals(
                "Not applied (needs a human decision: b.json; refused, fix and apply again: a.json). See the lines "
                    + "above.",
                exception.getMessage());
            assertEquals(1, count(stub, "PUT", WORKFLOWS_PATH + "/uc/definition"));
            assertEquals(2, appliedVersion("uc"));
            assertTrue(printed().contains(DIRECTORY + "/a.json: Request failed (HTTP 500): Boom."), printed());
            assertTrue(printed().contains(DIRECTORY + "/b.json: Authentication failed (HTTP 401)"), printed());
            assertFalse(printed().contains(TOKEN), printed());
        }
    }

    @Test
    void testApplyExitsThreeWhenTheOnlyFailureIsNotFound() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + WORKFLOWS_PATH, RoutedStubApi.response(404, "{\"detail\":\"No project 12\"}")))) {

            writeProjectFile(stub.host(), "{}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(3, exception.exitCode());
            assertTrue(printed().contains(DIRECTORY + "/orders.json: Not found (HTTP 404): No project 12."), printed());
        }
    }

    @Test
    void testApplyExitsOneWhenANotFoundFailureMeetsAnotherFailure() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);
        Files.writeString(projectDirectory.resolve("broken.json"), "{not json");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + WORKFLOWS_PATH, RoutedStubApi.response(404, "{\"detail\":\"No project 12\"}")))) {

            writeProjectFile(stub.host(), "{}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(1, exception.exitCode());
            assertTrue(printed().contains(DIRECTORY + "/broken.json is not valid JSON"), printed());
        }
    }

    @Test
    void testApplyConflictCreatingAWorkflowNeedsAHumanDecision() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]"),
                "POST " + WORKFLOWS_PATH,
                RoutedStubApi.response(409, problem(409, "PROJECT_PUBLISHING", "The project is being published"))))) {

            writeProjectFile(stub.host(), "{}");

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, null));

            assertEquals(2, exception.exitCode());
            assertTrue(
                printed().contains(
                    "ByteChef refused creating workflow 'Orders' (PROJECT_PUBLISHING): The project is being "
                        + "published. Nothing was saved."),
                printed());
        }
    }

    @Test
    void testApplyConflictCreatingTheProjectNeedsAHumanDecision() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[]"), "POST " + PROJECTS_PATH,
                RoutedStubApi.response(409, problem(409, "PROJECT_NAME_TAKEN", "A project named orders exists"))))) {

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, 1L));

            assertEquals(2, exception.exitCode());
            assertEquals(
                "ByteChef refused creating project 'orders' (PROJECT_NAME_TAKEN): A project named orders exists. "
                    + "Nothing was saved. Ask before going on.",
                exception.getMessage());
        }
    }

    @Test
    void testApplyUnreadableReplyToCreatingTheProjectNamesTheListToCheck() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[]"), "POST " + PROJECTS_PATH,
                RoutedStubApi.response(200, "<html>proxy</html>")))) {

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, 1L));

            assertEquals(1, exception.exitCode());
            assertEquals(
                "ByteChef gave no usable reply. The request may have reached ByteChef: run 'bytechef automation "
                    + "project list --workspace-id 1' before retrying.",
                exception.getMessage());
            assertFalse(Files.readString(projectDirectory.resolve("orders.json"))
                .isEmpty());
        }
    }

    @Test
    void testExportReportsALocalFileThatIsNotJsonWithoutItsContent() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), "{\"label\": \"secret-value\",\n  oops}\n");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"label\":\"Orders\",\"tasks\":[]}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            CliException exception = assertThrows(CliException.class, () -> export(stub, "orders.json", false));

            assertEquals(1, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .startsWith(DIRECTORY + "/orders.json is not valid JSON at line 2, column"),
                exception.getMessage());
            assertFalse(exception.getMessage()
                .contains("secret-value"), exception.getMessage());
            assertFalse(exception.getMessage()
                .contains("oops"), exception.getMessage());
            assertTrue(
                Files.readString(projectDirectory.resolve("orders.json"))
                    .contains("oops"));
        }
    }

    @Test
    void testExportOverwriteReplacesALocalFileThatIsNotJson() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), "{not json\n");

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + WORKFLOWS_PATH + "/u1",
                RoutedStubApi.response(200, definition("u1", "{\"label\":\"Orders\",\"tasks\":[]}", 9))))) {

            writeProjectFile(stub.host(), "{\"orders.json\": {\"workflowUuid\": \"u1\"}}");

            export(stub, "orders.json", true);

            assertEquals(
                OBJECT_MAPPER.readTree("{\"label\":\"Orders\",\"tasks\":[]}"),
                OBJECT_MAPPER.readTree(Files.readString(projectDirectory.resolve("orders.json"))));
        }
    }

    @Test
    void testWorkflowListOfAnEmptyReplyFails() throws Exception {
        try (RoutedStubApi stub =
            RoutedStubApi.start(Map.of("GET " + PROJECTS_PATH + "/12", RoutedStubApi.response(200, "")))) {
            CliException exception = assertThrows(
                CliException.class,
                () -> command().projectWorkflowList(12L, "json", null, stub.host(), TOKEN, "DEVELOPMENT"));

            assertEquals(1, exception.exitCode());
            assertEquals("ByteChef returned an empty response for project 12.", exception.getMessage());
        }
    }

    @Test
    void testWorkflowListOfAProjectWithoutWorkflowsPrintsAnEmptyList() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of("GET " + PROJECTS_PATH + "/12", RoutedStubApi.response(200, "{\"id\":12,\"name\":\"orders\"}")))) {

            command().projectWorkflowList(12L, "json", null, stub.host(), TOKEN, "DEVELOPMENT");

            assertEquals(
                OBJECT_MAPPER.readTree("[]"), OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8)));
        }
    }

    private static Map<String, RoutedStubApi.Response> existingProjectRoutes(String drafts)
        throws JsonProcessingException {

        return Map.of(
            "GET " + PROJECTS_PATH,
            RoutedStubApi.response(200, "[{\"id\":12,\"name\":\"Sales\",\"codeWorkflow\":false}]"),
            "GET " + PROJECTS_PATH + "/12",
            RoutedStubApi.response(
                200, "{\"id\":12,\"name\":\"Sales\",\"codeWorkflow\":false,\"lastVersion\":2,\"versions\":["
                    + "{\"version\":1,\"status\":\"PUBLISHED\"},{\"version\":2,\"status\":\"DRAFT\"}]}"),
            "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, drafts),
            "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":13}"),
            "POST " + WORKFLOWS_PATH,
            RoutedStubApi.response(200, "{\"workflowUuid\":\"u-new\",\"workflowId\":\"w-new\",\"version\":0}"),
            "PUT " + WORKFLOWS_PATH + "/u-new/definition", RoutedStubApi.response(200, applied("u-new", 1)));
    }

    private void assertNothingWritten(RoutedStubApi stub) {
        assertTrue(
            stub.requests()
                .stream()
                .allMatch(request -> "GET".equals(request.method())),
            String.valueOf(stub.requests()));
        assertFalse(Files.exists(projectDirectory.resolve("project.json")));
    }

    @Test
    void testApplyWithAProjectIdUsesTheExistingProjectAndRecordsIt() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(existingProjectRoutes("[]"))) {
            applyToProject(stub, 12, false);

            assertEquals(0, count(stub, "POST", PROJECTS_PATH));
            assertEquals(
                new WorkflowFiles.ProjectFile(
                    stub.host(), "DEVELOPMENT", 12L,
                    Map.of("orders.json", new WorkflowFiles.WorkflowEntry("u-new", null))),
                projectFile());
            assertTrue(printed().contains("Using project 12 'Sales'"), printed());

            apply(stub, null, false, false, null);

            assertEquals(1, count(stub, "GET", PROJECTS_PATH));
        }
    }

    @Test
    void testApplyWithAProjectIdTheWorkspaceDoesNotHaveWritesNothing() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(existingProjectRoutes("[]"))) {
            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 99, false));

            assertEquals(3, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("Workspace 1 has no project 99"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyWithAProjectIdNeedsAWorkspaceBeforeAnyCall() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            CliException exception = assertThrows(
                CliException.class,
                () -> command().apply(
                    DIRECTORY, null, false, false, 12L, null, null, stub.host(), TOKEN, "DEVELOPMENT"));

            assertEquals(4, exception.exitCode());
            assertEquals(List.of(), stub.requests());
        }
    }

    @Test
    void testApplyRefusesAProjectIdOtherThanTheRecordedOneBeforeAnyCall() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(Map.of())) {
            writeProjectFile(stub.host(), "{}");

            String projectFileContent = Files.readString(projectDirectory.resolve("project.json"));
            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 13, false));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("already has projectId 12, not 13"),
                exception.getMessage());
            assertEquals(List.of(), stub.requests());
            assertEquals(projectFileContent, Files.readString(projectDirectory.resolve("project.json")));
        }
    }

    @Test
    void testApplyWithTheRecordedProjectIdApplies() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(existingProjectRoutes("[]"))) {
            writeProjectFile(stub.host(), "{}");

            applyToProject(stub, 12, false);

            assertEquals(1, appliedVersion("u-new"));
        }
    }

    @Test
    void testApplyRefusesToCreateAProjectWhoseNameTheWorkspaceHas() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(200, "[{\"id\":3,\"name\":\"Other\"},{\"id\":12,\"name\":\"Orders\"}]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":13}")))) {

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, 1L));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("--project-id 12"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyNamesEveryProjectThatHasTheName() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(
                    200, "[{\"id\":12,\"name\":\"Orders\"},{\"id\":14,\"name\":\"ORDERS\"},"
                        + "{\"id\":15,\"name\":\"orders\",\"codeWorkflow\":true}]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":13}")))) {

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, 1L));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("12, 14, 15 (code workflows)"),
                exception.getMessage());
            assertTrue(
                exception.getMessage()
                    .contains("--project-id <id>"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyDoesNotOfferACodeWorkflowProjectWithTheSameName() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(200, "[{\"id\":12,\"name\":\"Orders\",\"codeWorkflow\":true}]"),
                "POST " + PROJECTS_PATH, RoutedStubApi.response(200, "{\"projectId\":13}")))) {

            CliException exception = assertThrows(CliException.class, () -> apply(stub, null, false, false, 1L));

            assertEquals(2, exception.exitCode());
            assertFalse(
                exception.getMessage()
                    .contains("--project-id"),
                exception.getMessage());
            assertTrue(
                exception.getMessage()
                    .contains("Rename the directory"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyRefusesTheProjectIdOfACodeWorkflowProject() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(200, "[{\"id\":12,\"name\":\"Sales\",\"codeWorkflow\":true}]"),
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]")))) {

            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 12, false));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("bytechef automation project deploy"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyRefusesAProjectWhoseOwnReplySaysItHasCodeWorkflows() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH,
                RoutedStubApi.response(200, "[{\"id\":12,\"name\":\"Sales\",\"codeWorkflow\":false}]"),
                "GET " + PROJECTS_PATH + "/12",
                RoutedStubApi.response(
                    200, "{\"id\":12,\"name\":\"Sales\",\"codeWorkflow\":true,\"lastVersion\":1,\"versions\":["
                        + "{\"version\":1,\"status\":\"DRAFT\"}]}"),
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]")))) {

            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 12, false));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("bytechef automation project deploy"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyRefusesTheProjectIdOfAProjectWithoutADraftVersion() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            Map.of(
                "GET " + PROJECTS_PATH, RoutedStubApi.response(200, "[{\"id\":12,\"name\":\"Sales\"}]"),
                "GET " + PROJECTS_PATH + "/12",
                RoutedStubApi.response(
                    200, "{\"id\":12,\"name\":\"Sales\",\"lastVersion\":1,\"versions\":["
                        + "{\"version\":1,\"status\":\"PUBLISHED\"}]}"),
                "GET " + WORKFLOWS_PATH, RoutedStubApi.response(200, "[]")))) {

            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 12, false));

            assertEquals(2, exception.exitCode());
            assertTrue(
                exception.getMessage()
                    .contains("version 1 of project 12 'Sales' is not a DRAFT"),
                exception.getMessage());
            assertNothingWritten(stub);
        }
    }

    @Test
    void testApplyToAnExistingProjectStopsOnAWorkflowWithTheSameLabelAndGoesOnWithCreateNew() throws Exception {
        Files.writeString(projectDirectory.resolve("orders.json"), DEFINITION);

        try (RoutedStubApi stub = RoutedStubApi.start(
            existingProjectRoutes(summaries(summary("left", "Orders", 2), summary("other", "Refunds", 1))))) {

            CliException exception = assertThrows(CliException.class, () -> applyToProject(stub, 12, false));

            assertEquals(2, exception.exitCode());
            assertEquals(0, count(stub, "POST", WORKFLOWS_PATH));
            assertTrue(printed().contains("--create-new"), printed());
            assertTrue(printed().contains("Refunds"), printed());
            assertEquals(Long.valueOf(12), projectFile().projectId());

            apply(stub, null, true, false, null);

            assertEquals(1, count(stub, "POST", WORKFLOWS_PATH));
            assertEquals(1, appliedVersion("u-new"));
        }
    }
}
