/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.remote.grpc;

import com.bytechef.ee.platform.component.policy.remote.grpc.proto.ComponentPolicyRemoteServiceGrpc;
import com.bytechef.ee.platform.component.policy.remote.grpc.proto.GetDisabledComponentNamesResponse;
import com.bytechef.ee.platform.component.policy.remote.grpc.proto.GetDisabledOperationKeysResponse;
import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentPolicyRemoteServiceGrpcServer
    extends ComponentPolicyRemoteServiceGrpc.ComponentPolicyRemoteServiceImplBase {

    private final ComponentPolicyService componentPolicyService;

    @SuppressFBWarnings("EI")
    public ComponentPolicyRemoteServiceGrpcServer(
        ComponentPolicyService componentPolicyService) {

        this.componentPolicyService = componentPolicyService;
    }

    @Override
    public void getDisabledComponentNames(
        Empty request, StreamObserver<GetDisabledComponentNamesResponse> responseObserver) {

        responseObserver.onNext(
            GetDisabledComponentNamesResponse.newBuilder()
                .addAllValues(componentPolicyService.getDisabledComponentNames())
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getDisabledOperationKeys(
        Empty request, StreamObserver<GetDisabledOperationKeysResponse> responseObserver) {

        responseObserver.onNext(
            GetDisabledOperationKeysResponse.newBuilder()
                .addAllValues(componentPolicyService.getDisabledOperationKeys())
                .build());
        responseObserver.onCompleted();
    }
}
