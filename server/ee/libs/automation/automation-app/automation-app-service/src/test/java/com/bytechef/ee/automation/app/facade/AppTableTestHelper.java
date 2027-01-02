/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.web.rest.ByteChefAppCallApiController;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.event.DataTableWebhookEvent;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
final class AppTableTestHelper {

    private static final String TICKETS_KEY = "tickets";
    private static final long USER_A_ID = 41L;
    private static final long WORKSPACE_ID = 1L;

    private AppTableTestHelper() {
    }

    static void assertNothingHidden(String answer) {
        assertThat(answer).doesNotContainIgnoringCase(
            "secret", "external", "DataTableRow", "requester", "targetDataTableId");
    }

    static void assertOnlyPlainValues(@Nullable Object value) {
        switch (value) {
            case Map<?, ?> map -> map.forEach((key, mapValue) -> {
                assertThat(key).isInstanceOf(String.class);
                assertOnlyPlainValues(mapValue);
            });
            case Iterable<?> iterable -> iterable.forEach(item -> assertOnlyPlainValues(item));
            case null -> assertThat(value).isNull();
            default -> assertThat(value).isInstanceOfAny(
                String.class, Number.class, Boolean.class, java.util.Date.class);
        }
    }

    static void assertOnlyTitles(AppTablePageDTO page, String... titles) {
        assertThat(page.rows()).extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    static void assertRefused(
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

    static void assertRefusedWithExactMessage(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String message) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    static void assertRefusedWithMessage(ThrowingCallable throwingCallable, String message) {
        assertRefused(throwingCallable, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        assertThatThrownBy(throwingCallable).hasMessage(message);
    }

    static void assertRefusedWithName(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String name) {

        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'" + name + "'")
            .hasMessageNotContaining("\u0000")
            .extracting(exception -> AppErrorType.nameOf(((ConfigurationException) exception).getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    static Answer<Object> callThenRun(Runnable runnable) {
        return invocation -> {
            Object result = invocation.callRealMethod();

            runnable.run();

            return result;
        };
    }

    static List<List<DataTableRowFilter>> customerConditions(Operation operation, @Nullable Object value) {
        return List.of(List.of(filter("customer", operation, value)));
    }

    static DataTableRowFilter filter(String column, Operation operation, @Nullable Object value) {
        return new DataTableRowFilter(column, operation, value);
    }

    static ColumnSpec[] getCustomerColumns() {
        return new ColumnSpec[] {
            new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("city", ColumnType.STRING),
            new ColumnSpec("since", ColumnType.DATE), new ColumnSpec("visits", ColumnType.NUMBER),
            new ColumnSpec("secret_note", ColumnType.STRING)
        };
    }

    static @Nullable String getExpectedRefusal(
        @Nullable AppTableDTO table, AppDataTableOperation operation, @Nullable Long userId) {

        if (table == null) {
            return "APP_DATA_TABLE_REQUEST_INVALID";
        }

        List<AppDataTableOperation> operations = table.operations();

        if (!operations.contains(operation)) {
            return "APP_OPERATION_NOT_ALLOWED";
        }

        if (table.needsUser() && userId == null) {
            return "APP_USER_REQUIRED";
        }

        if (!table.available()) {
            return "APP_DATA_TABLE_UNAVAILABLE";
        }

        return operation == AppDataTableOperation.UPDATE || operation == AppDataTableOperation.DELETE
            ? "APP_DATA_TABLE_ROW_NOT_FOUND" : null;
    }

    static List<Object> getOptionIds(AppTableOptionsDTO options) {
        return options.options()
            .stream()
            .map(option -> option.get("id"))
            .toList();
    }

    static List<ILoggingEvent> getLogEvents(Class<?> loggerClass, Runnable runnable) {
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Logger logger = (Logger) LoggerFactory.getLogger(loggerClass);

        listAppender.start();
        logger.addAppender(listAppender);

        try {
            runnable.run();
        } finally {
            logger.detachAppender(listAppender);
        }

        return listAppender.list;
    }

    static @Nullable String getRefusal(ThrowingCallable call) {
        Throwable throwable = Assertions.catchThrowable(call);

        if (throwable == null) {
            return null;
        }

        assertThat(throwable).isInstanceOf(ConfigurationException.class);

        return AppErrorType.nameOf(((ConfigurationException) throwable).getErrorKey());
    }

    static Map<Object, Object> getRowCountsByCustomer(AppTableSummaryDTO summary) {
        Map<Object, Object> rowCounts = new LinkedHashMap<>();

        for (Group group : summary.groups()) {
            Map<String, @Nullable Object> keys = group.keys();
            Map<String, @Nullable Object> values = group.values();

            rowCounts.put(keys.get("customer"), values.get("rows"));
        }

        return rowCounts;
    }

    static List<String> getStatements(Runnable runnable) {
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Logger logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        Level level = logger.getLevel();

        listAppender.start();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(listAppender);

        try {
            runnable.run();
        } finally {
            logger.detachAppender(listAppender);
            logger.setLevel(level);
        }

        return listAppender.list.stream()
            .map(ILoggingEvent::getFormattedMessage)
            .filter(message -> message.startsWith("Executing") && message.contains("["))
            .toList();
    }

    static ColumnSpec linkTo(String columnName, long targetDataTableId) {
        return new ColumnSpec(
            columnName, ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, null));
    }

    static String newExpectedCustomer(long customerId) {
        return ("{\"id\":%d,\"label\":\"Ana\",\"values\":{\"name\":\"Ana\",\"city\":\"Split\",\"since\":\"2026-12-01\","
            + "\"visits\":3}}").formatted(customerId);
    }

    static TableNeed newStandaloneNeed(@Nullable String ownerColumn, AppDataTableOperation... operations) {
        TableNeed ticketsNeed = newTicketsNeed(operations);

        return new TableNeed(
            ticketsNeed.tableName(), ticketsNeed.columns(), ticketsNeed.operations(), ownerColumn,
            ticketsNeed.writableColumns(), Map.of(), ticketsNeed.links());
    }

    static TableNeed newTicketsNeed(AppDataTableOperation... operations) {
        return newTicketsNeed(
            Map.of(
                "name", ColumnType.STRING, "city", ColumnType.STRING, "since", ColumnType.DATE, "visits",
                ColumnType.NUMBER),
            operations);
    }

    static TableNeed newTicketsNeed(
        Map<String, ColumnType> linkedColumns, AppDataTableOperation... operations) {

        return new TableNeed(
            TICKETS_KEY, Map.of("title", ColumnType.STRING, "customer", ColumnType.LINK), Set.of(operations),
            "requester", List.of("title", "customer"), Map.of(),
            Map.of("customer", new LinkNeed("customers", linkedColumns, "name")));
    }

    static Answer<Object> runThenCall(Runnable runnable) {
        return invocation -> {
            runnable.run();

            return invocation.callRealMethod();
        };
    }

    static TableNeed withCallerId(TableNeed need) {
        return new TableNeed(
            need.tableName(), need.columns(), need.operations(), need.ownerColumn(), need.writableColumns(),
            Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)), need.links());
    }

    static TableNeed withWritableColumns(TableNeed need, String... writableColumns) {
        return new TableNeed(
            need.tableName(), need.columns(), need.operations(), need.ownerColumn(), List.of(writableColumns),
            Map.of(), need.links());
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

    static void assertOnlyOwnTitles(AppTablePageDTO page, String... titles) {
        assertThat(page.rows())
            .allSatisfy(row -> assertThat(row).containsEntry("requester", String.valueOf(USER_A_ID)))
            .extracting(row -> row.get("title"))
            .containsExactly((Object[]) titles);
    }

    static void assertTotals(
        AppTableExecutionFacade appTableExecutionFacade, @Nullable List<List<DataTableRowFilter>> conditions,
        long expectedCount, long expectedTotal) {

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            "requests", null,
            new AppTableSummaryQueryDTO(
                conditions, List.of(),
                List.of(new Measure("rows", Function.COUNT, null), new Measure("total", Function.SUM, "amount")),
                List.of(),
                100, null));

        List<Group> groups = summary.groups();

        assertThat(groups).hasSize(1);

        Group group = groups.getFirst();

        Map<String, @Nullable Object> values = group.values();

        assertThat(values.get("rows")).isEqualTo(expectedCount);
        assertThat(new BigDecimal(String.valueOf(values.get("total")))).isEqualByComparingTo(
            BigDecimal.valueOf(expectedTotal));
    }

    static Object getLinkedRowId(DataTableRowService dataTableRowService, long linkingTableId, long linkingRowId) {
        DataTableRow linkingRow = Objects.requireNonNull(
            dataTableRowService.getRow(linkingTableId, linkingRowId, Environment.PRODUCTION.ordinal()));

        Map<String, Object> values = linkingRow.values();

        return values.get("request");
    }

    static void waitUntilAnotherSessionWaitsForThisTransaction(JdbcTemplate jdbcTemplate) {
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

    static void inNewTransaction(PlatformTransactionManager platformTransactionManager, Runnable runnable) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(status -> runnable.run());
    }

    static long insertPreview(
        AppService appService, AppInstanceService appInstanceService, TableNeed ticketsNeed,
        AppHostingTarget hostingTarget) {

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

    static ResultActions performAppCall(
        AppTableExecutionFacade appTableExecutionFacade, ObjectMapper objectMapper, AppPrincipal appPrincipal,
        String body) throws Exception {

        ApplicationProperties callApplicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = callApplicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(1000);

        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer = Mockito.mock(ByteChefAppCallAuthorizer.class);

        Mockito.when(byteChefAppCallAuthorizer.authorize(appPrincipal.appInstanceId()))
            .thenReturn(appPrincipal);

        MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                new ByteChefAppCallApiController(
                    Mockito.mock(AppFacade.class), callApplicationProperties,
                    Mockito.mock(AppWorkflowExecutionFacade.class), byteChefAppCallAuthorizer,
                    Mockito.mock(ByteChefAppPreviewReportFacade.class),
                    Mockito.mock(ByteChefAppPreviewSelectionFacade.class), Mockito.mock(ByteChefAppPublishFacade.class),
                    Mockito.mock(ByteChefAppSourceFacade.class), appTableExecutionFacade, objectMapper))
            .build();

        return mockMvc.perform(
            post("/internal/bytechef-app-instances/{id}/calls", appPrincipal.appInstanceId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
