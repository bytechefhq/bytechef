/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.web.filter;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.Optional;
import org.apache.commons.validator.routines.EmailValidator;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filter that blocks password-based login for users whose email domain has an enforced SSO identity provider. Only
 * intercepts {@code POST /api/authentication} (the form login endpoint).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SsoEnforcementFilter extends OncePerRequestFilter {

    private static final EmailValidator EMAIL_VALIDATOR = EmailValidator.getInstance();

    private final IdentityProviderService identityProviderService;
    private final SsoTenants ssoTenants;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SsoEnforcementFilter(
        IdentityProviderService identityProviderService, TenantService tenantService, UserService userService) {

        this.identityProviderService = identityProviderService;
        this.ssoTenants = new SsoTenants(tenantService);
        this.userService = userService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        if ("POST".equalsIgnoreCase(request.getMethod()) && "/api/authentication".equals(request.getRequestURI())) {
            String username = request.getParameter("username");

            if (username != null && isSsoEnforced(username.trim())) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.getWriter()
                    .write(
                        "{\"message\":\"Your organization requires SSO login. " +
                            "Please use the SSO button on the login page.\"}");

                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private Optional<String> fetchEmail(String username) {
        if (EMAIL_VALIDATOR.isValid(username)) {
            return Optional.of(username);
        }

        return userService.fetchUserByLogin(username.toLowerCase(Locale.ENGLISH))
            .map(User::getEmail);
    }

    private Optional<IdentityProvider> fetchIdentityProvider(String username) {
        return fetchEmail(username)
            .map(email -> email.substring(email.lastIndexOf('@') + 1))
            .flatMap(identityProviderService::fetchByDomain);
    }

    private boolean isSsoEnforced(String username) {
        return ssoTenants.fetchTenantIdByUsername(username)
            .flatMap(tenantId -> SsoTenants.callInTenant(tenantId, () -> fetchIdentityProvider(username)))
            .filter(IdentityProvider::isEnforced)
            .isPresent();
    }
}
