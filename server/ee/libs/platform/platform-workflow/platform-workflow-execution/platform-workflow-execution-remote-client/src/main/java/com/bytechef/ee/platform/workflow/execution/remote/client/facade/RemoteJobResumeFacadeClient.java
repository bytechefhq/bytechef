/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteJobResumeFacadeClient implements JobResumeFacade {

    private static final String EXECUTION_APP = "execution-app";
    private static final String JOB_RESUME_FACADE = "/remote/job-resume-facade";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteJobResumeFacadeClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public boolean cancelApproval(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean cancelSubflowWait(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean cancelSuspendedJob(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome checkResponder(String id, Responder responder) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/check-responder")
                .build(),
            new CheckResponderRequest(id, responder), JobResumeOutcome.class);
    }

    @Override
    public QuestionTextFields fetchQuestionTextFields(String id, Responder responder) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/fetch-question-text-fields")
                .build(),
            new FetchQuestionTextFieldsRequest(id, responder), QuestionTextFields.class);
    }

    @Override
    public boolean isHumanResponseResumeId(String id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void restartJob(long jobId, @Nullable String restartedBy) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome resumeExpiredJob(String id) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/resume-expired-job")
                .build(),
            new ResumeExpiredJobRequest(id), JobResumeOutcome.class);
    }

    @Override
    public JobResumeOutcome resumeApproval(String token) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data, Responder responder) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/resume-job")
                .build(),
            new ResumeJobRequest(id, data, responder), JobResumeOutcome.class);
    }

    @Override
    public JobResumeOutcome resumeJobWithChoices(
        String id, Map<Integer, List<Integer>> choices, Responder responder) {

        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/resume-job-with-choices")
                .build(),
            new ResumeJobWithChoicesRequest(id, choices, responder), JobResumeOutcome.class);
    }

    @Override
    public JobResumeOutcome resumeJobWithAnswers(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder) {

        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/resume-job-with-answers")
                .build(),
            new ResumeJobWithAnswersRequest(id, choices, texts, responder), JobResumeOutcome.class);
    }

    @Override
    public JobResumeOutcome resumeJobWithReply(String id, String reply, Responder responder) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(JOB_RESUME_FACADE + "/resume-job-with-reply")
                .build(),
            new ResumeJobWithReplyRequest(id, reply, responder), JobResumeOutcome.class);
    }

    @Override
    public JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, LongConsumer jobIdConsumer) {

        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome resumeRestrictedJob(String id, Map<String, Object> data, Responder responder) {
        throw new UnsupportedOperationException();
    }

    private record CheckResponderRequest(String id, Responder responder) {
    }

    private record FetchQuestionTextFieldsRequest(String id, Responder responder) {
    }

    private record ResumeExpiredJobRequest(String id) {
    }

    @SuppressFBWarnings("EI")
    private record ResumeJobRequest(String id, Map<String, Object> data, Responder responder) {
    }

    @SuppressFBWarnings("EI")
    private record ResumeJobWithAnswersRequest(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder) {
    }

    @SuppressFBWarnings("EI")
    private record ResumeJobWithChoicesRequest(
        String id, Map<Integer, List<Integer>> choices, Responder responder) {
    }

    private record ResumeJobWithReplyRequest(String id, String reply, Responder responder) {
    }
}
