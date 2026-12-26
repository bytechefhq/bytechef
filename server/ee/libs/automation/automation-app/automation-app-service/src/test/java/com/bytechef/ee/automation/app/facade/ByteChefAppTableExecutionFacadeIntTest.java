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
import com.bytechef.ee.automation.app.dto.ByteChefAppTablePageDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppTableQueryDTO;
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
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.sql.Timestamp;
import java.time.Instant;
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
    ByteChefAppTableExecutionFacadeIntTest.CommittedDataTableWebhookEvents.class
})
class ByteChefAppTableExecutionFacadeIntTest {

    private static final int ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    private static final String KEY = "requests";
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
    private ByteChefAppTableExecutionFacade byteChefAppTableExecutionFacade;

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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop", "status", "Approved")),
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, values), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "'" + columnName + "'");
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, values),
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
                () -> byteChefAppTableExecutionFacade.insert(KEY, sentValues),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'TITLE' doesn't exist, use 'title'");
            assertRefused(
                () -> byteChefAppTableExecutionFacade.update(KEY, rowId, sentValues),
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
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
        Map<String, Object> row = byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop", "amount", 12));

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

        Map<String, Object> row = byteChefAppTableExecutionFacade.insert("numbers", Map.of("title", "Laptop"));

        assertThat(String.valueOf(row.get("owner_id"))).startsWith("41");
        assertThat(String.valueOf(row.get("created_by"))).startsWith("41");
        assertThat(row.get("created_on")).isNotNull();
        assertThat(countListed("numbers", null)).isEqualTo(1);

        authenticateAs(appInstanceId, USER_B_ID);

        assertThat(countListed("numbers", null)).isZero();
        assertRefused(
            () -> byteChefAppTableExecutionFacade.delete("numbers", (long) row.get("id")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testInsertWithoutValuesStoresOwnerAndServerSetValues() {
        Map<String, Object> row = byteChefAppTableExecutionFacade.insert(KEY, Map.of());

        assertThat(row)
            .containsEntry("title", null)
            .containsEntry("status", "Waiting")
            .containsEntry("requester", String.valueOf(USER_A_ID));
    }

    @Test
    void testInsertRefusesValueTheColumnCannotHold() {
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("amount", "secret-value")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "amount");
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", List.of("a"))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "title");
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "a\u0000b")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("amount", "1e200")),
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

        ByteChefAppTablePageDTO page = list(KEY, List.of(List.of(filter("title", Operation.NOT_EMPTY, null))));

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

        ByteChefAppTablePageDTO page = byteChefAppTableExecutionFacade.list(
            KEY,
            new ByteChefAppTableQueryDTO(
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
            ByteChefAppTablePageDTO page = byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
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
        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId, "title", "Desk"));
        assertThat(byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Chair")))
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
                    null, List.of(new DataTableRowSort(columnName, DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "'");
        assertOnlyTitles(
            byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY, new ByteChefAppTableQueryDTO(null, Arrays.asList((DataTableRowSort) null), 10, 0)),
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY, new ByteChefAppTableQueryDTO(null, null, limit, offset)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 200
    })
    void testListAcceptsLimitInRange(int limit) {
        insertRowOf(USER_A_ID, "Laptop");

        ByteChefAppTablePageDTO page = byteChefAppTableExecutionFacade.list(
            KEY, new ByteChefAppTableQueryDTO(null, null, limit, 0));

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

        Map<String, Object> row = byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk"));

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

        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, values)).containsEntry("title", null);
        assertThat(getRowValues(rowId)).containsEntry("title", null);
    }

    @Test
    void testUpdateWithoutValuesChangesNothing() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherRowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of())).containsEntry("title", "Laptop");
        assertThat(getRow(rowId)).isEqualTo(before);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, otherRowId, Map.of()),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testUpdateOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Stolen")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, 987654L, Map.of("title", "Stolen")),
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
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Stolen")),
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
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOwnRow() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherOwnRowId = insertRowOf(USER_A_ID, "Desk");

        byteChefAppTableExecutionFacade.delete(KEY, rowId);

        assertThat(dataTableRowService.getRow(requestsTableId, rowId, ENVIRONMENT_ID)).isNull();
        assertThat(getRow(otherOwnRowId)).isNotNull();
        assertRefused(
            () -> byteChefAppTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> byteChefAppTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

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
        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .containsEntry("title", "Desk");

        byteChefAppTableExecutionFacade.delete(KEY, rowId);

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

        appDataTableService.confirm(appInstanceId, KEY, narrowNeed, requestsTableId);

        assertThat(list(KEY, null)).isNotNull();

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?",
            AppTestFixture.INSTANCE_PROJECT_VERSION + 1, appInstance.getProjectDeploymentId());

        assertRefused(
            () -> byteChefAppTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertThat(list(KEY, null)).isNotNull();
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testOperationNotBoundIsRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        bind(AppDataTableOperation.READ, AppDataTableOperation.CREATE);

        assertRefused(
            () -> byteChefAppTableExecutionFacade.delete(KEY, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        bind(AppDataTableOperation.UPDATE);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        assertThat(getRowValues(rowId)).containsEntry("title", "Laptop");
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testWithoutReadOnlyTheRowIdIsReturned() {
        bind(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        Map<String, Object> insertedRow = byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop"));

        assertThat(insertedRow).containsOnlyKeys("id");

        long rowId = (long) insertedRow.get("id");

        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId));
        assertThat(byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of())).isEqualTo(Map.of("id", rowId));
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "A much longer title")),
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
    void testLinkColumnAddedAfterBindingRefusesEveryCall() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        long targetTableId = createDataTable(WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING));

        createdDataTableIds.addFirst(createdDataTableIds.removeLast());

        dataTableService.addColumn(
            requestsTableId,
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetTableId, LinkDeleteRule.BLOCK, null)),
            ENVIRONMENT_ID);

        assertEveryCallIsUnavailable(rowId);
    }

    @Test
    void testTableTargetedByLinkColumnAfterBindingRefusesEveryCall() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        createDataTable(
            WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("request", ColumnType.LINK, new LinkSpec(requestsTableId, LinkDeleteRule.CLEAR, null)));

        assertEveryCallIsUnavailable(rowId);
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testDroppedWritableColumnRefusesOnlyTheCallsThatSendIt() {
        confirmTable(
            appInstanceId, newBinding(AppDataTableOperation.values()),
            Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING));

        dataTableService.removeColumn(requestsTableId, "amount", ENVIRONMENT_ID);

        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk", "amount", 5)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk"))).containsEntry("title", "Desk");
        assertOnlyOwnTitles(list(KEY, null), "Desk");
    }

    @Test
    void testDisabledInstanceAndAppAreRefused() {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appInstanceService.updateEnabled(appInstanceId, false);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_DISABLED);

        appInstanceService.updateEnabled(appInstanceId, true);
        appService.updateStatus(appInstance.getAppId(), AppStatus.SUSPENDED);

        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")), AppErrorType.APP_DISABLED);

        assertThat(countRows()).isZero();
    }

    @Test
    void testKeyBasedPrincipalIsDenied() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        authenticateAs(appInstanceId, null);

        assertEveryCallIsDenied(rowId);
        assertThat(captureRecordedEvents()).hasSize(4)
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
            case CREATE -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "secret-value"));
            case UPDATE -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "secret-value"));
            case DELETE -> byteChefAppTableExecutionFacade.delete(KEY, rowId);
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("status", "secret-value")),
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of(name, "Desk")),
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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
    }

    @Test
    void testInsertStartsWorkflowsOnceItIsStored() {
        Map<String, Object> row = byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop"));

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
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testInsertIsRolledBackWhenTheOwnerColumnIsDroppedMeanwhile() {
        beforeInsertRow(() -> dataTableService.removeColumn(requestsTableId, "requester", ENVIRONMENT_ID));

        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testMissingValuesAndQueryAreRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, null),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> byteChefAppTableExecutionFacade.list(KEY, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThat(countRows()).isEqualTo(1);
        assertThat(captureRecordedEvents()).hasSize(3);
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
            () -> byteChefAppTableExecutionFacade.list(
                KEY,
                new ByteChefAppTableQueryDTO(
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

    private static void assertOnlyOwnTitles(ByteChefAppTablePageDTO page, String... titles) {
        assertThat(page.rows())
            .allSatisfy(row -> assertThat(row).containsEntry("requester", String.valueOf(USER_A_ID)))
            .extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    private static void assertOnlyTitles(ByteChefAppTablePageDTO page, String... titles) {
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

    private static void assertRefusedWithName(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String name) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'" + name + "'")
            .hasMessageNotContaining("\u0000")
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private void assertUnavailableWithoutValues(Map<String, Object> values) {
        assertRefused(
            () -> byteChefAppTableExecutionFacade.insert(KEY, values), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertThatThrownBy(() -> byteChefAppTableExecutionFacade.insert(KEY, values))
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
        ByteChefAppTablePageDTO page = list(key, conditions);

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

    private long createDataTable(long workspaceId, ColumnSpec... columnSpecs) {
        long dataTableId = dataTableService.createTable(
            workspaceId, "app_call_table_" + (++tableCounter), null, List.of(columnSpecs), ENVIRONMENT_ID);

        createdDataTableIds.add(dataTableId);

        return dataTableId;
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
            () -> list(KEY, null), () -> byteChefAppTableExecutionFacade.insert(KEY, Map.of("title", "Desk")),
            () -> byteChefAppTableExecutionFacade.update(KEY, rowId, Map.of("title", "Desk")),
            () -> byteChefAppTableExecutionFacade.delete(KEY, rowId));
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

    private void inNewTransaction(Runnable runnable) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(status -> runnable.run());
    }

    private long insertRow(Map<String, Object> values) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(requestsTableId, values, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private long insertRowOf(long userId, String title) {
        return insertRow(Map.of("title", title, "requester", String.valueOf(userId)));
    }

    private ByteChefAppTablePageDTO list(String key, @Nullable List<List<DataTableRowFilter>> conditions) {
        return byteChefAppTableExecutionFacade.list(key, new ByteChefAppTableQueryDTO(conditions, null, 100, 0));
    }

    private List<Map<String, Object>> listRows(String key, @Nullable List<List<DataTableRowFilter>> conditions) {
        ByteChefAppTablePageDTO page = list(key, conditions);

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
                    Mockito.mock(ByteChefAppSourceFacade.class), byteChefAppTableExecutionFacade, objectMapper))
            .build();

        return mockMvc.perform(
            post("/internal/bytechef-app-instances/{id}/calls", appInstanceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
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
