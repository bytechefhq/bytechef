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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class WorkflowFilesTest {

    @TempDir
    Path tempDir;

    private List<String> fileNamesIn(Path directory) throws IOException {
        try (Stream<Path> paths = Files.list(directory)) {
            return paths.map(path -> String.valueOf(path.getFileName()))
                .sorted()
                .toList();
        }
    }

    @Test
    void testWriteIsAtomic() throws IOException {
        Path target = tempDir.resolve("project.json");

        WorkflowFiles.writeAtomically(target, "{\"projectId\": 1}\n");

        IOException exception = assertThrows(
            IOException.class, () -> WorkflowFiles.writeAtomically(target, temporaryFile -> {
                Files.writeString(temporaryFile, "{\"projectId\":", StandardCharsets.UTF_8);

                throw new IOException("disk full");
            }));

        assertEquals("disk full", exception.getMessage());
        assertEquals("{\"projectId\": 1}\n", Files.readString(target));
        assertEquals(List.of("project.json"), fileNamesIn(tempDir));
    }

    @Test
    void testProjectFileIsWrittenWithSortedKeysTwoSpaceIndentAndATrailingNewline() throws IOException {
        WorkflowFiles.ProjectFile projectFile = new WorkflowFiles.ProjectFile(
            "https://bytechef.example", "DEVELOPMENT", 12L,
            Map.of(
                "orders.json", new WorkflowFiles.WorkflowEntry("uuid-orders", "APP_CALLABLE"),
                "billing.json", new WorkflowFiles.WorkflowEntry("uuid-billing", null)));

        WorkflowFiles.writeProjectFile(tempDir, projectFile);

        assertEquals(
            """
                {
                  "bytechefUrl": "https://bytechef.example",
                  "environment": "DEVELOPMENT",
                  "projectId": 12,
                  "workflows": {
                    "billing.json": {
                      "workflowUuid": "uuid-billing"
                    },
                    "orders.json": {
                      "kind": "APP_CALLABLE",
                      "workflowUuid": "uuid-orders"
                    }
                  }
                }
                """,
            Files.readString(tempDir.resolve("project.json")));
        assertEquals(projectFile, WorkflowFiles.readProjectFile(tempDir));
    }

    @Test
    void testAppliedFileIsWrittenUnderDotBytechefAndReadBack() throws IOException {
        Path appliedFile = WorkflowFiles.appliedFilePath(tempDir);
        WorkflowFiles.AppliedFile applied = WorkflowFiles.AppliedFile.empty()
            .withVersion("uuid-orders", "w-orders", 4);

        WorkflowFiles.writeAppliedFile(appliedFile, applied);

        assertEquals(tempDir.resolve(".bytechef/applied.json"), appliedFile);
        assertEquals(
            """
                {
                  "workflows": {
                    "uuid-orders": {
                      "version": 4,
                      "workflowId": "w-orders"
                    }
                  }
                }
                """,
            Files.readString(appliedFile));
        assertEquals(applied, WorkflowFiles.readAppliedFile(appliedFile));
    }

    @Test
    void testMissingFilesReadAsEmpty() throws IOException {
        assertEquals(
            new WorkflowFiles.ProjectFile(null, null, null, Map.of()), WorkflowFiles.readProjectFile(tempDir));
        assertEquals(
            WorkflowFiles.AppliedFile.empty(),
            WorkflowFiles.readAppliedFile(WorkflowFiles.appliedFilePath(tempDir)));
    }

    @Test
    void testUnreadableProjectFileNamesTheFile() throws IOException {
        Files.writeString(tempDir.resolve("project.json"), "{\"projectId\": ");

        IOException exception = assertThrows(IOException.class, () -> WorkflowFiles.readProjectFile(tempDir));

        assertTrue(
            exception.getMessage()
                .contains(String.valueOf(tempDir.resolve("project.json"))),
            exception.getMessage());
    }

    @Test
    void testRepositoryRootIsTheNearestAncestorHoldingGit() throws IOException {
        Path repository = tempDir.resolve("repository");
        Path projectDirectory = repository.resolve("bytechef/workflows/orders");
        Path workingDirectory = tempDir.resolve("elsewhere");

        Files.createDirectories(repository.resolve(".git"));
        Files.createDirectories(projectDirectory);
        Files.createDirectories(workingDirectory);

        assertEquals(repository, WorkflowFiles.findRepositoryRoot(projectDirectory, workingDirectory));

        Path worktree = tempDir.resolve("worktree");
        Path worktreeProject = worktree.resolve("bytechef/workflows/orders");

        Files.createDirectories(worktreeProject);
        Files.writeString(worktree.resolve(".git"), "gitdir: /somewhere/else\n");

        assertEquals(worktree, WorkflowFiles.findRepositoryRoot(worktreeProject, workingDirectory));
    }

    @Test
    void testRepositoryRootFallsBackToTheWorkingDirectory() throws IOException {
        Path projectDirectory = tempDir.resolve("bytechef/workflows/orders");
        Path workingDirectory = tempDir.resolve("cwd");

        Files.createDirectories(projectDirectory);
        Files.createDirectories(workingDirectory);

        Path repositoryRoot = WorkflowFiles.findRepositoryRoot(projectDirectory, workingDirectory);

        assertTrue(
            repositoryRoot.equals(workingDirectory) || Files.exists(repositoryRoot.resolve(".git")),
            String.valueOf(repositoryRoot));
    }

    @Test
    void testToJsonPrettyPrintsInTheDefinitionOrderWithATrailingNewline() throws IOException {
        String json = WorkflowFiles.toJson(
            WorkflowFiles.parseJson("{\"tasks\":[{\"name\":\"a\",\"type\":\"b/v1/c\"}],\"label\":\"Orders\","
                + "\"inputs\":[],\"meta\":{}}"));

        assertEquals(
            """
                {
                  "tasks": [
                    {
                      "name": "a",
                      "type": "b/v1/c"
                    }
                  ],
                  "label": "Orders",
                  "inputs": [],
                  "meta": {}
                }
                """,
            json);
    }
}
