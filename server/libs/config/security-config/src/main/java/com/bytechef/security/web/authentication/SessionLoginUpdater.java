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

package com.bytechef.security.web.authentication;

import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Collection;
import java.util.Objects;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * Keeps the session of the current user signed in after the user's login has changed.
 *
 * @author Ivica Cardic
 */
public final class SessionLoginUpdater {

    private SessionLoginUpdater() {
    }

    public static void updateLogin(HttpServletRequest request, HttpServletResponse response, String login) {
        HttpSession session = request.getSession(false);

        if (session == null) {
            return;
        }

        Object attribute = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);

        if (!(attribute instanceof SecurityContext sessionSecurityContext)) {
            return;
        }

        Authentication authentication = sessionSecurityContext.getAuthentication();

        if (authentication == null || !authentication.isAuthenticated() || !isCurrentUser(authentication) ||
            Objects.equals(authentication.getName(), login)) {

            return;
        }

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(createAuthentication(authentication, login));

        SecurityContextHolder.setContext(securityContext);

        new HttpSessionSecurityContextRepository().saveContext(securityContext, request, response);
    }

    private static Authentication createAuthentication(Authentication authentication, String login) {
        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();

        User user = authentication.getPrincipal() instanceof TenantPrincipal tenantPrincipal
            ? new TenantUser(login, "", authorities, tenantPrincipal.getTenantId()) : new User(login, "", authorities);

        UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken =
            UsernamePasswordAuthenticationToken.authenticated(user, null, authorities);

        usernamePasswordAuthenticationToken.setDetails(authentication.getDetails());

        return usernamePasswordAuthenticationToken;
    }

    private static boolean isCurrentUser(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication currentAuthentication = securityContext.getAuthentication();

        return currentAuthentication != null &&
            Objects.equals(currentAuthentication.getName(), authentication.getName());
    }
}
