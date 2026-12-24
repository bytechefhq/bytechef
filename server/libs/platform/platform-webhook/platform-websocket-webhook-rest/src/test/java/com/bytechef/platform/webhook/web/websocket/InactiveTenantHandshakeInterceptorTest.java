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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantDeletionService;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.socket.WebSocketHandler;

/**
 * @author Ivica Cardic
 */
class InactiveTenantHandshakeInterceptorTest {

    private final MockHttpServletResponse httpServletResponse = new MockHttpServletResponse();
    private final TenantDeletionService tenantDeletionService = mock(TenantDeletionService.class);

    private InactiveTenantHandshakeInterceptor inactiveTenantHandshakeInterceptor;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("tenantDeletionService", tenantDeletionService);

        inactiveTenantHandshakeInterceptor = new InactiveTenantHandshakeInterceptor(
            beanFactory.getBeanProvider(TenantDeletionService.class));

        when(tenantDeletionService.isInactive("000001")).thenReturn(true);
    }

    @Test
    void testBeforeHandshakeAnswersGoneForInactiveTenant() {
        assertThat(beforeHandshake(createWorkflowExecutionId("000001"))).isFalse();
        assertThat(httpServletResponse.getStatus()).isEqualTo(410);
    }

    @Test
    void testBeforeHandshakeAllowsActiveTenant() {
        assertThat(beforeHandshake(createWorkflowExecutionId("000002"))).isTrue();
    }

    @Test
    void testBeforeHandshakeLeavesInvalidIdToHandler() {
        assertThat(beforeHandshake("invalid")).isTrue();
    }

    private boolean beforeHandshake(String id) {
        MockHttpServletRequest httpServletRequest = new MockHttpServletRequest("GET", "/webhooks/" + id + "/wss");

        return inactiveTenantHandshakeInterceptor.beforeHandshake(
            new ServletServerHttpRequest(httpServletRequest), new ServletServerHttpResponse(httpServletResponse),
            mock(WebSocketHandler.class), Map.of());
    }

    private static String createWorkflowExecutionId(String tenantId) {
        return TenantContext.callWithTenantId(
            tenantId, () -> String.valueOf(WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "uuid", "trigger")));
    }
}
