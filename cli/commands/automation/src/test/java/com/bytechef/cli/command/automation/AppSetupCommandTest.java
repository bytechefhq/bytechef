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

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class AppSetupCommandTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TOKEN = "btc_member_key_never_printed";

    private static final String COMMIT = "0a1b2c3d";

    private static final String DIRECTORY = "bytechef/workflows/orders";

    private static final String CODE_FILE = "({\"workflows\": [{name: \"pay\", tasks: []}], \"name\": \"Orders\"})\n";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream appStderr = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteChefState byteChefState = new ByteChefState();
    private Path repository;

    @BeforeEach
    void setUp() throws IOException {
        repository = tempDir.resolve("repository");

        Files.createDirectories(repository.resolve(".git"));
        Files.createDirectories(repository.resolve(DIRECTORY));
        Files.writeString(repository.resolve(DIRECTORY + "/orders.json"), "{\"label\": \"Orders\", \"tasks\": []}\n");
        Files.writeString(repository.resolve("orders.js"), CODE_FILE);
        Files.writeString(
            repository.resolve("needs.json"),
            "{\"connections\": {\"crm\": {\"componentName\": \"hubspot\", \"connectionVersion\": 1}}}\n");
    }

    @Test
    void testTheVisualWorkflowSetupShipsTheAppWithItsProject() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.startWithResponder(byteChefState)) {
            long projectId = createApp(stub, "Orders");

            linkAndFillApp(stub);

            workflowCommand().apply(
                DIRECTORY, null, false, false, projectId, 1L, null, stub.host(), TOKEN, "DEVELOPMENT");

            needsCommand().commitSet(COMMIT, "main", null, null, stub.host(), TOKEN, "DEVELOPMENT", "json");
            projectCommand().publish(
                DIRECTORY, null, false, false, COMMIT, null, null, null, stub.host(), TOKEN, "DEVELOPMENT");

            assertEquals(List.of("Orders"), byteChefState.projectNames());
            assertEquals(
                List.of(new PublishedVersion(projectId, 1, List.of("Orders"), List.of("42@" + COMMIT))),
                byteChefState.publishedVersions);

            deploymentCommand().projectDeploymentCreate(
                projectId, null, null, null, null, true, 1L, null, stub.host(), TOKEN, "DEVELOPMENT");

            assertEquals(List.of("42@" + COMMIT), byteChefState.deployedApps);
        }
    }

    @Test
    void testApplyWithoutTheProjectIdStopsInsteadOfMakingASecondProject() throws Exception {
        try (RoutedStubApi stub = RoutedStubApi.startWithResponder(byteChefState)) {
            long projectId = createApp(stub, "Orders");

            CliException cliException = assertThrows(
                CliException.class,
                () -> workflowCommand().apply(
                    DIRECTORY, null, false, false, null, 1L, null, stub.host(), TOKEN, "DEVELOPMENT"));

            assertTrue(cliException.getMessage()
                .contains("--project-id " + projectId), cliException.getMessage());
            assertEquals(List.of("Orders"), byteChefState.projectNames());
        }
    }

    @Test
    void testTheCodeWorkflowSetupShipsTheAppWithItsProject() throws Exception {
        String projectFile = repository.resolve("orders.js")
            .toString();

        try (RoutedStubApi stub = RoutedStubApi.startWithResponder(byteChefState)) {
            projectCommand().deploy(
                1L, projectFile, false, false, null, null, null, null, null, stub.host(), TOKEN, "DEVELOPMENT");

            long projectId = createApp(stub, String.valueOf(byteChefState.projectId("Orders")));

            linkAndFillApp(stub);

            projectCommand().deploy(
                1L, projectFile, true, false, null, COMMIT, null, null, null, stub.host(), TOKEN, "DEVELOPMENT");

            assertEquals(List.of("Orders"), byteChefState.projectNames());
            assertEquals(
                List.of(
                    new PublishedVersion(projectId, 1, List.of("pay"), List.of()),
                    new PublishedVersion(projectId, 2, List.of("pay"), List.of("42@" + COMMIT))),
                byteChefState.publishedVersions);
            assertEquals(List.of("42@" + COMMIT), byteChefState.deployedApps);
            assertFalse(
                appStderr.toString(StandardCharsets.UTF_8)
                    .contains("workflow apply"),
                appStderr.toString(StandardCharsets.UTF_8));
        }
    }

    @Test
    void testApplyToTheCodeWorkflowProjectOfTheAppIsRefused() throws Exception {
        String projectFile = repository.resolve("orders.js")
            .toString();

        try (RoutedStubApi stub = RoutedStubApi.startWithResponder(byteChefState)) {
            projectCommand().deploy(
                1L, projectFile, false, false, null, null, null, null, null, stub.host(), TOKEN, "DEVELOPMENT");

            long projectId = byteChefState.projectId("Orders");

            CliException cliException = assertThrows(
                CliException.class,
                () -> workflowCommand().apply(
                    DIRECTORY, null, false, false, projectId, 1L, null, stub.host(), TOKEN, "DEVELOPMENT"));

            assertEquals(2, cliException.exitCode());
            assertFalse(Files.exists(repository.resolve(DIRECTORY + "/project.json")));
        }
    }

    private long createApp(RoutedStubApi stub, String project) throws IOException {
        AutomationAppCommand automationAppCommand = appCommand();

        automationAppCommand.create(
            project, "my-app", null, "VERCEL", ".env.local", false, null, stub.host(), TOKEN, "DEVELOPMENT", 1L,
            "json");

        return OBJECT_MAPPER.readTree(stdout.toString(StandardCharsets.UTF_8))
            .get("projectId")
            .asLong();
    }

    private void linkAndFillApp(RoutedStubApi stub) {
        AutomationAppCommand automationAppCommand = appCommand();

        automationAppCommand.link(42L, null, null, null, stub.host(), TOKEN, "DEVELOPMENT", 1L, "json");

        AutomationAppNeedsCommand automationAppNeedsCommand = needsCommand();

        automationAppNeedsCommand.needsSet(
            repository.resolve("needs.json")
                .toString(),
            null, true, null, null, stub.host(), TOKEN, "DEVELOPMENT", "json");
        automationAppNeedsCommand.previewSet(
            null, null, "crm=12", null, null, null, null, null, null, stub.host(), TOKEN, "DEVELOPMENT", "json");
    }

    private AutomationAppCommand appCommand() {
        AutomationAppCommand automationAppCommand = new AutomationAppCommand();

        automationAppCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppCommand.setEnvironmentVariables(Map.of());
        automationAppCommand.setWorkingDirectory(repository);
        automationAppCommand.setOutput(printStream(stdout), printStream(appStderr));

        return automationAppCommand;
    }

    private AutomationProjectDeploymentCommand deploymentCommand() {
        AutomationProjectDeploymentCommand automationProjectDeploymentCommand =
            new AutomationProjectDeploymentCommand();

        automationProjectDeploymentCommand.setConfigPath(tempDir.resolve("no-config"));
        automationProjectDeploymentCommand.setEnvironmentVariables(Map.of());

        return automationProjectDeploymentCommand;
    }

    private AutomationAppNeedsCommand needsCommand() {
        AutomationAppNeedsCommand automationAppNeedsCommand = new AutomationAppNeedsCommand();

        automationAppNeedsCommand.setConfigPath(tempDir.resolve("no-config"));
        automationAppNeedsCommand.setEnvironmentVariables(Map.of());
        automationAppNeedsCommand.setWorkingDirectory(repository);
        automationAppNeedsCommand.setOutput(
            printStream(new ByteArrayOutputStream()), printStream(new ByteArrayOutputStream()));

        return automationAppNeedsCommand;
    }

    private AutomationProjectCommand projectCommand() {
        AutomationProjectCommand automationProjectCommand = new AutomationProjectCommand();

        automationProjectCommand.setConfigPath(tempDir.resolve("no-config"));
        automationProjectCommand.setEnvironmentVariables(Map.of());
        automationProjectCommand.setWorkingDirectory(repository);
        automationProjectCommand.setOutput(
            printStream(new ByteArrayOutputStream()), printStream(new ByteArrayOutputStream()));

        return automationProjectCommand;
    }

    private AutomationWorkflowCommand workflowCommand() {
        AutomationWorkflowCommand automationWorkflowCommand = new AutomationWorkflowCommand();

        automationWorkflowCommand.setConfigPath(tempDir.resolve("no-config"));
        automationWorkflowCommand.setEnvironmentVariables(Map.of());
        automationWorkflowCommand.setWorkingDirectory(repository);
        automationWorkflowCommand.setOutput(
            printStream(new ByteArrayOutputStream()), printStream(new ByteArrayOutputStream()));

        return automationWorkflowCommand;
    }

    private static PrintStream printStream(ByteArrayOutputStream outputStream) {
        return new PrintStream(outputStream, true, StandardCharsets.UTF_8);
    }

    private record PublishedVersion(long projectId, int version, List<String> workflows, List<String> apps) {
    }

    private record StubWorkflow(String uuid, String label, int version) {
    }

    private static final class StubProject {

        private final boolean codeWorkflow;
        private final long id;
        private final String name;
        private final Map<String, StubWorkflow> workflows = new LinkedHashMap<>();
        private int draftVersion = 1;

        private StubProject(long id, String name, boolean codeWorkflow) {
            this.id = id;
            this.name = name;
            this.codeWorkflow = codeWorkflow;
        }

        private String workflowId(String workflowUuid) {
            return workflowUuid + "-draft-" + draftVersion;
        }
    }

    private static final class ByteChefState implements Function<RoutedStubApi.Request, RoutedStubApi.Response> {

        private static final String API_PATH = "/api/automation/v1";

        private final List<String> deployedApps = new ArrayList<>();
        private final List<StubProject> projects = new ArrayList<>();
        private final List<PublishedVersion> publishedVersions = new ArrayList<>();
        private String appCommit;
        private Long appProjectId;
        private boolean needsAccepted;

        @Override
        public RoutedStubApi.Response apply(RoutedStubApi.Request request) {
            try {
                return respond(request);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }

        private long projectId(String name) {
            return projects.stream()
                .filter(project -> name.equalsIgnoreCase(project.name))
                .mapToLong(project -> project.id)
                .findFirst()
                .orElseThrow();
        }

        private List<String> projectNames() {
            return projects.stream()
                .map(project -> project.name)
                .toList();
        }

        private static Map<String, Object> toBasicProject(StubProject project) {
            Map<String, Object> projectMap = new LinkedHashMap<>();

            projectMap.put("id", project.id);
            projectMap.put("name", project.name);
            projectMap.put("codeWorkflow", project.codeWorkflow);
            projectMap.put("lastVersion", project.draftVersion);

            return projectMap;
        }

        private static Map<String, Object> toProject(StubProject project) {
            Map<String, Object> projectMap = toBasicProject(project);
            List<Map<String, Object>> versions = new ArrayList<>();

            for (int version = 1; version < project.draftVersion; version++) {
                versions.add(Map.of("version", version, "status", "PUBLISHED"));
            }

            versions.add(Map.of("version", project.draftVersion, "status", "DRAFT"));

            projectMap.put("versions", versions);
            projectMap.put(
                "workflows", project.workflows.values()
                    .stream()
                    .map(
                        workflow -> Map.of(
                            "id", project.workflowId(workflow.uuid), "uuid", workflow.uuid, "label", workflow.label))
                    .toList());

            return projectMap;
        }

        private RoutedStubApi.Response respond(RoutedStubApi.Request request) throws IOException {
            String route = request.method() + " " + request.path()
                .substring(API_PATH.length());

            return switch (route) {
                case "GET /projects" -> json(
                    projects.stream()
                        .map(ByteChefState::toBasicProject)
                        .toList());
                case "POST /projects" -> json(
                    Map.of("projectId", addProject(body(request).get("name")
                        .asText(), false).id));
                case "POST /projects/deploy" -> deployProject(request);
                case "POST /project-deployments" -> deployVersion(body(request).get("projectId")
                    .asLong());
                case "POST /apps" -> createApp(request);
                case "GET /apps/42" -> json(app());
                case "POST /apps/42/preview/secret-key" -> json(
                    Map.of("appInstance", preview(), "secretKey", "bca_secret"));
                case "GET /apps/42/preview", "PUT /apps/42/preview/choices" -> json(
                    Map.of("appInstance", preview(), "missingNeeds", List.of()));
                case "PUT /apps/42/draft/needs" -> {
                    needsAccepted = body(request).get("accept")
                        .asBoolean();

                    yield json(Map.of("appId", 42, "accepted", needsAccepted, "needsAccepted", needsAccepted));
                }
                case "PUT /apps/42/draft/commit" -> {
                    appCommit = body(request).get("gitCommitSha")
                        .asText();

                    yield json(Map.of("gitCommitSha", appCommit));
                }
                default -> respondForProject(request);
            };
        }

        private RoutedStubApi.Response respondForProject(RoutedStubApi.Request request) throws IOException {
            List<String> segments = List.of(request.path()
                .substring(API_PATH.length() + 1)
                .split("/"));

            if (segments.size() < 2 || !"projects".equals(segments.getFirst())) {
                return null;
            }

            StubProject project = projects.stream()
                .filter(curProject -> curProject.id == Long.parseLong(segments.get(1)))
                .findFirst()
                .orElseThrow();

            if (segments.size() == 5) {
                String workflowUuid = segments.get(3);
                StubWorkflow workflow = project.workflows.get(workflowUuid);
                StubWorkflow savedWorkflow = new StubWorkflow(workflowUuid, workflow.label, workflow.version + 1);

                project.workflows.put(workflowUuid, savedWorkflow);

                return json(toWorkflowVersion(project, savedWorkflow, "warnings", List.of()));
            }

            String resource = segments.size() == 2 ? "" : segments.get(2);

            return switch (request.method() + " " + resource) {
                case "GET " -> json(toProject(project));
                case "GET workflows" -> json(
                    project.workflows.values()
                        .stream()
                        .map(workflow -> toWorkflowVersion(project, workflow, "label", workflow.label))
                        .toList());
                case "POST workflows" -> {
                    String uuid = "uuid-" + (project.workflows.size() + 1);
                    StubWorkflow workflow = new StubWorkflow(uuid, body(request).get("label")
                        .asText(), 0);

                    project.workflows.put(uuid, workflow);

                    yield json(toWorkflowVersion(project, workflow));
                }
                case "POST publish" -> {
                    int version = publish(project);

                    yield json(
                        Map.of(
                            "projectVersion", version, "workflows", project.workflows.values()
                                .stream()
                                .map(workflow -> toWorkflowVersion(project, workflow))
                                .toList()));
                }
                default -> null;
            };
        }

        private StubProject addProject(String name, boolean codeWorkflow) {
            StubProject project = new StubProject(projects.size() + 5L, name, codeWorkflow);

            projects.add(project);

            return project;
        }

        private RoutedStubApi.Response createApp(RoutedStubApi.Request request) throws IOException {
            appProjectId = Long.valueOf(request.query()
                .substring("projectId=".length()));

            return RoutedStubApi.response(201, OBJECT_MAPPER.writeValueAsString(app()));
        }

        private RoutedStubApi.Response deployProject(RoutedStubApi.Request request) throws IOException {
            StubProject project = projects.stream()
                .filter(curProject -> "Orders".equalsIgnoreCase(curProject.name))
                .findFirst()
                .orElseGet(() -> addProject("Orders", true));

            if (!project.codeWorkflow) {
                return RoutedStubApi.response(
                    400,
                    "{\"title\":\"Error\",\"status\":400,\"detail\":\"A project named 'Orders' already exists and is not "
                        + "a code workflow project\"}");
            }

            project.workflows.put("pay", new StubWorkflow("pay", "pay", 1));

            publish(project);

            if ("enable=true".equals(request.query())) {
                deployVersion(project.id);
            }

            return RoutedStubApi.response(204, "");
        }

        private RoutedStubApi.Response deployVersion(long projectId) throws IOException {
            PublishedVersion lastVersion = publishedVersions.stream()
                .filter(publishedVersion -> publishedVersion.projectId == projectId)
                .reduce((first, second) -> second)
                .orElseThrow();

            deployedApps.addAll(lastVersion.apps);

            return json(Map.of("id", 15, "projectId", projectId, "projectVersion", lastVersion.version));
        }

        private int publish(StubProject project) {
            int version = project.draftVersion;
            boolean appShips = appProjectId != null && appProjectId == project.id && needsAccepted;

            publishedVersions.add(
                new PublishedVersion(
                    project.id, version, project.workflows.values()
                        .stream()
                        .map(StubWorkflow::label)
                        .toList(),
                    appShips ? List.of("42@" + appCommit) : List.of()));

            project.draftVersion++;
            project.workflows.replaceAll((uuid, workflow) -> new StubWorkflow(uuid, workflow.label, 0));

            return version;
        }

        private Map<String, Object> app() {
            return Map.of(
                "id", 42, "name", "my-app", "projectId", appProjectId, "workspaceId", 1, "kind", "STANDALONE",
                "instances", List.of());
        }

        private static Map<String, Object> preview() {
            return Map.of("id", 9, "uuid", "preview-uuid", "appId", 42, "workspaceId", 1, "environment", "DEVELOPMENT");
        }

        private static Map<String, Object> toWorkflowVersion(StubProject project, StubWorkflow workflow) {
            Map<String, Object> workflowMap = new LinkedHashMap<>();

            workflowMap.put("version", workflow.version);
            workflowMap.put("workflowId", project.workflowId(workflow.uuid));
            workflowMap.put("workflowUuid", workflow.uuid);

            return workflowMap;
        }

        private static Map<String, Object> toWorkflowVersion(
            StubProject project, StubWorkflow workflow, String field, Object value) {

            Map<String, Object> workflowMap = toWorkflowVersion(project, workflow);

            workflowMap.put(field, value);

            return workflowMap;
        }

        private static JsonNode body(RoutedStubApi.Request request) throws IOException {
            return OBJECT_MAPPER.readTree(request.body());
        }

        private static RoutedStubApi.Response json(Object value) throws IOException {
            return RoutedStubApi.response(200, OBJECT_MAPPER.writeValueAsString(value));
        }
    }
}
