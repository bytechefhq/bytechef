/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.api.gateway.listener;

import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.ee.platform.user.remote.grpc.proto.ScimGroupsChangedRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserEventRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteScimGroupsChangedListener {

    private static final String CONFIGURATION_APP = "configuration-app";

    private static final Logger log = LoggerFactory.getLogger(RemoteScimGroupsChangedListener.class);

    private final GrpcChannels grpcChannels;

    public RemoteScimGroupsChangedListener(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Async("workerExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onScimGroupsChanged(ScimGroupsChangedEvent scimGroupsChangedEvent) {
        try {
            UserEventRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
                .recordScimGroupsChanged(
                    ScimGroupsChangedRequest.newBuilder()
                        .setDeleted(scimGroupsChangedEvent.deleted())
                        .setIdentityProviderId(scimGroupsChangedEvent.identityProviderId())
                        .build());
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Could not tell {} that the SCIM groups of identity provider {} changed", CONFIGURATION_APP,
                scimGroupsChangedEvent.identityProviderId(), runtimeException);
        }
    }
}
