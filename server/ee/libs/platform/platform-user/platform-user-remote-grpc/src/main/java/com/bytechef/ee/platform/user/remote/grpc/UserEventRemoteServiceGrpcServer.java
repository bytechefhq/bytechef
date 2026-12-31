/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.remote.grpc;

import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.ee.platform.user.remote.grpc.proto.ScimGroupsChangedRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.ScimGroupsChangedResponse;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingRequest;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserDeletingResponse;
import com.bytechef.ee.platform.user.remote.grpc.proto.UserEventRemoteServiceGrpc;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UserEventRemoteServiceGrpcServer extends UserEventRemoteServiceGrpc.UserEventRemoteServiceImplBase {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final TransactionOperations transactionOperations;

    @SuppressFBWarnings("EI")
    public UserEventRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher, TransactionOperations transactionOperations) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.transactionOperations = transactionOperations;
    }

    @Override
    public void recordScimGroupsChanged(
        ScimGroupsChangedRequest request, StreamObserver<ScimGroupsChangedResponse> responseObserver) {

        applicationEventPublisher.publishEvent(
            new ScimGroupsChangedEvent(request.getIdentityProviderId(), request.getDeleted()));

        responseObserver.onNext(ScimGroupsChangedResponse.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void recordUserDeleting(
        UserDeletingRequest request, StreamObserver<UserDeletingResponse> responseObserver) {

        transactionOperations.executeWithoutResult(
            transactionStatus -> applicationEventPublisher.publishEvent(new UserDeletingEvent(request.getUserId())));

        responseObserver.onNext(UserDeletingResponse.getDefaultInstance());
        responseObserver.onCompleted();
    }
}
