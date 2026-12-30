/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security.web.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class InactiveTenantFilterTest {

    private static final String TENANT_ID = "000001";

    private final FilterChain filterChain = mock(FilterChain.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockHttpSession session = new MockHttpSession();
    private final TenantDeletionService tenantDeletionService = mock(TenantDeletionService.class);

    private InactiveTenantFilter inactiveTenantFilter;

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("tenantDeletionService", tenantDeletionService);

        inactiveTenantFilter = new InactiveTenantFilter(beanFactory.getBeanProvider(TenantDeletionService.class));

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, TENANT_ID);
    }

    @Test
    void testDoFilterEndsSessionOfInactiveTenant() throws ServletException, IOException {
        when(tenantDeletionService.isInactive(TENANT_ID)).thenReturn(true);

        request.setSession(session);

        inactiveTenantFilter.doFilter(request, response, filterChain);

        assertThat(session.isInvalid()).isTrue();

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testDoFilterKeepsSessionOfActiveTenant() throws ServletException, IOException {
        request.setSession(session);

        inactiveTenantFilter.doFilter(request, response, filterChain);

        assertThat(session.isInvalid()).isFalse();

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testDoFilterAnswersUnauthorizedWhenFilterIsRefused() throws ServletException, IOException {
        doThrow(new IllegalStateException(new InactiveTenantException(TENANT_ID))).when(filterChain)
            .doFilter(any(), any());

        inactiveTenantFilter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void testDoFilterRethrowsOtherFailures() throws ServletException, IOException {
        doThrow(new IllegalStateException("filter failed")).when(filterChain)
            .doFilter(any(), any());

        assertThatThrownBy(() -> inactiveTenantFilter.doFilter(request, response, filterChain))
            .hasMessage("filter failed");
    }
}
