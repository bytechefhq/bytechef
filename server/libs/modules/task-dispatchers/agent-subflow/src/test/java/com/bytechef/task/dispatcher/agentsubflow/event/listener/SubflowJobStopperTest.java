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

package com.bytechef.task.dispatcher.agentsubflow.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class SubflowJobStopperTest {

    private static final long AGENT_JOB_ID = 1L;
    private static final long CHILD_JOB_ID = 2L;

    @Mock
    private JobFacade jobFacade;

    @Mock
    private JobResumeFacade jobResumeFacade;

    @Mock
    private JobService jobService;

    private ListAppender<ILoggingEvent> listAppender;

    private SubflowJobStopper subflowJobStopper;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory staticListableBeanFactory = new StaticListableBeanFactory();

        staticListableBeanFactory.addBean("jobResumeFacade", jobResumeFacade);

        subflowJobStopper = new SubflowJobStopper(
            jobFacade, staticListableBeanFactory.getBeanProvider(JobResumeFacade.class), jobService);

        listAppender = new ListAppender<>();

        listAppender.start();

        for (Class<?> loggerClass : List.of(SubflowJobStopper.class, VersionedWriteRetries.class)) {
            Logger logger = (Logger) LoggerFactory.getLogger(loggerClass);

            logger.addAppender(listAppender);
        }
    }

    @AfterEach
    void afterEach() {
        for (Class<?> loggerClass : List.of(SubflowJobStopper.class, VersionedWriteRetries.class)) {
            Logger logger = (Logger) LoggerFactory.getLogger(loggerClass);

            logger.detachAppender(listAppender);
        }

        listAppender.stop();
    }

    @Test
    void testStopLogsTheAttemptsAndTheLastFailureWhenItGivesUp() {
        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID))
            .thenThrow(new OptimisticLockingFailureException("The child job changed"));

        subflowJobStopper.stop(AGENT_JOB_ID, CHILD_JOB_ID);

        ILoggingEvent gaveUpLoggingEvent = listAppender.list.stream()
            .filter(loggingEvent -> {
                String formattedMessage = loggingEvent.getFormattedMessage();

                return formattedMessage.contains("gave up");
            })
            .findFirst()
            .orElseThrow(() -> new AssertionError("No log message contains 'gave up'"));

        assertThat(gaveUpLoggingEvent.getLevel()).isEqualTo(Level.WARN);
        assertThat(gaveUpLoggingEvent.getFormattedMessage())
            .contains("after " + VersionedWriteRetries.MAX_ATTEMPTS + " attempts");

        IThrowableProxy throwableProxy = gaveUpLoggingEvent.getThrowableProxy();

        assertThat(throwableProxy.getClassName()).isEqualTo(OptimisticLockingFailureException.class.getName());
        assertThat(throwableProxy.getMessage()).isEqualTo("The child job changed");
    }

    @Test
    void testStopRunsAsTheSystemUserWithoutACurrentUser() {
        List<Boolean> admins = new ArrayList<>();

        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID)).thenAnswer(
            invocation -> !admins.add(SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)));
        when(jobService.getJob(CHILD_JOB_ID)).thenReturn(createStartedJob());
        doAnswer(invocation -> admins.add(SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)))
            .when(jobFacade)
            .stopJob(CHILD_JOB_ID);

        assertThat(SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)).isFalse();

        subflowJobStopper.stop(AGENT_JOB_ID, CHILD_JOB_ID);

        assertThat(admins).containsExactly(true, true);
        assertThat(SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)).isFalse();
    }

    @Test
    void testStopStopsRetryingWithoutAGaveUpWarningWhenInterrupted() {
        when(jobResumeFacade.cancelSuspendedJob(CHILD_JOB_ID)).thenAnswer(invocation -> {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new OptimisticLockingFailureException("The child job changed");
        });

        boolean interrupted;

        try {
            subflowJobStopper.stop(AGENT_JOB_ID, CHILD_JOB_ID);
        } finally {
            interrupted = Thread.interrupted();
        }

        assertThat(interrupted).isTrue();
        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(message -> message.contains("gave up"))
            .anyMatch(message -> message.contains("Interrupted"));
    }

    private static Job createStartedJob() {
        Job job = new Job();

        job.setId(CHILD_JOB_ID);
        job.setStatus(Job.Status.STARTED);

        return job;
    }
}
