/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppEventDispatchFacadeTest {

    private static final long APP_EVENT_ID = 1051;
    private static final long APP_EVENT_REQUEST_ID = 7;
    private static final long CONNECTED_USER_ID = 42;
    private static final String KEY = "secret-key";
    private static final Logger log = (Logger) LoggerFactory.getLogger(AppEventDispatchFacadeImpl.class);
    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.EMBEDDED, 3, "workflow-uuid", "trigger_1");

    private final AppEventDispatchService appEventDispatchService = mock(AppEventDispatchService.class);
    private final AppEventJobFacade appEventJobFacade = mock(AppEventJobFacade.class);
    private final AppEventRequestService appEventRequestService = mock(AppEventRequestService.class);
    private final JobFacade jobFacade = mock(JobFacade.class);

    private final AppEventDispatchFacade appEventDispatchFacade = new AppEventDispatchFacadeImpl(
        appEventDispatchService, appEventJobFacade, appEventRequestService, jobFacade, mock(JobService.class));

    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

    @BeforeEach
    void beforeEach() {
        listAppender.start();
        log.addAppender(listAppender);
    }

    @AfterEach
    void afterEach() {
        log.detachAppender(listAppender);
    }

    @Test
    void testDispatchCreatesRequestAgainWhenItWasDeletedBeforeItsUse() {
        AppEventRequest deletedAppEventRequest = mockAppEventRequest(1);
        AppEventRequest createdAppEventRequest = mockAppEventRequest(APP_EVENT_REQUEST_ID);

        when(appEventRequestService.fetchAppEventRequest(CONNECTED_USER_ID, APP_EVENT_ID, KEY))
            .thenReturn(Optional.of(deletedAppEventRequest));
        when(appEventRequestService.updateLastUsedDate(eq(1L), any(Instant.class))).thenReturn(false);
        when(appEventRequestService.create(any())).thenAnswer(invocation -> {
            AppEventRequest appEventRequest = invocation.getArgument(0);

            when(createdAppEventRequest.getPayloadHash()).thenReturn(appEventRequest.getPayloadHash());

            return createdAppEventRequest;
        });
        when(appEventJobFacade.createJob(eq(APP_EVENT_REQUEST_ID), eq(APP_EVENT_ID), any(), any()))
            .thenReturn(OptionalLong.of(11));

        assertThat(dispatch()).isEqualTo(new AppEventDispatchResultDTO(false, List.of()));

        verify(jobFacade).startCreatedJob(11);
    }

    @Test
    void testDispatchReportsOnlyIdsWhenRequestIsGoneAfterConflict() {
        when(appEventRequestService.fetchAppEventRequest(anyLong(), anyLong(), any())).thenReturn(Optional.empty());
        when(appEventRequestService.create(any())).thenThrow(new DuplicateKeyException("Key (" + KEY + ") exists"));

        assertThatThrownBy(this::dispatch)
            .isInstanceOf(IllegalStateException.class)
            .hasNoCause()
            .hasMessageContaining(String.valueOf(CONNECTED_USER_ID))
            .hasMessageContaining(String.valueOf(APP_EVENT_ID))
            .hasMessageNotContaining(KEY);
    }

    @Test
    void testDispatchLogsOnlyIdsWhenDispatchIsGoneAfterConflict() {
        AppEventRequest createdAppEventRequest = mockAppEventRequest(APP_EVENT_REQUEST_ID);

        when(appEventRequestService.fetchAppEventRequest(anyLong(), anyLong(), any())).thenReturn(Optional.empty());
        when(appEventRequestService.create(any())).thenAnswer(invocation -> {
            AppEventRequest appEventRequest = invocation.getArgument(0);

            when(createdAppEventRequest.getPayloadHash()).thenReturn(appEventRequest.getPayloadHash());

            return createdAppEventRequest;
        });
        when(appEventDispatchService.fetchAppEventDispatch(anyLong(), any())).thenReturn(Optional.empty());
        when(appEventJobFacade.createJob(anyLong(), anyLong(), any(), any()))
            .thenThrow(new DuplicateKeyException("Key (" + KEY + ") exists"));

        assertThat(dispatch()).isEqualTo(new AppEventDispatchResultDTO(false, List.of(WORKFLOW_EXECUTION_ID)));

        assertThat(listAppender.list)
            .singleElement()
            .satisfies(loggingEvent -> {
                IThrowableProxy throwableProxy = loggingEvent.getThrowableProxy();

                assertThat(throwableProxy.getCause()).isNull();
                assertThat(throwableProxy.getMessage())
                    .contains(String.valueOf(APP_EVENT_REQUEST_ID))
                    .doesNotContain(KEY);
            });
    }

    private AppEventDispatchResultDTO dispatch() {
        return appEventDispatchFacade.dispatch(
            new AppEventDispatchRequestDTO(
                CONNECTED_USER_ID, APP_EVENT_ID, KEY, Map.of("orderId", 17), List.of(WORKFLOW_EXECUTION_ID)));
    }

    private static AppEventRequest mockAppEventRequest(long id) {
        AppEventRequest appEventRequest = mock(AppEventRequest.class);

        when(appEventRequest.getId()).thenReturn(id);

        return appEventRequest;
    }
}
