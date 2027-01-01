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

import com.bytechef.security.web.authentication.SessionTenantUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * @author Ivica Cardic
 */
public final class SocialAccountLink {

    static final String LINK_ATTRIBUTE = SocialAccountLink.class.getName() + ".link";

    private static final String AUTHENTICATION_ATTRIBUTE = SocialAccountLink.class.getName() + ".authentication";
    private static final String PERMISSION_ATTRIBUTE = SocialAccountLink.class.getName() + ".permission";
    private static final Duration PERMISSION_TIME_TO_LIVE = Duration.ofMinutes(1);
    private static final String REDIRECT_URL = "/oauth2/redirect?link=";

    private SocialAccountLink() {
    }

    public static boolean complete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!(request.getAttribute(AUTHENTICATION_ATTRIBUTE) instanceof Authentication authentication)) {
            return false;
        }

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        new HttpSessionSecurityContextRepository().saveContext(securityContext, request, response);

        response.sendRedirect(REDIRECT_URL + "linked");

        return true;
    }

    public static boolean isRequested(HttpServletRequest request) {
        return request.getAttribute(LINK_ATTRIBUTE) != null;
    }

    public static void permit(HttpServletRequest request, String authProvider) {
        permit(request, authProvider, PERMISSION_TIME_TO_LIVE);
    }

    static void permit(HttpServletRequest request, String authProvider, Duration timeToLive) {
        HttpSession session = request.getSession();

        session.setAttribute(
            PERMISSION_ATTRIBUTE, new Permission(authProvider, Instant.now()
                .plus(timeToLive)));
    }

    static LinkRequest createLinkRequest(HttpServletRequest request, String registrationId) {
        return new LinkRequest(
            consumePermission(request, registrationId) ? fetchSignedInUser(request).orElse(null) : null);
    }

    static String getFailureRedirectUrl(@Nullable String reason) {
        return REDIRECT_URL + (reason == null ? "failed" : reason);
    }

    static boolean isRequested() {
        return fetchRequest().filter(SocialAccountLink::isRequested)
            .isPresent();
    }

    static SignedInUser getSignedInUser() {
        return fetchRequest()
            .filter(request -> request.getAttribute(AUTHENTICATION_ATTRIBUTE) != null)
            .map(request -> (LinkRequest) request.getAttribute(LINK_ATTRIBUTE))
            .map(LinkRequest::signedInUser)
            .orElseThrow(() -> new OAuth2AuthenticationException(
                new OAuth2Error(SocialLoginErrorCode.LINK_EXPIRED.getCode()),
                "The link was not requested by the signed-in user"));
    }

    static void markRequested(HttpServletRequest request) {
        request.setAttribute(LINK_ATTRIBUTE, new LinkRequest(null));
    }

    static void start(HttpServletRequest request, LinkRequest linkRequest) {
        request.setAttribute(LINK_ATTRIBUTE, linkRequest);

        SignedInUser signedInUser = linkRequest.signedInUser();

        if (signedInUser != null && signedInUser.equals(fetchSignedInUser(request).orElse(null))) {
            request.setAttribute(AUTHENTICATION_ATTRIBUTE, getAuthentication());
        }
    }

    private static boolean consumePermission(HttpServletRequest request, String registrationId) {
        HttpSession session = request.getSession(false);

        if (session == null || !(session.getAttribute(PERMISSION_ATTRIBUTE) instanceof Permission permission)) {
            return false;
        }

        session.removeAttribute(PERMISSION_ATTRIBUTE);

        return registrationId.equalsIgnoreCase(permission.authProvider()) && Instant.now()
            .isBefore(permission.expiresAt());
    }

    private static Optional<HttpServletRequest> fetchRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servletRequestAttributes
            ? Optional.of(servletRequestAttributes.getRequest()) : Optional.empty();
    }

    private static Optional<SignedInUser> fetchSignedInUser(HttpServletRequest request) {
        Authentication authentication = getAuthentication();

        if (authentication == null || !authentication.isAuthenticated() ||
            authentication instanceof AnonymousAuthenticationToken) {

            return Optional.empty();
        }

        return Optional.of(
            new SignedInUser(authentication.getName(), SessionTenantUtils.getTenantId(request, authentication)));
    }

    private static @Nullable Authentication getAuthentication() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        return securityContext.getAuthentication();
    }

    record LinkRequest(@Nullable SignedInUser signedInUser) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;
    }

    record SignedInUser(String login, String tenantId) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;
    }

    private record Permission(String authProvider, Instant expiresAt) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;
    }
}
