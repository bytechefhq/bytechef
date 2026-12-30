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

package com.bytechef.security.web.filter;

import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.TenantIdValidator;
import com.bytechef.tenant.constant.TenantConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ends the session of a user who was deactivated or deleted after signing in. The state is read from the database on
 * every request that carries a signed-in session.
 *
 * @author Ivica Cardic
 */
public class DeactivatedUserFilter extends OncePerRequestFilter {

    private final LogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final ObjectProvider<UserService> userServiceProvider;

    @SuppressFBWarnings("EI")
    public DeactivatedUserFilter(ObjectProvider<UserService> userServiceProvider) {
        this.userServiceProvider = userServiceProvider;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        Authentication authentication = fetchSessionAuthentication(request);

        if (authentication == null || isUserActivated(request, authentication)) {
            filterChain.doFilter(request, response);

            return;
        }

        logoutHandler.logout(request, response, authentication);

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    }

    private static @Nullable Authentication fetchSessionAuthentication(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        if (session == null) {
            return null;
        }

        Object attribute = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);

        if (!(attribute instanceof SecurityContext securityContext)) {
            return null;
        }

        Authentication authentication = securityContext.getAuthentication();

        if (authentication == null || !authentication.isAuthenticated() ||
            authentication instanceof AnonymousAuthenticationToken || isSystemAdministrator(authentication)) {

            return null;
        }

        return authentication;
    }

    private static String getTenantId(HttpServletRequest request, Authentication authentication) {
        if (authentication.getPrincipal() instanceof TenantPrincipal tenantPrincipal) {
            return tenantPrincipal.getTenantId();
        }

        HttpSession session = request.getSession(false);

        if (session != null && session.getAttribute(TenantConstants.CURRENT_TENANT_ID) instanceof String tenantId &&
            TenantIdValidator.isValid(tenantId)) {

            return tenantId;
        }

        return TenantContext.getCurrentTenantId();
    }

    private static boolean isSystemAdministrator(Authentication authentication) {
        return authentication.getAuthorities()
            .stream()
            .anyMatch(authority -> AuthorityConstants.SYSTEM_ADMIN.equals(authority.getAuthority()));
    }

    private boolean isUserActivated(HttpServletRequest request, Authentication authentication) {
        UserService userService = userServiceProvider.getObject();

        return TenantContext.callWithTenantId(
            getTenantId(request, authentication), () -> userService.isUserActivated(authentication.getName()));
    }
}
