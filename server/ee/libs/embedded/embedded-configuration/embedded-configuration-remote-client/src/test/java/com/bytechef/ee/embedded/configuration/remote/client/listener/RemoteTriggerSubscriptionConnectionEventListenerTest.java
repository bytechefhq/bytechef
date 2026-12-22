/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionEventRemoteServiceGrpcServer;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.connection.event.ConnectionCredentialsInvalidatedEvent;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteTriggerSubscriptionConnectionEventListenerTest {

    private final List<Object> events = new CopyOnWriteArrayList<>();

    private InProcessGrpc inProcessGrpc;
    private RemoteTriggerSubscriptionConnectionEventListener remoteTriggerSubscriptionConnectionEventListener;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new TriggerSubscriptionEventRemoteServiceGrpcServer(
                events::add, taskExecution -> null, new TriggerSubscriptionProtoMapper(new JsonMapper())),
            List.of(), List.of());

        remoteTriggerSubscriptionConnectionEventListener = new RemoteTriggerSubscriptionConnectionEventListener(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testOnConnectionCredentialsInvalidated() {
        remoteTriggerSubscriptionConnectionEventListener.onConnectionCredentialsInvalidated(
            new ConnectionCredentialsInvalidatedEvent(7L));

        assertThat(events).containsExactly(new ConnectionCredentialsInvalidatedEvent(7L));
    }

    @Test
    void testOnConnectionCredentialsInvalidatedWhenConfigurationAppIsUnavailable() {
        inProcessGrpc.close();

        assertThatCode(
            () -> remoteTriggerSubscriptionConnectionEventListener.onConnectionCredentialsInvalidated(
                new ConnectionCredentialsInvalidatedEvent(7L))).doesNotThrowAnyException();
    }
}
