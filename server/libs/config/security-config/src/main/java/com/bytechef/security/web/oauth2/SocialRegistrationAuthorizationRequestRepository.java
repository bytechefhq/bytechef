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
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * @author Ivica Cardic
 */
public class SocialRegistrationAuthorizationRequestRepository
    implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private final AuthorizationRequestRepository<OAuth2AuthorizationRequest> authorizationRequestRepository =
        new HttpSessionOAuth2AuthorizationRequestRepository();

    @Override
    public @Nullable OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return authorizationRequestRepository.loadAuthorizationRequest(request);
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest removeAuthorizationRequest(
        HttpServletRequest request, HttpServletResponse response) {

        OAuth2AuthorizationRequest authorizationRequest = authorizationRequestRepository.removeAuthorizationRequest(
            request, response);

        if (authorizationRequest != null) {
            request.setAttribute(
                SocialRegistrationAuthorizationRequestResolver.REGISTRATION_ATTRIBUTE,
                authorizationRequest.getAttribute(
                    SocialRegistrationAuthorizationRequestResolver.REGISTRATION_ATTRIBUTE));

            SocialAccountLink.LinkRequest linkRequest = authorizationRequest.getAttribute(
                SocialAccountLink.LINK_ATTRIBUTE);

            if (linkRequest != null) {
                SocialAccountLink.start(request, linkRequest);
            }
        }

        return authorizationRequest;
    }

    @Override
    public void saveAuthorizationRequest(
        @Nullable OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request,
        HttpServletResponse response) {

        authorizationRequestRepository.saveAuthorizationRequest(authorizationRequest, request, response);
    }

    static boolean isRegistration() {
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();

        return requestAttributes != null && Boolean.TRUE.equals(
            requestAttributes.getAttribute(
                SocialRegistrationAuthorizationRequestResolver.REGISTRATION_ATTRIBUTE,
                RequestAttributes.SCOPE_REQUEST));
    }
}
