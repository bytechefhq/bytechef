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

package com.bytechef.platform.data.table.execution.listener;

import static com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType.RECORD_CREATED;
import static com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType.RECORD_DELETED;
import static com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType.RECORD_UPDATED;
import static com.bytechef.platform.data.table.execution.listener.DataTableWebhookEventListener.WORKFLOW_EXECUTION_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.config.DisabledWorkflowJobPrincipalAccessor;
import com.bytechef.platform.data.table.config.RecordingMessageBroker;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileState;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhook;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.repository.DataTableWebhookRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent;
import com.bytechef.platform.workflow.coordinator.message.route.TriggerCoordinatorMessageRoute;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.jdbc.JdbcTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(OutputCaptureExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
class DataTableWebhookEventListenerIntTest {

    private static final long DEV_ENVIRONMENT_ID = 0;
    private static final long TEST_ENVIRONMENT_ID = 1;

    private static final byte[] FILE_CONTENT = {
        1, 2, 3
    };

    private static final String CREATED_ID = workflowExecutionId("created");
    private static final String OTHER_CREATED_ID = workflowExecutionId("other_created");
    private static final String DELETED_ID = workflowExecutionId("deleted");
    private static final String UPDATED_ID = workflowExecutionId("updated");
    private static final String EDITOR_TEST_ID = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, -1, "workflow-uuid", "editor_test")
        .toString();

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @MockitoSpyBean
    private DataTableService dataTableService;

    @MockitoSpyBean
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private DataTableWebhookRepository dataTableWebhookRepository;

    @Autowired
    private DisabledWorkflowJobPrincipalAccessor disabledWorkflowJobPrincipalAccessor;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingMessageBroker messageBroker;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean(name = "webhookDeliveryExecutor")
    private AsyncTaskExecutor webhookDeliveryExecutor;

    @Autowired
    private WorkflowNodeTestOutputFacade workflowNodeTestOutputFacade;

    private Long invoicesId;

    private Long ordersId;

    @AfterEach
    void afterEach() {
        disabledWorkflowJobPrincipalAccessor.clear();

        clearInvocations(workflowNodeTestOutputFacade);

        reset(dataTableService);

        DataTableIntTestUtils.dropAll(jdbcTemplate);
    }

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(jdbcTemplate);

        ordersId = dataTableService.createTable(
            null, "orders", null,
            List.of(
                new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("shipped_on", ColumnType.DATE),
                new ColumnSpec("created_at", ColumnType.DATE_TIME)),
            DEV_ENVIRONMENT_ID);
        invoicesId = dataTableService.createTable(
            null, "invoices", null, List.of(new ColumnSpec("name", ColumnType.STRING)), DEV_ENVIRONMENT_ID);

        messageBroker.clear();
    }

    @Test
    void testInsertRowsPublishesOneEventPerRowAndRegistration() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);
        register(ordersId, OTHER_CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRows(ordersId, List.of(row("a"), row("b"), row("c")), DEV_ENVIRONMENT_ID);

        assertThat(triggerEvents()).hasSize(6)
            .extracting(event -> event.getWorkflowExecutionId()
                .toString())
            .containsOnly(CREATED_ID, OTHER_CREATED_ID);
    }

    @Test
    void testRegistrationOfADisabledWorkflowReceivesNoEvents() {
        String disabledId = WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "disabled-workflow-uuid", "trigger_1")
            .toString();

        disabledWorkflowJobPrincipalAccessor.disable("disabled-workflow-uuid");

        register(ordersId, disabledId, RECORD_CREATED, DEV_ENVIRONMENT_ID);
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        assertThat(triggerEvents()).singleElement()
            .satisfies(event -> assertThat(event.getWorkflowExecutionId()
                .toString()).isEqualTo(CREATED_ID));
    }

    @Test
    void testOnlyRegistrationsOfTheEventTypeTableAndEnvironmentReceiveEvents() {
        register(ordersId, UPDATED_ID, RECORD_UPDATED, DEV_ENVIRONMENT_ID);
        register(invoicesId, OTHER_CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);
        register(ordersId, OTHER_CREATED_ID, RECORD_CREATED, TEST_ENVIRONMENT_ID);
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        assertThat(triggerEvents()).singleElement()
            .satisfies(event -> assertThat(event.getWorkflowExecutionId()
                .toString()).isEqualTo(CREATED_ID));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testBodyNestsTheRowUnderPayloadAndWritesDatesAsIsoText() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            ordersId, Map.of("name", "a", "shipped_on", "2026-01-31", "created_at", "2026-01-31T10:00:00+02:00"),
            DEV_ENVIRONMENT_ID);

        TriggerWebhookEvent triggerWebhookEvent = triggerEvents().getFirst();

        WebhookRequest webhookRequest = triggerWebhookEvent.getWebhookRequest();

        WebhookRequest.WebhookBodyImpl webhookBody = webhookRequest.body();

        Map<String, Object> content = webhookBody.getContent(new TypeReference<>() {});

        assertThat(webhookRequest.method()).isEqualTo(WebhookMethod.POST);
        assertThat(webhookRequest.headers()).containsEntry(WORKFLOW_EXECUTION_ID_HEADER, List.of(CREATED_ID));
        assertThat(webhookBody.getContentType()).isEqualTo(ContentType.JSON);
        assertThat(webhookBody.getMimeType()).isEqualTo("application/json");
        assertThat(JsonUtils.readMap(webhookBody.getRawContent())).isEqualTo(content);
        assertThat(content).containsEntry("type", "RECORD_CREATED")
            .containsEntry("table", "orders");
        assertThat(Instant.parse((String) content.get("timestamp"))).isNotNull();

        Map<String, Object> payload = (Map<String, Object>) content.get("payload");

        assertThat(((Number) payload.get("id")).longValue()).isEqualTo(dataTableRow.id());
        assertThat((Map<String, Object>) payload.get("values")).containsEntry("name", "a")
            .containsEntry("shipped_on", "2026-01-31")
            .containsEntry("created_at", "2026-01-31T08:00:00.000Z");
    }

    @Test
    void testEventsAreSentAfterCommitAndNotBefore() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

            assertThat(triggerEvents()).isEmpty();
        });

        assertThat(triggerEvents()).hasSize(1);
    }

    @Test
    void testRolledBackWriteSendsNothing() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

            status.setRollbackOnly();
        });

        assertThat(triggerEvents()).isEmpty();
    }

    @Test
    void testEventPublishedOutsideATransactionIsSentRightAway() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        applicationEventPublisher.publishEvent(
            new DataTableWebhookEvent(
                ordersId, RECORD_CREATED, List.of(new DataTableRow(7L, row("a"))), DEV_ENVIRONMENT_ID));

        assertThat(triggerEvents()).hasSize(1);
    }

    @Test
    void testRegistrationThatCannotBeParsedIsSkippedAndTheOthersStillFire(CapturedOutput capturedOutput) {
        long webhookId = register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        DataTableWebhook dataTableWebhook = dataTableWebhookRepository.findById(webhookId)
            .orElseThrow();

        DataTableWebhook unparsableDataTableWebhook = new DataTableWebhook();

        unparsableDataTableWebhook.setDataTableId(dataTableWebhook.getDataTableId());
        unparsableDataTableWebhook.setEnvironment(dataTableWebhook.getEnvironment());
        unparsableDataTableWebhook.setType(RECORD_CREATED);
        unparsableDataTableWebhook.setWorkflowExecutionId("bm90LWFuLWlk");

        dataTableWebhookRepository.save(unparsableDataTableWebhook);

        dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        assertThat(triggerEvents()).hasSize(1);
        assertThat(capturedOutput).contains("bm90LWFuLWlk", "could not be parsed");
    }

    @Test
    void testFailingRegistrationLookupIsLoggedAndTheWriteSucceeds(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("database unavailable")).when(dataTableWebhookService)
            .listWebhooks(ordersId, DEV_ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        assertThat(dataTableRowService.getRow(ordersId, dataTableRow.id(), DEV_ENVIRONMENT_ID)).isNotNull();
        assertThat(triggerEvents()).isEmpty();
        assertThat(capturedOutput).contains("could not be listed");
    }

    @Test
    void testRegistrationLookupThatFailsInTheDatabaseDoesNotRollBackTheWrite(CapturedOutput capturedOutput) {
        register(ordersId, DELETED_ID, RECORD_DELETED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        jdbcTemplate.execute("ALTER TABLE data_table_webhook RENAME TO data_table_webhook_unavailable");

        try {
            TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

            transactionTemplate.executeWithoutResult(
                status -> dataTableRowService.deleteAllRows(ordersId, DEV_ENVIRONMENT_ID));
        } finally {
            jdbcTemplate.execute("ALTER TABLE data_table_webhook_unavailable RENAME TO data_table_webhook");
        }

        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "dt_0_" + ordersId)).isZero();
        assertThat(triggerEvents()).isEmpty();
        assertThat(capturedOutput).contains("could not be listed");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testEditorTestRegistrationSavesEachRowAsTestOutputInsteadOfRunningTheWorkflow() {
        register(ordersId, EDITOR_TEST_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRows(ordersId, List.of(row("a"), row("b")), DEV_ENVIRONMENT_ID);

        ArgumentCaptor<WebhookRequest> webhookRequestArgumentCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(workflowNodeTestOutputFacade, times(2)).saveWorkflowNodeTestOutput(
            argThat(workflowExecutionId -> EDITOR_TEST_ID.equals(workflowExecutionId.toString())),
            eq(DEV_ENVIRONMENT_ID),
            webhookRequestArgumentCaptor.capture());

        assertThat(webhookRequestArgumentCaptor.getAllValues()).extracting(webhookRequest -> {
            WebhookRequest.WebhookBodyImpl webhookBody = webhookRequest.body();

            Map<String, Object> content = webhookBody.getContent(new TypeReference<>() {});

            return ((Map<String, Object>) ((Map<String, Object>) content.get("payload")).get("values")).get("name");
        })
            .containsExactly("a", "b");
        assertThat(triggerEvents()).extracting(event -> event.getWorkflowExecutionId()
            .toString())
            .containsOnly(CREATED_ID);
    }

    @Test
    void testEditorTestRegistrationSavesNoTestOutputForARolledBackWrite() {
        register(ordersId, EDITOR_TEST_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

            status.setRollbackOnly();
        });

        verify(workflowNodeTestOutputFacade, never()).saveWorkflowNodeTestOutput(
            any(WorkflowExecutionId.class), eq(DEV_ENVIRONMENT_ID), any(WebhookRequest.class));
    }

    @Test
    void testFailingTestOutputSaveIsLoggedAndTheWriteSucceeds(CapturedOutput capturedOutput) {
        register(ordersId, EDITOR_TEST_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        doThrow(new IllegalStateException("test output store unavailable")).when(workflowNodeTestOutputFacade)
            .saveWorkflowNodeTestOutput(any(WorkflowExecutionId.class), eq(DEV_ENVIRONMENT_ID),
                any(WebhookRequest.class));

        try {
            dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);
        } finally {
            reset(workflowNodeTestOutputFacade);
        }

        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "dt_0_" + ordersId)).isOne();
        assertThat(capturedOutput).contains("test output could not be saved");
    }

    @Test
    void testBodyCarriesTheCurrentNameOfARenamedTable() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableService.renameTable(ordersId, "purchases");

        dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        TriggerWebhookEvent triggerWebhookEvent = triggerEvents().getFirst();

        WebhookRequest webhookRequest = triggerWebhookEvent.getWebhookRequest();

        WebhookRequest.WebhookBodyImpl webhookBody = webhookRequest.body();

        Map<String, Object> content = webhookBody.getContent(new TypeReference<>() {});

        assertThat(content).containsEntry("table", "purchases");
    }

    @Test
    void testFailingTableNameLookupIsLoggedAndTheWriteSucceeds(CapturedOutput capturedOutput) {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        doThrow(new IllegalStateException("registry unavailable")).when(dataTableService)
            .getDataTable(ordersId);

        DataTableRow dataTableRow = dataTableRowService.insertRow(ordersId, row("a"), DEV_ENVIRONMENT_ID);

        assertThat(dataTableRowService.getRow(ordersId, dataTableRow.id(), DEV_ENVIRONMENT_ID)).isNotNull();
        assertThat(triggerEvents()).isEmpty();
        assertThat(capturedOutput).contains("could not be read");
    }

    @Test
    void testInsertRowsOfManyRowsPublishesOneEventPerRow() {
        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);

        dataTableRowService.insertRows(
            ordersId, IntStream.range(0, 300)
                .mapToObj(index -> row("row " + index))
                .toList(),
            DEV_ENVIRONMENT_ID);

        assertThat(triggerEvents()).hasSize(300);
    }

    @Test
    void testRefusedFileRemovalStopsNeitherTheDeleteNorItsWebhook(CapturedOutput capturedOutput) {
        dataTableService.addColumn(ordersId, new ColumnSpec("photo", ColumnType.FILE), DEV_ENVIRONMENT_ID);

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(
                ordersId, DEV_ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, 7, 9),
            new byte[] {
                1
            });

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            ordersId, Map.of("photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            DEV_ENVIRONMENT_ID);

        register(ordersId, DELETED_ID, RECORD_DELETED, DEV_ENVIRONMENT_ID);

        doThrow(new TaskRejectedException("executor is full")).when(webhookDeliveryExecutor)
            .submit(any(Callable.class));

        assertThat(dataTableRowService.deleteRow(ordersId, dataTableRow.id(), DEV_ENVIRONMENT_ID)).isTrue();

        verify(webhookDeliveryExecutor).submit(any(Callable.class));

        assertThat(triggerEvents()).singleElement()
            .satisfies(event -> assertThat(event.getWorkflowExecutionId()
                .toString()).isEqualTo(DELETED_ID));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "dt_0_" + ordersId)).isZero();
        assertThat(jdbcTemplate.queryForList("SELECT state FROM data_table_file", Integer.class))
            .containsExactly(DataTableFileState.DELETED.ordinal());
        assertThat(capturedOutput).contains("TransactionSynchronization.afterCompletion threw exception");
    }

    @Test
    void testBodyCarriesTheFileOfARowWithoutItsStorageAddress() {
        dataTableService.addColumn(ordersId, new ColumnSpec("photo", ColumnType.FILE), DEV_ENVIRONMENT_ID);

        register(ordersId, CREATED_ID, RECORD_CREATED, DEV_ENVIRONMENT_ID);
        register(ordersId, UPDATED_ID, RECORD_UPDATED, DEV_ENVIRONMENT_ID);
        register(ordersId, DELETED_ID, RECORD_DELETED, DEV_ENVIRONMENT_ID);

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(ordersId, DEV_ENVIRONMENT_ID, "photo", "cat.png", "image/png", true, 7, 9),
            FILE_CONTENT);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            ordersId,
            Map.of("name", "a", "photo", new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9)),
            DEV_ENVIRONMENT_ID);

        Map<String, Object> dataTableFile = jdbcTemplate.queryForMap(
            "SELECT id, storage_name, storage_url FROM data_table_file WHERE upload_id = ?",
            dataTableStoredUpload.uploadId());

        long fileId = ((Number) dataTableFile.get("id")).longValue();
        String storageName = (String) dataTableFile.get("storage_name");
        String storageUrl = (String) dataTableFile.get("storage_url");

        assertThat(storageName).isNotBlank();
        assertThat(storageUrl).isNotBlank();

        assertFileOfNextEvent(CREATED_ID, fileId, storageName, storageUrl);

        dataTableRowService.updateRow(ordersId, dataTableRow.id(), row("b"), DEV_ENVIRONMENT_ID);

        assertFileOfNextEvent(UPDATED_ID, fileId, storageName, storageUrl);

        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(
            fileId, "cat.png", "image/png", FILE_CONTENT.length, true);

        assertThat(dataTableFileFacade.fetchFileContent(ordersId, DEV_ENVIRONMENT_ID, dataTableFileInfo))
            .map(DataTableFileContent::content)
            .contains(FILE_CONTENT);

        assertThat(dataTableRowService.deleteRow(ordersId, dataTableRow.id(), DEV_ENVIRONMENT_ID)).isTrue();

        assertFileOfNextEvent(DELETED_ID, fileId, storageName, storageUrl);
        assertThat(dataTableFileFacade.fetchFileContent(ordersId, DEV_ENVIRONMENT_ID, dataTableFileInfo)).isEmpty();
    }

    private void assertFileOfNextEvent(
        String workflowExecutionId, long fileId, String storageName, String storageUrl) {

        List<TriggerWebhookEvent> triggerWebhookEvents = triggerEvents();

        assertThat(triggerWebhookEvents).singleElement()
            .extracting(event -> String.valueOf(event.getWorkflowExecutionId()))
            .isEqualTo(workflowExecutionId);

        messageBroker.clear();

        TriggerWebhookEvent triggerWebhookEvent = triggerWebhookEvents.getFirst();

        WebhookRequest webhookRequest = triggerWebhookEvent.getWebhookRequest();

        WebhookRequest.WebhookBodyImpl webhookBody = webhookRequest.body();

        String rawContent = webhookBody.getRawContent();

        Map<String, ?> content = JsonUtils.readMap(rawContent);

        assertThat(content).extracting("payload")
            .extracting("values")
            .extracting("photo")
            .isEqualTo(
                Map.of(
                    "id", Math.toIntExact(fileId), "name", "cat.png", "size", FILE_CONTENT.length, "type", "image/png",
                    "isPicture", true));
        assertThat(rawContent).doesNotContain(storageName, storageUrl);
        assertThat(String.valueOf(webhookRequest)).doesNotContain(storageName, storageUrl);
    }

    private long register(
        long dataTableId, String workflowExecutionId, DataTableWebhookType type, long environmentId) {

        return dataTableWebhookService.addWebhook(
            dataTableId, workflowExecutionId, "http://localhost:9555/webhooks/" + workflowExecutionId, type,
            environmentId);
    }

    private static Map<String, Object> row(String name) {
        return Map.of("name", name);
    }

    private List<TriggerWebhookEvent> triggerEvents() {
        return messageBroker.messages()
            .stream()
            .filter(sentMessage -> sentMessage.route() == TriggerCoordinatorMessageRoute.TRIGGER_WEBHOOK_EVENTS)
            .map(sentMessage -> (TriggerWebhookEvent) sentMessage.message())
            .toList();
    }

    private static String workflowExecutionId(String triggerName) {
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1, "workflow-uuid", triggerName);

        return workflowExecutionId.toString();
    }
}
