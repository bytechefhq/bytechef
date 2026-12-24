/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.web.rest.ByteChefAppCallApiController;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import({
    PostgreSQLContainerConfiguration.class,
    AppTableExecutionFacadeIntTest.CommittedDataTableWebhookEvents.class
})
class AppTableExecutionFacadeIntTest {

    private static final Measure COUNT_MEASURE = new Measure("rows", Function.COUNT, null);
    private static final int ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    private static final String KEY = "requests";
    private static final int OTHER_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String TENANT_ID = "public";
    private static final long USER_A_ID = 41L;
    private static final long USER_B_ID = 42L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AppTableExecutionFacade appTableExecutionFacade;

    @Autowired
    private CommittedDataTableWebhookEvents committedDataTableWebhookEvents;

    @MockitoSpyBean
    private DataTableRowFacade dataTableRowFacade;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private ExternalInvocationRecorder externalInvocationRecorder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    private long appInstanceId;
    private final List<Long> createdDataTableIds = new ArrayList<>();
    private long requestsTableId;
    private int tableCounter;

    @BeforeEach
    void beforeEach() {
        appInstanceId = insertAppInstance("requests-app", AppHostingTarget.BYTECHEF);
        requestsTableId = createRequestsTable(WORKSPACE_ID);

        bind(AppDataTableOperation.values());
        authenticateAs(appInstanceId, USER_A_ID);

        committedDataTableWebhookEvents.clear();
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        setMaxSizeBytes(0);

        appRepository.deleteAll();

        for (int index = createdDataTableIds.size() - 1; index >= 0; index--) {
            dataTableService.dropTable(createdDataTableIds.get(index), ENVIRONMENT_ID);
        }

        createdDataTableIds.clear();

        Mockito.reset(dataTableRowFacade, externalInvocationRecorder);
    }

    @Test
    void testInsertRefusesNonWritableColumn() {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop", "status", "Approved")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'status'");

