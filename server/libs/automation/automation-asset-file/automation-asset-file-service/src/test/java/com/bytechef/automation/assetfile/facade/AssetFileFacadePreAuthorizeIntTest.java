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

package com.bytechef.automation.assetfile.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.service.AbstractAssetFileIntTest;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AssetFileFacadePreAuthorizeIntTest.MethodSecurityConfiguration.class)
class AssetFileFacadePreAuthorizeIntTest extends AbstractAssetFileIntTest {

    private static final String ASSET_FILE = "AssetFile";
    private static final String ASSET_FILE_CREATE = "ASSET_FILE_CREATE";
    private static final String ASSET_FILE_DELETE = "ASSET_FILE_DELETE";
    private static final String ASSET_FILE_EDIT = "ASSET_FILE_EDIT";
    private static final String ASSET_FILE_VIEW = "ASSET_FILE_VIEW";
    private static final int ENVIRONMENT = 0;
    private static final String WORKSPACE = "Workspace";

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private List<ResourceOwnershipResolver> resourceOwnershipResolvers;

    @MockitoBean
    private PermissionService permissionService;

    @BeforeEach
    void beforeEach() {
        resetPermissionService();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken("user", "n/a", List.of()));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateFromUploadRequiresCreateScopeOnTheWorkspace() {
        assertRequiresScope(
            () -> assetFileFacade.createFromUpload(
                workspaceId, ENVIRONMENT, "f.txt", "text/plain", new ByteArrayInputStream(bytes("content"))),
            workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);

        assertThat(countAssetFiles()).isEqualTo(1);
    }

    @Test
    void testCreateFromAiRequiresCreateScopeOnTheWorkspace() {
        assertRequiresScope(
            () -> assetFileFacade.createFromAi(workspaceId, ENVIRONMENT, "note.md", "text/markdown", "content"),
            workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);
    }

    @Test
    void testCreateBinaryFromAiRequiresCreateScopeOnTheWorkspace() {
        assertRequiresScope(
            () -> assetFileFacade.createBinaryFromAi(
                workspaceId, ENVIRONMENT, "image.png", "image/png", bytes("png")),
            workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);
    }

