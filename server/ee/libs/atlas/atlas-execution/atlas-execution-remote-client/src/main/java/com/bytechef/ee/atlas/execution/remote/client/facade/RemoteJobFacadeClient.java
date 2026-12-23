/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.client.facade;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteJobFacadeClient implements JobFacade {

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteJobFacadeClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host("execution-app")
                .path("/remote/job-facade/create-async-job")
                .build(),
            jobParametersDTO, Long.class);
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteJob(long id) {
        loadBalancedRestClient.delete(
            uriBuilder -> uriBuilder
                .host("execution-app")
                .path("/remote/job-facade/delete-job/{id}")
                .build(id));
    }

    @Override
    public List<Long> getEarlierJobIds(long id) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host("execution-app")
                .path("/remote/job-facade/get-earlier-job-ids/{id}")
                .build(id),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public void resumeApproval(long jobId, String uuid, boolean approved) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void resumeJob(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void resumeJob(long id, long taskExecutionId, @Nullable Map<String, ?> data) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void resumeClaimedJob(long id, @Nullable Long taskExecutionId, @Nullable Map<String, ?> data) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host("execution-app")
                .path("/remote/job-facade/resume-claimed-job")
                .build(),
            new ResumeClaimedJobRequest(id, taskExecutionId, data));
    }

    @Override
    public void stopJob(long id) {
        throw new UnsupportedOperationException();
    }

    @SuppressFBWarnings("EI")
    public record ResumeClaimedJobRequest(
        long id, @Nullable Long taskExecutionId, @Nullable Map<String, ?> data) {
    }
}
