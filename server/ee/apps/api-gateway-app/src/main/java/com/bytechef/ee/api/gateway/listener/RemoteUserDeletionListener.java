/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.api.gateway.listener;

import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserEventRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.user.event.UserDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUserDeletionListener {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteUserDeletionListener(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @EventListener
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        UserEventRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
            .recordUserDeleting(
                UserDeletingRequest.newBuilder()
                    .setUserId(userDeletingEvent.userId())
                    .build());
    }
}