    @Test
    void testCloneToEnvironmentRequiresCreateScopeOnTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "source.txt", "content");

        assertRequiresScope(
            () -> {
                when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW))
                    .thenReturn(true);

                return assetFileFacade.cloneToEnvironment(assetFile.getId(), workspaceId, 1, null);
            },
            workspaceId, WORKSPACE, ASSET_FILE_CREATE, ASSET_FILE_VIEW);
    }

    @Test
    void testCloneToEnvironmentRequiresViewScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "source.txt", "content");

        when(permissionService.hasResourceScope(workspaceId, WORKSPACE, ASSET_FILE_CREATE)).thenReturn(true);

        assertThatThrownBy(() -> assetFileFacade.cloneToEnvironment(assetFile.getId(), workspaceId, 1, null))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironmentRequiresViewScopeOnTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "listed.txt", "content");

        List<AssetFile> assetFiles = assertRequiresScope(
            () -> assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, ENVIRONMENT, null),
            workspaceId, WORKSPACE, ASSET_FILE_VIEW, null);

        assertThat(assetFiles).extracting(AssetFile::getId)
            .containsExactly(assetFile.getId());
    }

    @Test
    void testFindByIdInWorkspaceRequiresViewScopeOnTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "found.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.findByIdInWorkspace(assetFile.getId(), workspaceId),
            workspaceId, WORKSPACE, ASSET_FILE_VIEW, null);
    }

    @Test
    void testGetTagsRequiresViewScopeOnTheWorkspace() {
        assertRequiresScope(() -> assetFileFacade.getTags(workspaceId), workspaceId, WORKSPACE, ASSET_FILE_VIEW, null);
    }

    @Test
    void testFindByIdRequiresViewScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "found.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.findById(assetFile.getId()), assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW, null);
    }

    @Test
    void testDownloadContentRequiresViewScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "download.txt", "content");

        String content = readContent(
            assertRequiresScope(
                () -> assetFileFacade.downloadContent(assetFile.getId()), assetFile.getId(), ASSET_FILE,
                ASSET_FILE_VIEW, null));

        assertThat(content).isEqualTo("content");
    }

    @Test
    void testDownloadVersionContentRequiresViewScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "version.txt", "old");

        assetFileSystemFacade.updateContentInWorkspace(
            assetFile.getId(), workspaceId, 0, "text/plain", new ByteArrayInputStream(bytes("new")));

        Long versionId = jdbcTemplate.queryForObject(
            "SELECT id FROM asset_file_version WHERE asset_file_id = ?", Long.class, assetFile.getId());

        String content = readContent(
            assertRequiresScope(
                () -> assetFileFacade.downloadVersionContent(assetFile.getId(), versionId), assetFile.getId(),
                ASSET_FILE, ASSET_FILE_VIEW, null));

        assertThat(content).isEqualTo("old");
    }

    @Test
    void testGetVersionsRequiresViewScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "versions.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.getVersions(assetFile.getId()), assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW,
            null);
    }

    @Test
    void testRenameRequiresEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "old.txt", "content");

        AssetFile renamed = assertRequiresScope(
            () -> assetFileFacade.rename(assetFile.getId(), "new.txt"), assetFile.getId(), ASSET_FILE,
            ASSET_FILE_EDIT, ASSET_FILE_VIEW);

        assertThat(renamed.getName()).isEqualTo("new.txt");
    }

    @Test
    void testUpdateDescriptionRequiresEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "described.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.updateDescription(assetFile.getId(), "description"), assetFile.getId(),
            ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);
    }

    @Test
    void testUpdateContentRequiresEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "edited.txt", "old");

        assertRequiresScope(
            () -> assetFileFacade.updateContent(
                assetFile.getId(), "text/plain", new ByteArrayInputStream(bytes("new"))),
            assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);

        assertThat(readStoredContent(assetFile.getId())).isEqualTo("new");
    }

    @Test
    void testRestoreVersionRequiresEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "restored.txt", "old");

        assetFileSystemFacade.updateContentInWorkspace(
            assetFile.getId(), workspaceId, 0, "text/plain", new ByteArrayInputStream(bytes("new")));

        when(permissionService.hasResourceScope(assetFile.getId(), ASSET_FILE, ASSET_FILE_VIEW)).thenReturn(true);

        List<AssetFileVersion> versions = assetFileFacade.getVersions(assetFile.getId());

        resetPermissionService();

        AssetFileVersion version = versions.getFirst();

        assertRequiresScope(
            () -> assetFileFacade.restoreVersion(assetFile.getId(), version.getId()), assetFile.getId(), ASSET_FILE,
            ASSET_FILE_EDIT, ASSET_FILE_VIEW);
    }

    @Test
    void testEnableAndDisablePublicLinkRequireEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "shared.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.enablePublicLink(assetFile.getId()), assetFile.getId(), ASSET_FILE,
            ASSET_FILE_EDIT, ASSET_FILE_VIEW);

        resetPermissionService();

        assertRequiresScope(
            () -> {
                assetFileFacade.disablePublicLink(assetFile.getId());

                return null;
            },
            assetFile.getId(), ASSET_FILE, ASSET_FILE_EDIT, ASSET_FILE_VIEW);
    }

    @Test
    void testUpdateTagsRequiresEditScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "tagged.txt", "content");

        assertRequiresScope(
            () -> assetFileFacade.updateTags(assetFile.getId(), List.of()), assetFile.getId(), ASSET_FILE,
            ASSET_FILE_EDIT, ASSET_FILE_VIEW);
    }

    @Test
    void testDeleteRequiresDeleteScopeOnTheFile() {
        AssetFile assetFile = createFile(workspaceId, "deleted.txt", "content");

        assertRequiresScope(
            () -> {
                assetFileFacade.delete(assetFile.getId());

                return null;
            },
            assetFile.getId(), ASSET_FILE, ASSET_FILE_DELETE, ASSET_FILE_EDIT);

        assertThat(assetFileRepository.findById(assetFile.getId())).isEmpty();
    }

    @Test
    void testGetMaxFileSizeBytesNeedsNoResourceScope() {
        assertThat(assetFileFacade.getMaxFileSizeBytes()).isPositive();

        verifyNoInteractions(permissionService);
    }

    @Test
    void testOwnershipResolverMapsAFileToItsWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "owned.txt", "content");

        ResourceOwnershipResolver resourceOwnershipResolver = resourceOwnershipResolvers.stream()
            .filter(resolver -> ASSET_FILE.equals(resolver.resourceType()))
            .findFirst()
            .orElseThrow();

        ResourceOwnershipResolver.ResourceOwner resourceOwner = resourceOwnershipResolver.resolveOwner(
            (long) assetFile.getId());
        ResourceOwnershipResolver.ResourceOwner unknownResourceOwner = resourceOwnershipResolver.resolveOwner(-1L);

        assertThat(resourceOwner.workspaceId()).isEqualTo(OptionalLong.of(workspaceId));
        assertThat(unknownResourceOwner.workspaceId()).isEmpty();
    }

    private <T> T assertRequiresScope(
        Callable<T> callable, long resourceId, String resourceType, String scope, @Nullable String lesserScope) {

        assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

        if (lesserScope != null) {
            when(permissionService.hasResourceScope(resourceId, resourceType, lesserScope)).thenReturn(true);

            assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

            resetPermissionService();
        }

        when(permissionService.hasResourceScope(resourceId + 1, resourceType, scope)).thenReturn(true);

        assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);

        resetPermissionService();

        when(permissionService.hasResourceScope(resourceId, resourceType, scope)).thenReturn(true);

        try {
            return callable.call();
        } catch (Exception exception) {
            throw new AssertionError("Expected the granted call to succeed", exception);
        }
    }

    private void resetPermissionService() {
        reset(permissionService);

        when(permissionService.isCurrentUser(CURRENT_USER_ID)).thenReturn(true);
        when(permissionService.getMyWorkspaceRole(workspaceId)).thenReturn("ADMIN");
    }

    private static byte[] bytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    static class MethodSecurityConfiguration {
    }
}
