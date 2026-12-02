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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * @author Ivica Cardic
 */
final class WorkflowFiles {

    static final String PROJECT_FILE_NAME = "project.json";
    static final String APPLIED_DIRECTORY_NAME = ".bytechef";
    static final String APPLIED_FILE_NAME = "applied.json";

    private static final String PRIVATE_FILE_PERMISSIONS = "rw-------";
    private static final String SHARED_FILE_PERMISSIONS = "rw-r--r--";

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
        .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
        .serializationInclusion(JsonInclude.Include.NON_NULL)
        .build();

    private static final ObjectWriter OBJECT_WRITER = OBJECT_MAPPER.writer(prettyPrinter());

    private WorkflowFiles() {
    }

    static void writeAtomically(Path target, String content) throws IOException {
        writeAtomically(
            target, temporaryFile -> Files.writeString(temporaryFile, content, StandardCharsets.UTF_8),
            SHARED_FILE_PERMISSIONS);
    }

    static void writePrivately(Path target, String content) throws IOException {
        writeAtomically(
            target, temporaryFile -> Files.writeString(temporaryFile, content, StandardCharsets.UTF_8),
            PRIVATE_FILE_PERMISSIONS);
    }

    static void writeAtomically(Path target, ContentWriter contentWriter) throws IOException {
        writeAtomically(target, contentWriter, SHARED_FILE_PERMISSIONS);
    }

