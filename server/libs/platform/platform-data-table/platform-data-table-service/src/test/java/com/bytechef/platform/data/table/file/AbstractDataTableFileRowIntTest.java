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
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.config.RecordingMessageBroker;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileColumn;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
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
import com.bytechef.platform.data.table.execution.domain.ExternalIdPatch;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableRowServiceImpl;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.BadSqlGrammarException;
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
    static final long ENVIRONMENT_ID = 0;
    private static final String REFUSED_FILE_MESSAGE = "Column 'photo' accepts no files here";
    private static final String REFUSED_INSERT_MESSAGE = "Column 'photo' accepts only an uploaded file or nothing";
    private static final String REFUSED_UPDATE_MESSAGE =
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
    DataTableFileService dataTableFileService;

    @Autowired
    private DataTableLinkColumnRepository dataTableLinkColumnRepository;

    @Autowired
    private DataTableRepository dataTableRepository;

    @Autowired
    DataTableRowService dataTableRowService;

    @Autowired
    DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private RecordingMessageBroker recordingMessageBroker;

    long ordersId;
    long productsId;
    TransactionTemplate transactionTemplate;

    abstract Integer countBlockedSessions();

    @BeforeEach
    void beforeEach() {
        transactionTemplate = new TransactionTemplate(platformTransactionManager);

        DataTableIntTestUtils.dropAll(jdbcTemplate);

        productsId = createTable("products");

        dataTableService.addColumn(productsId, new ColumnSpec("photo", ColumnType.FILE), ENVIRONMENT_ID);
        dataTableService.addColumn(productsId, new ColumnSpec("manual", ColumnType.FILE), ENVIRONMENT_ID);

        ordersId = createTable("orders");

        dataTableService.addColumn(
            ordersId,
            new ColumnSpec("product", ColumnType.LINK, new LinkSpec(productsId, LinkDeleteRule.CLEAR, "title")),
            ENVIRONMENT_ID);

        dataTableService.addColumn(ordersId, new ColumnSpec("receipt", ColumnType.FILE), ENVIRONMENT_ID);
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
            .extracting(DataTableRow::values)
            .allSatisfy(values -> assertThat(values.get("photo")).isInstanceOf(Map.class));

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
    void testFileReplacedDuringAReadShowsTheNewFile(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);
        long otherRowId = insertRow(productsId, "Pear", null);

        attachPhoto(rowId);

        long otherFileId = attachPhoto(otherRowId);
        long manualFileId = attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false);
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> dataTableRowService.updateRow(
                productsId, rowId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID),
            Set.of(otherFileId, manualFileId), 2);

        assertThat(dataTableRows).hasSize(2);
        assertRow(
            dataTableRows.getFirst(), "Plum",
            toFileValue(getUploadedFileId(dataTableFileUpload), "cat.png", "image/png", true),
            toFileValue(manualFileId, "manual.pdf", "application/pdf", false));
        assertRow(dataTableRows.getLast(), "Pear", toFileValue(otherFileId, "cat.png", "image/png", true), null);
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist");
    }

    @Test
    void testFileReplacedDuringAReadShowsTheNewFileWhileTheRowMatches() {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        List<DataTableRow> dataTableRows = findRowsWhile(
            toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
            () -> dataTableRowService.updateRow(
                productsId, rowId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID),
            Set.of(), 2);

        assertThat(dataTableRows).singleElement()
            .satisfies(
                dataTableRow -> assertRow(
                    dataTableRow, "Plum",
                    toFileValue(getUploadedFileId(dataTableFileUpload), "cat.png", "image/png", true), null));
    }

    @Test
    void testFileReplacedDuringAReadGivesNullOnceTheRowNoLongerMatches(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        List<DataTableRow> dataTableRows = findRowsWhile(
            toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
            () -> dataTableRowService.updateRow(
                productsId, rowId, Map.of("title", "Pear", "photo", dataTableFileUpload), ENVIRONMENT_ID),
            Set.of(), 1);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist");
    }

    @Test
    void testOnlyRowsWithAMissingFileAreReadAgainForSeveralConditionGroups() {
        long firstRowId = insertRow(productsId, "Plum", null);
        long secondRowId = insertRow(productsId, "Pear", null);
        long changedRowId = insertRow(productsId, "Fig", null);

        long firstFileId = attachPhoto(firstRowId);
        long secondFileId = attachPhoto(secondRowId);

        attachPhoto(changedRowId);

        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        DataTableRowConditions conditions = DataTableRowConditions.anyOf(
            List.of(
                List.of(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
                List.of(new DataTableRowFilter("title", Operation.IN, List.of("Pear", "Fig")))));

        List<DataTableRow> dataTableRows = findRowsWhile(
            conditions,
            () -> dataTableRowService.updateRow(
                productsId, changedRowId, Map.of("title", "Kiwi", "photo", dataTableFileUpload), ENVIRONMENT_ID),
            Set.of(firstFileId, secondFileId), 1);

        assertThat(dataTableRows).hasSize(3);
        assertRow(dataTableRows.getFirst(), "Plum", toFileValue(firstFileId, "cat.png", "image/png", true), null);
        assertRow(dataTableRows.get(1), "Pear", toFileValue(secondFileId, "cat.png", "image/png", true), null);
        assertRow(dataTableRows.getLast(), "Fig", null, null);
    }

    @Test
    void testFileClearedDuringAReadGivesNull(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        Map<String, Object> values = new HashMap<>();

        values.put("photo", null);

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> dataTableRowService.updateRow(productsId, rowId, values, ENVIRONMENT_ID), Set.of(), 1);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist");
    }

    @Test
    void testRowDeletedDuringAReadGivesNull(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID), Set.of(), 1);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist");
    }

    @Test
    void testColumnRemovedDuringAReadGivesNull(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> dataTableService.removeColumn(productsId, "photo", ENVIRONMENT_ID), Set.of(), 1);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist")
            .containsPattern(
                "WARN.*A column of data table " + productsId + " in environment " + ENVIRONMENT_ID +
                    " was removed while its rows were read again: " + BadSqlGrammarException.class.getName() +
                    " \\(SQL state [0-9A-Z]{5}\\)");
    }

    @Test
    void testColumnOfAConditionRemovedDuringAReadIsReportedWithoutItsValue(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        List<DataTableRow> dataTableRows = findRowsWhile(
            toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
            () -> dataTableService.removeColumn(productsId, "title", ENVIRONMENT_ID), Set.of(), 1);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));

        String output = capturedOutput.getAll();

        assertThat(output.lines()
            .filter(line -> line.contains("was removed while its rows were read again")))
                .singleElement()
                .asString()
                .contains("WARN", BadSqlGrammarException.class.getName())
                .doesNotContain("Plum", "SELECT");
    }

    @Test
    void testFileReplacedTwiceDuringAReadGivesNull(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);

        attachPhoto(rowId);

        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> {
                dataTableRowService.updateRow(
                    productsId, rowId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID);

                jdbcTemplate.update(
                    "DELETE FROM data_table_file WHERE id = ?", getUploadedFileId(dataTableFileUpload));
            },
            Set.of(), 2);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).doesNotContain("that do not exist");
    }

    @Test
    void testFileThatStaysMissingIsReadTwiceAndReported(CapturedOutput capturedOutput) {
        long rowId = insertRow(productsId, "Plum", null);
        long fileId = attachPhoto(rowId);

        List<DataTableRow> dataTableRows = listRowsWhile(
            () -> jdbcTemplate.update("DELETE FROM data_table_file WHERE id = ?", fileId), Set.of(), 2);

        assertThat(dataTableRows).singleElement()
            .satisfies(dataTableRow -> assertRow(dataTableRow, "Plum", null, null));
        assertThat(capturedOutput.getAll()).containsOnlyOnce(
            "Column 'photo' of data table " + productsId + " in environment " + ENVIRONMENT_ID +
                " names 1 file(s) that do not exist");
    }

    @Test
    void testCellTakesNoNumber() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long fileId = attachPhoto(rowId);

        for (Object value : List.of(fileId, String.valueOf(fileId), "", toFileValue(fileId, "a", "b", true))) {
            Map<String, Object> values = Map.of("Photo", value);

            assertColumnRefused(
                () -> dataTableRowService.insertRow(productsId, values, ENVIRONMENT_ID), REFUSED_INSERT_MESSAGE);
            assertColumnRefused(
                () -> dataTableRowService.upsertRow(productsId, "e1", values, ENVIRONMENT_ID), REFUSED_FILE_MESSAGE);
        }

        assertColumnRefused(
            () -> dataTableRowService.updateRows(
                productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")),
                Map.of("photo", fileId), ENVIRONMENT_ID),
            REFUSED_FILE_MESSAGE);
        assertThatThrownBy(
            () -> dataTableRowService.insertRows(productsId, List.of(Map.of("photo", fileId)), ENVIRONMENT_ID))
                .hasMessage("Record 1: " + REFUSED_FILE_MESSAGE + "; no record was inserted");

        List<DataTableRow> dataTableRows = dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID);

        assertThat(dataTableRows).hasSize(1);
        assertRow(dataTableRows.getFirst(), "Plum", toFileValue(fileId, "cat.png", "image/png", true), null);
        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);

        Map<String, Object> emptyValues = Collections.singletonMap("photo", null);

        DataTableRow insertedDataTableRow = dataTableRowService.insertRow(productsId, emptyValues, ENVIRONMENT_ID);

        assertThat(insertedDataTableRow.values()).containsEntry("photo", null);

        assertThat(dataTableRowService.insertRows(productsId, List.of(emptyValues), ENVIRONMENT_ID))
            .singleElement()
            .extracting(DataTableRow::values, InstanceOfAssertFactories.map(String.class, Object.class))
            .containsEntry("photo", null);
    }

    @Test
    void testInsertReplaceAndClearFile() {
        Map<String, Object> values = Map.of(
            "title", "Plum", "Photo", storeUpload(productsId, "photo"), "manual", storeUpload(productsId, "manual"));

        DataTableRow insertedRow = dataTableRowService.insertRow(productsId, values, ENVIRONMENT_ID);

        long photoFileId = getFileId(insertedRow, "photo");
        long manualFileId = getFileId(insertedRow, "manual");

        Map<String, Object> photo = toFileValue(photoFileId, "cat.png", "image/png", true);
        Map<String, Object> manual = toFileValue(manualFileId, "cat.png", "image/png", true);

        assertRow(insertedRow, "Plum", photo, manual);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Plum", photo, manual);
        assertRow(dataTableRowService.getRow(productsId, insertedRow.id(), ENVIRONMENT_ID), "Plum", photo, manual);
        assertThat(getFileState(photoFileId)).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(getFileState(manualFileId)).isEqualTo(DataTableFileState.ATTACHED);

        DataTableRow replacedRow = dataTableRowService.updateRow(
            productsId, insertedRow.id(), Map.of("photo", storeUpload(productsId, "photo")), ENVIRONMENT_ID);

        long secondPhotoFileId = getFileId(replacedRow, "photo");

        Map<String, Object> secondPhoto = toFileValue(secondPhotoFileId, "cat.png", "image/png", true);

        assertThat(secondPhotoFileId).isNotEqualTo(photoFileId);
        assertRow(replacedRow, "Plum", secondPhoto, manual);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Plum", secondPhoto, manual);

        awaitFilesGone(photoFileId);

        assertThat(getFileState(secondPhotoFileId)).isEqualTo(DataTableFileState.ATTACHED);

        DataTableRow clearedRow = dataTableRowService.updateRow(
            productsId, insertedRow.id(), Collections.singletonMap("PHOTO", null), ENVIRONMENT_ID);

        assertRow(clearedRow, "Plum", null, manual);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Plum", null, manual);

        awaitFilesGone(secondPhotoFileId);

        assertRow(dataTableRowService.getRow(productsId, insertedRow.id(), ENVIRONMENT_ID), "Plum", null, manual);
        assertThat(getFileState(manualFileId)).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testUploadsAreClaimedInTheOrderOfTheColumns() {
        DataTableFileService recordingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        DataTableRowService recordingDataTableRowService = createDataTableRowService(
            dataTableFileColumnRepository, recordingDataTableFileService);

        Map<String, Object> insertedValues = createManualAndPhotoUploads();
        Map<String, Object> updatedValues = createManualAndPhotoUploads();

        transactionTemplate.executeWithoutResult(status -> {
            DataTableRow dataTableRow = recordingDataTableRowService.insertRow(
                productsId, insertedValues, ENVIRONMENT_ID);

            recordingDataTableRowService.updateRow(productsId, dataTableRow.id(), updatedValues, ENVIRONMENT_ID);
        });

        InOrder inOrder = inOrder(recordingDataTableFileService);

        for (Map<String, Object> values : List.of(insertedValues, updatedValues)) {
            for (String columnName : List.of("photo", "manual")) {
                inOrder.verify(recordingDataTableFileService)
                    .claimUpload(
                        (DataTableFileUpload) values.get(columnName), productsId, ENVIRONMENT_ID, columnName);
            }
        }

        inOrder.verify(recordingDataTableFileService)
            .markFilesDeleted(eq(productsId), eq(ENVIRONMENT_ID), argThat(ids -> ids.size() == 2));
    }

    @Test
    void testUpdateKeepsFile() {
        long rowId = insertRow(productsId, "Plum", null);
        long fileId = attachPhoto(rowId);

        Map<String, Object> photo = toFileValue(fileId, "cat.png", "image/png", true);

        Map<String, Object> photoWithTextId = new HashMap<>(photo);

        photoWithTextId.put("id", String.valueOf(fileId));

        List<Object> keptValues = List.of(
            fileId, Math.toIntExact(fileId), BigDecimal.valueOf(fileId), String.valueOf(fileId), photo,
            photoWithTextId);

        for (Object keptValue : keptValues) {
            assertRow(
                dataTableRowService.updateRow(
                    productsId, rowId, Map.of("title", "Pear", "Photo", keptValue), ENVIRONMENT_ID),
                "Pear", photo, null);
            assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
        }

        assertRow(
            dataTableRowService.updateRow(productsId, rowId, Map.of("title", "Fig"), ENVIRONMENT_ID), "Fig", photo,
            null);
        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testUpdateWithAnotherFileIsRefused() {
        long rowId = insertRow(productsId, "Plum", null);
        long emptyRowId = insertRow(productsId, "Pear", null);
        long fileId = attachPhoto(rowId);
        long manualFileId = attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false);
        long otherFileId = attachPhoto(insertRow(productsId, "Fig", null));
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");
        long waitingFileId = getUploadedFileId(dataTableFileUpload);

        applicationEvents.clear();

        List<Object> refusedValues = List.of(
            otherFileId, String.valueOf(otherFileId), toFileValue(otherFileId, "cat.png", "image/png", true),
            manualFileId, waitingFileId, Long.MAX_VALUE, fileId + 0.5, "", " ", "abc", true, List.of(fileId),
            Map.of("name", "cat.png"), dataTableFileUpload.uploadId());

        for (Object refusedValue : refusedValues) {
            Map<String, Object> values = Map.of("title", "changed", "photo", refusedValue);

            assertColumnRefused(
                () -> dataTableRowService.updateRow(productsId, rowId, values, ENVIRONMENT_ID), REFUSED_UPDATE_MESSAGE);
            assertColumnRefused(
                () -> dataTableRowService.updateRow(productsId, emptyRowId, values, ENVIRONMENT_ID),
                REFUSED_UPDATE_MESSAGE);
        }

        assertThatThrownBy(
            () -> dataTableRowService.updateRow(
                productsId, Long.MAX_VALUE, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID))
                    .isExactlyInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Row not found: id=" + Long.MAX_VALUE);

        assertThat(applicationEvents.stream(DataTableWebhookEvent.class)).isEmpty();
        assertRow(
            dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Plum",
            toFileValue(fileId, "cat.png", "image/png", true),
            toFileValue(manualFileId, "manual.pdf", "application/pdf", false));
        assertRow(dataTableRowService.getRow(productsId, emptyRowId, ENVIRONMENT_ID), "Pear", null, null);
        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(getFileState(otherFileId)).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(getFileState(waitingFileId)).isEqualTo(DataTableFileState.WAITING);
    }

    @Test
    void testUploadUsedInTwoTransactions() {
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
        List<CompletableFuture<DataTableRow>> completableFutures = new ArrayList<>();

        for (String title : List.of("Plum", "Pear")) {
            completableFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    cyclicBarrier.await(30, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }

                return dataTableRowService.insertRow(
                    productsId, Map.of("title", title, "photo", dataTableFileUpload), ENVIRONMENT_ID);
            }));
        }

        List<Throwable> throwables = new ArrayList<>();
        List<DataTableRow> insertedRows = new ArrayList<>();

        for (CompletableFuture<DataTableRow> completableFuture : completableFutures) {
            try {
                insertedRows.add(completableFuture.join());
            } catch (CompletionException completionException) {
                throwables.add(completionException.getCause());
            }
        }

        assertThat(throwables).singleElement()
            .satisfies(AbstractDataTableFileRowIntTest::assertUploadNotFound);
        assertThat(insertedRows).hasSize(1);
        assertThat(dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID)).isEqualTo(insertedRows);
        assertThat(getFileState(getFileId(insertedRows.getFirst(), "photo"))).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testFailedSaveGivesTheUploadBack() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long otherRowId = insertRow(productsId, "Pear", "e2");
        long fileId = attachPhoto(rowId);

        DataTableFileUpload photoUpload = storeUpload(productsId, "photo");
        DataTableFileUpload receiptUpload = storeUpload(ordersId, "receipt");

        Map<String, Object> photoValues = Map.of("photo", photoUpload);

        assertErrorType(
            () -> dataTableRowService.insertRow(productsId, photoValues, "e1", ENVIRONMENT_ID),
            DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT);
        assertErrorType(
            () -> dataTableRowService.updateRow(
                productsId, rowId, photoValues, new ExternalIdPatch("e2"), ENVIRONMENT_ID),
            DataTableErrorType.ROW_EXTERNAL_ID_CONFLICT);
        assertErrorType(
            () -> dataTableRowService.insertRow(
                ordersId, Map.of("receipt", receiptUpload, "product", Long.MAX_VALUE), ENVIRONMENT_ID),
            DataTableErrorType.LINKED_ROW_NOT_FOUND);

        assertThat(getFileState(getUploadedFileId(photoUpload))).isEqualTo(DataTableFileState.WAITING);
        assertThat(getFileState(getUploadedFileId(receiptUpload))).isEqualTo(DataTableFileState.WAITING);
        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
        assertThat(dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID))
            .extracting(DataTableRow::id)
            .containsExactly(rowId, otherRowId);
        assertThat(dataTableRowService.listRows(ordersId, 10, 0, ENVIRONMENT_ID)).isEmpty();

        DataTableRow productRow = dataTableRowService.insertRow(productsId, photoValues, "e3", ENVIRONMENT_ID);
        DataTableRow orderRow = dataTableRowService.insertRow(
            ordersId, Map.of("receipt", receiptUpload, "product", rowId), ENVIRONMENT_ID);

        assertThat(getFileId(productRow, "photo")).isEqualTo(getUploadedFileId(photoUpload));
        assertThat(getFileId(orderRow, "receipt")).isEqualTo(getUploadedFileId(receiptUpload));
    }

    @Test
    void testUploadInOtherWritesIsRefused() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long fileId = attachPhoto(rowId);
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        Map<String, Object> values = Map.of("title", "changed", "photo", dataTableFileUpload);

        assertColumnRefused(
            () -> dataTableRowService.upsertRow(productsId, "e1", values, ENVIRONMENT_ID), REFUSED_FILE_MESSAGE);
        assertColumnRefused(
            () -> dataTableRowService.upsertRow(productsId, "e2", values, ENVIRONMENT_ID), REFUSED_FILE_MESSAGE);
        assertColumnRefused(
            () -> dataTableRowService.updateRows(
                productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Plum")), values,
                ENVIRONMENT_ID),
            REFUSED_FILE_MESSAGE);

        String recordMessage = "Record 1: " + REFUSED_FILE_MESSAGE + "; no record was inserted";

        assertThatThrownBy(() -> dataTableRowService.insertRows(productsId, List.of(values), ENVIRONMENT_ID))
            .hasMessage(recordMessage);

        for (CreateStrategy createStrategy : CreateStrategy.values()) {
            assertThatThrownBy(
                () -> dataTableRowService.insertRows(
                    productsId, List.of(new NewRow(values, "e1")), createStrategy, ENVIRONMENT_ID))
                        .hasMessage(recordMessage);
        }

        assertThat(dataTableRowService.listRows(productsId, 10, 0, ENVIRONMENT_ID)).singleElement()
            .satisfies(
                dataTableRow -> assertRow(
                    dataTableRow, "Plum", toFileValue(fileId, "cat.png", "image/png", true), null));
        assertThat(getFileState(getUploadedFileId(dataTableFileUpload))).isEqualTo(DataTableFileState.WAITING);
    }

    @Test
    void testUpsertClearsOrKeepsFile() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long photoFileId = attachPhoto(rowId);
        long manualFileId = attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false);

        Map<String, Object> photo = toFileValue(photoFileId, "cat.png", "image/png", true);
        Map<String, Object> manual = toFileValue(manualFileId, "manual.pdf", "application/pdf", false);

        applicationEvents.clear();

        assertRow(
            dataTableRowService.upsertRow(productsId, "e1", Map.of("title", "Pear"), ENVIRONMENT_ID)
                .row(),
            "Pear", photo, manual);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Pear", photo, manual);

        Map<String, Object> emptyPhotoValues = Collections.singletonMap("Photo", null);

        UpsertResult clearedUpsertResult = dataTableRowService.upsertRow(
            productsId, "e1", emptyPhotoValues, ENVIRONMENT_ID);

        assertThat(clearedUpsertResult.created()).isFalse();
        assertRow(clearedUpsertResult.row(), "Pear", null, manual);
        assertRow(getEventRow(DataTableWebhookType.RECORD_UPDATED), "Pear", null, manual);
        assertRow(dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Pear", null, manual);

        awaitFilesGone(photoFileId);

        assertThat(getFileState(manualFileId)).isEqualTo(DataTableFileState.ATTACHED);

        UpsertResult createdUpsertResult = dataTableRowService.upsertRow(
            productsId, "e2", toValues("Fig", null, null), ENVIRONMENT_ID);

        assertThat(createdUpsertResult.created()).isTrue();
        assertRow(createdUpsertResult.row(), "Fig", null, null);
        assertRow(getEventRow(DataTableWebhookType.RECORD_CREATED), "Fig", null, null);
    }

    @Test
    void testUpsertOfManyRowsClearsFilesAtOnce() {
        List<Long> rowIds = new ArrayList<>();
        List<Long> photoFileIds = new ArrayList<>();
        List<Long> manualFileIds = new ArrayList<>();

        for (int index = 1; index <= 3; index++) {
            long rowId = insertRow(productsId, "row " + index, "e" + index);

            rowIds.add(rowId);
            photoFileIds.add(attachPhoto(rowId));
            manualFileIds.add(attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false));
        }

        applicationEvents.clear();

        DataTableFileService recordingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        DataTableRowService recordingDataTableRowService = createDataTableRowService(
            dataTableFileColumnRepository, recordingDataTableFileService);

        Map<String, Object> emptyPhotoValues = Collections.singletonMap("photo", null);

        List<NewRow> newRows = List.of(
            new NewRow(emptyPhotoValues, "e1"), new NewRow(Collections.singletonMap("manual", null), "e2"),
            new NewRow(Map.of("title", "changed"), "e3"), new NewRow(toValues("new", null, null), "e4"),
            new NewRow(Map.of("title", "last"), "e1"));

        List<DataTableRow> dataTableRows = transactionTemplate.execute(
            status -> recordingDataTableRowService.insertRows(
                productsId, newRows, CreateStrategy.UPSERT, ENVIRONMENT_ID));

        List<Map<String, Object>> photos = photoFileIds.stream()
            .map(fileId -> toFileValue(fileId, "cat.png", "image/png", true))
            .toList();
        List<Map<String, Object>> manuals = manualFileIds.stream()
            .map(fileId -> toFileValue(fileId, "manual.pdf", "application/pdf", false))
            .toList();

        assertThat(dataTableRows).hasSize(5);
        assertRow(dataTableRows.getFirst(), "row 1", null, manuals.getFirst());
        assertRow(dataTableRows.get(1), "row 2", photos.get(1), null);
        assertRow(dataTableRows.get(2), "changed", photos.getLast(), manuals.getLast());
        assertRow(dataTableRows.get(3), "new", null, null);
        assertRow(dataTableRows.getLast(), "last", null, manuals.getFirst());

        List<Long> clearedFileIds = List.of(photoFileIds.getFirst(), manualFileIds.get(1));

        verify(recordingDataTableFileService).markFilesDeleted(
            eq(productsId), eq(ENVIRONMENT_ID),
            argThat(ids -> ids.size() == 2 && ids.containsAll(clearedFileIds)));

        List<DataTableWebhookEvent> dataTableWebhookEvents = applicationEvents.stream(DataTableWebhookEvent.class)
            .toList();

        assertThat(dataTableWebhookEvents)
            .extracting(DataTableWebhookEvent::getType)
            .containsExactly(DataTableWebhookType.RECORD_CREATED, DataTableWebhookType.RECORD_UPDATED);
        assertThat(dataTableWebhookEvents)
            .flatExtracting(DataTableWebhookEvent::getRows)
            .extracting(DataTableRow::id, DataTableRow::values)
            .containsExactlyElementsOf(
                Stream.of(3, 0, 1, 2, 4)
                    .map(dataTableRows::get)
                    .map(dataTableRow -> tuple(dataTableRow.id(), dataTableRow.values()))
                    .toList());

        awaitFilesGone(photoFileIds.getFirst(), manualFileIds.get(1));

        assertThat(getAttachedFileIds()).containsExactlyInAnyOrder(
            photoFileIds.get(1), photoFileIds.getLast(), manualFileIds.getFirst(), manualFileIds.getLast());
        assertRow(
            dataTableRowService.getRow(productsId, rowIds.getFirst(), ENVIRONMENT_ID), "last", null,
            manuals.getFirst());
        assertRow(
            dataTableRowService.getRow(productsId, rowIds.get(1), ENVIRONMENT_ID), "row 2", photos.get(1), null);
    }

    @Test
    void testUpdateRowsKeepsFiles() {
        long rowId = insertRow(productsId, "Plum", null);
        long fileId = attachPhoto(rowId);

        DataTableRowConditions conditions = toConditions(
            new DataTableRowFilter("title", Operation.STARTS_WITH, "P"));

        for (String emptyValue : Arrays.asList(null, "", " ")) {
            assertThatThrownBy(
                () -> dataTableRowService.updateRows(
                    productsId, conditions, Collections.singletonMap("photo", emptyValue), ENVIRONMENT_ID))
                        .isExactlyInstanceOf(IllegalArgumentException.class)
                        .hasMessage(
                            "Value for column 'photo' is empty; updating rows by conditions does not clear columns, " +
                                "use Update Record to clear a column of a single record");
        }

        for (Object value : List.of(fileId, "abc", toFileValue(fileId, "cat.png", "image/png", true))) {
            assertColumnRefused(
                () -> dataTableRowService.updateRows(productsId, conditions, Map.of("photo", value), ENVIRONMENT_ID),
                REFUSED_FILE_MESSAGE);
        }

        List<DataTableRow> updatedRows = dataTableRowService.updateRows(
            productsId, conditions, Map.of("title", "Pear"), ENVIRONMENT_ID);

        assertThat(updatedRows).hasSize(1);
        assertRow(updatedRows.getFirst(), "Pear", toFileValue(fileId, "cat.png", "image/png", true), null);
        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
    }

    @Test
    void testDeletesRemoveFiles() {
        long rowId = insertRow(productsId, "Plum", null);
        long photoFileId = attachPhoto(rowId);
        long manualFileId = attachFile(productsId, rowId, "manual", "manual.pdf", "application/pdf", false);
        long firstFigFileId = attachPhoto(insertRow(productsId, "Fig", null));
        long secondFigFileId = attachPhoto(insertRow(productsId, "Fig", null));
        long lastFileId = attachPhoto(insertRow(productsId, "Pear", null));

        assertThat(dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID)).isTrue();

        awaitFilesGone(photoFileId, manualFileId);

        assertThat(getAttachedFileIds()).containsExactlyInAnyOrder(firstFigFileId, secondFigFileId, lastFileId);
        assertThat(dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID)).isFalse();

        dataTableRowService.deleteRows(
            productsId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "Fig")), ENVIRONMENT_ID);

        awaitFilesGone(firstFigFileId, secondFigFileId);

        assertThat(getAttachedFileIds()).containsExactly(lastFileId);

        dataTableRowService.deleteAllRows(productsId, ENVIRONMENT_ID);

        awaitFilesGone(lastFileId);
    }

    @Test
    void testDeleteMarksItsFilesAtOnce() {
        List<Long> fileIds = new ArrayList<>();

        for (int index = 0; index < 3; index++) {
            fileIds.add(attachPhoto(insertRow(productsId, "row " + index, null)));
        }

        DataTableFileService recordingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        DataTableRowService recordingDataTableRowService = createDataTableRowService(
            dataTableFileColumnRepository, recordingDataTableFileService);

        transactionTemplate.executeWithoutResult(
            status -> recordingDataTableRowService.deleteAllRows(productsId, ENVIRONMENT_ID));

        verify(recordingDataTableFileService).markFilesDeleted(
            eq(productsId), eq(ENVIRONMENT_ID), argThat(ids -> ids.size() == 3 && ids.containsAll(fileIds)));
    }

    @Test
    void testBlockedDeleteKeepsFile() {
        dataTableService.changeLinkColumn(
            ordersId, "product", new LinkSpec(productsId, LinkDeleteRule.BLOCK, "title"), ENVIRONMENT_ID);

        long rowId = insertRow(productsId, "Plum", null);
        long fileId = attachPhoto(rowId);

        dataTableRowService.insertRow(ordersId, Map.of("product", rowId), ENVIRONMENT_ID);

        assertErrorType(
            () -> dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID),
            DataTableErrorType.ROW_STILL_LINKED);
        assertErrorType(
            () -> dataTableRowService.deleteAllRows(productsId, ENVIRONMENT_ID), DataTableErrorType.ROW_STILL_LINKED);

        assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
        assertRow(
            dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Plum",
            toFileValue(fileId, "cat.png", "image/png", true), null);
    }

    @Test
    void testRolledBackWritesChangeNoFile() {
        long rowId = insertRow(productsId, "Plum", "e1");
        long fileId = attachPhoto(rowId);
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        List<Runnable> writes = List.of(
            () -> dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID),
            () -> dataTableRowService.deleteAllRows(productsId, ENVIRONMENT_ID),
            () -> dataTableRowService.updateRow(
                productsId, rowId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID),
            () -> dataTableRowService.upsertRow(
                productsId, "e1", Collections.singletonMap("photo", null), ENVIRONMENT_ID));

        for (Runnable write : writes) {
            transactionTemplate.executeWithoutResult(status -> {
                write.run();

                assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.DELETED);

                status.setRollbackOnly();
            });

            assertRow(
                dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Plum",
                toFileValue(fileId, "cat.png", "image/png", true), null);
            assertThat(getFileState(fileId)).isEqualTo(DataTableFileState.ATTACHED);
            assertThat(getFileState(getUploadedFileId(dataTableFileUpload))).isEqualTo(DataTableFileState.WAITING);
        }
    }

    @Test
    void testFileSavedWhileItsRowIsDeletedIsRemoved() {
        long rowId = insertRow(productsId, "Plum", null);
        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");
        long fileId = getUploadedFileId(dataTableFileUpload);

        CompletableFuture<Boolean> deletion = transactionTemplate.execute(status -> {
            dataTableRowService.updateRow(productsId, rowId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID);

            CompletableFuture<Boolean> completableFuture = CompletableFuture.supplyAsync(
                () -> dataTableRowService.deleteRow(productsId, rowId, ENVIRONMENT_ID));

            await().pollInterval(Duration.ofMillis(20))
                .untilAsserted(() -> assertThat(countBlockedSessions()).isPositive());

            return completableFuture;
        });

        assertThat(deletion).succeedsWithin(Duration.ofSeconds(30))
            .isEqualTo(true);

        awaitFilesGone(fileId);
    }

    @Test
    void testFileReplacedTwiceAtOnceLeavesOneFile() {
        long rowId = insertRow(productsId, "Plum", null);
        long fileId = attachPhoto(rowId);
        DataTableFileUpload firstUpload = storeUpload(productsId, "photo");
        DataTableFileUpload secondUpload = storeUpload(productsId, "photo");

        CompletableFuture<DataTableRow> secondUpdate = transactionTemplate.execute(status -> {
            dataTableRowService.updateRow(productsId, rowId, Map.of("photo", firstUpload), ENVIRONMENT_ID);

            CompletableFuture<DataTableRow> completableFuture = CompletableFuture.supplyAsync(
                () -> dataTableRowService.updateRow(
                    productsId, rowId, Map.of("photo", secondUpload), ENVIRONMENT_ID));

            await().pollInterval(Duration.ofMillis(20))
                .untilAsserted(() -> assertThat(countBlockedSessions()).isPositive());

            return completableFuture;
        });

        assertThat(secondUpdate).succeedsWithin(Duration.ofSeconds(30));

        long secondFileId = getUploadedFileId(secondUpload);

        assertRow(
            dataTableRowService.getRow(productsId, rowId, ENVIRONMENT_ID), "Plum",
            toFileValue(secondFileId, "cat.png", "image/png", true), null);
        assertThat(getAttachedFileIds()).containsExactly(secondFileId);

        awaitFilesGone(fileId);
    }

    @Test
    void testUploadInAnotherColumnIsRefused() {
        Map<String, ColumnType> columnTypes = Map.of(
            "amount", ColumnType.NUMBER, "pieces", ColumnType.INTEGER, "active", ColumnType.BOOLEAN, "day",
            ColumnType.DATE);

        columnTypes.forEach(
            (columnName, columnType) -> dataTableService.addColumn(
                ordersId, new ColumnSpec(columnName, columnType), ENVIRONMENT_ID));

        long rowId = insertRow(ordersId, "order", "e1");
        DataTableFileUpload dataTableFileUpload = storeUpload(ordersId, "receipt");

        for (String columnName : List.of("title", "amount", "pieces", "active", "day", "product")) {
            Map<String, Object> values = Map.of(columnName, dataTableFileUpload);
            String message = "Column '%s' does not accept a file".formatted(columnName);

            assertColumnRefused(() -> dataTableRowService.insertRow(ordersId, values, ENVIRONMENT_ID), message);
            assertColumnRefused(
                () -> dataTableRowService.updateRow(ordersId, rowId, values, ENVIRONMENT_ID), message);
            assertColumnRefused(
                () -> dataTableRowService.updateRows(
                    ordersId, toConditions(new DataTableRowFilter("title", Operation.EQUALS, "order")), values,
                    ENVIRONMENT_ID),
                message);
            assertColumnRefused(
                () -> dataTableRowService.upsertRow(ordersId, "e1", values, ENVIRONMENT_ID), message);
            assertThatThrownBy(() -> dataTableRowService.insertRows(ordersId, List.of(values), ENVIRONMENT_ID))
                .hasMessage("Record 1: " + message + "; no record was inserted");
        }

        assertThat(dataTableRowService.listRows(ordersId, 10, 0, ENVIRONMENT_ID)).singleElement()
            .satisfies(dataTableRow -> assertThat(dataTableRow.values()).containsEntry("title", "order"));
        assertThat(getFileState(getUploadedFileId(dataTableFileUpload))).isEqualTo(DataTableFileState.WAITING);
    }

    @Test
    void testWebhooksLeaveAfterTheCommit() {
        String workflowExecutionId = String.valueOf(
            WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger"));

        dataTableWebhookService.addWebhook(
            productsId, workflowExecutionId, "http://localhost:9555/webhooks/" + workflowExecutionId,
            DataTableWebhookType.RECORD_CREATED, ENVIRONMENT_ID);

        DataTableFileUpload dataTableFileUpload = storeUpload(productsId, "photo");

        recordingMessageBroker.clear();

        transactionTemplate.executeWithoutResult(status -> {
            dataTableRowService.insertRow(productsId, Map.of("photo", dataTableFileUpload), ENVIRONMENT_ID);

            assertThat(recordingMessageBroker.messages()).isEmpty();
        });

        assertThat(recordingMessageBroker.messages()).hasSize(1);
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

    private static void assertErrorType(ThrowingCallable throwingCallable, DataTableErrorType dataTableErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(DataTableException.class)
            .extracting(throwable -> ((DataTableException) throwable).getErrorType())
            .isEqualTo(dataTableErrorType);
    }

    private static void assertRow(
        @Nullable DataTableRow dataTableRow, String title, @Nullable Map<String, Object> photo,
        @Nullable Map<String, Object> manual) {

        assertThat(dataTableRow).isNotNull();
        assertThat(dataTableRow.values()).containsExactlyInAnyOrderEntriesOf(toValues(title, photo, manual));
    }

    private static void assertUploadNotFound(Throwable throwable) {
        assertThat(throwable).isInstanceOf(DataTableException.class)
            .hasMessage("The file is no longer there. Please choose it again.");
        assertThat(((DataTableException) throwable).getErrorType())
            .isEqualTo(DataTableErrorType.FILE_UPLOAD_NOT_FOUND);
    }

    private long attachDefaultFile(String columnName) {
        long fileId = claimFile(productsId, columnName, "cat.png", "image/png", true);

        jdbcTemplate.execute(
            "ALTER TABLE " + getQuotedPhysicalName(productsId) + " ALTER COLUMN \"" + columnName + "\" SET DEFAULT " +
                fileId);

        return fileId;
    }

    long attachFile(
        long dataTableId, long rowId, String columnName, String name, String mimeType, boolean picture) {

        long fileId = claimFile(dataTableId, columnName, name, mimeType, picture);

        jdbcTemplate.update(
            "UPDATE " + getQuotedPhysicalName(dataTableId) + " SET \"" + columnName + "\" = ? WHERE \"id\" = ?", fileId,
            rowId);

        return fileId;
    }

    long attachPhoto(long rowId) {
        return attachFile(productsId, rowId, "photo", "cat.png", "image/png", true);
    }

    private void awaitFilesGone(Long... fileIds) {
        await()
            .untilAsserted(() -> assertThat(fileIds).allSatisfy(fileId -> assertThat(getFileState(fileId)).isNull()));
    }

    private long claimFile(long dataTableId, String columnName, String name, String mimeType, boolean picture) {
        DataTableFileUpload dataTableFileUpload = storeUpload(dataTableId, columnName, name, mimeType, picture);

        Long fileId = transactionTemplate.execute(
            status -> dataTableFileService.claimUpload(dataTableFileUpload, dataTableId, ENVIRONMENT_ID, columnName));

        assertThat(fileId).isNotNull();

        return fileId;
    }

    private Map<String, Object> createManualAndPhotoUploads() {
        Map<String, Object> values = new LinkedHashMap<>();

        values.put("manual", storeUpload(productsId, "manual"));
        values.put("photo", storeUpload(productsId, "photo"));

        return values;
    }

    private DataTableRowService createDataTableRowService(
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService) {

        return createDataTableRowService(dataTableFileColumnRepository, dataTableFileService, jdbcTemplate);
    }

    DataTableRowService createDataTableRowService(
        DataTableFileService dataTableFileService, JdbcTemplate jdbcTemplate) {

        return createDataTableRowService(dataTableFileColumnRepository, dataTableFileService, jdbcTemplate);
    }

    private DataTableRowService createDataTableRowService(
        DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
        JdbcTemplate jdbcTemplate) {

        return new DataTableRowServiceImpl(
            applicationEventPublisher, dataTableFileColumnRepository, dataTableFileService,
            dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
    }

    private long createTable(String name) {
        return dataTableService.createTable(
            WORKSPACE_ID, name, null, List.of(new ColumnSpec("title", ColumnType.STRING)), ENVIRONMENT_ID);
    }

    private List<DataTableRow> listRowsWhile(Runnable change, Set<Long> foundFileIds, int fileQueryCount) {
        return findRowsWhile(DataTableRowConditions.matchAll(), change, foundFileIds, fileQueryCount);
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

    private List<DataTableRow> findRowsWhile(
        DataTableRowConditions conditions, Runnable change, Set<Long> foundFileIds, int fileQueryCount) {

        DataTableFileService changingDataTableFileService = mock(
            DataTableFileService.class, delegatesTo(dataTableFileService));

        doAnswer(invocation -> {
            Map<Long, DataTableFileInfo> dataTableFileInfos = dataTableFileService.getFiles(
                productsId, ENVIRONMENT_ID, foundFileIds);

            change.run();

            return dataTableFileInfos;
        }).doAnswer(
            invocation -> dataTableFileService.getFiles(productsId, ENVIRONMENT_ID, invocation.getArgument(2)))
            .when(changingDataTableFileService)
            .getFiles(anyLong(), anyLong(), anyCollection());

        DataTableRowService changingDataTableRowService = createDataTableRowService(
            dataTableFileColumnRepository, changingDataTableFileService);

        List<DataTableRow> dataTableRows = changingDataTableRowService.findRows(
            productsId, conditions, List.of(), 10, 0, ENVIRONMENT_ID);

        verify(changingDataTableFileService, times(fileQueryCount)).getFiles(anyLong(), anyLong(), anyCollection());

        return dataTableRows;
    }

    private DataTableRow getEventRow(DataTableWebhookType dataTableWebhookType) {
        List<DataTableWebhookEvent> dataTableWebhookEvents = applicationEvents.stream(DataTableWebhookEvent.class)
            .toList();

        assertThat(dataTableWebhookEvents).hasSize(1);

        DataTableWebhookEvent dataTableWebhookEvent = dataTableWebhookEvents.getFirst();

        assertThat(dataTableWebhookEvent.getType()).isEqualTo(dataTableWebhookType);

        List<DataTableRow> dataTableRows = dataTableWebhookEvent.getRows();

        assertThat(dataTableRows).hasSize(1);

        applicationEvents.clear();

        return dataTableRows.getFirst();
    }

    private List<Long> getAttachedFileIds() {
        return jdbcTemplate.queryForList(
            "SELECT id FROM data_table_file WHERE state = " + DataTableFileState.ATTACHED.ordinal(), Long.class);
    }

    static long getFileId(DataTableRow dataTableRow, String columnName) {
        Map<String, Object> values = dataTableRow.values();

        assertThat(values.get(columnName)).isInstanceOf(Map.class);

        Map<?, ?> fileValue = (Map<?, ?>) values.get(columnName);

        return (long) fileValue.get("id");
    }

    private @Nullable DataTableFileState getFileState(long fileId) {
        List<Integer> states = jdbcTemplate.queryForList(
            "SELECT state FROM data_table_file WHERE id = ?", Integer.class, fileId);

        return states.isEmpty() ? null : DataTableFileState.values()[states.getFirst()];
    }

    private long getUploadedFileId(DataTableFileUpload dataTableFileUpload) {
        Long fileId = jdbcTemplate.queryForObject(
            "SELECT id FROM data_table_file WHERE upload_id = ?", Long.class, dataTableFileUpload.uploadId());

        assertThat(fileId).isNotNull();

        return fileId;
    }

    private static String getQuotedPhysicalName(long dataTableId) {
        return "\"" + DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, dataTableId) + "\"";
    }

    long insertRow(long dataTableId, String title, @Nullable String externalId) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(
            dataTableId, Map.of("title", title), externalId, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    DataTableFileUpload storeUpload(long dataTableId, String columnName) {
        return storeUpload(dataTableId, columnName, "cat.png", "image/png", true);
    }

    private DataTableFileUpload storeUpload(
        long dataTableId, String columnName, String name, String mimeType, boolean picture) {

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                dataTableId, ENVIRONMENT_ID, columnName, name, mimeType, picture, UPLOADED_BY, APP_INSTANCE_ID),
            CONTENT);

        return new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID);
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

    static Map<String, Object> toFileValue(long id, String name, String type, boolean picture) {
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
