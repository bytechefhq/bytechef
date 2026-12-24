/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.websocket;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.service.TenantDeletionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * Answers 410 to a WebSocket handshake for a tenant whose deletion was requested or carried out.
 *
 * @author Ivica Cardic
 */
@Component
class InactiveTenantHandshakeInterceptor implements HandshakeInterceptor {

    private final ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider;

    @SuppressFBWarnings("EI")
    InactiveTenantHandshakeInterceptor(ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider) {
        this.tenantDeletionServiceProvider = tenantDeletionServiceProvider;
    }

    @Override
    public boolean beforeHandshake(
        ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler webSocketHandler,
        Map<String, Object> attributes) {

        TenantDeletionService tenantDeletionService = tenantDeletionServiceProvider.getIfAvailable();

        if (tenantDeletionService == null || !tenantDeletionService.isInactive(getTenantId(request.getURI()))) {
            return true;
        }

        response.setStatusCode(HttpStatus.GONE);

        return false;
    }

    @Override
    public void afterHandshake(
        ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler webSocketHandler,
        @Nullable Exception exception) {
    }

    /**
     * Returns {@code null} for an id that cannot be parsed, which the handler reports.
     */
    private static @Nullable String getTenantId(URI uri) {
        String[] pathSegments = uri.getPath()
            .split("/");

        try {
            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.parse(pathSegments[pathSegments.length - 2]);

            return workflowExecutionId.getTenantId();
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
