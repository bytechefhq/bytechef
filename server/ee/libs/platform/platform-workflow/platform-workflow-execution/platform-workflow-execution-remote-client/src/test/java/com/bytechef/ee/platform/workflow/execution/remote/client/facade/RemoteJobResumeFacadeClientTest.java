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
import java.util.Map;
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
                    "{\"id\":\"token\",\"data\":{\"approved\":true},\"approvedBy\":\"admin@example.com\"}"))
            .andRespond(withSuccess("\"OK\"", MediaType.APPLICATION_JSON));

        JobResumeOutcome jobResumeOutcome = remoteJobResumeFacadeClient.resumeJob(
            "token", Map.of("approved", true), "admin@example.com");

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        mockRestServiceServer.verify();
    }
}
