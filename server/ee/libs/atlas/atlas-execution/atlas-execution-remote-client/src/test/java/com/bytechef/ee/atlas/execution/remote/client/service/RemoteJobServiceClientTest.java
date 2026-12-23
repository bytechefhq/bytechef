/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteJobServiceClientTest {

    @Test
    void testFetchJobs() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobServiceClient remoteJobServiceClient = new RemoteJobServiceClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-service/fetch-job/7"))
            .andRespond(withSuccess(JsonUtils.write(new Job(7L)), MediaType.APPLICATION_JSON));
        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-service/fetch-job/8"))
            .andRespond(withNoContent());
        mockRestServiceServer
            .expect(requestTo("http://execution-app/remote/job-service/fetch-task-execution-job/9"))
            .andRespond(withSuccess(JsonUtils.write(new Job(7L)), MediaType.APPLICATION_JSON));

        assertThat(remoteJobServiceClient.fetchJob(7L)).map(Job::getId)
            .contains(7L);
        assertThat(remoteJobServiceClient.fetchJob(8L)).isEmpty();
        assertThat(remoteJobServiceClient.fetchTaskExecutionJob(9)).map(Job::getId)
            .contains(7L);
    }

    @Test
    void testGetJobKeepsWhoStartedTheRunAndItsParent() {
        Job job = new Job(7L);

        job.setMetadata(Map.of("restartedBy", "bob@example.com"));
        job.setParentTaskExecutionId(11L);
        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId("workflow-1");

        ReflectionTestUtils.setField(job, "createdBy", "jane@example.com");

        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        RemoteJobServiceClient remoteJobServiceClient = new RemoteJobServiceClient(
            new LoadBalancedRestClient(restClientBuilder));

        mockRestServiceServer.expect(requestTo("http://execution-app/remote/job-service/get-job/7"))
            .andRespond(withSuccess(JsonUtils.write(job), MediaType.APPLICATION_JSON));

        Job remoteJob = remoteJobServiceClient.getJob(7L);

        assertThat(remoteJob.getCreatedBy()).isEqualTo("jane@example.com");
        assertThat(remoteJob.getMetadata("restartedBy")).isEqualTo("bob@example.com");
        assertThat(remoteJob.getParentTaskExecutionId()).isEqualTo(11L);
    }
}