        assertThat(countRows()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "status", "STATUS", "Status", "requester", "REQUESTER", "created_at", "Created_At", "id", "ID", "external_id",
        "External_Id", "externalId", "missing", "title ", "ſtatus", "tıtle", ""
    })
    void testInsertAndUpdateRefuseEveryColumnThatIsNotWritable(String columnName) {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        DataTableRow before = getRow(rowId);

        Map<String, Object> values = Map.of(columnName, "42");

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, values), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "'" + columnName + "'");
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, values),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "'");

        assertThat(countRows()).isEqualTo(1);
        assertThat(getRow(rowId)).isEqualTo(before);
    }

    @Test
    void testInsertAndUpdateRefuseAWritableColumnInAnotherCase() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        Map<String, Object> values = new LinkedHashMap<>();

        values.put("title", "Phone");
        values.put("TITLE", "Desk");

        for (Map<String, Object> sentValues : List.of(Map.<String, Object>of("TITLE", "Desk"), values)) {
            assertRefused(
                () -> appTableExecutionFacade.insert(KEY, sentValues),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'TITLE' doesn't exist, use 'title'");
            assertRefused(
                () -> appTableExecutionFacade.update(KEY, rowId, sentValues),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'TITLE' doesn't exist, use 'title'");
        }

        assertThat(countRows()).isEqualTo(1);
        assertThat(getRowValues(rowId)).containsEntry("title", "Laptop");
    }

    @Test
    void testListRefusesColumnsInAnotherCase() {
        insertRowOf(USER_A_ID, "Laptop");

        assertRefused(
            () -> list(KEY, List.of(List.of(filter("Title", Operation.EQUALS, "Laptop")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'Title' doesn't exist, use 'title'");
        assertRefused(
            () -> list(KEY, List.of(List.of(filter("ID", Operation.EQUALS, 1)))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'ID' doesn't exist, use 'id'");
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    null, List.of(new DataTableRowSort("Created_At", DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'Created_At' doesn't exist, use 'created_at'");
    }

    @Test
    void testTableCreatedWithMixedCaseIsReadAndWrittenByItsStoredNames() throws Exception {
        long dataTableId = createDataTable(
            WORKSPACE_ID, new ColumnSpec("itemName", ColumnType.STRING),
            new ColumnSpec("createdAt", ColumnType.DATE_TIME));

        DataTableInfo dataTableInfo = AppDataTableBindingRules.getBindableDataTableInfo(
            appInstanceService.getAppInstance(appInstanceId), dataTableService, dataTableId);

        confirmTable(appInstanceId,
            AppDataTableBindingRules.normalize(
                dataTableInfo,
                new AppDataTableBindingDTO(
                    "mixed", dataTableId, Set.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ), null,
                    List.of("itemName"),
                    Map.of("createdAt", new AppServerSetValue(AppServerSetValueType.NOW, null)))));

        performCall("{\"method\":\"insert\",\"key\":\"mixed\",\"values\":{\"itemName\":\"Desk\"}}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_REQUEST_INVALID"))
            .andExpect(jsonPath("$.detail").value("The column 'itemName' doesn't exist, use 'itemname'"));
        performCall(
            "{\"method\":\"list\",\"key\":\"mixed\",\"query\":{\"sorts\":[" +
                "{\"column\":\"createdAt\",\"direction\":\"DESC\"}]}}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("The column 'createdAt' doesn't exist, use 'createdat'"));
        performCall(
            "{\"method\":\"list\",\"key\":\"mixed\",\"query\":{\"conditions\":[[" +
                "{\"column\":\"createdAt\",\"operation\":\"NOT_EMPTY\"}]]}}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("The column 'createdAt' doesn't exist, use 'createdat'"));

        performCall("{\"method\":\"insert\",\"key\":\"mixed\",\"values\":{\"itemname\":\"Desk\"}}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.itemname").value("Desk"))
            .andExpect(jsonPath("$.createdat").isNotEmpty());
        performCall(
            "{\"method\":\"list\",\"key\":\"mixed\",\"query\":{\"sorts\":[" +
                "{\"column\":\"createdat\",\"direction\":\"DESC\"}]}}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.rows[0].itemname").value("Desk"));
    }

    @Test
    void testInsertAppliesServerSetValues() {
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop", "amount", 12));

        assertThat(row)
            .containsEntry("title", "Laptop")
            .containsEntry("status", "Waiting")
            .containsEntry("requester", String.valueOf(USER_A_ID));

        Map<String, Object> storedValues = getRowValues((long) row.get("id"));

        assertThat(storedValues)
            .containsEntry("status", "Waiting")
            .containsEntry("requester", String.valueOf(USER_A_ID));

        Timestamp createdAt = (Timestamp) storedValues.get("created_at");

        assertThat(createdAt.toInstant()).isCloseTo(Instant.now(), within(5, ChronoUnit.SECONDS));
    }

    @Test
    void testInsertSetsTheCallerOnNumberColumns() {
        long dataTableId = createDataTable(
            WORKSPACE_ID, new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("owner_id", ColumnType.NUMBER),
            new ColumnSpec("created_by", ColumnType.NUMBER), new ColumnSpec("created_on", ColumnType.DATE));

        confirmTable(appInstanceId,
            new AppDataTableBindingDTO(
                "numbers", dataTableId, Set.of(AppDataTableOperation.values()), "owner_id", List.of("title"),
                Map.of(
                    "created_by", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null),
                    "created_on", new AppServerSetValue(AppServerSetValueType.NOW, null))));

        Map<String, Object> row = appTableExecutionFacade.insert("numbers", Map.of("title", "Laptop"));

        assertThat(String.valueOf(row.get("owner_id"))).startsWith("41");
        assertThat(String.valueOf(row.get("created_by"))).startsWith("41");
        assertThat(row.get("created_on")).isNotNull();
        assertThat(countListed("numbers", null)).isEqualTo(1);

        authenticateAs(appInstanceId, USER_B_ID);

        assertThat(countListed("numbers", null)).isZero();
        assertRefused(
            () -> appTableExecutionFacade.delete("numbers", (long) row.get("id")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testInsertWithoutValuesStoresOwnerAndServerSetValues() {
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, Map.of());

        assertThat(row)
            .containsEntry("title", null)
            .containsEntry("status", "Waiting")
            .containsEntry("requester", String.valueOf(USER_A_ID));
    }

    @Test
    void testInsertRefusesValueTheColumnCannotHold() {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("amount", "secret-value")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "amount");
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", List.of("a"))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "title");
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "a\u0000b")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("amount", "1e200")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThat(countRows()).isZero();

        for (ExternalInvocationEvent event : captureRecordedEvents()) {
            assertThat(event.errorMessage()).doesNotContain("secret-value", "1e200");
        }
    }

    @Test
    void testListReturnsOnlyOwnRows() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        insertRowOf(USER_B_ID, "Phone");
        insertRow(Map.of("title", "Ownerless"));

        AppTablePageDTO page = list(KEY, List.of(List.of(filter("title", Operation.NOT_EMPTY, null))));

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.rows()).hasSize(1);
        assertThat(page.rows()).first()
            .isEqualTo(getExpectedRow(rowId));
    }

    @Test
    void testListMatchAllBecomesOwnerCondition() {
        insertRowOf(USER_A_ID, "Laptop");
        insertRowOf(USER_B_ID, "Phone");

        assertOnlyOwnTitles(list(KEY, List.of()), "Laptop");
        assertOnlyOwnTitles(list(KEY, null), "Laptop");
        assertOnlyOwnTitles(list(KEY, List.of(List.of())), "Laptop");
        assertOnlyOwnTitles(
            list(KEY, List.of(List.of(), List.of(filter("title", Operation.EQUALS, "Phone")))), "Laptop");
        assertOnlyOwnTitles(list(KEY, Arrays.asList((List<DataTableRowFilter>) null)), "Laptop");
    }

    @Test
    void testListOwnerConditionAddedToEveryGroup() {
        insertRowOf(USER_A_ID, "Laptop");
        insertRowOf(USER_A_ID, "Desk");
        insertRowOf(USER_B_ID, "Laptop");
        insertRowOf(USER_B_ID, "Phone");

        assertOnlyOwnTitles(
            list(
                KEY,
                List.of(
                    List.of(filter("title", Operation.EQUALS, "Laptop")),
                    List.of(filter("title", Operation.EQUALS, "Phone")))),
            "Laptop");
    }

    @Test
    void testListFilterOnTheOwnerColumnCannotReachOtherUsers() {
        insertRowOf(USER_A_ID, "Laptop");
        insertRowOf(USER_B_ID, "Phone");

        String otherUserId = String.valueOf(USER_B_ID);

        assertThat(listRows(KEY, List.of(List.of(filter("requester", Operation.EQUALS, otherUserId))))).isEmpty();
        assertOnlyOwnTitles(
            list(
                KEY,
                List.of(
                    List.of(filter("requester", Operation.EQUALS, otherUserId)),
                    List.of(filter("requester", Operation.NOT_EMPTY, null)))),
            "Laptop");
    }

    @Test
    void testListFiltersSortsAndPages() {
        long firstRowId = insertRowOf(USER_A_ID, "b");

        insertRowOf(USER_A_ID, "c");
        insertRowOf(USER_A_ID, "a");

        AppTablePageDTO page = appTableExecutionFacade.list(
            KEY,
            new AppTableQueryDTO(
                null, List.of(new DataTableRowSort("title", DataTableRowSort.Direction.DESC)), 1, 1));

        assertThat(page.total()).isEqualTo(3);
        assertOnlyOwnTitles(page, "b");
        assertOnlyOwnTitles(list(KEY, List.of(List.of(filter("id", Operation.EQUALS, firstRowId)))), "b");
    }

    @Test
    void testListPagesByIdThroughOwnRows() {
        insertRowOf(USER_A_ID, "a1");
        insertRowOf(USER_B_ID, "b1");

        long lastSeenRowId = insertRowOf(USER_A_ID, "a2");

        insertRowOf(USER_B_ID, "b2");
        insertRowOf(USER_A_ID, "a3");
        insertRowOf(USER_B_ID, "b3");
        insertRowOf(USER_A_ID, "a4");

        for (Object value : List.of(lastSeenRowId, String.valueOf(lastSeenRowId))) {
            AppTablePageDTO page = appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    List.of(List.of(filter("id", Operation.GREATER, value))),
                    List.of(new DataTableRowSort("id", DataTableRowSort.Direction.ASC)), 200, 0));

            assertThat(page.total()).isEqualTo(2);
            assertOnlyOwnTitles(page, "a3", "a4");
        }
    }

    @Test
    void testListReturnsIdAndColumnsOnly() {
        dataTableRowService.insertRow(
            requestsTableId, Map.of("title", "Laptop", "requester", String.valueOf(USER_A_ID)), "external-1",
            ENVIRONMENT_ID);

        List<Map<String, Object>> rows = listRows(KEY, null);

        assertThat(rows.getFirst()).containsOnlyKeys("id", "title", "amount", "created_at", "requester", "status");
    }

    @Test
    void testOnlyTheNamedColumnsAreRead() {
        confirmTable(appInstanceId, newBinding(AppDataTableOperation.values()), Map.of("title", ColumnType.STRING));

        long rowId = insertRowOf(USER_A_ID, "Laptop");

        insertRowOf(USER_B_ID, "Phone");

        assertThat(listRows(KEY, null)).containsExactly(Map.of("id", rowId, "title", "Laptop"));
        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId, "title", "Desk"));
        assertThat(appTableExecutionFacade.insert(KEY, Map.of("title", "Chair")))
            .containsOnlyKeys("id", "title");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "requester", "status"
    })
    void testFiltersAndSortsRefuseAColumnThatIsNotNamed(String columnName) {
        confirmTable(appInstanceId, newBinding(AppDataTableOperation.values()), Map.of("title", ColumnType.STRING));

        insertRowOf(USER_A_ID, "Laptop");

        assertRefused(
            () -> list(KEY, List.of(List.of(filter(columnName, Operation.NOT_EMPTY, null)))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "'");
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    null, List.of(new DataTableRowSort(columnName, DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "'");
        assertOnlyTitles(
            appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    List.of(List.of(filter("title", Operation.EQUALS, "Laptop"))),
                    List.of(new DataTableRowSort("id", DataTableRowSort.Direction.ASC)), 10, 0)),
            "Laptop");
    }

    @Test
    void testListRefusesUnknownColumns() {
        assertRefused(
            () -> list(KEY, List.of(List.of(filter("missing", Operation.EQUALS, "x")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'missing'");
        assertRefused(
            () -> list(KEY, List.of(List.of(filter("ſtatus", Operation.EQUALS, "x")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    null, List.of(new DataTableRowSort("ctid", DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'ctid'");
    }

    @Test
    void testListRefusesFilterWithoutConditionAndValueTheColumnCannotHold() {
        assertRefused(
            () -> list(KEY, List.of(Arrays.asList((DataTableRowFilter) null))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> list(KEY, List.of(List.of(filter("amount", Operation.EQUALS, "secret-value")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY, new AppTableQueryDTO(null, Arrays.asList((DataTableRowSort) null), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        for (ExternalInvocationEvent event : captureRecordedEvents()) {
            assertThat(event.errorMessage()).doesNotContain("secret-value");
        }
    }

    @ParameterizedTest
    @CsvSource({
        "0,0", "-1,0", "201,0", "10,-1"
    })
    void testListRefusesLimitAndOffsetOutOfRange(int limit, int offset) {
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY, new AppTableQueryDTO(null, null, limit, offset)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 200
    })
    void testListAcceptsLimitInRange(int limit) {
        insertRowOf(USER_A_ID, "Laptop");

        AppTablePageDTO page = appTableExecutionFacade.list(
            KEY, new AppTableQueryDTO(null, null, limit, 0));

        assertOnlyOwnTitles(page, "Laptop");
    }

    @Test
    void testUpdateChangesOnlyTheValuesSent() {
        long rowId = insertRow(
            Map.of(
                "title", "Laptop", "amount", 5, "status", "Approved", "requester", String.valueOf(USER_A_ID),
                "created_at", "2026-01-01T10:00:00Z"));

        Map<String, Object> expectedValues = new HashMap<>(getRowValues(rowId));

        expectedValues.put("title", "Desk");

        Map<String, Object> row = appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk"));

        assertThat(row)
            .containsEntry("id", rowId)
            .containsEntry("title", "Desk")
            .containsEntry("status", "Approved");
        assertThat(getRowValues(rowId)).isEqualTo(expectedValues);
    }

    @Test
    void testUpdateClearsColumn() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        Map<String, Object> values = new HashMap<>();

        values.put("title", null);

        assertThat(appTableExecutionFacade.update(KEY, rowId, values)).containsEntry("title", null);
        assertThat(getRowValues(rowId)).containsEntry("title", null);
    }

    @Test
    void testUpdateWithoutValuesChangesNothing() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherRowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of())).containsEntry("title", "Laptop");
        assertThat(getRow(rowId)).isEqualTo(before);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, otherRowId, Map.of()),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testUpdateOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Stolen")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, 987654L, Map.of("title", "Stolen")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(getRow(rowId)).isEqualTo(before);
    }

    @Test
    void testUpdateOfRowThatChangesOwnerMeanwhileIs404() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        doAnswer(invocation -> {
            inNewTransaction(
                () -> dataTableRowService.updateRow(
                    requestsTableId, rowId, Map.of("requester", String.valueOf(USER_B_ID)), ENVIRONMENT_ID));

            return invocation.callRealMethod();
        }).when(dataTableRowFacade)
            .updateRow(anyLong(), anyLong(), anyMap(), anyLong());

        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Stolen")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(getRowValues(rowId))
            .containsEntry("title", "Laptop")
            .containsEntry("requester", String.valueOf(USER_B_ID));
    }

    @Test
    void testUpdateOfRowDeletedMeanwhileIs404() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        doAnswer(invocation -> {
            inNewTransaction(() -> dataTableRowService.deleteRow(requestsTableId, rowId, ENVIRONMENT_ID));

            return invocation.callRealMethod();
        }).when(dataTableRowFacade)
            .updateRow(anyLong(), anyLong(), anyMap(), anyLong());

        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOwnRow() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherOwnRowId = insertRowOf(USER_A_ID, "Desk");

        appTableExecutionFacade.delete(KEY, rowId);

        assertThat(dataTableRowService.getRow(requestsTableId, rowId, ENVIRONMENT_ID)).isNull();
        assertThat(getRow(otherOwnRowId)).isNotNull();
        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(getRow(rowId)).isEqualTo(before);
    }

    @Test
    void testWithoutOwnerColumnTheIdAloneDecides() {
        confirmTable(appInstanceId,
            new AppDataTableBindingDTO(
                KEY, requestsTableId, Set.of(AppDataTableOperation.values()), null, List.of("title"), Map.of()));

        long rowId = insertRowOf(USER_B_ID, "Phone");
        long otherRowId = insertRowOf(USER_A_ID, "Laptop");

        assertThat(countListed(KEY, null)).isEqualTo(2);
        assertThat(countListed(KEY, List.of(List.of()))).isEqualTo(2);
        assertThat(countListed(KEY, List.of(List.of(filter("title", Operation.EQUALS, "Phone"))))).isEqualTo(1);
        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .containsEntry("title", "Desk");

        appTableExecutionFacade.delete(KEY, rowId);

        assertThat(countRows()).isEqualTo(1);
        assertThat(getRowValues(otherRowId)).containsEntry("title", "Laptop");
    }

    @Test
    void testOperationDroppedByTheDeploymentVersionIsRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        bind(AppDataTableOperation.values());

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);
        TableNeed narrowNeed = AppTestFixture.toTableNeed(newBinding(AppDataTableOperation.READ));

        newAppTestFixture().publish(
            appInstance.getAppId(), new AppNeeds(Map.of(), Map.of(KEY, narrowNeed), Map.of(), Map.of()),
            AppTestFixture.INSTANCE_PROJECT_VERSION + 1);

        appDataTableService.confirm(appInstanceId, KEY, narrowNeed, requestsTableId, Map.of());

        assertThat(list(KEY, null)).isNotNull();

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?",
            AppTestFixture.INSTANCE_PROJECT_VERSION + 1, appInstance.getProjectDeploymentId());

        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertThat(list(KEY, null)).isNotNull();
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testOperationNotBoundIsRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        bind(AppDataTableOperation.READ, AppDataTableOperation.CREATE);

        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        bind(AppDataTableOperation.UPDATE);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(() -> summarize(null, null), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        assertThat(getRowValues(rowId)).containsEntry("title", "Laptop");
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testWithoutReadOnlyTheRowIdIsReturned() {
        bind(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        Map<String, Object> insertedRow = appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop"));

        assertThat(insertedRow).containsOnlyKeys("id");

        long rowId = (long) insertedRow.get("id");

        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId));
        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of())).isEqualTo(Map.of("id", rowId));
        assertThat(getRowValues(rowId)).containsEntry("title", "Desk");
    }

    @Test
    void testUnknownKeyIsRefused() {
        assertRefused(() -> list("missing", null), AppErrorType.APP_DATA_TABLE_NOT_FOUND);

        long otherAppInstanceId = insertAppInstance("other-app", AppHostingTarget.BYTECHEF);

        authenticateAs(otherAppInstanceId, USER_A_ID);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    @Test
    void testStorageLimitApplies() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        setMaxSizeBytes(1);

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "A much longer title")),
            AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED);

        assertThat(countRows()).isEqualTo(1);
        assertThat(getRowValues(rowId)).containsEntry("title", "Laptop");
    }

    @Test
    void testOwnerColumnDroppedAfterBindingRefusesEveryCall() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        dataTableService.removeColumn(requestsTableId, "requester", ENVIRONMENT_ID);

        assertEveryCallIsUnavailable(rowId);
    }

    @Test
    void testOwnerColumnOfOtherTypeAfterBindingRefusesEveryCall() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        dataTableService.removeColumn(requestsTableId, "requester", ENVIRONMENT_ID);
        dataTableService.addColumn(requestsTableId, new ColumnSpec("requester", ColumnType.BOOLEAN), ENVIRONMENT_ID);

        assertEveryCallIsUnavailable(rowId);
    }

    @Test
    void testServerSetColumnDroppedAfterBindingRefusesEveryCall() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        dataTableService.removeColumn(requestsTableId, "status", ENVIRONMENT_ID);

        assertEveryCallIsUnavailable(rowId);
    }

    @Test
    void testLinkColumnAddedAfterBindingIsNotShown() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        long targetTableId = createDataTable(WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING));

        createdDataTableIds.addFirst(createdDataTableIds.removeLast());

        dataTableService.addColumn(
            requestsTableId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetTableId, LinkDeleteRule.BLOCK, null)),
            ENVIRONMENT_ID);

        DataTableRow targetRow = dataTableRowService.insertRow(
            targetTableId, Map.of("name", "Berlin"), ENVIRONMENT_ID);

        dataTableRowService.updateRow(requestsTableId, rowId, Map.of("target", targetRow.id()), ENVIRONMENT_ID);

        Map<String, Object> listedRow = list(KEY, null).rows()
            .getFirst();

        assertThat(listedRow).containsEntry("title", "Laptop")
            .doesNotContainKey("target");
        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk"))).containsEntry("title", "Desk")
            .doesNotContainKey("target");
        assertThat(appTableExecutionFacade.insert(KEY, Map.of("title", "Phone"))).containsEntry("title", "Phone")
            .doesNotContainKey("target");
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("target", 1L)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        appTableExecutionFacade.delete(KEY, rowId);

        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testDeleteIsRefusedWhenALinkWouldBeCleared() {
        long linkingTableId = createLinkingTable(LinkDeleteRule.CLEAR);

        bind(AppDataTableOperation.values());

        assertOnlyDeleteIsRefused(linkingTableId);
    }

    @Test
    void testDeleteIsRefusedWhenALinkThatWouldBeClearedIsAddedAfterBinding() {
        assertOnlyDeleteIsRefused(createLinkingTable(LinkDeleteRule.CLEAR));
    }

    @Test
    void testDeleteIsRefusedWhenTheRuleOfALinkIsChangedAfterBinding() {
        long linkingTableId = createLinkingTable(LinkDeleteRule.BLOCK);

        bind(AppDataTableOperation.values());

        long rowId = insertRowOf(USER_A_ID, "Phone");

        appTableExecutionFacade.delete(KEY, rowId);

        changeDeleteRuleToClear(linkingTableId);

        assertOnlyDeleteIsRefused(linkingTableId);
    }

    @Test
    void testDeleteIsRefusedWhenOnlyTheSecondLinkWouldBeCleared() {
        createLinkingTable(LinkDeleteRule.BLOCK);

        assertOnlyDeleteIsRefused(createLinkingTable(LinkDeleteRule.CLEAR));
    }

    @Test
    void testDeleteWorksWhenALinkWouldBeClearedOnlyInAnotherEnvironment() {
        DataTable requestsDataTable = dataTableService.getDataTable(requestsTableId);

        dataTableService.createTable(
            WORKSPACE_ID, requestsDataTable.getName(), null, List.of(new ColumnSpec("title", ColumnType.STRING)),
            OTHER_ENVIRONMENT_ID);

        long linkingTableId = dataTableService.createTable(
            WORKSPACE_ID, "app_call_other_environment", null,
            List.of(
                new ColumnSpec(
                    "request", ColumnType.LINK, new LinkSpec(requestsTableId, LinkDeleteRule.CLEAR, null))),
            OTHER_ENVIRONMENT_ID);

        try {
            long rowId = insertRowOf(USER_A_ID, "Laptop");

            appTableExecutionFacade.delete(KEY, rowId);

            assertThat(countRows()).isZero();
        } finally {
            dataTableService.dropTable(linkingTableId, OTHER_ENVIRONMENT_ID);
            dataTableService.dropTable(requestsTableId, OTHER_ENVIRONMENT_ID);
        }
    }

    @Test
    void testDeleteIsRolledBackWhenTheRuleOfALinkChangesWhileItWaits() throws Exception {
        long linkingTableId = createLinkingTable(LinkDeleteRule.BLOCK);

        long rowId = insertRowOf(USER_A_ID, "Laptop");

        long linkingRowId = insertLinkingRow(linkingTableId, rowId);
        CountDownLatch ruleChangedLatch = new CountDownLatch(1);

        committedDataTableWebhookEvents.clear();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> ruleChange = executorService.submit(() -> inNewTransaction(() -> {
                changeDeleteRuleToClear(linkingTableId);

                ruleChangedLatch.countDown();

                waitUntilAnotherSessionWaitsForThisTransaction();
            }));

            assertThat(ruleChangedLatch.await(30, TimeUnit.SECONDS)).isTrue();

            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED,
                "Rows of this table cannot be deleted here, because other data would change.");

            ruleChange.get(30, TimeUnit.SECONDS);
        }

        assertThat(countRows()).isEqualTo(1);
        assertThat(getLinkedRowId(linkingTableId, linkingRowId)).isEqualTo(rowId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testRuleOfALinkCannotChangeBetweenADeleteAndItsCommit() throws Exception {
        long linkingTableId = createLinkingTable(LinkDeleteRule.BLOCK);

        long rowId = insertRowOf(USER_A_ID, "Laptop");

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            List<Future<?>> ruleChanges = new ArrayList<>();

            inNewTransaction(() -> {
                appTableExecutionFacade.delete(KEY, rowId);

                ruleChanges.add(executorService.submit(() -> changeDeleteRuleToClear(linkingTableId)));

                waitUntilAnotherSessionWaitsForThisTransaction();

                assertThat(dataTableService.getLinksTo(requestsTableId, ENVIRONMENT_ID))
                    .extracting(DataTableLinkColumn::getOnDelete)
                    .containsExactly(LinkDeleteRule.BLOCK);
            });

            for (Future<?> ruleChange : ruleChanges) {
                ruleChange.get(30, TimeUnit.SECONDS);
            }
        }

        assertThat(countRows()).isZero();
        assertThat(dataTableService.getLinksTo(requestsTableId, ENVIRONMENT_ID))
            .extracting(DataTableLinkColumn::getOnDelete)
            .containsExactly(LinkDeleteRule.CLEAR);
    }

    @Test
    void testDeleteOfALinkedRowIsRefusedWhileTheLinkBlocksIt() {
        long linkingTableId = createLinkingTable(LinkDeleteRule.BLOCK);

        long linkedRowId = insertRowOf(USER_A_ID, "Laptop");
        long otherUsersRowId = insertRowOf(USER_B_ID, "Phone");
        long freeRowId = insertRowOf(USER_A_ID, "Desk");

        long linkingRowId = insertLinkingRow(linkingTableId, linkedRowId);

        insertLinkingRow(linkingTableId, otherUsersRowId);

        committedDataTableWebhookEvents.clear();

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.delete(KEY, linkedRowId), AppErrorType.APP_DATA_TABLE_ROW_IN_USE,
            "This row is still used by other data and cannot be deleted.");
        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, otherUsersRowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(countRows()).isEqualTo(3);
        assertThat(getLinkedRowId(linkingTableId, linkingRowId)).isEqualTo(linkedRowId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();

        appTableExecutionFacade.delete(KEY, freeRowId);

        assertThat(countRows()).isEqualTo(2);
        assertOnlyOwnTitles(list(KEY, null), "Laptop");
        assertThat(appTableExecutionFacade.update(KEY, linkedRowId, Map.of("title", "Chair")))
            .containsEntry("title", "Chair");
        assertThat(appTableExecutionFacade.insert(KEY, Map.of("title", "Lamp"))).containsEntry("title", "Lamp");
    }

    @Test
    void testTableOfOtherWorkspaceIsRefused() {
        requestsTableId = createRequestsTable(OTHER_WORKSPACE_ID);

        confirmTable(appInstanceId, newBinding(AppDataTableOperation.values()));

        assertEveryCallIsUnavailable(insertRowOf(USER_A_ID, "Laptop"));
    }

    @Test
    void testTableDroppedAfterBindingIsRefused() {
        dataTableService.dropTable(requestsTableId, ENVIRONMENT_ID);

        createdDataTableIds.remove(requestsTableId);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testDroppedWritableColumnRefusesOnlyTheCallsThatSendIt() {
        confirmTable(
            appInstanceId, newBinding(AppDataTableOperation.values()),
            Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING));

        dataTableService.removeColumn(requestsTableId, "amount", ENVIRONMENT_ID);

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk", "amount", 5)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(appTableExecutionFacade.insert(KEY, Map.of("title", "Desk"))).containsEntry("title", "Desk");
        assertOnlyOwnTitles(list(KEY, null), "Desk");
    }

    @Test
    void testDisabledInstanceAndAppAreRefused() {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appInstanceService.updateEnabled(appInstanceId, false);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_DISABLED);
        assertRefused(() -> summarize(null, null), AppErrorType.APP_DISABLED);

        appInstanceService.updateEnabled(appInstanceId, true);
        appService.updateStatus(appInstance.getAppId(), AppStatus.SUSPENDED);

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")), AppErrorType.APP_DISABLED);

        assertThat(countRows()).isZero();
    }

    @Test
    void testKeyBasedPrincipalIsDenied() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        authenticateAs(appInstanceId, null);

        assertEveryCallIsDenied(rowId);
        assertThat(captureRecordedEvents()).hasSize(5)
            .allSatisfy(event -> {
                assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(event.userId()).isNull();
            });
    }

    @Test
    void testInstanceNotRunByByteChefIsDenied() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long vercelInstanceId = insertAppInstance("vercel-app", AppHostingTarget.VERCEL);

        confirmTable(vercelInstanceId, newBinding(AppDataTableOperation.values()));

        authenticateAs(vercelInstanceId, USER_A_ID);

        assertEveryCallIsDenied(rowId);
    }

    @Test
    void testRequestWithoutAppPrincipalIsDenied() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        SecurityContextHolder.clearContext();

        assertEveryCallIsDenied(rowId);
    }

    @ParameterizedTest
    @EnumSource(AppDataTableOperation.class)
    void testEveryCallIsRecordedWithTheCallerAndWithoutValues(AppDataTableOperation operation) {
        long rowId = insertRowOf(USER_A_ID, "secret-value");

        switch (operation) {
            case READ -> list(KEY, List.of(List.of(filter("title", Operation.EQUALS, "secret-value"))));
            case CREATE -> appTableExecutionFacade.insert(KEY, Map.of("title", "secret-value"));
            case UPDATE -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "secret-value"));
            case DELETE -> appTableExecutionFacade.delete(KEY, rowId);
            default -> throw new IllegalStateException("Unexpected operation " + operation);
        }

        List<ExternalInvocationEvent> events = captureRecordedEvents();

        assertThat(events).hasSize(1);

        ExternalInvocationEvent event = events.getFirst();

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        assertThat(event.type()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(event.source()).isEqualTo(ExternalInvocationSource.APP_DATA_TABLE);
        assertThat(event.kind()).isEqualTo(ExternalInvocationKind.COMPONENT);
        assertThat(event.invocationName()).isEqualTo(KEY);
        assertThat(event.operationName()).isEqualTo(operation.name());
        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
        assertThat(event.appId()).isEqualTo(appInstance.getAppId());
        assertThat(event.appInstanceId()).isEqualTo(appInstanceId);
        assertThat(event.workspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(event.environment()).isEqualTo(ENVIRONMENT_ID);
        assertThat(event.userId()).isEqualTo(USER_A_ID);
        assertThat(event.toString()).doesNotContain("secret-value");
    }

    @Test
    void testRefusedCallIsRecordedAsErrorWithoutValues() {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("status", "secret-value")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        List<ExternalInvocationEvent> events = captureRecordedEvents();

        assertThat(events).hasSize(1);

        ExternalInvocationEvent event = events.getFirst();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.userId()).isEqualTo(USER_A_ID);
        assertThat(event.errorType()).isEqualTo(ConfigurationException.class.getName());
        assertThat(event.errorMessage()).contains("'status'");
        assertThat(event.toString()).doesNotContain("secret-value");
    }

    @ParameterizedTest
    @MethodSource("unsafeNames")
    void testNamesSentByTheViewerAreCleanedAndCut(String name, String expectedName) {
        insertRowOf(USER_A_ID, "Laptop");

        assertRefusedWithName(
            () -> list(name, null), AppErrorType.APP_DATA_TABLE_NOT_FOUND, expectedName);
        assertRefusedWithName(
            () -> appTableExecutionFacade.insert(KEY, Map.of(name, "Desk")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, expectedName);
        assertRefusedWithName(
            () -> list(KEY, List.of(List.of(filter(name, Operation.EQUALS, "Desk")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, expectedName);

        List<ExternalInvocationEvent> events = captureRecordedEvents();

        assertThat(events).hasSize(3)
            .allSatisfy(event -> assertThat(event.errorMessage())
                .contains("'" + expectedName + "'")
                .doesNotContainPattern("\\p{Cc}")
                .hasSizeLessThan(512));
        assertThat(events)
            .extracting(ExternalInvocationEvent::invocationName)
            .containsExactly(expectedName, KEY, KEY);
    }

    @Test
    void testServerSetValueThatCannotBeStoredIsUnavailable() {
        bindWithStatus("Hidden\u0000constant");

        assertUnavailableWithoutValues(Map.of("title", "Desk"));
        assertUnavailableWithoutValues(Map.of("title", "Desk", "amount", "not a number"));

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testServerSetDateThatDoesNotExistIsUnavailable() {
        confirmTable(appInstanceId,
            new AppDataTableBindingDTO(
                KEY, requestsTableId, Set.of(AppDataTableOperation.values()), "requester", List.of("title"),
                Map.of(
                    "created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-02-30 10:00:00"))));

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
    }

    @Test
    void testInsertStartsWorkflowsOnceItIsStored() {
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop"));

        assertThat(committedDataTableWebhookEvents.getRows())
            .extracting(DataTableRow::id)
            .containsExactly((Long) row.get("id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "requester", "status"
    })
    void testInsertIsRolledBackWhenAColumnIsRenamedMeanwhile(String columnName) {
        beforeInsertRow(() -> dataTableService.renameColumn(requestsTableId, columnName, "renamed", ENVIRONMENT_ID));

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testInsertIsRolledBackWhenTheOwnerColumnIsDroppedMeanwhile() {
        beforeInsertRow(() -> dataTableService.removeColumn(requestsTableId, "requester", ENVIRONMENT_ID));

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testMissingValuesAndQueryAreRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, rowId, null),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.list(KEY, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.summarize(KEY, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThat(countRows()).isEqualTo(1);
        assertThat(captureRecordedEvents()).hasSize(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "external_id", "EXTERNAL_ID", "External_Id"
    })
    void testListRefusesTheExternalId(String columnName) {
        dataTableRowService.insertRow(requestsTableId, Map.of("title", "Laptop"), "external-1", ENVIRONMENT_ID);

        confirmTable(appInstanceId,
            new AppDataTableBindingDTO(
                KEY, requestsTableId, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of()));

        assertRefused(
            () -> list(KEY, List.of(List.of(filter(columnName, Operation.STARTS_WITH, "ext")))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "' is not a column of the data table");
        assertRefused(
            () -> appTableExecutionFacade.list(
                KEY,
                new AppTableQueryDTO(
                    null, List.of(new DataTableRowSort(columnName, DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "' is not a column of the data table");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"method\":\"insert\",\"key\":\"requests\",\"values\":{\"amount\":\"%s\"}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[" +
            "{\"column\":\"id\",\"operation\":\"EQUALS\",\"value\":\"%s\"}]]}}",
        "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[" +
            "{\"column\":\"amount\",\"operation\":\"EQUALS\",\"value\":\"%s\"}]]}}"
    })
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testCallWithANumberTextOutOfRangeIs400(String body) throws Exception {
        performCall(body.formatted("1e-100000000"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_REQUEST_INVALID"));

        assertThat(countRows()).isZero();
    }

    @Test
    void testSummarizeGivesEveryPersonTheTotalsOfTheirOwnRows() {
        insertRowOf(USER_A_ID, "Laptop", 10);
        insertRowOf(USER_A_ID, "Desk", 5);
        insertRowOf(USER_B_ID, "Laptop", 100);
        insertRowOf(USER_B_ID, "Phone", 1000);
        insertRow(Map.of("title", "Laptop", "amount", 10000));

        List<List<DataTableRowFilter>> conditions = List.of(
            List.of(filter("title", Operation.EQUALS, "Laptop")), List.of(filter("title", Operation.EQUALS, "Phone")));

        assertTotals(null, 2, 15);
        assertTotals(List.of(), 2, 15);
        assertTotals(List.of(List.of()), 2, 15);
        assertTotals(conditions, 1, 10);
        assertTotals(
            List.of(
                List.of(filter("requester", Operation.EQUALS, String.valueOf(USER_B_ID))),
                List.of(filter("title", Operation.EQUALS, "Phone"))),
            0, 0);

        authenticateAs(appInstanceId, USER_B_ID);

        assertTotals(null, 2, 1100);
        assertTotals(conditions, 2, 1100);
    }

    @Test
    void testSummarizeAddsTheOwnerConditionWhenTheNeedDoesNotNameTheOwnerColumn() {
        confirmTable(appInstanceId, newBinding(AppDataTableOperation.READ), Map.of("amount", ColumnType.NUMBER));

        insertRowOf(USER_A_ID, "Laptop", 10);
        insertRowOf(USER_B_ID, "Laptop", 100);

        assertTotals(null, 1, 10);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "requester", "status", "external_id", "missing"
    })
    void testSummarizeRefusesAColumnThatIsNotNamed(String columnName) {
        confirmTable(appInstanceId, newBinding(AppDataTableOperation.values()), Map.of("title", ColumnType.STRING));

        insertRowOf(USER_A_ID, "Laptop");

        String message = "'" + columnName + "' is not a column of the data table";

        assertRefusedWithMessage(
            () -> summarize(null, List.of(new GroupColumn(columnName, null)), COUNT_MEASURE, null), message);
        assertRefusedWithMessage(
            () -> summarize(null, List.of(), new Measure("largest", Function.MAXIMUM, columnName), null), message);
        assertRefusedWithMessage(
            () -> summarize(
                List.of(List.of(filter(columnName, Operation.NOT_EMPTY, null))), List.of(), COUNT_MEASURE, null),
            message);
    }

    @Test
    void testSummarizeTakesTheIdOnlyAsAFilter() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        insertRowOf(USER_A_ID, "Desk");

        String message = "'id' is not a column of the data table";

        assertRefusedWithMessage(
            () -> summarize(null, List.of(new GroupColumn("id", null)), COUNT_MEASURE, null), message);
        assertRefusedWithMessage(
            () -> summarize(null, List.of(), new Measure("largest", Function.MAXIMUM, "id"), null), message);

        AppTableSummaryDTO summary = summarize(
            List.of(List.of(filter("id", Operation.EQUALS, rowId))), List.of(), COUNT_MEASURE, null);

        assertThat(summary.groups()).extracting(Group::values)
            .containsExactly(Map.of("rows", 1L));
    }

    @ParameterizedTest
    @CsvSource({
        "ASC, Desk, Phone, Laptop", "DESC, Laptop, Phone, Desk"
    })
    void testSummarizeSortsByAMeasure(
        DataTableRowSort.Direction direction, String firstTitle, String secondTitle, String thirdTitle) {

        insertRowOf(USER_A_ID, "Laptop", 20);
        insertRowOf(USER_A_ID, "Desk", 5);
        insertRowOf(USER_A_ID, "Phone", 15);
        insertRowOf(USER_A_ID, "Laptop", 10);

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            KEY,
            new AppTableSummaryQueryDTO(
                null, List.of(new GroupColumn("title", null)), List.of(new Measure("total", Function.SUM, "amount")),
                List.of(new DataTableRowSort("total", direction)), 100, null));

        assertThat(summary.groups()).extracting(Group::keys)
            .containsExactly(
                Map.of("title", firstTitle), Map.of("title", secondTitle), Map.of("title", thirdTitle));
    }

    @Test
    void testSummarizeRefusesASortByAColumnThatIsNotNamed() {
        confirmTable(appInstanceId, newBinding(AppDataTableOperation.values()), Map.of("title", ColumnType.STRING));

        assertRefusedWithMessage(
            () -> appTableExecutionFacade.summarize(
                KEY,
                new AppTableSummaryQueryDTO(
                    null, List.of(new GroupColumn("title", null)), List.of(COUNT_MEASURE),
                    List.of(new DataTableRowSort("status", DataTableRowSort.Direction.ASC)), 100, null)),
            "Sort 'status' names neither a group column nor a measure");
    }

    @Test
    void testSummarizeRefusesAColumnInAnotherCase() {
        assertRefusedWithMessage(
            () -> summarize(null, List.of(new GroupColumn("Title", null)), COUNT_MEASURE, null),
            "The column 'Title' doesn't exist, use 'title'");
        assertRefusedWithMessage(
            () -> summarize(null, List.of(), new Measure("total", Function.SUM, "AMOUNT"), null),
            "The column 'AMOUNT' doesn't exist, use 'amount'");
    }

    @Test
    void testSummarizeUsesTheTimeZone() {
        insertRowAt("2026-11-30T23:30:00Z");

        AppTableSummaryDTO summary = summarize(null, "Europe/Zagreb");

        assertThat(summary.timeZone()).isEqualTo("Europe/Zagreb");
        assertThat(summary.groups()).extracting(Group::keys)
            .containsExactly(Map.of("created_at", LocalDate.of(2026, 12, 1)));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "Mars/Phobos", "Etc/Unknown", "UTC+5", "", " ", "SystemV/EST5EDT", "UTC"
    })
    void testSummarizeFallsBackToUtc(@Nullable String timeZone) {
        insertRowAt("2026-11-30T23:30:00Z");

        AppTableSummaryDTO summary = summarize(null, timeZone);

        assertThat(summary.timeZone()).isEqualTo("UTC");
        assertThat(summary.groups()).containsExactly(
            new Group(Map.of("created_at", LocalDate.of(2026, 11, 1)), Map.of("rows", 1L)));
    }

    @Test
    void testSummarizeCallAnswersDatesAsTextAndRefusesTheLimit() throws Exception {
        insertRowAt("2026-11-30T23:30:00Z");

        String body = "{\"method\":\"summarize\",\"key\":\"requests\",\"query\":{\"groupBy\":[" +
            "{\"column\":\"created_at\",\"unit\":\"MONTH\"}],\"measures\":[" +
            "{\"name\":\"first\",\"function\":\"MINIMUM\",\"column\":\"created_at\"}],\"limit\":%d}}";

        performCall(body.formatted(500))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.groups[0].keys.created_at").value("2026-11-01"))
            .andExpect(jsonPath("$.groups[0].values.first").value("2026-11-30T23:30:00Z"))
            .andExpect(jsonPath("$.isTruncated").value(false))
            .andExpect(jsonPath("$.timeZone").value("UTC"));

        for (int limit : List.of(0, 501)) {
            performCall(body.formatted(limit))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_REQUEST_INVALID"));
        }
    }

    private void assertEveryCallIsDenied(long rowId) {
        for (ThrowingCallable call : getEveryCall(rowId)) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }

        assertThat(countRows()).isEqualTo(1);
    }

    private void assertEveryCallIsUnavailable(long rowId) {
        DataTableRow before = getRow(rowId);

        for (ThrowingCallable call : getEveryCall(rowId)) {
            assertRefused(call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        }

        assertThat(countRows()).isEqualTo(1);
        assertThat(getRow(rowId)).isEqualTo(before);
    }

    private void assertOnlyDeleteIsRefused(long linkingTableId) {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long unlinkedRowId = insertRowOf(USER_A_ID, "Desk");
        long linkingRowId = insertLinkingRow(linkingTableId, rowId);

        DataTableRow before = getRow(rowId);

        committedDataTableWebhookEvents.clear();

        for (long refusedRowId : List.of(rowId, unlinkedRowId, 987654L)) {
            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.delete(KEY, refusedRowId),
                AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED,
                "Rows of this table cannot be deleted here, because other data would change.");
        }

        assertThat(countRows()).isEqualTo(2);
        assertThat(getRow(rowId)).isEqualTo(before);
        assertThat(getLinkedRowId(linkingTableId, linkingRowId)).isEqualTo(rowId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();

        assertOnlyOwnTitles(list(KEY, null), "Laptop", "Desk");
        assertThat(appTableExecutionFacade.insert(KEY, Map.of("title", "Lamp"))).containsEntry("title", "Lamp");
        assertThat(appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Chair")))
            .containsEntry("title", "Chair");
        assertThat(summarize(null, null)).isNotNull();
    }

    private static void assertOnlyOwnTitles(AppTablePageDTO page, String... titles) {
        assertThat(page.rows())
            .allSatisfy(row -> assertThat(row).containsEntry("requester", String.valueOf(USER_A_ID)))
            .extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    private static void assertOnlyTitles(AppTablePageDTO page, String... titles) {
        assertThat(page.rows()).extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    private static void assertRefused(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String... messageParts) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> {
                for (String messagePart : messageParts) {
                    assertThat(exception).hasMessageContaining(messagePart);
                }
            })
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private static void assertRefusedWithExactMessage(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String message) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private static void assertRefusedWithName(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String name) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'" + name + "'")
            .hasMessageNotContaining("\u0000")
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private static void assertRefusedWithMessage(ThrowingCallable throwingCallable, String message) {
        assertRefused(throwingCallable, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThatThrownBy(throwingCallable).hasMessage(message);
    }

    private void assertTotals(
        @Nullable List<List<DataTableRowFilter>> conditions, long expectedCount, long expectedTotal) {

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            KEY,
            new AppTableSummaryQueryDTO(
                conditions, List.of(), List.of(COUNT_MEASURE, new Measure("total", Function.SUM, "amount")), List.of(),
                100, null));

        List<Group> groups = summary.groups();

        assertThat(groups).hasSize(1);

        Group group = groups.getFirst();

        Map<String, @Nullable Object> values = group.values();

        assertThat(values.get("rows")).isEqualTo(expectedCount);
        assertThat(new BigDecimal(String.valueOf(values.get("total")))).isEqualByComparingTo(
            BigDecimal.valueOf(expectedTotal));
    }

    private void assertUnavailableWithoutValues(Map<String, Object> values) {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, values), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertThatThrownBy(() -> appTableExecutionFacade.insert(KEY, values))
            .hasMessageNotContainingAny("Hidden", "constant", "not a number");

        assertThat(captureRecordedEvents())
            .allSatisfy(
                event -> assertThat(event.errorMessage()).doesNotContain("Hidden", "constant", "not a number"));
    }

    private void authenticateAs(long instanceId, @Nullable Long userId) {
        AppInstance appInstance = appInstanceService.getAppInstance(instanceId);

        AppUser appUser = userId == null ? null : new AppUser(userId, "user" + userId);

        AppPrincipal appPrincipal = new AppPrincipal(
            TENANT_ID, appInstance.getAppId(), instanceId, WORKSPACE_ID, Environment.PRODUCTION, appUser);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new TestingAuthenticationToken(appPrincipal, null));
    }

    private void bind(AppDataTableOperation... operations) {
        confirmTable(appInstanceId, newBinding(operations));
    }

    private void beforeInsertRow(Runnable runnable) {
        doAnswer(invocation -> {
            inNewTransaction(runnable);

            return invocation.callRealMethod();
        }).when(dataTableRowFacade)
            .insertRow(anyLong(), anyMap(), anyLong());
    }

    private void bindWithStatus(String status) {
        confirmTable(appInstanceId,
            new AppDataTableBindingDTO(
                KEY, requestsTableId, Set.of(AppDataTableOperation.values()), "requester", List.of("title", "amount"),
                Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, status))));
    }

    private List<ExternalInvocationEvent> captureRecordedEvents() {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder, Mockito.atLeastOnce()).record(eventCaptor.capture());

        return eventCaptor.getAllValues();
    }

    private long countListed(String key, @Nullable List<List<DataTableRowFilter>> conditions) {
        AppTablePageDTO page = list(key, conditions);

        return page.total();
    }

    private long countRows() {
        List<DataTableRow> dataTableRows = dataTableRowService.listRows(requestsTableId, 100, 0, ENVIRONMENT_ID);

        return dataTableRows.size();
    }

    private AppDataTable confirmTable(long targetAppInstanceId, AppDataTableBindingDTO binding) {
        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(binding.dataTableId(), ENVIRONMENT_ID)
            .orElseThrow();

        Map<String, ColumnType> columns = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columns.put(columnSpec.name(), columnSpec.type());
        }

        return confirmTable(targetAppInstanceId, binding, columns);
    }

    private AppDataTable confirmTable(
        long targetAppInstanceId, AppDataTableBindingDTO binding, Map<String, ColumnType> columns) {

        AppDataTable appDataTable = AppTestFixture.confirmTable(
            appDataTableService, targetAppInstanceId, binding, columns);

        newAppTestFixture().nameConfirmedNeeds(targetAppInstanceId);

        return appDataTable;
    }

    private AppTestFixture newAppTestFixture() {
        return new AppTestFixture(appInstanceService, appService, appVersionService, jdbcTemplate);
    }

    private long insertAppInstance(String name, AppHostingTarget hostingTarget) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(1L);
        app.setProjectId(WORKSPACE_ID);

        App createdApp = appService.create(app);

        AppTestFixture appTestFixture = newAppTestFixture();

        AppInstance createdInstance = appTestFixture.insertAppInstance(
            Objects.requireNonNull(createdApp.getId()), Environment.PRODUCTION, hostingTarget);

        return Objects.requireNonNull(createdInstance.getId());
    }

    private void changeDeleteRuleToClear(long linkingTableId) {
        dataTableService.changeLinkColumn(
            linkingTableId, "request", new LinkSpec(requestsTableId, LinkDeleteRule.CLEAR, null), ENVIRONMENT_ID);
    }

    private long createDataTable(long workspaceId, ColumnSpec... columnSpecs) {
        long dataTableId = dataTableService.createTable(
            workspaceId, "app_call_table_" + (++tableCounter), null, List.of(columnSpecs), ENVIRONMENT_ID);

        createdDataTableIds.add(dataTableId);

        return dataTableId;
    }

    private long createLinkingTable(LinkDeleteRule linkDeleteRule) {
        return createDataTable(
            WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("request", ColumnType.LINK, new LinkSpec(requestsTableId, linkDeleteRule, null)));
    }

    private long createRequestsTable(long workspaceId) {
        return createDataTable(
            workspaceId, new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("created_at", ColumnType.DATE_TIME), new ColumnSpec("requester", ColumnType.STRING),
            new ColumnSpec("status", ColumnType.STRING));
    }

    private static DataTableRowFilter filter(String column, Operation operation, @Nullable Object value) {
        return new DataTableRowFilter(column, operation, value);
    }

    private List<ThrowingCallable> getEveryCall(long rowId) {
        return List.of(
            () -> list(KEY, null), () -> summarize(null, null),
            () -> appTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.delete(KEY, rowId));
    }

    private Map<String, Object> getExpectedRow(long rowId) {
        Map<String, Object> expectedRow = new HashMap<>(getRowValues(rowId));

        expectedRow.put("id", rowId);

        return expectedRow;
    }

    private DataTableRow getRow(long rowId) {
        return Objects.requireNonNull(dataTableRowService.getRow(requestsTableId, rowId, ENVIRONMENT_ID));
    }

    private Map<String, Object> getRowValues(long rowId) {
        DataTableRow dataTableRow = getRow(rowId);

        return dataTableRow.values();
    }

    private Object getLinkedRowId(long linkingTableId, long linkingRowId) {
        DataTableRow linkingRow = Objects.requireNonNull(
            dataTableRowService.getRow(linkingTableId, linkingRowId, ENVIRONMENT_ID));

        Map<String, Object> values = linkingRow.values();

        return values.get("request");
    }

    private void waitUntilAnotherSessionWaitsForThisTransaction() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        long waitingLockCount = 0;

        while (waitingLockCount == 0) {
            assertThat(System.nanoTime() - deadline)
                .as("No other session waits for this transaction")
                .isNegative();

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));

            waitingLockCount = Objects.requireNonNull(
                jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM pg_locks WHERE NOT granted AND pg_backend_pid() = ANY(pg_blocking_pids(pid))",
                    Long.class));
        }
    }

    private void inNewTransaction(Runnable runnable) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(status -> runnable.run());
    }

    private long insertLinkingRow(long linkingTableId, long rowId) {
        DataTableRow linkingRow = dataTableRowService.insertRow(
            linkingTableId, Map.of("name", "Order", "request", rowId), ENVIRONMENT_ID);

        return linkingRow.id();
    }

    private long insertRow(Map<String, Object> values) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(requestsTableId, values, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private long insertRowOf(long userId, String title) {
        return insertRow(Map.of("title", title, "requester", String.valueOf(userId)));
    }

    private long insertRowOf(long userId, String title, int amount) {
        return insertRow(Map.of("title", title, "requester", String.valueOf(userId), "amount", amount));
    }

    private void insertRowAt(String createdAt) {
        insertRow(Map.of("created_at", createdAt, "requester", String.valueOf(USER_A_ID)));
    }

    private AppTablePageDTO list(String key, @Nullable List<List<DataTableRowFilter>> conditions) {
        return appTableExecutionFacade.list(key, new AppTableQueryDTO(conditions, null, 100, 0));
    }

    private List<Map<String, Object>> listRows(String key, @Nullable List<List<DataTableRowFilter>> conditions) {
        AppTablePageDTO page = list(key, conditions);

        return page.rows();
    }

    private AppDataTableBindingDTO newBinding(AppDataTableOperation... operations) {
        return new AppDataTableBindingDTO(
            KEY, requestsTableId, Set.of(operations), "requester", List.of("title", "amount"),
            Map.of(
                "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"),
                "created_at", new AppServerSetValue(AppServerSetValueType.NOW, null)));
    }

    private ResultActions performCall(String body) throws Exception {
        ApplicationProperties callApplicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = callApplicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(1000);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppPrincipal appPrincipal = new AppPrincipal(
            TENANT_ID, appInstance.getAppId(), appInstanceId, WORKSPACE_ID, Environment.PRODUCTION,
            new AppUser(USER_A_ID, "user"));

        MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                new ByteChefAppCallApiController(
                    callApplicationProperties, Mockito.mock(AppWorkflowExecutionFacade.class), id -> appPrincipal,
                    Mockito.mock(ByteChefAppPreviewReportFacade.class), Mockito.mock(ByteChefAppPublishFacade.class),
                    Mockito.mock(ByteChefAppSourceFacade.class), appTableExecutionFacade, objectMapper))
            .build();

        return mockMvc.perform(
            post("/internal/bytechef-app-instances/{id}/calls", appInstanceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private AppTableSummaryDTO summarize(
        @Nullable List<List<DataTableRowFilter>> conditions, @Nullable String timeZone) {

        return summarize(
            conditions, List.of(new GroupColumn("created_at", Unit.MONTH)), COUNT_MEASURE, timeZone);
    }

    private AppTableSummaryDTO summarize(
        @Nullable List<List<DataTableRowFilter>> conditions, List<GroupColumn> groupColumns, Measure measure,
        @Nullable String timeZone) {

        return appTableExecutionFacade.summarize(
            KEY,
            new AppTableSummaryQueryDTO(conditions, groupColumns, List.of(measure), List.of(), 100, timeZone));
    }

    private void setMaxSizeBytes(long maxSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        dataTable.setMaxSizeBytes(maxSizeBytes);
    }

    private static Stream<Arguments> unsafeNames() {
        String longName = "n".repeat(5000);

        return Stream.of(
            Arguments.of("sta\u0000tus", "sta?tus"),
            Arguments.of("sta\r\n\u0085tus", "sta???tus"),
            Arguments.of(longName, longName.substring(0, 100)),
            Arguments.of("n".repeat(99) + "\uD83D\uDE00", "n".repeat(99)));
    }

    static class CommittedDataTableWebhookEvents {

        private final List<DataTableRow> rows = new CopyOnWriteArrayList<>();

        void clear() {
            rows.clear();
        }

        List<DataTableRow> getRows() {
            return List.copyOf(rows);
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        public void onDataTableWebhookEvent(DataTableWebhookEvent event) {
            rows.addAll(event.getRows());
        }
    }
}