    @SuppressFBWarnings(
        value = {
            "OVERLY_PERMISSIVE_FILE_PERMISSION", "PATH_TRAVERSAL_IN"
        },
        justification = "A replaced file keeps its own permissions; a new workflow file holds no secret and is "
            + "committed, so it is readable, while a new export is private; the paths are the CLI user's own.")
    private static void writeAtomically(
        Path target, ContentWriter contentWriter, String newFilePermissions) throws IOException {

        Path absoluteTarget = target.toAbsolutePath();
        Path directory = absoluteTarget.getParent();
        Path fileName = absoluteTarget.getFileName();

        if (directory == null || fileName == null) {
            throw new IOException("Not a file path: " + target);
        }

        Path temporaryFile = Files.createTempFile(directory, "." + fileName + ".", ".tmp");

        try {
            if (temporaryFile.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix")) {

                Set<PosixFilePermission> permissions = Files.exists(absoluteTarget)
                    ? Files.getPosixFilePermissions(absoluteTarget)
                    : PosixFilePermissions.fromString(newFilePermissions);

                Files.setPosixFilePermissions(temporaryFile, permissions);
            }

            contentWriter.write(temporaryFile);

            Files.move(
                temporaryFile, absoluteTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    static Path projectFilePath(Path projectDirectory) {
        return projectDirectory.resolve(PROJECT_FILE_NAME);
    }

    static ProjectFile readProjectFile(Path projectDirectory) throws IOException {
        Path file = projectFilePath(projectDirectory);

        if (!Files.exists(file)) {
            return new ProjectFile(null, null, null, Map.of());
        }

        ProjectFile projectFile = read(file, ProjectFile.class);

        if (projectFile == null) {
            throw new IOException(file + " is empty. Write {} into it, or delete it, and run the command again.");
        }

        Map<String, WorkflowEntry> workflows = new TreeMap<>();

        if (projectFile.workflows() != null) {
            for (Map.Entry<String, WorkflowEntry> entry : projectFile.workflows()
                .entrySet()) {

                workflows.put(
                    entry.getKey(), entry.getValue() == null ? new WorkflowEntry(null, null) : entry.getValue());
            }
        }

        return new ProjectFile(
            projectFile.bytechefUrl(), projectFile.environment(), projectFile.projectId(), workflows);
    }

    static void writeProjectFile(Path projectDirectory, ProjectFile projectFile) throws IOException {
        writeAtomically(projectFilePath(projectDirectory), toJson(projectFile));
    }

    static Path appliedFilePath(Path repositoryRoot) {
        Path appliedDirectory = repositoryRoot.resolve(APPLIED_DIRECTORY_NAME);

        return appliedDirectory.resolve(APPLIED_FILE_NAME);
    }

    static AppliedFile readAppliedFile(Path appliedFile) throws IOException {
        if (!Files.exists(appliedFile)) {
            return AppliedFile.empty();
        }

        AppliedFile applied = read(appliedFile, AppliedFile.class);

        if (applied == null || applied.workflows() == null) {
            return AppliedFile.empty();
        }

        Map<String, AppliedWorkflow> workflows = new TreeMap<>();

        for (Map.Entry<String, AppliedWorkflow> entry : applied.workflows()
            .entrySet()) {

            if (entry.getValue() != null) {
                workflows.put(entry.getKey(), entry.getValue());
            }
        }

        return new AppliedFile(workflows);
    }

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The applied file lives in the CLI user's own repository.")
    static void writeAppliedFile(Path appliedFile, AppliedFile applied) throws IOException {
        Path absoluteAppliedFile = appliedFile.toAbsolutePath();
        Path directory = absoluteAppliedFile.getParent();

        if (directory != null) {
            Files.createDirectories(directory);
        }

        writeAtomically(absoluteAppliedFile, toJson(applied));
    }

    static Path findRepositoryRoot(Path directory, Path workingDirectory) {
        Path absoluteDirectory = directory.toAbsolutePath();

        Path candidate = absoluteDirectory.normalize();

        while (candidate != null) {
            if (Files.exists(candidate.resolve(".git"))) {
                return candidate;
            }

            candidate = candidate.getParent();
        }

        Path absoluteWorkingDirectory = workingDirectory.toAbsolutePath();

        return absoluteWorkingDirectory.normalize();
    }

    static JsonNode parseJson(String content) throws IOException {
        try {
            JsonNode jsonNode = OBJECT_MAPPER.readTree(content);

            if (jsonNode == null || jsonNode.isMissingNode()) {
                throw new IOException("the content is empty");
            }

            return jsonNode;
        } catch (JsonProcessingException exception) {
            throw new IOException(exception.getOriginalMessage(), exception);
        }
    }

    static JsonNode emptyObject() {
        return OBJECT_MAPPER.createObjectNode();
    }

    static String toJson(Object value) {
        try {
            return OBJECT_WRITER.writeValueAsString(value) + "\n";
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot write JSON: " + exception.getOriginalMessage(), exception);
        }
    }

    private static <T> T read(Path file, Class<T> type) throws IOException {
        String content;

        try {
            content = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IOException("Cannot read " + file + ": " + exception.getMessage(), exception);
        }

        try {
            return OBJECT_MAPPER.readValue(content, type);
        } catch (JsonProcessingException exception) {
            throw new IOException(
                "Cannot read " + file + ": " + exception.getOriginalMessage() + ". Fix the JSON and run the command "
                    + "again.",
                exception);
        }
    }

    private static DefaultPrettyPrinter prettyPrinter() {
        Separators separators = Separators.createDefaultInstance()
            .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
            .withObjectEmptySeparator("")
            .withArrayEmptySeparator("");
        DefaultIndenter indenter = new DefaultIndenter("  ", "\n");

        return new DefaultPrettyPrinter(separators)
            .withObjectIndenter(indenter)
            .withArrayIndenter(indenter);
    }

    record ProjectFile(String bytechefUrl, String environment, Long projectId, Map<String, WorkflowEntry> workflows) {

        ProjectFile {
            workflows = workflows == null ? Map.of() : new TreeMap<>(workflows);
        }

        @Override
        public Map<String, WorkflowEntry> workflows() {
            return Collections.unmodifiableMap(workflows);
        }

        ProjectFile withTarget(String bytechefUrl, String environment, long projectId) {
            return new ProjectFile(bytechefUrl, environment, projectId, workflows);
        }

        ProjectFile withWorkflow(String fileName, WorkflowEntry workflowEntry) {
            Map<String, WorkflowEntry> updatedWorkflows = new TreeMap<>(workflows);

            updatedWorkflows.put(fileName, workflowEntry);

            return new ProjectFile(bytechefUrl, environment, projectId, updatedWorkflows);
        }

        WorkflowEntry workflow(String fileName) {
            WorkflowEntry workflowEntry = workflows.get(fileName);

            return workflowEntry == null ? new WorkflowEntry(null, null) : workflowEntry;
        }

        String fileNameOf(String workflowUuid) {
            for (Map.Entry<String, WorkflowEntry> entry : workflows.entrySet()) {
                if (workflowUuid.equals(entry.getValue()
                    .workflowUuid())) {

                    return entry.getKey();
                }
            }

            return null;
        }
    }

    record WorkflowEntry(String workflowUuid, String kind) {

        WorkflowEntry withWorkflowUuid(String workflowUuid) {
            return new WorkflowEntry(workflowUuid, kind);
        }
    }

    record AppliedFile(Map<String, AppliedWorkflow> workflows) {

        AppliedFile {
            workflows = workflows == null ? Map.of() : new TreeMap<>(workflows);
        }

        static AppliedFile empty() {
            return new AppliedFile(Map.of());
        }

        @Override
        public Map<String, AppliedWorkflow> workflows() {
            return Collections.unmodifiableMap(workflows);
        }

        Integer version(String workflowUuid) {
            AppliedWorkflow appliedWorkflow = workflows.get(workflowUuid);

            return appliedWorkflow == null ? null : appliedWorkflow.version();
        }

        AppliedWorkflow recorded(String workflowUuid) {
            AppliedWorkflow appliedWorkflow = workflows.get(workflowUuid);

            return appliedWorkflow == null || appliedWorkflow.workflowId() == null ? null : appliedWorkflow;
        }

        AppliedFile withVersion(String workflowUuid, String workflowId, int version) {
            Map<String, AppliedWorkflow> updatedWorkflows = new TreeMap<>(workflows);

            updatedWorkflows.put(workflowUuid, new AppliedWorkflow(version, workflowId));

            return new AppliedFile(updatedWorkflows);
        }

        AppliedFile without(String workflowUuid) {
            Map<String, AppliedWorkflow> updatedWorkflows = new TreeMap<>(workflows);

            updatedWorkflows.remove(workflowUuid);

            return new AppliedFile(updatedWorkflows);
        }
    }

    record AppliedWorkflow(int version, String workflowId) {
    }

    @FunctionalInterface
    interface ContentWriter {

        void write(Path temporaryFile) throws IOException;
    }
}
