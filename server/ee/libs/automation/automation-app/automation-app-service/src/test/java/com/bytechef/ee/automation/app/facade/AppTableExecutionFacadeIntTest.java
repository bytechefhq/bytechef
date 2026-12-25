/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertNothingHidden;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertOnlyPlainValues;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertOnlyTitles;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefused;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefusedWithExactMessage;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefusedWithMessage;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.assertRefusedWithName;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.callThenRun;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.customerConditions;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.filter;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getCustomerColumns;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getExpectedRefusal;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getLogEvents;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getOptionIds;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getRefusal;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getRowCountsByCustomer;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getStatements;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.linkTo;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.newExpectedCustomer;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.newStandaloneNeed;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.newTicketsNeed;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.runThenCall;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.withCallerId;
import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.withWritableColumns;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppTableTestHelper.CommittedDataTableWebhookEvents;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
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
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.InstanceOfAssertFactories;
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
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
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
    CommittedDataTableWebhookEvents.class
})
class AppTableExecutionFacadeIntTest {

    private static final Measure COUNT_MEASURE = new Measure("rows", Function.COUNT, null);
    private static final int ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    private static final String KEY = "requests";
    private static final String NO_OWN_ROWS_MESSAGE =
        "The live version of the app has no owner column for 'tickets', so there are no own rows.";
    private static final int OTHER_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String OWN_ROWS_ONLY_MESSAGE =
        "Each person sees only their own rows of 'tickets'. Ask for rows=OWN.";
    private static final String TENANT_ID = "public";
    private static final String TICKETS_KEY = "tickets";
    private static final String TICKETS_LIST_BODY = "{\"method\":\"list\",\"key\":\"tickets\"}";
    private static final long USER_A_ID = 41L;
    private static final long USER_B_ID = 42L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @MockitoSpyBean
    private AppReachResolver appReachResolver;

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

    @MockitoSpyBean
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
    private final Set<String> customerNames = new HashSet<>();
    private long customersTableId;
    private long requestsTableId;
    private int tableCounter;
    private long ticketsTableId;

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

