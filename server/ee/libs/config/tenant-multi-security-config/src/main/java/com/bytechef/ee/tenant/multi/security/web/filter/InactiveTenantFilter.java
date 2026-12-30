/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.security.web.filter;

import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ends the session of a tenant whose deletion was requested. The request goes on without a user, so Spring Security
 * answers 401 where a user is needed and the sign-in page still loads. A filter refused for such a tenant, such as API
 * key authentication, is answered with 401 as well. It runs before Spring Security, whose filters already read the
 * tenant's data.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class InactiveTenantFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(InactiveTenantFilter.class);

    private final ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider;

    @SuppressFBWarnings("EI")
    public InactiveTenantFilter(ObjectProvider<TenantDeletionService> tenantDeletionServiceProvider) {
        this.tenantDeletionServiceProvider = tenantDeletionServiceProvider;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        HttpSession session = request.getSession(false);

        if (session != null && session.getAttribute(TenantConstants.CURRENT_TENANT_ID) instanceof String tenantId &&
            isInactive(tenantId)) {

            log.debug("Ended a session of inactive tenant {}", tenantId);

            session.invalidate();
        }

        try {
            filterChain.doFilter(request, response);
        } catch (RuntimeException | ServletException exception) {
            if (!InactiveTenantException.isCauseOf(exception) || response.isCommitted()) {
                throw exception;
            }

            log.debug("Refused a request for an inactive tenant: {}", exception.getMessage());

            response.reset();
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
        }
    }

    private boolean isInactive(String tenantId) {
        TenantDeletionService tenantDeletionService = tenantDeletionServiceProvider.getIfAvailable();

        return tenantDeletionService != null && tenantDeletionService.isInactive(tenantId);
    }
}
