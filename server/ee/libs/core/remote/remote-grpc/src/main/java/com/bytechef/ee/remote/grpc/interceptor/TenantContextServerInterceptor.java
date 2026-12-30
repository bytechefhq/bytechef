/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.remote.grpc.interceptor;

import com.bytechef.tenant.TenantContext;
import io.grpc.ForwardingServerCallListener;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import org.apache.commons.lang3.StringUtils;

/**
 * @version ee
 */
public class TenantContextServerInterceptor implements ServerInterceptor {

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
        ServerCall<ReqT, RespT> serverCall, Metadata metadata, ServerCallHandler<ReqT, RespT> serverCallHandler) {

        return new TenantBindingListener<>(
            serverCallHandler.startCall(serverCall, metadata), metadata.get(GrpcMetadataKeys.TENANT_ID));
    }

    private static final class TenantBindingListener<ReqT>
        extends ForwardingServerCallListener.SimpleForwardingServerCallListener<ReqT> {

        private final String tenantId;

        private TenantBindingListener(ServerCall.Listener<ReqT> delegate, String tenantId) {
            super(delegate);

            this.tenantId = tenantId;
        }

        @Override
        public void onHalfClose() {
            runInTenant(super::onHalfClose);
        }

        @Override
        public void onMessage(ReqT message) {
            runInTenant(() -> super.onMessage(message));
        }

        private void runInTenant(Runnable runnable) {
            if (StringUtils.isBlank(tenantId)) {
                runnable.run();

                return;
            }

            TenantContext.setCurrentTenantId(tenantId);

            try {
                runnable.run();
            } finally {
                TenantContext.resetCurrentTenantId();
            }
        }
    }
}
