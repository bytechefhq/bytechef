/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.service;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteOpenQuestionServiceClient implements OpenQuestionService {

    private static final String EXECUTION_APP = "execution-app";
    private static final String OPEN_QUESTION_SERVICE = "/remote/open-question-service";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteOpenQuestionServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public OpenQuestion create(OpenQuestion openQuestion) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/create")
                .build(),
            openQuestion, OpenQuestion.class);
    }

    @Override
    public List<OpenQuestion> getConversationOpenQuestions(String componentName, String conversationId) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/get-conversation-open-questions")
                .build(),
            new GetConversationOpenQuestionsRequest(componentName, conversationId),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public List<OpenQuestion> getJobOpenQuestions(long jobId) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/get-job-open-questions/{jobId}")
                .build(jobId),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public ClaimResult claim(long id, String answerMessageId) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/claim")
                .build(),
            new ClaimRequest(id, answerMessageId), ClaimResult.class);
    }

    @Override
    public void release(long id, String answerMessageId) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/release")
                .build(),
            new ReleaseRequest(id, answerMessageId));
    }

    @Override
    public void close(long id, @Nullable String answerMessageId) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/close")
                .build(),
            new CloseRequest(id, answerMessageId));
    }

    @Override
    public void closeKeepingAnswerMessage(long id) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/close-keeping-answer-message")
                .build(),
            new CloseKeepingAnswerMessageRequest(id));
    }

    @Override
    public void closeJobOpenQuestions(long jobId) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/close-job-open-questions")
                .build(),
            new CloseJobOpenQuestionsRequest(jobId));
    }

    @Override
    public void deleteExpiredBefore(Instant instant) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(OPEN_QUESTION_SERVICE + "/delete-expired-before")
                .build(),
            new DeleteExpiredBeforeRequest(instant));
    }

    private record ClaimRequest(long id, String answerMessageId) {
    }

    private record CloseJobOpenQuestionsRequest(long jobId) {
    }

    private record CloseKeepingAnswerMessageRequest(long id) {
    }

    private record CloseRequest(long id, @Nullable String answerMessageId) {
    }

    private record DeleteExpiredBeforeRequest(Instant instant) {
    }

    private record GetConversationOpenQuestionsRequest(String componentName, String conversationId) {
    }

    private record ReleaseRequest(long id, String answerMessageId) {
    }
}
