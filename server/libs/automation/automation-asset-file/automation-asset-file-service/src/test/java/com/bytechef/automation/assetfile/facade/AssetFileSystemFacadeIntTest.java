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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.repository.AssetFileVersionRepository;
import com.bytechef.automation.assetfile.service.AbstractAssetFileIntTest;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
class AssetFileSystemFacadeIntTest extends AbstractAssetFileIntTest {

    private static final long MISSING_WORKSPACE_ID = -1L;

    @Autowired
    private AssetFileVersionRepository assetFileVersionRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void testRenameInWorkspaceRefusesAFileOwnedByAnotherWorkspace() {
        AssetFile assetFile = createFile(otherWorkspaceId, "old.md", "content");

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .as("a server-derived workspace that does not own the file must not be able to rename it")
            .isThrownBy(() -> assetFileSystemFacade.renameInWorkspace(assetFile.getId(), workspaceId, 0, "new-name"));

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(stored.getName()).isEqualTo("old.md");
    }

    @Test
    void testRenameInWorkspaceRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        AssetFile assetFile = createFile(workspaceId, "old.md", "content");

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.renameInWorkspace(assetFile.getId(), null, 0, "new-name"));
    }

    @Test
    void testRenameInWorkspaceRenamesAFileOwnedByTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "old.md", "content");

        AssetFile result = assetFileSystemFacade.renameInWorkspace(assetFile.getId(), workspaceId, 0, "new-name.md");

        assertThat(result.getName()).isEqualTo("new-name.md");

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(stored.getName()).isEqualTo("new-name.md");
    }

    @Test
    void testRenameInWorkspaceCollisionAppendsSuffix() {
        createFile(workspaceId, "foo.md", "first");

        AssetFile assetFile = createFile(workspaceId, "old.md", "second");

        AssetFile result = assetFileSystemFacade.renameInWorkspace(assetFile.getId(), workspaceId, 0, "foo.md");

        assertThat(result.getName()).isEqualTo("foo-2.md");
    }

    @Test
    void testDeleteInWorkspaceRefusesAFileOwnedByAnotherWorkspace() {
        AssetFile assetFile = createFile(otherWorkspaceId, "x.txt", "content");

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .as("a server-derived workspace that does not own the file must not be able to delete it")
            .isThrownBy(() -> assetFileSystemFacade.deleteInWorkspace(assetFile.getId(), workspaceId, 0));

        assertThat(assetFileRepository.findById(assetFile.getId())).isPresent();

        verify(assetFileFileStorage, never()).deleteFile(any());
    }

    @Test
    void testDeleteInWorkspaceRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "content");

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.deleteInWorkspace(assetFile.getId(), null, 0));

        assertThat(assetFileRepository.findById(assetFile.getId())).isPresent();
    }

    @Test
    void testDeleteInWorkspaceDeletesTheBlobAfterTheRowDeleteCommits() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "content");

        Long id = assetFile.getId();
        List<Integer> rowCountsAtBlobDelete = new ArrayList<>();

        doAnswer(invocation -> {
            rowCountsAtBlobDelete.add(
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset_file WHERE id = ?", Integer.class, id));

            return invocation.callRealMethod();
        }).when(assetFileFileStorage)
            .deleteFile(any());

        assetFileSystemFacade.deleteInWorkspace(id, workspaceId, 0);

        assertThat(assetFileRepository.findById(id)).isNotPresent();
        assertThat(rowCountsAtBlobDelete).containsExactly(0);

        verify(assetFileFileStorage).deleteFile(assetFile.getFile());
    }

    @Test
    void testDeleteInWorkspaceDeletesVersionBlobs() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "first");

        AssetFile updated = assetFileSystemFacade.updateContentInWorkspace(
            assetFile.getId(), workspaceId, 0, "text/plain",
            new ByteArrayInputStream("second".getBytes(StandardCharsets.UTF_8)));

        assetFileSystemFacade.deleteInWorkspace(assetFile.getId(), workspaceId, 0);

        assertThat(assetFileVersionRepository.findAllByAssetFileIdOrderByVersionNumberDesc(assetFile.getId()))
            .isEmpty();

        verify(assetFileFileStorage).deleteFile(updated.getFile());
        verify(assetFileFileStorage).deleteFile(assetFile.getFile());
    }

    @Test
    void testDeleteInWorkspaceStillDeletesTheRowWhenTheBlobDeleteFails() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "content");

        doThrow(new RuntimeException("storage down")).when(assetFileFileStorage)
            .deleteFile(any());

        assetFileSystemFacade.deleteInWorkspace(assetFile.getId(), workspaceId, 0);

        assertThat(assetFileRepository.findById(assetFile.getId())).isNotPresent();
        assertThat(counterCount("bytechef_asset_file_blob_orphan_total", "reason", "RuntimeException"))
            .isEqualTo(1);
    }

    @Test
    void testDownloadContentInWorkspaceRefusesAFileOwnedByAnotherWorkspace() {
        AssetFile assetFile = createFile(otherWorkspaceId, "x.txt", "content");

        clearInvocations(assetFileFileStorage);

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .as("a server-derived workspace that does not own the file must not be able to download it")
            .isThrownBy(() -> assetFileSystemFacade.downloadContentInWorkspace(assetFile.getId(), workspaceId, 0));

        verify(assetFileFileStorage, never()).getInputStream(any());
    }

    @Test
    void testDownloadContentInWorkspaceRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "content");

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.downloadContentInWorkspace(assetFile.getId(), null, 0));
    }

    @Test
    void testDownloadContentInWorkspaceStreamsAFileOwnedByTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "payload");

        InputStream inputStream = assetFileSystemFacade.downloadContentInWorkspace(assetFile.getId(), workspaceId, 0);

        assertThat(readContent(inputStream)).isEqualTo("payload");
    }

    @Test
    void testUpdateContentInWorkspaceRefusesAFileOwnedByAnotherWorkspace() {
        AssetFile assetFile = createFile(otherWorkspaceId, "note.md", "old");

        InputStream data = new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8));

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .as("a server-derived workspace that does not own the file must not be able to update its content")
            .isThrownBy(() -> assetFileSystemFacade.updateContentInWorkspace(
                assetFile.getId(), workspaceId, 0, "text/plain", data));

        assertThat(readStoredContent(assetFile.getId())).isEqualTo("old");
    }

    @Test
    void testUpdateContentInWorkspaceRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        AssetFile assetFile = createFile(workspaceId, "note.md", "old");

        InputStream data = new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8));

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.updateContentInWorkspace(
                assetFile.getId(), null, 0, "text/plain", data));

        assertThat(readStoredContent(assetFile.getId())).isEqualTo("old");
    }

    @Test
    void testUpdateContentInWorkspaceReplacesContentAndSnapshotsThePreviousVersion() {
        AssetFile assetFile = createFile(workspaceId, "note.md", "old content");

        FileEntry previousFile = assetFile.getFile();
        String previousMimeType = assetFile.getMimeType();

        AssetFile result = assetFileSystemFacade.updateContentInWorkspace(
            assetFile.getId(), workspaceId, 0, "text/plain",
            new ByteArrayInputStream("new content".getBytes(StandardCharsets.UTF_8)));

        assertThat(result.getFile()).isNotEqualTo(previousFile);
        assertThat(readStoredContent(assetFile.getId())).isEqualTo("new content");

        List<AssetFileVersion> versions = assetFileVersionRepository.findAllByAssetFileIdOrderByVersionNumberDesc(
            assetFile.getId());

        assertThat(versions).hasSize(1);

        AssetFileVersion snapshot = versions.getFirst();

        assertThat(snapshot.getAssetFileId()).isEqualTo(assetFile.getId());
        assertThat(snapshot.getVersionNumber()).isEqualTo(1);
        assertThat(snapshot.getFile()).isEqualTo(previousFile);
        assertThat(snapshot.getMimeType()).isEqualTo(previousMimeType);
        assertThat(snapshot.getSizeBytes()).isEqualTo("old content".length());

        verify(assetFileFileStorage, never()).deleteFile(previousFile);
    }

    @Test
    void testUpdateContentInWorkspaceEnforcesDeltaQuota() {
        AssetFile assetFile = createFile(workspaceId, 0, "note.md", new byte[900]);

        createFile(workspaceId, 0, "other.bin", new byte[500]);

        clearInvocations(assetFileFileStorage);

        assertThatThrownBy(
            () -> assetFileSystemFacade.updateContentInWorkspace(
                assetFile.getId(), workspaceId, 0, "text/markdown", new ByteArrayInputStream(new byte[1001])))
                    .isInstanceOf(AssetFileQuotaExceededException.class);

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(stored.getSizeBytes()).isEqualTo(900);

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testUpdateContentInWorkspacePrunesVersionsBeyondCap() {
        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        assetFileProperties.setMaxVersionsPerFile(1);

        AssetFile assetFile = createFile(workspaceId, "note.md", "first");

        AssetFile second = updateContent(assetFile.getId(), "second");

        updateContent(assetFile.getId(), "third");

        List<AssetFileVersion> versions = assetFileVersionRepository.findAllByAssetFileIdOrderByVersionNumberDesc(
            assetFile.getId());

        assertThat(versions).extracting(AssetFileVersion::getVersionNumber)
            .containsExactly(2);
        assertThat(versions).extracting(AssetFileVersion::getFile)
            .containsExactly(second.getFile());

        verify(assetFileFileStorage).deleteFile(assetFile.getFile());
    }

    @Test
    void testCreateFromUploadPersistsFileUnderTheWorkspace() {
        AssetFile result = assetFileSystemFacade.createFromUpload(
            workspaceId, 0, "hello.txt", "text/plain",
            new ByteArrayInputStream("hello world".getBytes(StandardCharsets.UTF_8)));

        AssetFile stored = fetchAssetFile(result.getId());

        assertThat(stored.getName()).isEqualTo("hello.txt");
        assertThat(stored.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(stored.getMimeType()).isNotNull();
        assertThat(stored.getSource()).isEqualTo(AssetFileSource.USER_UPLOAD);
        assertThat(stored.getFile()).isEqualTo(result.getFile());
        assertThat(readStoredContent(result.getId())).isEqualTo("hello world");
        assertThat(counterCount("bytechef_asset_file_create", "source", "USER_UPLOAD")).isEqualTo(1);
    }

    @Test
    void testCreateFromUploadRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        assertThatExceptionOfType(IllegalArgumentException.class)
            .as("rejecting up front, not after the payload has been buffered and the blob written")
            .isThrownBy(
                () -> assetFileSystemFacade.createFromUpload(
                    null, 0, "note.txt", "text/plain",
                    new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8))));

        assertThat(countAssetFiles()).isZero();

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testCreateFromUploadRejectsWhenSingleFileOverLimit() {
        assertThatThrownBy(
            () -> createFile(workspaceId, 0, "big.bin", new byte[2048]))
                .isInstanceOf(AssetFileQuotaExceededException.class);

        assertThat(countAssetFiles()).isZero();

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testCreateFromUploadRejectsWhenWorkspaceTotalOver() {
        createFile(workspaceId, 0, "first.bin", new byte[1000]);

        clearInvocations(assetFileFileStorage);

        assertThatThrownBy(
            () -> createFile(workspaceId, 0, "small.txt", new byte[501]))
                .isInstanceOf(AssetFileQuotaExceededException.class);

        assertThat(countAssetFiles()).isEqualTo(1);

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testCreateFromUploadDeletesBlobIfDbWriteFails() {
        assertThatThrownBy(
            () -> createFile(MISSING_WORKSPACE_ID, "a.txt", "data"))
                .hasRootCauseInstanceOf(SQLException.class);

        assertThat(countAssetFiles()).isZero();

        ArgumentCaptor<FileEntry> fileEntryCaptor = ArgumentCaptor.forClass(FileEntry.class);

        verify(assetFileFileStorage).deleteFile(fileEntryCaptor.capture());

        FileEntry deletedFileEntry = fileEntryCaptor.getValue();

        assertThat(deletedFileEntry.getName()).isEqualTo("a.txt");
        assertThat(counterCount("bytechef_asset_file_create", "source", "USER_UPLOAD")).isZero();
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironmentReturnsOnlyTheWorkspacesFiles() {
        AssetFile own = createFile(workspaceId, "own.md", "own");

        createFile(otherWorkspaceId, "foreign.md", "foreign");

        assertThat(assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(workspaceId, 0, null))
            .extracting(AssetFile::getId)
            .containsExactly(own.getId());
    }

    @Test
    void testFindAllByWorkspaceIdAndEnvironmentRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        createFile(workspaceId, "own.md", "own");

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(null, 0, null));
    }

    @Test
    void testFindByIdInWorkspaceReturnsAFileOwnedByTheWorkspace() {
        AssetFile assetFile = createFile(workspaceId, "own.md", "own");

        AssetFile found = assetFileSystemFacade.findByIdInWorkspace(assetFile.getId(), workspaceId);

        assertThat(found.getId()).isEqualTo(assetFile.getId());
    }

    @Test
    void testFindByIdInWorkspaceRefusesAFileOwnedByAnotherWorkspace() {
        AssetFile assetFile = createFile(otherWorkspaceId, "foreign.md", "foreign");

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.findByIdInWorkspace(assetFile.getId(), workspaceId));
    }

    @Test
    void testFindByIdInWorkspaceRefusesAnUnknownId() {
        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.findByIdInWorkspace(Long.MAX_VALUE, workspaceId));
    }

    @Test
    void testFindByIdInWorkspaceRejectsANullWorkspaceRatherThanTreatingItAsUnscoped() {
        AssetFile assetFile = createFile(workspaceId, "own.md", "own");

        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> assetFileSystemFacade.findByIdInWorkspace(assetFile.getId(), null));
    }

    @Test
    void testInWorkspaceOperationsRefuseAFileOfAnotherEnvironment() {
        AssetFile assetFile = createFile(workspaceId, 2, "production.md", "content".getBytes(StandardCharsets.UTF_8));

        Long id = assetFile.getId();

        clearInvocations(assetFileFileStorage);

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.findByIdInWorkspace(id, workspaceId, 0));
        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.renameInWorkspace(id, workspaceId, 0, "new-name.md"));
        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.downloadContentInWorkspace(id, workspaceId, 0));
        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(
                () -> assetFileSystemFacade.updateContentInWorkspace(
                    id, workspaceId, 0, "text/plain",
                    new ByteArrayInputStream("new".getBytes(StandardCharsets.UTF_8))));
        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileSystemFacade.deleteInWorkspace(id, workspaceId, 0));

        AssetFile stored = fetchAssetFile(id);

        assertThat(stored.getName()).isEqualTo("production.md");
        assertThat(stored.getFile()).isEqualTo(assetFile.getFile());

        verify(assetFileFileStorage, never()).deleteFile(any());
        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testCreateFromUploadRejectsAnInvalidEnvironmentBeforeStoringTheContent() {
        for (int environment : new int[] {
            -1, 3
        }) {
            assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(
                    () -> assetFileSystemFacade.createFromUpload(
                        workspaceId, environment, "note.txt", "text/plain",
                        new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8))));
        }

        assertThat(countAssetFiles()).isZero();

        verify(assetFileFileStorage, never()).storeFile(anyString(), any(InputStream.class));
    }

    @Test
    void testDeleteInWorkspaceWaitsForAContentUpdateAndDeletesTheBytesItStored() throws Exception {
        AssetFile assetFile = createFile(workspaceId, "x.txt", "first");

        Long id = assetFile.getId();
        CountDownLatch updated = new CountDownLatch(1);
        CountDownLatch deleteStarted = new CountDownLatch(1);
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<AssetFile> update = executorService.submit(() -> transactionTemplate.execute(status -> {
                AssetFile result = updateContent(id, "second");

                updated.countDown();

                awaitBlockedDelete(deleteStarted);

                return result;
            }));

            Future<?> delete = executorService.submit(() -> {
                assertThat(updated.await(10, TimeUnit.SECONDS)).isTrue();

                deleteStarted.countDown();

                assetFileSystemFacade.deleteInWorkspace(id, workspaceId, 0);

                return null;
            });

            AssetFile result = update.get(30, TimeUnit.SECONDS);

            delete.get(30, TimeUnit.SECONDS);

            verify(assetFileFileStorage).deleteFile(result.getFile());
        }

        assertThat(assetFileRepository.findById(id)).isNotPresent();

        verify(assetFileFileStorage).deleteFile(assetFile.getFile());
    }

    @Test
    void testFetchByPublicLinkTokenReturnsEmptyForAnUnknownToken() {
        assertThat(assetFileSystemFacade.fetchByPublicLinkToken("unknown-token")).isEmpty();
    }

    @Test
    void testFetchByPublicLinkTokenReturnsEmptyWhenKillSwitchOff() {
        AssetFile assetFile = createFile(workspaceId, "shared.md", "shared");

        setPublicLinkToken(assetFile.getId(), "some-token");

        ApplicationProperties.AssetFile assetFileProperties = applicationProperties.getAssetFile();

        ApplicationProperties.AssetFile.Sharing sharing = assetFileProperties.getSharing();

        sharing.setPublicLinkEnabled(false);

        assertThat(assetFileSystemFacade.fetchByPublicLinkToken("some-token")).isEmpty();
    }

    @Test
    void testFetchByPublicLinkTokenReturnsTheFileWhenEnabled() {
        AssetFile assetFile = createFile(workspaceId, "shared.md", "shared");

        setPublicLinkToken(assetFile.getId(), "some-token");

        Optional<AssetFile> found = assetFileSystemFacade.fetchByPublicLinkToken("some-token");

        assertThat(found).map(AssetFile::getId)
            .contains(assetFile.getId());
    }

    private void setPublicLinkToken(Long id, String token) {
        jdbcTemplate.update("UPDATE asset_file SET public_link_token = ? WHERE id = ?", token, id);
    }

    private void awaitBlockedDelete(CountDownLatch deleteStarted) {
        try {
            assertThat(deleteStarted.await(10, TimeUnit.SECONDS)).isTrue();

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean waiting = false;

            while (!waiting && System.nanoTime() < deadline) {
                List<Integer> waitingLocks = jdbcTemplate.queryForList(
                    "SELECT 1 FROM pg_locks WHERE locktype = 'advisory' AND NOT granted", Integer.class);

                waiting = !waitingLocks.isEmpty();

                TimeUnit.MILLISECONDS.sleep(20);
            }

            assertThat(waiting).isTrue();
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private AssetFile updateContent(Long id, String content) {
        return assetFileSystemFacade.updateContentInWorkspace(
            id, workspaceId, 0, "text/plain", new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }
}
