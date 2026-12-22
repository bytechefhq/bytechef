/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.policy.remote.grpc.ComponentPolicyRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteComponentPolicyServiceClientTest {

    private final ComponentPolicyService componentPolicyService = mock(ComponentPolicyService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteComponentPolicyServiceClient remoteComponentPolicyServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ComponentPolicyRemoteServiceGrpcServer(componentPolicyService), List.of(), List.of());

        remoteComponentPolicyServiceClient = new RemoteComponentPolicyServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetDisabledComponentNames() {
        when(componentPolicyService.getDisabledComponentNames()).thenReturn(Set.of("slack", "mailchimp"));

        assertThat(remoteComponentPolicyServiceClient.getDisabledComponentNames())
            .containsExactlyInAnyOrder("mailchimp", "slack");
    }

    @Test
    void testGetDisabledOperationKeys() {
        when(componentPolicyService.getDisabledOperationKeys()).thenReturn(Set.of("slack#ACTION#sendMessage"));

        assertThat(remoteComponentPolicyServiceClient.getDisabledOperationKeys())
            .containsExactly("slack#ACTION#sendMessage");
    }
}
