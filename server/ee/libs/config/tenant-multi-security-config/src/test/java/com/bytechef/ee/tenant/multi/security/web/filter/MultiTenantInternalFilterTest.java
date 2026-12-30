/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security.web.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class MultiTenantInternalFilterTest {

    private final MultiTenantInternalFilter multiTenantInternalFilter = new MultiTenantInternalFilter();

    @Test
    void testAnonymousApprovalFormRequestPassesWithoutASessionTenant() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(
            "GET", "/api/platform/internal/approval-form/v1.1792298229.payload.signature");

        AtomicReference<String> tenantId = new AtomicReference<>();

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

        assertThat(tenantId.get()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testApprovalFormRequestRunsAsTheSessionTenant() throws Exception {
        for (String path : List.of("", "/responses")) {
            MockHttpServletRequest request = new MockHttpServletRequest(
                "POST", "/api/platform/internal/approval-form/v1.1792298229.payload.signature" + path);

            request.getSession()
                .setAttribute(TenantConstants.CURRENT_TENANT_ID, "000042");

            AtomicReference<String> tenantId = new AtomicReference<>();

            multiTenantInternalFilter.doFilter(
                request, new MockHttpServletResponse(),
                (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

            assertThat(tenantId.get()).isEqualTo("000042");
        }
    }

    @Test
    void testAnonymousTriggerFormRequestPassesWithoutASessionTenant() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(
            "GET", "/api/automation/internal/trigger-form/MDAwMDAzOjA6MTA1MDp1dWlkOnRyaWdnZXJfMQ==");

        AtomicReference<String> tenantId = new AtomicReference<>();

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

        assertThat(tenantId.get()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testIconRequestRunsAsTheSessionTenant() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/icons/acme.svg");

        request.getSession()
            .setAttribute(TenantConstants.CURRENT_TENANT_ID, "000042");

        AtomicReference<String> tenantId = new AtomicReference<>();

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

        assertThat(tenantId.get()).isEqualTo("000042");
    }

    @Test
    void testAnonymousIconRequestPassesAsTheDefaultTenantWithoutCreatingASession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/icons/acme.svg");

        AtomicReference<String> tenantId = new AtomicReference<>();

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

        assertThat(tenantId.get()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testOtherInternalRequestWithoutASessionTenantIsStillRejected() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/platform/internal/approval-tasks");

        assertThatThrownBy(() -> multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(), (servletRequest, servletResponse) -> {}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Tenant ID is not set in the session");
    }

    @Test
    void testGraphQlRequestWithABearerTokenPassesWithoutASessionTenant() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");

        request.addHeader("Authorization", "Bearer token");

        AtomicReference<Boolean> passed = new AtomicReference<>(false);

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(), (servletRequest, servletResponse) -> passed.set(true));

        assertThat(passed.get()).isTrue();
    }

    @Test
    void testGraphQlRequestWithoutABearerTokenRequiresASessionTenant() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");

        assertThatThrownBy(() -> multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(), (servletRequest, servletResponse) -> {}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Tenant ID is not set in the session");
    }

    @Test
    void testGraphQlRequestWithoutABearerTokenRunsAsTheSessionTenant() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");

        request.getSession()
            .setAttribute(TenantConstants.CURRENT_TENANT_ID, "000042");

        AtomicReference<String> tenantId = new AtomicReference<>();

        multiTenantInternalFilter.doFilter(
            request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> tenantId.set(TenantContext.getCurrentTenantId()));

        assertThat(tenantId.get()).isEqualTo("000042");
    }
}
