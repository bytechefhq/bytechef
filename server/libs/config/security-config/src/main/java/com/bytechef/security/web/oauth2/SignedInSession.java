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

package com.bytechef.security.web.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @author Ivica Cardic
 */
public final class SignedInSession {

    private SignedInSession() {
    }

    public static void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        if (session != null) {
            session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        }
    }

    public static boolean isKeptAfterFailure(HttpServletRequest request) {
        return isSocialRequest(request) && isSignedIn(request.getSession(false));
    }

    private static boolean isSignedIn(@Nullable HttpSession session) {
        if (session == null ||
            !(session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) instanceof SecurityContext context)) {

            return false;
        }

        Authentication authentication = context.getAuthentication();

        return authentication != null && authentication.isAuthenticated() &&
            !(authentication instanceof AnonymousAuthenticationToken);
    }

    private static boolean isSocialRequest(HttpServletRequest request) {
        String requestUri = request.getRequestURI();

        return requestUri != null && SocialRegistrationAuthorizationRequestResolver.isSocialRegistrationId(
            requestUri.substring(requestUri.lastIndexOf('/') + 1));
    }
}
