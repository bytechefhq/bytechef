/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppEventDispatchJobTest {

    private static final Duration IDEMPOTENCY_KEY_RETENTION = Duration.ofHours(6);

    @Mock
    private AppEventDispatchService appEventDispatchService;

    @Mock
    private AppEventRequestService appEventRequestService;

    @Mock
    private JobFacade jobFacade;

    @Mock
    private TenantService tenantService;

    private AppEventDispatchJob appEventDispatchJob;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getEmbedded()
            .getAppEvent()
            .setIdempotencyKeyRetention(IDEMPOTENCY_KEY_RETENTION);

        appEventDispatchJob = new AppEventDispatchJob(
            appEventDispatchService, appEventRequestService, applicationProperties, jobFacade, tenantService);
    }

    @Test
    void testStartCreatedJobsUpdatesDateBeforeItStartsEachJob() {
        List<AppEventDispatch> appEventDispatches = List.of(appEventDispatch(1, 11), appEventDispatch(2, 12));
        ArgumentCaptor<Instant> startRequestedBeforeCaptor = ArgumentCaptor.forClass(Instant.class);

        when(appEventDispatchService.getDispatchesToStart(startRequestedBeforeCaptor.capture(), eq(100)))
            .thenReturn(appEventDispatches);

        Instant before = Instant.now();

        appEventDispatchJob.startCreatedJobs();

        Instant after = Instant.now();

        assertThat(startRequestedBeforeCaptor.getValue())
            .isBetween(before.minus(Duration.ofMinutes(1)), after.minus(Duration.ofMinutes(1)));

        InOrder inOrder = inOrder(appEventDispatchService, jobFacade);

        inOrder.verify(appEventDispatchService)
            .updateStartRequestedDate(eq(1L), any(Instant.class));
        inOrder.verify(jobFacade)
            .startCreatedJob(11);
        inOrder.verify(appEventDispatchService)
            .updateStartRequestedDate(eq(2L), any(Instant.class));
        inOrder.verify(jobFacade)
            .startCreatedJob(12);
    }

    @Test
    void testStartCreatedJobsLogsOneWarningForAllJobs() {
        AppEventDispatch appEventDispatch = appEventDispatch(1, 11);
        AppEventDispatch oldestAppEventDispatch = appEventDispatch(2, 12);

        when(appEventDispatch.getCreatedDate()).thenReturn(Instant.parse("2026-12-29T10:00:00Z"));
        when(oldestAppEventDispatch.getCreatedDate()).thenReturn(Instant.parse("2026-12-29T08:00:00Z"));
        when(appEventDispatchService.getDispatchesToStart(any(Instant.class), anyInt()))
            .thenReturn(List.of(appEventDispatch, oldestAppEventDispatch));

        assertThat(startCreatedJobsAndGetWarnings())
            .singleElement()
            .asString()
            .contains("2 App Event run(s)", "2026-12-29T08:00:00Z")
            .doesNotContain("limit");
    }

    @Test
    void testStartCreatedJobsLogsReachedLimit() {
        AppEventDispatch appEventDispatch = appEventDispatch(1, 11);

        when(appEventDispatchService.getDispatchesToStart(any(Instant.class), anyInt()))
            .thenReturn(Collections.nCopies(100, appEventDispatch));

        assertThat(startCreatedJobsAndGetWarnings())
            .singleElement()
            .asString()
            .contains("100 App Event run(s)", "limit");
    }

    @Test
    void testStartCreatedJobsLogsNothingWithoutJobs() {
        assertThat(startCreatedJobsAndGetWarnings()).isEmpty();
    }

    @Test
    void testStartCreatedJobsGoesOnAfterFailedJob() {
        List<AppEventDispatch> appEventDispatches = List.of(appEventDispatch(1, 11), appEventDispatch(2, 12));

        when(appEventDispatchService.getDispatchesToStart(any(Instant.class), anyInt()))
            .thenReturn(appEventDispatches);
        doThrow(new IllegalStateException("start failed"))
            .doNothing()
            .when(jobFacade)
            .startCreatedJob(anyLong());

        appEventDispatchJob.startCreatedJobs();

        verify(jobFacade).startCreatedJob(12);
    }

    @Test
    void testStartCreatedJobsRunsEachTenantInItsContextAndGoesOnAfterFailedTenant() {
        List<String> startedTenantIds = new ArrayList<>();
        AppEventDispatch appEventDispatch = appEventDispatch(1, 11);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002"));
        when(appEventDispatchService.getDispatchesToStart(any(Instant.class), anyInt()))
            .thenAnswer(invocationOnMock -> {
                if ("000001".equals(TenantContext.getCurrentTenantId())) {
                    throw new IllegalStateException("query failed");
                }

                return List.of(appEventDispatch);
            });
        doAnswer(invocationOnMock -> startedTenantIds.add(TenantContext.getCurrentTenantId()))
            .when(jobFacade)
            .startCreatedJob(11);

        appEventDispatchJob.startCreatedJobs();

        assertThat(startedTenantIds).containsExactly("000002");
    }

    @Test
    void testPurgeExpiredRequestsDeletesRequestsNotUsedWithinRetention() {
        ArgumentCaptor<Instant> lastUsedBeforeCaptor = ArgumentCaptor.forClass(Instant.class);

        Instant before = Instant.now();

        appEventDispatchJob.purgeExpiredRequests();

        Instant after = Instant.now();

        verify(appEventRequestService).deleteAppEventRequestsLastUsedBefore(lastUsedBeforeCaptor.capture());

        assertThat(lastUsedBeforeCaptor.getValue())
            .isBetween(before.minus(IDEMPOTENCY_KEY_RETENTION), after.minus(IDEMPOTENCY_KEY_RETENTION));
    }

    @Test
    void testPurgeExpiredRequestsRunsEachTenantInItsContextAndGoesOnAfterFailedTenant() {
        List<String> purgedTenantIds = new ArrayList<>();

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002"));
        when(appEventRequestService.deleteAppEventRequestsLastUsedBefore(any(Instant.class)))
            .thenAnswer(invocationOnMock -> {
                String tenantId = TenantContext.getCurrentTenantId();

                if ("000001".equals(tenantId)) {
                    throw new IllegalStateException("delete failed");
                }

                purgedTenantIds.add(tenantId);

                return 1;
            });

        appEventDispatchJob.purgeExpiredRequests();

        assertThat(purgedTenantIds).containsExactly("000002");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "PT0S", "PT-1H"
    })
    void testJobRefusesMissingOrNotPositiveRetention(Duration idempotencyKeyRetention) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getEmbedded()
            .getAppEvent()
            .setIdempotencyKeyRetention(idempotencyKeyRetention);

        assertThatThrownBy(
            () -> new AppEventDispatchJob(
                appEventDispatchService, appEventRequestService, applicationProperties, jobFacade, tenantService))
                    .hasMessageContaining("bytechef.embedded.app-event.idempotency-key-retention");
    }

    @Test
    void testStartCreatedJobsRunsEveryTwoMinutesOnOneNodeAtATime() throws NoSuchMethodException {
        Method method = AppEventDispatchJob.class.getMethod("startCreatedJobs");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled.fixedDelay()).isEqualTo(2);
        assertThat(scheduled.timeUnit()).isEqualTo(TimeUnit.MINUTES);

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("startCreatedAppEventJobs");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT30S");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT10M");
    }

    @Test
    void testPurgeExpiredRequestsRunsHourlyOnOneNodeAtATime() throws NoSuchMethodException {
        Method method = AppEventDispatchJob.class.getMethod("purgeExpiredRequests");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled.cron()).isEqualTo("0 15 * * * ?");

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("purgeExpiredAppEventRequests");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT5M");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT1H");
    }

    private List<String> startCreatedJobsAndGetWarnings() {
        Logger logger = (Logger) LoggerFactory.getLogger(AppEventDispatchJob.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();
        logger.addAppender(listAppender);

        try {
            appEventDispatchJob.startCreatedJobs();
        } finally {
            logger.detachAppender(listAppender);
        }

        return listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }

    private static AppEventDispatch appEventDispatch(long id, long jobId) {
        AppEventDispatch appEventDispatch = mock(AppEventDispatch.class);

        when(appEventDispatch.getId()).thenReturn(id);
        when(appEventDispatch.getJobId()).thenReturn(jobId);

        return appEventDispatch;
    }
}
