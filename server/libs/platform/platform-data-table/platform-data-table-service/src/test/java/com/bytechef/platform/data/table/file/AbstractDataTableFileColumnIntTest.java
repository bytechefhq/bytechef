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
import static org.assertj.core.api.Assertions.entry;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableServiceImpl;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@SuppressFBWarnings({
    "AT_NONATOMIC_64BIT_PRIMITIVE", "SQL_INJECTION_SPRING_JDBC"
})
abstract class AbstractDataTableFileColumnIntTest {

    static final long ENVIRONMENT_ID = 0;

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final String DIRECTORY = "data_table_files";
    private static final long OTHER_ENVIRONMENT_ID = 1;
    private static final long THIRD_ENVIRONMENT_ID = 2;
    private static final long UPLOADED_BY = 7;
    private static final long WORKSPACE_ID = 1;

    @Autowired
    DataTableFileService dataTableFileService;

    @Autowired
    DataTableService dataTableService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    long dataTableId;
    TransactionTemplate transactionTemplate;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileRepository dataTableFileRepository;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    private FilesystemFileStorageService filesystemFileStorageService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @BeforeEach
    void beforeEach() {
        transactionTemplate = new TransactionTemplate(platformTransactionManager);

        cleanUp();

        dataTableId = createTable("products", ENVIRONMENT_ID);

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);
    }

    @AfterEach
    void afterEach() {
        cleanUp();
    }

    @Test
    void testFileColumnIsReported() {
        long secondDataTableId = createTable("orders", ENVIRONMENT_ID);

        dataTableService.addColumn(secondDataTableId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        createTable("products", OTHER_ENVIRONMENT_ID);
        createTable("products", THIRD_ENVIRONMENT_ID);

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.INTEGER), THIRD_ENVIRONMENT_ID);

        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID)).containsExactlyInAnyOrderEntriesOf(
            Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "photo", ColumnType.FILE));
        assertThat(getColumnTypes(dataTableId, OTHER_ENVIRONMENT_ID)).containsExactlyInAnyOrderEntriesOf(
            Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER));
        assertThat(getColumnTypes(dataTableId, THIRD_ENVIRONMENT_ID)).containsExactlyInAnyOrderEntriesOf(
            Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "photo", ColumnType.INTEGER));

        List<DataTableInfo> dataTableInfos = dataTableService.getDataTableInfos(
            List.of(dataTableId, secondDataTableId), ENVIRONMENT_ID);

        assertThat(dataTableInfos)
            .filteredOn(dataTableInfo -> dataTableInfo.id() == secondDataTableId)
            .singleElement()
            .satisfies(dataTableInfo -> assertThat(toColumnTypes(dataTableInfo)).containsExactlyInAnyOrderEntriesOf(
                Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "manual", ColumnType.FILE)));
        assertThat(dataTableInfos)
            .filteredOn(dataTableInfo -> dataTableInfo.id() == dataTableId)
            .singleElement()
            .satisfies(dataTableInfo -> assertThat(toColumnTypes(dataTableInfo))
                .contains(entry("photo", ColumnType.FILE), entry("amount", ColumnType.INTEGER)));
    }

    @Test
    void testColumnRenamedWhileTablesAreListedIsNoNumber() {
        DataTableFileColumnRepository renamingDataTableFileColumnRepository = mock(DataTableFileColumnRepository.class);

        doAnswer(invocation -> {
            List<DataTableFileColumn> dataTableFileColumns =
                dataTableFileColumnRepository.findAllByDataTableIdInAndEnvironmentId(
                    List.of(dataTableId), ENVIRONMENT_ID);

            dataTableService.renameColumn(dataTableId, "photo", "picture", ENVIRONMENT_ID);

            return dataTableFileColumns;
        }).when(renamingDataTableFileColumnRepository)
            .findAllByDataTableIdInAndEnvironmentId(anyCollection(), anyLong());

        DataTableService renamingDataTableService = new DataTableServiceImpl(
            renamingDataTableFileColumnRepository, dataTableFileService, dataTableLinkColumnRepository,
            dataTableRepository, jdbcTemplate);

        assertThat(renamingDataTableService.getDataTableInfos(List.of(dataTableId), ENVIRONMENT_ID))
            .singleElement()
            .satisfies(dataTableInfo -> assertThat(toColumnTypes(dataTableInfo)).containsExactlyInAnyOrderEntriesOf(
                Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "photo", ColumnType.FILE)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Photo", "PHOTO"
    })
    void testRenameKeepsFiles(String columnName) {
        dataTableService.addColumn(dataTableId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        long photoFileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");
        long manualFileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "manual");
        DataTableStoredUpload dataTableStoredUpload = storeUpload(dataTableId, ENVIRONMENT_ID, "photo");

        dataTableService.renameColumn(dataTableId, columnName, "Picture", ENVIRONMENT_ID);

        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID))
            .containsEntry("picture", ColumnType.FILE)
            .doesNotContainKey("photo");
        assertThat(getFileColumnNames(dataTableId, ENVIRONMENT_ID)).containsExactlyInAnyOrder("manual", "picture");
        assertAttached(photoFileId, "picture");
        assertAttached(manualFileId, "manual");
        assertThat(getCells(dataTableId, ENVIRONMENT_ID, "picture")).containsExactlyInAnyOrder(photoFileId, null);

        assertClaimRefused(dataTableStoredUpload, "photo");

        long claimedFileId = claimUploadAndInsertRow(
            dataTableStoredUpload, dataTableId, ENVIRONMENT_ID, "picture");

        assertAttached(claimedFileId, "picture");
        assertRefused(
            () -> storeUpload(dataTableId, ENVIRONMENT_ID, "photo"), DataTableErrorType.COLUMN_NOT_FOUND,
            "Column 'photo' is not a file column");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "photo", "Photo"
    })
    void testRemoveColumnDeletesItsFiles(String columnName) {
        dataTableService.addColumn(dataTableId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");
        storeUpload(dataTableId, ENVIRONMENT_ID, "photo");

        long manualFileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "manual");

        dataTableService.removeColumn(dataTableId, columnName, ENVIRONMENT_ID);

        await().untilAsserted(() -> assertOnlyFileLeft(manualFileId));

        assertAttached(manualFileId, "manual");
        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID)).containsOnlyKeys("title", "amount", "manual");
        assertThat(getFileColumnNames(dataTableId, ENVIRONMENT_ID)).containsExactly("manual");

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);

        assertAttached(storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo"), "photo");
    }

    @Test
    void testRemoveRenamedColumnDeletesItsFiles() {
        dataTableService.addColumn(dataTableId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        long manualFileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "manual");

        dataTableService.renameColumn(dataTableId, "Photo", "Picture", ENVIRONMENT_ID);

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);

        long secondPhotoFileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        dataTableService.removeColumn(dataTableId, "Picture", ENVIRONMENT_ID);

        await().untilAsserted(() -> assertThat(getFiles())
            .extracting(DataTableFile::getId)
            .containsExactlyInAnyOrder(manualFileId, secondPhotoFileId));

        assertAttached(manualFileId, "manual");
        assertAttached(secondPhotoFileId, "photo");
        assertThat(getStoredNames()).hasSize(2);
    }

    @Test
    void testDropTableDeletesFilesOfThatEnvironment() {
        createTable("products", OTHER_ENVIRONMENT_ID);

        dataTableService.addColumn(dataTableId, new ColumnSpec("photo", ColumnType.FILE), OTHER_ENVIRONMENT_ID);

        storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");
        storeUpload(dataTableId, ENVIRONMENT_ID, "photo");

        long otherEnvironmentFileId = storeAttachedFile(dataTableId, OTHER_ENVIRONMENT_ID, "photo");

        assertThat(dataTableService.dropTable(dataTableId, ENVIRONMENT_ID)).isTrue();

        await().untilAsserted(() -> assertOnlyFileLeft(otherEnvironmentFileId));

        assertAttached(otherEnvironmentFileId, "photo");
        assertThat(getFileColumnNames(dataTableId, ENVIRONMENT_ID)).isEmpty();
        assertThat(getColumnTypes(dataTableId, OTHER_ENVIRONMENT_ID)).containsEntry("photo", ColumnType.FILE);
    }

    @Test
    void testDropLastTableDeletesFiles() {
        storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        assertThat(dataTableService.dropTable(dataTableId, ENVIRONMENT_ID)).isTrue();
        assertThat(dataTableService.fetchDataTable(WORKSPACE_ID, "products")).isEmpty();
        assertThat(dataTableFileColumnRepository.count()).isZero();

        await().untilAsserted(this::assertNothingLeft);
    }

    @Test
    void testBlockedDropKeepsFiles() {
        long fileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        addLinkColumn(createTable("orders", ENVIRONMENT_ID), "title");

        assertThatThrownBy(() -> dataTableService.dropTable(dataTableId, ENVIRONMENT_ID))
            .isInstanceOf(DataTableException.class)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.ROW_STILL_LINKED);

        assertAttached(fileId, "photo");
        assertThat(getStoredNames()).hasSize(1);
        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID)).containsEntry("photo", ColumnType.FILE);
    }

    @Test
    void testDuplicateTableHasEmptyFileCells() {
        long fileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        jdbcTemplate.update(
            "UPDATE " + getQuotedPhysicalName(dataTableId, ENVIRONMENT_ID) + " SET amount = 5, external_id = 'e1'");

        long copyDataTableId = dataTableService.duplicateTable(dataTableId, "products_copy", ENVIRONMENT_ID);

        assertThat(getColumnTypes(copyDataTableId, ENVIRONMENT_ID)).containsExactlyInAnyOrderEntriesOf(
            Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "photo", ColumnType.FILE));

        Map<String, Object> copiedRow = jdbcTemplate.queryForMap(
            "SELECT title, amount, external_id, photo FROM " +
                getQuotedPhysicalName(copyDataTableId, ENVIRONMENT_ID));

        assertThat(copiedRow)
            .containsEntry("title", "row")
            .containsEntry("amount", 5)
            .containsEntry("external_id", "e1")
            .containsEntry("photo", null);

        DataTableFileColumn dataTableFileColumn = dataTableFileColumnRepository
            .findByDataTableIdAndEnvironmentIdAndColumnName(copyDataTableId, ENVIRONMENT_ID, "photo")
            .orElseThrow();

        assertThat(getUniqueIndexColumns(copyDataTableId, ENVIRONMENT_ID))
            .containsEntry("uk_dt_file_" + dataTableFileColumn.getId(), "photo");

        assertOnlyFileLeft(fileId);
        assertAttached(fileId, "photo");
        assertThat(getFile(fileId)).returns(dataTableId, DataTableFile::getDataTableId);
        assertThat(getCells(dataTableId, ENVIRONMENT_ID, "photo")).containsExactly(fileId);
    }

    @Test
    void testChangeColumnTypeFromFileIsRefused() {
        long fileId = storeAttachedFile(dataTableId, ENVIRONMENT_ID, "photo");

        for (ColumnType columnType : ColumnType.values()) {
            assertThatThrownBy(
                () -> dataTableService.changeColumnType(dataTableId, "Photo", columnType, ENVIRONMENT_ID))
                    .isExactlyInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("Changing the type of column 'Photo' from FILE to " + columnType);
        }

        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID)).containsEntry("photo", ColumnType.FILE);
        assertThat(getCells(dataTableId, ENVIRONMENT_ID, "photo")).containsExactly(fileId);
        assertAttached(fileId, "photo");
    }

    @Test
    void testFileColumnCannotBeALinkLabel() {
        long sourceDataTableId = createTable("orders", ENVIRONMENT_ID);
        String message = "Display column 'Photo' on table 'products' is a file column and cannot be displayed";

        assertRefused(
            () -> addLinkColumn(sourceDataTableId, "Photo"), DataTableErrorType.LINK_DISPLAY_COLUMN_INVALID, message);

        assertThat(getColumnTypes(sourceDataTableId, ENVIRONMENT_ID)).doesNotContainKey("product");

        addLinkColumn(sourceDataTableId, "title");

        assertRefused(
            () -> dataTableService.changeLinkColumn(
                sourceDataTableId, "product", new LinkSpec(dataTableId, LinkDeleteRule.CLEAR, "Photo"),
                ENVIRONMENT_ID),
            DataTableErrorType.LINK_DISPLAY_COLUMN_INVALID, message);
    }

    void assertPhotoUnchanged(long fileId) {
        assertThat(getColumnTypes(dataTableId, ENVIRONMENT_ID)).containsExactlyInAnyOrderEntriesOf(
            Map.of("title", ColumnType.STRING, "amount", ColumnType.INTEGER, "photo", ColumnType.FILE));
        assertThat(getFileColumnNames(dataTableId, ENVIRONMENT_ID)).containsExactly("photo");
        assertThat(getCells(dataTableId, ENVIRONMENT_ID, "photo")).containsExactly(fileId);
        assertAttached(fileId, "photo");

        DataTableFile dataTableFile = getFile(fileId);

        byte[] content = filesystemFileStorageService.readFileToBytes(
            DIRECTORY, filesystemFileStorageService.getFileEntry(DIRECTORY, dataTableFile.getStorageName()));

        assertThat(content).isEqualTo(CONTENT);
    }

    void assertNoAttachedFile() {
        assertThat(getFiles())
            .extracting(DataTableFile::getState)
            .doesNotContain(DataTableFileState.ATTACHED);
    }

    void assertNothingLeft() {
        assertThat(getFiles()).isEmpty();
        assertThat(getStoredNames()).isEmpty();
    }

    long claimUploadAndInsertRow(
        DataTableStoredUpload dataTableStoredUpload, long dataTableId, long environmentId, String columnName) {

        Long fileId = transactionTemplate.execute(status -> {
            jdbcTemplate.queryForList(
                "SELECT 1 FROM " + getQuotedPhysicalName(dataTableId, environmentId) + " WHERE 1 = 0");

            long claimedFileId = dataTableFileService.claimUpload(
                toUpload(dataTableStoredUpload), dataTableId, environmentId, columnName);

            jdbcTemplate.update(
                "INSERT INTO " + getQuotedPhysicalName(dataTableId, environmentId) + " (title, \"" + columnName +
                    "\") VALUES ('row', ?)",
                claimedFileId);

            return claimedFileId;
        });

        assertThat(fileId).isNotNull();

        return fileId;
    }

    Integer countRows(long dataTableId, long environmentId) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + getQuotedPhysicalName(dataTableId, environmentId), Integer.class);
    }

    long storeAttachedFile(long dataTableId, long environmentId, String columnName) {
        return claimUploadAndInsertRow(
            storeUpload(dataTableId, environmentId, columnName), dataTableId, environmentId, columnName);
    }

    DataTableStoredUpload storeUpload(long dataTableId, long environmentId, String columnName) {
        return dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, environmentId, columnName, "cat.png", "image/png", true, UPLOADED_BY, APP_INSTANCE_ID),
            CONTENT);
    }

    void updateTitles() {
        jdbcTemplate.update(
            "UPDATE " + getQuotedPhysicalName(dataTableId, ENVIRONMENT_ID) + " SET title = 'changed'");
    }

    private void addLinkColumn(long sourceDataTableId, String displayColumnName) {
        dataTableService.addColumn(
            sourceDataTableId,
            new ColumnSpec(
                "product", ColumnType.LINK, new LinkSpec(dataTableId, LinkDeleteRule.BLOCK, displayColumnName)),
            ENVIRONMENT_ID);
    }

    void assertAttached(long fileId, String columnName) {
        DataTableFile dataTableFile = getFile(fileId);

        assertThat(dataTableFile.getColumnName()).isEqualTo(columnName);
        assertThat(dataTableFile.getState()).isEqualTo(DataTableFileState.ATTACHED);
    }

    private void assertClaimRefused(DataTableStoredUpload dataTableStoredUpload, String columnName) {
        assertRefused(
            () -> transactionTemplate.executeWithoutResult(status -> dataTableFileService.claimUpload(
                toUpload(dataTableStoredUpload), dataTableId, ENVIRONMENT_ID, columnName)),
            DataTableErrorType.FILE_UPLOAD_NOT_FOUND, "The file is no longer there. Please choose it again.");
    }

    private void assertOnlyFileLeft(long fileId) {
        assertThat(getFiles())
            .extracting(DataTableFile::getId)
            .containsExactly(fileId);

        DataTableFile dataTableFile = getFile(fileId);

        assertThat(getStoredNames()).containsExactly(dataTableFile.getStorageName());
    }

    private static void assertRefused(
        ThrowingCallable throwingCallable, DataTableErrorType dataTableErrorType, String message) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(DataTableException.class)
            .hasMessage(message)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(dataTableErrorType);
    }

    private void cleanUp() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);

        for (FileEntry fileEntry : filesystemFileStorageService.getFileEntries(DIRECTORY)) {
            filesystemFileStorageService.deleteFile(DIRECTORY, fileEntry);
        }
    }

    private long createTable(String name, long environmentId) {
        return dataTableService.createTable(
            WORKSPACE_ID, name, null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.INTEGER)),
            environmentId);
    }

    private List<Long> getCells(long dataTableId, long environmentId, String columnName) {
        return jdbcTemplate.queryForList(
            "SELECT \"" + columnName + "\" FROM " + getQuotedPhysicalName(dataTableId, environmentId), Long.class);
    }

    private Map<String, ColumnType> getColumnTypes(long dataTableId, long environmentId) {
        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(dataTableId, environmentId)
            .orElseThrow();

        Map<String, ColumnType> columnTypes = toColumnTypes(dataTableInfo);

        assertThat(dataTableService.getDataTableInfos(List.of(dataTableId), environmentId))
            .singleElement()
            .satisfies(info -> assertThat(toColumnTypes(info)).isEqualTo(columnTypes));

        return columnTypes;
    }

    private DataTableFile getFile(long fileId) {
        return dataTableFileRepository.findById(fileId)
            .orElseThrow();
    }

    private List<String> getFileColumnNames(long dataTableId, long environmentId) {
        return dataTableFileColumnRepository.findAllByDataTableIdAndEnvironmentId(dataTableId, environmentId)
            .stream()
            .map(DataTableFileColumn::getColumnName)
            .toList();
    }

    private List<DataTableFile> getFiles() {
        return StreamSupport.stream(
            dataTableFileRepository.findAll()
                .spliterator(),
            false)
            .toList();
    }

    private static String getQuotedPhysicalName(long dataTableId, long environmentId) {
        return "\"" + DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId) + "\"";
    }

    private List<String> getStoredNames() {
        return filesystemFileStorageService.getFileEntries(DIRECTORY)
            .stream()
            .map(FileEntry::getName)
            .toList();
    }

    private Map<String, String> getUniqueIndexColumns(long dataTableId, long environmentId) {
        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        return jdbcTemplate.execute((ConnectionCallback<Map<String, String>>) connection -> {
            Map<String, String> uniqueIndexColumns = new HashMap<>();
            DatabaseMetaData databaseMetaData = connection.getMetaData();

            try (ResultSet resultSet = databaseMetaData.getIndexInfo(null, null, physicalName, true, false)) {
                while (resultSet.next()) {
                    uniqueIndexColumns.put(resultSet.getString("INDEX_NAME"), resultSet.getString("COLUMN_NAME"));
                }
            }

            return uniqueIndexColumns;
        });
    }

    private static Map<String, ColumnType> toColumnTypes(DataTableInfo dataTableInfo) {
        Map<String, ColumnType> columnTypes = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columnTypes.put(columnSpec.name(), columnSpec.type());
        }

        return columnTypes;
    }

    static DataTableFileUpload toUpload(DataTableStoredUpload dataTableStoredUpload) {
        return new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID);
    }
}
