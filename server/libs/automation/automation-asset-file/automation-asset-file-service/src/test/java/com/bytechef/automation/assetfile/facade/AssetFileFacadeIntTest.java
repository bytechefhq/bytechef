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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.service.AbstractAssetFileIntTest;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.automation.assetfile.util.AssetFileNameUtils;
import com.bytechef.automation.assetfile.util.AssetFilePublicLinkTokenUtils;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.automation.search.SearchResult;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipalSource;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.user.domain.User;
import com.bytechef.tenant.TenantContext;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
class AssetFileFacadeIntTest extends AbstractAssetFileIntTest {

    private static final int ENVIRONMENT = 0;

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private AssetFileTagService assetFileTagService;

    @Autowired
    private JdbcAggregateTemplate jdbcAggregateTemplate;

    @Autowired
    private List<SearchAssetProvider> searchAssetProviders;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void beforeEach() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new ApiKeyBoundCaller(new ApiKeyBoundPrincipal(Environment.DEVELOPMENT, workspaceId)), null,
                List.of()));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testUploadDownloadRoundTrip() throws Exception {
        byte[] contentBytes = "# Heading\nHello".getBytes(StandardCharsets.UTF_8);

        AssetFile created = assetFileFacade.createFromUpload(
            workspaceId, 0, "doc.md", "text/markdown", new ByteArrayInputStream(contentBytes));

        assertThat(created.getId()).isNotNull();
        assertThat(created.getName()).isEqualTo("doc.md");
        assertThat(created.getSizeBytes()).isEqualTo(contentBytes.length);
        assertThat(created.getSource()).isEqualTo(AssetFileSource.USER_UPLOAD);
        assertThat(created.getMimeType()).isNotNull();
        assertThat(created.getWorkspaceId()).isEqualTo(workspaceId);

        List<AssetFile> listed = assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null);

        assertThat(listed).extracting(AssetFile::getId)
            .containsExactly(created.getId());

        try (InputStream downloaded = assetFileFacade.downloadContent(created.getId())) {
            byte[] downloadedBytes = downloaded.readAllBytes();

            assertThat(downloadedBytes).isEqualTo(contentBytes);
        }
    }

    @Test
    void testCreateFromAiPropagatesADatabaseFailureAndCleansUpTheBlob() {
        String contentType = "text/" + "x".repeat(200);

        assertThatThrownBy(() -> assetFileFacade.createFromAi(workspaceId, 0, "a.txt", contentType, "data"))
            .hasRootCauseInstanceOf(SQLException.class);

        assertThat(countAssetFiles()).isZero();

        verify(assetFileFileStorage).deleteFile(any(FileEntry.class));
    }

    @Test
    void testCreateFromAiSetsProvenanceAndUsesProvidedMime() {
        AssetFile result = assetFileFacade.createFromAi(workspaceId, 0, "note.md", "text/markdown", "# Hello");

        AssetFile stored = fetchAssetFile(result.getId());

        assertThat(stored.getSource()).isEqualTo(AssetFileSource.AI_GENERATED);
        assertThat(stored.getMimeType()).isEqualTo("text/markdown");
        assertThat(readStoredContent(result.getId())).isEqualTo("# Hello");
        assertThat(counterCount("bytechef_asset_file_create", "source", "AI_GENERATED")).isEqualTo(1);
    }

    @Test
    void testCreateBinaryFromAiStoresBytesDirectly() throws Exception {
        byte[] data = new byte[] {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15
        };

        AssetFile result = assetFileFacade.createBinaryFromAi(workspaceId, 0, "icon.png", "image/png", data);

        assertThat(result.getName()).isEqualTo("icon.png");
        assertThat(result.getMimeType()).isEqualTo("image/png");
        assertThat(result.getSizeBytes()).isEqualTo(data.length);
        assertThat(result.getSource()).isEqualTo(AssetFileSource.AI_GENERATED);

        try (InputStream downloaded = assetFileFacade.downloadContent(result.getId())) {
            assertThat(downloaded.readAllBytes()).isEqualTo(data);
        }

        assertThat(counterCount("bytechef_asset_file_create", "mime_type_category", "image")).isEqualTo(1);
    }

    @Test
    void testCreateFromAiRejectsContentOverThePerFileLimit() {
        String content = "x".repeat(2048);

        assertThatThrownBy(() -> assetFileFacade.createFromAi(workspaceId, 0, "big.md", "text/markdown", content))
            .isInstanceOf(AssetFileQuotaExceededException.class);

        assertThat(countAssetFiles()).isZero();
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
    void testUpdateContentReplacesTheContent() {
        AssetFile created = createFile(workspaceId, "note.md", "first");

        assetFileFacade.updateContent(
            created.getId(), "text/markdown", new ByteArrayInputStream("second".getBytes(StandardCharsets.UTF_8)));

        assertThat(readContent(assetFileFacade.downloadContent(created.getId()))).isEqualTo("second");
        assertThat(assetFileFacade.getVersions(created.getId())).hasSize(1);
    }

    @Test
    void testUpdateContentPropagatesTheWorkspaceQuotaFailure() {
        AssetFile created = createFile(workspaceId, 0, "note.md", new byte[900]);

        createFile(workspaceId, 0, "other.bin", new byte[500]);

        assertThatThrownBy(() -> assetFileFacade.updateContent(
            created.getId(), "text/markdown", new ByteArrayInputStream(new byte[1001])))
                .isInstanceOf(AssetFileQuotaExceededException.class);

        AssetFile stored = fetchAssetFile(created.getId());

        assertThat(stored.getSizeBytes()).isEqualTo(900);
    }

    @Test
    void testRenameResolvesNameCollisions() {
        createFile(workspaceId, "foo.md", "first");

        AssetFile second = createFile(workspaceId, "old.md", "second");

        AssetFile result = assetFileFacade.rename(second.getId(), "foo.md");

        assertThat(result.getName()).isEqualTo("foo-2.md");
        AssetFile stored = fetchAssetFile(second.getId());

        assertThat(stored.getName()).isEqualTo("foo-2.md");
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
    void testDeleteRemovesBlobAndRow() {
        AssetFile created = createFile(workspaceId, "removable.txt", "payload");

        Long createdId = created.getId();

        assetFileFacade.delete(createdId);

        assertThat(assetFileRepository.findById(createdId)).isNotPresent();

        verify(assetFileFileStorage).deleteFile(created.getFile());

        assertThatThrownBy(() -> assetFileFacade.downloadContent(createdId))
            .isInstanceOf(AssetFileNotFoundException.class);
    }

    @Test
    void testFindByIdReturnsAFileOfAMemberWorkspace() {
        AssetFile created = createFile(workspaceId, "spec.md", "spec");

        AssetFile found = assetFileFacade.findById(created.getId());

        assertThat(found.getId()).isEqualTo(created.getId());
        assertThat(found.getName()).isEqualTo("spec.md");
    }

    @Test
    void testFindAllFiltersByTags() {
        AssetFile tagged = createFile(workspaceId, "tagged.md", "tagged");

        createFile(workspaceId, "untagged.md", "untagged");

        assetFileTagService.updateTags(tagged.getId(), List.of(new Tag("reviewed")));

        AssetFile storedTagged = fetchAssetFile(tagged.getId());

        List<Long> tagIds = storedTagged.getTagIds();

        assertThat(assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null)).hasSize(2);
        assertThat(assetFileFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, tagIds))
            .extracting(AssetFile::getId)
            .containsExactly(tagged.getId());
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

    @Test
    void testBareIdOperationResolvesOwnerFromTheRowsWorkspaceLink() {
        AssetFile foreign = createFile(otherWorkspaceId, "foreign.md", "foreign");
        AssetFile own = createFile(workspaceId, "own.md", "own");

        assertThatThrownBy(() -> assetFileFacade.findById(foreign.getId()))
            .isInstanceOf(AssetFileNotFoundException.class)
            .hasMessageContaining(String.valueOf(foreign.getId()));

        AssetFile found = assetFileFacade.findById(own.getId());

        assertThat(found.getId()).isEqualTo(own.getId());
    }

    @Test
    void testBareIdOperationThrowsNotFoundWhenTheIdIsUnknown() {
        assertThatThrownBy(() -> assetFileFacade.findById(Long.MAX_VALUE))
            .isInstanceOf(AssetFileNotFoundException.class)
            .hasMessageContaining(String.valueOf(Long.MAX_VALUE));
    }

    @Test
    void testUnknownAndForeignBareIdRefusalsAreIndistinguishable() {
        AssetFile foreign = createFile(otherWorkspaceId, "foreign.md", "foreign");

        Long foreignId = foreign.getId();
        long unknownId = Long.MAX_VALUE;

        Throwable unknown = catchThrowable(() -> assetFileFacade.findById(unknownId));
        Throwable nonMember = catchThrowable(() -> assetFileFacade.findById(foreignId));

        assertThat(List.of(unknown, nonMember))
            .allSatisfy(throwable -> assertThat(throwable).isInstanceOf(AssetFileNotFoundException.class));

        String unknownMessage = unknown.getMessage();
        String nonMemberMessage = nonMember.getMessage();

        assertThat(nonMemberMessage.replace(String.valueOf(foreignId), "<id>"))
            .isEqualTo(unknownMessage.replace(String.valueOf(unknownId), "<id>"));
    }

    @Test
    void testRestoreVersionCopiesBytesAndSnapshotsCurrent() {
        AssetFile created = createFile(workspaceId, "note.md", "old bytes");

        Long id = created.getId();

        assetFileFacade.updateContent(
            id, "text/markdown", new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8)));

        AssetFile updated = fetchAssetFile(id);

        FileEntry currentFile = updated.getFile();

        List<AssetFileVersion> versions = assetFileFacade.getVersions(id);

        assertThat(versions).hasSize(1);

        AssetFileVersion firstVersion = versions.getFirst();

        AssetFile restored = assetFileFacade.restoreVersion(id, firstVersion.getId());

        assertThat(restored.getSizeBytes()).isEqualTo("old bytes".length());
        assertThat(restored.getMimeType()).isEqualTo(firstVersion.getMimeType());
        assertThat(readContent(assetFileFacade.downloadContent(id))).isEqualTo("old bytes");

        List<AssetFileVersion> versionsAfterRestore = assetFileFacade.getVersions(id);

        assertThat(versionsAfterRestore).hasSize(2);

        AssetFileVersion snapshot = versionsAfterRestore.getFirst();

        assertThat(snapshot.getVersionNumber()).isEqualTo(2);
        assertThat(snapshot.getFile()).isEqualTo(currentFile);

        verify(assetFileFileStorage, never()).deleteFile(firstVersion.getFile());
    }

    @Test
    void testDownloadVersionContentReadsTheVersionOnly() {
        AssetFile created = createFile(workspaceId, "note.md", "old bytes");

        assetFileFacade.updateContent(
            created.getId(), "text/markdown", new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8)));

        List<AssetFileVersion> versions = assetFileFacade.getVersions(created.getId());

        AssetFileVersion version = versions.getFirst();

        assertThat(readContent(assetFileFacade.downloadVersionContent(created.getId(), version.getId())))
            .isEqualTo("old bytes");
        assertThat(readStoredContent(created.getId())).isEqualTo("new");
    }

    @Test
    void testDownloadVersionContentRejectsTheVersionOfAnotherFile() {
        AssetFile first = createFile(workspaceId, "first.md", "first");
        AssetFile second = createFile(workspaceId, "second.md", "second");

        assetFileFacade.updateContent(
            second.getId(), "text/markdown", new ByteArrayInputStream("changed".getBytes(StandardCharsets.UTF_8)));

        List<AssetFileVersion> secondVersions = assetFileFacade.getVersions(second.getId());

        AssetFileVersion secondVersion = secondVersions.getFirst();

        assertThatThrownBy(() -> assetFileFacade.downloadVersionContent(first.getId(), secondVersion.getId()))
            .isInstanceOf(AssetFileNotFoundException.class);
        assertThatThrownBy(() -> assetFileFacade.downloadVersionContent(first.getId(), Long.MAX_VALUE))
            .isInstanceOf(AssetFileNotFoundException.class);
    }

    @Test
    void testDownloadVersionContentRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assetFileSystemFacade.updateContentInWorkspace(
            foreignAssetFile.getId(), otherWorkspaceId, 0, "text/plain",
            new ByteArrayInputStream("changed".getBytes(StandardCharsets.UTF_8)));

        Long versionId = jdbcTemplate.queryForObject(
            "SELECT id FROM asset_file_version WHERE asset_file_id = ?", Long.class, foreignAssetFile.getId());

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.downloadVersionContent(foreignAssetFile.getId(), versionId));

        verify(assetFileFileStorage, never()).getInputStream(any());
    }

    @Test
    void testRestoreVersionRejectsForeignVersion() {
        AssetFile first = createFile(workspaceId, "first.md", "first");
        AssetFile second = createFile(workspaceId, "second.md", "second");

        assetFileFacade.updateContent(
            second.getId(), "text/markdown", new ByteArrayInputStream("changed".getBytes(StandardCharsets.UTF_8)));

        List<AssetFileVersion> secondVersions = assetFileFacade.getVersions(second.getId());

        AssetFileVersion secondVersion = secondVersions.getFirst();

        assertThatThrownBy(() -> assetFileFacade.restoreVersion(first.getId(), secondVersion.getId()))
            .isInstanceOf(AssetFileNotFoundException.class);

        assertThat(readStoredContent(first.getId())).isEqualTo("first");
    }

    @Test
    void testEnablePublicLinkGeneratesTokenOnceAndIsIdempotent() {
        AssetFile created = createFile(workspaceId, "shared.md", "shared");

        String token = assetFileFacade.enablePublicLink(created.getId());

        assertThat(token).isNotBlank();

        AssetFile enabled = fetchAssetFile(created.getId());

        assertThat(enabled.getPublicLinkToken()).isEqualTo(token);
        assertThat(assetFileFacade.enablePublicLink(created.getId())).isEqualTo(token);
        assertThat(assetFileSystemFacade.fetchByPublicLinkToken(token)).isPresent();

        assetFileFacade.disablePublicLink(created.getId());

        AssetFile disabled = fetchAssetFile(created.getId());

        assertThat(disabled.getPublicLinkToken()).isNull();
        assertThat(assetFileSystemFacade.fetchByPublicLinkToken(token)).isEmpty();
    }

    @Test
    void testEnablePublicLinkTokenCarriesTheCurrentTenant() {
        AssetFile created = createFile(workspaceId, "tenant.md", "tenant");

        String token = TenantContext.callWithTenantId(
            "long_tenant_identifier_000042", () -> assetFileFacade.enablePublicLink(created.getId()));

        assertThat(AssetFilePublicLinkTokenUtils.fetchTenantId(token)).hasValue("long_tenant_identifier_000042");

        AssetFile enabled = fetchAssetFile(created.getId());

        assertThat(enabled.getPublicLinkToken()).isEqualTo(token);
    }

    @Test
    void testEnablePublicLinkRejectedWhenKillSwitchOff() {
        AssetFile created = createFile(workspaceId, "shared.md", "shared");

        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        sharing.setPublicLinkEnabled(false);

        assertThatThrownBy(() -> assetFileFacade.enablePublicLink(created.getId()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("disabled");

        AssetFile stored = fetchAssetFile(created.getId());

        assertThat(stored.getPublicLinkToken()).isNull();
    }

    @Test
    void testCreateFromUploadRefusesAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.createFromUpload(
                otherWorkspaceId, ENVIRONMENT, "f.txt", "text/plain", InputStream.nullInputStream()));

        assertNothingWrittenToOtherWorkspace(foreignAssetFile);
    }

    @Test
    void testCreateFromAiRefusesAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.createFromAi(
                otherWorkspaceId, ENVIRONMENT, "note.md", "text/markdown", "content"));

        assertNothingWrittenToOtherWorkspace(foreignAssetFile);
    }

    @Test
    void testCreateBinaryFromAiRefusesAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.createBinaryFromAi(
                otherWorkspaceId, ENVIRONMENT, "icon.png", "image/png", new byte[] {
                    1, 2, 3
                }));

        assertNothingWrittenToOtherWorkspace(foreignAssetFile);
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironmentRefusesAWorkspaceTheUserIsNotAMemberOf() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.findAllByWorkspaceIdAndEnvironment(
                otherWorkspaceId, ENVIRONMENT, List.of()));
    }

    @Test
    void testFindByIdInWorkspaceRefusesAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.findByIdInWorkspace(foreignAssetFile.getId(), otherWorkspaceId));
    }

    @Test
    void testCloneToEnvironmentRefusesAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AccessDeniedException.class)
            .as("the membership check runs before target-environment validation, so an invalid ordinal here still "
                + "surfaces as denial rather than IllegalArgumentException")
            .isThrownBy(() -> assetFileFacade.cloneToEnvironment(foreignAssetFile.getId(), otherWorkspaceId, -1, null));

        assertNothingWrittenToOtherWorkspace(foreignAssetFile);
    }

    @Test
    void testCreateFromUploadRefusesANullWorkspaceId() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .as("a null workspace id can never be a member of, regardless of who is calling")
            .isThrownBy(() -> assetFileFacade.createFromUpload(
                null, ENVIRONMENT, "f.txt", "text/plain", InputStream.nullInputStream()));

        verify(userService, never()).fetchCurrentUser();
        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironmentRefusesAnUnauthenticatedCaller() {
        createFile(workspaceId, "own.md", "own");

        when(userService.fetchCurrentUser()).thenReturn(Optional.empty());

        assertThatExceptionOfType(AccessDeniedException.class)
            .as("with no current user there is no membership to assert")
            .isThrownBy(() -> assetFileFacade.findAllByWorkspaceIdAndEnvironment(
                workspaceId, ENVIRONMENT, List.of()));
    }

    @Test
    void testDeleteRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .as("by-id failures stay 404-shaped so a probe cannot confirm the id exists in another workspace")
            .isThrownBy(() -> assetFileFacade.delete(foreignAssetFile.getId()));

        assertThat(assetFileRepository.findById(foreignAssetFile.getId())).isPresent();
    }

    @Test
    void testDownloadContentOfAFileDeletedAfterTheMembershipCheck() {
        AssetFile assetFile = createFile(workspaceId, "deleted.md", "deleted");
        User user = userService.fetchCurrentUser()
            .orElseThrow();
        TransactionTemplate deleteTransactionTemplate = new TransactionTemplate(
            transactionTemplate.getTransactionManager());

        deleteTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        when(userService.fetchCurrentUser()).thenAnswer(invocation -> {
            deleteTransactionTemplate.executeWithoutResult(
                transactionStatus -> jdbcTemplate.update("DELETE FROM asset_file WHERE id = ?", assetFile.getId()));

            return Optional.of(user);
        });

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.downloadContent(assetFile.getId()));
    }

    @Test
    void testDownloadContentRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.downloadContent(foreignAssetFile.getId()));

        verify(assetFileFileStorage, never()).getInputStream(any());
    }

    @Test
    void testFindByIdRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.findById(foreignAssetFile.getId()));
    }

    @Test
    void testRenameRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.rename(foreignAssetFile.getId(), "renamed.txt"));

        AssetFile stored = fetchAssetFile(foreignAssetFile.getId());

        assertThat(stored.getName()).isEqualTo("foreign.md");
    }

    @Test
    void testUpdateDescriptionRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.updateDescription(foreignAssetFile.getId(), "new description"));

        AssetFile stored = fetchAssetFile(foreignAssetFile.getId());

        assertThat(stored.getDescription()).isNull();
    }

    @Test
    void testGetVersionsRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.getVersions(foreignAssetFile.getId()));
    }

    @Test
    void testRestoreVersionRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assetFileSystemFacade.updateContentInWorkspace(
            foreignAssetFile.getId(), otherWorkspaceId, 0, "text/plain",
            new ByteArrayInputStream("changed".getBytes(StandardCharsets.UTF_8)));

        Long versionId = jdbcTemplate.queryForObject(
            "SELECT id FROM asset_file_version WHERE asset_file_id = ?", Long.class, foreignAssetFile.getId());

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.restoreVersion(foreignAssetFile.getId(), versionId));

        assertThat(readStoredContent(foreignAssetFile.getId())).isEqualTo("changed");
    }

    @Test
    void testEnablePublicLinkRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.enablePublicLink(foreignAssetFile.getId()));

        AssetFile stored = fetchAssetFile(foreignAssetFile.getId());

        assertThat(stored.getPublicLinkToken()).isNull();
    }

    @Test
    void testDisablePublicLinkRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        jdbcTemplate.update(
            "UPDATE asset_file SET public_link_token = ? WHERE id = ?", "foreign-token", foreignAssetFile.getId());

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.disablePublicLink(foreignAssetFile.getId()));

        AssetFile stored = fetchAssetFile(foreignAssetFile.getId());

        assertThat(stored.getPublicLinkToken()).isEqualTo("foreign-token");
    }

    @Test
    void testUpdateContentRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.updateContent(
                foreignAssetFile.getId(), "text/plain", InputStream.nullInputStream()));

        assertThat(readStoredContent(foreignAssetFile.getId())).isEqualTo("foreign");
    }

    @Test
    void testGetTagsRefusesAWorkspaceTheUserIsNotAMemberOf() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> assetFileFacade.getTags(otherWorkspaceId));
    }

    @Test
    void testGetTagsReturnsTheTagsOfAWorkspaceTheUserIsAMemberOf() {
        AssetFile assetFile = createFile(workspaceId, "tagged.md", "content");

        Tag tag = new Tag();

        tag.setName("reviewed");

        assetFileFacade.updateTags(assetFile.getId(), List.of(tag));

        assertThat(assetFileFacade.getTags(workspaceId)).extracting(Tag::getName)
            .containsExactly("reviewed");
    }

    @Test
    void testUpdateTagsRefusesAFileInAWorkspaceTheUserIsNotAMemberOf() {
        AssetFile foreignAssetFile = createForeignAssetFile();

        Tag tag = new Tag();

        tag.setName("confidential");

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileFacade.updateTags(foreignAssetFile.getId(), List.of(tag)));

        AssetFile stored = fetchAssetFile(foreignAssetFile.getId());

        assertThat(stored.getTagIds()).isEmpty();
    }

    @Test
    void testConcurrentUploadsOfTheSameNameGetDistinctNames() throws Exception {
        List<AssetFile> assetFiles = runConcurrently(
            () -> createFile(workspaceId, "same.txt", "first"), () -> createFile(workspaceId, "same.txt", "second"));

        assertThat(assetFiles).extracting(AssetFile::getName)
            .containsExactlyInAnyOrder("same.txt", "same-2.txt");
    }

    @Test
    void testConcurrentUploadsCannotTogetherExceedTheWorkspaceQuota() throws Exception {
        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        assetFileProperties.setPerWorkspaceTotalBytes(10);

        List<Object> results = runConcurrentlyCollectingFailures(
            () -> createFile(workspaceId, "a.txt", "123456"), () -> createFile(workspaceId, "b.txt", "123456"));

        assertThat(results).filteredOn(AssetFile.class::isInstance)
            .hasSize(1);
        assertThat(results).filteredOn(AssetFileQuotaExceededException.class::isInstance)
            .hasSize(1);
        assertThat(countAssetFiles()).isEqualTo(1);
    }

    @Test
    void testTheDatabaseRejectsADuplicateNameInTheSameWorkspaceAndEnvironment() {
        AssetFile assetFile = createFile(workspaceId, "unique.txt", "content");
        Timestamp now = Timestamp.from(Instant.now());

        assertThatExceptionOfType(DuplicateKeyException.class)
            .isThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO asset_file (workspace_id, environment, name, mime_type, size_bytes, file, source, "
                    + "created_date, created_by, last_modified_date, last_modified_by, version) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                workspaceId, ENVIRONMENT, "unique.txt", "text/plain", 1, "{}", 0, now, "tester", now, "tester", 0));

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(stored.getName()).isEqualTo("unique.txt");
    }

    @Test
    void testCollisionSuffixKeepsAMaximumLengthNameWithinTheColumnAndKeepsTheExtension() {
        String longName = "a".repeat(AssetFileNameUtils.MAX_NAME_LENGTH - 4) + ".txt";

        AssetFile first = createFile(workspaceId, longName, "first");
        AssetFile second = createFile(workspaceId, longName, "second");

        assertThat(first.getName()).isEqualTo(longName);
        assertThat(second.getName()).hasSize(AssetFileNameUtils.MAX_NAME_LENGTH)
            .endsWith("-2.txt")
            .startsWith("a".repeat(AssetFileNameUtils.MAX_NAME_LENGTH - 6));
    }

    @Test
    void testCollisionSuffixTruncatesALongNameWithoutAnExtension() {
        String longName = "b".repeat(AssetFileNameUtils.MAX_NAME_LENGTH);

        createFile(workspaceId, longName, "first");

        AssetFile second = createFile(workspaceId, longName, "second");

        assertThat(second.getName()).isEqualTo("b".repeat(AssetFileNameUtils.MAX_NAME_LENGTH - 2) + "-2");
    }

    @Test
    void testRenameInWorkspaceToTheCurrentNameIsANoOp() {
        AssetFile assetFile = createFile(workspaceId, "notes.txt", "content");

        AssetFile renamed = assetFileSystemFacade.renameInWorkspace(assetFile.getId(), workspaceId, 0, "notes.txt");

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(renamed.getName()).isEqualTo("notes.txt");
        assertThat(stored.getName()).isEqualTo("notes.txt");
    }

    @Test
    void testRenameToTheCurrentNameIsANoOp() {
        AssetFile assetFile = createFile(workspaceId, "notes.txt", "content");

        AssetFile renamed = assetFileFacade.rename(assetFile.getId(), "notes.txt");

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(renamed.getName()).isEqualTo("notes.txt");
        assertThat(stored.getName()).isEqualTo("notes.txt");
    }

    @Test
    void testRenameDoesNotCountTheFileItselfAsACollision() {
        createFile(workspaceId, "notes.txt", "first");

        AssetFile assetFile = createFile(workspaceId, "notes.txt", "second");

        assertThat(assetFile.getName()).isEqualTo("notes-2.txt");

        AssetFile renamed = assetFileFacade.rename(assetFile.getId(), "notes.txt");

        assertThat(renamed.getName()).isEqualTo("notes-2.txt");
    }

    @Test
    void testSearchAppliesTheWorkspaceFilterBeforeTheLimit() {
        for (int index = 0; index < 3; index++) {
            createFile(otherWorkspaceId, "report-%d.txt".formatted(index), "other");
        }

        AssetFile ownAssetFile = createFile(workspaceId, "report-own.txt", "own");

        jdbcTemplate.update(
            "UPDATE asset_file SET last_modified_date = ? WHERE id = ?",
            Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")), ownAssetFile.getId());

        SearchAssetProvider searchAssetProvider = getAssetFileSearchAssetProvider();

        List<? extends SearchResult> searchResults = searchAssetProvider.search("report", 1, Set.of(workspaceId));

        assertThat(searchResults).extracting(searchResult -> searchResult.id())
            .containsExactly(ownAssetFile.getId());
    }

    @Test
    void testSearchFiltersByEnvironmentBeforeTheLimit() {
        AssetFile devFile = assetFileFacade.createFromUpload(
            workspaceId, 0, "report-dev.md", "text/markdown",
            new ByteArrayInputStream("dev".getBytes(StandardCharsets.UTF_8)));

        AssetFile prodFile = assetFileFacade.createFromUpload(
            workspaceId, 2, "report-prod.md", "text/markdown",
            new ByteArrayInputStream("prod".getBytes(StandardCharsets.UTF_8)));

        jdbcTemplate.update(
            "UPDATE asset_file SET last_modified_date = ? WHERE id = ?",
            Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")), devFile.getId());

        SearchAssetProvider searchAssetProvider = getAssetFileSearchAssetProvider();

        List<? extends SearchResult> devResults = searchAssetProvider.search("report", 1, Set.of(workspaceId), 0L);
        List<? extends SearchResult> allResults = searchAssetProvider.search("report", 10, Set.of(workspaceId), null);

        assertThat(devResults).extracting(searchResult -> searchResult.id())
            .containsExactly(devFile.getId());
        assertThat(allResults).extracting(searchResult -> searchResult.id())
            .containsExactly(prodFile.getId(), devFile.getId());
    }

    @Test
    void testDeletingTheWorkspaceDeletesCurrentAndVersionBlobsAfterCommit() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "first");

        AssetFile updated = assetFileSystemFacade.updateContentInWorkspace(
            assetFile.getId(), workspaceId, 0, "text/plain",
            new ByteArrayInputStream("second".getBytes(StandardCharsets.UTF_8)));

        AssetFile otherAssetFile = createFile(otherWorkspaceId, "y.txt", "other");
        List<Integer> rowCountsAtBlobDelete = new ArrayList<>();

        doAnswer(invocation -> {
            rowCountsAtBlobDelete.add(
                jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM asset_file WHERE workspace_id = ?", Integer.class, workspaceId));

            return invocation.callRealMethod();
        }).when(assetFileFileStorage)
            .deleteFile(any());

        transactionTemplate.executeWithoutResult(
            transactionStatus -> jdbcAggregateTemplate.deleteById(workspaceId, Workspace.class));

        assertThat(assetFileRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
        assertThat(rowCountsAtBlobDelete).containsExactly(0, 0);
        assertThat(assetFileRepository.findById(otherAssetFile.getId())).isPresent();

        verify(assetFileFileStorage).deleteFile(assetFile.getFile());
        verify(assetFileFileStorage).deleteFile(updated.getFile());
    }

    private AssetFile createForeignAssetFile() {
        AssetFile foreignAssetFile = createFile(otherWorkspaceId, "foreign.md", "foreign");

        clearInvocations(assetFileFileStorage);

        return foreignAssetFile;
    }

    private void assertNothingWrittenToOtherWorkspace(AssetFile foreignAssetFile) {
        List<AssetFile> otherWorkspaceFiles = assetFileRepository.findAllByWorkspaceId(otherWorkspaceId);

        assertThat(otherWorkspaceFiles).extracting(AssetFile::getId)
            .containsExactly(foreignAssetFile.getId());

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    private SearchAssetProvider getAssetFileSearchAssetProvider() {
        return searchAssetProviders.stream()
            .filter(searchAssetProvider -> searchAssetProvider.getAssetType() == SearchAssetType.ASSET_FILE)
            .findFirst()
            .orElseThrow();
    }

    @SafeVarargs
    private List<AssetFile> runConcurrently(Callable<AssetFile>... callables) throws Exception {
        List<AssetFile> assetFiles = new ArrayList<>();

        for (Object result : runConcurrentlyCollectingFailures(callables)) {
            if (result instanceof Exception exception) {
                throw exception;
            }

            assetFiles.add((AssetFile) result);
        }

        return assetFiles;
    }

    @SafeVarargs
    private List<Object> runConcurrentlyCollectingFailures(Callable<AssetFile>... callables) throws Exception {
        ExecutorService executorService = Executors.newFixedThreadPool(callables.length);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            List<Future<AssetFile>> futures = new ArrayList<>();

            for (Callable<AssetFile> callable : callables) {
                futures.add(executorService.submit(() -> {
                    assertThat(startLatch.await(10, TimeUnit.SECONDS)).isTrue();

                    return callable.call();
                }));
            }

            startLatch.countDown();

            List<Object> results = new ArrayList<>();

            for (Future<AssetFile> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException executionException) {
                    results.add(executionException.getCause());
                }
            }

            return results;
        } finally {
            executorService.shutdownNow();
        }
    }

    private record ApiKeyBoundCaller(ApiKeyBoundPrincipal apiKeyBoundPrincipal)
        implements ApiKeyBoundPrincipalSource, Serializable {

        @Override
        public Optional<ApiKeyBoundPrincipal> fetchApiKeyBoundPrincipal() {
            return Optional.of(apiKeyBoundPrincipal);
        }
    }
}
