/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.RecordedStart;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.RecordingMessageBroker;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestFixture;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppEventDispatchIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
        "spring.liquibase.contexts=configuration,execution,user"
    })
@Import(H2DataSourceConfiguration.class)
class AppEventDispatchFacadeH2IntTest {

    private static final int H2_LOCK_TIMEOUT = 50200;
    private static final Map<String, Object> PAYLOAD = Map.of("orderId", 17);

    @Autowired
    private AppEventDispatchFacade appEventDispatchFacade;

    @Autowired
    private AppEventRequestService appEventRequestService;

    @Autowired
    private AppEventDispatchIntTestFixture fixture;

    @Autowired
    private JobService jobService;

    @Autowired
    private RecordingMessageBroker recordingMessageBroker;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @Autowired
    private TriggerFileStorage triggerFileStorage;

    @AfterEach
    void afterEach() {
        fixture.clear();
    }

    @Test
    void testDispatchCreatesAndStartsJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        AppEventDispatchResultDTO appEventDispatchResultDTO = appEventDispatchFacade.dispatch(
            createRequest(List.of(workflowExecutionId)));

        assertThat(appEventDispatchResultDTO).isEqualTo(new AppEventDispatchResultDTO(false, List.of()));

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.CREATED);
        assertThat(job.getInputs()).isEqualTo(
            Map.of("region", "eu", "trigger_1", PAYLOAD, JobInputConstants.TRIGGER_NAME_INPUT, "trigger_1"));

        TriggerExecution triggerExecution = triggerExecutionService.fetchJobTriggerExecution(jobId)
            .orElseThrow();

        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
        assertThat(triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput())).isEqualTo(PAYLOAD);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));
    }

    @RepeatedTest(5)
    void testDispatchConcurrentlyNeverCreatesSecondJob() throws Exception {
        List<WorkflowExecutionId> workflowExecutionIds = List.of(
            fixture.createSubscriber(), fixture.createSubscriber(), fixture.createSubscriber());

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = createRequest(workflowExecutionIds);

        Logger logger = (Logger) LoggerFactory.getLogger(AppEventDispatchFacadeImpl.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();
        logger.addAppender(listAppender);

        List<AppEventDispatchResultDTO> appEventDispatchResultDTOs;

        try {
            appEventDispatchResultDTOs = fixture.dispatchConcurrently(
                Collections.nCopies(8, appEventDispatchRequestDTO));
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(appEventDispatchResultDTOs).contains(new AppEventDispatchResultDTO(false, List.of()));
        assertThat(listAppender.list)
            .extracting(loggingEvent -> ((ThrowableProxy) loggingEvent.getThrowableProxy()).getThrowable())
            .allSatisfy(throwable -> assertThat(throwable)
                .rootCause()
                .isInstanceOfSatisfying(
                    SQLException.class,
                    sqlException -> assertThat(sqlException.getErrorCode()).isEqualTo(H2_LOCK_TIMEOUT)));

        for (WorkflowExecutionId workflowExecutionId : workflowExecutionIds) {
            assertThat(fixture.getJobIds(workflowExecutionId)).hasSizeLessThanOrEqualTo(1);
        }

        assertThat(appEventDispatchFacade.dispatch(appEventDispatchRequestDTO))
            .isEqualTo(new AppEventDispatchResultDTO(false, List.of()));

        for (WorkflowExecutionId workflowExecutionId : workflowExecutionIds) {
            assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(1);
        }

        assertThat(fixture.countRows("job")).isEqualTo(3);
        assertThat(fixture.countRows("app_event_dispatch")).isEqualTo(3);
        assertThat(fixture.countRows("trigger_execution")).isEqualTo(3);
    }

    @Test
    void testDeleteAppEventRequestsLastUsedBeforeKeepsRequestWithCreatedJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        appEventDispatchFacade.dispatch(createRequest(List.of(workflowExecutionId)));

        Instant lastUsedBefore = Instant.now()
            .plusSeconds(1);

        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(lastUsedBefore)).isZero();

        jobService.setStatusToStarted(fixture.getOnlyJobId(workflowExecutionId));

        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(lastUsedBefore)).isEqualTo(1);
        assertThat(fixture.countRows("app_event_dispatch")).isZero();
    }

    private static AppEventDispatchRequestDTO createRequest(List<WorkflowExecutionId> workflowExecutionIds) {
        return new AppEventDispatchRequestDTO(1, 1, "key-1", PAYLOAD, workflowExecutionIds);
    }
}
