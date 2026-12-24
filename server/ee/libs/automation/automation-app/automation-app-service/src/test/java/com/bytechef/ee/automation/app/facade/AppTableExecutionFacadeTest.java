/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.exception.ByteChefAppCallLimitExceededException;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.exception.DataTableStorageLimitExceededException;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort.Direction;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppTableExecutionFacadeTest {

    private static final long APP_INSTANCE_ID = 2L;
    private static final String CALL_REFUSED_MESSAGE = "The request could not be carried out.";
    private static final long DATA_TABLE_ID = 5L;
    private static final DataTableRowGroups GROUPS = new DataTableRowGroups(
        List.of(new Group(Map.of("status", "Waiting"), Map.of("rows", 3L))), true);
    private static final long WORKSPACE_ID = 3L;

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final AppReachResolver appReachResolver = mock(AppReachResolver.class);
    private AppTableExecutionFacade appTableExecutionFacade;
    private final AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(Duration.ofMillis(50));
    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
    private final DataTableRowFacade dataTableRowFacade = mock(DataTableRowFacade.class);
    private final DataTableRowService dataTableRowService = mock(DataTableRowService.class);
    private final DataTableService dataTableService = mock(DataTableService.class);
    private final ExternalInvocationRecorder externalInvocationRecorder = mock(ExternalInvocationRecorder.class);

    @BeforeEach
    void beforeEach() {
        AppInstance appInstance = mock(AppInstance.class);

        when(appInstance.getAppId()).thenReturn(1L);
        when(appInstance.getId()).thenReturn(APP_INSTANCE_ID);
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.BYTECHEF);
        when(appInstance.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);

        App app = mock(App.class);

        when(app.getStatus()).thenReturn(AppStatus.ACTIVE);

        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppService appService = mock(AppService.class);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);
        when(appService.getApp(1L)).thenReturn(app);

        allow(AppDataTableOperation.READ);

        appTableExecutionFacade = new AppTableExecutionFacadeImpl(
            appInstanceService, applicationProperties, appReachResolver, appService, appTableSummaryPlaces,
            beanFactory.getBeanProvider(DataTableRowFacade.class),
            beanFactory.getBeanProvider(DataTableRowService.class),
            beanFactory.getBeanProvider(DataTableService.class), externalInvocationRecorder,
            mock(PlatformTransactionManager.class));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new TestingAuthenticationToken(
                new AppPrincipal(
                    "public", 1L, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION, new AppUser(4L, "user")),
                null));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCallIsRefusedWithoutTheDataTableModule() {
        assertRefused(
            () -> appTableExecutionFacade.list("requests", new AppTableQueryDTO(null, null, 10, 0)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        verify(externalInvocationRecorder).record(any());
    }

    @Test
    void testSummaryIsRecordedAsSummarize() {
        addDataTableModule();
        whenSummarized(GROUPS);

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize("requests", newQuery("status", null));

        assertThat(summary).isEqualTo(new AppTableSummaryDTO(GROUPS.groups(), true, "UTC"));
        assertRecorded(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testRefusedSummaryIsRecordedAsSummarize() {
        addDataTableModule();
        allow(AppDataTableOperation.CREATE);

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", newQuery("status", null)),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRecorded(ExternalInvocationStatus.ERROR);
    }

    @Test
    void testSummaryOverTheTimeoutIsRefused() {
        addDataTableModule();

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenThrow(new QueryTimeoutException("SELECT secret"));

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", newQuery("status", null)),
            AppErrorType.APP_DATA_TABLE_TIMEOUT, "The summary took too long. Narrow the filter.");
        assertRecorded(ExternalInvocationStatus.ERROR);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "null, PT10S", "PT3S, PT3S"
    }, nullValues = "null")
    void testSummaryTimeout(Duration summaryTimeout, Duration expectedTimeout) {
        addDataTableModule();
        whenSummarized(GROUPS);

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.DataTable dataTable = app.getDataTable();

        dataTable.setSummaryTimeout(summaryTimeout);

        appTableExecutionFacade.summarize("requests", newQuery("status", null));

        verify(dataTableRowService).summarizeRows(
            eq(DATA_TABLE_ID), any(), any(), eq(expectedTimeout), anyLong());
    }

    @ParameterizedTest
    @CsvSource({
        "PT0S", "PT-1S"
    })
    void testSummaryTimeoutThatIsNotPositiveIsAServerError(Duration summaryTimeout) {
        addDataTableModule();
        whenSummarized(GROUPS);

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.DataTable dataTable = app.getDataTable();

        dataTable.setSummaryTimeout(summaryTimeout);

        assertThatExceptionOfType(IllegalStateException.class)
            .isThrownBy(() -> appTableExecutionFacade.summarize("requests", newQuery("status", null)))
            .withMessage(
                "bytechef.app.data-table.summary-timeout must be a positive duration, but was " + summaryTimeout);

        verify(dataTableRowService, never()).summarizeRows(anyLong(), any(), any(), any(), anyLong());

        assertRecorded(ExternalInvocationStatus.ERROR);
    }

    @Test
    void testUnknownSortIsRefusedWithAShortName() {
        addDataTableModule();

        AppTableSummaryQueryDTO query = new AppTableSummaryQueryDTO(
            null, List.of(new GroupColumn("status", null)), List.of(new Measure("rows", Function.COUNT, null)),
            List.of(new DataTableRowSort("a\n" + "b".repeat(200), Direction.ASC)), 100, null);

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", query), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "Sort 'a?" + "b".repeat(98) + "' names neither a group column nor a measure");
    }

    @Test
    void testTimeZoneThatTheDatabaseDoesNotKnowIsReplacedByUtc() {
        addDataTableModule();

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenThrow(new DataTableUnknownTimeZoneException(ZoneId.of("Europe/Zagreb")))
            .thenReturn(GROUPS);

        List<GroupColumn> groupColumns = List.of(new GroupColumn("status", null));
        List<Measure> measures = List.of(new Measure("Rows", Function.COUNT, null));
        List<DataTableRowSort> sorts = List.of(
            new DataTableRowSort("rows", Direction.DESC), new DataTableRowSort("Status", Direction.ASC));

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize(
            "requests", new AppTableSummaryQueryDTO(null, groupColumns, measures, sorts, 7, "Europe/Zagreb"));

        assertThat(summary).isEqualTo(new AppTableSummaryDTO(GROUPS.groups(), true, "UTC"));

        ArgumentCaptor<DataTableRowSummary> summaryCaptor = ArgumentCaptor.forClass(DataTableRowSummary.class);

        verify(dataTableRowService, times(2)).summarizeRows(
            anyLong(), any(), summaryCaptor.capture(), any(), anyLong());

        assertThat(summaryCaptor.getAllValues()).containsExactly(
            new DataTableRowSummary(groupColumns, measures, sorts, 7, ZoneId.of("Europe/Zagreb")),
            new DataTableRowSummary(groupColumns, measures, sorts, 7, ZoneId.of("UTC")));
        assertRecorded(ExternalInvocationStatus.SUCCESS);
    }

    @ParameterizedTest
    @CsvSource({
        "2, 4, app, 'Too many totals of this app are being computed, try again later'",
        "3, 10, server, 'The server is busy, try again later'"
    })
    void testSummaryWithoutAFreePlaceLeavesOnlyALogLine(
        long firstAppInstanceId, int placeCount, String limitName, String expectedMessage) throws InterruptedException {

        addDataTableModule();

        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Logger logger = (Logger) LoggerFactory.getLogger(AppTableSummaryPlaces.class);

        listAppender.start();
        logger.addAppender(listAppender);

        CountDownLatch finishLatch = new CountDownLatch(1);

        List<Thread> threads = occupyPlaces(firstAppInstanceId, placeCount, finishLatch);

        try {
            assertThatExceptionOfType(ByteChefAppCallLimitExceededException.class)
                .isThrownBy(() -> appTableExecutionFacade.summarize("requests", newQuery("status", null)))
                .withMessage(expectedMessage)
                .satisfies(exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(2));

            verify(externalInvocationRecorder, never()).record(any());

            assertThat(listAppender.list).singleElement()
                .satisfies(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.INFO);
                    assertThat(event.getFormattedMessage()).isEqualTo(
                        "A summary of app instance 2 found no free place, the limit of the %s is full", limitName);
                });

            assertRefused(
                () -> appTableExecutionFacade.summarize("requests", newQuery("salary", null)),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'salary' is not a column of the data table");
        } finally {
            finishLatch.countDown();
            logger.detachAppender(listAppender);

            for (Thread thread : threads) {
                thread.join();
            }
        }
    }

    @Test
    void testColumnDroppedDuringTheSummaryNamesNoOtherColumn() {
        addDataTableModule();

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenAnswer(invocation -> {
                whenDataTableHas(new ColumnSpec("salary", ColumnType.NUMBER));

                throw new IllegalArgumentException("Unknown column: status; available columns: salary");
            });

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> appTableExecutionFacade.summarize("requests", newQuery("status", null)))
            .withMessageNotContaining("salary")
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(AppErrorType.APP_DATA_TABLE_UNAVAILABLE.getErrorKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "status", "id"
    })
    void testMessageAboutAListedColumnReachesTheApp(String columnName) {
        addDataTableModule();

        DataTableColumnException dataTableColumnException = new DataTableColumnException(
            columnName, "Value 'secret-value' is not a valid integer for column '%s'".formatted(columnName));

        whenListed(dataTableColumnException);

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(this::list)
            .withMessage(dataTableColumnException.getMessage())
            .withCause(dataTableColumnException)
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(AppErrorType.APP_DATA_TABLE_REQUEST_INVALID.getErrorKey());

        assertRecordedMessage("The data table call failed");
    }

    @ParameterizedTest
    @MethodSource("errorsThatTheAppDoesNotSee")
    void testOtherErrorsOfTheRowServiceGetTheFixedTextAndAreLoggedOnce(RuntimeException runtimeException) {
        addDataTableModule();
        whenListed(runtimeException);

        assertRefusedWithFixedText(
            this::list, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, CALL_REFUSED_MESSAGE, runtimeException);
    }

    @Test
    void testSummaryOfAColumnThatIsNotListedGetsTheFixedText() {
        addDataTableModule();

        DataTableColumnException dataTableColumnException = new DataTableColumnException(
            "salary", "The function SUM does not fit column 'salary' of type STRING");

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenThrow(dataTableColumnException);

        assertRefusedWithFixedText(
            () -> appTableExecutionFacade.summarize("requests", newQuery("status", null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, CALL_REFUSED_MESSAGE, dataTableColumnException);
    }

    @Test
    void testLinkedRowThatDoesNotExistGetsItsOwnText() {
        allow(AppDataTableOperation.UPDATE);
        addDataTableModule();

        DataTableException dataTableException = new DataTableException(
            "Column 'customer' links to external id 'secret' which matches no row of data table 7",
            DataTableErrorType.LINKED_ROW_NOT_FOUND);

        when(dataTableRowService.countRows(anyLong(), any(), anyLong())).thenReturn(1L);
        when(dataTableRowFacade.updateRow(anyLong(), anyLong(), anyMap(), anyLong())).thenThrow(dataTableException);

        assertRefusedWithFixedText(
            () -> appTableExecutionFacade.update("requests", 8L, Map.of()),
            AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND, "The chosen entry no longer exists.",
            dataTableException);
    }

    @Test
    void testRowThatIsStillLinkedGetsItsOwnText() {
        allow(AppDataTableOperation.DELETE);
        addDataTableModule();

        DataTableException dataTableException = new DataTableException(
            "Rows to delete from data table 5 are linked from 3 rows in payroll.request; no row was deleted",
            DataTableErrorType.ROW_STILL_LINKED);

        when(dataTableRowService.deleteRows(anyLong(), any(), anyLong())).thenThrow(dataTableException);

        assertRefusedWithFixedText(
            () -> appTableExecutionFacade.delete("requests", 8L), AppErrorType.APP_DATA_TABLE_ROW_IN_USE,
            "This row is still used by other data and cannot be deleted.", dataTableException);
    }

    @Test
    void testValueThatTheDatabaseRefusesKeepsItsText() {
        addDataTableModule();
        whenListed(new DataIntegrityViolationException("INSERT INTO secret"));

        assertRefused(
            this::list, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "The data table cannot hold a value that was sent");
        assertRecordedMessage("The data table call failed");
    }

    @Test
    void testStorageLimitKeepsItsText() {
        addDataTableModule();
        whenListed(new DataTableStorageLimitExceededException(10, 5));

        assertRefused(
            this::list, AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED, "The data table storage limit is reached");
    }

    @Test
    void testDatabaseWithoutUtcKeepsTheTextOfTheTimeZone() {
        addDataTableModule();

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenThrow(new DataTableUnknownTimeZoneException(ZoneId.of("UTC")));

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", newQuery("status", null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The database does not know the time zone 'UTC'");
    }

    @Test
    void testSummaryThatIsWrittenWronglyKeepsItsText() {
        addDataTableModule();

        Measure measure = new Measure("rows", Function.COUNT, null);

        assertRefused(
            () -> appTableExecutionFacade.summarize(
                "requests",
                new AppTableSummaryQueryDTO(null, List.of(), List.of(measure, measure), List.of(), 100, null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "Measure 'rows' has the name of another measure or of a group column");
        assertRefused(
            () -> appTableExecutionFacade.summarize(
                "requests",
                new AppTableSummaryQueryDTO(null, List.of(), List.of(measure), List.of(), 501, null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "The limit of a summary must be from 1 to 500, got 501");
    }

    static Stream<RuntimeException> errorsThatTheAppDoesNotSee() {
        return Stream.of(
            new DataTableColumnException("salary", "Value 'a' is not a valid number for column 'salary'"),
            new DataTableColumnException("external_id", "Value for column 'external_id' must be a single value"),
            new IllegalArgumentException("Unknown column: status; available columns: salary"),
            new IllegalArgumentException("Data table 5 not found in this environment"),
            new DataTableException(
                "Filter operation LESS is not supported on link column 'customer'", DataTableErrorType.FILTER_INVALID),
            new DataTableException(
                "Value 'a' is not a valid link for column 'customer'", DataTableErrorType.ROW_VALUE_INVALID));
    }

    private void addDataTableModule() {
        beanFactory.addBean("dataTableRowFacade", dataTableRowFacade);
        beanFactory.addBean("dataTableRowService", dataTableRowService);
        beanFactory.addBean("dataTableService", dataTableService);

        whenDataTableHas(new ColumnSpec("status", ColumnType.STRING), new ColumnSpec("salary", ColumnType.NUMBER));
    }

    private void allow(AppDataTableOperation operation) {
        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("status", ColumnType.STRING), Set.of(operation), null, List.of(), Map.of());

        AppReach appReach = new AppReach(
            List.of(), List.of(), List.of(new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID)), List.of());

        when(appReachResolver.getReach(any())).thenReturn(appReach);
    }

    private void assertRecordedMessage(String message) {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder).record(eventCaptor.capture());

        ExternalInvocationEvent event = eventCaptor.getValue();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.errorMessage()).isEqualTo(message);
    }

    private void assertRecorded(ExternalInvocationStatus status) {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder).record(eventCaptor.capture());

        ExternalInvocationEvent event = eventCaptor.getValue();

        assertThat(event.operationName()).isEqualTo("SUMMARIZE");
        assertThat(event.status()).isEqualTo(status);
    }

    private static void assertRefused(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(throwingCallable)
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(appErrorType.getErrorKey());
    }

    private static void assertRefused(ThrowingCallable throwingCallable, AppErrorType appErrorType, String message) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(throwingCallable)
            .withMessage(message)
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(appErrorType.getErrorKey());
    }

    private void assertRefusedWithFixedText(
        ThrowingCallable throwingCallable, AppErrorType appErrorType, String message, RuntimeException cause) {

        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        Logger logger = (Logger) LoggerFactory.getLogger(AppTableExecutionFacadeImpl.class);

        listAppender.start();
        logger.addAppender(listAppender);

        try {
            assertThatExceptionOfType(ConfigurationException.class)
                .isThrownBy(throwingCallable)
                .withMessage(message)
                .withCause(cause)
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(appErrorType.getErrorKey());
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(listAppender.list).singleElement()
            .satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.INFO);
                assertThat(event.getFormattedMessage()).isEqualTo(
                    "The data table call of app instance 2 under 'requests' was refused");

                IThrowableProxy throwableProxy = event.getThrowableProxy();

                assertThat(throwableProxy.getMessage()).isEqualTo(cause.getMessage());
            });

        assertRecordedMessage(message);
    }

    private AppTablePageDTO list() {
        return appTableExecutionFacade.list("requests", new AppTableQueryDTO(null, null, 10, 0));
    }

    private static AppTableSummaryQueryDTO newQuery(String columnName, String timeZone) {
        return new AppTableSummaryQueryDTO(
            null, List.of(new GroupColumn(columnName, null)), List.of(new Measure("rows", Function.COUNT, null)),
            List.of(), 100, timeZone);
    }

    private List<Thread> occupyPlaces(long firstAppInstanceId, int placeCount, CountDownLatch finishLatch)
        throws InterruptedException {

        CountDownLatch runningLatch = new CountDownLatch(placeCount);
        List<Thread> threads = new ArrayList<>();

        for (int index = 0; index < placeCount; index++) {
            long appInstanceId = firstAppInstanceId + index / 4;

            Thread thread = new Thread(
                () -> appTableSummaryPlaces.runWithPlace(
                    "public", appInstanceId,
                    () -> {
                        runningLatch.countDown();

                        try {
                            finishLatch.await();
                        } catch (InterruptedException interruptedException) {
                            throw new IllegalStateException(interruptedException);
                        }

                        return "ran";
                    }));

            thread.start();

            threads.add(thread);
        }

        runningLatch.await();

        return threads;
    }

    private void whenDataTableHas(ColumnSpec... columnSpecs) {
        when(dataTableService.fetchDataTableInfo(eq(DATA_TABLE_ID), anyLong()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, "requests", WORKSPACE_ID, null, List.of(columnSpecs), Instant.EPOCH)));
    }

    private void whenListed(RuntimeException runtimeException) {
        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyLong()))
            .thenThrow(runtimeException);
    }

    private void whenSummarized(DataTableRowGroups dataTableRowGroups) {
        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenReturn(dataTableRowGroups);
    }
}
