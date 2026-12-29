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

package com.bytechef.platform.data.table.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStorageUsage;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.util.PictureTestFiles;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.StreamSupport;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@SuppressFBWarnings("AT_NONATOMIC_64BIT_PRIMITIVE")
abstract class AbstractDataTableFileStoreIntTest {

    private static final long APP_INSTANCE_ID = 9;
    static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final String DIRECTORY = "data_table_files";
    private static final long ENVIRONMENT_ID = 0;
    private static final long OTHER_ENVIRONMENT_ID = 1;
    private static final long UPLOADED_BY = 7;
    private static final long WORKSPACE_ID = 1;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileRepository dataTableFileRepository;

    @Autowired
    DataTableFileService dataTableFileService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private FilesystemFileStorageService filesystemFileStorageService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    private long dataTableId;
    private long maxSizeBytes;
    private long maxTotalSizeBytes;
    TransactionTemplate transactionTemplate;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        maxSizeBytes = fileProperties.getMaxSizeBytes();
        maxTotalSizeBytes = fileProperties.getMaxTotalSizeBytes();
        transactionTemplate = new TransactionTemplate(platformTransactionManager);

        cleanUp();

        dataTableId = createTable(WORKSPACE_ID, "products", ENVIRONMENT_ID);
    }

    @AfterEach
    void afterEach() {
        cleanUp();

        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxSizeBytes(maxSizeBytes);
        fileProperties.setMaxTotalSizeBytes(maxTotalSizeBytes);
    }

    @Test
    void testCheckUploadRefusesBeforeTheBody() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(10);

        long dataTableWithoutWorkspaceId = createTable(WORKSPACE_ID, "without_workspace", ENVIRONMENT_ID);

        jdbcTemplate.update("UPDATE data_table SET workspace_id = NULL WHERE id = ?", dataTableWithoutWorkspaceId);

        for (long checkedDataTableId : List.of(dataTableId, dataTableWithoutWorkspaceId)) {
            checkUpload(checkedDataTableId, "Photo", "cat.png");

            assertRefused(
                () -> checkUpload(checkedDataTableId, "photo", "a".repeat(256)), DataTableErrorType.FILE_NAME_INVALID,
                "The name of the file is longer than 255 characters");
            assertRefused(
                () -> checkUpload(checkedDataTableId, "title", "cat.png"), DataTableErrorType.COLUMN_NOT_FOUND,
                "Column 'title' is not a file column");

            saveFile(checkedDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 9);

            checkUpload(checkedDataTableId, "photo", "cat.png");

            saveFile(checkedDataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 1);

            assertRefused(
                () -> checkUpload(checkedDataTableId, "photo", "cat.png"), DataTableErrorType.FILE_SPACE_EXCEEDED,
                "The space for files is used up");
        }

        fileProperties.setMaxTotalSizeBytes(0);

        checkUpload(dataTableId, "photo", "cat.png");

        fileProperties.setMaxSizeBytes(0);

        assertRefused(
            () -> checkUpload(dataTableId, "photo", "cat.png"), DataTableErrorType.FILE_TOO_LARGE,
            "Files cannot be uploaded on this server");
        assertRefused(
            () -> storeUpload("photo"), DataTableErrorType.FILE_TOO_LARGE, "Files cannot be uploaded on this server");
        assertThat(dataTableFileRepository.count()).isEqualTo(4);
    }

    @Test
    void testEleventhWaitingUploadRemovesTheOldest() {
        List<String> uploadIds = storeUploads(10);

        assertThat(getWaitingUploadIds()).containsExactlyElementsOf(uploadIds);

        DataTableFile oldestDataTableFile = getFile(getIdByUploadId(uploadIds.getFirst()));

        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        uploadIds.add(dataTableStoredUpload.uploadId());

        assertThat(getWaitingUploadIds()).containsExactlyElementsOf(uploadIds.subList(1, 11));

        await().untilAsserted(() -> {
            assertThat(getFiles()).hasSize(10);
            assertThat(getStoredNames()).hasSize(10)
                .doesNotContain(oldestDataTableFile.getStorageName());
        });

        assertClaimRefused(
            new DataTableFileUpload(uploadIds.getFirst(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId, ENVIRONMENT_ID,
            "photo");

        claimUpload(uploadIds.get(1), "photo");
        claimUpload(uploadIds.getLast(), "photo");
    }

    @Test
    void testUploadsAboveTenAreRemovedTogether() {
        saveFiles(1012, DataTableFileState.WAITING);

        List<String> uploadIds = getWaitingUploadIds();

        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        assertThat(getWaitingUploadIds())
            .hasSize(10)
            .startsWith(uploadIds.get(1003))
            .endsWith(uploadIds.getLast(), dataTableStoredUpload.uploadId());

        await().untilAsserted(() -> assertThat(dataTableFileRepository.count()).isEqualTo(913));
    }

    @Test
    void testWaitingUploadsOfAllTablesAndEnvironmentsCountTogether() {
        long otherDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);

        createTable(WORKSPACE_ID, "products", OTHER_ENVIRONMENT_ID);

        DataTableStoredUpload uploadInAnotherTable = storeUpload(otherDataTableId, ENVIRONMENT_ID, "photo", CONTENT);
        DataTableStoredUpload uploadInAnotherEnvironment = storeUpload(
            dataTableId, OTHER_ENVIRONMENT_ID, "photo", CONTENT);

        List<String> uploadIds = storeUploads(8);

        assertThat(getWaitingUploadIds())
            .hasSize(10)
            .startsWith(uploadInAnotherTable.uploadId(), uploadInAnotherEnvironment.uploadId());

        uploadIds.addAll(storeUploads(1));

        assertThat(getWaitingUploadIds())
            .hasSize(10)
            .startsWith(uploadInAnotherEnvironment.uploadId())
            .endsWith(uploadIds.getLast());

        uploadIds.addAll(storeUploads(1));

        assertThat(getWaitingUploadIds()).containsExactlyElementsOf(uploadIds);

        await().untilAsserted(() -> {
            assertThat(getFiles()).hasSize(10);
            assertThat(getStoredNames()).hasSize(10);
        });
    }

    @Test
    void testWaitingUploadsOfOthersStay() {
        DataTableStoredUpload uploadOfAnotherPerson = storeUpload(UPLOADED_BY + 1, APP_INSTANCE_ID);
        DataTableStoredUpload uploadInAnotherApp = storeUpload(UPLOADED_BY, APP_INSTANCE_ID + 1);

        List<String> uploadIds = storeUploads(11);

        assertThat(getWaitingUploadIds())
            .hasSize(12)
            .startsWith(uploadOfAnotherPerson.uploadId(), uploadInAnotherApp.uploadId(), uploadIds.get(1));

        storeUpload(UPLOADED_BY + 1, APP_INSTANCE_ID);
        storeUpload(UPLOADED_BY, APP_INSTANCE_ID + 1);

        assertThat(getWaitingUploadIds())
            .hasSize(14)
            .startsWith(uploadOfAnotherPerson.uploadId(), uploadInAnotherApp.uploadId(), uploadIds.get(1));
    }

    @Test
    void testRefusedUploadRemovesNothing() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(100);

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 30);

        List<String> uploadIds = storeUploads(10);

        List<String> storedNames = getStoredNames();

        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, CONTENT.length + 1);

        fileProperties.setMaxSizeBytes(20);

        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[21]), DataTableErrorType.FILE_TOO_LARGE,
            "The file is larger than 20 bytes");
        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[0]), DataTableErrorType.FILE_EMPTY,
            "The file is empty");
        assertRefused(
            () -> storeUpload("title"), DataTableErrorType.COLUMN_NOT_FOUND, "Column 'title' is not a file column");

        assertThat(getWaitingUploadIds()).containsExactlyElementsOf(uploadIds);
        assertThat(getStoredNames()).containsExactlyInAnyOrderElementsOf(storedNames);

        verify(filesystemFileStorageService, never()).deleteFile(anyString(), any());
    }

    @Test
    void testAttachedFilesDontCount() {
        for (int index = 0; index < 11; index++) {
            storeAttachedFile();
        }

        List<String> uploadIds = storeUploads(10);

        assertThat(getWaitingUploadIds()).containsExactlyElementsOf(uploadIds);
        assertThat(countLiveFiles()).isEqualTo(21);
    }

    @Test
    void testRemovedUploadMakesSpace() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(100);

        long largeFileId = saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 50);

        for (int index = 0; index < 8; index++) {
            saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 5);
        }

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 10);

        assertCheckRefusesSpace();

        fileProperties.setMaxTotalSizeBytes(105);

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 5);

        checkUpload(dataTableId, "photo", "cat.png");
        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 51);

        jdbcTemplate.update("UPDATE data_table SET workspace_id = NULL WHERE id = ?", dataTableId);

        checkUpload(dataTableId, "photo", "cat.png");
        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 51);

        assertThat(getFile(largeFileId)).extracting(DataTableFile::getState)
            .isEqualTo(DataTableFileState.WAITING);

        DataTableStoredUpload dataTableStoredUpload = storeUpload(
            dataTableId, ENVIRONMENT_ID, "photo", new byte[50]);

        assertThat(getWaitingUploadIds()).hasSize(10)
            .endsWith(dataTableStoredUpload.uploadId());
        assertThat(getFiles())
            .filteredOn(dataTableFile -> dataTableFile.getState() == DataTableFileState.WAITING)
            .extracting(DataTableFile::getId)
            .doesNotContain(largeFileId);
    }

    @Test
    void testRemovedUploadMakesNoSpaceElsewhere() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(100);

        long otherWorkspaceDataTableId = createTable(2, "products", ENVIRONMENT_ID);

        long oldestFileId = saveFile(otherWorkspaceDataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 50);

        for (int index = 0; index < 9; index++) {
            saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 5);
        }

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 55);

        assertCheckRefusesSpace();
        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 1);

        jdbcTemplate.update(
            "UPDATE data_table_file SET data_table_id = ?, environment_id = ? WHERE id = ?", dataTableId,
            OTHER_ENVIRONMENT_ID, oldestFileId);

        assertCheckRefusesSpace();
        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 1);

        jdbcTemplate.update(
            "UPDATE data_table_file SET environment_id = ?, size_bytes = 1 WHERE id = ?", ENVIRONMENT_ID,
            oldestFileId);
        fileProperties.setMaxTotalSizeBytes(101);

        checkUpload(dataTableId, "photo", "cat.png");
        storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[1]);
    }

    @Test
    void testStoreUploadRefusesNamesAndTypesThatDoNotFit() {
        String longestText = "a".repeat(255);

        assertRefused(
            () -> storeUpload(createNewFile(longestText + "a", "image/png")), DataTableErrorType.FILE_NAME_INVALID,
            "The name of the file is longer than 255 characters");

        for (String blankText : List.of("", " \t")) {
            assertRefused(
                () -> storeUpload(createNewFile(blankText, "image/png")), DataTableErrorType.FILE_NAME_INVALID,
                "The name of the file is missing or not valid");
            assertThatThrownBy(() -> storeUpload(createNewFile("cat.png", blankText)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The type of the file is missing or longer than 255 characters");
        }

        assertThatThrownBy(() -> storeUpload(createNewFile("cat.png", longestText + "a")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("The type of the file is missing or longer than 255 characters");
        assertNothingLeft();

        storeUpload(createNewFile(longestText, longestText));

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getName()).isEqualTo(longestText);
        assertThat(dataTableFile.getMimeType()).isEqualTo(longestText);
    }

    @Test
    void testFilesStayReadableWhenUploadsAreOff() {
        DataTableFileInfo dataTableFileInfo = getFileInfo(storeAttachedFile());

        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxSizeBytes(0);

        Optional<DataTableFileContent> dataTableFileContentOptional = dataTableFileFacade.fetchFileContent(
            dataTableId, ENVIRONMENT_ID, dataTableFileInfo);

        DataTableFileContent dataTableFileContent = dataTableFileContentOptional.orElseThrow();

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
    }

    @Test
    void testUploadFileSavesWhatTheServerDecided() {
        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.uploadFile(
            new DataTableFileUploadRequest(
                dataTableId, ENVIRONMENT_ID, "photo", "../cat.html", UPLOADED_BY, APP_INSTANCE_ID),
            PictureTestFiles.createPng(3, 2));

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableStoredUpload.uploadId()).isEqualTo(dataTableFile.getUploadId());
        assertThat(dataTableFile.getName()).isEqualTo("cat.html");
        assertThat(dataTableFile.getMimeType()).isEqualTo("image/png");
        assertThat(dataTableFile.isPicture()).isTrue();
        assertThat(dataTableFile.getUploadedBy()).isEqualTo(UPLOADED_BY);
        assertThat(dataTableFile.getAppInstanceId()).isEqualTo(APP_INSTANCE_ID);
    }

    @Test
    void testGetMaxFileSizeBytesFollowsTheSetting() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxSizeBytes(5);

        assertThat(dataTableFileFacade.getMaxFileSizeBytes()).isEqualTo(5);
    }

    @Test
    void testStoreUploadSavesAWaitingFile() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("Photo");

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableStoredUpload).isEqualTo(
            new DataTableStoredUpload(dataTableFile.getUploadId(), "cat.png", "image/png", CONTENT.length, true));
        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.WAITING);
        assertThat(dataTableFile.getColumnName()).isEqualTo("photo");
        assertThat(dataTableFile.getName()).isEqualTo("cat.png");
        assertThat(dataTableFile.getMimeType()).isEqualTo("image/png");
        assertThat(dataTableFile.getSizeBytes()).isEqualTo(CONTENT.length);
        assertThat(dataTableFile.isPicture()).isTrue();
        assertThat(dataTableFile.getUploadedBy()).isEqualTo(UPLOADED_BY);
        assertThat(dataTableFile.getAppInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(dataTableFile.getStorageName())
            .doesNotContain("cat", "png")
            .isNotEqualTo(dataTableFile.getUploadId());
        assertThat(readContent(dataTableFile)).isEqualTo(CONTENT);
    }

    @Test
    void testStoreUploadRefusesAnEmptyFile() {
        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[0]), DataTableErrorType.FILE_EMPTY,
            "The file is empty");
        assertNothingLeft();
    }

    @Test
    void testStoreUploadRefusesAFileAboveTheLimit() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxSizeBytes(5);

        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[6]), DataTableErrorType.FILE_TOO_LARGE,
            "The file is larger than 5 bytes");
        assertNothingLeft();

        storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[5]);

        assertThat(dataTableFileRepository.count()).isEqualTo(1);

        fileProperties.setMaxSizeBytes(1024 * 1024);

        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[1024 * 1024 + 1]),
            DataTableErrorType.FILE_TOO_LARGE, "The file is larger than 1 MB");
    }

    @Test
    void testStoreUploadRefusesAnotherColumn() {
        assertRefused(
            () -> storeUpload("title"), DataTableErrorType.COLUMN_NOT_FOUND, "Column 'title' is not a file column");
        assertNothingLeft();
    }

    @Test
    void testStoreUploadCountsLiveFilesOfTheWorkspaceAndEnvironment() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(10);

        long secondDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);
        long otherWorkspaceDataTableId = createTable(2, "products", ENVIRONMENT_ID);

        createTable(WORKSPACE_ID, "products", OTHER_ENVIRONMENT_ID);

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 4);
        saveFile(secondDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 4);
        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.DELETED, 100);
        saveFile(dataTableId, OTHER_ENVIRONMENT_ID, DataTableFileState.ATTACHED, 9);
        saveFile(otherWorkspaceDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 8);

        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 3);
        assertSpaceExceeded(secondDataTableId, ENVIRONMENT_ID, 3);
        assertSpaceExceeded(dataTableId, OTHER_ENVIRONMENT_ID, 2);
        assertSpaceExceeded(otherWorkspaceDataTableId, ENVIRONMENT_ID, 3);

        storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[2]);
        storeUpload(dataTableId, OTHER_ENVIRONMENT_ID, "photo", new byte[1]);
        storeUpload(otherWorkspaceDataTableId, ENVIRONMENT_ID, "photo", new byte[2]);

        assertSpaceExceeded(dataTableId, ENVIRONMENT_ID, 1);

        fileProperties.setMaxTotalSizeBytes(0);

        storeUpload(dataTableId, ENVIRONMENT_ID, "photo", new byte[100]);
    }

    @Test
    void testStoreUploadCountsTablesWithoutAWorkspaceTogether() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(10);

        long firstDataTableId = createTable(WORKSPACE_ID, "first", ENVIRONMENT_ID);
        long secondDataTableId = createTable(WORKSPACE_ID, "second", ENVIRONMENT_ID);

        jdbcTemplate.update(
            "UPDATE data_table SET workspace_id = NULL WHERE id IN (?, ?)", firstDataTableId, secondDataTableId);

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 9);
        saveFile(firstDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 4);
        saveFile(secondDataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 4);
        saveFile(secondDataTableId, OTHER_ENVIRONMENT_ID, DataTableFileState.WAITING, 9);

        assertSpaceExceeded(firstDataTableId, ENVIRONMENT_ID, 3);

        storeUpload(firstDataTableId, ENVIRONMENT_ID, "photo", new byte[2]);
    }

    @Test
    void testGetUsageCountsLiveFilesOfTheWorkspaceAndEnvironment() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(40);

        long secondDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);
        long otherWorkspaceDataTableId = createTable(2, "products", ENVIRONMENT_ID);
        long withoutWorkspaceDataTableId = createTable(WORKSPACE_ID, "without_workspace", ENVIRONMENT_ID);

        createTable(WORKSPACE_ID, "products", OTHER_ENVIRONMENT_ID);

        jdbcTemplate.update("UPDATE data_table SET workspace_id = NULL WHERE id = ?", withoutWorkspaceDataTableId);

        assertThat(dataTableFileService.getUsage(WORKSPACE_ID, ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(0, 40, 0.0, false));

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.WAITING, 4);
        saveFile(secondDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 6);
        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.DELETED, 100);
        saveFile(dataTableId, OTHER_ENVIRONMENT_ID, DataTableFileState.ATTACHED, 20);
        saveFile(otherWorkspaceDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 30);
        saveFile(withoutWorkspaceDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 50);

        assertThat(dataTableFileService.getUsage(WORKSPACE_ID, ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(10, 40, 25.0, false));
        assertThat(dataTableFileService.getUsage(WORKSPACE_ID, OTHER_ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(20, 40, 50.0, false));
        assertThat(dataTableFileService.getUsage(2, ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(30, 40, 75.0, false));

        fileProperties.setMaxTotalSizeBytes(8);

        assertThat(dataTableFileService.getUsage(WORKSPACE_ID, ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(10, 8, 125.0, false));
    }

    @Test
    void testGetUsageWithoutALimitIsUnlimited() {
        ApplicationProperties.DataTable.File fileProperties = getFileProperties();

        fileProperties.setMaxTotalSizeBytes(0);

        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 4);

        assertThat(dataTableFileService.getUsage(WORKSPACE_ID, ENVIRONMENT_ID))
            .isEqualTo(new DataTableStorageUsage(4, 0, 0.0, true));
    }

    @Test
    void testStoreUploadLeavesNothingWhenTheStorageFails(CapturedOutput capturedOutput) {
        AtomicReference<String> storageName = new AtomicReference<>();

        doAnswer(invocation -> {
            storageName.set(invocation.getArgument(1));

            throw new FileStorageException("Failed to store file " + storageName.get());
        })
            .when(filesystemFileStorageService)
            .storeFileContent(anyString(), anyString(), any(byte[].class), anyBoolean());

        assertThatThrownBy(() -> storeUpload("photo"))
            .isInstanceOf(DataTableException.class)
            .hasMessage("The file could not be stored")
            .hasNoCause()
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.FILE_NOT_STORED);

        await().untilAsserted(this::assertNothingLeft);

        assertThat(capturedOutput)
            .contains("could not be stored: " + FileStorageException.class.getName())
            .doesNotContain(storageName.get(), DIRECTORY);
    }

    @Test
    void testStoreUploadLeavesNothingWhenItsRowWasRemovedMeanwhile(CapturedOutput capturedOutput) {
        AtomicReference<String> storageName = new AtomicReference<>();

        doAnswer(invocation -> {
            storageName.set(invocation.getArgument(1));

            jdbcTemplate.update("DELETE FROM data_table_file");

            return invocation.callRealMethod();
        })
            .when(filesystemFileStorageService)
            .storeFileContent(anyString(), anyString(), any(byte[].class), anyBoolean());

        assertRefused(
            () -> storeUpload("photo"), DataTableErrorType.FILE_UPLOAD_NOT_FOUND,
            "The file is no longer there. Please choose it again.");
        assertNothingLeft();
        assertThat(capturedOutput).doesNotContain(storageName.get(), DIRECTORY, "ERROR");
    }

    @Test
    void testStoreUploadIsRefusedWhenItsRowWasMarkedMeanwhile(CapturedOutput capturedOutput) {
        doAnswer(invocation -> {
            jdbcTemplate.update("UPDATE data_table_file SET state = ?", DataTableFileState.DELETED.ordinal());

            return invocation.callRealMethod();
        })
            .when(filesystemFileStorageService)
            .storeFileContent(anyString(), anyString(), any(byte[].class), anyBoolean());

        assertRefused(
            () -> storeUpload("photo"), DataTableErrorType.FILE_UPLOAD_NOT_FOUND,
            "The file is no longer there. Please choose it again.");
        assertThat(capturedOutput).doesNotContain("ERROR");

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.DELETED);
        assertThat(jdbcTemplate.queryForObject("SELECT storage_url FROM data_table_file", String.class)).isNull();
        assertThat(getStoredNames()).isEmpty();
    }

    @Test
    void testClaimUploadWorksOnce() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        long fileId = claimUpload(dataTableStoredUpload.uploadId(), "Photo");

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getId()).isEqualTo(fileId);
        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);

        assertClaimRefused(
            new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId,
            ENVIRONMENT_ID, "photo");
    }

    @Test
    void testClaimUploadRefusesEverythingThatDiffers() {
        createTable(WORKSPACE_ID, "products", OTHER_ENVIRONMENT_ID);

        long otherDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);

        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        String uploadId = dataTableStoredUpload.uploadId();

        DataTableFileUpload dataTableFileUpload = new DataTableFileUpload(uploadId, UPLOADED_BY, APP_INSTANCE_ID);

        assertClaimRefused(
            new DataTableFileUpload(uploadId, UPLOADED_BY + 1, APP_INSTANCE_ID), dataTableId, ENVIRONMENT_ID, "photo");
        assertClaimRefused(
            new DataTableFileUpload(uploadId, UPLOADED_BY, APP_INSTANCE_ID + 1), dataTableId, ENVIRONMENT_ID, "photo");
        assertClaimRefused(
            new DataTableFileUpload("unknown", UPLOADED_BY, APP_INSTANCE_ID), dataTableId, ENVIRONMENT_ID, "photo");
        assertClaimRefused(dataTableFileUpload, otherDataTableId, ENVIRONMENT_ID, "photo");
        assertClaimRefused(dataTableFileUpload, dataTableId, OTHER_ENVIRONMENT_ID, "photo");
        assertClaimRefused(dataTableFileUpload, dataTableId, ENVIRONMENT_ID, "title");

        jdbcTemplate.update("UPDATE data_table_file SET storage_url = NULL");

        assertClaimRefused(dataTableFileUpload, dataTableId, ENVIRONMENT_ID, "photo");

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.WAITING);
    }

    @Test
    void testClaimUploadWorksAgainAfterARollback() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        DataTableFileUpload dataTableFileUpload = new DataTableFileUpload(
            dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID);

        transactionTemplate.executeWithoutResult(status -> {
            dataTableFileService.claimUpload(dataTableFileUpload, dataTableId, ENVIRONMENT_ID, "photo");

            status.setRollbackOnly();
        });

        claimUpload(dataTableStoredUpload.uploadId(), "photo");

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testClaimUploadNeedsATransaction() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        assertThatThrownBy(() -> dataTableFileService.claimUpload(
            new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId,
            ENVIRONMENT_ID, "photo")).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void testGetFilesReturnsOnlyFilesOfTheTableAndEnvironment() {
        long otherDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);

        long attachedId = saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 3);
        long deletedId = saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.DELETED, 4);
        long otherEnvironmentId = saveFile(dataTableId, OTHER_ENVIRONMENT_ID, DataTableFileState.ATTACHED, 3);
        long otherTableId = saveFile(otherDataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 3);

        Map<Long, DataTableFileInfo> dataTableFileInfos = dataTableFileService.getFiles(
            dataTableId, ENVIRONMENT_ID, List.of(attachedId, deletedId, otherEnvironmentId, otherTableId, 1L));

        assertThat(dataTableFileInfos).isEqualTo(
            Map.of(
                attachedId, new DataTableFileInfo(attachedId, "cat.png", "image/png", 3, true),
                deletedId, new DataTableFileInfo(deletedId, "cat.png", "image/png", 4, true)));
        assertThat(dataTableFileService.getFiles(dataTableId, ENVIRONMENT_ID, List.of())).isEmpty();
    }

    @Test
    void testMarkFilesDeletedRemovesTheFileAfterTheCommit() {
        long fileId = storeAttachedFile();

        transactionTemplate.executeWithoutResult(status -> {
            markFilesDeleted(List.of(fileId));

            verify(filesystemFileStorageService, never()).deleteFile(anyString(), any());
        });

        await().untilAsserted(this::assertNothingLeft);
    }

    @Test
    void testMarkFilesDeletedKeepsFilesOfAnotherTable() {
        long otherDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);
        long fileId = storeAttachedFile();

        dataTableFileService.markFilesDeleted(otherDataTableId, ENVIRONMENT_ID, List.of(fileId));
        dataTableFileService.markFilesDeleted(dataTableId, OTHER_ENVIRONMENT_ID, List.of(fileId));

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testMarkFilesDeletedKeepsTheFileAfterARollback() {
        long fileId = storeAttachedFile();

        transactionTemplate.executeWithoutResult(status -> {
            markFilesDeleted(List.of(fileId));

            status.setRollbackOnly();
        });

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);

        long secondFileId = storeAttachedFile();

        markFilesDeleted(List.of(secondFileId));

        await().untilAsserted(() -> assertThat(dataTableFileRepository.count()).isEqualTo(1));

        assertThat(readContent(dataTableFile)).isEqualTo(CONTENT);

        verify(filesystemFileStorageService, never()).deleteFile(
            anyString(), argThat(fileEntry -> hasName(fileEntry, dataTableFile.getStorageName())));
    }

    @Test
    void testMarkColumnDeletedAndRenameColumnFollowTheColumn() {
        dataTableService.addColumn(dataTableId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        DataTableStoredUpload photoUpload = storeUpload("photo");
        DataTableStoredUpload manualUpload = storeUpload("manual");

        dataTableFileService.renameColumn(dataTableId, ENVIRONMENT_ID, "Photo", "Picture");

        assertClaimRefused(
            new DataTableFileUpload(photoUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId, ENVIRONMENT_ID,
            "photo");

        claimUpload(photoUpload.uploadId(), "PICTURE");

        dataTableFileService.markColumnDeleted(dataTableId, OTHER_ENVIRONMENT_ID, "picture");
        dataTableFileService.markColumnDeleted(dataTableId, ENVIRONMENT_ID, "Picture");

        await().untilAsserted(() -> {
            DataTableFile dataTableFile = getOnlyFile();

            assertThat(dataTableFile.getUploadId()).isEqualTo(manualUpload.uploadId());
            assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.WAITING);
        });
    }

    @Test
    void testMarkTableDeletedRemovesWaitingAndAttachedFilesOfTheEnvironment() {
        storeUpload("photo");
        storeAttachedFile();

        long otherEnvironmentFileId = saveFile(dataTableId, OTHER_ENVIRONMENT_ID, DataTableFileState.ATTACHED, 3);

        dataTableFileService.markTableDeleted(dataTableId, ENVIRONMENT_ID);

        await().untilAsserted(() -> {
            DataTableFile dataTableFile = getOnlyFile();

            assertThat(dataTableFile.getId()).isEqualTo(otherEnvironmentFileId);
            assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);
        });
    }

    @Test
    void testAFailedRemovalIsLeftToTheCleanup(CapturedOutput capturedOutput) {
        long fileId = storeAttachedFile();

        DataTableFile dataTableFile = getOnlyFile();

        failDeleteOf(dataTableFile.getStorageName());

        markFilesDeleted(List.of(fileId));

        await().untilAsserted(
            () -> assertThat(capturedOutput)
                .contains("File " + fileId + " could not be removed: " + FileStorageException.class.getName()));

        assertThat(capturedOutput).doesNotContain(dataTableFile.getStorageName(), DIRECTORY);

        dataTableFile = getOnlyFile();

        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.DELETED);

        reset(filesystemFileStorageService);

        assertThat(cleanUpFiles()).isEqualTo(1);
        assertNothingLeft();
    }

    @Test
    void testAFailedRemovalDoesNotKeepTheOtherFiles(CapturedOutput capturedOutput) {
        long firstFileId = storeAttachedFile();
        long secondFileId = storeAttachedFile();
        long thirdFileId = storeAttachedFile();

        DataTableFile secondDataTableFile = getFile(secondFileId);

        failDeleteOf(secondDataTableFile.getStorageName());

        markFilesDeleted(List.of(firstFileId, secondFileId, thirdFileId));

        await().untilAsserted(() -> {
            DataTableFile dataTableFile = getOnlyFile();

            assertThat(dataTableFile.getId()).isEqualTo(secondFileId);
            assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.DELETED);
        });

        assertThat(getStoredNames()).containsExactly(secondDataTableFile.getStorageName());
        assertThat(cleanUpFiles()).isZero();
        assertThat(capturedOutput).doesNotContain(secondDataTableFile.getStorageName());
    }

    @Test
    void testTheRemovalRunsWithTheTenantThatMarkedTheFile() {
        List<String> tenantIds = new CopyOnWriteArrayList<>();

        doAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return invocation.callRealMethod();
        })
            .when(filesystemFileStorageService)
            .deleteFile(anyString(), any());

        TenantContext.runWithTenantId("000001", () -> markFilesDeleted(List.of(storeAttachedFile())));

        await().untilAsserted(() -> assertThat(dataTableFileRepository.count()).isZero());

        assertThat(tenantIds).containsExactly("000001");
        assertThat(TenantContext.callWithTenantId("000001", this::getStoredNames)).isEmpty();
    }

    @Test
    void testMarkFilesDeletedDoesNotWaitForTheStorage() throws InterruptedException {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        AtomicBoolean finished = new AtomicBoolean();

        doAnswer(invocation -> {
            startedLatch.countDown();

            assertThat(releaseLatch.await(30, TimeUnit.SECONDS)).isTrue();

            finished.set(true);

            return invocation.callRealMethod();
        })
            .when(filesystemFileStorageService)
            .deleteFile(anyString(), any());

        try {
            markFilesDeleted(List.of(storeAttachedFile()));

            assertThat(startedLatch.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(finished).isFalse();
        } finally {
            releaseLatch.countDown();
        }

        await().untilAsserted(this::assertNothingLeft);
    }

    @Test
    void testOneChangeRemovesAtMostAHundredFiles() {
        markFilesDeleted(saveFiles(101, DataTableFileState.ATTACHED));

        await().untilAsserted(() -> {
            DataTableFile dataTableFile = getOnlyFile();

            assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.DELETED);
        });

        assertThat(cleanUpFiles()).isEqualTo(1);
        assertNothingLeft();
    }

    @Test
    void testMarkFilesDeletedMarksMoreThanOneChunk() {
        markFilesDeleted(saveFiles(1001, DataTableFileState.ATTACHED));

        assertThat(countLiveFiles()).isZero();

        await().untilAsserted(() -> assertThat(dataTableFileRepository.count()).isEqualTo(901));

        assertThat(cleanUpFiles()).isEqualTo(901);
        assertNothingLeft();
    }

    @Test
    void testTwoCleanupsAtOnceLeaveNothing(CapturedOutput capturedOutput) {
        for (int index = 0; index < 50; index++) {
            storeAttachedFile();
        }

        jdbcTemplate.update("UPDATE data_table_file SET state = ?", DataTableFileState.DELETED.ordinal());

        CompletableFuture<Integer> firstCompletableFuture = CompletableFuture.supplyAsync(this::cleanUpFiles);
        CompletableFuture<Integer> secondCompletableFuture = CompletableFuture.supplyAsync(this::cleanUpFiles);

        assertThat(firstCompletableFuture).succeedsWithin(Duration.ofSeconds(30));
        assertThat(secondCompletableFuture).succeedsWithin(Duration.ofSeconds(30));
        assertNothingLeft();
        assertThat(capturedOutput).doesNotContain("ERROR");
    }

    @Test
    void testCleanUpFilesRemovesTheRowOfAMissingFile(CapturedOutput capturedOutput) {
        saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.DELETED, 3);

        DataTableFile dataTableFile = getOnlyFile();

        assertThat(cleanUpFiles()).isEqualTo(1);
        assertNothingLeft();
        assertThat(capturedOutput).contains("File " + dataTableFile.getId() + " had no content in the storage")
            .doesNotContain(dataTableFile.getStorageName());
    }

    @Test
    void testCleanUpFilesRemovesOnlyExpiredWaitingFiles() {
        DataTableStoredUpload expiredUpload = storeUpload("photo");
        DataTableStoredUpload freshUpload = storeUpload("photo");
        long attachedFileId = storeAttachedFile();

        Instant now = Instant.now();

        setCreatedDate(getIdByUploadId(expiredUpload.uploadId()), now.minus(Duration.ofHours(25)));
        setCreatedDate(getIdByUploadId(freshUpload.uploadId()), now.minus(Duration.ofHours(23)));
        setCreatedDate(attachedFileId, now.minus(Duration.ofHours(25)));

        assertThat(cleanUpFiles()).isEqualTo(1);
        assertThat(getFiles())
            .extracting(DataTableFile::getId)
            .containsExactlyInAnyOrder(getIdByUploadId(freshUpload.uploadId()), attachedFileId);
        assertThat(getStoredNames()).hasSize(2);
    }

    @Test
    void testExpiryMarksMoreThanOneChunk() {
        saveFiles(1001, DataTableFileState.WAITING);

        dataTableFileService.markExpiredUploadsDeleted(Instant.now()
            .plus(Duration.ofHours(1)));

        assertThat(countLiveFiles()).isZero();
        assertThat(dataTableFileRepository.count()).isEqualTo(1001);
    }

    @Test
    void testFetchFileLocationReturnsOnlyAnAttachedFileOfTheTableAndEnvironment() {
        long otherDataTableId = createTable(WORKSPACE_ID, "orders", ENVIRONMENT_ID);

        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        long fileId = getIdByUploadId(dataTableStoredUpload.uploadId());

        assertThat(dataTableFileService.fetchFileLocation(dataTableId, ENVIRONMENT_ID, fileId)).isEmpty();

        claimUpload(dataTableStoredUpload.uploadId(), "photo");

        DataTableFile dataTableFile = getFile(fileId);
        String storageUrl = jdbcTemplate.queryForObject("SELECT storage_url FROM data_table_file", String.class);

        assertThat(storageUrl).isNotBlank();
        assertThat(dataTableFileService.fetchFileLocation(dataTableId, ENVIRONMENT_ID, fileId))
            .contains(new DataTableFileLocation(dataTableFile.getStorageName(), storageUrl))
            .get()
            .asString()
            .doesNotContain(dataTableFile.getStorageName(), storageUrl);
        assertThat(dataTableFileService.fetchFileLocation(otherDataTableId, ENVIRONMENT_ID, fileId)).isEmpty();
        assertThat(dataTableFileService.fetchFileLocation(dataTableId, OTHER_ENVIRONMENT_ID, fileId)).isEmpty();
        assertThat(dataTableFileService.fetchFileLocation(dataTableId, ENVIRONMENT_ID, fileId + 1)).isEmpty();

        long fileIdWithoutUrl = saveFile(dataTableId, ENVIRONMENT_ID, DataTableFileState.ATTACHED, 1);

        assertThat(dataTableFileService.fetchFileLocation(dataTableId, ENVIRONMENT_ID, fileIdWithoutUrl)).isEmpty();

        jdbcTemplate.update("UPDATE data_table_file SET state = ?", DataTableFileState.DELETED.ordinal());

        assertThat(dataTableFileService.fetchFileLocation(dataTableId, ENVIRONMENT_ID, fileId)).isEmpty();
    }

    @Test
    void testFetchFileContentReturnsTheStoredContent() {
        DataTableFileInfo dataTableFileInfo = getFileInfo(storeAttachedFile());

        Optional<DataTableFileContent> dataTableFileContentOptional = dataTableFileFacade.fetchFileContent(
            dataTableId, ENVIRONMENT_ID, dataTableFileInfo);

        DataTableFileContent dataTableFileContent = dataTableFileContentOptional.orElseThrow();

        assertThat(dataTableFileContent.file()).isEqualTo(dataTableFileInfo);
        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
        assertThat(dataTableFileFacade.fetchFileContent(dataTableId, OTHER_ENVIRONMENT_ID, dataTableFileInfo))
            .isEmpty();
    }

    @Test
    void testFetchFileContentHidesTheErrorOfTheStorage(CapturedOutput capturedOutput) {
        long fileId = storeAttachedFile();

        DataTableFile dataTableFile = getFile(fileId);
        DataTableFileInfo dataTableFileInfo = getFileInfo(fileId);
        String storageUrl = jdbcTemplate.queryForObject("SELECT storage_url FROM data_table_file", String.class);

        doAnswer(invocation -> {
            FileEntry fileEntry = invocation.getArgument(1);

            throw new FileStorageException("Failed to open file " + fileEntry.getUrl());
        })
            .when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        assertThatThrownBy(
            () -> dataTableFileFacade.fetchFileContent(dataTableId, ENVIRONMENT_ID, dataTableFileInfo))
                .isInstanceOf(DataTableException.class)
                .hasMessage("The file could not be read")
                .hasNoCause()
                .hasNoSuppressedExceptions()
                .extracting(throwable -> ((DataTableException) throwable).getErrorType())
                .isEqualTo(DataTableErrorType.FILE_NOT_READ);
        assertThat(capturedOutput)
            .contains("File " + fileId + " could not be read: " + FileStorageException.class.getName())
            .doesNotContain(dataTableFile.getStorageName(), storageUrl, DIRECTORY, "Failed to open file");
    }

    @Test
    void testFetchFileContentOfAFileThatIsRemovedMeanwhileIsEmpty(CapturedOutput capturedOutput) {
        long fileId = storeAttachedFile();

        DataTableFile dataTableFile = getFile(fileId);
        DataTableFileInfo dataTableFileInfo = getFileInfo(fileId);
        String storageUrl = jdbcTemplate.queryForObject("SELECT storage_url FROM data_table_file", String.class);

        doAnswer(invocation -> {
            jdbcTemplate.update("UPDATE data_table_file SET state = ?", DataTableFileState.DELETED.ordinal());

            FileEntry fileEntry = invocation.getArgument(1);

            throw new FileStorageException("Failed to open file " + fileEntry.getUrl());
        })
            .when(filesystemFileStorageService)
            .readFileToBytes(anyString(), any(FileEntry.class));

        assertThat(dataTableFileFacade.fetchFileContent(dataTableId, ENVIRONMENT_ID, dataTableFileInfo)).isEmpty();
        assertThat(capturedOutput).doesNotContain(
            "could not be read", dataTableFile.getStorageName(), storageUrl, DIRECTORY, "Failed to open file");
    }

    private void assertCheckRefusesSpace() {
        assertRefused(
            () -> checkUpload(dataTableId, "photo", "cat.png"), DataTableErrorType.FILE_SPACE_EXCEEDED,
            "The space for files is used up");
    }

    private void assertClaimRefused(
        DataTableFileUpload dataTableFileUpload, long dataTableId, long environmentId, String columnName) {

        assertRefused(
            () -> transactionTemplate.executeWithoutResult(
                status -> dataTableFileService.claimUpload(
                    dataTableFileUpload, dataTableId, environmentId, columnName)),
            DataTableErrorType.FILE_UPLOAD_NOT_FOUND, "The file is no longer there. Please choose it again.");
    }

    private void assertNothingLeft() {
        assertThat(getFiles()).isEmpty();
        assertThat(getStoredNames()).isEmpty();
    }

    static void assertRefused(
        ThrowingCallable throwingCallable, DataTableErrorType dataTableErrorType, String message) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(DataTableException.class)
            .hasMessage(message)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(dataTableErrorType);
    }

    private void assertSpaceExceeded(long dataTableId, long environmentId, int size) {
        assertRefused(
            () -> storeUpload(dataTableId, environmentId, "photo", new byte[size]),
            DataTableErrorType.FILE_SPACE_EXCEEDED, "The space for files is used up");
    }

    long claimUpload(String uploadId, String columnName) {
        Long fileId = transactionTemplate.execute(status -> dataTableFileService.claimUpload(
            new DataTableFileUpload(uploadId, UPLOADED_BY, APP_INSTANCE_ID), dataTableId, ENVIRONMENT_ID, columnName));

        assertThat(fileId).isNotNull();

        return fileId;
    }

    private void checkUpload(long dataTableId, String columnName, String name) {
        dataTableFileFacade.checkUpload(
            new DataTableFileUploadRequest(
                dataTableId, ENVIRONMENT_ID, columnName, name, UPLOADED_BY, APP_INSTANCE_ID));
    }

    private void cleanUp() {
        reset(filesystemFileStorageService);

        DataTableIntTestUtils.dropAll(jdbcTemplate);

        for (FileEntry fileEntry : filesystemFileStorageService.getFileEntries(DIRECTORY)) {
            filesystemFileStorageService.deleteFile(DIRECTORY, fileEntry);
        }

        reset(filesystemFileStorageService);
    }

    private int cleanUpFiles() {
        Instant now = Instant.now();

        return dataTableFileFacade.cleanUpFiles(now.minus(Duration.ofHours(24)));
    }

    private long countLiveFiles() {
        return getFiles().stream()
            .filter(dataTableFile -> dataTableFile.getState() != DataTableFileState.DELETED)
            .count();
    }

    private long createTable(long workspaceId, String name, long environmentId) {
        long id = dataTableService.createTable(
            workspaceId, name, null, List.of(new ColumnSpec("title", ColumnType.STRING)), environmentId);

        dataTableService.addColumn(id, new ColumnSpec("photo", ColumnType.FILE), environmentId);

        return id;
    }

    NewDataTableFile createNewFile() {
        return createNewFile("cat.png", "image/png");
    }

    private NewDataTableFile createNewFile(String name, String mimeType) {
        return new NewDataTableFile(
            dataTableId, ENVIRONMENT_ID, "photo", name, mimeType, true, UPLOADED_BY, APP_INSTANCE_ID);
    }

    private void failDeleteOf(String storageName) {
        doAnswer(invocation -> {
            throw new FileStorageException("File /%s/%s cannot be deleted".formatted(DIRECTORY, storageName));
        })
            .when(filesystemFileStorageService)
            .deleteFile(anyString(), argThat(fileEntry -> hasName(fileEntry, storageName)));
    }

    DataTableFile getFile(long id) {
        return dataTableFileRepository.findById(id)
            .orElseThrow();
    }

    private DataTableFileInfo getFileInfo(long id) {
        Map<Long, DataTableFileInfo> dataTableFileInfos = dataTableFileService.getFiles(
            dataTableId, ENVIRONMENT_ID, List.of(id));

        return dataTableFileInfos.get(id);
    }

    private ApplicationProperties.DataTable.File getFileProperties() {
        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        return dataTableProperties.getFile();
    }

    private List<DataTableFile> getFiles() {
        return StreamSupport.stream(
            dataTableFileRepository.findAll()
                .spliterator(),
            false)
            .toList();
    }

    long getIdByUploadId(String uploadId) {
        return dataTableFileRepository.findIdByUploadId(uploadId);
    }

    private DataTableFile getOnlyFile() {
        List<DataTableFile> dataTableFiles = getFiles();

        assertThat(dataTableFiles).hasSize(1);

        return dataTableFiles.getFirst();
    }

    private List<String> getStoredNames() {
        return filesystemFileStorageService.getFileEntries(DIRECTORY)
            .stream()
            .map(FileEntry::getName)
            .toList();
    }

    private List<String> getWaitingUploadIds() {
        return getFiles().stream()
            .filter(dataTableFile -> dataTableFile.getState() == DataTableFileState.WAITING)
            .sorted(Comparator.comparing(DataTableFile::getId))
            .map(DataTableFile::getUploadId)
            .toList();
    }

    private static boolean hasName(FileEntry fileEntry, String name) {
        return fileEntry != null && name.equals(fileEntry.getName());
    }

    private void markFilesDeleted(List<Long> fileIds) {
        dataTableFileService.markFilesDeleted(dataTableId, ENVIRONMENT_ID, fileIds);
    }

    byte[] readContent(DataTableFile dataTableFile) {
        return filesystemFileStorageService.readFileToBytes(
            DIRECTORY, filesystemFileStorageService.getFileEntry(DIRECTORY, dataTableFile.getStorageName()));
    }

    private long saveFile(long dataTableId, long environmentId, DataTableFileState state, long sizeBytes) {
        DataTableFile dataTableFile = new DataTableFile();

        dataTableFile.setAppInstanceId(APP_INSTANCE_ID);
        dataTableFile.setColumnName("photo");
        dataTableFile.setDataTableId(dataTableId);
        dataTableFile.setEnvironmentId(environmentId);
        dataTableFile.setMimeType("image/png");
        dataTableFile.setName("cat.png");
        dataTableFile.setPicture(true);
        dataTableFile.setSizeBytes(sizeBytes);
        dataTableFile.setState(state);
        dataTableFile.setStorageName(String.valueOf(UUID.randomUUID()));
        dataTableFile.setUploadId(String.valueOf(UUID.randomUUID()));
        dataTableFile.setUploadedBy(UPLOADED_BY);

        dataTableFile = dataTableFileRepository.save(dataTableFile);

        return dataTableFile.getId();
    }

    private List<Long> saveFiles(int count, DataTableFileState state) {
        List<Long> fileIds = new ArrayList<>();

        for (int index = 0; index < count; index++) {
            fileIds.add(saveFile(dataTableId, ENVIRONMENT_ID, state, 1));
        }

        return fileIds;
    }

    void setCreatedDate(long fileId, Instant createdDate) {
        jdbcTemplate.update(
            "UPDATE data_table_file SET created_date = ? WHERE id = ?", Timestamp.from(createdDate), fileId);
    }

    private long storeAttachedFile() {
        DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

        return claimUpload(dataTableStoredUpload.uploadId(), "photo");
    }

    DataTableStoredUpload storeUpload(String columnName) {
        return storeUpload(dataTableId, ENVIRONMENT_ID, columnName, CONTENT);
    }

    private DataTableStoredUpload storeUpload(
        long dataTableId, long environmentId, String columnName, byte[] content) {

        return dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, environmentId, columnName, "cat.png", "image/png", true, UPLOADED_BY, APP_INSTANCE_ID),
            content);
    }

    private DataTableStoredUpload storeUpload(long uploadedBy, long appInstanceId) {
        return storeUpload(
            new NewDataTableFile(
                dataTableId, ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, uploadedBy, appInstanceId));
    }

    private DataTableStoredUpload storeUpload(NewDataTableFile newDataTableFile) {
        return dataTableFileFacade.storeUpload(newDataTableFile, CONTENT);
    }

    List<String> storeUploads(int count) {
        List<String> uploadIds = new ArrayList<>();

        for (int index = 0; index < count; index++) {
            DataTableStoredUpload dataTableStoredUpload = storeUpload("photo");

            uploadIds.add(dataTableStoredUpload.uploadId());
        }

        return uploadIds;
    }
}
