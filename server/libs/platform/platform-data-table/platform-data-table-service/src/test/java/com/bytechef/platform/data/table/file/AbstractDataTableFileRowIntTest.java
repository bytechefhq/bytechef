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
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableRowServiceImpl;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
@RecordApplicationEvents
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@SuppressFBWarnings({
    "AT_NONATOMIC_64BIT_PRIMITIVE", "SQL_INJECTION_SPRING_JDBC"
})
abstract class AbstractDataTableFileRowIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final long ENVIRONMENT_ID = 0;
    private static final String REFUSED_VALUE_MESSAGE =
        "Column 'photo' accepts only an uploaded file, the file it already has, or nothing";
    private static final long UPLOADED_BY = 7;
    private static final long WORKSPACE_ID = 1;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private DataTableFileColumnRepository dataTableFileColumnRepository;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileService dataTableFileService;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    private long ordersId;
    private long productsId;

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);

        productsId = createTable("products");

        DataTableIntTestUtils.addFileColumn(jdbcTemplate, productsId, ENVIRONMENT_ID, "photo");
        DataTableIntTestUtils.addFileColumn(jdbcTemplate, productsId, ENVIRONMENT_ID, "manual");

        ordersId = createTable("orders");

        dataTableService.addColumn(
            ordersId,
            new ColumnSpec("product", ColumnType.LINK, new LinkSpec(productsId, LinkDeleteRule.CLEAR, "title")),
            ENVIRONMENT_ID);

        DataTableIntTestUtils.addFileColumn(jdbcTemplate, ordersId, ENVIRONMENT_ID, "receipt");
    }

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @Test
    void testRowShowsFile() {
        long emptyRowId = insertRow(productsId, "Pear", "e1");
        long rowId = insertRow(productsId, "Plum", "e2");

        long photoFileId = attachFile(productsId, rowId, "photo", "cat.png", "image/png", true);
        long manualFileId = attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false);

        Map<String, Object> photo = toFileValue(photoFileId, "cat.png", "image/png", true);
        Map<String, Object> manual = toFileValue(manualFileId, "manual.pdf", "application/pdf", false);

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID);

        assertThat(dataTableRows)
            .extracting(DataTableRow::id)
            .containsExactly(emptyRowId, rowId);
        assertThat(dataTableRows.getFirst()
            .values()).containsExactlyInAnyOrderEntriesOf(toValues("Pear", null, null));
        assertThat(dataTableRows.getLast()
            .values()).containsExactlyInAnyOrderEntriesOf(toValues("Plum", photo, manual));

        assertRow(dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Plum", photo, manual);
        assertRow(dataTableRowService.getRow(productsId, emptyRowId, ENVIRONMENT_ID), "Pear", null, null);
        assertRow(
            dataTableRowService.fetchRowByExternalId(productsId, "e2", ENVIRONMENT_ID)
                .orElseThrow(),
            "Plum", photo, manual);

        long orderId = insertRow(ordersId, "order", null);

        dataTableRowService.updateRow(ordersId, orderId, Map.of("product", rowId), ENVIRONMENT_ID);

        long receiptFileId = attachFile(ordersId, orderId, "receipt", "receipt.pdf", "application/pdf", false);

        List<DataTableRow> expandedRows = new ArrayList<>(
            dataTableRowService.findRows(
                ordersId, DataTableRowConditions.matchAll(), List.of(), 10, 0, List.of("product"), ENVIRONMENT_ID));

        expandedRows.add(dataTableRowService.getRow(ordersId, orderId, List.of("product"), ENVIRONMENT_ID));

        assertThat(expandedRows).hasSize(2)
            .allSatisfy(expandedRow -> {
                Map<String, Object> values = expandedRow.values();

                assertThat(values).containsEntry(
                    "receipt", toFileValue(receiptFileId, "receipt.pdf", "application/pdf", false));
                assertRow((DataTableRow) values.get("product"), "Plum", photo, manual);
            });
    }

    @Test
    void testEventsShowFile() {
        long createdFileId = attachDefaultFile("photo");

        DataTableRow createdRow = dataTableRowService.insertRow(productsId, Map.of("title", "Plum"), ENVIRONMENT_ID);

        Map<String, Object> photo = toFileValue(createdFileId, "cat.png", "image/png", true);

        assertRow(createdRow, "Plum", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Plum", photo, null);

        dropDefault("photo");

        DataTableRow updatedRow = dataTableRowService.updateRow(
            productsId, createdRow.id(), Map.of("title", "Pear"), ENVIRONMENT_ID);

        assertRow(updatedRow, "Pear", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Pear", photo, null);

        assertRow(
            dataTableRowService.updateRow(productsId, createdRow.id(), Map.of(), ENVIRONMENT_ID), "Pear", photo, null);
        assertThat(applicationEvents.stream(DataTableWebhookEvent.class)).isEmpty();

        assertThat(dataTableRowService.deleteRow(productsId, createdRow.id(), ENVIRONMENT_ID)).isTrue();
        assertRow(getEventRow(DataTableWebhookType.RECORD_DELETED), "Pear", photo, null);
    }

    @Test
    void testEventsOfUpsertsShowFile() {
        long createdFileId = attachDefaultFile("photo");

        UpsertResult createdUpsertResult = dataTableRowService.upsertRow(
            productsId, "e1", Map.of("title", "Plum"), ENVIRONMENT_ID);

        Map<String, Object> photo = toFileValue(createdFileId, "cat.png", "image/png", true);

        assertThat(createdUpsertResult.created()).isTrue();
        assertRow(createdUpsertResult.row(), "Plum", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Plum", photo, null);

        dropDefault("photo");

        UpsertResult updatedUpsertResult = dataTableRowService.upsertRow(
            productsId, "e1", Map.of("title", "Pear"), ENVIRONMENT_ID);

        assertThat(updatedUpsertResult.created()).isFalse();
        assertRow(updatedUpsertResult.row(), "Pear", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Pear", photo, null);

        UpsertResult unchangedUpsertResult = dataTableRowService.upsertRow(
            productsId, "e1", Map.of(), ENVIRONMENT_ID);

        assertRow(unchangedUpsertResult.row(), "Pear", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Pear", photo, null);

        List<DataTableRow> upsertedRows = dataTableRowService.insertRows(
            productsId, List.of(
                new NewRow(Map.of("title", "Fig"), "e1"), new NewRow(Map.of("title", "Kiwi"), "e2"),
                new NewRow(Map.of("title", "Lime"), "e1")),
            CreateStrategy.UPSERT, ENVIRONMENT_ID);

        assertThat(upsertedRows).hasSize(3);
        assertRow(upsertedRows.getFirst(), "Fig", photo, null);
        assertRow(upsertedRows.get(1), "Kiwi", null, null);
        assertRow(upsertedRows.getLast(), "Lime", photo, null);

        List<DataTableWebhookEvent> dataTableWebhookEvents = applicationEvents.stream(DataTableWebhookEvent.class)
            .toList();

        assertThat(dataTableWebhookEvents)
            .extracting(DataTableWebhookEvent::getType)
            .containsExactly(DataTableWebhookType.RECORD_CREATED, DataTableWebhookType.RECORD_UPDATED);
        assertThat(dataTableWebhookEvents.getFirst()
            .getRows())
                .singleElement()
                .satisfies(dataTableRow -> assertRow(dataTableRow, "Kiwi", null, null));

        List<DataTableRow> updatedRows = dataTableWebhookEvents.getLast()
            .getRows();

        assertThat(updatedRows).hasSize(2);
        assertRow(updatedRows.getFirst(), "Fig", photo, null);
        assertRow(updatedRows.getLast(), "Lime", photo, null);
    }

    @Test
    void testEventsOfManyInsertedRowsShowFile() {
        Map<String, Object> firstPhoto = toFileValue(attachDefaultFile("photo"), "cat.png", "image/png", true);

        List<DataTableRow> firstRows = dataTableRowService.insertRows(
            productsId, List.of(Map.of("title", "Plum")), ENVIRONMENT_ID);

        assertThat(firstRows).hasSize(1);
        assertRow(firstRows.getFirst(), "Plum", firstPhoto, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Plum", firstPhoto, null);

        Map<String, Object> secondPhoto = toFileValue(attachDefaultFile("photo"), "cat.png", "image/png", true);

        List<DataTableRow> secondRows = dataTableRowService.insertRows(
            productsId, List.of(new NewRow(Map.of("title", "Pear"), null)), CreateStrategy.INSERT, ENVIRONMENT_ID);

        assertThat(secondRows).hasSize(1);
        assertRow(secondRows.getFirst(), "Pear", secondPhoto, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Pear", secondPhoto, null);

        Map<String, Object> thirdPhoto = toFileValue(attachDefaultFile("photo"), "cat.png", "image/png", true);

        assertThat(dataTableRowService.importCsv(productsId, "title\nFig\n", ENVIRONMENT_ID)).isEqualTo(1);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Fig", thirdPhoto, null);
    }

    @Test
    void testEventsOfRowsByConditionShowFile() {
        long rowId = insertRow(productsId, "Plum", null);
        long otherRowId = insertRow(productsId, "Pear", null);

        Map<String, Object> photo = toFileValue(attachPhoto(rowId), "cat.png", "image/png", true);
        Map<String, Object> otherPhoto = toFileValue(attachPhoto(otherRowId), "cat.png", "image/png", true);

        applicationEvents.clear();

        List<DataTableRow> updatedRows = dataTableRowService.updateRows(
            productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
            Map.of("title", "Fig"), ENVIRONMENT_ID);

        assertThat(updatedRows).hasSize(1);
        assertRow(updatedRows.getFirst(), "Fig", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Fig", photo, null);

        List<DataTableRow> deletedRows = dataTableRowService.deleteRows(
            productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Fig")), ENVIRONMENT_ID);

        assertThat(deletedRows).hasSize(1);
        assertRow(deletedRows.getFirst(), "Fig", photo, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_DELETED), "Fig", photo, null);

        List<DataTableRow> allDeletedRows = dataTableRowService.deleteAllRows(productsId, ENVIRONMENT_ID);

        assertThat(allDeletedRows).hasSize(1);
        assertRow(allDeletedRows.getFirst(), "Pear", otherPhoto, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_DELETED), "Pear", otherPhoto, null);
    }

    @Test
    void testEventOfAClearedLinkShowsFile() {
        long rowId = insertRow(productsId, "Plum", null);
        long orderId = insertRow(ordersId, "order", null);

        dataTableRowService.updateRow(ordersId, orderId, Map.of("product", rowId), ENVIRONMENT_ID);

        long receiptFileId = attachFile(ordersId, orderId, "receipt", "receipt.pdf", "application/pdf", false);

        applicationEvents.clear();

        dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID);

        assertThat(applicationEvents.stream(DataTableWebhookEvent.class))
            .filteredOn(event -> event.getDataTableId() == ordersId)
            .singleElement()
            .satisfies(event -> {
                assertThat(event.getType()).isEqualTo(DataTableWebhookType.RECORD_UPDATED);
                assertThat(event.getRows())
                    .singleElement()
                    .satisfies(dataTableRow -> assertThat(dataTableRow.values()).containsOnly(
                        entry("title", "order"), entry("product", null),
                        entry("receipt", toFileValue(receiptFileId, "receipt.pdf", "application/pdf", false))));
            });
    }

    @Test
    void testRowsOfOneListUseOneFileQuery() {
        List<Long> fileIds = new ArrayList<>();

        for (int index = 0; index < 50; index++) {
            fileIds.add(attachPhoto(insertRow(productsId, "row " + index, null)));
        }

        long plainTableId = createTable("plain");

        insertRow(plainTableId, "row", null);

        DataTableFileService countingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        DataTableRowService countingDataTableRowService = createDataTableRowService(
            dataTableFileColumnRepository, countingDataTableFileService);

        assertThat(countingDataTableRowService.listRows(plainTableId, 100, 0, ENVIRONMENT_ID)).hasSize(1);

        verifyNoInteractions(countingDataTableFileService);

        assertThat(countingDataTableRowService.listRows(productsId, 100, 0, ENVIRONMENT_ID)).hasSize(50)
            .allSatisfy(dataTableRow -> assertThat(dataTableRow.values()
                .get("photo")).isInstanceOf(Map.class));

        verify(countingDataTableFileService).getFiles(
            eq(productsId), eq(ENVIRONMENT_ID), argThat(ids -> ids.size() == 50 && ids.containsAll(fileIds)));
        verifyNoMoreInteractions(countingDataTableFileService);
    }

    @Test
    void testFilterEmptyAndNotEmpty() {
        long emptyRowId = insertRow(productsId, "Pear", null);
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        assertThat(findRowIds(new DataTableRowFilter("Photo", Operation.EMPTY, null))).containsExactly(emptyRowId);
        assertThat(findRowIds(new DataTableRowFilter("Photo", Operation.NOT_EMPTY, null))).containsExactly(rowId);
        assertThat(
            dataTableRowService.countRows(
                productsId, toConditions(new DataTableRowFilter("photo", Operation.NOT_EMPTY, null)), ENVIRONMENT_ID))
                    .isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = Operation.class, mode = EnumSource.Mode.EXCLUDE, names = {
        "EMPTY", "NOT_EMPTY"
    })
    void testFilterWithOtherOperationIsRefused(Operation operation) {
        Object value = switch (operation.arity()) {
            case NONE -> null;
            case ONE -> 1;
            case LIST, PAIR -> List.of(1, 2);
        };

        DataTableRowConditions conditions = toConditions(new DataTableRowFilter("Photo", operation, value));

        List<ThrowingCallable> throwingCallables = List.of(
            () -> dataTableRowService.findRows(productsId, conditions, List.of(), 10, 0, ENVIRONMENT_ID),
            () -> dataTableRowService.countRows(productsId, conditions, ENVIRONMENT_ID),
            () -> dataTableRowService.deleteRows(productsId, conditions, ENVIRONMENT_ID));

        for (ThrowingCallable throwingCallable : throwingCallables) {
            assertThatThrownBy(throwingCallable)
                .isInstanceOf(DataTableException.class)
                .hasMessage(
                    "Filter operation " + operation +
                        " is not supported on file column 'photo'; use EMPTY or NOT_EMPTY")
                .extracting(throwable -> ((DataTableException) throwable).getErrorType())
                .isEqualTo(DataTableErrorType.FILTER_INVALID);
        }
    }

    @Test
    void testSortGroupAndMeasureAreRefused() {
        List<DataTableRowSort> sorts = List.of(new DataTableRowSort("Photo", DataTableRowSort.Direction.ASC));

        assertColumnRefused(
            () -> dataTableRowService.findRows(
                productsId, DataTableRowConditions.matchAll(), sorts, 10, 0, ENVIRONMENT_ID),
            "Column 'photo' holds files and cannot be sorted");

        List<GroupColumn> groupColumns = List.of(
            new GroupColumn("Photo", null), new GroupColumn("photo", DataTableRowSummary.Unit.DAY),
            new GroupColumn("photo", null, "title"));

        for (GroupColumn groupColumn : groupColumns) {
            assertColumnRefused(
                () -> summarize(List.of(groupColumn), new Measure("rows", Function.COUNT, null)),
                "Column 'photo' holds files and cannot be grouped");
        }

        for (Function function : List.of(Function.AVERAGE, Function.MAXIMUM, Function.MINIMUM, Function.SUM)) {
            assertThatThrownBy(() -> summarize(List.of(), new Measure("value", function, "photo")))
                .isInstanceOf(DataTableColumnException.class)
                .hasMessageStartingWith("The function " + function + " does not fit column 'photo' of type FILE");
        }

        assertThatThrownBy(
            () -> dataTableRowService.summarizeRows(
                ordersId, DataTableRowConditions.matchAll(),
                new DataTableRowSummary(
                    List.of(new GroupColumn("product", null, "photo")),
                    List.of(new Measure("rows", Function.COUNT, null)), List.of(), 10, ZoneOffset.UTC),
                Duration.ofSeconds(10), ENVIRONMENT_ID))
                    .isInstanceOf(DataTableColumnException.class)
                    .hasMessageStartingWith("A label does not fit column 'photo' of type FILE");
    }

    @Test
    void testMissingFileRowGivesNull(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);
        long otherRowId = insertRow(productsId, "Pear", null);
        long presentRowId = insertRow(productsId, "Fig", null);

        long fileId = attachPhoto(rowId);
        long otherFileId = attachPhoto(otherRowId);
        long presentFileId = attachPhoto(presentRowId);

        jdbcTemplate.update("DELETE FROM data_table_file WHERE id IN (?, ?)", fileId, otherFileId);

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID);

        assertThat(dataTableRows).hasSize(3);
        assertRow(dataTableRows.getFirst(), "Plum", null, null);
        assertRow(dataTableRows.get(1), "Pear", null, null);
        assertRow(
            dataTableRows.getLast(), "Fig", toFileValue(presentFileId, "cat.png", "image/png", true), null);

        assertThat(capturedOutput.getAll()).containsOnlyOnce(
            "Column 'photo' of data table " + productsId + " in environment " + ENVIRONMENT_ID +
                " names 2 file(s) that do not exist");
    }

    @Test
    void testCellTakesNoNumber() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long fileId = attachPhoto(rowId);

        for (Object value : List.of(fileId, String.valueOf(fileId), "", toFileValue(fileId, "a", "b", true))) {
            Map<String, Object> values = Map.of("Photo", value);

            assertColumnRefused(
                () -> dataTableRowService.insertRow(productsId, values, ENVIRONMENT_ID), REFUSED_VALUE_MESSAGE);
            assertColumnRefused(
                () -> dataTableRowService.updateRow(productsId, rowId, values, ENVIRONMENT_ID), REFUSED_VALUE_MESSAGE);
            assertColumnRefused(
                () -> dataTableRowService.upsertRow(productsId, "e1", values, ENVIRONMENT_ID), REFUSED_VALUE_MESSAGE);
        }

        assertColumnRefused(
            () -> dataTableRowService.updateRows(
                productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
                Map.of("photo", fileId), ENVIRONMENT_ID),
            REFUSED_VALUE_MESSAGE);
        assertThatThrownBy(
            () -> dataTableRowService.insertRows(productsId, List.of(Map.of("photo", fileId)), ENVIRONMENT_ID))
                .hasMessage("Record 1: " + REFUSED_VALUE_MESSAGE + "; no record was inserted");
        assertThatThrownBy(
            () -> dataTableRowService.importCsv(productsId, "title,photo\nFig," + fileId + "\n", ENVIRONMENT_ID))
                .hasMessage("CSV line 2: " + REFUSED_VALUE_MESSAGE + "; no row was imported");

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID);

        assertThat(dataTableRows).hasSize(1);
        assertRow(dataTableRows.getFirst(), "Plum", toFileValue(fileId, "cat.png", "image/png", true), null);

        Map<String, Object> emptyValues = Collections.singletonMap("photo", null);

        assertRow(
            dataTableRowService.updateRow(productsId, rowId, emptyValues, ENVIRONMENT_ID), "Plum", null, null);
        assertThat(
            dataTableRowService.insertRow(productsId, emptyValues, ENVIRONMENT_ID)
                .values()).containsEntry("photo", null);
    }

    @Test
    void testColumnRenamedWhileColumnsAreReadTakesNoNumber() {
        DataTableFileColumnRepository renamingDataTableFileColumnRepository = mock(DataTableFileColumnRepository.class);

        doAnswer(invocation -> {
            List<DataTableFileColumn> dataTableFileColumns =
                dataTableFileColumnRepository.findAllByDataTableIdAndEnvironmentId(productsId, ENVIRONMENT_ID);

            dataTableService.renameColumn(productsId, "photo", "picture", ENVIRONMENT_ID);

            return dataTableFileColumns;
        }).when(renamingDataTableFileColumnRepository)
            .findAllByDataTableIdAndEnvironmentId(anyLong(), anyLong());

        DataTableRowService renamingDataTableRowService = createDataTableRowService(
            renamingDataTableFileColumnRepository, dataTableFileService);

        assertThatThrownBy(
            () -> renamingDataTableRowService.insertRow(productsId, Map.of("picture", 5), ENVIRONMENT_ID))
                .hasMessageStartingWith("Unknown column(s): picture");

        assertThat(dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID)).isEmpty();
    }

    private static void assertColumnRefused(ThrowingCallable throwingCallable, String message) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(DataTableColumnException.class)
            .hasMessage(message);
    }

    private static void assertRow(
        @Nullable DataTableRow dataTableRow, String title, @Nullable Map<String, Object> photo,
        @Nullable Map<String, Object> manual) {

        assertThat(dataTableRow).isNotNull();
        assertThat(dataTableRow.values()).containsExactlyInAnyOrderEntriesOf(toValues(title, photo, manual));
    }

    private long attachDefaultFile(String columnName) {
        long fileId = claimFile(productsId, columnName, "cat.png", "image/png", true);

        jdbcTemplate.execute(
            "ALTER TABLE " + getQuotedPhysicalName(productsId) + " ALTER COLUMN \"" + columnName + "\" SET DEFAULT " +
                fileId);

        return fileId;
    }

    private long attachFile(
        long dataTableId, long rowId, String columnName, String name, String mimeType, boolean picture) {

        long fileId = claimFile(dataTableId, columnName, name, mimeType, picture);

        jdbcTemplate.update(
            "UPDATE " + getQuotedPhysicalName(dataTableId) + " SET \"" + columnName + "\" = ? WHERE \"id\" = ?", fileId,
            rowId);

        return fileId;
    }

    private long attachPhoto(long rowId) {
        return attachFile(productsId, rowId, "photo", "cat.png", "image/png", true);
    }

    private long claimFile(long dataTableId, String columnName, String name, String mimeType, boolean picture) {
        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, ENVIRONMENT_ID, columnName, name, mimeType, picture, UPLOADED_BY, APP_INSTANCE_ID),
            CONTENT);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        Long fileId = transactionTemplate.execute(
            status -> dataTableFileService.claimUpload(
                new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID), dataTableId,
                ENVIRONMENT_ID, columnName));

        assertThat(fileId).isNotNull();

        return fileId;
    }

    private DataTableRowService createDataTableRowService(
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService) {

        return new DataTableRowServiceImpl(
            applicationEventPublisher, dataTableFileColumnRepository, dataTableFileService,
            dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
    }

    private long createTable(String name) {
        return dataTableService.createTable(
            WORKSPACE_ID, name, null, List.of(new ColumnSpec("title", ColumnType.STRING)), ENVIRONMENT_ID);
    }

    private void dropDefault(String columnName) {
        jdbcTemplate.execute(
            "ALTER TABLE " + getQuotedPhysicalName(productsId) + " ALTER COLUMN \"" + columnName + "\" DROP DEFAULT");
    }

    private List<Long> findRowIds(DataTableRowFilter dataTableRowFilter) {
        return dataTableRowService.findRows(
            productsId, toConditions(dataTableRowFilter), List.of(), 10, 0, ENVIRONMENT_ID)
            .stream()
            .map(DataTableRow::id)
            .toList();
    }

    private DataTableRow getEventRow(DataTableWebhookType dataTableWebhookType) {
        List<DataTableWebhookEvent> dataTableWebhookEvents = applicationEvents.stream(DataTableWebhookEvent.class)
            .toList();

        assertThat(dataTableWebhookEvents).hasSize(1);

        DataTableWebhookEvent dataTableWebhookEvent = dataTableWebhookEvents.getFirst();

        assertThat(dataTableWebhookEvent.getType()).isEqualTo(dataTableWebhookType);
        assertThat(dataTableWebhookEvent.getRows()).hasSize(1);

        applicationEvents.clear();

        return dataTableWebhookEvent.getRows()
            .getFirst();
    }

    private static String getQuotedPhysicalName(long dataTableId) {
        return "\"" + DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, dataTableId) + "\"";
    }

    private long insertRow(long dataTableId, String title, @Nullable String externalId) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            dataTableId, Map.of("title", title), externalId, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private void summarize(List<GroupColumn> groupColumns, Measure measure) {
        dataTableRowService.summarizeRows(
            productsId, DataTableRowConditions.matchAll(),
            new DataTableRowSummary(groupColumns, List.of(measure), List.of(), 10, ZoneOffset.UTC),
            Duration.ofSeconds(10), ENVIRONMENT_ID);
    }

    private static DataTableRowConditions toConditions(DataTableRowFilter dataTableRowFilter) {
        return DataTableRowConditions.anyOf(List.of(List.of(dataTableRowFilter)));
    }

    private static Map<String, Object> toFileValue(long id, String name, String type, boolean picture) {
        return Map.of("id", id, "name", name, "size", (long) CONTENT.length, "type", type, "isPicture", picture);
    }

    private static Map<String, Object> toValues(
        String title, @Nullable Map<String, Object> photo, @Nullable Map<String, Object> manual) {

        Map<String, Object> values = new HashMap<>();

        values.put("title", title);
        values.put("photo", photo);
        values.put("manual", manual);

        return values;
    }
}
