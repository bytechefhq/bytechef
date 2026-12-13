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

package com.bytechef.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * @author Ivica Cardic
 */
class OpenApiSpecContractTest {

    private static final Set<String> HTTP_METHODS = Set.of(
        "delete", "get", "head", "options", "patch", "post", "put", "trace");

    private static final Set<String> OPERATIONS_WITHOUT_PUBLIC_ENDPOINT = Set.of(
        "POST /api/automation/v1/projects",
        "POST /api/automation/v1/projects/{projectId}/publish",
        "GET /api/automation/v1/projects/{projectId}/workflows",
        "POST /api/automation/v1/projects/{projectId}/workflows",
        "GET /api/automation/v1/projects/{projectId}/workflows/{workflowUuid}",
        "PUT /api/automation/v1/projects/{projectId}/workflows/{workflowUuid}/definition");

    private static final String SERVER_LIBRARIES_DIRECTORY = "server/ee/libs";

    @ParameterizedTest
    @ValueSource(strings = {
        "cli/clients/automation-configuration/openapi.yaml", "cli/clients/embedded-execution/openapi.yaml"
    })
    void testEveryCliOperationExistsUnchangedInTheServerPublicSpecs(String cliSpecification) throws IOException {
        Path rootDirectory = rootDirectory();

        Map<String, String> cliOperations = operations(rootDirectory.resolve(cliSpecification));
        Map<String, String> serverOperations = serverOperations(rootDirectory);

        List<String> mismatches = new ArrayList<>();

        for (Map.Entry<String, String> cliOperation : cliOperations.entrySet()) {
            String operation = cliOperation.getKey();
            String cliOperationId = cliOperation.getValue();

            if (OPERATIONS_WITHOUT_PUBLIC_ENDPOINT.contains(operation)) {
                continue;
            }

            String serverOperationId = serverOperations.get(operation);

            if (!cliOperationId.equals(serverOperationId)) {
                mismatches.add(operation + " " + cliOperationId + " (server operationId: " + serverOperationId + ")");
            }
        }

        assertFalse(cliOperations.isEmpty(), cliSpecification + " has no operations");
        assertEquals(List.of(), mismatches, cliSpecification + " drifted from the server public specs");
    }

    @Test
    void testOperationsWithoutPublicEndpointStillHaveNone() throws IOException {
        Map<String, String> serverOperations = serverOperations(rootDirectory());

        List<String> operationsWithEndpoint = new ArrayList<>();

        for (String operation : OPERATIONS_WITHOUT_PUBLIC_ENDPOINT) {
            if (serverOperations.containsKey(operation)) {
                operationsWithEndpoint.add(operation);
            }
        }

        assertEquals(List.of(), operationsWithEndpoint);
    }

    private static Map<String, String> serverOperations(Path rootDirectory) throws IOException {
        Map<String, String> serverOperations = new LinkedHashMap<>();
        List<Path> serverSpecifications;

        try (Stream<Path> paths = Files.walk(rootDirectory.resolve(SERVER_LIBRARIES_DIRECTORY), 6)) {
            serverSpecifications = paths.filter(OpenApiSpecContractTest::isPublicServerSpecification)
                .sorted()
                .toList();
        }

        assertFalse(serverSpecifications.isEmpty(), "No server public specs under " + SERVER_LIBRARIES_DIRECTORY);

        for (Path serverSpecification : serverSpecifications) {
            serverOperations.putAll(operations(serverSpecification));
        }

        return serverOperations;
    }

    private static boolean isPublicServerSpecification(Path path) {
        Path fileName = path.getFileName();
        Path parent = path.getParent();

        if (fileName == null || parent == null || !"openapi.yaml".equals(fileName.toString())) {
            return false;
        }

        Path parentName = parent.getFileName();

        if (parentName == null) {
            return false;
        }

        String parentDirectoryName = parentName.toString();

        return parentDirectoryName.endsWith("-public-rest");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> operations(Path specification) throws IOException {
        Map<String, Object> document;

        try (Reader reader = Files.newBufferedReader(specification, StandardCharsets.UTF_8)) {
            Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));

            document = yaml.load(reader);
        }

        List<Map<String, Object>> servers = (List<Map<String, Object>>) document.get("servers");
        Map<String, Object> firstServer = servers.getFirst();
        String serverUrl = (String) firstServer.get("url");

        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) document.get("paths");
        Map<String, String> operations = new LinkedHashMap<>();

        for (Map.Entry<String, Map<String, Object>> pathEntry : paths.entrySet()) {
            Map<String, Object> pathItem = pathEntry.getValue();

            for (Map.Entry<String, Object> methodEntry : pathItem.entrySet()) {
                if (HTTP_METHODS.contains(methodEntry.getKey())) {
                    Map<String, Object> operation = (Map<String, Object>) methodEntry.getValue();
                    String method = methodEntry.getKey();

                    operations.put(
                        method.toUpperCase(Locale.ROOT) + " " + serverUrl + pathEntry.getKey(),
                        (String) operation.get("operationId"));
                }
            }
        }

        return operations;
    }

    private static Path rootDirectory() {
        Path workingDirectory = Path.of(System.getProperty("user.dir"));
        Path directory = workingDirectory.toAbsolutePath();

        while (directory != null) {
            if (Files.exists(directory.resolve("settings.gradle.kts"))
                && Files.isDirectory(directory.resolve(SERVER_LIBRARIES_DIRECTORY))) {

                return directory;
            }

            directory = directory.getParent();
        }

        throw new IllegalStateException("No Gradle root directory above " + System.getProperty("user.dir"));
    }
}
