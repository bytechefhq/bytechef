/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.bytechef.ee.platform.external.invocation.log.job.ExternalInvocationLogRetentionJob;
import com.bytechef.ee.platform.openquestion.remote.web.rest.service.RemoteOpenQuestionServiceController;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.listener.OpenQuestionCloseListener;
import com.bytechef.platform.openquestion.monitor.OpenQuestionCleanupMonitor;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest
@Import({
    PostgreSQLContainerConfiguration.class
})
public class ExecutionApplicationIntTest {

    @Autowired
    private ObjectProvider<ExternalInvocationLogRetentionJob> externalInvocationLogRetentionJobProvider;

    @Autowired
    private ObjectProvider<OpenQuestionCleanupMonitor> openQuestionCleanupMonitorProvider;

    @Autowired
    private ObjectProvider<OpenQuestionCloseListener> openQuestionCloseListenerProvider;

    @Autowired
    private ObjectProvider<OpenQuestionService> openQuestionServiceProvider;

    @Autowired
    private ObjectProvider<RemoteOpenQuestionServiceController> remoteOpenQuestionServiceControllerProvider;

    @Test
    void testContextLoads() {
    }

    @Test
    void testExternalInvocationLogRetentionJobPurgesTheExecutionDatabase() {
        ExternalInvocationLogRetentionJob externalInvocationLogRetentionJob =
            externalInvocationLogRetentionJobProvider.getIfAvailable();

        assertThat(externalInvocationLogRetentionJob).isNotNull();

        assertThatCode(externalInvocationLogRetentionJob::purgeExpiredLogs).doesNotThrowAnyException();
    }

    @Test
    void testOpenQuestionIsStoredWithItsCreatedDate() {
        OpenQuestionService openQuestionService = openQuestionServiceProvider.getObject();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("slack");
        openQuestion.setConnectionId(1);
        openQuestion.setConversationId("C1");
        openQuestion.setExpiresAt(Instant.parse("2100-01-01T00:00:00Z"));
        openQuestion.setJobId(4);
        openQuestion.setMessageId("question1");
        openQuestion.setResumeId("resume1");

        openQuestionService.create(openQuestion);

        List<OpenQuestion> openQuestions = openQuestionService.getJobOpenQuestions(4);

        assertThat(openQuestions).hasSize(1);
        assertThat(openQuestions.getFirst()
            .getCreatedDate()).isNotNull();
    }

    @Test
    void testOpenQuestionsAreClosedAndDeletedHere() {
        OpenQuestionCleanupMonitor openQuestionCleanupMonitor = openQuestionCleanupMonitorProvider.getIfAvailable();

        assertThat(openQuestionCloseListenerProvider.getIfAvailable()).isNotNull();
        assertThat(openQuestionCleanupMonitor).isNotNull();

        assertThatCode(openQuestionCleanupMonitor::deleteExpiredOpenQuestions).doesNotThrowAnyException();
    }

    @Test
    void testOpenQuestionsAreReachableFromTheOtherApps() {
        assertThat(remoteOpenQuestionServiceControllerProvider.getIfAvailable()).isNotNull();
    }
}