        Mockito.reset(dataTableRowFacade, dataTableRowService, externalInvocationRecorder);
    }

    @Test
    void testInsertRefusesNonWritableColumn() {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop", "status", "Approved")),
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
            () -> appTableExecutionFacade.insert(KEY, null, values), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "'" + columnName + "'");
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, values),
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
                () -> appTableExecutionFacade.insert(KEY, null, sentValues),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column 'TITLE' doesn't exist, use 'title'");
            assertRefused(
                () -> appTableExecutionFacade.update(KEY, null, rowId, sentValues),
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
                KEY, null,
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
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop", "amount", 12));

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

        Map<String, Object> row = appTableExecutionFacade.insert("numbers", null, Map.of("title", "Laptop"));

        assertThat(String.valueOf(row.get("owner_id"))).startsWith("41");
        assertThat(String.valueOf(row.get("created_by"))).startsWith("41");
        assertThat(row.get("created_on")).isNotNull();
        assertThat(countListed("numbers", null)).isEqualTo(1);

        authenticateAs(appInstanceId, USER_B_ID);

        assertThat(countListed("numbers", null)).isZero();
        assertRefused(
            () -> appTableExecutionFacade.delete("numbers", null, (long) row.get("id")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testInsertWithoutValuesStoresOwnerAndServerSetValues() {
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, null, Map.of());

        assertThat(row)
            .containsEntry("title", null)
            .containsEntry("status", "Waiting")
            .containsEntry("requester", String.valueOf(USER_A_ID));
    }

    @Test
    void testAWholeNumberThatJavaScriptCannotHoldIsStoredAndFoundExactly() throws Exception {
        String answer = getAnswer(
            "{\"method\":\"insert\",\"key\":\"requests\",\"values\":{\"amount\":9007199254740993}}");

        assertThat(answer).contains("\"amount\":\"9007199254740993\"");

        String listBody = "{\"method\":\"list\",\"key\":\"requests\",\"query\":{\"conditions\":[[" +
            "{\"column\":\"amount\",\"operation\":\"EQUALS\",\"value\":%s}]]}}";

        performCall(listBody.formatted("9007199254740993"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(1));
        performCall(listBody.formatted("9007199254740992"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void testInsertRefusesValueTheColumnCannotHold() {
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("amount", "secret-value")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "amount");
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", List.of("a"))),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "title");
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "a\u0000b")),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("amount", "1e200")),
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
            KEY, null,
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
                KEY, null,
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
        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId, "title", "Desk"));
        assertThat(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Chair")))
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
                KEY, null,
                new AppTableQueryDTO(
                    null, List.of(new DataTableRowSort(columnName, DataTableRowSort.Direction.ASC)), 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'" + columnName + "'");
        assertOnlyTitles(
            appTableExecutionFacade.list(
                KEY, null,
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
                KEY, null,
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
                KEY, null, new AppTableQueryDTO(null, Arrays.asList((DataTableRowSort) null), 10, 0)),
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
                KEY, null, new AppTableQueryDTO(null, null, limit, offset)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 200
    })
    void testListAcceptsLimitInRange(int limit) {
        insertRowOf(USER_A_ID, "Laptop");

        AppTablePageDTO page = appTableExecutionFacade.list(
            KEY, null, new AppTableQueryDTO(null, null, limit, 0));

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

        Map<String, Object> row = appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk"));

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

        assertThat(appTableExecutionFacade.update(KEY, null, rowId, values)).containsEntry("title", null);
        assertThat(getRowValues(rowId)).containsEntry("title", null);
    }

    @Test
    void testUpdateWithoutValuesChangesNothing() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherRowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of())).containsEntry("title", "Laptop");
        assertThat(getRow(rowId)).isEqualTo(before);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, otherRowId, Map.of()),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testUpdateOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Stolen")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, 987654L, Map.of("title", "Stolen")),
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
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Stolen")),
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
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOwnRow() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");
        long otherOwnRowId = insertRowOf(USER_A_ID, "Desk");

        appTableExecutionFacade.delete(KEY, null, rowId);

        assertThat(dataTableRowService.getRow(requestsTableId, rowId, ENVIRONMENT_ID)).isNull();
        assertThat(getRow(otherOwnRowId)).isNotNull();
        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, null, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
    }

    @Test
    void testDeleteOtherUsersRowIs404() {
        long rowId = insertRowOf(USER_B_ID, "Phone");

        DataTableRow before = getRow(rowId);

        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, null, rowId), AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(getRow(rowId)).isEqualTo(before);
    }

    @Test
    void testARowWithoutAnOwnerBelongsToNobody() {
        long rowId = insertRow(Map.of("title", "Ownerless"));
        long emptyOwnerRowId = insertRow(Map.of("title", "Empty owner", "requester", ""));

        for (long ownerlessRowId : List.of(rowId, emptyOwnerRowId)) {
            DataTableRow before = getRow(ownerlessRowId);

            assertRefused(
                () -> appTableExecutionFacade.update(KEY, null, ownerlessRowId, Map.of("title", "Taken")),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
            assertRefused(
                () -> appTableExecutionFacade.delete(KEY, null, ownerlessRowId),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

            assertThat(getRow(ownerlessRowId)).isEqualTo(before);
        }

        assertThat(countListed(KEY, null)).isZero();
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
        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")))
            .containsEntry("title", "Desk");

        appTableExecutionFacade.delete(KEY, null, rowId);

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
            () -> appTableExecutionFacade.delete(KEY, null, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertThat(list(KEY, null)).isNotNull();
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testOperationNotBoundIsRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        bind(AppDataTableOperation.READ, AppDataTableOperation.CREATE);

        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, null, rowId), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        bind(AppDataTableOperation.UPDATE);

        assertRefused(() -> list(KEY, null), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(() -> summarize(null, null), AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);

        assertThat(getRowValues(rowId)).containsEntry("title", "Laptop");
        assertThat(countRows()).isEqualTo(1);
    }

    @Test
    void testWithoutReadOnlyTheRowIdIsReturned() {
        bind(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        Map<String, Object> insertedRow = appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop"));

        assertThat(insertedRow).containsOnlyKeys("id");

        long rowId = (long) insertedRow.get("id");

        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")))
            .isEqualTo(Map.of("id", rowId));
        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of())).isEqualTo(Map.of("id", rowId));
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "A much longer title")),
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
        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")))
            .containsEntry("title", "Desk")
            .doesNotContainKey("target");
        assertThat(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Phone"))).containsEntry("title", "Phone")
            .doesNotContainKey("target");
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("target", 1L)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        appTableExecutionFacade.delete(KEY, null, rowId);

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

        appTableExecutionFacade.delete(KEY, null, rowId);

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

            appTableExecutionFacade.delete(KEY, null, rowId);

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
                () -> appTableExecutionFacade.delete(KEY, null, rowId), AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED,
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
                appTableExecutionFacade.delete(KEY, null, rowId);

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
            () -> appTableExecutionFacade.delete(KEY, null, linkedRowId), AppErrorType.APP_DATA_TABLE_ROW_IN_USE,
            "This row is still used by other data and cannot be deleted.");
        assertRefused(
            () -> appTableExecutionFacade.delete(KEY, null, otherUsersRowId),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        assertThat(countRows()).isEqualTo(3);
        assertThat(getLinkedRowId(linkingTableId, linkingRowId)).isEqualTo(linkedRowId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();

        appTableExecutionFacade.delete(KEY, null, freeRowId);

        assertThat(countRows()).isEqualTo(2);
        assertOnlyOwnTitles(list(KEY, null), "Laptop");
        assertThat(appTableExecutionFacade.update(KEY, null, linkedRowId, Map.of("title", "Chair")))
            .containsEntry("title", "Chair");
        assertThat(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Lamp"))).containsEntry("title", "Lamp");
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testDroppedWritableColumnRefusesOnlyTheCallsThatSendIt() {
        confirmTable(
            appInstanceId, newBinding(AppDataTableOperation.values()),
            Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING));

        dataTableService.removeColumn(requestsTableId, "amount", ENVIRONMENT_ID);

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk", "amount", 5)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk"))).containsEntry("title", "Desk");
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")), AppErrorType.APP_DISABLED);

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
    void testEveryCallOfAStandaloneAppWorksWithoutAPerson() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), null);

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Laptop");
        assertThat(
            appTableExecutionFacade.insert(
                TICKETS_KEY, AppTableRows.ALL, Map.of("title", "Desk", "customer", customerId)))
                    .containsEntry("title", "Desk");
        assertThat(
            appTableExecutionFacade.update(TICKETS_KEY, AppTableRows.ALL, ticketId, Map.of("title", "Phone")))
                .containsEntry("title", "Phone");
        assertThat(getRowCount(AppTableRows.ALL)).isEqualTo(2);
        assertThat(getOptionIds(getOptions(AppTableRows.ALL))).containsExactly(customerId);

        appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.ALL, ticketId);

        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Desk");
        assertThat(captureRecordedEvents()).hasSize(7)
            .allSatisfy(event -> {
                assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
                assertThat(event.appInstanceId()).isEqualTo(appInstanceId);
                assertThat(event.userId()).isNull();
            })
            .extracting(ExternalInvocationEvent::operationName)
            .containsExactly("READ", "CREATE", "UPDATE", "SUMMARIZE", "OPTIONS", "DELETE", "READ");
    }

    @ParameterizedTest
    @EnumSource(AppTableRows.class)
    void testEveryCallThatDependsOnThePersonIsRefusedWithoutOne(AppTableRows rows) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        TableNeed ticketsNeed = rows == AppTableRows.OWN
            ? newStandaloneNeed("requester", AppDataTableOperation.values())
            : withCallerId(newStandaloneNeed(null, AppDataTableOperation.values()));

        useStandaloneApp(ticketsNeed, null);

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        assertEveryStandaloneCallIsRefused(
            rows, ticketId, AppErrorType.APP_USER_REQUIRED, "The data table 'tickets' needs a signed-in person.");

        assertThat(captureRecordedEvents()).hasSize(6)
            .allSatisfy(event -> {
                assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(event.errorMessage()).isEqualTo("The data table 'tickets' needs a signed-in person.");
                assertThat(event.userId()).isNull();
            })
            .extracting(ExternalInvocationEvent::operationName)
            .containsExactlyInAnyOrder("READ", "CREATE", "UPDATE", "DELETE", "SUMMARIZE", "OPTIONS");
    }

    @Test
    void testEachPersonOfAStandaloneAppReachesOnlyTheirOwnRows() {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), USER_A_ID);

        Map<Long, Long> ticketIds = new HashMap<>();

        for (Long userId : List.of(USER_A_ID, USER_B_ID)) {
            authenticateAs(appInstanceId, userId);

            Map<String, Object> row = appTableExecutionFacade.insert(
                TICKETS_KEY, AppTableRows.OWN, Map.of("title", "Laptop of " + userId));

            ticketIds.put(userId, (Long) row.get("id"));
        }

        for (Long userId : List.of(USER_A_ID, USER_B_ID)) {
            long ticketId = ticketIds.get(userId);
            long otherTicketId = ticketIds.get(userId == USER_A_ID ? USER_B_ID : USER_A_ID);

            authenticateAs(appInstanceId, userId);

            assertThat(getTicketValues(ticketId)).containsEntry("requester", String.valueOf(userId));
            assertThat(listTitles(AppTableRows.OWN)).containsExactly("Laptop of " + userId);
            assertThat(getRowCount(AppTableRows.OWN)).isEqualTo(1);
            assertRefused(
                () -> appTableExecutionFacade.update(
                    TICKETS_KEY, AppTableRows.OWN, otherTicketId, Map.of("title", "Desk")),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
            assertRefused(
                () -> appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.OWN, otherTicketId),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
            assertThat(
                appTableExecutionFacade.update(
                    TICKETS_KEY, AppTableRows.OWN, ticketId, Map.of("title", "Laptop of " + userId)))
                        .containsEntry("id", ticketId);
        }

        appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.OWN, ticketIds.get(USER_B_ID));

        assertThat(listTitles(AppTableRows.OWN)).isEmpty();
        assertThat(getTicketTitles(ticketsTableId)).containsExactly("Laptop of " + USER_A_ID);
    }

    @Test
    void testARowWithoutAnOwnerBelongsToNobodyInAStandaloneApp() {
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), USER_A_ID);

        long ticketId = insertInto(ticketsTableId, Map.of("title", "Ownerless"));

        assertThat(listTitles(AppTableRows.OWN)).isEmpty();
        assertRefused(
            () -> appTableExecutionFacade.update(
                TICKETS_KEY, AppTableRows.OWN, ticketId, Map.of("title", "Taken")),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
        assertRefused(
            () -> appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.OWN, ticketId),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);
        assertThat(getTicketTitles(ticketsTableId)).containsExactly("Ownerless");
    }

    @Test
    void testAPersonOfAStandaloneAppSeesEverybodysRowsAndLeavesTheirId() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(withCallerId(newStandaloneNeed(null, AppDataTableOperation.values())), USER_B_ID);
        insertTicket(USER_A_ID, "Laptop", customerId);

        Map<String, Object> row = appTableExecutionFacade.insert(
            TICKETS_KEY, AppTableRows.ALL, Map.of("title", "Desk"));

        assertThat(getTicketValues((long) row.get("id"))).containsEntry("requester", String.valueOf(USER_B_ID));
        assertThat(listTitles(AppTableRows.ALL)).containsExactlyInAnyOrder("Laptop", "Desk");
        assertThat(captureRecordedEvents()).extracting(ExternalInvocationEvent::userId)
            .containsOnly(USER_B_ID);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = USER_A_ID)
    void testEveryCallForTheOtherKindOfRowsIsRefused(@Nullable Long userId) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), userId);

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        assertEveryStandaloneCallIsRefused(
            AppTableRows.ALL, ticketId, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, OWN_ROWS_ONLY_MESSAGE);

        confirmTickets(newStandaloneNeed(null, AppDataTableOperation.values()));

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, NO_OWN_ROWS_MESSAGE);
    }

    @Test
    void testOwnRowsAreRefusedUntilTheVersionWithTheOwnerColumnIsLive() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), USER_A_ID);

        long ticketId = insertTicket(USER_B_ID, "Laptop", customerId);

        publishNextVersion(newStandaloneNeed("requester", AppDataTableOperation.values()), ticketsTableId);

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, NO_OWN_ROWS_MESSAGE);

        setProjectVersion(AppTestFixture.INSTANCE_PROJECT_VERSION + 1);

        assertThat(listTitles(AppTableRows.OWN)).isEmpty();
        assertThat(appTableExecutionFacade.insert(TICKETS_KEY, AppTableRows.OWN, Map.of("title", "Desk")))
            .containsEntry("title", "Desk");
        assertThat(listTitles(AppTableRows.OWN)).containsExactly("Desk");
        assertEveryStandaloneCallIsRefused(
            AppTableRows.ALL, ticketId, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, OWN_ROWS_ONLY_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testOwnRowsAreRefusedAfterAFailedReleaseOrAWithdrawnConfirmation(boolean failed) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), USER_A_ID);

        long ticketId = insertTicket(USER_B_ID, "Laptop", customerId);

        AppDeployment release = startRelease(
            newStandaloneNeed("requester", AppDataTableOperation.values()), ticketsTableId);

        assertThat(listTitles(AppTableRows.OWN)).isEmpty();
        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Laptop");

        if (failed) {
            appDeploymentService.updateStatus(release.getId(), AppDeploymentStatus.FAILED, null, "failed");
        } else {
            withdrawNewestConfirmation();
        }

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, NO_OWN_ROWS_MESSAGE);
        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Laptop");
    }

    @Test
    void testOwnRowsStayOwnWhenOnlyTheWiderNeedIsConfirmed() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), USER_A_ID);

        long ticketId = insertTicket(USER_B_ID, "Laptop", customerId);

        startRelease(newStandaloneNeed("requester", AppDataTableOperation.values()), ticketsTableId);
        withdrawNewestConfirmation();

        assertThat(listTitles(AppTableRows.OWN)).isEmpty();
        assertRefused(
            () -> appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.OWN, ticketId),
            AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND);

        authenticateAs(appInstanceId, null);

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_USER_REQUIRED,
            "The data table 'tickets' needs a signed-in person.");
    }

    @Test
    void testTwoLiveVersionsWithTwoTablesAnswerEachForItsKindOfRows() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), USER_A_ID);
        insertTicket(USER_A_ID, "Online", customerId);

        long onlineTableId = ticketsTableId;

        createTicketsTable();
        startRelease(newStandaloneNeed("requester", AppDataTableOperation.values()), ticketsTableId);
        insertTicket(USER_A_ID, "Started", customerId);
        insertTicket(USER_B_ID, "Started by another", customerId);

        appTableExecutionFacade.insert(TICKETS_KEY, AppTableRows.OWN, Map.of("title", "Own"));

        assertThat(listTitles(AppTableRows.OWN)).containsExactly("Started", "Own");
        assertThat(getRowCount(AppTableRows.OWN)).isEqualTo(2);

        for (Long userId : Arrays.asList(USER_A_ID, null)) {
            authenticateAs(appInstanceId, userId);

            appTableExecutionFacade.insert(TICKETS_KEY, AppTableRows.ALL, Map.of("title", "All"));
        }

        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Online", "All", "All");
        assertThat(getRowCount(AppTableRows.ALL)).isEqualTo(3);
        assertThat(getTicketTitles(onlineTableId)).containsExactly("Online", "All", "All");
        assertThat(getTicketTitles(ticketsTableId)).containsExactly("Started", "Started by another", "Own");

        authenticateAs(appInstanceId, USER_A_ID);
        moveCustomerLink();
        Mockito.clearInvocations(dataTableRowFacade, dataTableRowService);

        for (ThrowingCallable call : getEveryStandaloneCall(AppTableRows.OWN, 987654L)) {
            assertRefusedWithExactMessage(
                call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE,
                "The data table bound under 'tickets' no longer fits its binding");
        }

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);

        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Online", "All", "All");
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testAnOperationOfTheStartedVersionWorksOnlyOnTheTableOfTheOnlineOne(boolean oneTable) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), null);

        long onlineTableId = ticketsTableId;
        long onlineTicketId = insertTicket(USER_A_ID, "Online", customerId);

        if (!oneTable) {
            createTicketsTable();
        }

        startRelease(
            newStandaloneNeed(null, AppDataTableOperation.READ, AppDataTableOperation.DELETE), ticketsTableId);

        if (oneTable) {
            appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.ALL, onlineTicketId);

            assertThat(getTicketTitles(onlineTableId)).isEmpty();

            return;
        }

        long startedTicketId = insertTicket(USER_A_ID, "Started", customerId);

        for (long ticketId : List.of(onlineTicketId, startedTicketId)) {
            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.ALL, ticketId),
                AppErrorType.APP_OPERATION_NOT_ALLOWED,
                "The app may not use the operation DELETE on the data table 'tickets'");
        }

        assertThat(getTicketTitles(onlineTableId)).containsExactly("Online");
        assertThat(getTicketTitles(ticketsTableId)).containsExactly("Started");
    }

    @Test
    void testAMissingPersonIsToldBeforeAMovedLink() {
        insertCustomer("Ana", "Split");
        createTicketsTable();

        long ticketId = insertTicket(USER_A_ID, "Laptop", null);

        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), null);

        customersTableId = moveCustomerLink();

        assertEveryStandaloneCallIsRefused(
            AppTableRows.ALL, ticketId, AppErrorType.APP_DATA_TABLE_UNAVAILABLE,
            "The data table bound under 'tickets' no longer fits its binding");

        startRelease(withCallerId(newStandaloneNeed(null, AppDataTableOperation.values())), ticketsTableId);

        assertEveryStandaloneCallIsRefused(
            AppTableRows.ALL, ticketId, AppErrorType.APP_USER_REQUIRED,
            "The data table 'tickets' needs a signed-in person.");

        authenticateAs(appInstanceId, USER_A_ID);

        assertThat(listTitles(AppTableRows.ALL)).containsExactly("Laptop");
    }

    @Test
    void testOptionsForOwnRowsAreAllRowsOfTheLinkedTable() {
        long firstCustomerId = insertCustomer("Ana", "Split");
        long secondCustomerId = insertCustomer("Ivo", null);

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), USER_A_ID);
        insertTicket(USER_B_ID, "Laptop", secondCustomerId);

        assertThat(getOptionIds(getOptions(AppTableRows.OWN))).containsExactly(firstCustomerId, secondCustomerId);
    }

    @Test
    void testAStandaloneAppIsRefusedLikeOneRunByByteChef() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.READ), USER_A_ID);

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        assertRefused(
            () -> appTableExecutionFacade.insert(TICKETS_KEY, AppTableRows.OWN, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.update(TICKETS_KEY, AppTableRows.OWN, ticketId, Map.of("title", "Desk")),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(
            () -> appTableExecutionFacade.delete(TICKETS_KEY, AppTableRows.OWN, ticketId),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRefused(() -> getOptions(AppTableRows.OWN), AppErrorType.APP_OPERATION_NOT_ALLOWED);

        appInstanceService.updateEnabled(appInstanceId, false);

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_DISABLED, "App is disabled");

        appInstanceService.updateEnabled(appInstanceId, true);

        for (AppDataTable appDataTable : appDataTableService.getConfirmedRows(appInstanceId)) {
            appDataTableService.withdraw(appInstanceId, TICKETS_KEY, appDataTable.getNeedHash());
        }

        assertEveryStandaloneCallIsRefused(
            AppTableRows.OWN, ticketId, AppErrorType.APP_DATA_TABLE_NOT_FOUND,
            "No data table is bound to the app under 'tickets'");
    }

    @Test
    void testOwnRowsAreUnavailableWhenTheLinkMovesMeanwhile() {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), USER_A_ID);
        insertTicket(USER_A_ID, "Laptop", null);

        doAnswer(callThenRun(this::moveCustomerLinkInTheDatabase)).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong());

        assertRefused(() -> listTitles(AppTableRows.OWN), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "null, false, null, READ CREATE UPDATE DELETE", "null, false, 41, READ CREATE UPDATE DELETE",
        "null, true, null, READ CREATE UPDATE DELETE", "null, true, 41, READ CREATE UPDATE DELETE",
        "requester, false, null, READ CREATE UPDATE DELETE", "requester, false, 41, READ CREATE UPDATE DELETE",
        "null, false, null, READ", "requester, false, 41, READ", "null, true, null, CREATE DELETE",
        "requester, false, null, CREATE DELETE", "requester, false, 41, CREATE DELETE"
    }, nullValues = "null")
    void testTheListedTableTellsWhatEveryCallDoes(
        @Nullable String ownerColumn, boolean withCallerId, @Nullable Long userId, String operationNames) {

        insertCustomer("Ana", "Split");
        createTicketsTable();

        List<AppDataTableOperation> operations = Arrays.stream(operationNames.split(" "))
            .map(AppDataTableOperation::valueOf)
            .toList();

        TableNeed ticketsNeed = newStandaloneNeed(ownerColumn, operations.toArray(new AppDataTableOperation[0]));

        if (withCallerId) {
            ticketsNeed = withCallerId(ticketsNeed);
        }

        useStandaloneApp(ticketsNeed, userId);

        LinkNeed customerNeed = Objects.requireNonNull(
            ticketsNeed.links()
                .get("customer"));

        assertThat(getOnlyTable()).isEqualTo(
            new AppTableDTO(
                TICKETS_KEY, ownerColumn == null ? AppTableRows.ALL : AppTableRows.OWN, true, ticketsNeed.columns(),
                ticketsNeed.writableColumns(), operations,
                Map.of("customer", new AppTableDTO.Link(customerNeed.columns(), customerNeed.labelColumn())),
                ownerColumn != null || withCallerId));
        assertListedTablesAgreeWithCalls(userId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "link moved", "link gone", "column gone", "column of another type", "owner column gone", "table gone",
        "other workspace"
    })
    void testATableThatNoLongerFitsIsListedAsUnavailable(String change) {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed("requester", AppDataTableOperation.values()), USER_A_ID);

        assertThat(getOnlyTable().available()).isTrue();

        switch (change) {
            case "link moved" -> moveCustomerLink();
            case "link gone" -> removeCustomerLink();
            case "column gone" -> dataTableService.removeColumn(ticketsTableId, "title", ENVIRONMENT_ID);
            case "column of another type" -> dataTableService.changeColumnType(
                ticketsTableId, "title", ColumnType.NUMBER, ENVIRONMENT_ID);
            case "owner column gone" -> dataTableService.removeColumn(ticketsTableId, "requester", ENVIRONMENT_ID);
            case "table gone" -> dataTableService.dropTable(ticketsTableId, ENVIRONMENT_ID);
            case "other workspace" -> jdbcTemplate.update(
                "UPDATE data_table SET workspace_id = ? WHERE id = ?", OTHER_WORKSPACE_ID, ticketsTableId);
            default -> throw new IllegalStateException("Unexpected change " + change);
        }

        assertThat(getOnlyTable().available()).isFalse();
        assertListedTablesAgreeWithCalls(USER_A_ID);

        createdDataTableIds.remove(ticketsTableId);

        if (!"table gone".equals(change)) {
            dataTableService.dropTable(ticketsTableId, ENVIRONMENT_ID);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = USER_A_ID)
    void testTwoLiveVersionsWithTwoKindsOfRowsAreListedAsTwoTables(@Nullable Long userId) {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), userId);
        startRelease(newStandaloneNeed("requester", AppDataTableOperation.values()), ticketsTableId);

        assertThat(appTableExecutionFacade.getTables())
            .extracting(AppTableDTO::key, AppTableDTO::rows, AppTableDTO::available, AppTableDTO::needsUser)
            .containsExactly(
                Assertions.tuple(TICKETS_KEY, AppTableRows.ALL, true, false),
                Assertions.tuple(TICKETS_KEY, AppTableRows.OWN, true, true));
        assertListedTablesAgreeWithCalls(userId);

        moveCustomerLink();

        assertThat(appTableExecutionFacade.getTables()).extracting(AppTableDTO::available)
            .containsExactly(false, false);
        assertListedTablesAgreeWithCalls(userId);
    }

    @Test
    void testTwoLiveVersionsWithOneKindOfRowsAreListedAsOneTable() {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), null);
        startRelease(newStandaloneNeed(null, AppDataTableOperation.values()), ticketsTableId);

        AppTableDTO table = getOnlyTable();

        assertThat(table.operations()).containsExactly(AppDataTableOperation.values());
        assertThat(table.available()).isTrue();
        assertListedTablesAgreeWithCalls(null);

        moveCustomerLink();

        assertThat(getOnlyTable().available()).isFalse();
        assertListedTablesAgreeWithCalls(null);
    }

    @Test
    void testATableNeedsAPersonWhenOneOfItsOperationsDoes() {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), null);
        startRelease(withCallerId(newStandaloneNeed(null, AppDataTableOperation.CREATE)), ticketsTableId);

        AppTableDTO table = getOnlyTable();

        assertThat(table.needsUser()).isTrue();
        assertThat(table.available()).isTrue();
        assertThat(table.operations()).containsExactly(AppDataTableOperation.READ, AppDataTableOperation.CREATE);
        assertThat(listTitles(AppTableRows.ALL)).isEmpty();
        assertRefused(
            () -> appTableExecutionFacade.insert(TICKETS_KEY, AppTableRows.ALL, Map.of("title", "Desk")),
            AppErrorType.APP_USER_REQUIRED);
    }

    @Test
    void testOfTwoLiveVersionsWithTwoTablesTheFirstTableIsListed() {
        insertCustomer("Ana", "Split");
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.READ), null);

        long onlineTableId = ticketsTableId;

        createTicketsTable();
        startRelease(newStandaloneNeed(null, AppDataTableOperation.values()), ticketsTableId);

        assertThat(getOnlyTable().operations()).containsExactly(AppDataTableOperation.READ);
        assertListedTablesAgreeWithCalls(null);

        ticketsTableId = onlineTableId;

        moveCustomerLink();

        assertThat(getOnlyTable().available()).isFalse();
        assertListedTablesAgreeWithCalls(null);
    }

    @Test
    void testListedTablesAreNeitherRecordedNorAUse() {
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), USER_A_ID);

        assertThat(appTableExecutionFacade.getTables()).hasSize(1);

        verifyNoInteractions(externalInvocationRecorder, dataTableRowFacade, dataTableRowService);

        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(*) FROM app_instance_usage WHERE app_instance_id = ?", Integer.class, appInstanceId))
                    .isZero();
    }

    @Test
    void testStatementsOfTheListOfTables() {
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), null);

        List<String> statementsOfOneNeed = getStatements(
            () -> assertThat(appTableExecutionFacade.getTables()).hasSize(1));

        Map<String, Long> linkedDataTableIds = Map.of("customer", customersTableId);

        for (int index = 1; index < 20; index++) {
            createTicketsTable();

            appDataTableService.confirm(
                appInstanceId, TICKETS_KEY + index, newStandaloneNeed(null, AppDataTableOperation.values()),
                ticketsTableId, linkedDataTableIds);
        }

        newAppTestFixture().nameConfirmedNeeds(appInstanceId);

        List<String> statementsOfTwentyNeeds = getStatements(
            () -> assertThat(appTableExecutionFacade.getTables()).hasSize(20)
                .allMatch(AppTableDTO::available));

        assertThat(statementsOfOneNeed).hasSize(13);
        assertThat(statementsOfTwentyNeeds).hasSize(13);
    }

    @Test
    void testAnAppReachesOnlyItsOwnTables() {
        createTicketsTable();
        useStandaloneApp(newStandaloneNeed(null, AppDataTableOperation.values()), null);

        long otherAppInstanceId = insertAppInstance("other-app", AppHostingTarget.SELF_HOSTED);

        authenticateAs(otherAppInstanceId, null);

        assertThat(appTableExecutionFacade.getTables()).isEmpty();
        assertRefused(() -> listTitles(AppTableRows.ALL), AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    @Test
    void testAPreviewOfAStandaloneAppReachesTheTableOfDevelopment() {
        long previewCustomersTableId = dataTableService.createTable(
            WORKSPACE_ID, "standalone_customers", null, List.of(getCustomerColumns()), OTHER_ENVIRONMENT_ID);
        long previewTicketsTableId = dataTableService.createTable(
            WORKSPACE_ID, "standalone_tickets", null,
            List.of(
                new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
                linkTo("customer", previewCustomersTableId)),
            OTHER_ENVIRONMENT_ID);

        try {
            TableNeed ticketsNeed = newStandaloneNeed(null, AppDataTableOperation.values());

            appInstanceId = insertPreview(ticketsNeed, AppHostingTarget.SELF_HOSTED);

            authenticateAs(appInstanceId, null);

            assertThat(appTableExecutionFacade.getTables()).isEmpty();

            appDataTableService.confirm(
                appInstanceId, TICKETS_KEY, ticketsNeed, previewTicketsTableId,
                Map.of("customer", previewCustomersTableId));

            assertThat(getOnlyTable().available()).isTrue();
            assertListedTablesAgreeWithCalls(null);
            assertThat(listTitles(AppTableRows.ALL)).containsExactly("Desk");
            assertThat(dataTableRowService.listRows(previewTicketsTableId, 10, 0, OTHER_ENVIRONMENT_ID)).hasSize(1);
        } finally {
            dataTableService.dropTable(previewTicketsTableId, OTHER_ENVIRONMENT_ID);
            dataTableService.dropTable(previewCustomersTableId, OTHER_ENVIRONMENT_ID);
        }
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
            case CREATE -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "secret-value"));
            case UPDATE -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "secret-value"));
            case DELETE -> appTableExecutionFacade.delete(KEY, null, rowId);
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("status", "secret-value")),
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of(name, "Desk")),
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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
    }

    @Test
    void testInsertStartsWorkflowsOnceItIsStored() {
        Map<String, Object> row = appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop"));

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
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testInsertIsRolledBackWhenTheOwnerColumnIsDroppedMeanwhile() {
        beforeInsertRow(() -> dataTableService.removeColumn(requestsTableId, "requester", ENVIRONMENT_ID));

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Laptop")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(countRows()).isZero();
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testMissingValuesAndQueryAreRefused() {
        long rowId = insertRowOf(USER_A_ID, "Laptop");

        assertRefused(
            () -> appTableExecutionFacade.insert(KEY, null, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.update(KEY, null, rowId, null),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.list(KEY, null, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        assertRefused(
            () -> appTableExecutionFacade.summarize(KEY, null, null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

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
                KEY, null,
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
            KEY, null,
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
                KEY, null,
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

    @Test
    void testLinkedRowsAreShownWithTheirLabelAndTheListedColumns() throws Exception {
        long customerId = insertCustomer("Ana", "Split");
        long namelessCustomerId = insertCustomer("", null);

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long firstTicketId = insertTicket(USER_A_ID, "Laptop", customerId);
        long secondTicketId = insertTicket(USER_A_ID, "Phone", customerId);
        long thirdTicketId = insertTicket(USER_A_ID, "Desk", null);
        long fourthTicketId = insertTicket(USER_A_ID, "Lamp", namelessCustomerId);

        String expectedCustomer = newExpectedCustomer(customerId);
        String expectedNamelessCustomer =
            ("{\"id\":%d,\"label\":\"%d\",\"values\":{\"name\":\"\",\"city\":null,\"since\":\"2026-12-01\","
                + "\"visits\":3}}").formatted(namelessCustomerId, namelessCustomerId);

        String listAnswer = getAnswer(TICKETS_LIST_BODY);

        assertJson(
            listAnswer,
            ("{\"rows\":[{\"id\":%d,\"title\":\"Laptop\",\"customer\":%s},"
                + "{\"id\":%d,\"title\":\"Phone\",\"customer\":%s},{\"id\":%d,\"title\":\"Desk\",\"customer\":null},"
                + "{\"id\":%d,\"title\":\"Lamp\",\"customer\":%s}],\"total\":4}").formatted(
                    firstTicketId, expectedCustomer, secondTicketId, expectedCustomer, thirdTicketId,
                    fourthTicketId, expectedNamelessCustomer));

        String insertAnswer = getAnswer(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"title\":\"Chair\",\"customer\":%d}}".formatted(
                customerId));

        assertJson(
            insertAnswer,
            "{\"id\":%d,\"title\":\"Chair\",\"customer\":%s}".formatted(getNewestTicketId(), expectedCustomer));

        String updateAnswer = getAnswer(
            "{\"method\":\"update\",\"key\":\"tickets\",\"rowId\":%d,\"values\":{\"customer\":\"%d\"}}".formatted(
                thirdTicketId, customerId));

        assertJson(
            updateAnswer, "{\"id\":%d,\"title\":\"Desk\",\"customer\":%s}".formatted(thirdTicketId, expectedCustomer));

        for (String answer : List.of(listAnswer, insertAnswer, updateAnswer)) {
            assertNothingHidden(answer);
        }

        AppTablePageDTO page = list(TICKETS_KEY, null);

        assertOnlyPlainValues(page.rows());
        assertOnlyPlainValues(appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", customerId)));
        assertOnlyPlainValues(
            appTableExecutionFacade.update(TICKETS_KEY, null, firstTicketId, Map.of("title", "Monitor")));
        assertOnlyPlainValues(appTableExecutionFacade.update(TICKETS_KEY, null, firstTicketId, Map.of()));
    }

    @Test
    void testErrorAnswersTellNothingAboutTheLinkedTable() throws Exception {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        List<String> bodies = List.of(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":987654}}",
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":{\"externalId\":\"Ana-external\"}}}",
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"title\":[],\"customer\":%d}}"
                .formatted(customerId),
            "{\"method\":\"update\",\"key\":\"tickets\",\"rowId\":%d,\"values\":{\"customer\":987654}}".formatted(
                ticketId),
            "{\"method\":\"update\",\"key\":\"tickets\",\"rowId\":987654,\"values\":{\"customer\":%d}}".formatted(
                customerId),
            "{\"method\":\"list\",\"key\":\"tickets\",\"query\":{\"sorts\":["
                + "{\"column\":\"customer\",\"direction\":\"ASC\"}]}}",
            "{\"method\":\"list\",\"key\":\"tickets\",\"query\":{\"conditions\":[["
                + "{\"column\":\"customer\",\"operation\":\"CONTAINS\",\"value\":\"A\"}]]}}",
            "{\"method\":\"list\",\"key\":\"tickets\",\"query\":{\"conditions\":[["
                + "{\"column\":\"customer.city\",\"operation\":\"NOT_EMPTY\"}]]}}",
            "{\"method\":\"summarize\",\"key\":\"tickets\",\"query\":{\"groupBy\":[{\"column\":\"customer\"}],"
                + "\"measures\":[{\"name\":\"last\",\"function\":\"MAXIMUM\",\"column\":\"customer\"}]}}",
            "{\"method\":\"summarize\",\"key\":\"tickets\",\"query\":{\"groupBy\":[{\"column\":\"customer\","
                + "\"unit\":\"DAY\"}],\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}}",
            "{\"method\":\"summarize\",\"key\":\"tickets\",\"query\":{\"groupBy\":[{\"column\":\"customer\","
                + "\"labelColumn\":\"secret_note\"}],\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}}",
            "{\"method\":\"options\",\"key\":\"tickets\",\"column\":\"title\"}",
            "{\"method\":\"options\",\"key\":\"tickets\",\"column\":\"missing\"}",
            "{\"method\":\"options\",\"key\":\"tickets\",\"column\":\"customer\",\"limit\":51}",
            "{\"method\":\"options\",\"key\":\"tickets\",\"column\":\"customer\",\"labelColumn\":\"secret_note\"}");

        int bodiesRefusedByTheReader = 2;
        int bodiesAfterTheMove = 2;

        for (String body : bodies) {
            assertErrorTellsNothing(body);
        }

        moveCustomerLink();

        assertErrorTellsNothing(TICKETS_LIST_BODY);
        assertErrorTellsNothing(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":%d}}".formatted(customerId));

        assertThat(captureRecordedEvents())
            .filteredOn(event -> event.status() == ExternalInvocationStatus.ERROR)
            .hasSize(bodies.size() - bodiesRefusedByTheReader + bodiesAfterTheMove)
            .allSatisfy(
                event -> assertThat(event.errorMessage()).doesNotContain(
                    getTableName(customersTableId), "Ana", "secret_note"));
    }

    @Test
    void testWithoutReadALinkedRowIsNotShown() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE));

        Map<String, Object> insertedRow =
            appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", customerId));

        assertThat(insertedRow).containsOnlyKeys("id");

        long ticketId = (long) insertedRow.get("id");

        assertThat(appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("customer", customerId)))
            .isEqualTo(Map.of("id", ticketId));
        assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);
    }

    @Test
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    void testALinkedIdThatJavaScriptCannotHoldIsText() throws Exception {
        long customerId = 9007199254740993L;

        createTicketsTable();

        jdbcTemplate.update(
            "INSERT INTO \"" + DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, customersTableId)
                + "\" (id) VALUES (?)",
            customerId);

        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        String answer = getAnswer(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":\"9007199254740993\"}}");

        assertThat(answer).contains(
            "\"customer\":{\"id\":\"9007199254740993\",\"label\":\"9007199254740993\",\"values\":");
        assertThat(getStoredCustomerId(getNewestTicketId())).isEqualTo(customerId);
        assertThat(countListed(TICKETS_KEY, customerConditions(Operation.EQUALS, "9007199254740993"))).isEqualTo(1);
    }

    @Test
    void testALinkedColumnThatWasRemovedOrHasAnotherTypeIsLeftOut() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        dataTableService.removeColumn(customersTableId, "city", ENVIRONMENT_ID);

        assertCustomer(ticketId, customerId, "Ana", "name", "since", "visits");

        dataTableService.addColumn(customersTableId, new ColumnSpec("city", ColumnType.NUMBER), ENVIRONMENT_ID);
        dataTableRowService.updateRow(customersTableId, customerId, Map.of("city", 5), ENVIRONMENT_ID);

        assertCustomer(ticketId, customerId, "Ana", "name", "since", "visits");

        dataTableService.renameColumn(customersTableId, "visits", "visit_count", ENVIRONMENT_ID);

        assertCustomer(ticketId, customerId, "Ana", "name", "since");

        dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID);

        assertCustomer(ticketId, customerId, String.valueOf(customerId), "since");

        dataTableService.addColumn(customersTableId, new ColumnSpec("name", ColumnType.NUMBER), ENVIRONMENT_ID);
        dataTableRowService.updateRow(customersTableId, customerId, Map.of("name", 5), ENVIRONMENT_ID);

        assertCustomer(ticketId, customerId, String.valueOf(customerId), "since");
        assertThat(summarizeTickets(null)).isNotNull();

        appTableExecutionFacade.delete(TICKETS_KEY, null, ticketId);
    }

    @Test
    void testRenamingTheLinkedTableChangesNothing() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        dataTableService.renameTable(customersTableId, "app_call_renamed_" + customersTableId);

        assertCustomer(ticketId, customerId, "Ana", "name", "city", "since", "visits");
        assertThat(summarizeTickets(null)).isNotNull();

        appTableExecutionFacade.delete(TICKETS_KEY, null, ticketId);
    }

    @Test
    void testEveryCallIsUnavailableAfterTheLinkWasPointedAtAnotherTable() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        long clientsTableId = moveCustomerLink();

        long clientId = insertInto(clientsTableId, Map.of("name", "Hidden"));

        dataTableRowService.updateRow(ticketsTableId, ticketId, Map.of("customer", clientId), ENVIRONMENT_ID);

        assertEveryTicketCallIsUnavailable(ticketId, clientId);

        confirmTickets(newTicketsNeed(AppDataTableOperation.values()), Map.of("customer", clientsTableId));

        assertThat(getListedCustomer(ticketId)).containsEntry("label", "Hidden");
    }

    @Test
    void testEveryCallIsUnavailableWithoutAStoredTableForTheLink() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        for (Map<String, Long> linkedDataTableIds : List.of(
            Map.<String, Long>of(), Map.of("agent", customersTableId))) {

            confirmTickets(newTicketsNeed(AppDataTableOperation.values()), linkedDataTableIds);

            assertEveryTicketCallIsUnavailable(ticketId, customerId);
        }
    }

    @Test
    void testEveryCallIsUnavailableAfterTheLinkedTableWasCreatedAgainUnderItsName() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);
        String tableName = getTableName(customersTableId);

        dataTableService.removeColumn(ticketsTableId, "customer", ENVIRONMENT_ID);
        dataTableService.dropTable(customersTableId, ENVIRONMENT_ID);
        createdDataTableIds.remove(customersTableId);

        long newCustomersTableId = dataTableService.createTable(
            WORKSPACE_ID, tableName, null, List.of(getCustomerColumns()), ENVIRONMENT_ID);

        createdDataTableIds.addFirst(newCustomersTableId);

        assertThat(newCustomersTableId).isNotEqualTo(customersTableId);

        dataTableService.addColumn(ticketsTableId, linkTo("customer", newCustomersTableId), ENVIRONMENT_ID);

        long newCustomerId = insertInto(newCustomersTableId, Map.of("name", "Hidden"));

        dataTableRowService.updateRow(ticketsTableId, ticketId, Map.of("customer", newCustomerId), ENVIRONMENT_ID);

        assertEveryTicketCallIsUnavailable(ticketId, newCustomerId);
    }

    @Test
    void testEveryCallIsUnavailableAfterTheLinkBecameAnotherColumn() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        dataTableService.removeColumn(ticketsTableId, "customer", ENVIRONMENT_ID);

        assertEveryTicketCallIsUnavailable(ticketId, customerId);

        dataTableService.addColumn(ticketsTableId, new ColumnSpec("customer", ColumnType.NUMBER), ENVIRONMENT_ID);

        assertEveryTicketCallIsUnavailable(ticketId, customerId);
    }

    @Test
    void testEachVersionUsesTheTableThatWasConfirmedForIt() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        TableNeed firstNeed = newTicketsNeed(AppDataTableOperation.values());

        confirmTickets(firstNeed);

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);
        long clientsTableId = moveCustomerLink();
        long clientId = insertInto(clientsTableId, Map.of("name", "Ivo"));

        dataTableRowService.updateRow(ticketsTableId, ticketId, Map.of("customer", clientId), ENVIRONMENT_ID);

        TableNeed secondNeed = newTicketsNeed(
            Map.of("name", ColumnType.STRING), AppDataTableOperation.values());

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        newAppTestFixture().publish(
            appInstance.getAppId(), new AppNeeds(Map.of(), Map.of(TICKETS_KEY, secondNeed), Map.of(), Map.of()),
            AppTestFixture.INSTANCE_PROJECT_VERSION + 1);

        appDataTableService.confirm(
            appInstanceId, TICKETS_KEY, secondNeed, ticketsTableId, Map.of("customer", clientsTableId));

        assertRefused(() -> list(TICKETS_KEY, null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        setProjectVersion(AppTestFixture.INSTANCE_PROJECT_VERSION + 1);

        assertThat(getListedCustomer(ticketId)).containsEntry("label", "Ivo");

        setProjectVersion(AppTestFixture.INSTANCE_PROJECT_VERSION);

        assertRefused(() -> list(TICKETS_KEY, null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testEveryCallOfAPreviewIsUnavailableAfterTheLinkWasPointedAtAnotherTable() {
        ColumnSpec nameColumn = new ColumnSpec("name", ColumnType.STRING);

        long previewCustomersTableId = dataTableService.createTable(
            WORKSPACE_ID, "app_call_preview_customers", null, List.of(nameColumn), OTHER_ENVIRONMENT_ID);
        long previewClientsTableId = dataTableService.createTable(
            WORKSPACE_ID, "app_call_preview_clients", null, List.of(nameColumn), OTHER_ENVIRONMENT_ID);
        long previewTicketsTableId = dataTableService.createTable(
            WORKSPACE_ID, "app_call_preview_tickets", null,
            List.of(
                new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
                linkTo("customer", previewCustomersTableId)),
            OTHER_ENVIRONMENT_ID);

        try {
            TableNeed ticketsNeed = newTicketsNeed(
                Map.of("name", ColumnType.STRING), AppDataTableOperation.values());

            long previewId = insertPreview(ticketsNeed, AppHostingTarget.BYTECHEF);

            appDataTableService.confirm(
                previewId, TICKETS_KEY, ticketsNeed, previewTicketsTableId,
                Map.of("customer", previewCustomersTableId));

            authenticateAs(previewId, USER_A_ID);

            DataTableRow customerRow = dataTableRowService.insertRow(
                previewCustomersTableId, Map.of("name", "Ana"), OTHER_ENVIRONMENT_ID);

            Map<String, Object> insertedRow = appTableExecutionFacade.insert(
                TICKETS_KEY, null, Map.of("customer", customerRow.id()));

            assertThat(insertedRow).containsEntry(
                "customer", Map.of("id", customerRow.id(), "label", "Ana", "values", Map.of("name", "Ana")));

            dataTableService.changeLinkColumn(
                previewTicketsTableId, "customer", new LinkSpec(previewClientsTableId, LinkDeleteRule.BLOCK, null),
                OTHER_ENVIRONMENT_ID);

            long ticketId = (long) insertedRow.get("id");

            for (ThrowingCallable call : getEveryTicketCall(ticketId, 1L)) {
                assertRefused(call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
            }
        } finally {
            dataTableService.dropTable(previewTicketsTableId, OTHER_ENVIRONMENT_ID);
            dataTableService.dropTable(previewClientsTableId, OTHER_ENVIRONMENT_ID);
            dataTableService.dropTable(previewCustomersTableId, OTHER_ENVIRONMENT_ID);
        }
    }

    @Test
    void testOfTwoLiveVersionsTheFirstOneWhoseStoredTablesAreTheTargetsIsUsed() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        TableNeed movedNeed = newTicketsNeed(AppDataTableOperation.values());
        TableNeed readNeed = newTicketsNeed(Map.of("name", ColumnType.STRING), AppDataTableOperation.READ);

        TableReach movedReach = new TableReach(
            1L, TICKETS_KEY, movedNeed, ticketsTableId, Map.of("customer", requestsTableId));
        TableReach readReach = new TableReach(
            2L, TICKETS_KEY, readNeed, ticketsTableId, Map.of("customer", customersTableId));

        doReturn(new AppReach(List.of(), List.of(), List.of(movedReach, readReach), List.of()))
            .when(appReachResolver)
            .getReach(any());

        assertThat(getListedCustomer(ticketId)).isEqualTo(
            Map.of("id", customerId, "label", "Ana", "values", Map.of("name", "Ana")));
        assertThat(summarizeTickets(null)).isNotNull();
        assertRefused(
            () -> appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("title", "Desk")),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        doReturn(new AppReach(List.of(), List.of(), List.of(movedReach), List.of())).when(appReachResolver)
            .getReach(any());

        assertEveryTicketCallIsUnavailable(ticketId, customerId);
    }

    @Test
    void testALinkIsWrittenAsANumberAsTextAndAsNull() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        for (Object value : List.of(customerId, (int) customerId, String.valueOf(customerId))) {
            Map<String, Object> insertedRow =
                appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", value));

            long ticketId = (long) insertedRow.get("id");

            assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);

            Map<String, Object> clearedValues = new HashMap<>();

            clearedValues.put("customer", null);

            assertThat(appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, clearedValues))
                .containsEntry("customer", null);
            assertThat(getStoredCustomerId(ticketId)).isNull();

            appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("customer", value));

            assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"externalId\":\"Ana-external\"}", "{\"externalId\":\"missing\"}",
        "{\"id\":1,\"label\":\"Ana\",\"values\":{}}",
        "{\"id\":1}", "[1]", "[]", "true", "1.5", "1.0", "-1", "0", "\"\"", "\" \"", "\" 5\"", "\"5 \"", "\"+5\"",
        "\"05\"",
        "\"-1\"", "\"1e3\"", "\"abc\"", "\"\u0661\"", "9223372036854775808", "\"9223372036854775808\"",
        "123456789012345678901234567890"
    })
    void testAnyOtherValueOfALinkIsRefusedWithTheSameText(String value) throws Exception {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        for (String body : List.of(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":%s}}".formatted(value),
            "{\"method\":\"update\",\"key\":\"tickets\",\"rowId\":%d,\"values\":{\"customer\":%s}}".formatted(
                ticketId, value))) {

            performCall(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_REQUEST_INVALID"))
                .andExpect(
                    jsonPath("$.detail").value("The value of 'customer' must be the id of a row or null."));
        }

        assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);
        assertThat(getNewestTicketId()).isEqualTo(ticketId);
    }

    @Test
    void testALinkToARowThatDoesNotExistIsRefused() throws Exception {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_A_ID, "Laptop", customerId);

        committedDataTableWebhookEvents.clear();

        for (String body : List.of(
            "{\"method\":\"insert\",\"key\":\"tickets\",\"values\":{\"customer\":987654}}",
            "{\"method\":\"update\",\"key\":\"tickets\",\"rowId\":%d,\"values\":{\"customer\":\"987654\"}}".formatted(
                ticketId))) {

            performCall(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("APP_DATA_TABLE_LINKED_ROW_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("The chosen entry no longer exists."));
        }

        assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);
        assertThat(getNewestTicketId()).isEqualTo(ticketId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testALinkThatIsNotWritableIsRefusedBeforeItsValueIsLookedAt() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.values());

        confirmTickets(
            new TableNeed(
                ticketsNeed.tableName(), ticketsNeed.columns(), ticketsNeed.operations(), ticketsNeed.ownerColumn(),
                List.of("title"), Map.of(), ticketsNeed.links()));

        for (Object value : List.of(customerId, 987654L, "abc")) {
            assertRefusedWithMessage(
                () -> appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", value)),
                "The app may not write the column 'customer'");
        }
    }

    @Test
    void testAWriteToAnotherPersonsRowTellsNothingAboutTheLinkedRow() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        long ticketId = insertTicket(USER_B_ID, "Laptop", null);

        for (long linkedRowId : List.of(customerId, 987654L)) {
            assertRefusedWithExactMessage(
                () -> appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("customer", linkedRowId)),
                AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND,
                "No row %s in the data table 'tickets'".formatted(ticketId));
        }

        assertThat(getStoredCustomerId(ticketId)).isNull();
    }

    @Test
    void testALinkIsFilteredByAnIdOnlyOnThePersonsOwnRows() {
        long anaId = insertCustomer("Ana", "Split");
        long ivoId = insertCustomer("Ivo", "Zagreb");
        long unusedId = insertCustomer("Unused", "Rijeka");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        insertTicket(USER_A_ID, "Laptop", anaId);
        insertTicket(USER_A_ID, "Desk", null);
        insertTicket(USER_B_ID, "Phone", anaId);
        insertTicket(USER_B_ID, "Lamp", ivoId);
        insertTicket(USER_B_ID, "Chair", null);

        assertOnlyTitles(list(TICKETS_KEY, customerConditions(Operation.EQUALS, anaId)), "Laptop");
        assertOnlyTitles(list(TICKETS_KEY, customerConditions(Operation.EQUALS, String.valueOf(anaId))), "Laptop");
        assertOnlyTitles(list(TICKETS_KEY, customerConditions(Operation.NOT_EQUALS, anaId)), "Desk");
        assertOnlyTitles(list(TICKETS_KEY, customerConditions(Operation.EMPTY, null)), "Desk");
        assertOnlyTitles(list(TICKETS_KEY, customerConditions(Operation.NOT_EMPTY, null)), "Laptop");

        for (long linkedRowId : List.of(ivoId, unusedId, 987654L)) {
            assertThat(list(TICKETS_KEY, customerConditions(Operation.EQUALS, linkedRowId)))
                .isEqualTo(new AppTablePageDTO(List.of(), 0));
            assertThat(countListed(TICKETS_KEY, customerConditions(Operation.NOT_EQUALS, linkedRowId))).isEqualTo(2);
            assertThat(getSummarizedRowCount(customerConditions(Operation.EQUALS, linkedRowId))).isZero();
        }

        assertThat(getSummarizedRowCount(customerConditions(Operation.EQUALS, anaId))).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = Operation.class, names = {
        "EQUALS", "NOT_EQUALS", "EMPTY", "NOT_EMPTY"
    }, mode = EnumSource.Mode.EXCLUDE)
    void testAnyOtherComparisonOfALinkIsRefused(Operation operation) {
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        Object value = switch (operation.arity()) {
            case LIST, PAIR -> List.of(1L, 2L);
            default -> 1L;
        };

        assertCustomerComparisonIsRefused(operation, value);
    }

    @ParameterizedTest
    @EnumSource(value = Operation.class, names = {
        "EQUALS", "NOT_EQUALS"
    })
    void testAComparisonOfALinkWithAnotherValueIsRefused(Operation operation) {
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        for (Object value : List.of("abc", " 5", 1.5, true, -1, 0, "9223372036854775808")) {
            assertCustomerComparisonIsRefused(operation, value);
        }
    }

    @Test
    void testRowsCannotBeSortedByALink() {
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        for (DataTableRowSort.Direction direction : DataTableRowSort.Direction.values()) {
            assertRefusedWithMessage(
                () -> appTableExecutionFacade.list(
                    TICKETS_KEY, null,
                    new AppTableQueryDTO(null, List.of(new DataTableRowSort("customer", direction)), 10, 0)),
                "Rows cannot be sorted by 'customer', because it is a link.");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testAWriteIsRolledBackWhenTheLinkMovesMeanwhile(boolean readable) {
        AppDataTableOperation[] operations = readable
            ? AppDataTableOperation.values()
            : new AppDataTableOperation[] {
                AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE
            };

        assertWritesAreRolledBack(
            () -> jdbcTemplate.update(
                "UPDATE data_table_link_column SET target_data_table_id = ? WHERE data_table_id = ?", requestsTableId,
                ticketsTableId),
            operations);
    }

    @Test
    void testAWriteIsRolledBackWhenItsRowCannotBeReadAgain() {
        assertWritesAreRolledBack(
            () -> jdbcTemplate.update("DELETE FROM data_table_link_column WHERE data_table_id = ?", ticketsTableId),
            AppDataTableOperation.values());
    }

    @Test
    void testSummarizeByALinkGivesTheTotalsOfOwnRowsWithTheLabelOfTheNeed() throws Exception {
        long firstSmithId = insertCustomer("smith", "Split");
        long adamsId = insertCustomer("adams", "Split");
        long secondSmithId = insertCustomer("smith", null);
        long namelessId = insertCustomer("", null);

        insertCustomer("unused", null);

        long hiddenId = insertCustomer("hidden", null);

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));

        insertTicket(USER_A_ID, "Laptop", firstSmithId);
        insertTicket(USER_A_ID, "Phone", firstSmithId);
        insertTicket(USER_A_ID, "Desk", secondSmithId);
        insertTicket(USER_A_ID, "Lamp", adamsId);
        insertTicket(USER_A_ID, "Chair", namelessId);
        insertTicket(USER_A_ID, "Table", null);
        insertTicket(USER_B_ID, "Hidden", hiddenId);
        insertTicket(USER_B_ID, "Hidden", firstSmithId);

        Map<Object, Object> expectedRowCounts = new LinkedHashMap<>();

        expectedRowCounts.put(new LinkKey(namelessId, String.valueOf(namelessId)), 1L);
        expectedRowCounts.put(new LinkKey(adamsId, "adams"), 1L);
        expectedRowCounts.put(new LinkKey(firstSmithId, "smith"), 2L);
        expectedRowCounts.put(new LinkKey(secondSmithId, "smith"), 1L);
        expectedRowCounts.put(null, 1L);

        assertThat(getRowCountsByCustomer(summarizeTicketsByCustomer(null)))
            .containsExactlyEntriesOf(expectedRowCounts);
        assertThat(
            getRowCountsByCustomer(summarizeTicketsByCustomer(customerConditions(Operation.EQUALS, hiddenId))))
                .isEmpty();

        String answer = getAnswer(
            "{\"method\":\"summarize\",\"key\":\"tickets\",\"query\":{\"groupBy\":[{\"column\":\"customer\"}],"
                + "\"sorts\":[{\"column\":\"rows\",\"direction\":\"DESC\"}],\"limit\":1,"
                + "\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}}");

        assertJson(
            answer,
            ("{\"groups\":[{\"keys\":{\"customer\":{\"id\":%d,\"label\":\"smith\"}},\"values\":{\"rows\":2}}],"
                + "\"isTruncated\":true,\"timeZone\":\"UTC\"}").formatted(firstSmithId));
    }

    @Test
    void testSummarizeIgnoresALabelColumnThatTheNeedDoesNotName() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            TICKETS_KEY, null,
            new AppTableSummaryQueryDTO(
                null, List.of(new GroupColumn("customer", null, "secret_note")), List.of(COUNT_MEASURE), List.of(),
                100, null));

        assertThat(getRowCountsByCustomer(summary)).isEqualTo(Map.of(new LinkKey(customerId, "Ana"), 1L));
    }

    @Test
    void testSummarizeByALinkIsUnavailableWithoutItsLabelColumn() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID);

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        dataTableService.addColumn(customersTableId, new ColumnSpec("name", ColumnType.NUMBER), ENVIRONMENT_ID);

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertThat(summarizeTickets(null)).isNotNull();

        verify(dataTableRowService, never()).summarizeRows(
            anyLong(), any(), argThat(summary -> !summary.groupColumns()
                .isEmpty()),
            any(), anyLong());
    }

    @Test
    void testSummarizeByALinkIsUnavailableWhenTheLinkMovesMeanwhile() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(callThenRun(this::moveCustomerLinkInTheDatabase)).when(dataTableRowService)
            .summarizeRows(anyLong(), any(), any(), any(), anyLong());

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testSummarizeByALinkIsUnavailableWhenTheLabelColumnIsRemovedMeanwhile() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(
            runThenCall(() -> dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID)))
                .when(dataTableRowService)
                .summarizeRows(anyLong(), any(), any(), any(), anyLong());

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(
        value = AppDataTableOperation.class, names = {
            "CREATE", "UPDATE"
        })
    void testOptionsAreTheRowsOfTheLinkedTable(AppDataTableOperation operation) throws Exception {
        long namelessId = insertCustomer("", null);
        long smithId = insertCustomer("smith", "Split");
        long adamsId = insertCustomer("adams", "Zadar");
        long secondSmithId = insertCustomer("smith", null);
        long nullId = insertInto(customersTableId, Map.of("city", "Rijeka"));

        createTicketsTable();
        confirmTickets(newTicketsNeed(operation));

        AppTableOptionsDTO options = options(null);

        assertThat(getOptionIds(options)).containsExactly(adamsId, smithId, secondSmithId, namelessId, nullId);
        assertThat(options.options()).extracting(option -> option.get("label"))
            .containsExactly("adams", "smith", "smith", String.valueOf(namelessId), String.valueOf(nullId));
        assertThat(options.truncated()).isFalse();
        assertOnlyPlainValues(options.options());

        String answer = getAnswer(
            "{\"method\":\"options\",\"key\":\"tickets\",\"column\":\"customer\",\"search\":\"MIT\",\"limit\":1}");

        assertJson(
            answer,
            ("{\"options\":[{\"id\":%d,\"label\":\"smith\",\"values\":{\"name\":\"smith\",\"city\":\"Split\","
                + "\"since\":\"2026-12-01\",\"visits\":3}}],\"isTruncated\":true}").formatted(smithId));
        assertNothingHidden(answer);

        assertThat(captureRecordedEvents())
            .hasSize(2)
            .allSatisfy(event -> {
                assertThat(event.operationName()).isEqualTo("OPTIONS");
                assertThat(event.invocationName()).isEqualTo(TICKETS_KEY);
                assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
                assertThat(event.toString()).doesNotContain("MIT", "smith");
            });
    }

    @Test
    void testOptionsOverTheTimeoutAreRefused() {
        insertCustomer("smith", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        doThrow(new QueryTimeoutException("SELECT secret")).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), eq(Duration.ofSeconds(10)), anyLong());

        assertRefused(
            () -> options(null), AppErrorType.APP_DATA_TABLE_TIMEOUT,
            "Loading the options took too long. Try again.");

        Mockito.reset(dataTableRowService);

        doThrow(new QueryTimeoutException("SELECT secret")).when(dataTableRowService)
            .countRows(anyLong(), any(), eq(Duration.ofSeconds(10)), anyLong());

        assertRefused(
            () -> options(null), AppErrorType.APP_DATA_TABLE_TIMEOUT,
            "Loading the options took too long. Try again.");
    }

    @Test
    void testOptionsArePagedWithoutGaps() {
        List<Long> expectedIds = new ArrayList<>();
        List<Long> namelessIds = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            namelessIds.add(insertCustomer("", null));
            expectedIds.add(insertCustomer("smith", null));
        }

        expectedIds.addAll(namelessIds);

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        for (int limit = 1; limit <= 9; limit++) {
            List<Object> optionIds = new ArrayList<>();
            boolean truncated = true;

            while (truncated) {
                AppTableOptionsDTO options = appTableExecutionFacade.options(
                    TICKETS_KEY, null, "customer", null, limit, optionIds.size());

                optionIds.addAll(getOptionIds(options));

                truncated = options.truncated();

                assertThat(truncated).isEqualTo(optionIds.size() < expectedIds.size());
            }

            assertThat(optionIds).isEqualTo(expectedIds);
        }

        AppTableOptionsDTO options = appTableExecutionFacade.options(
            TICKETS_KEY, null, "customer", null, 50, 10_000);

        assertThat(options).isEqualTo(new AppTableOptionsDTO(List.of(), false));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testOptionsAreTruncatedOnlyWithMoreThanFiftyRows(boolean searched) {
        for (int index = 0; index < 50; index++) {
            insertCustomer("customer " + index, null);
        }

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        String search = searched ? "customer" : null;

        AppTableOptionsDTO completeOptions = options(search);

        assertThat(completeOptions.options()).hasSize(50);
        assertThat(completeOptions.truncated()).isFalse();

        insertCustomer("customer 50", null);

        AppTableOptionsDTO truncatedOptions = options(search);

        assertThat(truncatedOptions.options()).hasSize(50);
        assertThat(truncatedOptions.truncated()).isTrue();
    }

    @Test
    void testOptionsAreSearchedForPlainText() {
        long percentId = insertCustomer("100% wool", null);
        long underscoreId = insertCustomer("a_b", null);
        long quoteId = insertCustomer("o'neil \\ co", null);
        long namelessId = insertCustomer("", null);

        insertCustomer("axb", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        assertThat(getOptionIds(options("%"))).containsExactly(percentId);
        assertThat(getOptionIds(options("A_B"))).containsExactly(underscoreId);
        assertThat(getOptionIds(options("'"))).containsExactly(quoteId);
        assertThat(getOptionIds(options("\\"))).containsExactly(quoteId);
        assertThat(getOptionIds(options("' OR 1=1 --"))).isEmpty();
        assertThat(getOptionIds(options("secret"))).isEmpty();
        assertThat(getOptionIds(options(String.valueOf(namelessId)))).isEmpty();
        assertThat(getOptionIds(options("%".repeat(200)))).isEmpty();
        assertThat(getOptionIds(options(""))).hasSize(5);
        assertThat(getOptionIds(options(" \t"))).hasSize(5);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a\u0000b", "\uD83D", "\uDE00\uD83D"
    })
    void testOptionsRefuseASearchThatIsNoText(String search) {
        insertCustomer("Ana", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        assertRefusedWithMessage(() -> options(search), "The search is not valid text");
    }

    @Test
    void testOptionsNeedAWritableLinkAndAnOperationThatWrites() {
        createTicketsTable();

        for (TableNeed ticketsNeed : List.of(
            newTicketsNeed(AppDataTableOperation.READ), newTicketsNeed(AppDataTableOperation.DELETE),
            newTicketsNeed(AppDataTableOperation.READ, AppDataTableOperation.DELETE),
            withWritableColumns(newTicketsNeed(AppDataTableOperation.values()), "title"))) {

            confirmTickets(ticketsNeed);

            assertRefusedWithExactMessage(
                () -> options(null), AppErrorType.APP_OPERATION_NOT_ALLOWED,
                "The app may not choose rows for 'customer' of the data table 'tickets'");
        }

        verify(dataTableRowService, never()).findRows(
            eq(customersTableId), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());
    }

    @Test
    void testOptionsRefuseColumnsThatAreNoLinkAndLimitsOutOfRange() {
        insertCustomer("Ana", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        assertRefusedWithMessage(
            () -> appTableExecutionFacade.options(TICKETS_KEY, null, "title", null, 50, 0), "'title' is not a link");

        for (String columnName : List.of("requester", "missing", "id", "external_id")) {
            assertRefusedWithMessage(
                () -> appTableExecutionFacade.options(TICKETS_KEY, null, columnName, null, 50, 0),
                "'%s' is not a column of the data table".formatted(columnName));
        }

        assertRefused(
            () -> appTableExecutionFacade.options(TICKETS_KEY, null, "CUSTOMER", null, 50, 0),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "use 'customer'");

        for (int limit : List.of(-1, 0, 51)) {
            assertRefusedWithMessage(
                () -> appTableExecutionFacade.options(TICKETS_KEY, null, "customer", null, limit, 0),
                "limit must be between 1 and 50");
        }

        assertRefusedWithMessage(
            () -> appTableExecutionFacade.options(TICKETS_KEY, null, "customer", null, 50, -1),
            "offset must not be negative");
        assertRefusedWithMessage(
            () -> appTableExecutionFacade.options(TICKETS_KEY, null, "customer", null, 50, 10_001),
            "offset must be at most 10000");
        assertRefusedWithMessage(
            () -> options("a".repeat(201)), "search must have at most 200 characters");
        assertRefused(
            () -> appTableExecutionFacade.options("missing", null, "customer", null, 50, 0),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);

        verify(dataTableRowService, never()).findRows(
            eq(customersTableId), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());
    }

    @Test
    void testAPromotedAppUsesOnlyTheTablesOfItsEnvironment() {
        long sourceCustomersTableId = dataTableService.createTable(
            WORKSPACE_ID, "source_customers", null, List.of(getCustomerColumns()), OTHER_ENVIRONMENT_ID);
        long sourceTicketsTableId = dataTableService.createTable(
            WORKSPACE_ID, "source_tickets", null,
            List.of(
                new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
                linkTo("customer", sourceCustomersTableId)),
            OTHER_ENVIRONMENT_ID);

        try {
            for (int index = 0; index < 3; index++) {
                dataTableRowService.insertRow(
                    sourceCustomersTableId, Map.of("name", "Source " + index), OTHER_ENVIRONMENT_ID);
            }

            long customerId = insertCustomer("Ana", "Split");

            createTicketsTable();

            TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.values());

            AppInstance targetAppInstance = appInstanceService.getAppInstance(appInstanceId);

            AppInstance sourceAppInstance = newAppTestFixture().insertAppInstance(
                targetAppInstance.getAppId(), Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);

            appDataTableService.confirm(
                Objects.requireNonNull(sourceAppInstance.getId()), TICKETS_KEY, ticketsNeed, sourceTicketsTableId,
                Map.of("customer", sourceCustomersTableId));

            confirmTickets(ticketsNeed);

            Map<String, Object> ticket = appTableExecutionFacade.insert(
                TICKETS_KEY, null, Map.of("title", "Laptop", "customer", customerId));

            assertThat(ticket.get("customer")).asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("id", customerId)
                .containsEntry("label", "Ana");
            assertThat(getOptionIds(options(null))).containsExactly(customerId);
            assertThat(getOptionIds(options("Source"))).isEmpty();
            assertRefused(
                () -> appTableExecutionFacade.insert(
                    TICKETS_KEY, null, Map.of("title", "Phone", "customer", customerId + 1)),
                AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND);
            assertThat(dataTableRowService.listRows(ticketsTableId, 10, 0, ENVIRONMENT_ID)).hasSize(1);
            assertThat(dataTableRowService.listRows(sourceTicketsTableId, 10, 0, OTHER_ENVIRONMENT_ID)).isEmpty();
        } finally {
            dataTableService.dropTable(sourceTicketsTableId, OTHER_ENVIRONMENT_ID);
            dataTableService.dropTable(sourceCustomersTableId, OTHER_ENVIRONMENT_ID);
        }
    }

    @Test
    void testOptionsWithoutTheLabelColumnShowIdsAndCannotBeSearched() {
        long firstCustomerId = insertCustomer("Ana", null);
        long secondCustomerId = insertCustomer("Ivo", null);

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID);

        for (int index = 0; index < 2; index++) {
            AppTableOptionsDTO options = options(null);

            assertThat(options.options()).extracting(option -> option.get("label"))
                .containsExactly(String.valueOf(firstCustomerId), String.valueOf(secondCustomerId));

            List<ILoggingEvent> loggingEvents = getLogEvents(
                AppTableExecutionFacadeImpl.class,
                () -> assertRefusedWithExactMessage(
                    () -> options("Ana"), AppErrorType.APP_DATA_TABLE_UNAVAILABLE,
                    "Searching is not available right now."));

            assertThat(loggingEvents).singleElement()
                .satisfies(loggingEvent -> {
                    assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
                    assertThat(loggingEvent.getFormattedMessage())
                        .contains("app instance " + appInstanceId, "'tickets'", "'customer'")
                        .doesNotContain("Ana");
                    assertThat(loggingEvent.getThrowableProxy()).isNull();
                });

            assertThat(options(" ")).isEqualTo(options);

            if (index == 0) {
                dataTableService.addColumn(
                    customersTableId, new ColumnSpec("name", ColumnType.NUMBER), ENVIRONMENT_ID);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "an"
    })
    void testOptionsAreUnavailableWhenTheLinkMovesMeanwhile(String search) {
        insertCustomer("Ana", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        doAnswer(callThenRun(this::moveCustomerLinkInTheDatabase)).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());

        assertRefused(() -> options(search), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testOptionsTellNothingWhenTheLabelColumnIsRemovedMeanwhile() {
        insertCustomer("Ana", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        doAnswer(
            runThenCall(() -> dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID)))
                .when(dataTableRowService)
                .findRows(anyLong(), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());

        assertRefusedWithExactMessage(
            () -> options(null), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "The request could not be carried out.");
    }

    @Test
    void testOptionsTellNothingWhenTheLabelColumnBecomesANumberMeanwhile() {
        insertCustomer("Ana", null);

        ticketsTableId = createDataTable(
            WORKSPACE_ID, new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
            linkTo("customer", customersTableId));

        TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.CREATE);

        confirmTickets(
            new TableNeed(
                ticketsNeed.tableName(), Map.of("name", ColumnType.STRING, "customer", ColumnType.LINK),
                ticketsNeed.operations(), ticketsNeed.ownerColumn(), List.of("name", "customer"), Map.of(),
                ticketsNeed.links()));

        doAnswer(
            runThenCall(() -> {
                dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID);
                dataTableService.addColumn(
                    customersTableId, new ColumnSpec("name", ColumnType.NUMBER), ENVIRONMENT_ID);
            })).when(dataTableRowService)
                .findRows(eq(customersTableId), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());

        assertRefusedWithExactMessage(
            () -> options("an"), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The request could not be carried out.");
    }

    @Test
    void testOptionsUseTheFirstVersionThatMayWriteTheLinkAndWhoseStoredTablesAreTheTargets() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        TableNeed readNeed = newTicketsNeed(AppDataTableOperation.READ);
        TableNeed titleNeed = withWritableColumns(newTicketsNeed(AppDataTableOperation.values()), "title");
        TableNeed createNeed = newTicketsNeed(Map.of("name", ColumnType.STRING), AppDataTableOperation.CREATE);

        Map<String, Long> linkedDataTableIds = Map.of("customer", customersTableId);

        TableReach readReach = new TableReach(1L, TICKETS_KEY, readNeed, ticketsTableId, linkedDataTableIds);
        TableReach titleReach = new TableReach(2L, TICKETS_KEY, titleNeed, ticketsTableId, linkedDataTableIds);
        TableReach movedReach = new TableReach(
            3L, TICKETS_KEY, newTicketsNeed(AppDataTableOperation.values()), ticketsTableId,
            Map.of("customer", requestsTableId));
        TableReach createReach = new TableReach(4L, TICKETS_KEY, createNeed, ticketsTableId, linkedDataTableIds);

        doReturn(new AppReach(List.of(), List.of(), List.of(readReach, titleReach, movedReach, createReach), List.of()))
            .when(appReachResolver)
            .getReach(any());

        AppTableOptionsDTO options = options(null);

        assertThat(options.options()).containsExactly(
            Map.of("id", customerId, "label", "Ana", "values", Map.of("name", "Ana")));

        doReturn(new AppReach(List.of(), List.of(), List.of(readReach, movedReach), List.of())).when(appReachResolver)
            .getReach(any());

        assertRefused(() -> options(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testListIsUnavailableWhenTheLinkMovesMeanwhile() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);
        insertTicket(USER_A_ID, "Desk", null);

        doAnswer(callThenRun(this::moveCustomerLinkInTheDatabase)).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong());

        assertRefused(() -> list(TICKETS_KEY, null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testListIsUnavailableWhenTheLinkMovesAndNoRowHoldsIt() {
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Desk", null);

        doAnswer(callThenRun(this::moveCustomerLinkInTheDatabase)).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong());

        assertRefused(() -> list(TICKETS_KEY, null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testListIsUnavailableWhenTheLinkColumnIsRemovedMeanwhile(boolean filtered) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(runThenCall(this::removeCustomerLink)).when(dataTableRowService)
            .findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyList(), anyLong());

        List<List<DataTableRowFilter>> conditions = filtered
            ? customerConditions(Operation.EQUALS, customerId) : null;

        assertRefused(() -> list(TICKETS_KEY, conditions), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testListIsUnavailableWhenTheLinkColumnIsRemovedBeforeTheRowsAreCounted() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(runThenCall(this::removeCustomerLink)).when(dataTableRowService)
            .countRows(anyLong(), any(), anyLong());

        assertRefused(
            () -> list(TICKETS_KEY, customerConditions(Operation.EQUALS, customerId)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testSummarizeByALinkIsUnavailableWhenTheLinkColumnIsRemovedMeanwhile() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(runThenCall(this::replaceCustomerLinkByANumber)).when(dataTableRowService)
            .summarizeRows(anyLong(), any(), any(), any(), anyLong());

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testSummarizeByALinkIsUnavailableWhenTheLabelColumnBecomesALinkMeanwhile() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.READ));
        insertTicket(USER_A_ID, "Laptop", customerId);

        doAnswer(runThenCall(this::replaceCustomerNameByALink)).when(dataTableRowService)
            .summarizeRows(anyLong(), any(), any(), any(), anyLong());

        assertRefused(() -> summarizeTicketsByCustomer(null), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testOptionsAreUnavailableWhenTheLinkMovesAndTheLabelColumnBecomesALink() {
        insertCustomer("Ana", null);
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.CREATE));

        doAnswer(
            runThenCall(() -> {
                replaceCustomerNameByALink();
                moveCustomerLinkInTheDatabase();
            })).when(dataTableRowService)
                .findRows(eq(customersTableId), any(), any(), anyInt(), anyInt(), any(Duration.class), anyLong());

        assertRefused(() -> options("an"), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testAServerSetValueIsStoredWithALink() {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();

        TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.values());

        confirmTickets(
            new TableNeed(
                ticketsNeed.tableName(), ticketsNeed.columns(), ticketsNeed.operations(), ticketsNeed.ownerColumn(),
                List.of("customer"), Map.of("title", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Fixed")),
                ticketsNeed.links()));

        Map<String, Object> insertedRow =
            appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", customerId));

        assertThat(insertedRow).containsEntry("title", "Fixed")
            .containsKey("customer");

        long ticketId = (long) insertedRow.get("id");

        assertThat(getStoredCustomerId(ticketId)).isEqualTo(customerId);

        committedDataTableWebhookEvents.clear();

        assertRefusedWithExactMessage(
            () -> appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", 987654L)),
            AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND, "The chosen entry no longer exists.");

        assertThat(getNewestTicketId()).isEqualTo(ticketId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    @Test
    void testListLooksUpALinkedTableOnlyForRowsThatHoldTheLink() {
        createTicketsTable();
        confirmTickets(newTicketsNeed(AppDataTableOperation.values()));

        int emptyPageStatementCount = countListStatements();

        insertTicket(USER_A_ID, "Desk", null);

        int unlinkedPageStatementCount = countListStatements();

        insertTicket(USER_A_ID, "Laptop", insertCustomer("Ana", "Split"));

        int linkedPageStatementCount = countListStatements();

        TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.values());

        confirmTickets(
            new TableNeed(
                ticketsNeed.tableName(), Map.of("title", ColumnType.STRING), ticketsNeed.operations(),
                ticketsNeed.ownerColumn(), List.of("title"), Map.of()));

        int statementCountWithoutLinks = countListStatements();

        assertThat(statementCountWithoutLinks).isEqualTo(23);
        assertThat(emptyPageStatementCount).isEqualTo(statementCountWithoutLinks);
        assertThat(unlinkedPageStatementCount).isGreaterThan(statementCountWithoutLinks)
            .isLessThan(linkedPageStatementCount);
    }

    @Test
    void testListAsksForTheLinkedRowsOfAPageAtOnce() {
        createTicketsTable();

        long agentsTableId = createLinkedTable(new ColumnSpec("name", ColumnType.STRING));

        dataTableService.addColumn(ticketsTableId, linkTo("agent", agentsTableId), ENVIRONMENT_ID);

        TableNeed ticketsNeed = newTicketsNeed(AppDataTableOperation.values());

        Map<String, ColumnType> columns = new HashMap<>(ticketsNeed.columns());
        Map<String, LinkNeed> links = new HashMap<>(ticketsNeed.links());

        columns.put("agent", ColumnType.LINK);
        links.put("agent", new LinkNeed("agents", Map.of("name", ColumnType.STRING), "name"));

        confirmTickets(
            new TableNeed(
                ticketsNeed.tableName(), columns, ticketsNeed.operations(), ticketsNeed.ownerColumn(),
                ticketsNeed.writableColumns(), Map.of(), links),
            Map.of("customer", customersTableId, "agent", agentsTableId));

        List<List<String>> statementsByPage = new ArrayList<>();

        for (int rowCount : List.of(1, 199)) {
            for (int index = 0; index < rowCount; index++) {
                long customerId = insertCustomer("Customer %s of %s".formatted(index, rowCount), "Split");
                long agentId = insertInto(agentsTableId, Map.of("name", "Agent " + index));

                insertInto(
                    ticketsTableId,
                    Map.of(
                        "title", "Laptop", "requester", String.valueOf(USER_A_ID), "customer", customerId, "agent",
                        agentId));
            }

            statementsByPage.add(
                getStatements(
                    () -> {
                        AppTablePageDTO page = appTableExecutionFacade.list(
                            TICKETS_KEY, null, new AppTableQueryDTO(null, null, 200, 0));

                        assertThat(page.rows())
                            .hasSize((int) page.total())
                            .allSatisfy(row -> {
                                assertThat(row.get("customer")).isInstanceOf(Map.class);
                                assertThat(row.get("agent")).isInstanceOf(Map.class);
                            });
                    }));
        }

        List<String> oneRowStatements = statementsByPage.getFirst();
        List<String> manyRowsStatements = statementsByPage.getLast();

        assertThat(manyRowsStatements).hasSameSizeAs(oneRowStatements);

        for (long linkedDataTableId : List.of(customersTableId, agentsTableId)) {
            String physicalName = DataTablePhysicalNameUtils.getPhysicalName(ENVIRONMENT_ID, linkedDataTableId);

            assertThat(manyRowsStatements)
                .filteredOn(statement -> statement.contains("\"" + physicalName + "\""))
                .hasSize(1);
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
                () -> appTableExecutionFacade.delete(KEY, null, refusedRowId),
                AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED,
                "Rows of this table cannot be deleted here, because other data would change.");
        }

        assertThat(countRows()).isEqualTo(2);
        assertThat(getRow(rowId)).isEqualTo(before);
        assertThat(getLinkedRowId(linkingTableId, linkingRowId)).isEqualTo(rowId);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();

        assertOnlyOwnTitles(list(KEY, null), "Laptop", "Desk");
        assertThat(appTableExecutionFacade.insert(KEY, null, Map.of("title", "Lamp"))).containsEntry("title", "Lamp");
        assertThat(appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Chair")))
            .containsEntry("title", "Chair");
        assertThat(summarize(null, null)).isNotNull();
    }

    private static void assertOnlyOwnTitles(AppTablePageDTO page, String... titles) {
        assertThat(page.rows())
            .allSatisfy(row -> assertThat(row).containsEntry("requester", String.valueOf(USER_A_ID)))
            .extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    private void assertTotals(
        @Nullable List<List<DataTableRowFilter>> conditions, long expectedCount, long expectedTotal) {

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            KEY, null,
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
            () -> appTableExecutionFacade.insert(KEY, null, values), AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertThatThrownBy(() -> appTableExecutionFacade.insert(KEY, null, values))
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

    private List<ThrowingCallable> getEveryCall(long rowId) {
        return List.of(
            () -> list(KEY, null), () -> summarize(null, null),
            () -> appTableExecutionFacade.insert(KEY, null, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.update(KEY, null, rowId, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.delete(KEY, null, rowId));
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
        return appTableExecutionFacade.list(key, null, new AppTableQueryDTO(conditions, null, 100, 0));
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
            KEY, null,
            new AppTableSummaryQueryDTO(conditions, groupColumns, List.of(measure), List.of(), 100, timeZone));
    }

    private void setMaxSizeBytes(long maxSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        dataTable.setMaxSizeBytes(maxSizeBytes);
    }

    private void assertCustomer(long ticketId, long customerId, String label, String... columnNames) {
        Map<String, Object> customer = getListedCustomer(ticketId);

        assertThat(customer).containsOnlyKeys("id", "label", "values")
            .containsEntry("id", customerId)
            .containsEntry("label", label);
        assertThat((Map<?, ?>) customer.get("values")).extracting(Map::keySet)
            .isEqualTo(Set.of(columnNames));
        assertOnlyPlainValues(customer);
        assertThat(appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of()))
            .containsEntry("customer", customer);
    }

    private void assertCustomerComparisonIsRefused(Operation operation, Object value) {
        String message = "'customer' can only be compared with an id.";

        assertRefusedWithMessage(() -> list(TICKETS_KEY, customerConditions(operation, value)), message);
        assertRefusedWithMessage(() -> summarizeTickets(customerConditions(operation, value)), message);
    }

    private void assertErrorTellsNothing(String body) throws Exception {
        MvcResult mvcResult = performCall(body)
            .andExpect(status().is4xxClientError())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        String answer = response.getContentAsString();

        assertNothingHidden(answer);
        assertThat(answer).doesNotContain(
            getTableName(customersTableId), "Ana", "Split", "data table " + customersTableId);
    }

    private void assertEveryTicketCallIsUnavailable(long ticketId, long linkedRowId) {
        DataTableRow before = dataTableRowService.getRow(ticketsTableId, ticketId, ENVIRONMENT_ID);

        Mockito.clearInvocations(dataTableRowFacade, dataTableRowService);

        for (ThrowingCallable call : getEveryTicketCall(ticketId, linkedRowId)) {
            assertRefusedWithExactMessage(
                call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE,
                "The data table bound under 'tickets' no longer fits its binding");
        }

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);

        assertThat(dataTableRowService.listRows(ticketsTableId, 100, 0, ENVIRONMENT_ID)).containsExactly(before);
    }

    private void assertJson(String answer, String expectedAnswer) {
        assertThat(objectMapper.readTree(answer)).isEqualTo(objectMapper.readTree(expectedAnswer));
    }

    private void assertWritesAreRolledBack(Runnable runnable, AppDataTableOperation... operations) {
        long customerId = insertCustomer("Ana", "Split");

        createTicketsTable();
        confirmTickets(newTicketsNeed(operations));

        long ticketId = insertTicket(USER_A_ID, "Laptop", null);

        DataTableRow before = dataTableRowService.getRow(ticketsTableId, ticketId, ENVIRONMENT_ID);

        committedDataTableWebhookEvents.clear();

        doAnswer(callThenRun(runnable)).when(dataTableRowFacade)
            .insertRow(anyLong(), anyMap(), anyLong());
        doAnswer(callThenRun(runnable)).when(dataTableRowFacade)
            .updateRow(anyLong(), anyLong(), anyMap(), anyLong());

        assertRefused(
            () -> appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", customerId)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        assertRefused(
            () -> appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("customer", customerId)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        assertThat(dataTableRowService.listRows(ticketsTableId, 100, 0, ENVIRONMENT_ID)).containsExactly(before);
        assertThat(committedDataTableWebhookEvents.getRows()).isEmpty();
    }

    private void confirmTickets(TableNeed ticketsNeed) {
        confirmTickets(ticketsNeed, Map.of("customer", customersTableId));
    }

    private void confirmTickets(TableNeed ticketsNeed, Map<String, Long> linkedDataTableIds) {
        for (AppDataTable appDataTable : appDataTableService.getConfirmedRows(appInstanceId)) {
            if (TICKETS_KEY.equals(appDataTable.getKey())) {
                appDataTableService.withdraw(appInstanceId, TICKETS_KEY, appDataTable.getNeedHash());
            }
        }

        appDataTableService.confirm(appInstanceId, TICKETS_KEY, ticketsNeed, ticketsTableId, linkedDataTableIds);

        newAppTestFixture().nameConfirmedNeeds(appInstanceId);
    }

    private long createLinkedTable(ColumnSpec... columnSpecs) {
        long dataTableId = createDataTable(WORKSPACE_ID, columnSpecs);

        createdDataTableIds.addFirst(createdDataTableIds.removeLast());

        return dataTableId;
    }

    private void createTicketsTable() {
        if (customersTableId == 0) {
            customersTableId = createLinkedTable(getCustomerColumns());
        }

        ticketsTableId = createDataTable(
            WORKSPACE_ID, new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
            linkTo("customer", customersTableId));
    }

    private String getAnswer(String body) throws Exception {
        MvcResult mvcResult = performCall(body)
            .andExpect(status().isOk())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString();
    }

    private List<ThrowingCallable> getEveryTicketCall(long ticketId, long linkedRowId) {
        return List.of(
            () -> list(TICKETS_KEY, null),
            () -> list(TICKETS_KEY, customerConditions(Operation.EQUALS, linkedRowId)),
            () -> summarizeTickets(null),
            () -> summarizeTicketsByCustomer(null),
            () -> options(null),
            () -> options("hid"),
            () -> appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.insert(TICKETS_KEY, null, Map.of("customer", linkedRowId)),
            () -> appTableExecutionFacade.update(TICKETS_KEY, null, ticketId, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.update(TICKETS_KEY, null, 987654L, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.delete(TICKETS_KEY, null, ticketId),
            () -> appTableExecutionFacade.delete(TICKETS_KEY, null, 987654L));
    }

    private long insertPreview(TableNeed ticketsNeed, AppHostingTarget hostingTarget) {
        App app = new App();

        app.setName("preview-app");
        app.setOwnerUserId(USER_A_ID);
        app.setProjectId(WORKSPACE_ID);

        App createdApp = appService.create(app);

        long appId = Objects.requireNonNull(createdApp.getId());

        appService.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of(TICKETS_KEY, ticketsNeed), Map.of(), Map.of()));
        appService.acceptNeeds(appId);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setOwnerUserId(USER_A_ID);
        appInstance.setUserAuthMode(
            hostingTarget == AppHostingTarget.BYTECHEF ? AppUserAuthMode.REQUIRED : AppUserAuthMode.NONE);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        AppInstance preview = appInstanceService.create(appInstance);

        return Objects.requireNonNull(preview.getId());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getListedCustomer(long ticketId) {
        List<Map<String, Object>> rows = listRows(
            TICKETS_KEY, List.of(List.of(filter("id", Operation.EQUALS, ticketId))));

        assertThat(rows).hasSize(1);

        Map<String, Object> row = rows.getFirst();

        return (Map<String, Object>) row.get("customer");
    }

    private long getNewestTicketId() {
        List<DataTableRow> dataTableRows = dataTableRowService.listRows(ticketsTableId, 100, 0, ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRows.getLast();

        return dataTableRow.id();
    }

    private @Nullable Object getStoredCustomerId(long ticketId) {
        DataTableRow ticketRow = Objects.requireNonNull(
            dataTableRowService.getRow(ticketsTableId, ticketId, ENVIRONMENT_ID));

        Map<String, Object> values = ticketRow.values();

        return values.get("customer");
    }

    private long getSummarizedRowCount(@Nullable List<List<DataTableRowFilter>> conditions) {
        AppTableSummaryDTO summary = summarizeTickets(conditions);

        List<Group> groups = summary.groups();

        Group group = groups.getFirst();

        Map<String, @Nullable Object> values = group.values();

        return (long) Objects.requireNonNull(values.get("rows"));
    }

    private String getTableName(long dataTableId) {
        DataTable dataTable = dataTableService.getDataTable(dataTableId);

        return dataTable.getName();
    }

    private long insertCustomer(String name, @Nullable String city) {
        if (customersTableId == 0) {
            customersTableId = createLinkedTable(getCustomerColumns());
        }

        Map<String, Object> values = new HashMap<>();

        values.put("name", name);
        values.put("city", city);
        values.put("since", "2026-12-01");
        values.put("visits", 3);
        values.put("secret_note", "secret " + name);

        boolean firstOfItsName = !name.isEmpty() && customerNames.add(name);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            customersTableId, values, firstOfItsName ? name + "-external" : null, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private long insertInto(long dataTableId, Map<String, Object> values) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(dataTableId, values, ENVIRONMENT_ID);

        return dataTableRow.id();
    }

    private long insertTicket(long userId, String title, @Nullable Long customerId) {
        Map<String, Object> values = new HashMap<>();

        values.put("title", title);
        values.put("requester", String.valueOf(userId));
        values.put("customer", customerId);

        return insertInto(ticketsTableId, values);
    }

    private long moveCustomerLink() {
        long clientsTableId = createLinkedTable(getCustomerColumns());

        dataTableService.changeLinkColumn(
            ticketsTableId, "customer", new LinkSpec(clientsTableId, LinkDeleteRule.BLOCK, null), ENVIRONMENT_ID);

        return clientsTableId;
    }

    private void setProjectVersion(int projectVersion) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", projectVersion,
            appInstance.getProjectDeploymentId());
    }

    private AppTableSummaryDTO summarizeTickets(@Nullable List<List<DataTableRowFilter>> conditions) {
        return appTableExecutionFacade.summarize(
            TICKETS_KEY, null,
            new AppTableSummaryQueryDTO(conditions, List.of(), List.of(COUNT_MEASURE), List.of(), 100, null));
    }

    private AppTableSummaryDTO summarizeTicketsByCustomer(@Nullable List<List<DataTableRowFilter>> conditions) {
        return appTableExecutionFacade.summarize(
            TICKETS_KEY, null,
            new AppTableSummaryQueryDTO(
                conditions, List.of(new GroupColumn("customer", null)), List.of(COUNT_MEASURE), List.of(), 100, null));
    }

    private AppTableOptionsDTO options(@Nullable String search) {
        return appTableExecutionFacade.options(TICKETS_KEY, null, "customer", search, 50, 0);
    }

    private int countListStatements() {
        List<String> statements = getStatements(() -> list(TICKETS_KEY, null));

        return statements.size();
    }

    private void replaceCustomerNameByALink() {
        createdDataTableIds.remove(requestsTableId);
        createdDataTableIds.addFirst(requestsTableId);

        dataTableService.removeColumn(customersTableId, "name", ENVIRONMENT_ID);
        dataTableService.addColumn(customersTableId, linkTo("name", requestsTableId), ENVIRONMENT_ID);
    }

    private void removeCustomerLink() {
        dataTableService.removeColumn(ticketsTableId, "customer", ENVIRONMENT_ID);
    }

    private void replaceCustomerLinkByANumber() {
        removeCustomerLink();

        dataTableService.addColumn(ticketsTableId, new ColumnSpec("customer", ColumnType.NUMBER), ENVIRONMENT_ID);
    }

    private void moveCustomerLinkInTheDatabase() {
        jdbcTemplate.update(
            "UPDATE data_table_link_column SET target_data_table_id = ? WHERE data_table_id = ?", requestsTableId,
            ticketsTableId);
    }

    private void assertListedTablesAgreeWithCalls(@Nullable Long userId) {
        Map<AppTableRows, AppTableDTO> tables = new EnumMap<>(AppTableRows.class);

        for (AppTableDTO table : appTableExecutionFacade.getTables()) {
            assertThat(tables.put(table.rows(), table)).isNull();
        }

        for (AppTableRows rows : AppTableRows.values()) {
            AppTableDTO table = tables.get(rows);

            Map<AppDataTableOperation, ThrowingCallable> calls = Map.of(
                AppDataTableOperation.READ, () -> listTitles(rows),
                AppDataTableOperation.CREATE,
                () -> appTableExecutionFacade.insert(TICKETS_KEY, rows, Map.of("title", "Desk")),
                AppDataTableOperation.UPDATE,
                () -> appTableExecutionFacade.update(TICKETS_KEY, rows, 987654L, Map.of("title", "Desk")),
                AppDataTableOperation.DELETE, () -> appTableExecutionFacade.delete(TICKETS_KEY, rows, 987654L));

            for (Map.Entry<AppDataTableOperation, ThrowingCallable> entry : calls.entrySet()) {
                AppDataTableOperation operation = entry.getKey();

                assertThat(getRefusal(entry.getValue()))
                    .as("%s of %s rows without a person: %s", operation, rows, userId == null)
                    .isEqualTo(getExpectedRefusal(table, operation, userId));
            }
        }
    }

    private AppTableDTO getOnlyTable() {
        List<AppTableDTO> tables = appTableExecutionFacade.getTables();

        assertThat(tables).hasSize(1);

        return tables.getFirst();
    }

    private void assertEveryStandaloneCallIsRefused(
        AppTableRows rows, long ticketId, AppErrorType appErrorType, String message) {

        List<DataTableRow> before = dataTableRowService.listRows(ticketsTableId, 100, 0, ENVIRONMENT_ID);

        Mockito.clearInvocations(dataTableRowFacade, dataTableRowService);

        for (ThrowingCallable call : getEveryStandaloneCall(rows, ticketId)) {
            assertRefusedWithExactMessage(call, appErrorType, message);
        }

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);

        assertThat(dataTableRowService.listRows(ticketsTableId, 100, 0, ENVIRONMENT_ID)).isEqualTo(before);
    }

    private List<ThrowingCallable> getEveryStandaloneCall(AppTableRows rows, long ticketId) {
        return List.of(
            () -> listTitles(rows), () -> getRowCount(rows), () -> getOptions(rows),
            () -> appTableExecutionFacade.insert(TICKETS_KEY, rows, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.update(TICKETS_KEY, rows, ticketId, Map.of("title", "Desk")),
            () -> appTableExecutionFacade.delete(TICKETS_KEY, rows, ticketId));
    }

    private AppTableOptionsDTO getOptions(AppTableRows rows) {
        return appTableExecutionFacade.options(TICKETS_KEY, rows, "customer", null, 50, 0);
    }

    private long getRowCount(AppTableRows rows) {
        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            TICKETS_KEY, rows,
            new AppTableSummaryQueryDTO(null, List.of(), List.of(COUNT_MEASURE), List.of(), 100, null));

        List<Group> groups = summary.groups();

        Group group = groups.getFirst();

        Map<String, @Nullable Object> values = group.values();

        return (long) Objects.requireNonNull(values.get("rows"));
    }

    private List<Object> getTicketTitles(long dataTableId) {
        List<DataTableRow> dataTableRows = dataTableRowService.listRows(dataTableId, 100, 0, ENVIRONMENT_ID);

        return dataTableRows.stream()
            .map(DataTableRow::values)
            .map(values -> values.get("title"))
            .toList();
    }

    private Map<String, Object> getTicketValues(long ticketId) {
        DataTableRow ticketRow = Objects.requireNonNull(
            dataTableRowService.getRow(ticketsTableId, ticketId, ENVIRONMENT_ID));

        return ticketRow.values();
    }

    private List<Object> listTitles(AppTableRows rows) {
        AppTablePageDTO page = appTableExecutionFacade.list(
            TICKETS_KEY, rows,
            new AppTableQueryDTO(
                null, List.of(new DataTableRowSort("id", DataTableRowSort.Direction.ASC)), 100, 0));

        List<Map<String, Object>> pageRows = page.rows();

        assertThat(page.total()).isEqualTo(pageRows.size());

        return pageRows.stream()
            .map(row -> row.get("title"))
            .toList();
    }

    private AppVersion publishNextVersion(TableNeed ticketsNeed, long dataTableId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appDataTableService.confirm(
            appInstanceId, TICKETS_KEY, ticketsNeed, dataTableId, Map.of("customer", customersTableId));

        return newAppTestFixture().publish(
            appInstance.getAppId(), new AppNeeds(Map.of(), Map.of(TICKETS_KEY, ticketsNeed), Map.of(), Map.of()),
            AppTestFixture.INSTANCE_PROJECT_VERSION + 1);
    }

    private AppDeployment createRelease(AppVersion appVersion, AppDeploymentStatus status) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(status);

        return appDeploymentService.create(appDeployment);
    }

    private AppDeployment startRelease(TableNeed ticketsNeed, long dataTableId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppVersion onlineAppVersion = appVersionService
            .fetchAppVersion(appInstance.getAppId(), AppTestFixture.INSTANCE_PROJECT_VERSION)
            .orElseThrow();

        jdbcTemplate.update(
            "UPDATE app_instance SET deployment_connection_id = 99 WHERE id = ?", appInstanceId);

        AppDeployment onlineRelease = createRelease(onlineAppVersion, AppDeploymentStatus.READY);

        appInstanceService.updateCurrentAppDeployment(appInstanceId, onlineRelease.getId());

        AppVersion nextAppVersion = publishNextVersion(ticketsNeed, dataTableId);

        setProjectVersion(AppTestFixture.INSTANCE_PROJECT_VERSION + 1);

        return createRelease(nextAppVersion, AppDeploymentStatus.BUILDING);
    }

    private void useStandaloneApp(TableNeed ticketsNeed, @Nullable Long userId) {
        appInstanceId = insertAppInstance("standalone-app", AppHostingTarget.SELF_HOSTED);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        jdbcTemplate.update(
            "UPDATE app SET kind = ? WHERE id = ?", AppKind.STANDALONE.ordinal(), appInstance.getAppId());

        confirmTickets(ticketsNeed);
        authenticateAs(appInstanceId, userId);
    }

    private void withdrawNewestConfirmation() {
        AppDataTable newestAppDataTable = appDataTableService.getConfirmedRows(appInstanceId)
            .stream()
            .max(Comparator.comparing(AppDataTable::getId))
            .orElseThrow();

        appDataTableService.withdraw(appInstanceId, TICKETS_KEY, newestAppDataTable.getNeedHash());
    }

    private static Stream<Arguments> unsafeNames() {
        String longName = "n".repeat(5000);

        return Stream.of(
            Arguments.of("sta\u0000tus", "sta?tus"),
            Arguments.of("sta\r\n\u0085tus", "sta???tus"),
            Arguments.of(longName, longName.substring(0, 100)),
            Arguments.of("n".repeat(99) + "\uD83D\uDE00", "n".repeat(99)));
    }
}
