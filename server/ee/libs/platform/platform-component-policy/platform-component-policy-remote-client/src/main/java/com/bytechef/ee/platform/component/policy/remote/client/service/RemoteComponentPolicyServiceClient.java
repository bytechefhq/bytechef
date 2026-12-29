/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.remote.client.service;

import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import com.bytechef.ee.platform.component.policy.remote.grpc.proto.ComponentPolicyRemoteServiceGrpc;
import com.bytechef.ee.platform.component.policy.remote.grpc.proto.GetDisabledComponentNamesResponse;
import com.bytechef.ee.platform.component.policy.remote.grpc.proto.GetDisabledOperationKeysResponse;
import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.google.protobuf.Empty;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteComponentPolicyServiceClient implements ComponentPolicyService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteComponentPolicyServiceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public Set<String> getDisabledComponentNames() {
        GetDisabledComponentNamesResponse response = getStub().getDisabledComponentNames(Empty.getDefaultInstance());

        return Set.copyOf(response.getValuesList());
    }

    @Override
    public ComponentPolicy updateComponentPolicy(String componentName, boolean enabled) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<String> getDisabledOperationKeys() {
        GetDisabledOperationKeysResponse response = getStub().getDisabledOperationKeys(Empty.getDefaultInstance());

        return Set.copyOf(response.getValuesList());
    }

    @Override
    public List<ComponentOperationPolicy> getComponentOperationPolicies(String componentName) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateComponentOperationPolicy(
        String componentName, ComponentOperationPolicy.OperationType operationType, String operationName,
        boolean enabled) {
        throw new UnsupportedOperationException();
    }

    private ComponentPolicyRemoteServiceGrpc.ComponentPolicyRemoteServiceBlockingStub getStub() {
        return ComponentPolicyRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
