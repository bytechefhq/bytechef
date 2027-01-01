/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.listener;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteOpenQuestionCloseListenerTest {

    private static final long JOB_ID = 4L;

    private final OpenQuestionService openQuestionService = mock(OpenQuestionService.class);

    private final RemoteOpenQuestionCloseListener remoteOpenQuestionCloseListener =
        new RemoteOpenQuestionCloseListener(openQuestionService);

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testEndOfAJobClosesItsQuestions(Job.Status status) {
        remoteOpenQuestionCloseListener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, status));

        verify(openQuestionService).closeJobOpenQuestions(JOB_ID);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, mode = EnumSource.Mode.EXCLUDE, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testJobThatDidNotEndLeavesItsQuestionsOpen(Job.Status status) {
        remoteOpenQuestionCloseListener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, status));

        verifyNoInteractions(openQuestionService);
    }

    @Test
    void testSuspendedJobLeavesItsQuestionsOpen() {
        remoteOpenQuestionCloseListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        verifyNoInteractions(openQuestionService);
    }
}
