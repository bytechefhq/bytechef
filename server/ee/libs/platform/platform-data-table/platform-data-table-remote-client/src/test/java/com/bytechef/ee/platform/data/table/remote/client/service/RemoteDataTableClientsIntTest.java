/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.data.table.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.data.table.remote.client.config.DataTableRemoteClientIntTestConfiguration;
import com.bytechef.ee.platform.data.table.remote.client.facade.RemoteDataTableFileFacadeClient;
import com.bytechef.ee.platform.data.table.remote.client.facade.RemoteDataTableRowFacadeClient;
import com.bytechef.ee.platform.data.table.remote.grpc.DataTableProtoMapper;
import com.bytechef.ee.platform.data.table.remote.grpc.DataTableRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.GrpcRemoteExceptionHandler;
import com.bytechef.ee.remote.grpc.ManagedGrpcChannels;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.DataTableWorkspaceResolver;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerInterceptors;
import io.grpc.ServerServiceDefinition;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.grpc.server.exception.GrpcExceptionHandlerInterceptor;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = DataTableRemoteClientIntTestConfiguration.class,
    properties = {
        "bytechef.data-table.file.max-size-bytes=1024", "bytechef.data-table.file.removal-concurrency-limit=4"
    })
@ExtendWith(OutputCaptureExtension.class)
class RemoteDataTableClientsIntTest {

    private static final long APP_INSTANCE_ID = 9;
    private static final byte[] CONTENT = {
        (byte) 0x89, 'P', 'N', 'G', 0x00, (byte) 0xff, 0x00
    };
    private static final long ENVIRONMENT_ID = 0;
    private static final String ORDERS = "orders";
    private static final long OTHER_ENVIRONMENT_ID = 1;
    private static final String PICTURES = "pictures";
    private static final String PRODUCTS = "products";
    private static final long UPLOADED_BY = 7;
    private static final String WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1")
        .toString();

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileStorage dataTableFileStorage;

    @Autowired
    private DataTableRowFacade dataTableRowFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private DataTableWorkspaceResolver dataTableWorkspaceResolver;

    @Autowired
    private ObjectMapper objectMapper;

    private long dataTableId;
    private DataTableProtoMapper dataTableProtoMapper;
    private ManagedChannel managedChannel;
    private RemoteDataTableFileFacadeClient remoteDataTableFileFacadeClient;
    private RemoteDataTableRowFacadeClient remoteDataTableRowFacadeClient;
    private RemoteDataTableRowServiceClient remoteDataTableRowServiceClient;
    private RemoteDataTableServiceClient remoteDataTableServiceClient;
    private RemoteDataTableWebhookServiceClient remoteDataTableWebhookServiceClient;
    private RemoteDataTableWorkspaceResolverClient remoteDataTableWorkspaceResolverClient;
    private Server server;
    private Map<String, byte[]> storedContents;

    @BeforeEach
    void beforeEach() throws IOException {
        dropTables();

        storedContents = new ConcurrentHashMap<>();

        when(dataTableFileStorage.storeFile(anyString(), any())).thenAnswer(invocation -> {
            String storageName = invocation.getArgument(0);

            storedContents.put(storageName, invocation.getArgument(1));

            return new FileEntry(storageName, "storage://" + storageName);
        });
        when(dataTableFileStorage.readFile(anyString(), anyString())).thenAnswer(
            invocation -> storedContents.get(invocation.<String>getArgument(0)));

        dataTableId = dataTableService.createTable(
            null, ORDERS, null,
            List.of(
                new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
                new ColumnSpec("paid", ColumnType.BOOLEAN), new ColumnSpec("due", ColumnType.DATE),
                new ColumnSpec("at", ColumnType.DATE_TIME)),
            ENVIRONMENT_ID);

        dataTableProtoMapper = new DataTableProtoMapper(objectMapper);

        String name = InProcessServerBuilder.generateName();

        server = InProcessServerBuilder.forName(name)
            .directExecutor()
            .addService(createServerServiceDefinition(dataTableFileFacade))
            .build()
            .start();

        managedChannel = InProcessChannelBuilder.forName(name)
            .directExecutor()
            .build();

        FixedGrpcChannels fixedGrpcChannels = new FixedGrpcChannels(managedChannel);

        remoteDataTableFileFacadeClient = new RemoteDataTableFileFacadeClient(fixedGrpcChannels, objectMapper);
        remoteDataTableRowFacadeClient = new RemoteDataTableRowFacadeClient(fixedGrpcChannels, objectMapper);
        remoteDataTableRowServiceClient = new RemoteDataTableRowServiceClient(fixedGrpcChannels, objectMapper);
        remoteDataTableServiceClient = new RemoteDataTableServiceClient(fixedGrpcChannels, objectMapper);
        remoteDataTableWebhookServiceClient = new RemoteDataTableWebhookServiceClient(
            fixedGrpcChannels, objectMapper);
        remoteDataTableWorkspaceResolverClient = new RemoteDataTableWorkspaceResolverClient(
            fixedGrpcChannels, objectMapper);
    }

