/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.web.rest.facade;

import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/remote/job-resume-facade")
public class RemoteJobResumeFacadeController {

    private final JobResumeFacade jobResumeFacade;

    @SuppressFBWarnings("EI")
    public RemoteJobResumeFacadeController(JobResumeFacade jobResumeFacade) {
        this.jobResumeFacade = jobResumeFacade;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/check-responder")
    public ResponseEntity<JobResumeOutcome> checkResponder(
        @Valid @RequestBody CheckResponderRequest checkResponderRequest) {

        return ResponseEntity.ok(
            jobResumeFacade.checkResponder(checkResponderRequest.id(), checkResponderRequest.responder()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/fetch-question-text-fields")
    public ResponseEntity<QuestionTextFields> fetchQuestionTextFields(
        @Valid @RequestBody FetchQuestionTextFieldsRequest fetchQuestionTextFieldsRequest) {

        return ResponseEntity.ok(
            jobResumeFacade.fetchQuestionTextFields(
                fetchQuestionTextFieldsRequest.id(), fetchQuestionTextFieldsRequest.responder()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-expired-job")
    public ResponseEntity<JobResumeOutcome> resumeExpiredJob(
        @Valid @RequestBody ResumeExpiredJobRequest resumeExpiredJobRequest) {

        return ResponseEntity.ok(jobResumeFacade.resumeExpiredJob(resumeExpiredJobRequest.id()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-job")
    public ResponseEntity<JobResumeOutcome> resumeJob(@Valid @RequestBody ResumeJobRequest resumeJobRequest) {
        return ResponseEntity.ok(
            jobResumeFacade.resumeJob(
                resumeJobRequest.id(), resumeJobRequest.data(), resumeJobRequest.responder()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-job-with-choices")
    public ResponseEntity<JobResumeOutcome> resumeJobWithChoices(
        @Valid @RequestBody ResumeJobWithChoicesRequest resumeJobWithChoicesRequest) {

        return ResponseEntity.ok(
            jobResumeFacade.resumeJobWithChoices(
                resumeJobWithChoicesRequest.id(), resumeJobWithChoicesRequest.choices(),
                resumeJobWithChoicesRequest.responder()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-job-with-answers")
    public ResponseEntity<JobResumeOutcome> resumeJobWithAnswers(
        @Valid @RequestBody ResumeJobWithAnswersRequest resumeJobWithAnswersRequest) {

        return ResponseEntity.ok(
            jobResumeFacade.resumeJobWithAnswers(
                resumeJobWithAnswersRequest.id(), resumeJobWithAnswersRequest.choices(),
                resumeJobWithAnswersRequest.texts(), resumeJobWithAnswersRequest.responder()));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-job-with-reply")
    public ResponseEntity<JobResumeOutcome> resumeJobWithReply(
        @Valid @RequestBody ResumeJobWithReplyRequest resumeJobWithReplyRequest) {

        return ResponseEntity.ok(
            jobResumeFacade.resumeJobWithReply(
                resumeJobWithReplyRequest.id(), resumeJobWithReplyRequest.reply(),
                resumeJobWithReplyRequest.responder()));
    }

    public record CheckResponderRequest(String id, Responder responder) {
    }

    public record FetchQuestionTextFieldsRequest(String id, Responder responder) {
    }

    public record ResumeExpiredJobRequest(String id) {
    }

    @SuppressFBWarnings("EI")
    public record ResumeJobRequest(String id, Map<String, Object> data, Responder responder) {
    }

    @SuppressFBWarnings("EI")
    public record ResumeJobWithAnswersRequest(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder) {
    }

    @SuppressFBWarnings("EI")
    public record ResumeJobWithChoicesRequest(
        String id, Map<Integer, List<Integer>> choices, Responder responder) {
    }

    public record ResumeJobWithReplyRequest(String id, String reply, Responder responder) {
    }
}
