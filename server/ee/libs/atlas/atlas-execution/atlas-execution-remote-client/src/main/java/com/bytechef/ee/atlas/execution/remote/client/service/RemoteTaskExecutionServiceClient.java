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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTaskExecutionServiceClient implements TaskExecutionService {

    private static final String EXECUTION_APP = "execution-app";
    private static final String TASK_EXECUTION_SERVICE = "/remote/task-execution-service";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteTaskExecutionServiceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public boolean cancelIfUnfinished(long id) {
        Boolean cancelled = loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/cancel-if-unfinished/{id}")
                .build(id),
            null, Boolean.class);

        return Boolean.TRUE.equals(cancelled);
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
        Boolean completed = loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/complete-if-not-cancelled/{id}")
                .build(id),
            null, Boolean.class);

        return Boolean.TRUE.equals(completed);
    }

    @Override
    public TaskExecution create(TaskExecution taskExecution) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/create")
                .build(),
            taskExecution, TaskExecution.class);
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
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<TaskExecution> fetchLastJobTaskExecution(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<TaskExecution> getJobTaskExecutions(long jobId) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-job-task-executions/{jobId}")
                .build(jobId),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public List<TaskExecution> getParentTaskExecutions(long parentId) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-parent-task-executions/{parentId}")
                .build(parentId),
            new ParameterizedTypeReference<>() {});
    }

    @Override
    public TaskExecution getTaskExecution(long id) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-task-execution/{id}")
                .build(id),
            TaskExecution.class);
    }

    @Override
    public TaskExecution getTaskExecutionForUpdate(long id) {
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-task-execution-for-update/{id}")
                .build(id),
            TaskExecution.class);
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
        throw new UnsupportedOperationException();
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
        return loadBalancedRestClient.get(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/get-job-unfinished-task-executions/{jobId}")
                .build(jobId),
            new ParameterizedTypeReference<>() {});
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

        throw new UnsupportedOperationException();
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
        return loadBalancedRestClient.put(
            uriBuilder -> uriBuilder
                .host(EXECUTION_APP)
                .path(TASK_EXECUTION_SERVICE + "/update")
                .build(),
            taskExecution, TaskExecution.class);
    }

    @Override
    public TaskExecution update(long id, Consumer<TaskExecution> taskExecutionModifier) {
        throw new UnsupportedOperationException();
    }

    private record SaveHeartbeatsRequest(
        List<Long> runningTaskExecutionIds, List<Long> finishedTaskExecutionIds, Instant heartbeatDate) {
    }
}
