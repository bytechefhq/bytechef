/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.client.task.handler;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.atlas.execution.remote.grpc.TaskExecutionProtoMapper;
import com.bytechef.ee.discovery.util.WorkerDiscoveryUtils;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskRequest;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskHandlerRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.TaskHandlerRemoteServiceGrpc.TaskHandlerRemoteServiceStub;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Channel;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.commons.lang3.StringUtils;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Hands a task to the worker that offers its component, or to any worker when none advertises it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTaskHandlerClient {

    private static final String WORKER_APP = "worker-app";

    private final DiscoveryClient discoveryClient;
    private final Duration executionDeadline;
    private final GrpcChannels grpcChannels;
    private final AtomicInteger nextInstanceIndex = new AtomicInteger();
    private final ObjectMapper objectMapper;
    private final TaskExecutionProtoMapper taskExecutionProtoMapper;

    @SuppressFBWarnings("EI")
    public RemoteTaskHandlerClient(
        ApplicationProperties applicationProperties, GrpcChannels grpcChannels, DiscoveryClient discoveryClient,
        ObjectMapper objectMapper) {

        ApplicationProperties.Remote remote = applicationProperties.getRemote();
        ApplicationProperties.Remote.Grpc grpc = remote.getGrpc();

        this.discoveryClient = discoveryClient;
        this.executionDeadline = grpc.getExecutionDeadline();
        this.grpcChannels = grpcChannels;
        this.objectMapper = objectMapper;
        this.taskExecutionProtoMapper = new TaskExecutionProtoMapper(objectMapper);
    }

    public Object handle(String type, TaskExecution taskExecution) throws TaskExecutionException {
        HandleTaskRequest handleTaskRequest = HandleTaskRequest.newBuilder()
            .setType(type)
            .setTaskExecution(taskExecutionProtoMapper.toProto(taskExecution))
            .build();

        TaskResponseObserver taskResponseObserver = new TaskResponseObserver(
            objectMapper, taskExecution.getJobId(), taskExecution.getId());

        TaskHandlerRemoteServiceStub stub = getStub(type);

        stub.handle(handleTaskRequest, taskResponseObserver);

        return taskResponseObserver.getResult();
    }

    private Channel getChannel(String type) {
        String componentName = StringUtils.substringBefore(type, "/");

        List<ServiceInstance> serviceInstances = discoveryClient.getInstances(WORKER_APP)
            .stream()
            .filter(serviceInstance -> {
                Optional<ServiceInstance> offeringServiceInstance = WorkerDiscoveryUtils.fetchServiceInstance(
                    List.of(serviceInstance), componentName);

                return offeringServiceInstance.isPresent();
            })
            .toList();

        if (serviceInstances.isEmpty()) {
            return grpcChannels.getChannel(WORKER_APP);
        }

        return grpcChannels.getChannel(
            serviceInstances.get(Math.floorMod(nextInstanceIndex.getAndIncrement(), serviceInstances.size())));
    }

    private TaskHandlerRemoteServiceStub getStub(String type) {
        TaskHandlerRemoteServiceStub stub = TaskHandlerRemoteServiceGrpc.newStub(getChannel(type));

        if (executionDeadline == null) {
            return stub;
        }

        return stub.withDeadlineAfter(executionDeadline.toMillis(), TimeUnit.MILLISECONDS);
    }
}
