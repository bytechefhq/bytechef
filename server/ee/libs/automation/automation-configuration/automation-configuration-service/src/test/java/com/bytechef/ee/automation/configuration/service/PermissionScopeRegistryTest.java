/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.security.constant.PermissionScopeType;
import com.bytechef.ee.automation.configuration.security.PermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.PermissionScopeProvider.ScopeDefinition;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.A2aPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.AgentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.AiHubPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ApiKeyPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.AssetFilePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataSyncPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataTablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DeploymentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.KnowledgeBasePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.McpPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.VariablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkflowPermissionScopeProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PermissionScopeRegistryTest {

    private static final Set<String> EXPECTED_VIEWER_SCOPES = Set.of("ALPHA_VIEW", "BETA_VIEW");

    private static final Set<String> EDITOR_DELTA_SCOPES = Set.of("ALPHA_EDIT", "BETA_DELETE");

    private static final Set<String> ADMIN_DELTA_SCOPES = Set.of("ALPHA_MANAGE");

    // Synthetic providers exercise the registry's cross-provider aggregation and role tiering without coupling the test
    // to the production scope catalog (the real security.scope.* providers are contributed and verified separately).
    // Scopes are spread across all three tiers so the VIEWER ⊆ EDITOR ⊆ ADMIN invariant is actually exercised.
    private final PermissionScopeRegistry permissionScopeRegistry = new PermissionScopeRegistry(
        List.<PermissionScopeProvider>of(
            () -> Set.of(
                new ScopeDefinition(TestPermissionScope.ALPHA_VIEW, WorkspaceRole.VIEWER),
                new ScopeDefinition(TestPermissionScope.ALPHA_EDIT, WorkspaceRole.EDITOR),
                new ScopeDefinition(TestPermissionScope.ALPHA_MANAGE, WorkspaceRole.ADMIN)),
            () -> Set.of(
                new ScopeDefinition(TestPermissionScope.BETA_VIEW, WorkspaceRole.VIEWER),
                new ScopeDefinition(TestPermissionScope.BETA_DELETE, WorkspaceRole.EDITOR))));

    @Test
    void testBuiltInRoleTiers() {
        Set<String> expectedViewer = EXPECTED_VIEWER_SCOPES;
        Set<String> expectedEditor = union(expectedViewer, EDITOR_DELTA_SCOPES);
        Set<String> expectedAdmin = union(expectedEditor, ADMIN_DELTA_SCOPES);

        assertThat(permissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER))
            .containsExactlyInAnyOrderElementsOf(expectedViewer);
        assertThat(permissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR))
            .containsExactlyInAnyOrderElementsOf(expectedEditor);
        assertThat(permissionScopeRegistry.getScopeNames(WorkspaceRole.ADMIN))
            .containsExactlyInAnyOrderElementsOf(expectedAdmin);
    }

    @Test
    void testAllScopeNames() {
        Set<String> expectedAll = union(union(EXPECTED_VIEWER_SCOPES, EDITOR_DELTA_SCOPES), ADMIN_DELTA_SCOPES);

        assertThat(permissionScopeRegistry.getAllScopeNames()).containsExactlyInAnyOrderElementsOf(expectedAll);
        assertThat(expectedAll).hasSize(5);
    }

    @Test
    void testViewerSubsetEditorSubsetAdmin() {
        Set<String> viewer = permissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER);
        Set<String> editor = permissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR);
        Set<String> admin = permissionScopeRegistry.getScopeNames(WorkspaceRole.ADMIN);

        assertThat(editor).containsAll(viewer);
        assertThat(admin).containsAll(editor);
    }

    @Test
    void testConflictingMinimumRoleFailsFast() {
        PermissionScopeProvider first =
            () -> Set.of(new ScopeDefinition(TestPermissionScope.X_SCOPE, WorkspaceRole.VIEWER));
        PermissionScopeProvider second =
            () -> Set.of(new ScopeDefinition(TestPermissionScope.X_SCOPE, WorkspaceRole.ADMIN));
        List<PermissionScopeProvider> permissionScopeProviders = List.of(first, second);

        assertThatThrownBy(() -> new PermissionScopeRegistry(permissionScopeProviders))
            .isInstanceOf(IllegalStateException.class);
    }

    private static Set<String> union(Set<String> first, Set<String> second) {
        return Stream.concat(first.stream(), second.stream())
            .collect(Collectors.toUnmodifiableSet());
    }

    // Synthetic scope enum kept local to the test so aggregation/tiering is exercised without coupling to the
    // production scope catalog (the real security.scope.* enums are contributed and verified separately).
    private enum TestPermissionScope implements PermissionScopeType {

        ALPHA_VIEW,
        ALPHA_EDIT,
        ALPHA_MANAGE,
        BETA_VIEW,
        BETA_DELETE,
        X_SCOPE
    }

    @Nested
    class ShippedCatalog {

        private static final Pattern HAS_PERMISSION_PATTERN = Pattern.compile(
            "hasPermission\\([^)]*,\\s*'[A-Za-z0-9]+'\\s*,\\s*'([A-Z][A-Z0-9_]{2,})'\\s*\\)");

        private static final Pattern HAS_PERMISSION_CONDITIONAL_PATTERN = Pattern.compile(
            "hasPermission\\([^,]*,\\s*'[A-Za-z0-9]+'\\s*,[^?;\\n]*\\?\\s*'([A-Z][A-Z0-9_]{2,})'\\s*:\\s*" +
                "'([A-Z][A-Z0-9_]{2,})'\\s*\\)");

        private static final Pattern PROGRAMMATIC_SCOPE_CHECK_PATTERN = Pattern.compile(
            "\\.(?:hasWorkspaceScope|hasWorkspaceScopeForProject|hasResourceScope)\\(([^)]*)\\)");

        private static final Pattern SCOPE_NAME_LITERAL_PATTERN = Pattern.compile("\"([A-Z][A-Z0-9_]{2,})\"");

        private static final Set<String> SKIPPED_DIRECTORY_NAMES = Set.of(".git", ".gradle", "build", "node_modules");

        private static final Pattern STRING_CONCATENATION_PATTERN = Pattern.compile("\"\\s*\\+\\s*\"");

        private static Set<String> gatedScopeNames;

        private final PermissionScopeRegistry shippedPermissionScopeRegistry = new PermissionScopeRegistry(
            List.<PermissionScopeProvider>of(
                new A2aPermissionScopeProvider(), new AgentPermissionScopeProvider(),
                new AiHubPermissionScopeProvider(), new ApiKeyPermissionScopeProvider(),
                new AssetFilePermissionScopeProvider(), new DataSyncPermissionScopeProvider(),
                new DataTablePermissionScopeProvider(), new DeploymentPermissionScopeProvider(),
                new KnowledgeBasePermissionScopeProvider(), new McpPermissionScopeProvider(),
                new ProjectPermissionScopeProvider(), new VariablePermissionScopeProvider(),
                new WorkflowPermissionScopeProvider()));

        @Test
        void testEveryScopeNamedByAGateIsRegistered() {
            Set<String> registeredScopeNames = shippedPermissionScopeRegistry.getAllScopeNames();
            Set<String> gatedScopeNames = readScopeNamesNamedByGates();

            assertThat(gatedScopeNames)
                .as("no @PreAuthorize gate may name a scope that no PermissionScopeProvider declares")
                .isNotEmpty();
            assertThat(registeredScopeNames).containsAll(gatedScopeNames);
        }

        @Test
        void testEveryRegisteredScopeIsNamedByAGate() {
            Set<String> registeredScopeNames = shippedPermissionScopeRegistry.getAllScopeNames();
            Set<String> gatedScopeNames = readScopeNamesNamedByGates();

            assertThat(gatedScopeNames)
                .as("no PermissionScopeProvider may declare a scope that no @PreAuthorize gate or permission check enforces")
                .containsAll(registeredScopeNames);
        }

        @Test
        void testAssetFileScopesAreGrantedFromViewerAndEditor() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).contains("ASSET_FILE_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains(
                "ASSET_FILE_VIEW", "ASSET_FILE_CREATE", "ASSET_FILE_EDIT");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "ASSET_FILE_CREATE", "ASSET_FILE_EDIT");
        }

        @Test
        void testDataTableScopesAreGrantedFromViewerAndEditor() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).contains("DATA_TABLE_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains(
                "DATA_TABLE_VIEW", "DATA_TABLE_CREATE", "DATA_TABLE_EDIT");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "DATA_TABLE_CREATE", "DATA_TABLE_EDIT");
        }

        @Test
        void testKnowledgeBaseScopesAreGrantedFromViewerAndEditor() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).contains(
                "KNOWLEDGE_BASE_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains(
                "KNOWLEDGE_BASE_VIEW", "KNOWLEDGE_BASE_CREATE", "KNOWLEDGE_BASE_EDIT");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "KNOWLEDGE_BASE_CREATE", "KNOWLEDGE_BASE_EDIT");
        }

        @Test
        void testMcpScopesAreGrantedFromViewerAndEditor() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).contains("MCP_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains(
                "MCP_VIEW", "MCP_CREATE", "MCP_EDIT");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "MCP_CREATE", "MCP_EDIT");
        }

        @Test
        void testVariablesAreViewedFromViewerAndManagedByAdminOnly() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).contains("VARIABLE_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "VARIABLE_MANAGE");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains("VARIABLE_VIEW");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).doesNotContain(
                "VARIABLE_MANAGE");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.ADMIN)).contains(
                "VARIABLE_VIEW", "VARIABLE_MANAGE");
        }

        @Test
        void testApiKeyScopesAreGrantedFromEditorOnly() {
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR)).contains(
                "API_KEY_VIEW", "API_KEY_CREATE", "API_KEY_DELETE");
            assertThat(shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER)).doesNotContain(
                "API_KEY_VIEW", "API_KEY_CREATE", "API_KEY_DELETE");
        }

        @Test
        void testViewerSubsetEditorSubsetAdmin() {
            Set<String> viewerScopeNames = shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER);
            Set<String> editorScopeNames = shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR);
            Set<String> adminScopeNames = shippedPermissionScopeRegistry.getScopeNames(WorkspaceRole.ADMIN);

            assertThat(editorScopeNames).containsAll(viewerScopeNames);
            assertThat(adminScopeNames).containsAll(editorScopeNames);
        }

        private static void addScopeNamesNamedByGates(String rawSource, Set<String> scopeNames) {
            Matcher stringConcatenationMatcher = STRING_CONCATENATION_PATTERN.matcher(rawSource);

            String source = stringConcatenationMatcher.replaceAll("");

            Matcher hasPermissionMatcher = HAS_PERMISSION_PATTERN.matcher(source);

            while (hasPermissionMatcher.find()) {
                scopeNames.add(hasPermissionMatcher.group(1));
            }

            Matcher hasPermissionConditionalMatcher = HAS_PERMISSION_CONDITIONAL_PATTERN.matcher(source);

            while (hasPermissionConditionalMatcher.find()) {
                scopeNames.add(hasPermissionConditionalMatcher.group(1));
                scopeNames.add(hasPermissionConditionalMatcher.group(2));
            }

            Matcher programmaticScopeCheckMatcher = PROGRAMMATIC_SCOPE_CHECK_PATTERN.matcher(source);

            while (programmaticScopeCheckMatcher.find()) {
                Matcher scopeNameLiteralMatcher = SCOPE_NAME_LITERAL_PATTERN.matcher(
                    programmaticScopeCheckMatcher.group(1));

                while (scopeNameLiteralMatcher.find()) {
                    scopeNames.add(scopeNameLiteralMatcher.group(1));
                }
            }
        }

        private static synchronized Set<String> readScopeNamesNamedByGates() {
            if (gatedScopeNames != null) {
                return gatedScopeNames;
            }

            Path serverPath = findRepositoryRootPath().resolve("server");
            Set<String> scopeNames = new TreeSet<>();

            try {
                Files.walkFileTree(serverPath, new SimpleFileVisitor<>() {

                    @Override
                    public FileVisitResult preVisitDirectory(
                        Path directoryPath, BasicFileAttributes basicFileAttributes) {

                        if (isSkippedDirectory(directoryPath)) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }

                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path filePath, BasicFileAttributes basicFileAttributes)
                        throws IOException {

                        String pathString = filePath.toString();

                        if (pathString.endsWith(".java") && pathString.contains("/src/main/")) {
                            addScopeNamesNamedByGates(Files.readString(filePath), scopeNames);
                        }

                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path filePath, IOException ioException) throws IOException {
                        if (ioException instanceof NoSuchFileException) {
                            return FileVisitResult.CONTINUE;
                        }

                        throw ioException;
                    }
                });
            } catch (IOException ioException) {
                throw new UncheckedIOException(ioException);
            }

            gatedScopeNames = scopeNames;

            return gatedScopeNames;
        }

        private static boolean isSkippedDirectory(Path directoryPath) {
            Path directoryNamePath = directoryPath.getFileName();

            if (directoryNamePath == null) {
                return false;
            }

            String directoryName = directoryNamePath.toString();

            if (SKIPPED_DIRECTORY_NAMES.contains(directoryName)) {
                return true;
            }

            Path parentPath = directoryPath.getParent();

            if (parentPath == null) {
                return false;
            }

            Path parentNamePath = parentPath.getFileName();

            return parentNamePath != null && Objects.equals(parentNamePath.toString(), "src") &&
                !Objects.equals(directoryName, "main");
        }

        private static Path findRepositoryRootPath() {
            Path path = Path.of("")
                .toAbsolutePath();

            while (path != null && !Files.exists(path.resolve("settings.gradle.kts"))) {
                path = path.getParent();
            }

            assertThat(path)
                .as("repository root containing settings.gradle.kts must be locatable from the test working directory")
                .isNotNull();

            return path;
        }
    }
}