    @AfterEach
    void afterEach() {
        managedChannel.shutdownNow();
        server.shutdownNow();

        dropTables();
        reset(dataTableFileStorage);
    }

    @Test
    void testFacadeInsertsAndUpdatesSeveralRows() {
        List<DataTableRow> insertedDataTableRows = remoteDataTableRowFacadeClient.insertRows(
            dataTableId, List.of(Map.of("name", "a", "amount", 5), Map.of("name", "b", "amount", 20)), ENVIRONMENT_ID);

        assertThat(insertedDataTableRows)
            .extracting(dataTableRow -> dataTableRow.values()
                .get("name"))
            .containsExactly("a", "b");

        List<DataTableRow> updatedDataTableRows = remoteDataTableRowFacadeClient.updateRows(
            dataTableId, DataTableRowConditions.of(List.of(new DataTableRowFilter("amount", Operation.LESS, 10))),
            Map.of("paid", true), ENVIRONMENT_ID);

        assertThat(updatedDataTableRows)
            .extracting(DataTableRow::id)
            .containsExactly(insertedDataTableRows.getFirst()
                .id());
    }

    @Test
    void testFacadeUpsertsRowsByExternalId() {
        List<DataTableRow> insertedDataTableRows = remoteDataTableRowFacadeClient.insertRows(
            dataTableId, List.of(new NewRow(Map.of("name", "a"), "order-1"), new NewRow(Map.of("name", "b"), null)),
            CreateStrategy.INSERT, ENVIRONMENT_ID);

        assertThat(insertedDataTableRows).hasSize(2);

        List<DataTableRow> upsertedDataTableRows = remoteDataTableRowFacadeClient.insertRows(
            dataTableId, List.of(new NewRow(Map.of("name", "changed"), "order-1")), CreateStrategy.UPSERT,
            ENVIRONMENT_ID);

        assertThat(upsertedDataTableRows)
            .extracting(DataTableRow::id)
            .containsExactly(insertedDataTableRows.getFirst()
                .id());
        assertThat(upsertedDataTableRows.getFirst()
            .values()).containsEntry("name", "changed");
    }

    @Test
    void testListTablesReturnsTheHostsTables() {
        assertThat(remoteDataTableServiceClient.listTables(null, ENVIRONMENT_ID))
            .isNotEmpty()
            .isEqualTo(dataTableService.listTables(null, ENVIRONMENT_ID));
        assertThat(remoteDataTableServiceClient.listTables(Long.MAX_VALUE, ENVIRONMENT_ID))
            .isEqualTo(dataTableService.listTables(Long.MAX_VALUE, ENVIRONMENT_ID));
    }

