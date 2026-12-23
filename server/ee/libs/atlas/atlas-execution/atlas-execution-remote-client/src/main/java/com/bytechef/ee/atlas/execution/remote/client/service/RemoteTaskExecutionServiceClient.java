/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.client.service;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTaskExecutionServiceClient implements TaskExecutionService {

    private static final String EXECUTION_APP = "execution-app";

    private final AtlasExecutionProtoMapper atlasExecutionProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteTaskExecutionServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.atlasExecutionProtoMapper = new AtlasExecutionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public boolean cancelIfUnfinished(long id) {
        BoolResponse boolResponse = getStub().cancelIfUnfinished(toIdRequest(id));

        return boolResponse.getValue();
    }

    @Override
    public List<TaskExecution> claimLostTaskExecutions(Instant heartbeatDateBefore) {
        return loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/claim-lost-task-executions")
                .build(),
            heartbeatDateBefore.toString(), new ParameterizedTypeReference<>() {});
    }

    @Override
    public boolean completeIfNotCancelled(long id) {
        BoolResponse boolResponse = getStub().completeIfNotCancelled(toIdRequest(id));

        return boolResponse.getValue();
    }

    @Override
    public TaskExecution create(TaskExecution taskExecution) {
        return atlasExecutionProtoMapper
            .toTaskExecution(getStub().create(atlasExecutionProtoMapper.toProto(taskExecution)));
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteJobTaskExecutions(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<TaskExecution> fetchLastCancelledLeafJobTaskExecution(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<TaskExecution> fetchLastFailedJobTaskExecution(long jobId) {
        return toTaskExecution(getStub().fetchLastFailedJobTaskExecution(toIdRequest(jobId)));
    }

    @Override
    public Optional<TaskExecution> fetchLastJobTaskExecution(long jobId) {
        return toTaskExecution(getStub().fetchLastJobTaskExecution(toIdRequest(jobId)));
    }

    @Override
    public List<TaskExecution> getJobTaskExecutions(long jobId) {
        return atlasExecutionProtoMapper.toTaskExecutions(getStub().getJobTaskExecutions(toIdRequest(jobId)));
    }

    @Override
    public List<TaskExecution> getParentTaskExecutions(long parentId) {
        return atlasExecutionProtoMapper.toTaskExecutions(getStub().getParentTaskExecutions(toIdRequest(parentId)));
    }

    @Override
    public TaskExecution getTaskExecution(long id) {
        return atlasExecutionProtoMapper.toTaskExecution(getStub().getTaskExecution(toIdRequest(id)));
    }

    @Override
    public TaskExecution getTaskExecutionForUpdate(long id) {
        return atlasExecutionProtoMapper.toTaskExecution(getStub().getTaskExecutionForUpdate(toIdRequest(id)));
    }

    @Override
    public long countJobTaskExecutions(long jobId, List<Long> supersededTaskExecutionIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<TaskExecution> fetchLastStartedJobTaskExecution(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<TaskExecution> fetchTaskExecution(long id) {
        return toTaskExecution(getStub().fetchTaskExecution(toIdRequest(id)));
    }

    @Override
    public Map<Long, Long> getChildCounts(List<Long> parentIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getChildIndex(TaskExecution taskExecution) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getJobUnfinishedTaskExecutions(long jobId) {
        return atlasExecutionProtoMapper.toTaskExecutions(
            getStub().getJobUnfinishedTaskExecutions(toIdRequest(jobId)));
    }

    @Override
    public List<TaskExecution> getJobTopLevelTaskExecutions(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getIterationIndex(TaskExecution taskExecution) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Map<Long, Long> getIterationCounts(List<Long> parentIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getLatestAttemptFailedLeafJobTaskExecutions(
        long jobId, List<Long> supersededTaskExecutionIds, int pageNumber, int pageSize) {

        return atlasExecutionProtoMapper.toTaskExecutions(
            getStub().getLatestAttemptFailedLeafJobTaskExecutions(
                FailedLeafJobTaskExecutionsRequest.newBuilder()
                    .setJobId(jobId)
                    .addAllSupersededTaskExecutionIds(supersededTaskExecutionIds)
                    .setPageNumber(pageNumber)
                    .setPageSize(pageSize)
                    .build()));
    }

    @Override
    public List<TaskExecution> getParentIterationStartTaskExecutions(long parentId, long offset, int limit) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Long> getParentTaskExecutionIds(long parentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getParentTaskExecutions(long parentId, int pageNumber, int pageSize) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getParentTaskExecutionsBetween(
        long parentId, TaskExecution fromTaskExecution, TaskExecution toTaskExecution) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getParentTaskExecutionsFrom(long parentId, TaskExecution fromTaskExecution) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getTaskExecutions(List<Long> ids) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Long> getEarlierTaskExecutionIds(long id, List<Long> jobIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getTaskPath(long id) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-task-path/{id}")
                .build(id),
            String.class);
    }

    @Override
    public void saveHeartbeats(
        List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds, Instant heartbeatDate) {

        loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/save-heartbeats")
                .build(),
            new SaveHeartbeatsRequest(runningTaskExecutionIds, finishedTaskExecutionIds, heartbeatDate));
    }

    @Override
    public TaskExecution update(TaskExecution taskExecution) {
        return atlasExecutionProtoMapper
            .toTaskExecution(getStub().update(atlasExecutionProtoMapper.toProto(taskExecution)));
    }

    private TaskExecutionRemoteServiceGrpc.TaskExecutionRemoteServiceBlockingStub getStub() {
        return TaskExecutionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private static IdRequest toIdRequest(long id) {
        return IdRequest.newBuilder()
            .setId(id)
            .build();
    }

    @Override
    public TaskExecution update(long id, Consumer<TaskExecution> taskExecutionModifier) {
        throw new UnsupportedOperationException();
    }

    private record SaveHeartbeatsRequest(
        List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds, Instant heartbeatDate) {
    }
}
