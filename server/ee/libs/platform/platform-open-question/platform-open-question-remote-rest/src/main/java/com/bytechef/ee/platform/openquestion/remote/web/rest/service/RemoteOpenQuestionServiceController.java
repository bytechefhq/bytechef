/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.web.rest.service;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/open-question-service")
@ConditionalOnEEVersion
public class RemoteOpenQuestionServiceController {

    private final OpenQuestionService openQuestionService;

    @SuppressFBWarnings("EI")
    public RemoteOpenQuestionServiceController(OpenQuestionService openQuestionService) {
        this.openQuestionService = openQuestionService;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/create")
    public ResponseEntity<OpenQuestion> create(@RequestBody OpenQuestion openQuestion) {
        return ResponseEntity.ok(openQuestionService.create(openQuestion));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/get-conversation-open-questions")
    public ResponseEntity<List<OpenQuestion>> getConversationOpenQuestions(
        @RequestBody GetConversationOpenQuestionsRequest getConversationOpenQuestionsRequest) {

        return ResponseEntity.ok(
            openQuestionService.getConversationOpenQuestions(
                getConversationOpenQuestionsRequest.componentName(),
                getConversationOpenQuestionsRequest.conversationId()));
    }

    @RequestMapping(
        method = RequestMethod.GET,
        value = "/get-job-open-questions/{jobId}")
    public ResponseEntity<List<OpenQuestion>> getJobOpenQuestions(@PathVariable long jobId) {
        return ResponseEntity.ok(openQuestionService.getJobOpenQuestions(jobId));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/claim")
    public ResponseEntity<ClaimResult> claim(@RequestBody ClaimRequest claimRequest) {
        return ResponseEntity.ok(openQuestionService.claim(claimRequest.id(), claimRequest.answerMessageId()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/release")
    public ResponseEntity<Void> release(@RequestBody ReleaseRequest releaseRequest) {
        openQuestionService.release(releaseRequest.id(), releaseRequest.answerMessageId());

        return ResponseEntity.noContent()
            .build();
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/close")
    public ResponseEntity<Void> close(@RequestBody CloseRequest closeRequest) {
        openQuestionService.close(closeRequest.id(), closeRequest.answerMessageId());

        return ResponseEntity.noContent()
            .build();
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/close-keeping-answer-message")
    public ResponseEntity<Void> closeKeepingAnswerMessage(
        @RequestBody CloseKeepingAnswerMessageRequest closeKeepingAnswerMessageRequest) {

        openQuestionService.closeKeepingAnswerMessage(closeKeepingAnswerMessageRequest.id());

        return ResponseEntity.noContent()
            .build();
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/close-job-open-questions")
    public ResponseEntity<Void> closeJobOpenQuestions(
        @RequestBody CloseJobOpenQuestionsRequest closeJobOpenQuestionsRequest) {

        openQuestionService.closeJobOpenQuestions(closeJobOpenQuestionsRequest.jobId());

        return ResponseEntity.noContent()
            .build();
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/delete-expired-before")
    public ResponseEntity<Void> deleteExpiredBefore(
        @RequestBody DeleteExpiredBeforeRequest deleteExpiredBeforeRequest) {

        openQuestionService.deleteExpiredBefore(deleteExpiredBeforeRequest.instant());

        return ResponseEntity.noContent()
            .build();
    }

    public record ClaimRequest(long id, String answerMessageId) {
    }

    public record CloseJobOpenQuestionsRequest(long jobId) {
    }

    public record CloseKeepingAnswerMessageRequest(long id) {
    }

    public record CloseRequest(long id, @Nullable String answerMessageId) {
    }

    public record DeleteExpiredBeforeRequest(Instant instant) {
    }

    public record GetConversationOpenQuestionsRequest(String componentName, String conversationId) {
    }

    public record ReleaseRequest(long id, String answerMessageId) {
    }
}
