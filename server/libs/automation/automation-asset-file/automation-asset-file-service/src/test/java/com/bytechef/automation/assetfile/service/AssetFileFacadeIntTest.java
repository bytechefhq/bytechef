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

package com.bytechef.automation.assetfile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.config.AssetFileIntTestConfiguration;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.repository.AssetFileRepository;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AssetFileIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AssetFileFacadeIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private AssetFileRepository assetFileRepository;

    @Autowired
    private WorkspaceFacade workspaceFacade;

    private Long workspaceId;

    @BeforeEach
    public void beforeEach() {
        assetFileRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");

        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.update(
            "INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version) "
                + "VALUES (?, ?, ?, ?, ?, ?)",
            "test-workspace", now, "tester", now, "tester", 0);

        workspaceId = Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT id FROM workspace WHERE name = ?", Long.class, "test-workspace"));

        reset(workspaceFacade);

        when(workspaceFacade.getUserWorkspaces(anyLong()))
            .thenReturn(List.of(new Workspace(workspaceId, "test-workspace")));
    }

    @AfterEach
    public void afterEach() {
        assetFileRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");
    }

    @Test
    void testUploadDownloadRoundTrip() throws Exception {
        byte[] contentBytes = "# Heading\nHello".getBytes(StandardCharsets.UTF_8);

        AssetFile created = assetFileFacade.createFromUpload(
            workspaceId, 0, "doc.md", "text/markdown", new ByteArrayInputStream(contentBytes));

        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("doc.md");
        assertThat(created.getSizeBytes()).isEqualTo(contentBytes.length);

        List<AssetFile> listed = assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null);

        assertThat(listed).hasSize(1);
        assertThat(listed.get(0)
            .getId()).isEqualTo(created.getId());

        try (InputStream downloaded = assetFileFacade.downloadContent(created.getId())) {
            byte[] downloadedBytes = downloaded.readAllBytes();

            assertThat(downloadedBytes).isEqualTo(contentBytes);
        }
    }

    @Test
    void testQuotaEnforcedAtWorkspaceLevel() {
        byte[] first = new byte[900];

        assetFileFacade.createFromUpload(
            workspaceId, 0, "a.bin", "application/octet-stream", new ByteArrayInputStream(first));

        byte[] second = new byte[1000];

        assertThatThrownBy(() -> assetFileFacade.createFromUpload(
            workspaceId, 0, "b.bin", "application/octet-stream", new ByteArrayInputStream(second)))
                .isInstanceOf(AssetFileQuotaExceededException.class);
    }

    @Test
    void testDeleteRemovesBlobAndRow() {
        byte[] contentBytes = "payload".getBytes(StandardCharsets.UTF_8);

        AssetFile created = assetFileFacade.createFromUpload(
            workspaceId, 0, "removable.txt", "text/plain", new ByteArrayInputStream(contentBytes));

        Long createdId = created.getId();

        assertThat(assetFileRepository.findById(createdId)).isPresent();

        assetFileFacade.delete(createdId);

        assertThat(assetFileRepository.findById(createdId)).isNotPresent();

        assertThatThrownBy(() -> assetFileFacade.downloadContent(createdId))
            .isInstanceOf(AssetFileNotFoundException.class);
    }

    @Test
    void testRenameCollisionSuffixes() {
        byte[] firstBytes = "first".getBytes(StandardCharsets.UTF_8);

        AssetFile first = assetFileFacade.createFromUpload(
            workspaceId, 0, "foo.md", "text/markdown", new ByteArrayInputStream(firstBytes));

        byte[] secondBytes = "second".getBytes(StandardCharsets.UTF_8);

        AssetFile second = assetFileFacade.createFromUpload(
            workspaceId, 0, "foo.md", "text/markdown", new ByteArrayInputStream(secondBytes));

        assertThat(first.getName()).isEqualTo("foo.md");
        assertThat(second.getName()).isEqualTo("foo-2.md");
    }

    @Test
    void testFindAllIsolatesByEnvironment() {
        AssetFile devFile = assetFileFacade.createFromUpload(
            workspaceId, 0, "dev.md", "text/markdown",
            new ByteArrayInputStream("dev content".getBytes(StandardCharsets.UTF_8)));

        AssetFile stagingFile = assetFileFacade.createFromUpload(
            workspaceId, 1, "staging.md", "text/markdown",
            new ByteArrayInputStream("staging content".getBytes(StandardCharsets.UTF_8)));

        AssetFile prodFile = assetFileFacade.createFromUpload(
            workspaceId, 2, "prod.md", "text/markdown",
            new ByteArrayInputStream("prod content".getBytes(StandardCharsets.UTF_8)));

        List<AssetFile> devListing = assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null);
        List<AssetFile> stagingListing = assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 1, null);
        List<AssetFile> prodListing = assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 2, null);

        assertThat(devListing).extracting(AssetFile::getId)
            .containsExactly(devFile.getId());
        assertThat(stagingListing).extracting(AssetFile::getId)
            .containsExactly(stagingFile.getId());
        assertThat(prodListing).extracting(AssetFile::getId)
            .containsExactly(prodFile.getId());

        assertThat(devFile.getEnvironmentId()).isEqualTo(0L);
        assertThat(stagingFile.getEnvironmentId()).isEqualTo(1L);
        assertThat(prodFile.getEnvironmentId()).isEqualTo(2L);

        AssetFile sameNameInStaging = assetFileFacade.createFromUpload(
            workspaceId, 1, "dev.md", "text/markdown",
            new ByteArrayInputStream("not a collision".getBytes(StandardCharsets.UTF_8)));

        assertThat(sameNameInStaging.getName()).isEqualTo("dev.md");
    }

    @Nested
    @ContextConfiguration(classes = PreAuthorizeEnforcement.MethodSecurityConfiguration.class)
    class PreAuthorizeEnforcement {

        private static final String ASSET_FILE = "AssetFile";
        private static final String ASSET_FILE_CREATE = "ASSET_FILE_CREATE";
        private static final String ASSET_FILE_DELETE = "ASSET_FILE_DELETE";
        private static final String ASSET_FILE_EDIT = "ASSET_FILE_EDIT";
        private static final String ASSET_FILE_VIEW = "ASSET_FILE_VIEW";
        private static final String WORKSPACE = "Workspace";

        @Autowired
        private PermissionService permissionService;

        @BeforeEach
        void beforeEach() {
            reset(permissionService);

            SecurityContext securityContext = SecurityContextHolder.getContext();

            securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("member", "n/a", List.of()));
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testCreateFromUploadRequiresCreateScopeOnTheWorkspace() {
            AssetFile assetFile = assertRequiresScope(
                () -> assetFileFacade.createFromUpload(
                    workspaceId, 0, "upload.md", "text/markdown", newContent("upload")),
                workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);

            assertThat(assetFileRepository.findById(assetFile.getId())).isPresent();
        }

        @Test
        void testCreateFromAiRequiresCreateScopeOnTheWorkspace() {
            AssetFile assetFile = assertRequiresScope(
                () -> assetFileFacade.createFromAi(
                    workspaceId, 0, "note.md", "text/markdown", "note", null, null, (short) 1, "prompt"),
                workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);

            assertThat(assetFileRepository.findById(assetFile.getId())).isPresent();
        }

        @Test
        void testCreateBinaryFromAiRequiresCreateScopeOnTheWorkspace() {
            AssetFile assetFile = assertRequiresScope(
                () -> assetFileFacade.createBinaryFromAi(
                    workspaceId, 0, "icon.png", "image/png", new byte[] {
                        1, 2, 3
                    }, null, null, (short) 1, "prompt"),
                workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);

            assertThat(assetFileRepository.findById(assetFile.getId())).isPresent();
        }

        @Test
        void testFindAllByWorkspaceIdAndEnvironmentRequiresViewScopeOnTheWorkspace() {
            AssetFile assetFile = createAssetFile("listed.md");

            List<AssetFile> assetFiles = assertRequiresScope(
                () -> assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null),
                workspaceId, WORKSPACE, ASSET_FILE_VIEW, null);

            assertThat(assetFiles).extracting(AssetFile::getId)
                .containsExactly(assetFile.getId());
        }

        @Test
        void testGetAssetFileTagsRequiresViewScopeOnTheWorkspace() {
            List<Tag> tags = assertRequiresScope(
                () -> assetFileFacade.getAssetFileTags(workspaceId), workspaceId, WORKSPACE, ASSET_FILE_VIEW, null);

            assertThat(tags).isEmpty();
        }

        @Test
        void testFindByIdRequiresViewScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("viewed.md");

            AssetFile fetchedAssetFile = assertRequiresScope(
                () -> assetFileFacade.findById(assetFile.getId()), assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW,
                null);

            assertThat(fetchedAssetFile.getName()).isEqualTo("viewed.md");
        }

        @Test
        void testFindByIdInWorkspaceRequiresViewScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("scoped.md");

            AssetFile fetchedAssetFile = assertRequiresScope(
                () -> assetFileFacade.findByIdInWorkspace(assetFile.getId(), workspaceId), assetFile.getId(),
                ASSET_FILE, ASSET_FILE_VIEW, null);

            assertThat(fetchedAssetFile.getName()).isEqualTo("scoped.md");
        }

        @Test
        void testDownloadContentRequiresViewScopeOnTheAssetFile() throws Exception {
            AssetFile assetFile = createAssetFile("download.md");

            try (InputStream inputStream = assertRequiresScope(
                () -> assetFileFacade.downloadContent(assetFile.getId()), assetFile.getId(), ASSET_FILE,
                ASSET_FILE_VIEW, null)) {

                assertThat(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("download.md");
            }
        }

        @Test
        void testGetVersionsRequiresViewScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("versioned.md");

            List<AssetFileVersion> assetFileVersions = assertRequiresScope(
                () -> assetFileFacade.getVersions(assetFile.getId()), assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW,
                null);

            assertThat(assetFileVersions).isEmpty();
        }

        @Test
        void testRenameRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("before.md");

            AssetFile renamedAssetFile = assertRequiresScope(
                () -> assetFileFacade.rename(assetFile.getId(), "after.md"), assetFile.getId(), ASSET_FILE,
                ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            assertThat(renamedAssetFile.getName()).isEqualTo("after.md");
        }

        @Test
        void testUpdateDescriptionRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("described.md");

            AssetFile updatedAssetFile = assertRequiresScope(
                () -> assetFileFacade.updateDescription(assetFile.getId(), "a description"), assetFile.getId(),
                ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            assertThat(updatedAssetFile.getDescription()).isEqualTo("a description");
        }

        @Test
        void testUpdateContentRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("edited.md");

            AssetFile updatedAssetFile = assertRequiresScope(
                () -> assetFileFacade.updateContent(assetFile.getId(), "text/markdown", newContent("changed")),
                assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            assertThat(updatedAssetFile.getSizeBytes()).isEqualTo("changed".length());
        }

        @Test
        void testRestoreVersionRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("restored.md");

            when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT)).thenReturn(true);
            when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW)).thenReturn(true);

            assetFileFacade.updateContent(assetFile.getId(), "text/markdown", newContent("second"));

            List<AssetFileVersion> assetFileVersions = assetFileFacade.getVersions(assetFile.getId());

            AssetFileVersion assetFileVersion = assetFileVersions.getFirst();

            reset(permissionService);

            AssetFile restoredAssetFile = assertRequiresScope(
                () -> assetFileFacade.restoreVersion(assetFile.getId(), assetFileVersion.getId()), assetFile.getId(),
                ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            assertThat(restoredAssetFile.getSizeBytes()).isEqualTo("restored.md".length());
        }

        @Test
        void testUpdateAssetFileTagsRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("tagged.md");

            Tag tag = new Tag();

            tag.setName("reviewed");

            assertRequiresScope(
                () -> {
                    assetFileFacade.updateAssetFileTags(assetFile.getId(), List.of(tag));

                    return assetFile;
                },
                assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            when(permissionService.hasResourceScope(workspaceId, WORKSPACE, ASSET_FILE_VIEW)).thenReturn(true);

            assertThat(assetFileFacade.getAssetFileTags(workspaceId)).extracting(Tag::getName)
                .containsExactly("reviewed");
        }

        @Test
        void testEnablePublicLinkRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("shared.md");

            String publicLinkToken = assertRequiresScope(
                () -> assetFileFacade.enablePublicLink(assetFile.getId()), assetFile.getId(), ASSET_FILE,
                ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            assertThat(publicLinkToken).isNotBlank();
        }

        @Test
        void testDisablePublicLinkRequiresEditScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("unshared.md");

            when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT)).thenReturn(true);

            assetFileFacade.enablePublicLink(assetFile.getId());

            reset(permissionService);

            assertRequiresScope(
                () -> {
                    assetFileFacade.disablePublicLink(assetFile.getId());

                    return assetFile;
                },
                assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

            AssetFile persistedAssetFile = assetFileRepository.findById(assetFile.getId())
                .orElseThrow();

            assertThat(persistedAssetFile.getPublicLinkToken()).isNull();
        }

        @Test
        void testDeleteRequiresDeleteScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("deleted.md");

            assertRequiresScope(
                () -> {
                    assetFileFacade.delete(assetFile.getId());

                    return assetFile;
                },
                assetFile.getId(), ASSET_FILE, ASSET_FILE_DELETE, ASSET_FILE_EDIT);

            assertThat(assetFileRepository.findById(assetFile.getId())).isNotPresent();
        }

        @Test
        void testCloneToEnvironmentRequiresCreateScopeOnTheWorkspaceAndViewScopeOnTheAssetFile() {
            AssetFile assetFile = createAssetFile("cloned.md");

            Callable<AssetFile> cloneCallable = () -> assetFileFacade.cloneToEnvironment(
                assetFile.getId(), workspaceId, 1, null);

            assertThatThrownBy(cloneCallable::call).isInstanceOf(AccessDeniedException.class);

            when(permissionService.hasResourceScope(workspaceId, WORKSPACE, ASSET_FILE_CREATE)).thenReturn(true);

            assertThatThrownBy(cloneCallable::call).isInstanceOf(AccessDeniedException.class);

            reset(permissionService);

            when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW)).thenReturn(true);

            assertThatThrownBy(cloneCallable::call).isInstanceOf(AccessDeniedException.class);

            when(permissionService.hasResourceScope(workspaceId, WORKSPACE, ASSET_FILE_CREATE)).thenReturn(true);

            AssetFile clonedAssetFile = assetFileFacade.cloneToEnvironment(assetFile.getId(), workspaceId, 1, null);

            assertThat(clonedAssetFile.getEnvironmentId()).isEqualTo(1L);
        }

        @Test
        void testGetMaxFileSizeBytesNeedsNoResourceScope() {
            assertThat(assetFileFacade.getMaxFileSizeBytes()).isEqualTo(1024L);

            verifyNoInteractions(permissionService);
        }

        private <T> T assertRequiresScope(
            Callable<T> callable, long resourceId, String resourceType, String scope, @Nullable String lesserScope) {

            assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

            if (lesserScope != null) {
                when(permissionService.hasResourceScope(resourceId, resourceType, lesserScope)).thenReturn(true);

                assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

                reset(permissionService);
            }

            when(permissionService.hasResourceScope(resourceId + 1, resourceType, scope)).thenReturn(true);

            assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

            reset(permissionService);

            when(permissionService.hasResourceScope(resourceId, resourceType, scope)).thenReturn(true);

            try {
                return callable.call();
            } catch (Exception exception) {
                throw new AssertionError("Expected the granted call to succeed", exception);
            }
        }

        private AssetFile createAssetFile(String name) {
            when(permissionService.hasResourceScope(workspaceId, WORKSPACE, ASSET_FILE_CREATE)).thenReturn(true);

            AssetFile assetFile = assetFileFacade.createFromUpload(
                workspaceId, 0, name, "text/markdown", newContent(name));

            reset(permissionService);

            return assetFile;
        }

        private ByteArrayInputStream newContent(String content) {
            return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
        }

        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        static class MethodSecurityConfiguration {

            @Bean("permissionService")
            PermissionService permissionService() {
                return mock(PermissionService.class);
            }
        }
    }
}
