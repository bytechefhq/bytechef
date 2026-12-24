/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteJobResumeFacadeClientTest {

    private static final Responder ADMIN = Responder.byteChef("admin@example.com", "admin@example.com");
    private static final String ADMIN_JSON =
        "{\"place\":\"BYTECHEF\",\"id\":\"admin@example.com\",\"displayName\":\"admin@example.com\"}";
    private static final Responder ANA = Responder.slack("U1", "@ana", Set.of(10L));
    private static final String ANA_JSON =
        "{\"place\":\"SLACK\",\"id\":\"U1\",\"displayName\":\"@ana\",\"connectionIds\":[10]}";

    @Test
    void testCheckResponderSendsTheTokenAndTheResponder() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-resume-facade/check-responder"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":\"token\",\"responder\":" + ANA_JSON + "}"))
            .andRespond(withSuccess("\"NOT_ALLOWED\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.checkResponder("token", ANA);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.NOT_ALLOWED);

        mockRestServiceServer.verify();
    }

    @Test
    void testResumeJobSendsTheDecisionAndTheReviewer() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-resume-facade/resume-job"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"id\":\"token\",\"data\":{\"approved\":true},\"responder\":" + ADMIN_JSON + "}"))
            .andRespond(withSuccess("\"OK\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJob(
            "token", Map.of("approved", true), ADMIN);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        mockRestServiceServer.verify();
    }

    @Test
    void testResumeJobSendsTheDecisionAndTheResponder() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-resume-facade/resume-job"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"id\":\"token\",\"data\":{\"approved\":true}," +
                        "\"responder\":" + ANA_JSON + "}"))
            .andRespond(withSuccess("\"NOT_ALLOWED\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJob(
            "token", Map.of("approved", true), ANA);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.NOT_ALLOWED);

        mockRestServiceServer.verify();
    }

    @Test
    void testResumeJobWithChoicesSendsTheChoicesAndTheResponder() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer
            .expect(requestTo("http://execution-app/remote/job-resume-facade/resume-job-with-choices"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json(
                "{\"id\":\"token\",\"choices\":{\"0\":[1,2]},\"responder\":" + ANA_JSON + "}"))
            .andRespond(withSuccess("\"OK\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJobWithChoices(
            "token", Map.of(0, List.of(1, 2)), ANA);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        mockRestServiceServer.verify();
    }

    @Test
    void testResumeJobWithAnswersSendsTheChoicesTheTextsAndTheResponder() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer
            .expect(requestTo("http://execution-app/remote/job-resume-facade/resume-job-with-answers"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"id\":\"token\",\"choices\":{\"1\":[0]},\"texts\":{\"0\":\"Both\"}," +
                        "\"responder\":" + ANA_JSON + "}"))
            .andRespond(withSuccess("\"OK\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJobWithAnswers(
            "token", Map.of(1, List.of(0)), Map.of(0, "Both"), ANA);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        mockRestServiceServer.verify();
    }

    @Test
    void testResumeJobWithReplySendsTheReplyAndTheResponder() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer
            .expect(requestTo("http://execution-app/remote/job-resume-facade/resume-job-with-reply"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":\"token\",\"reply\":\"Both\",\"responder\":" + ANA_JSON + "}"))
            .andRespond(withSuccess("\"NOT_ALLOWED\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJobWithReply("token", "Both", ANA);

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.NOT_ALLOWED);

        mockRestServiceServer.verify();
    }

    @Test
    void testFetchQuestionTextFieldsReadsTheTextFields() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobResumeFacadeClient remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer
            .expect(requestTo("http://execution-app/remote/job-resume-facade/fetch-question-text-fields"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content()
                .json("{\"id\":\"token\",\"responder\":" + ANA_JSON + "}"))
            .andRespond(
                withSuccess(
                    "{\"outcome\":\"OK\",\"textFields\":[{\"index\":2,\"label\":\"Note\"}]}",
                    MediaType.APPLICATION_JSON));

        assertThat(remoteJobResumeFacadeClient.fetchQuestionTextFields("token", ANA))
            .isEqualTo(new QuestionTextFields(JobResumeOutcome.OK, List.of(new QuestionTextField(2, "Note"))));

        mockRestServiceServer.verify();
    }
}
