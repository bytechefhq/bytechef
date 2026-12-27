/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppTableTestHelper.getLogEvents;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.exception.DataTableStorageLimitExceededException;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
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
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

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
    private static final long LINKED_DATA_TABLE_ID = 6L;
    private static final long OTHER_DATA_TABLE_ID = 7L;
    private static final String UNAVAILABLE_MESSAGE =
        "The data table bound under 'requests' no longer fits its binding";
    private static final InputStream UNREADABLE = new InputStream() {

        @Override
        public int read() {
            throw new AssertionError("The body was read");
        }
    };
    private static final long USER_ID = 4L;
    private static final String USER_REQUIRED_MESSAGE = "The data table 'requests' needs a signed-in person.";
    private static final long WORKSPACE_ID = 3L;

    private final App app = mock(App.class);
    private final AppFileUploadLimiter appFileUploadLimiter = mock(AppFileUploadLimiter.class);
    private final AppInstance appInstance = mock(AppInstance.class);
    private final AppInstanceUsageService appInstanceUsageService = mock(AppInstanceUsageService.class);
    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final AppReachResolver appReachResolver = mock(AppReachResolver.class);
    private AppTableExecutionFacade appTableExecutionFacade;
    private final AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(Duration.ofMillis(50));
    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
    private final DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);
    private final DataTableRowFacade dataTableRowFacade = mock(DataTableRowFacade.class);
    private final DataTableRowService dataTableRowService = mock(DataTableRowService.class);
    private final DataTableService dataTableService = mock(DataTableService.class);
    private final ExternalInvocationRecorder externalInvocationRecorder = mock(ExternalInvocationRecorder.class);
    private final PlatformTransactionManager platformTransactionManager = mock(PlatformTransactionManager.class);

    @BeforeEach
    void beforeEach() {
        when(appInstance.getAppId()).thenReturn(1L);
        when(appInstance.getId()).thenReturn(APP_INSTANCE_ID);
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.BYTECHEF);
        when(appInstance.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);

        when(app.getStatus()).thenReturn(AppStatus.ACTIVE);

        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppService appService = mock(AppService.class);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);
        when(appService.getApp(1L)).thenReturn(app);

        allow(AppDataTableOperation.READ);

        when(appFileUploadLimiter.runWithPlace(any(), any())).thenAnswer(
            invocation -> invocation.<Supplier<?>>getArgument(1)
                .get());

        appTableExecutionFacade = new AppTableExecutionFacadeImpl(
            new AppFileBodyReader(), appFileUploadLimiter, appInstanceService, appInstanceUsageService,
            applicationProperties, appReachResolver, appService,
            appTableSummaryPlaces, beanFactory.getBeanProvider(DataTableFileFacade.class),
            beanFactory.getBeanProvider(DataTableRowFacade.class),
            beanFactory.getBeanProvider(DataTableRowService.class),
            beanFactory.getBeanProvider(DataTableService.class), externalInvocationRecorder,
            platformTransactionManager);

        authenticateAs(new AppUser(USER_ID, "user"));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCallIsRefusedWithoutTheDataTableModule() {
        assertRefused(
            () -> appTableExecutionFacade.list("requests", null, new AppTableQueryDTO(null, null, 10, 0)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        verify(externalInvocationRecorder).record(any());
    }

    @Test
    void testSummaryIsRecordedAsSummarize() {
        addDataTableModule();
        whenSummarized(GROUPS);

        AppTableSummaryDTO summary = appTableExecutionFacade.summarize("requests", null, newQuery("status", null));

        assertThat(summary).isEqualTo(new AppTableSummaryDTO(GROUPS.groups(), true, "UTC"));
        assertRecorded(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testRefusedSummaryIsRecordedAsSummarize() {
        addDataTableModule();
        allow(AppDataTableOperation.CREATE);

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)),
            AppErrorType.APP_OPERATION_NOT_ALLOWED);
        assertRecorded(ExternalInvocationStatus.ERROR);
    }

    @Test
    void testSummaryOverTheTimeoutIsRefused() {
        addDataTableModule();

        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenThrow(new QueryTimeoutException("SELECT secret"));

        assertRefused(
            () -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)),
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

        appTableExecutionFacade.summarize("requests", null, newQuery("status", null));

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
            .isThrownBy(() -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)))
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
            () -> appTableExecutionFacade.summarize("requests", null, query),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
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

        AtomicReference<AppTableSummaryDTO> summaryReference = new AtomicReference<>();

        List<ILoggingEvent> loggingEvents = getLogEvents(
            AppTableExecutionFacadeImpl.class,
            () -> summaryReference.set(
                appTableExecutionFacade.summarize(
                    "requests", null,
                    new AppTableSummaryQueryDTO(null, groupColumns, measures, sorts, 7, "Europe/Zagreb"))));

        assertThat(summaryReference).hasValue(new AppTableSummaryDTO(GROUPS.groups(), true, "UTC"));
        assertThat(loggingEvents).singleElement()
            .satisfies(loggingEvent -> {
                assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
                assertThat(loggingEvent.getFormattedMessage()).isEqualTo(
                    "The database does not know the time zone 'Europe/Zagreb'. The totals are grouped in UTC.");
            });

        ArgumentCaptor<DataTableRowSummary> summaryCaptor = ArgumentCaptor.forClass(DataTableRowSummary.class);

        verify(dataTableRowService, times(2)).summarizeRows(
            anyLong(), any(), summaryCaptor.capture(), any(), anyLong());

        assertThat(summaryCaptor.getAllValues()).containsExactly(
            new DataTableRowSummary(groupColumns, measures, sorts, 7, ZoneId.of("Europe/Zagreb")),
            new DataTableRowSummary(groupColumns, measures, sorts, 7, ZoneId.of("UTC")));
        assertRecorded(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testUnknownNameOfATimeZoneIsLoggedCleanedAndCut() {
        addDataTableModule();
        whenSummarized(GROUPS);

        List<ILoggingEvent> loggingEvents = getLogEvents(
            AppTableExecutionFacadeImpl.class,
            () -> appTableExecutionFacade.summarize(
                "requests", null, newQuery("status", "a\n" + "b".repeat(200))));

        assertThat(loggingEvents).singleElement()
            .satisfies(loggingEvent -> {
                assertThat(loggingEvent.getLevel()).isEqualTo(Level.INFO);
                assertThat(loggingEvent.getFormattedMessage()).isEqualTo(
                    "The time zone 'a?" + "b".repeat(98) + "' is unknown. The totals are grouped in UTC.");
            });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "UTC", "Europe/Zagreb"
    })
    void testKnownOrMissingTimeZoneIsNotLogged(@Nullable String timeZone) {
        addDataTableModule();
        whenSummarized(GROUPS);

        assertThat(
            getLogEvents(
                AppTableExecutionFacadeImpl.class,
                () -> appTableExecutionFacade.summarize("requests", null, newQuery("status", timeZone)))).isEmpty();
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
            assertThatExceptionOfType(AppCallLimitExceededException.class)
                .isThrownBy(() -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)))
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
                () -> appTableExecutionFacade.summarize("requests", null, newQuery("salary", null)),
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
            .isThrownBy(() -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)))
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
            () -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)),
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
            () -> appTableExecutionFacade.update("requests", null, 8L, Map.of()),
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
            () -> appTableExecutionFacade.delete("requests", null, 8L), AppErrorType.APP_DATA_TABLE_ROW_IN_USE,
            "This row is still used by other data and cannot be deleted.", dataTableException);
    }

    @Test
    void testValueThatTheDatabaseRefusesKeepsItsText() {
        addDataTableModule();
        whenListed(new DataIntegrityViolationException("INSERT INTO secret"));

        List<ILoggingEvent> loggingEvents = getLogEvents(
            AppTableExecutionFacadeImpl.class,
            () -> assertRefused(
                this::list, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
                "The data table cannot hold a value that was sent"));

        assertRecordedMessage("The data table call failed");
        assertThat(loggingEvents).singleElement()
            .satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains(DataIntegrityViolationException.class.getName())
                    .doesNotContain("secret");
                assertThat(event.getThrowableProxy()).isNull();
            });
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
            () -> appTableExecutionFacade.summarize("requests", null, newQuery("status", null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The database does not know the time zone 'UTC'");
    }

    @Test
    void testSummaryThatIsWrittenWronglyKeepsItsText() {
        addDataTableModule();

        Measure measure = new Measure("rows", Function.COUNT, null);

        assertRefused(
            () -> appTableExecutionFacade.summarize(
                "requests", null,
                new AppTableSummaryQueryDTO(null, List.of(), List.of(measure, measure), List.of(), 100, null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "Measure 'rows' has the name of another measure or of a group column");
        assertRefused(
            () -> appTableExecutionFacade.summarize(
                "requests", null,
                new AppTableSummaryQueryDTO(null, List.of(), List.of(measure), List.of(), 501, null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
            "The limit of a summary must be from 1 to 500, got 501");
    }

    @ParameterizedTest
    @EnumSource(value = AppHostingTarget.class, names = "BYTECHEF", mode = EnumSource.Mode.EXCLUDE)
    void testCallOfAStandaloneAppThatDoesNotSayWhoseRowsReadsNothing(AppHostingTarget hostingTarget) {
        addDataTableModule();
        reach(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()));

        when(appInstance.getHostingTarget()).thenReturn(hostingTarget);

        for (ThrowingCallable call : getEveryCall(null)) {
            assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(call);
        }

        verifyNoInteractions(appReachResolver);
        assertDataTablesUntouched();
    }

    @ParameterizedTest
    @EnumSource(AppTableRows.class)
    void testCallOfAnAppRunByByteChefThatSaysWhoseRowsReadsNothing(AppTableRows rows) {
        addDataTableModule();
        reach(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()));

        for (ThrowingCallable call : getEveryCall(rows)) {
            assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(call);
        }

        verifyNoInteractions(appReachResolver);
        assertDataTablesUntouched();
    }

    @Test
    void testCallOfAnAppRunByByteChefWithoutAPersonReadsNothing() {
        addDataTableModule();
        reach(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()));
        authenticateAs(null);

        for (ThrowingCallable call : getEveryCall(null)) {
            assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(call);
        }

        assertDataTablesUntouched();
    }

    @Test
    void testTablesWithoutTheDataTableModuleAreListedAsUnavailable() {
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.SELF_HOSTED);
        reach(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(false, AppTableDTO::available);
        verifyNoInteractions(externalInvocationRecorder, appInstanceUsageService);
    }

    @Test
    void testTablesOfADisabledAppAreNotListed() {
        useStandaloneApp(null);
        when(appInstance.isEnabled()).thenReturn(false);

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> appTableExecutionFacade.getTables())
            .returns(AppErrorType.APP_DISABLED.getErrorKey(), ConfigurationException::getErrorKey);
        verifyNoInteractions(appReachResolver, dataTableService);
    }

    @Test
    void testTablesOfAnAppRunByByteChefAreNotListed() {
        assertThatExceptionOfType(IllegalArgumentException.class)
            .isThrownBy(() -> appTableExecutionFacade.getTables());

        authenticateAs(null);

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> appTableExecutionFacade.getTables());

        SecurityContextHolder.clearContext();

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> appTableExecutionFacade.getTables());
    }

    @Test
    void testTablesListEachDataTableOnce() {
        useStandaloneApp(null);
        reach(
            newStatusReach(AppDataTableOperation.READ), newStatusReach(AppDataTableOperation.CREATE),
            newReach(DATA_TABLE_ID, "requester", AppDataTableOperation.values()));

        List<AppTableDTO> tables = appTableExecutionFacade.getTables();

        assertThat(tables).extracting(AppTableDTO::rows)
            .containsExactly(AppTableRows.ALL, AppTableRows.OWN);
        assertThat(tables).extracting(AppTableDTO::available)
            .containsExactly(true, false);
        assertThat(tables.getFirst()).returns(
            List.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), AppTableDTO::operations);
        verify(dataTableService).getDataTableInfos(eq(Set.of(DATA_TABLE_ID)), anyLong());
        verifyNoMoreInteractions(dataTableService);
    }

    @ParameterizedTest
    @CsvSource({
        "FILE, STRING", "STRING, FILE"
    })
    void testAColumnThatIsAFileOnlyInTheNeedOrTheTableIsUnavailable(ColumnType needType, ColumnType tableType) {
        addDataTableModule();
        whenDataTableHas(new ColumnSpec("photo", tableType));

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("photo", needType), Set.of(AppDataTableOperation.values()), null, List.of("photo"),
            Map.of());

        reach(new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID));

        assertRefused(this::list, AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);
        assertRefused(
            () -> appTableExecutionFacade.insert("requests", null, Collections.singletonMap("photo", null)),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);
    }

    @ParameterizedTest
    @EnumSource(value = DataTableRowFilter.Operation.class, mode = Mode.EXCLUDE, names = {
        "EMPTY", "NOT_EMPTY"
    })
    void testAFileColumnIsComparedWithNoValue(DataTableRowFilter.Operation operation) {
        reachPhotos();

        Object value = operation.arity() == DataTableRowFilter.Operation.Arity.ONE ? "1" : List.of("1", "2");

        List<List<DataTableRowFilter>> conditions = List.of(
            List.of(new DataTableRowFilter("photo", operation, value)));

        String message = "'photo' holds files and can only be checked for EMPTY or NOT_EMPTY";

        assertRefused(
            () -> appTableExecutionFacade.list("requests", null, new AppTableQueryDTO(conditions, null, 10, 0)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, message);
        assertRefused(
            () -> appTableExecutionFacade.summarize(
                "requests", null,
                new AppTableSummaryQueryDTO(
                    conditions, List.of(), List.of(new Measure("rows", Function.COUNT, null)), List.of(), 100, null)),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, message);

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);
    }

    @ParameterizedTest
    @EnumSource(value = DataTableRowFilter.Operation.class, names = {
        "EMPTY", "NOT_EMPTY"
    })
    void testAFileColumnIsCheckedForAFile(DataTableRowFilter.Operation operation) {
        reachPhotos();

        List<List<DataTableRowFilter>> conditions = List.of(
            List.of(new DataTableRowFilter("photo", operation, null)));

        appTableExecutionFacade.list("requests", null, new AppTableQueryDTO(conditions, null, 10, 0));

        verify(dataTableRowService).countRows(
            eq(DATA_TABLE_ID), eq(DataTableRowConditions.anyOf(conditions)), anyLong());
    }

    @Test
    void testWritableColumnsComeFromTheNeedThatWrites() {
        useStandaloneApp(null);

        TableNeed readNeed = new TableNeed(
            "requests", Map.of("status", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());

        reach(
            new TableReach(1L, "requests", readNeed, DATA_TABLE_ID), newStatusReach(AppDataTableOperation.UPDATE));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(List.of("status"), AppTableDTO::writableColumns);
    }

    @Test
    void testATableIsAvailableWhenAnotherNeedOnItAnswersTheOperation() {
        useStandaloneAppWithLinkedTable();

        TableReach movedTableReach = newLinkReach(
            Map.of("customer", ColumnType.LINK), OTHER_DATA_TABLE_ID, AppDataTableOperation.READ);

        reach(
            movedTableReach,
            newLinkReach(
                Map.of("customer", ColumnType.LINK, "status", ColumnType.STRING), LINKED_DATA_TABLE_ID,
                AppDataTableOperation.READ));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(true, AppTableDTO::available)
            .returns(Map.of("customer", ColumnType.LINK, "status", ColumnType.STRING), AppTableDTO::columns);

        reach(
            movedTableReach,
            newLinkReach(
                Map.of("customer", ColumnType.LINK, "status", ColumnType.STRING), LINKED_DATA_TABLE_ID,
                AppDataTableOperation.CREATE));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(false, AppTableDTO::available)
            .returns(Map.of("customer", ColumnType.LINK), AppTableDTO::columns);
    }

    @Test
    void testColumnsAndLinksComeFromTheNeedThatReads() {
        useStandaloneAppWithLinkedTable();
        reach(
            newStatusReach(AppDataTableOperation.CREATE),
            newLinkReach(
                Map.of("customer", ColumnType.LINK), LINKED_DATA_TABLE_ID, AppDataTableOperation.READ));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(Map.of("customer", ColumnType.LINK), AppTableDTO::columns)
            .returns(
                Map.of("customer", new AppTableDTO.Link(Map.of("name", ColumnType.STRING), "name")),
                AppTableDTO::links);
    }

    @Test
    void testColumnsAndLinksComeFromTheFirstNeedWhenNoNeedReads() {
        useStandaloneAppWithLinkedTable();
        reach(
            newStatusReach(AppDataTableOperation.CREATE),
            newLinkReach(
                Map.of("customer", ColumnType.LINK), LINKED_DATA_TABLE_ID, AppDataTableOperation.UPDATE));

        assertThat(appTableExecutionFacade.getTables()).singleElement()
            .returns(Map.of("status", ColumnType.STRING), AppTableDTO::columns)
            .returns(Map.of(), AppTableDTO::links);
    }

    @ParameterizedTest
    @EnumSource(AppTableRows.class)
    void testCallThatNeedsAPersonTouchesNothingWithoutOne(AppTableRows rows) {
        useStandaloneApp(null);

        TableReach tableReach = newReach(
            DATA_TABLE_ID, rows == AppTableRows.OWN ? "requester" : null, AppDataTableOperation.values());

        reach(rows == AppTableRows.OWN ? tableReach : withCallerId(tableReach));

        assertEveryCallTouchesNothing(rows, AppErrorType.APP_USER_REQUIRED, USER_REQUIRED_MESSAGE);
    }

    @Test
    void testAnyNeedOnTheTableThatDependsOnThePersonNeedsOne() {
        useStandaloneApp(null);
        reach(
            newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()),
            withCallerId(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values())));

        assertEveryCallTouchesNothing(AppTableRows.ALL, AppErrorType.APP_USER_REQUIRED, USER_REQUIRED_MESSAGE);
    }

    @Test
    void testOnlyTheNeedsThatAllowACallAskForAPerson() {
        useStandaloneApp(null);
        reach(
            newStatusReach(AppDataTableOperation.READ),
            withCallerId(newStatusReach(AppDataTableOperation.CREATE)));

        assertThat(list(AppTableRows.ALL)).isEqualTo(new AppTablePageDTO(List.of(), 0));
        assertRefused(
            () -> appTableExecutionFacade.insert("requests", AppTableRows.ALL, Map.of("status", "Waiting")),
            AppErrorType.APP_USER_REQUIRED, USER_REQUIRED_MESSAGE);
        assertRefused(
            () -> appTableExecutionFacade.delete("requests", AppTableRows.ALL, 8L),
            AppErrorType.APP_OPERATION_NOT_ALLOWED,
            "The app may not use the operation DELETE on the data table 'requests'");
    }

    @Test
    void testCallForTheOtherKindOfRowsTouchesNothing() {
        for (AppUser appUser : Arrays.asList(null, new AppUser(USER_ID, "user"))) {
            useStandaloneApp(appUser);
            reach(newReach(DATA_TABLE_ID, "requester", AppDataTableOperation.values()));

            assertEveryCallTouchesNothing(
                AppTableRows.ALL, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
                "Each person sees only their own rows of 'requests'. Ask for rows=OWN.");

            reach(newReach(DATA_TABLE_ID, null, AppDataTableOperation.values()));

            assertEveryCallTouchesNothing(
                AppTableRows.OWN, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID,
                "The live version of the app has no owner column for 'requests', so there are no own rows.");
        }
    }

    @Test
    void testRefusedStandaloneCallsTouchNothing() {
        useStandaloneApp(new AppUser(USER_ID, "user"));
        reach();

        assertEveryCallTouchesNothing(
            AppTableRows.ALL, AppErrorType.APP_DATA_TABLE_NOT_FOUND,
            "No data table is bound to the app under 'requests'");

        reach(
            newReach(DATA_TABLE_ID, null, AppDataTableOperation.READ),
            newReach(OTHER_DATA_TABLE_ID, null, AppDataTableOperation.values()));

        assertRefused(
            () -> appTableExecutionFacade.delete("requests", AppTableRows.ALL, 8L),
            AppErrorType.APP_OPERATION_NOT_ALLOWED,
            "The app may not use the operation DELETE on the data table 'requests'");
        assertRefused(
            () -> appTableExecutionFacade.options("requests", AppTableRows.ALL, "customer", null, 10, 0),
            AppErrorType.APP_OPERATION_NOT_ALLOWED,
            "The app may not choose rows for 'customer' of the data table 'requests'");

        when(app.getStatus()).thenReturn(AppStatus.SUSPENDED);

        assertEveryCallTouchesNothing(AppTableRows.ALL, AppErrorType.APP_DISABLED, "App is disabled");
    }

    @Test
    void testNoCallWithoutAPersonFiltersByAnOwnerColumn() {
        useStandaloneApp(null);

        AtomicReference<String> ownerColumnReference = reachWithChangingOwnerColumn();

        DataTableInfo dataTableInfo = newDataTableInfo();

        when(dataTableService.fetchDataTableInfo(eq(DATA_TABLE_ID), anyLong())).thenAnswer(invocation -> {
            ownerColumnReference.set("requester");

            return Optional.of(dataTableInfo);
        });

        for (ThrowingCallable call : List.<ThrowingCallable>of(
            () -> list(AppTableRows.ALL),
            () -> appTableExecutionFacade.summarize("requests", AppTableRows.ALL, newQuery("status", null)),
            () -> appTableExecutionFacade.update("requests", AppTableRows.ALL, 8L, Map.of()),
            () -> appTableExecutionFacade.delete("requests", AppTableRows.ALL, 8L))) {

            ownerColumnReference.set(null);

            assertRefused(call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);
        }

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);
    }

    @ParameterizedTest
    @EnumSource(AppTableRows.class)
    void testNoCallWithoutAPersonStoresAValueThatNamesOne(AppTableRows rows) {
        useStandaloneApp(null);

        AtomicReference<String> ownerColumnReference = reachWithChangingOwnerColumn();

        DataTableInfo dataTableInfo = newDataTableInfo();

        when(dataTableService.fetchDataTableInfo(eq(DATA_TABLE_ID), anyLong())).thenAnswer(invocation -> {
            ownerColumnReference.set(rows == AppTableRows.OWN ? "requester" : "CALLER_ID");

            return Optional.of(dataTableInfo);
        });

        assertRefused(
            () -> appTableExecutionFacade.insert("requests", AppTableRows.ALL, Map.of()),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);

        verifyNoInteractions(dataTableRowFacade, dataTableRowService, platformTransactionManager);
    }

    @Test
    void testNoRowOfAnOwnerIsInsertedWithoutAPerson() {
        useStandaloneApp(null);

        AtomicReference<String> ownerColumnReference = reachWithChangingOwnerColumn();

        when(platformTransactionManager.getTransaction(any())).thenAnswer(invocation -> {
            ownerColumnReference.set("requester");

            return new SimpleTransactionStatus();
        });

        assertRefused(
            () -> appTableExecutionFacade.insert("requests", AppTableRows.ALL, Map.of()),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);

        verifyNoInteractions(dataTableRowFacade, dataTableRowService);
    }

    @Test
    void testTheCheckAfterAReadStillAsksWhoseRows() {
        useStandaloneApp(null);

        AtomicReference<String> ownerColumnReference = reachWithChangingOwnerColumn();

        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyLong()))
            .thenAnswer(invocation -> {
                ownerColumnReference.set("requester");

                throw new IllegalArgumentException("Unknown column: status");
            });

        assertRefused(
            () -> list(AppTableRows.ALL), AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);
    }

    @Test
    void testCallOfAPersonRecordsTheUseOfAStandaloneApp() {
        useStandaloneApp(new AppUser(USER_ID, "user"));
        allow(AppDataTableOperation.READ);

        list(AppTableRows.ALL);

        verify(appInstanceUsageService).touchLastUsedDate(USER_ID, APP_INSTANCE_ID);
        verifyNoMoreInteractions(appInstanceUsageService);
    }

    @Test
    void testCallWorksWhenItsUseCannotBeRecorded() {
        useStandaloneApp(new AppUser(USER_ID, "user"));
        allow(AppDataTableOperation.READ);

        doThrow(new QueryTimeoutException("slow")).when(appInstanceUsageService)
            .touchLastUsedDate(USER_ID, APP_INSTANCE_ID);

        assertThat(list(AppTableRows.ALL)).isEqualTo(new AppTablePageDTO(List.of(), 0));
    }

    @Test
    void testOnlyACallOfAStandaloneAppWithAPersonRecordsTheUse() {
        addDataTableModule();

        list();

        useStandaloneApp(null);
        allow(AppDataTableOperation.READ);

        list(AppTableRows.ALL);

        useStandaloneApp(new AppUser(USER_ID, "user"));

        assertRefused(() -> list(AppTableRows.OWN), AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);

        verifyNoInteractions(appInstanceUsageService);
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

    @Test
    void testUploadIsCheckedStepByStepBeforeTheBodyIsRead() {
        addDataTableModule();
        reach(newPhotoReach(1, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.READ));

        AppCallLimitExceededException countException = new AppCallLimitExceededException("count", 7);
        AppCallLimitExceededException placeException = new AppCallLimitExceededException("place", 2);

        doThrow(countException).when(appFileUploadLimiter)
            .count(any());
        doThrow(placeException).when(appFileUploadLimiter)
            .runWithPlace(any(), any());
        doThrow(new DataTableException("The space for files is used up", DataTableErrorType.FILE_SPACE_EXCEEDED))
            .when(dataTableFileFacade)
            .checkUpload(any());
        when(dataTableFileFacade.getMaxFileSizeBytes()).thenReturn(5L);

        ThrowingCallable call = () -> appTableExecutionFacade.uploadFile(
            "requests", null, "photo", "photo.png", OptionalLong.of(6), UNREADABLE);

        authenticateAs(null);

        assertRefused(call, AppErrorType.APP_USER_REQUIRED, USER_REQUIRED_MESSAGE);

        authenticateAs(new AppUser(USER_ID, "user"));

        assertThatExceptionOfType(AppCallLimitExceededException.class).isThrownBy(call)
            .isSameAs(countException);

        doNothing().when(appFileUploadLimiter)
            .count(any());

        assertRefused(
            call, AppErrorType.APP_OPERATION_NOT_ALLOWED, "The app may not upload files for 'photo'");

        reach(newPhotoReach(1, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.CREATE));

        assertRefused(call, AppErrorType.APP_DATA_TABLE_UNAVAILABLE, UNAVAILABLE_MESSAGE);

        whenDataTableHas(new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("title", ColumnType.STRING));

        assertThatExceptionOfType(AppCallLimitExceededException.class).isThrownBy(call)
            .isSameAs(placeException);

        verifyNoInteractions(dataTableFileFacade);

        doAnswer(invocation -> invocation.<Supplier<?>>getArgument(1)
            .get()).when(appFileUploadLimiter)
                .runWithPlace(any(), any());

        assertRefused(call, AppErrorType.APP_FILE_SPACE_EXCEEDED, "The space for files is used up");

        doNothing().when(dataTableFileFacade)
            .checkUpload(any());

        assertRefused(call, AppErrorType.APP_FILE_TOO_LARGE, "The file is larger than 5 bytes");

        verify(dataTableFileFacade, never()).uploadFile(any(), any());
        verify(externalInvocationRecorder, times(5)).record(any());
        verifyNoInteractions(platformTransactionManager);
    }

    @Test
    void testUploadIsStoredForThePersonOfThePrincipal() {
        reachPhotoUpload();

        when(dataTableFileFacade.uploadFile(any(), any())).thenReturn(
            new DataTableStoredUpload("upload-1", "photo.png", "image/png", 3, true));

        byte[] content = {
            1, 2, 3
        };

        AppFileUploadDTO appFileUpload = appTableExecutionFacade.uploadFile(
            "requests", null, "photo", "../photo.png", OptionalLong.empty(), new ByteArrayInputStream(content));

        assertThat(appFileUpload).isEqualTo(new AppFileUploadDTO("upload-1", "photo.png", 3, "image/png", true));

        DataTableFileUploadRequest expectedRequest = new DataTableFileUploadRequest(
            DATA_TABLE_ID, 0, "photo", "../photo.png", USER_ID, APP_INSTANCE_ID);

        verify(dataTableFileFacade).checkUpload(expectedRequest);
        verify(dataTableFileFacade).uploadFile(expectedRequest, content);
        verifyNoInteractions(platformTransactionManager);

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.operationName()).isEqualTo("UPLOAD");
        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
        assertThat(event.userId()).isEqualTo(USER_ID);
        assertThat(String.valueOf(event)).doesNotContain("upload-1");
    }

    @Test
    void testUploadUsesTheNeedThatCreatesBeforeTheOneThatUpdates() {
        reachPhotoUpload();

        TableReach createTableReach = newPhotoReach(
            1, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.CREATE);
        TableReach updateTableReach = newPhotoReach(
            2, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.UPDATE);
        TableReach readTableReach = newPhotoReach(
            3, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.READ, AppDataTableOperation.DELETE);

        for (List<TableReach> tableReaches : List.of(
            List.of(updateTableReach, withOutdatedColumn(createTableReach)),
            List.of(withOutdatedColumn(createTableReach), updateTableReach))) {

            reach(tableReaches.toArray(TableReach[]::new));

            assertRefused(this::uploadPhoto, AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
        }

        for (List<TableReach> tableReaches : List.of(
            List.of(createTableReach), List.of(updateTableReach),
            List.of(readTableReach, updateTableReach),
            List.of(withOutdatedColumn(updateTableReach), createTableReach),
            List.of(
                newPhotoReach(4, DATA_TABLE_ID, List.of("title"), AppDataTableOperation.CREATE), updateTableReach))) {

            reach(tableReaches.toArray(TableReach[]::new));

            assertThat(uploadPhoto()).isNotNull();
        }

        for (List<TableReach> tableReaches : List.of(
            List.of(readTableReach),
            List.of(newPhotoReach(4, DATA_TABLE_ID, List.of("title"), AppDataTableOperation.values())),
            List.of(readTableReach, newPhotoReach(5, OTHER_DATA_TABLE_ID, List.of("photo"),
                AppDataTableOperation.CREATE)))) {

            reach(tableReaches.toArray(TableReach[]::new));

            assertRefused(
                this::uploadPhoto, AppErrorType.APP_OPERATION_NOT_ALLOWED,
                "The app may not upload files for 'photo'");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
        "title|'title' does not hold files", "secret|'secret' is not a column of the data table",
        "missing|'missing' is not a column of the data table",
        "PHOTO|The column 'PHOTO' doesn't exist, use 'photo'"
    })
    void testUploadIsRefusedForAColumnWithoutFiles(String columnName, String message) {
        reachPhotoUpload();

        assertRefused(
            () -> appTableExecutionFacade.uploadFile("requests", null, columnName, "photo.png", OptionalLong.of(3),
                UNREADABLE),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, message);

        verifyNoInteractions(dataTableFileFacade);
    }

    @Test
    void testUploadIsRefusedWithoutAColumn() {
        reachPhotoUpload();

        assertRefused(
            () -> appTableExecutionFacade.uploadFile("requests", null, null, "photo.png", OptionalLong.of(3),
                UNREADABLE),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "The column is missing");

        verifyNoInteractions(dataTableFileFacade);
    }

    @Test
    void testUploadIsRefusedWithoutAName() {
        reachPhotoUpload();

        assertRefused(
            () -> appTableExecutionFacade.uploadFile("requests", null, "photo", null, OptionalLong.of(3), UNREADABLE),
            AppErrorType.APP_FILE_NAME_INVALID, "The name of the file is missing or not valid");

        assertRecordedMessage("The name of the file is missing or not valid");
        verifyNoInteractions(dataTableFileFacade);
    }

    @Test
    void testUploadIsRefusedWhenTheColumnStopsHoldingFilesMeanwhile() {
        reachPhotoUpload();

        doThrow(new DataTableException("Column 'photo' is not a file column", DataTableErrorType.COLUMN_NOT_FOUND))
            .when(dataTableFileFacade)
            .checkUpload(any());

        assertRefused(
            this::uploadPhoto, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'photo' does not hold files");
    }

    @ParameterizedTest
    @MethodSource("fileErrors")
    void testFileErrorsKeepTheirTextAndTellNoCause(
        DataTableErrorType dataTableErrorType, AppErrorType appErrorType, String message) {

        reachPhotoUpload();

        when(dataTableFileFacade.uploadFile(any(), any())).thenThrow(
            new DataTableException(message, dataTableErrorType));

        List<ILoggingEvent> loggingEvents = getLogEvents(
            AppTableExecutionFacadeImpl.class,
            () -> assertThatExceptionOfType(ConfigurationException.class)
                .isThrownBy(this::uploadPhoto)
                .withMessage(message)
                .withNoCause()
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(appErrorType.getErrorKey()));

        assertRecordedMessage(message);
        assertThat(loggingEvents).singleElement()
            .satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains(AppErrorType.nameOf(appErrorType.getErrorKey()));
                assertThat(event.getThrowableProxy()).isNull();
            });
    }

    @Test
    void testConstraintErrorOfAnUploadIsAFaultOfTheServer() {
        reachPhotoUpload();

        when(dataTableFileFacade.uploadFile(any(), any())).thenThrow(
            new DataIntegrityViolationException("Key (upload_id)=(secret-upload) already exists"));

        List<ILoggingEvent> loggingEvents = getLogEvents(
            AppTableExecutionFacadeImpl.class,
            () -> assertThatExceptionOfType(ConfigurationException.class)
                .isThrownBy(this::uploadPhoto)
                .withMessage("The file could not be stored")
                .withNoCause()
                .extracting(ConfigurationException::getErrorKey)
                .isEqualTo(AppErrorType.APP_FILE_NOT_STORED.getErrorKey()));

        assertRecordedMessage("The file could not be stored");
        assertThat(loggingEvents).singleElement()
            .satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.ERROR);
                assertThat(event.getFormattedMessage()).contains(DataIntegrityViolationException.class.getName())
                    .doesNotContain("secret-upload");
                assertThat(event.getThrowableProxy()).isNull();
            });
    }

    @Test
    void testAnotherDataTableErrorOfAnUploadKeepsTheGenericText() {
        reachPhotoUpload();

        when(dataTableFileFacade.uploadFile(any(), any())).thenThrow(
            new DataTableException("Data table 5 not found", DataTableErrorType.DATA_TABLE_NOT_FOUND));

        assertRefused(this::uploadPhoto, AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, CALL_REFUSED_MESSAGE);
        assertRecordedMessage(CALL_REFUSED_MESSAGE);
    }

    @Test
    void testUploadIsUnavailableWithoutTheDataTableModule() {
        reach(newPhotoReach(1, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.CREATE));

        assertRefused(this::uploadPhoto, AppErrorType.APP_DATA_TABLE_UNAVAILABLE);
    }

    @Test
    void testUploadOfAStandaloneAppRecordsTheUse() {
        reachPhotoUpload();

        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.SELF_HOSTED);

        appTableExecutionFacade.uploadFile(
            "requests", AppTableRows.ALL, "photo", "photo.png", OptionalLong.of(1),
            new ByteArrayInputStream(new byte[1]));

        verify(appInstanceUsageService).touchLastUsedDate(USER_ID, APP_INSTANCE_ID);
    }

    @ParameterizedTest
    @MethodSource("sentFileValues")
    void testOnlyAnUploadIdAloneBecomesAnUpload(Object sentValue, Object expectedValue) {
        reachPhotoUpload();

        when(dataTableRowFacade.insertRow(anyLong(), anyMap(), anyLong())).thenThrow(
            new QueryTimeoutException("refused"));

        assertThatExceptionOfType(QueryTimeoutException.class).isThrownBy(
            () -> appTableExecutionFacade.insert("requests", null, Map.of("photo", sentValue)));

        verify(dataTableRowFacade).insertRow(DATA_TABLE_ID, Map.of("photo", expectedValue), 0);
    }

    @Test
    void testAnUploadIdForAnotherColumnStaysAMap() {
        reachPhotoUpload();

        when(dataTableRowFacade.insertRow(anyLong(), anyMap(), anyLong())).thenThrow(
            new QueryTimeoutException("refused"));

        Map<String, Object> values = Map.of("title", Map.of("uploadId", "upload-1"));

        assertThatExceptionOfType(QueryTimeoutException.class).isThrownBy(
            () -> appTableExecutionFacade.insert("requests", null, values));

        verify(dataTableRowFacade).insertRow(DATA_TABLE_ID, values, 0);
    }

    @Test
    void testAVisitorHasNoUpload() {
        reachPhotoUpload();
        authenticateAs(null);

        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.SELF_HOSTED);

        assertRefused(
            () -> appTableExecutionFacade.insert(
                "requests", AppTableRows.ALL, Map.of("photo", Map.of("uploadId", "upload-1"))),
            AppErrorType.APP_FILE_UPLOAD_NOT_FOUND, "The file is no longer there. Please choose it again.");

        verifyNoInteractions(dataTableRowFacade);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
        "|The column is missing", "title|'title' does not hold files",
        "secret|'secret' is not a column of the data table", "id|'id' is not a column of the data table",
        "missing|'missing' is not a column of the data table",
        "PHOTO|The column 'PHOTO' doesn't exist, use 'photo'"
    })
    void testFileIsRefusedForAColumnWithoutFiles(@Nullable String columnName, String message) {
        reachPhotoUpload();

        assertRefused(
            () -> appTableExecutionFacade.getFile("requests", null, 8, columnName, null),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, message);

        verifyNoInteractions(dataTableFileFacade, dataTableRowService);
    }

    @Test
    void testFileComesFromTheNeedThatAnswersList() {
        reachPhotoUpload();

        TableReach photoTableReach = newPhotoReach(1, DATA_TABLE_ID, List.of(), AppDataTableOperation.READ);
        TableReach titleTableReach = new TableReach(
            2L, "requests",
            new TableNeed(
                "requests", Map.of("title", ColumnType.STRING), Set.of(AppDataTableOperation.READ), "secret",
                List.of(), Map.of()),
            DATA_TABLE_ID);

        reach(titleTableReach, photoTableReach);

        assertRefused(
            () -> appTableExecutionFacade.getFile("requests", null, 8, "photo", null),
            AppErrorType.APP_DATA_TABLE_REQUEST_INVALID, "'photo' is not a column of the data table");

        reach(newPhotoReach(3, DATA_TABLE_ID, List.of("photo"), AppDataTableOperation.CREATE), photoTableReach);

        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(9, "photo.png", "image/png", 3, true);
        DataTableFileContent dataTableFileContent = new DataTableFileContent(dataTableFileInfo, new byte[3]);

        whenPhotoIsRead(dataTableFileInfo);
        when(dataTableFileFacade.fetchFileContent(DATA_TABLE_ID, 0, dataTableFileInfo)).thenReturn(
            Optional.of(dataTableFileContent));

        assertThat(appTableExecutionFacade.getFile("requests", null, 8, "photo", null)).isSameAs(
            dataTableFileContent);

        verifyNoInteractions(platformTransactionManager);
    }

    @Test
    void testFileIsReadWithTheConditionsOfTheNeedThatAnswersList() {
        reachPhotoUpload();

        TableReach photoTableReach = newPhotoReach(1, DATA_TABLE_ID, List.of(), AppDataTableOperation.READ);
        TableReach ownPhotoTableReach = new TableReach(
            2L, "requests",
            new TableNeed(
                "requests", Map.of("photo", ColumnType.FILE), Set.of(AppDataTableOperation.READ), "secret", List.of(),
                Map.of()),
            DATA_TABLE_ID);

        DataTableRowFilter rowFilter = new DataTableRowFilter("id", DataTableRowFilter.Operation.EQUALS, 8L);
        DataTableRowFilter ownerFilter = new DataTableRowFilter(
            "secret", DataTableRowFilter.Operation.EQUALS, USER_ID);

        assertThat(getFileConditions(ownPhotoTableReach, photoTableReach)).isEqualTo(
            DataTableRowConditions.of(List.of(rowFilter, ownerFilter)));
        assertThat(getFileConditions(photoTableReach, ownPhotoTableReach)).isEqualTo(
            DataTableRowConditions.of(List.of(rowFilter)));
    }

    @Test
    void testFileOfAStandaloneAppRecordsTheUse() {
        reachPhotoUpload();

        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.SELF_HOSTED);

        DataTableFileInfo dataTableFileInfo = new DataTableFileInfo(9, "photo.png", "image/png", 3, true);

        whenPhotoIsRead(dataTableFileInfo);
        when(dataTableFileFacade.fetchFileContent(DATA_TABLE_ID, 0, dataTableFileInfo)).thenReturn(
            Optional.of(new DataTableFileContent(dataTableFileInfo, new byte[3])));

        appTableExecutionFacade.getFile("requests", AppTableRows.ALL, 8, "photo", AppFilePurpose.SHOW);

        verify(appInstanceUsageService).touchLastUsedDate(USER_ID, APP_INSTANCE_ID);
    }

    @Test
    void testFileIsUnavailableBeforeItsRowIsReadWithoutTheFileModule() {
        beanFactory.addBean("dataTableRowService", dataTableRowService);
        beanFactory.addBean("dataTableService", dataTableService);

        whenDataTableHas(new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("title", ColumnType.STRING));
        reach(newPhotoReach(1, DATA_TABLE_ID, List.of(), AppDataTableOperation.READ));

        assertRefused(
            () -> appTableExecutionFacade.getFile("requests", null, 8, "photo", null),
            AppErrorType.APP_DATA_TABLE_UNAVAILABLE);

        verifyNoInteractions(dataTableRowService);
    }

    private void addDataTableModule() {
        beanFactory.addBean("dataTableFileFacade", dataTableFileFacade);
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
        return appTableExecutionFacade.list("requests", null, new AppTableQueryDTO(null, null, 10, 0));
    }

    private static AppTableSummaryQueryDTO newQuery(String columnName, @Nullable String timeZone) {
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

    private void assertDataTablesUntouched() {
        verifyNoInteractions(dataTableRowFacade, dataTableRowService, appInstanceUsageService);
        verify(dataTableService, never()).fetchDataTableInfo(anyLong(), anyLong());
        verify(dataTableService, never()).getLinksTo(anyLong(), anyLong());
    }

    private void assertEveryCallTouchesNothing(AppTableRows rows, AppErrorType appErrorType, String message) {
        for (ThrowingCallable call : getEveryCall(rows)) {
            assertRefused(call, appErrorType, message);
        }

        assertDataTablesUntouched();
    }

    private static void authenticateAs(@Nullable AppUser appUser) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new TestingAuthenticationToken(
                new AppPrincipal("public", 1L, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION, appUser), null));
    }

    private List<ThrowingCallable> getEveryCall(@Nullable AppTableRows rows) {
        return List.of(
            () -> list(rows), () -> appTableExecutionFacade.summarize("requests", rows, newQuery("status", null)),
            () -> appTableExecutionFacade.options("requests", rows, "customer", null, 10, 0),
            () -> appTableExecutionFacade.insert("requests", rows, Map.of("status", "Waiting")),
            () -> appTableExecutionFacade.update("requests", rows, 8L, Map.of("status", "Waiting")),
            () -> appTableExecutionFacade.delete("requests", rows, 8L));
    }

    private AppTablePageDTO list(@Nullable AppTableRows rows) {
        return appTableExecutionFacade.list("requests", rows, new AppTableQueryDTO(null, null, 10, 0));
    }

    private static DataTableInfo newDataTableInfo() {
        return new DataTableInfo(
            DATA_TABLE_ID, "requests", WORKSPACE_ID, null,
            List.of(new ColumnSpec("status", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING)),
            Instant.EPOCH);
    }

    private static TableReach newReach(
        long dataTableId, @Nullable String ownerColumn, AppDataTableOperation... operations) {

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("status", ColumnType.STRING, "customer", ColumnType.LINK), Set.of(operations),
            ownerColumn, List.of("status", "customer"), Map.of(),
            Map.of("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")));

        return new TableReach(1L, "requests", tableNeed, dataTableId, Map.of("customer", LINKED_DATA_TABLE_ID));
    }

    private static TableReach newLinkReach(
        Map<String, ColumnType> columns, long linkedDataTableId, AppDataTableOperation operation) {

        TableNeed tableNeed = new TableNeed(
            "requests", columns, Set.of(operation), null, List.of(), Map.of(),
            Map.of("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")));

        return new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID, Map.of("customer", linkedDataTableId));
    }

    private static TableReach newStatusReach(AppDataTableOperation operation) {
        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("status", ColumnType.STRING), Set.of(operation), null, List.of("status"), Map.of());

        return new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID);
    }

    private void useStandaloneAppWithLinkedTable() {
        useStandaloneApp(null);

        DataTableInfo dataTableInfo = new DataTableInfo(
            DATA_TABLE_ID, "requests", WORKSPACE_ID, null,
            List.of(
                new ColumnSpec("status", ColumnType.STRING),
                new ColumnSpec(
                    "customer", ColumnType.LINK, new LinkSpec(LINKED_DATA_TABLE_ID, LinkDeleteRule.BLOCK, null))),
            Instant.EPOCH);

        when(dataTableService.getDataTableInfos(eq(Set.of(DATA_TABLE_ID)), anyLong())).thenReturn(
            List.of(dataTableInfo));
    }

    private DataTableRowConditions getFileConditions(TableReach... tableReaches) {
        clearInvocations(dataTableRowService);
        reach(tableReaches);

        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyLong())).thenReturn(
            List.of());

        assertRefused(
            () -> appTableExecutionFacade.getFile("requests", null, 8, "photo", null),
            AppErrorType.APP_FILE_NOT_FOUND);

        ArgumentCaptor<DataTableRowConditions> conditionsCaptor = ArgumentCaptor.forClass(
            DataTableRowConditions.class);

        verify(dataTableRowService).findRows(
            eq(DATA_TABLE_ID), conditionsCaptor.capture(), any(), eq(1), eq(0), anyLong());

        return conditionsCaptor.getValue();
    }

    private void reach(TableReach... tableReaches) {
        when(appReachResolver.getReach(any())).thenReturn(
            new AppReach(List.of(), List.of(), List.of(tableReaches), List.of()));
    }

    private void reachPhotos() {
        addDataTableModule();
        whenDataTableHas(new ColumnSpec("photo", ColumnType.FILE));

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("photo", ColumnType.FILE), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());

        reach(new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID));
    }

    private void reachPhotoUpload() {
        addDataTableModule();
        whenDataTableHas(
            new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("secret", ColumnType.STRING));

        when(dataTableFileFacade.getMaxFileSizeBytes()).thenReturn(10L);
        when(dataTableFileFacade.uploadFile(any(), any())).thenReturn(
            new DataTableStoredUpload("upload-1", "photo.png", "image/png", 1, true));

        reach(newPhotoReach(1, DATA_TABLE_ID, List.of("photo", "title"), AppDataTableOperation.values()));
    }

    private static TableReach newPhotoReach(
        long id, long dataTableId, List<String> writableColumns, AppDataTableOperation... operations) {

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("photo", ColumnType.FILE, "title", ColumnType.STRING), Set.of(operations), null,
            writableColumns, Map.of());

        return new TableReach(id, "requests", tableNeed, dataTableId);
    }

    private static TableReach withOutdatedColumn(TableReach tableReach) {
        TableNeed need = tableReach.need();

        TableNeed outdatedNeed = new TableNeed(
            need.tableName(), Map.of("photo", ColumnType.FILE, "title", ColumnType.NUMBER), need.operations(), null,
            need.writableColumns(), Map.of());

        return new TableReach(tableReach.id(), tableReach.key(), outdatedNeed, tableReach.dataTableId());
    }

    private AppFileUploadDTO uploadPhoto() {
        return appTableExecutionFacade.uploadFile(
            "requests", null, "photo", "photo.png", OptionalLong.of(1), new ByteArrayInputStream(new byte[1]));
    }

    private ExternalInvocationEvent captureRecordedEvent() {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder).record(eventCaptor.capture());

        return eventCaptor.getValue();
    }

    private static Stream<Arguments> fileErrors() {
        return Stream.of(
            Arguments.of(
                DataTableErrorType.FILE_UPLOAD_NOT_FOUND, AppErrorType.APP_FILE_UPLOAD_NOT_FOUND,
                "The file is no longer there. Please choose it again."),
            Arguments.of(
                DataTableErrorType.FILE_TOO_LARGE, AppErrorType.APP_FILE_TOO_LARGE, "The file is larger than 10 MB"),
            Arguments.of(
                DataTableErrorType.FILE_TOO_LARGE, AppErrorType.APP_FILE_TOO_LARGE,
                "Files cannot be uploaded on this server"),
            Arguments.of(
                DataTableErrorType.FILE_SPACE_EXCEEDED, AppErrorType.APP_FILE_SPACE_EXCEEDED,
                "The space for files is used up"),
            Arguments.of(DataTableErrorType.FILE_EMPTY, AppErrorType.APP_FILE_EMPTY, "The file is empty"),
            Arguments.of(
                DataTableErrorType.FILE_NOT_STORED, AppErrorType.APP_FILE_NOT_STORED, "The file could not be stored"),
            Arguments.of(
                DataTableErrorType.FILE_NOT_READ, AppErrorType.APP_FILE_NOT_READ, "The file could not be read"),
            Arguments.of(
                DataTableErrorType.FILE_NAME_INVALID, AppErrorType.APP_FILE_NAME_INVALID,
                "The name of the file is longer than 255 characters"));
    }

    private static Stream<Arguments> sentFileValues() {
        Map<String, Object> longUploadId = Map.of("uploadId", "u".repeat(65));
        Map<String, Object> numberUploadId = Map.of("uploadId", 5);
        Map<String, Object> uploadIdWithName = Map.of("uploadId", "upload-1", "name", "photo.png");

        return Stream.of(
            Arguments.of(
                Map.of("uploadId", "u".repeat(64)),
                new DataTableFileUpload("u".repeat(64), USER_ID, APP_INSTANCE_ID)),
            Arguments.of(longUploadId, longUploadId), Arguments.of(numberUploadId, numberUploadId),
            Arguments.of(uploadIdWithName, uploadIdWithName), Arguments.of("upload-1", "upload-1"));
    }

    private AtomicReference<String> reachWithChangingOwnerColumn() {
        AtomicReference<String> ownerColumnReference = new AtomicReference<>();

        TableNeed tableNeed = mock(TableNeed.class);

        when(tableNeed.columns()).thenReturn(Map.of("status", ColumnType.STRING));
        when(tableNeed.links()).thenReturn(Map.of());
        when(tableNeed.operations()).thenReturn(Set.of(AppDataTableOperation.values()));
        when(tableNeed.writableColumns()).thenReturn(List.of("status"));
        when(tableNeed.ownerColumn()).thenAnswer(
            invocation -> "requester".equals(ownerColumnReference.get()) ? "requester" : null);
        when(tableNeed.serverSetValues()).thenAnswer(
            invocation -> "CALLER_ID".equals(ownerColumnReference.get())
                ? Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)) : Map.of());

        reach(new TableReach(1L, "requests", tableNeed, DATA_TABLE_ID));

        return ownerColumnReference;
    }

    private void useStandaloneApp(@Nullable AppUser appUser) {
        addDataTableModule();
        authenticateAs(appUser);

        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.SELF_HOSTED);
        when(dataTableService.fetchDataTableInfo(eq(DATA_TABLE_ID), anyLong())).thenReturn(
            Optional.of(newDataTableInfo()));
        when(dataTableService.getDataTableInfos(eq(Set.of(DATA_TABLE_ID)), anyLong())).thenReturn(
            List.of(newDataTableInfo()));
    }

    private static TableReach withCallerId(TableReach tableReach) {
        TableNeed need = tableReach.need();

        return new TableReach(
            2L, tableReach.key(),
            new TableNeed(
                need.tableName(), need.columns(), need.operations(), need.ownerColumn(), need.writableColumns(),
                Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)), need.links()),
            tableReach.dataTableId(), tableReach.linkedDataTableIds());
    }

    private void whenListed(RuntimeException runtimeException) {
        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyLong()))
            .thenThrow(runtimeException);
    }

    private void whenPhotoIsRead(DataTableFileInfo dataTableFileInfo) {
        Map<String, Object> photo = Map.of(
            "id", dataTableFileInfo.id(), "name", dataTableFileInfo.name(), "size", dataTableFileInfo.sizeBytes(),
            "type", dataTableFileInfo.mimeType(), "isPicture", dataTableFileInfo.picture());

        when(dataTableRowService.findRows(anyLong(), any(), any(), anyInt(), anyInt(), anyLong())).thenReturn(
            List.of(new DataTableRow(8, null, Map.of("photo", photo))));
    }

    private void whenSummarized(DataTableRowGroups dataTableRowGroups) {
        when(dataTableRowService.summarizeRows(anyLong(), any(), any(), any(), anyLong()))
            .thenReturn(dataTableRowGroups);
    }
}
