/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.listener;

import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectionCredentialsInvalidatedRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionEventRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.connection.event.ConnectionCredentialsInvalidatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells configuration-app, which owns the trigger subscriptions, that the credentials of a connection are invalid, so
 * that it disables the subscriptions that use the connection.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTriggerSubscriptionConnectionEventListener {

    private static final String CONFIGURATION_APP = "configuration-app";

    private static final Logger log = LoggerFactory.getLogger(RemoteTriggerSubscriptionConnectionEventListener.class);

    private final GrpcChannels grpcChannels;

    public RemoteTriggerSubscriptionConnectionEventListener(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onConnectionCredentialsInvalidated(ConnectionCredentialsInvalidatedEvent event) {
        try {
            TriggerSubscriptionEventRemoteServiceGrpc
                .newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
                .recordConnectionCredentialsInvalidated(
                    ConnectionCredentialsInvalidatedRequest.newBuilder()
                        .setConnectionId(event.connectionId())
                        .build());
        } catch (RuntimeException exception) {
            log.error(
                "Could not tell {} that the credentials of connection id={} are invalid", CONFIGURATION_APP,
                event.connectionId(), exception);
        }
    }
}
