/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.task.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionEventRemoteServiceGrpcServer;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.grpc.StatusRuntimeException;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteTriggerSubscriptionDeliveryTaskHandlerClientTest {

    private static final Map<String, Object> PARAMETERS = Map.of(
        "output", Map.of("build", Map.of("number", 5), "name", "job"), "subscriptionId", 9);

    private final List<TaskExecution> taskExecutions = new CopyOnWriteArrayList<>();

    private volatile boolean subscriptionEnabling;
    private InProcessGrpc inProcessGrpc;
    private RemoteTriggerSubscriptionDeliveryTaskHandlerClient remoteTriggerSubscriptionDeliveryTaskHandlerClient;

    @BeforeEach
    void beforeEach() throws IOException {
        JsonMapper jsonMapper = new JsonMapper();

        inProcessGrpc = new InProcessGrpc(
            new TriggerSubscriptionEventRemoteServiceGrpcServer(
                event -> {}, this::handleTask, new TriggerSubscriptionProtoMapper(jsonMapper)),
            List.of(), List.of());

        remoteTriggerSubscriptionDeliveryTaskHandlerClient = new RemoteTriggerSubscriptionDeliveryTaskHandlerClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), jsonMapper);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testHandle() {
        assertThat(remoteTriggerSubscriptionDeliveryTaskHandlerClient.handle(createTaskExecution())).isNull();

        assertThat(taskExecutions).hasSize(1);

        TaskExecution taskExecution = taskExecutions.getFirst();

        assertThat(taskExecution.getJobId()).isEqualTo(4L);
        assertThat(taskExecution.getParameters()).isEqualTo(PARAMETERS);
    }

    @Test
    void testHandleFailsWhileTheSubscriptionIsBeingEnabled() {
        subscriptionEnabling = true;

        assertThatThrownBy(() -> remoteTriggerSubscriptionDeliveryTaskHandlerClient.handle(createTaskExecution()))
            .isInstanceOf(StatusRuntimeException.class);
    }

    private static TaskExecution createTaskExecution() {
        return TaskExecution.builder()
            .jobId(4L)
            .workflowTask(
                new WorkflowTask(
                    Map.of(
                        "name", "deliver_1", "parameters", PARAMETERS, "type", "triggerSubscription/v1/deliver")))
            .build();
    }

    private Object handleTask(TaskExecution taskExecution) {
        if (subscriptionEnabling) {
            throw new IllegalStateException("Trigger subscription is being enabled");
        }

        taskExecutions.add(taskExecution);

        return true;
    }
}
