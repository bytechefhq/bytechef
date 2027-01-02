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

import com.bytechef.platform.security.web.config.OAuth2LoginCustomizer;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.NoneNestedConditions;
import org.springframework.context.annotation.Conditional;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@Conditional(SocialOAuth2LoginCustomizer.CompanySsoDisabledCondition.class)
@ConditionalOnProperty(prefix = "bytechef.security.social-login", name = "enabled", havingValue = "true")
@ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
public class SocialOAuth2LoginCustomizer implements OAuth2LoginCustomizer {

    private final ClientRegistrationRepository clientRegistrationRepository;
    private final CustomOAuth2UserService customOAuth2UserService;
    private final SocialOidcUserService socialOidcUserService;
    private final RememberMeServices rememberMeServices;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public SocialOAuth2LoginCustomizer(
        ClientRegistrationRepository clientRegistrationRepository, CustomOAuth2UserService customOAuth2UserService,
        SocialOidcUserService socialOidcUserService, RememberMeServices rememberMeServices,
        TenantService tenantService) {

        this.clientRegistrationRepository = clientRegistrationRepository;
        this.customOAuth2UserService = customOAuth2UserService;
        this.socialOidcUserService = socialOidcUserService;
        this.rememberMeServices = rememberMeServices;
        this.tenantService = tenantService;
    }

    @Override
    public void customize(HttpSecurity http) throws Exception {
        http.oauth2Login(oauth2 -> oauth2
            .authorizationEndpoint(endpoint -> endpoint
                .authorizationRequestRepository(new SocialRegistrationAuthorizationRequestRepository())
                .authorizationRequestResolver(
                    new SocialRegistrationAuthorizationRequestResolver(clientRegistrationRepository)))
            .userInfoEndpoint(endpoint -> endpoint
                .userService(customOAuth2UserService)
                .oidcUserService(socialOidcUserService))
            .successHandler(new OAuth2AuthenticationSuccessHandler(rememberMeServices, tenantService))
            .failureHandler(new OAuth2AuthenticationFailureHandler())
            .withObjectPostProcessor(new AuthorizationRequestFailureObjectPostProcessor()));
    }

    private static final class AuthorizationRequestFailureObjectPostProcessor
        implements ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter> {

        @Override
        public <O extends OAuth2AuthorizationRequestRedirectFilter> O postProcess(O authorizationRequestFilter) {
            authorizationRequestFilter.setAuthenticationFailureHandler(new OAuth2AuthenticationFailureHandler());

            return authorizationRequestFilter;
        }
    }

    static class CompanySsoDisabledCondition extends NoneNestedConditions {

        CompanySsoDisabledCondition() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnProperty(prefix = "bytechef", name = "edition", havingValue = "ee")
        @ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
        static class CompanySsoEnabled {
        }
    }
}
