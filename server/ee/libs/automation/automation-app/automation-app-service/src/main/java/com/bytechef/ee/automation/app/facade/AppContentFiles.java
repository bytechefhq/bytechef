/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppColumnTypes;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppContentFiles {

    static final String CONTENT_DIRECTORY = "apps/";

    private static final String APP_FILE = "app.json";
    private static final int EXPORT_VERSION = 1;
    private static final int MAX_APPS = 500;
    private static final int MAX_APP_FILE_BYTES = 262144;
    private static final int MAX_DIRECTORY_NAME_LENGTH = 100;
    private static final String SOURCE_FILE = "App.tsx";
    private static final Pattern UNSAFE_DIRECTORY_CHARACTERS = Pattern.compile("[^\\p{L}\\p{M}\\p{N} ._()-]");
    private static final Pattern UNSAFE_PATH_CHARACTERS = Pattern.compile("[\\\\:\\p{Cc}]");

    private AppContentFiles() {
    }

    static List<AppContent> read(Map<String, byte[]> files, UUID projectUuid) {
        Map<String, Map<String, byte[]>> filesByDirectory = new TreeMap<>();

        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = entry.getKey();

            if (path.startsWith(CONTENT_DIRECTORY)) {
                addFile(filesByDirectory, path.substring(CONTENT_DIRECTORY.length()), entry.getValue());
            }
        }

        if (filesByDirectory.size() > MAX_APPS) {
            throw new ConfigurationException(
                "'%s' can hold at most %d apps, not %d".formatted(
                    CONTENT_DIRECTORY, MAX_APPS, filesByDirectory.size()),
                AppErrorType.APP_FILE_INVALID);
        }

        List<AppContent> appContents = new ArrayList<>();
        Set<String> uuids = new HashSet<>();

        for (Map.Entry<String, Map<String, byte[]>> entry : filesByDirectory.entrySet()) {
            AppContent appContent = read(entry.getKey(), entry.getValue(), projectUuid);

            if (!uuids.add(appContent.uuid())) {
                throw newInvalidException(entry.getKey(), "its uuid is the uuid of another app");
            }

            appContents.add(appContent);
        }

        return appContents;
    }

    static Map<String, byte[]> write(List<AppContent> appContents, UUID projectUuid) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        Set<String> usedDirectoryNames = new HashSet<>();

        for (AppContent appContent : appContents) {
            String directory = CONTENT_DIRECTORY + getDirectoryName(appContent, usedDirectoryNames) + "/";

            String json = JsonUtils.writeWithDefaultPrettyPrinter(toAppFile(appContent, projectUuid));

            files.put(directory + APP_FILE, json.getBytes(StandardCharsets.UTF_8));

            ByteChefAppSourceContent source = appContent.source();

            if (source != null) {
                files.put(directory + SOURCE_FILE, source.getBytes());
            }
        }

        return files;
    }

    private static void addFile(
        Map<String, Map<String, byte[]>> filesByDirectory, String relativePath, byte[] content) {

        if (relativePath.isEmpty()) {
            return;
        }

        String filePath = StringUtils.removeEnd(relativePath, "/");

        if (UNSAFE_PATH_CHARACTERS.matcher(filePath)
            .find()) {

            throw newUnsafePathException();
        }

        String[] segments = filePath.split("/", -1);

        for (String segment : segments) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) {
                throw newUnsafePathException();
            }
        }

        boolean directory = relativePath.endsWith("/");

        if (directory || segments.length != 2) {
            return;
        }

        String fileName = segments[1];

        if (fileName.equals(APP_FILE) || fileName.equals(SOURCE_FILE)) {
            Map<String, byte[]> directoryFiles = filesByDirectory.computeIfAbsent(
                segments[0], directoryName -> new HashMap<>());

            directoryFiles.put(fileName, content);
        }
    }

    private static String getDirectoryName(AppContent appContent, Set<String> usedDirectoryNames) {
        String directoryName = UNSAFE_DIRECTORY_CHARACTERS.matcher(appContent.name())
            .replaceAll("_");

        directoryName = StringUtils.strip(StringUtils.left(directoryName, MAX_DIRECTORY_NAME_LENGTH), " .");

        if (directoryName.isEmpty()) {
            directoryName = appContent.uuid();
        }

        String availableDirectoryName = directoryName;

        for (int number = 2; !usedDirectoryNames.add(availableDirectoryName.toLowerCase(Locale.ROOT)); number++) {
            availableDirectoryName = "%s (%d)".formatted(directoryName, number);
        }

        return availableDirectoryName;
    }

    private static AppKind getKind(String directoryName, @Nullable String kind) {
        for (AppKind appKind : AppKind.values()) {
            String appKindName = appKind.name();

            if (appKindName.equals(kind)) {
                return appKind;
            }
        }

        throw newInvalidException(directoryName, "its kind is unknown");
    }

    private static String getUuid(String directoryName, @Nullable String value) {
        try {
            UUID uuid = UUID.fromString(String.valueOf(value));

            String normalizedUuid = uuid.toString();

            if (normalizedUuid.equals(value)) {
                return normalizedUuid;
            }
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newInvalidException(directoryName, "its uuid is not valid");
        }

        throw newInvalidException(directoryName, "its uuid is not valid");
    }

    private static ConfigurationException newInvalidException(String directoryName, String reason) {
        return new ConfigurationException(
            "The app in '%s%s' cannot be read: %s".formatted(CONTENT_DIRECTORY, directoryName, reason),
            AppErrorType.APP_FILE_INVALID);
    }

    private static ConfigurationException newUnsafePathException() {
        return new ConfigurationException(
            "A file in '%s' has a path that is not allowed".formatted(CONTENT_DIRECTORY),
            AppErrorType.APP_FILE_INVALID);
    }

    private static AppContent read(String directoryName, Map<String, byte[]> files, UUID projectUuid) {
        byte[] appFileContent = files.get(APP_FILE);

        if (appFileContent == null) {
            throw newInvalidException(directoryName, "it has no %s".formatted(APP_FILE));
        }

        AppFile appFile = readAppFile(directoryName, appFileContent);

        AppKind kind = getKind(directoryName, appFile.kind());
        String uuid = getUuid(directoryName, appFile.uuid());
        String name = StringUtils.trimToNull(appFile.name());

        if (name == null) {
            throw newInvalidException(directoryName, "it has no name");
        }

        NeedsFile needsFile = appFile.needs();

        if (needsFile == null) {
            needsFile = new NeedsFile(null, null, null, null, null);
        }

        Map<String, WorkflowFile> workflowFiles = toNeeds(
            directoryName, needsFile.workflows(), (reader, workflowFile) -> workflowFile);

        Map<String, String> workflowLabels = new HashMap<>();

        for (WorkflowFile workflowFile : workflowFiles.values()) {
            String workflowLabel = workflowFile.workflowLabel();

            if (workflowLabel != null && isOwnWorkflow(workflowFile.projectUuid(), projectUuid)) {
                workflowLabels.put(workflowFile.workflowUuid(), workflowLabel);
            }
        }

        Map<String, AgentNeed> agentNeeds = toNeeds(
            directoryName, needsFile.agents(), (reader, agentFile) -> toAgentNeed(reader, agentFile, projectUuid));

        for (AgentNeed agentNeed : agentNeeds.values()) {
            String label = agentNeed.label();

            if (label != null && isOwnWorkflow(agentNeed.projectUuid(), projectUuid)) {
                workflowLabels.putIfAbsent(agentNeed.workflowUuid(), label);
            }
        }

        AppNeeds needs = new AppNeeds(
            toNeeds(
                directoryName, needsFile.workflows(),
                (reader, workflowFile) -> toWorkflowNeed(reader, workflowFile, projectUuid)),
            toNeeds(directoryName, needsFile.tables(), AppContentFiles::toTableNeed),
            toNeeds(directoryName, needsFile.connections(), AppContentFiles::toConnectionNeed),
            toNeeds(directoryName, needsFile.apiCollections(), AppContentFiles::toApiCollectionNeed), agentNeeds);

        return new AppContent(
            uuid, name, appFile.description(), kind, needs, workflowLabels,
            readSource(directoryName, kind, files.get(SOURCE_FILE)));
    }

    private static AppFile readAppFile(String directoryName, byte[] content) {
        if (content.length > MAX_APP_FILE_BYTES) {
            throw newInvalidException(
                directoryName, "its %s has more than %d bytes".formatted(APP_FILE, MAX_APP_FILE_BYTES));
        }

        String json = new String(content, StandardCharsets.UTF_8);

        try {
            Map<String, ?> values = JsonUtils.readMap(json);

            if (values == null) {
                throw newInvalidException(directoryName, "its %s is not valid".formatted(APP_FILE));
            }

            if (!Objects.equals(values.get("exportVersion"), EXPORT_VERSION)) {
                throw newInvalidException(
                    directoryName, "its exportVersion is not supported, only %d is".formatted(EXPORT_VERSION));
            }

            checkColumnTypes(directoryName, values);

            return JsonUtils.read(json, AppFile.class);
        } catch (ConfigurationException configurationException) {
            throw configurationException;
        } catch (RuntimeException runtimeException) {
            throw newInvalidException(directoryName, "its %s is not valid".formatted(APP_FILE));
        }
    }

    private static void checkColumnTypes(String directoryName, Map<String, ?> values) {
        if (values.get("needs") instanceof Map<?, ?> needs && needs.get("tables") instanceof Map<?, ?> tables) {
            for (Map.Entry<?, ?> entry : tables.entrySet()) {
                if (entry.getValue() instanceof Map<?, ?> table) {
                    NeedReader reader = new NeedReader(directoryName, String.valueOf(entry.getKey()));

                    reader.checkColumnTypes("columns", table.get("columns"));

                    checkLinkedColumnTypes(reader, table.get("links"));
                }
            }
        }
    }

    private static void checkLinkedColumnTypes(NeedReader reader, @Nullable Object links) {
        if (links instanceof Map<?, ?> linkValues) {
            for (Map.Entry<?, ?> entry : linkValues.entrySet()) {
                if (entry.getValue() instanceof Map<?, ?> link) {
                    reader.checkColumnTypes("links." + entry.getKey() + ".columns", link.get("columns"));
                }
            }
        }
    }

    private static boolean isColumnType(Object value) {
        for (ColumnType columnType : AppColumnTypes.TYPES) {
            String columnTypeName = columnType.name();

            if (columnTypeName.equals(value)) {
                return true;
            }
        }

        return false;
    }

    private static @Nullable ByteChefAppSourceContent readSource(
        String directoryName, AppKind kind, byte @Nullable [] content) {

        if (content == null) {
            return null;
        }

        if (kind != AppKind.BYTECHEF) {
            throw newInvalidException(directoryName, "an app that ByteChef does not run cannot have a source");
        }

        ByteChefAppSourceContent.checkSize(content.length);

        ByteChefAppSourceContent source = ByteChefAppSourceContent.read(new ByteArrayInputStream(content));

        source.checkValid();

        return source;
    }

    private static boolean isOwnWorkflow(@Nullable UUID workflowProjectUuid, UUID projectUuid) {
        return workflowProjectUuid == null || workflowProjectUuid.equals(projectUuid);
    }

    private static Map<String, AgentFile> toAgentFiles(
        Map<String, AgentNeed> agentNeeds, Map<String, String> workflowLabels, UUID projectUuid) {

        Map<String, AgentFile> agentFiles = new TreeMap<>();

        for (Map.Entry<String, AgentNeed> entry : agentNeeds.entrySet()) {
            AgentNeed need = entry.getValue();

            boolean own = projectUuid.equals(need.projectUuid());
            String draftLabel = own ? workflowLabels.get(need.workflowUuid()) : null;

            agentFiles.put(
                entry.getKey(),
                new AgentFile(
                    own ? null : need.projectUuid(), need.workflowUuid(),
                    draftLabel == null ? need.label() : draftLabel));
        }

        return agentFiles;
    }

    private static AgentNeed toAgentNeed(NeedReader reader, AgentFile agentFile, UUID projectUuid) {
        UUID agentProjectUuid = agentFile.projectUuid();

        return new AgentNeed(
            agentProjectUuid == null ? projectUuid : agentProjectUuid, reader.require(agentFile.workflowUuid()),
            agentFile.workflowLabel());
    }

    private static ApiCollectionNeed toApiCollectionNeed(NeedReader reader, ApiCollectionNeed need) {
        return new ApiCollectionNeed(reader.require(need.name()), reader.toList(need.endpoints()));
    }

    private static AppFile toAppFile(AppContent appContent, UUID projectUuid) {
        AppNeeds needs = appContent.needs();
        Map<String, String> workflowLabels = appContent.workflowLabels();

        Map<String, WorkflowFile> workflowFiles = new TreeMap<>();

        for (Map.Entry<String, WorkflowNeed> entry : needs.workflows()
            .entrySet()) {

            WorkflowNeed need = entry.getValue();

            boolean own = projectUuid.equals(need.projectUuid());

            workflowFiles.put(
                entry.getKey(),
                new WorkflowFile(
                    own ? null : need.projectUuid(), need.workflowUuid(),
                    own ? workflowLabels.get(need.workflowUuid()) : null, need.inputSchema(), need.outputSchema()));
        }

        Map<String, TableNeed> tables = new TreeMap<>();

        for (Map.Entry<String, TableNeed> entry : needs.tables()
            .entrySet()) {

            TableNeed need = entry.getValue();

            tables.put(
                entry.getKey(),
                new TableNeed(
                    need.tableName(), new TreeMap<>(need.columns()), new TreeSet<>(need.operations()),
                    need.ownerColumn(), need.writableColumns(), new TreeMap<>(need.serverSetValues()),
                    toLinkFiles(need.links())));
        }

        AppKind kind = appContent.kind();

        return new AppFile(
            EXPORT_VERSION, appContent.uuid(), appContent.name(), appContent.description(), kind.name(),
            new NeedsFile(
                workflowFiles, tables, new TreeMap<>(needs.connections()), new TreeMap<>(needs.apiCollections()),
                toAgentFiles(needs.agents(), workflowLabels, projectUuid)));
    }

    private static Map<String, LinkNeed> toLinkFiles(Map<String, LinkNeed> links) {
        Map<String, LinkNeed> linkFiles = new TreeMap<>();

        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            LinkNeed link = entry.getValue();

            linkFiles.put(
                entry.getKey(),
                new LinkNeed(link.tableName(), new TreeMap<>(link.columns()), link.labelColumn()));
        }

        return linkFiles;
    }

    private static Map<String, LinkNeed> toLinkNeeds(NeedReader reader, Map<String, LinkNeed> linkFiles) {
        Map<String, LinkNeed> links = new LinkedHashMap<>();
        Map<String, LinkNeed> readLinks = reader.toMap("links", linkFiles);

        for (Map.Entry<String, LinkNeed> entry : readLinks.entrySet()) {
            String path = "links." + entry.getKey();
            LinkNeed link = entry.getValue();

            links.put(
                entry.getKey(),
                new LinkNeed(
                    reader.require(link.tableName(), path + ".tableName"),
                    reader.toMap(path + ".columns", link.columns()), link.labelColumn()));
        }

        return links;
    }

    private static ConnectionNeed toConnectionNeed(NeedReader reader, ConnectionNeed need) {
        return new ConnectionNeed(
            reader.require(need.componentName()), need.connectionVersion(), reader.toList(need.actionNames()),
            reader.toList(need.toolNames()), need.proxyEnabled(), reader.toList(need.proxyAllowedMethods()));
    }

    private static <T, R> Map<String, R> toNeeds(
        String directoryName, @Nullable Map<String, T> values, BiFunction<NeedReader, T, R> toNeed) {

        if (values == null) {
            return Map.of();
        }

        Map<String, R> needs = new TreeMap<>();

        for (Map.Entry<String, T> entry : values.entrySet()) {
            NeedReader reader = new NeedReader(directoryName, entry.getKey());

            needs.put(entry.getKey(), toNeed.apply(reader, reader.require(entry.getValue())));
        }

        return needs;
    }

    private static TableNeed toTableNeed(NeedReader reader, TableNeed need) {
        Map<String, ColumnType> columns = reader.toMap("columns", need.columns());
        Map<String, AppServerSetValue> serverSetValues = reader.toMap("serverSetValues", need.serverSetValues());

        for (AppServerSetValue serverSetValue : serverSetValues.values()) {
            reader.require(serverSetValue.type());
        }

        List<AppDataTableOperation> operations = reader.toList(need.operations());

        return new TableNeed(
            reader.require(need.tableName()), columns, new TreeSet<>(operations), need.ownerColumn(),
            reader.toList(need.writableColumns()), serverSetValues, toLinkNeeds(reader, need.links()));
    }

    private static WorkflowNeed toWorkflowNeed(NeedReader reader, WorkflowFile workflowFile, UUID projectUuid) {
        UUID workflowProjectUuid = workflowFile.projectUuid();

        return new WorkflowNeed(
            workflowProjectUuid == null ? projectUuid : workflowProjectUuid,
            reader.require(workflowFile.workflowUuid()), workflowFile.inputSchema(), workflowFile.outputSchema());
    }

    private record AgentFile(
        @Nullable UUID projectUuid, @Nullable String workflowUuid, @Nullable String workflowLabel) {
    }

    private record AppFile(
        @Nullable Integer exportVersion, @Nullable String uuid, @Nullable String name, @Nullable String description,
        @Nullable String kind, @Nullable NeedsFile needs) {
    }

    private record NeedReader(String directoryName, String key) {

        <T> T require(@Nullable T value) {
            if (value == null) {
                throw newInvalidException(directoryName, "its need '%s' is not complete".formatted(key));
            }

            return value;
        }

        <T> List<T> toList(@Nullable Collection<T> values) {
            if (values == null) {
                return List.of();
            }

            for (T value : values) {
                require(value);
            }

            return List.copyOf(values);
        }

        <T> T require(@Nullable T value, String path) {
            if (value == null) {
                throw newInvalidException(
                    directoryName, "its need '%s' is not complete: '%s' has no value".formatted(key, path));
            }

            return value;
        }

        <T> Map<String, T> toMap(String path, @Nullable Map<String, T> values) {
            if (values == null) {
                return Map.of();
            }

            for (Map.Entry<String, T> entry : values.entrySet()) {
                require(entry.getValue(), path + "." + entry.getKey());
            }

            return Map.copyOf(values);
        }

        void checkColumnTypes(String path, @Nullable Object columns) {
            if (columns instanceof Map<?, ?> columnTypes) {
                for (Map.Entry<?, ?> entry : columnTypes.entrySet()) {
                    Object columnType = entry.getValue();

                    if (columnType != null && !isColumnType(columnType)) {
                        throw newInvalidException(
                            directoryName,
                            "its need '%s' has the unknown type '%s' in '%s.%s'".formatted(
                                key, columnType, path, entry.getKey()));
                    }
                }
            }
        }
    }

    private record NeedsFile(
        @Nullable Map<String, WorkflowFile> workflows, @Nullable Map<String, TableNeed> tables,
        @Nullable Map<String, ConnectionNeed> connections, @Nullable Map<String, ApiCollectionNeed> apiCollections,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) @Nullable Map<String, AgentFile> agents) {
    }

    private record WorkflowFile(
        @Nullable UUID projectUuid, @Nullable String workflowUuid, @Nullable String workflowLabel,
        @Nullable Map<String, ?> inputSchema, @Nullable Map<String, ?> outputSchema) {
    }
}
