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

package com.bytechef.platform.workflow.execution.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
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
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class TriggerDeliveryJobTest {

    private static final Duration DELIVERY_ID_RETENTION = Duration.ofDays(3);

    @Mock
    private JobFacade jobFacade;

    @Mock
    private JobService jobService;

    @Mock
    private TenantService tenantService;

    @Mock
    private TriggerDeliveryService triggerDeliveryService;

    @Mock
    private TriggerExecutionService triggerExecutionService;

    private TriggerDeliveryJob triggerDeliveryJob;

    @BeforeEach
    void beforeEach() {
        triggerDeliveryJob = createTriggerDeliveryJob(DELIVERY_ID_RETENTION);
    }

    @Test
    void testStartCreatedJobsUpdatesDateBeforeItStartsTheRunsOfEachDelivery() {
        ArgumentCaptor<Instant> startRequestedBeforeCaptor = ArgumentCaptor.forClass(Instant.class);
        List<TriggerDelivery> triggerDeliveries = List.of(triggerDelivery(1, 101), triggerDelivery(2, 102));

        when(triggerDeliveryService.getTriggerDeliveriesToStart(startRequestedBeforeCaptor.capture(), eq(100)))
            .thenReturn(triggerDeliveries);
        mockRuns(101, 11);
        mockRuns(102, 12);
        mockJob(11, Job.Status.CREATED);
        mockJob(12, Job.Status.CREATED);

        Instant before = Instant.now();

        triggerDeliveryJob.startCreatedJobs();

        Instant after = Instant.now();

        assertThat(startRequestedBeforeCaptor.getValue())
            .isBetween(before.minus(Duration.ofMinutes(1)), after.minus(Duration.ofMinutes(1)));

        InOrder inOrder = inOrder(triggerDeliveryService, jobFacade);

        inOrder.verify(triggerDeliveryService)
            .updateStartRequestedDate(eq(1L), any(Instant.class));
        inOrder.verify(jobFacade)
            .startCreatedJob(11);
        inOrder.verify(triggerDeliveryService)
            .updateStartRequestedDate(eq(2L), any(Instant.class));
        inOrder.verify(jobFacade)
            .startCreatedJob(12);
    }

    @Test
    void testStartCreatedJobsStartsOnlyTheRunsStillCreated() {
        List<TriggerDelivery> triggerDeliveries = List.of(triggerDelivery(1, 101));

        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenReturn(triggerDeliveries);
        mockRuns(101, 11, 12, 13);
        mockJob(11, Job.Status.COMPLETED);
        mockJob(12, Job.Status.CREATED);
        when(jobService.fetchJob(13L)).thenReturn(Optional.empty());

        triggerDeliveryJob.startCreatedJobs();

        verify(jobFacade).startCreatedJob(12);
        verify(jobFacade, never()).startCreatedJob(11);
        verify(jobFacade, never()).startCreatedJob(13);
    }

    @Test
    void testStartCreatedJobsGoesOnAfterFailedRunAndFailedDelivery() {
        List<TriggerDelivery> triggerDeliveries = List.of(
            triggerDelivery(1, 101), triggerDelivery(2, 102), triggerDelivery(3, 103));

        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenReturn(triggerDeliveries);
        when(triggerExecutionService.getTriggerExecutions(List.of(101L)))
            .thenThrow(new IllegalStateException("query failed"));
        mockRuns(102, 12, 13);
        mockRuns(103, 14);
        mockJob(12, Job.Status.CREATED);
        mockJob(13, Job.Status.CREATED);
        mockJob(14, Job.Status.CREATED);
        doThrow(new IllegalStateException("start failed"))
            .doNothing()
            .when(jobFacade)
            .startCreatedJob(anyLong());

        triggerDeliveryJob.startCreatedJobs();

        verify(jobFacade).startCreatedJob(13);
        verify(jobFacade).startCreatedJob(14);
    }

    @Test
    void testStartCreatedJobsLogsOneWarningWithCounts() {
        TriggerDelivery triggerDelivery = triggerDelivery(1, 101);
        TriggerDelivery oldestTriggerDelivery = triggerDelivery(2, 102);

        lenient().when(triggerDelivery.getDeliveryId())
            .thenReturn("secret-delivery-id");
        when(triggerDelivery.getCreatedDate()).thenReturn(Instant.parse("2026-12-29T10:00:00Z"));
        when(oldestTriggerDelivery.getCreatedDate()).thenReturn(Instant.parse("2026-12-29T08:00:00Z"));
        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenReturn(List.of(triggerDelivery, oldestTriggerDelivery));
        mockRuns(101, 11, 12);
        mockRuns(102, 13);
        mockJob(11, Job.Status.CREATED);
        mockJob(12, Job.Status.CREATED);
        mockJob(13, Job.Status.CREATED);

        assertThat(startCreatedJobsAndGetMessages(Level.WARN))
            .singleElement()
            .asString()
            .contains("3 run(s)", "2 webhook delivery(ies)", "2026-12-29T08:00:00Z")
            .doesNotContain("limit", "secret-delivery-id");
    }

    @Test
    void testStartCreatedJobsLogsReachedLimit() {
        TriggerDelivery triggerDelivery = triggerDelivery(1, 101);

        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenReturn(Collections.nCopies(100, triggerDelivery));
        mockRuns(101, 11);
        mockJob(11, Job.Status.CREATED);

        assertThat(startCreatedJobsAndGetMessages(Level.WARN))
            .singleElement()
            .asString()
            .contains("100 webhook delivery(ies)", "limit");
    }

    @Test
    void testStartCreatedJobsLogsNoWarningWithoutStartedRuns() {
        List<TriggerDelivery> triggerDeliveries = List.of(triggerDelivery(1, 101));

        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenReturn(triggerDeliveries);
        mockRuns(101, 11);
        mockJob(11, Job.Status.STARTED);

        assertThat(startCreatedJobsAndGetMessages(Level.WARN)).isEmpty();
    }

    @Test
    void testStartCreatedJobsRunsEachTenantInItsContextAndGoesOnAfterFailedTenant() {
        List<String> startedTenantIds = new ArrayList<>();
        TriggerDelivery triggerDelivery = triggerDelivery(1, 101);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002"));
        when(triggerDeliveryService.getTriggerDeliveriesToStart(any(Instant.class), anyInt()))
            .thenAnswer(invocationOnMock -> {
                if ("000001".equals(TenantContext.getCurrentTenantId())) {
                    throw new IllegalStateException("query failed");
                }

                return List.of(triggerDelivery);
            });
        mockRuns(101, 11);
        mockJob(11, Job.Status.CREATED);
        doAnswer(invocationOnMock -> startedTenantIds.add(TenantContext.getCurrentTenantId()))
            .when(jobFacade)
            .startCreatedJob(11);

        triggerDeliveryJob.startCreatedJobs();

        assertThat(startedTenantIds).containsExactly("000002");
    }

    @Test
    void testPurgeExpiredDeliveriesDeletesDeliveriesOlderThanRetention() {
        ArgumentCaptor<Instant> createdBeforeCaptor = ArgumentCaptor.forClass(Instant.class);

        Instant before = Instant.now();

        triggerDeliveryJob.purgeExpiredDeliveries();

        Instant after = Instant.now();

        verify(triggerDeliveryService).deleteTriggerDeliveries(createdBeforeCaptor.capture());

        assertThat(createdBeforeCaptor.getValue())
            .isBetween(before.minus(DELIVERY_ID_RETENTION), after.minus(DELIVERY_ID_RETENTION));
    }

    @Test
    void testPurgeExpiredDeliveriesRunsEachTenantInItsContextAndGoesOnAfterFailedTenant() {
        List<String> purgedTenantIds = new ArrayList<>();

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002"));
        when(triggerDeliveryService.deleteTriggerDeliveries(any(Instant.class)))
            .thenAnswer(invocationOnMock -> {
                String tenantId = TenantContext.getCurrentTenantId();

                if ("000001".equals(tenantId)) {
                    throw new IllegalStateException("delete failed");
                }

                purgedTenantIds.add(tenantId);

                return 1;
            });

        triggerDeliveryJob.purgeExpiredDeliveries();

        assertThat(purgedTenantIds).containsExactly("000002");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "PT0S", "PT-1H"
    })
    void testJobRefusesMissingOrNotPositiveRetention(Duration deliveryIdRetention) {
        assertThatThrownBy(() -> createTriggerDeliveryJob(deliveryIdRetention))
            .hasMessageContaining("bytechef.webhook.delivery-id-retention");
    }

    @Test
    void testStartCreatedJobsRunsEveryTwoMinutesOnOneNodeAtATime() throws NoSuchMethodException {
        Method method = TriggerDeliveryJob.class.getMethod("startCreatedJobs");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled.fixedDelay()).isEqualTo(2);
        assertThat(scheduled.timeUnit()).isEqualTo(TimeUnit.MINUTES);

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("startCreatedTriggerDeliveryJobs");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT30S");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT10M");
    }

    @Test
    void testPurgeExpiredDeliveriesRunsHourlyOnOneNodeAtATime() throws NoSuchMethodException {
        Method method = TriggerDeliveryJob.class.getMethod("purgeExpiredDeliveries");

        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled.cron()).isEqualTo("0 45 * * * ?");

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("purgeExpiredTriggerDeliveries");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT5M");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT1H");
    }

    private TriggerDeliveryJob createTriggerDeliveryJob(Duration deliveryIdRetention) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        webhook.setDeliveryIdRetention(deliveryIdRetention);

        return new TriggerDeliveryJob(
            applicationProperties, jobFacade, jobService, tenantService, triggerDeliveryService,
            triggerExecutionService);
    }

    private void mockJob(long jobId, Job.Status status) {
        Job job = mock(Job.class);

        when(job.getStatus()).thenReturn(status);
        when(jobService.fetchJob(jobId)).thenReturn(Optional.of(job));
    }

    private void mockRuns(long triggerExecutionId, long... jobIds) {
        TriggerExecution triggerExecution = mock(TriggerExecution.class);

        when(triggerExecution.getJobIds()).thenReturn(
            LongStream.of(jobIds)
                .boxed()
                .toList());
        when(triggerExecutionService.getTriggerExecutions(List.of(triggerExecutionId)))
            .thenReturn(List.of(triggerExecution));
    }

    private List<String> startCreatedJobsAndGetMessages(Level level) {
        Logger logger = (Logger) LoggerFactory.getLogger(TriggerDeliveryJob.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();
        logger.addAppender(listAppender);

        try {
            triggerDeliveryJob.startCreatedJobs();
        } finally {
            logger.detachAppender(listAppender);
        }

        return listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == level)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }

    private static TriggerDelivery triggerDelivery(long id, long triggerExecutionId) {
        TriggerDelivery triggerDelivery = mock(TriggerDelivery.class);

        when(triggerDelivery.getId()).thenReturn(id);
        when(triggerDelivery.getTriggerExecutionId()).thenReturn(triggerExecutionId);

        return triggerDelivery;
    }
}
