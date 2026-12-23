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
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteJobFacadeClient implements JobFacade {

    private static final String EXECUTION_APP = "execution-app";

    private final AtlasExecutionProtoMapper atlasExecutionProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteJobFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.atlasExecutionProtoMapper = new AtlasExecutionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO) {
        IdResponse idResponse = getStub().createJob(atlasExecutionProtoMapper.toProto(jobParametersDTO));

        return idResponse.getId();
    }

    @Override
    public long createJob(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback) {
        throw new UnsupportedOperationException();
    }

    @Override
    public long createJobWithoutStarting(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteJob(long id) {
        getStub().deleteJob(toIdRequest(id));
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
        try {
            getStub().resumeApproval(
                ResumeApprovalRequest.newBuilder()
                    .setApproved(approved)
                    .setJobId(jobId)
                    .setUuid(uuid)
                    .build());
        } catch (StatusRuntimeException statusRuntimeException) {
            Status status = statusRuntimeException.getStatus();

            if (status.getCode() == Status.Code.INVALID_ARGUMENT) {
                throw new IllegalArgumentException(status.getDescription(), statusRuntimeException);
            }

            throw statusRuntimeException;
        }
    }

    @Override
    public void restartJob(long id) {
        getStub().restartJob(toIdRequest(id));
    }

    @Override
    public void resumeClaimedJob(long id, @Nullable Long taskExecutionId, @Nullable Map<String, ?> data) {
        getStub().resumeClaimedJob(atlasExecutionProtoMapper.toResumeJobRequest(id, taskExecutionId, data));
    }

    @Override
    public void startCreatedJob(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void stopJob(long id) {
        getStub().stopJob(toIdRequest(id));
    }

    private JobFacadeRemoteServiceGrpc.JobFacadeRemoteServiceBlockingStub getStub() {
        return JobFacadeRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private static IdRequest toIdRequest(long id) {
        return IdRequest.newBuilder()
            .setId(id)
            .build();
    }
}
