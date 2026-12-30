/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatJobStopperTest {

    private static final long JOB_ID = 7L;

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final JobService jobService = mock(JobService.class);

    private final AppChatJobStopper appChatJobStopper = new AppChatJobStopper(jobFacade, jobResumeFacade, jobService);

    @Test
    void testApprovalIsCancelled() {
        when(jobResumeFacade.cancelApproval(JOB_ID)).thenReturn(true);

        appChatJobStopper.stop(JOB_ID);

        verify(jobResumeFacade, never()).cancelSuspendedJob(anyLong());
        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testAnyOtherWaitIsCancelled() {
        when(jobResumeFacade.cancelSuspendedJob(JOB_ID)).thenReturn(true);

        appChatJobStopper.stop(JOB_ID);

        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testRunningJobIsStoppedAsTheSystem() {
        AtomicBoolean system = new AtomicBoolean();

        stubStatus(Job.Status.STARTED);

        when(jobResumeFacade.cancelApproval(JOB_ID)).thenAnswer(invocation -> {
            system.set(SecurityUtils.SYSTEM_LOGIN.equals(SecurityUtils.getCurrentUserLogin()));

            return false;
        });

        appChatJobStopper.stop(JOB_ID);

        verify(jobFacade).stopJob(JOB_ID);
        assertThat(system).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "COMPLETED", "FAILED", "STOPPED", "CANCELLED", "PAYMENT_REQUIRED"
    })
    void testEndedJobIsLeftAlone(Job.Status status) {
        stubStatus(status);

        appChatJobStopper.stop(JOB_ID);

        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testMissingJobIsLeftAlone() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        appChatJobStopper.stop(JOB_ID);

        verify(jobFacade, never()).stopJob(anyLong());
    }

    @Test
    void testChangedJobIsTriedAgain() {
        when(jobResumeFacade.cancelApproval(JOB_ID))
            .thenThrow(new OptimisticLockingFailureException("changed"))
            .thenReturn(true);

        assertThatCode(() -> appChatJobStopper.stop(JOB_ID)).doesNotThrowAnyException();

        verify(jobResumeFacade, times(2)).cancelApproval(JOB_ID);
    }

    private void stubStatus(Job.Status status) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