    @Test
    void testFetchDataTableAndDataTableInfoMatchTheHost() {
        DataTable dataTable = remoteDataTableServiceClient.fetchDataTable(null, ORDERS)
            .orElseThrow();

        assertThat(dataTable.getId()).isEqualTo(dataTableId);
        assertThat(dataTable.getName()).isEqualTo(ORDERS);
        assertThat(remoteDataTableServiceClient.fetchDataTable(null, "missing")).isEmpty();
        assertThat(remoteDataTableServiceClient.fetchDataTableInfo(dataTableId, ENVIRONMENT_ID))
            .isEqualTo(dataTableService.fetchDataTableInfo(dataTableId, ENVIRONMENT_ID))
            .isPresent();
        assertThat(remoteDataTableServiceClient.fetchDataTableInfo(Long.MAX_VALUE, ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testWorkspaceResolverAnswersLikeTheHost() {
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByWorkflowId("workflow-1"))
            .isEqualTo(OptionalLong.of(7L));
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByWorkflowId("missing"))
            .isEqualTo(OptionalLong.empty());
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByJobPrincipalId(3L, PlatformType.AUTOMATION))
            .isEqualTo(OptionalLong.of(8L));
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByJobPrincipalId(3L, PlatformType.EMBEDDED))
            .isEqualTo(OptionalLong.empty());
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByWorkflowUuid("workflow-uuid"))
            .isEqualTo(OptionalLong.of(9L));
        assertThat(remoteDataTableWorkspaceResolverClient.resolveByWorkflowUuid("missing"))
            .isEqualTo(OptionalLong.empty());
    }

    @Test
    void testInsertRowsAndGetRowRoundTripTypedValues() {
        List<DataTableRow> dataTableRows = remoteDataTableRowServiceClient.insertRows(
            dataTableId,
            List.of(
                Map.of(
                    "name", "a", "amount", 12.5, "paid", true, "due", "2026-11-07", "at",
                    "2026-11-07T10:15:30Z"),
                Map.of("name", "b", "amount", 3, "paid", false)),
            ENVIRONMENT_ID);

        assertThat(dataTableRows).hasSize(2);

        for (DataTableRow dataTableRow : dataTableRows) {
            DataTableRow localDataTableRow = Objects.requireNonNull(
                dataTableRowService.getRow(dataTableId, dataTableRow.id(), ENVIRONMENT_ID));

            assertThat(remoteDataTableRowServiceClient.getRow(dataTableId, dataTableRow.id(), ENVIRONMENT_ID))
                .isEqualTo(dataTableProtoMapper.toDataTableRow(dataTableProtoMapper.write(localDataTableRow)));
        }

        DataTableRow firstDataTableRow = Objects.requireNonNull(
            remoteDataTableRowServiceClient.getRow(dataTableId, dataTableRows.getFirst()
                .id(), ENVIRONMENT_ID));

        assertThat(firstDataTableRow.values()).containsEntry("name", "a")
            .containsEntry("paid", true)
            .containsKeys("amount", "due", "at");
        assertThat(firstDataTableRow.values()
            .get("due")).isNotNull();
        assertThat(firstDataTableRow.values()
            .get("at")).isNotNull();
        assertThat(remoteDataTableRowServiceClient.getRow(dataTableId, Long.MAX_VALUE, ENVIRONMENT_ID)).isNull();
    }

    @Test
    void testFindRowsWithGroupedConditionsMatchesTheLocalService() {
        insertRows();

        DataTableRowConditions dataTableRowConditions = DataTableRowConditions.anyOf(
            List.of(
                List.of(new DataTableRowFilter("amount", Operation.GREATER, 10)),
                List.of(new DataTableRowFilter("name", Operation.IN, List.of("b", "c")))));
        List<DataTableRowSort> dataTableRowSorts = List.of(new DataTableRowSort("amount", Direction.DESC));

        List<DataTableRow> remoteDataTableRows = remoteDataTableRowServiceClient.findRows(
            dataTableId, dataTableRowConditions, dataTableRowSorts, 10, 0, ENVIRONMENT_ID);

        assertThat(remoteDataTableRows).hasSize(3)
            .isEqualTo(
                roundTrip(
                    dataTableRowService.findRows(
                        dataTableId, dataTableRowConditions, dataTableRowSorts, 10, 0, ENVIRONMENT_ID)));
        assertThat(
            remoteDataTableRows.stream()
                .map(dataTableRow -> dataTableRow.values()
                    .get("name"))
                .toList()).containsExactly("d", "c", "b");
    }

    @Test
    void testFindRowsWithMatchAllReturnsEveryRow() {
        insertRows();

        assertThat(
            remoteDataTableRowServiceClient.findRows(
                dataTableId, DataTableRowConditions.matchAll(), List.of(), 10, 0, ENVIRONMENT_ID)).hasSize(4);
        assertThat(remoteDataTableRowServiceClient.listRows(dataTableId, 2, 1, ENVIRONMENT_ID))
            .isEqualTo(roundTrip(dataTableRowService.listRows(dataTableId, 2, 1, ENVIRONMENT_ID)));
    }

    @Test
    void testUpdateRowsAndDeleteRowsAffectTheSameRowsAsLocally() {
        List<DataTableRow> dataTableRows = insertRows();

        DataTableRow updatedDataTableRow = remoteDataTableRowFacadeClient.updateRow(
            dataTableId, dataTableRows.getFirst()
                .id(),
            Map.of("paid", true), ENVIRONMENT_ID);

        assertThat(updatedDataTableRow.values()).containsEntry("paid", true);

        List<DataTableRow> updatedDataTableRows = remoteDataTableRowServiceClient.updateRows(
            dataTableId, DataTableRowConditions.of(List.of(new DataTableRowFilter("amount", Operation.LESS, 10))),
            Map.of("name", "small"), ENVIRONMENT_ID);

        assertThat(updatedDataTableRows).hasSize(2);

        List<DataTableRow> deletedDataTableRows = remoteDataTableRowServiceClient.deleteRows(
            dataTableId, DataTableRowConditions.of(List.of(new DataTableRowFilter("name", Operation.EQUALS, "small"))),
            ENVIRONMENT_ID);

        assertThat(deletedDataTableRows).extracting(DataTableRow::id)
            .containsExactlyElementsOf(
                updatedDataTableRows.stream()
                    .map(DataTableRow::id)
                    .toList());
        assertThat(dataTableRowService.listRows(dataTableId, 10, 0, ENVIRONMENT_ID)).hasSize(2);
    }

    @Test
    void testDeleteAllRowsEmptiesTheTable() {
        insertRows();

        assertThat(remoteDataTableRowServiceClient.deleteAllRows(dataTableId, ENVIRONMENT_ID)).hasSize(4);
        assertThat(dataTableRowService.listRows(dataTableId, 10, 0, ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testUpdateRowOfAnUnknownColumnIsAnIllegalArgument() {
        assertThatThrownBy(
            () -> remoteDataTableRowServiceClient.findRows(
                dataTableId, DataTableRowConditions.of(List.of(new DataTableRowFilter("missing", Operation.EQUALS, 1))),
                List.of(), 10, 0, ENVIRONMENT_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("missing");
    }

    @Test
    void testAddWebhookThenRemoveWebhook() {
        long webhookId = remoteDataTableWebhookServiceClient.addWebhook(
            dataTableId, WORKFLOW_EXECUTION_ID, "http://localhost:9555/webhooks/" + WORKFLOW_EXECUTION_ID,
            DataTableWebhookType.RECORD_CREATED, ENVIRONMENT_ID);

        assertThat(dataTableWebhookService.listWebhooks(dataTableId, ENVIRONMENT_ID))
            .extracting(DataTableWebhookService.Webhook::id)
            .containsExactly(webhookId);

        remoteDataTableWebhookServiceClient.removeWebhook(webhookId);

        assertThat(dataTableWebhookService.listWebhooks(dataTableId, ENVIRONMENT_ID)).isEmpty();
    }

    @Test
    void testFetchFileContentReturnsTheStoredBytes() {
        long picturesId = createFileTable(PICTURES);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        DataTableFileInfo dataTableFileInfo = getRemoteFileInfo(picturesId, dataTableRow.id());

        assertThat(dataTableFileInfo).isEqualTo(
            new DataTableFileInfo(dataTableFileInfo.id(), "cat.png", "image/png", CONTENT.length, true));

        DataTableFileContent dataTableFileContent = remoteDataTableFileFacadeClient.fetchFileContent(
            picturesId, ENVIRONMENT_ID, dataTableFileInfo)
            .orElseThrow();

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
        assertThat(dataTableFileContent.file()).isEqualTo(dataTableFileInfo);
    }

    @Test
    void testFetchFileContentIsEmptyWhenTheFileIsNotThere() {
        long picturesId = createFileTable(PICTURES);
        long productsId = createFileTable(PRODUCTS);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        DataTableFileInfo dataTableFileInfo = getRemoteFileInfo(picturesId, dataTableRow.id());

        DataTableFileInfo missingDataTableFileInfo = new DataTableFileInfo(
            Long.MAX_VALUE, "cat.png", "image/png", CONTENT.length, true);

        assertThat(remoteDataTableFileFacadeClient.fetchFileContent(picturesId, ENVIRONMENT_ID, dataTableFileInfo))
            .isPresent();
        assertThat(
            remoteDataTableFileFacadeClient.fetchFileContent(picturesId, ENVIRONMENT_ID, missingDataTableFileInfo))
                .isEmpty();
        assertThat(
            remoteDataTableFileFacadeClient.fetchFileContent(picturesId, OTHER_ENVIRONMENT_ID, dataTableFileInfo))
                .isEmpty();
        assertThat(remoteDataTableFileFacadeClient.fetchFileContent(productsId, ENVIRONMENT_ID, dataTableFileInfo))
            .isEmpty();

        assertThat(dataTableRowService.deleteRow(picturesId, dataTableRow.id(), ENVIRONMENT_ID)).isTrue();

        assertThat(remoteDataTableFileFacadeClient.fetchFileContent(picturesId, ENVIRONMENT_ID, dataTableFileInfo))
            .isEmpty();
    }

    @Test
    void testFetchFileContentKeepsAFileOfZeroBytes() {
        long picturesId = createFileTable(PICTURES);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        storedContents.replaceAll((storageName, content) -> new byte[0]);

        DataTableFileContent dataTableFileContent = remoteDataTableFileFacadeClient.fetchFileContent(
            picturesId, ENVIRONMENT_ID, getRemoteFileInfo(picturesId, dataTableRow.id()))
            .orElseThrow();

        assertThat(dataTableFileContent.content()).isEmpty();
    }

    @Test
    void testFetchFileContentUsesOnlyTheIdOfTheFile() {
        long picturesId = createFileTable(PICTURES);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        DataTableFileInfo dataTableFileInfo = getRemoteFileInfo(picturesId, dataTableRow.id());

        DataTableFileInfo wrongDataTableFileInfo = new DataTableFileInfo(
            dataTableFileInfo.id(), "../other.html", "text/html", 1, false);

        DataTableFileContent dataTableFileContent = remoteDataTableFileFacadeClient.fetchFileContent(
            picturesId, ENVIRONMENT_ID, wrongDataTableFileInfo)
            .orElseThrow();

        assertThat(dataTableFileContent.content()).isEqualTo(CONTENT);
        assertThat(dataTableFileContent.file()).isSameAs(wrongDataTableFileInfo);
    }

    @Test
    void testFetchFileContentHidesTheStorageNameWhenTheStorageFails() {
        long picturesId = createFileTable(PICTURES);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        DataTableFileInfo dataTableFileInfo = getRemoteFileInfo(picturesId, dataTableRow.id());

        Set<String> storageNames = storedContents.keySet();

        assertThat(storageNames).hasSize(1);

        Iterator<String> iterator = storageNames.iterator();

        String storageName = iterator.next();

        when(dataTableFileStorage.readFile(anyString(), anyString())).thenThrow(
            new IllegalStateException("Cannot read " + storageName));

        assertThatThrownBy(
            () -> dataTableFileFacade.fetchFileContent(picturesId, ENVIRONMENT_ID, dataTableFileInfo))
                .isInstanceOf(DataTableException.class)
                .hasMessage("The file could not be read")
                .hasNoCause();
        assertThatThrownBy(
            () -> remoteDataTableFileFacadeClient.fetchFileContent(picturesId, ENVIRONMENT_ID, dataTableFileInfo))
                .hasMessageContaining("DataTableException: The file could not be read")
                .hasMessageNotContaining(storageName)
                .hasNoCause();
    }

    @Test
    void testFetchFileContentCarriesTenMegabytesOverARealChannel(CapturedOutput capturedOutput) throws IOException {
        byte[] content = new byte[10_485_760];

        for (int index = 0; index < content.length; index++) {
            content[index] = (byte) (index % 251);
        }

        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(
            3, "scan.pdf", "application/pdf", content.length, false);

        DataTableFileFacade largeDataTableFileFacade = mock(DataTableFileFacade.class);

        when(largeDataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any()))
            .thenReturn(Optional.of(new DataTableFileContent(dataTableFileInfo, content)));

        Server networkServer = ServerBuilder.forPort(0)
            .addService(createServerServiceDefinition(largeDataTableFileFacade))
            .build()
            .start();

        try {
            try (ManagedGrpcChannels managedGrpcChannels = createManagedGrpcChannels(
                networkServer.getPort(), DataSize.ofMegabytes(64), Duration.ofSeconds(60))) {

                RemoteDataTableFileFacadeClient networkClient = new RemoteDataTableFileFacadeClient(
                    managedGrpcChannels, objectMapper);

                DataTableFileContent dataTableFileContent = networkClient.fetchFileContent(
                    dataTableId, ENVIRONMENT_ID, dataTableFileInfo)
                    .orElseThrow();

                assertThat(dataTableFileContent.content()).isEqualTo(content);
            }

            try (ManagedGrpcChannels managedGrpcChannels = createManagedGrpcChannels(
                networkServer.getPort(), DataSize.ofMegabytes(4), Duration.ofSeconds(60))) {

                RemoteDataTableFileFacadeClient networkClient = new RemoteDataTableFileFacadeClient(
                    managedGrpcChannels, objectMapper);

                assertThatThrownBy(
                    () -> networkClient.fetchFileContent(dataTableId, ENVIRONMENT_ID, dataTableFileInfo))
                        .isInstanceOfSatisfying(
                            DataTableException.class,
                            dataTableException -> assertThat(dataTableException.getErrorType())
                                .isEqualTo(DataTableErrorType.FILE_NOT_READ))
                        .hasMessage(
                            "The file is too large to be sent between the apps of ByteChef. Ask your administrator " +
                                "to raise bytechef.remote.grpc.max-inbound-message-size")
                        .hasNoCause();
            }
        } finally {
            networkServer.shutdownNow();
        }

        assertThat(capturedOutput.getOut())
            .contains(
                "File 3 of data table %s in environment %s could not be read: RESOURCE_EXHAUSTED"
                    .formatted(dataTableId, ENVIRONMENT_ID))
            .contains("bytechef.remote.grpc.max-inbound-message-size")
            .doesNotContain("exceeds maximum");
    }

    @Test
    void testFetchFileContentSaysThatReadingTookTooLong(CapturedOutput capturedOutput) throws IOException {
        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(3, "scan.pdf", "application/pdf", 1, false);
        CountDownLatch answerCountDownLatch = new CountDownLatch(1);
        DataTableFileFacade slowDataTableFileFacade = mock(DataTableFileFacade.class);

        when(slowDataTableFileFacade.fetchFileContent(anyLong(), anyLong(), any())).thenAnswer(invocation -> {
            assertThat(answerCountDownLatch.await(1, TimeUnit.MINUTES)).isTrue();

            return Optional.empty();
        });

        Server networkServer = ServerBuilder.forPort(0)
            .addService(createServerServiceDefinition(slowDataTableFileFacade))
            .build()
            .start();

        try (ManagedGrpcChannels managedGrpcChannels = createManagedGrpcChannels(
            networkServer.getPort(), DataSize.ofMegabytes(64), Duration.ofMillis(500))) {

            RemoteDataTableFileFacadeClient networkClient = new RemoteDataTableFileFacadeClient(
                managedGrpcChannels, objectMapper);

            assertThatThrownBy(
                () -> networkClient.fetchFileContent(dataTableId, ENVIRONMENT_ID, dataTableFileInfo))
                    .isInstanceOfSatisfying(
                        DataTableException.class,
                        dataTableException -> assertThat(dataTableException.getErrorType())
                            .isEqualTo(DataTableErrorType.FILE_NOT_READ))
                    .hasMessage("Reading the file took too long. Run the step again")
                    .hasNoCause();
        } finally {
            answerCountDownLatch.countDown();

            networkServer.shutdownNow();
        }

        assertThat(capturedOutput.getOut())
            .contains(
                "File 3 of data table %s in environment %s could not be read: DEADLINE_EXCEEDED"
                    .formatted(dataTableId, ENVIRONMENT_ID))
            .contains("bytechef.remote.grpc.deadline")
            .doesNotContain("CallOptions deadline");
    }

    @Test
    void testFileValueOfARowHasAnIntegerIdAfterTheCall() {
        long picturesId = createFileTable(PICTURES);

        DataTableRow dataTableRow = insertRowWithFile(picturesId);

        Map<?, ?> fileValue = getFileValue(dataTableRow);
        Map<?, ?> remoteFileValue = getRemoteFileValue(picturesId, dataTableRow.id());

        assertThat(fileValue.get("id")).isInstanceOf(Long.class);
        assertThat(remoteFileValue.get("id")).isInstanceOf(Integer.class);
    }

    private long createFileTable(String name) {
        return dataTableService.createTable(
            null, name, null, List.of(new ColumnSpec("photo", ColumnType.FILE)), ENVIRONMENT_ID);
    }

    private static ManagedGrpcChannels createManagedGrpcChannels(
        int port, DataSize maxInboundMessageSize, Duration deadline) {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Remote remote = applicationProperties.getRemote();

        ApplicationProperties.Remote.Grpc grpc = remote.getGrpc();

        grpc.setDeadline(deadline);
        grpc.setMaxInboundMessageSize(maxInboundMessageSize);
        grpc.setPlaintext(true);
        grpc.setServiceToken("token");
        grpc.setTargets(Map.of("configuration-app", "localhost:" + port));

        return new ManagedGrpcChannels(applicationProperties, List.of());
    }

    private ServerServiceDefinition createServerServiceDefinition(DataTableFileFacade servedDataTableFileFacade) {
        return ServerInterceptors.intercept(
            new DataTableRemoteServiceGrpcServer(
                dataTableService, servedDataTableFileFacade, dataTableRowFacade, dataTableRowService,
                dataTableWebhookService, dataTableWorkspaceResolver, dataTableProtoMapper),
            new GrpcExceptionHandlerInterceptor(new GrpcRemoteExceptionHandler()));
    }

    private void dropTables() {
        for (String name : List.of(ORDERS, PICTURES, PRODUCTS)) {
            dataTableService.fetchDataTable(null, name)
                .ifPresent(
                    dataTable -> dataTableService.dropTable(
                        Objects.requireNonNull(dataTable.getId()), ENVIRONMENT_ID));
        }
    }

    private static Map<?, ?> getFileValue(DataTableRow dataTableRow) {
        Map<String, Object> values = dataTableRow.values();

        return (Map<?, ?>) Objects.requireNonNull(values.get("photo"));
    }

    private DataTableFileInfo getRemoteFileInfo(long fileDataTableId, long rowId) {
        Map<?, ?> fileValue = getRemoteFileValue(fileDataTableId, rowId);

        Number id = (Number) Objects.requireNonNull(fileValue.get("id"));
        Number size = (Number) Objects.requireNonNull(fileValue.get("size"));

        return new DataTableFileInfo(
            id.longValue(), (String) fileValue.get("name"), (String) fileValue.get("type"), size.longValue(),
            (Boolean) fileValue.get("isPicture"));
    }

    private Map<?, ?> getRemoteFileValue(long fileDataTableId, long rowId) {
        return getFileValue(
            Objects.requireNonNull(remoteDataTableRowServiceClient.getRow(fileDataTableId, rowId, ENVIRONMENT_ID)));
    }

    private DataTableRow insertRowWithFile(long fileDataTableId) {
        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                fileDataTableId, ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, UPLOADED_BY, APP_INSTANCE_ID),
            CONTENT);

        return dataTableRowFacade.insertRow(
            fileDataTableId,
            Map.of(
                "photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), UPLOADED_BY, APP_INSTANCE_ID)),
            ENVIRONMENT_ID);
    }

    private List<DataTableRow> insertRows() {
        return dataTableRowService.insertRows(
            dataTableId,
            List.of(
                Map.of("name", "a", "amount", 5), Map.of("name", "b", "amount", 7),
                Map.of("name", "c", "amount", 11), Map.of("name", "d", "amount", 20)),
            ENVIRONMENT_ID);
    }

    private List<DataTableRow> roundTrip(List<DataTableRow> dataTableRows) {
        return dataTableProtoMapper.toDataTableRows(dataTableProtoMapper.write(dataTableRows));
    }
}
