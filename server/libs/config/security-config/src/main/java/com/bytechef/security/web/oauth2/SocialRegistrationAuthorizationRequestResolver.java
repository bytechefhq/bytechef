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
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;

/**
 * @author Ivica Cardic
 */
public class SocialRegistrationAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

    static final String REGISTRATION_ATTRIBUTE =
        SocialRegistrationAuthorizationRequestResolver.class.getName() + ".registration";

    private static final String LINK_PARAMETER = "link";
    private static final String REGISTRATION_PARAMETER = "registration";
    private static final Set<String> SOCIAL_REGISTRATION_IDS = Set.of("github", "google");

    private final OAuth2AuthorizationRequestResolver authorizationRequestResolver;

    public SocialRegistrationAuthorizationRequestResolver(ClientRegistrationRepository clientRegistrationRepository) {
        this.authorizationRequestResolver = new DefaultOAuth2AuthorizationRequestResolver(
            clientRegistrationRepository,
            OAuth2AuthorizationRequestRedirectFilter.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI);
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return markPurpose(request, resolve(request, () -> authorizationRequestResolver.resolve(request)));
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
        return markPurpose(
            request, resolve(request, () -> authorizationRequestResolver.resolve(request, clientRegistrationId)));
    }

    static boolean isSocialRegistrationId(@Nullable String registrationId) {
        return registrationId != null && SOCIAL_REGISTRATION_IDS.contains(registrationId);
    }

    private static boolean isLink(HttpServletRequest request) {
        return "true".equals(request.getParameter(LINK_PARAMETER));
    }

    private static @Nullable OAuth2AuthorizationRequest resolve(
        HttpServletRequest request, Supplier<@Nullable OAuth2AuthorizationRequest> authorizationRequestSupplier) {

        try {
            return authorizationRequestSupplier.get();
        } catch (RuntimeException runtimeException) {
            if (isLink(request)) {
                SocialAccountLink.markRequested(request);
            }

            throw runtimeException;
        }
    }

    private static @Nullable OAuth2AuthorizationRequest markPurpose(
        HttpServletRequest request, @Nullable OAuth2AuthorizationRequest authorizationRequest) {

        boolean link = isLink(request);
        boolean registration = "true".equals(request.getParameter(REGISTRATION_PARAMETER));

        if (authorizationRequest == null || !link && !registration) {
            return authorizationRequest;
        }

        String registrationId = authorizationRequest.getAttribute(OAuth2ParameterNames.REGISTRATION_ID);

        if (!isSocialRegistrationId(registrationId)) {
            return authorizationRequest;
        }

        return OAuth2AuthorizationRequest.from(authorizationRequest)
            .attributes(attributes -> {
                if (link) {
                    attributes.put(
                        SocialAccountLink.LINK_ATTRIBUTE,
                        SocialAccountLink.createLinkRequest(request, registrationId));
                } else {
                    attributes.put(REGISTRATION_ATTRIBUTE, true);
                }
            })
            .build();
    }
}
