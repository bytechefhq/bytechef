/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.remote.grpc.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.remote.grpc.EchoService;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.tenant.TenantContext;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 */
class TenantContextServerInterceptorTest {

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testTenantIsBoundOnServer() throws Exception {
        try (InProcessGrpc inProcessGrpc = start()) {
            String tenantId = TenantContext.callWithTenantId(
                "000002", () -> EchoService.echoTenant(inProcessGrpc.channel()));

            assertThat(tenantId).isEqualTo("000002");
            assertThat(inProcessGrpc.serverExecutorService()
                .submit(TenantContext::getCurrentTenantId)
                .get()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        }
    }

    @Test
    void testNoTenantLeavesContextUnset() throws Exception {
        try (InProcessGrpc inProcessGrpc = start()) {
            assertThat(EchoService.echoTenant(inProcessGrpc.channel())).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTenantIsBoundWhileAMessageIsHandled() {
        ServerCall<String, String> serverCall = mock(ServerCall.class);
        ServerCallHandler<String, String> serverCallHandler = mock(ServerCallHandler.class);
        List<String> tenantIds = new ArrayList<>();

        when(serverCallHandler.startCall(any(), any())).thenReturn(new ServerCall.Listener<>() {

            @Override
            public void onMessage(String message) {
                tenantIds.add(TenantContext.getCurrentTenantId());
            }
        });

        Metadata metadata = new Metadata();

        metadata.put(GrpcMetadataKeys.TENANT_ID, "000002");

        TenantContextServerInterceptor tenantContextServerInterceptor = new TenantContextServerInterceptor();

        ServerCall.Listener<String> listener = tenantContextServerInterceptor.interceptCall(
            serverCall, metadata, serverCallHandler);

        listener.onMessage("message");

        assertThat(tenantIds).containsExactly("000002");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);

        ServerCall.Listener<String> listenerWithoutATenant = tenantContextServerInterceptor.interceptCall(
            serverCall, new Metadata(), serverCallHandler);

        listenerWithoutATenant.onMessage("message");

        assertThat(tenantIds).containsExactly("000002", TenantContext.DEFAULT_TENANT_ID);
    }

    private static InProcessGrpc start() throws Exception {
        return new InProcessGrpc(
            new EchoService(), List.of(new TenantContextServerInterceptor()),
            List.of(new TenantContextClientInterceptor()));
    }
}
