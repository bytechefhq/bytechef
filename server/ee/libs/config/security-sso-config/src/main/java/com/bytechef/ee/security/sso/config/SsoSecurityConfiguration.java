/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import com.bytechef.cache.SharedCaches;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.security.sso.oauth2.CustomOidcUserService;
import com.bytechef.ee.security.sso.oauth2.SsoOAuth2AuthenticationFailureHandler;
import com.bytechef.ee.security.sso.oauth2.SsoOAuth2AuthenticationSuccessHandler;
import com.bytechef.ee.security.sso.saml2.DynamicRelyingPartyRegistrationRepository;
import com.bytechef.ee.security.sso.saml2.SharedCacheSaml2AuthenticationRequestRepository;
import com.bytechef.ee.security.sso.saml2.SsoSaml2AuthenticationFailureHandler;
import com.bytechef.ee.security.sso.saml2.SsoSaml2AuthenticationSuccessHandler;
import com.bytechef.ee.security.sso.web.configurer.SsoEnforcementHttpConfigurer;
import com.bytechef.ee.security.sso.web.filter.SsoEnforcementFilter;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.OAuth2LoginCustomizer;
import com.bytechef.platform.security.web.config.Saml2LoginCustomizer;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.oauth2.CustomOAuth2UserService;
import com.bytechef.security.web.oauth2.SocialRegistrationAuthorizationRequestRepository;
import com.bytechef.security.web.oauth2.SocialRegistrationAuthorizationRequestResolver;
import com.bytechef.tenant.service.TenantService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;
import org.springframework.security.saml2.provider.service.web.Saml2AuthenticationRequestRepository;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * SSO security configuration that provides SAML2 and OIDC SSO beans. Active when EE version is enabled and
 * {@code bytechef.security.sso.enabled=true}. Works in both single-tenant and multi-tenant modes.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
class SsoSecurityConfiguration {

    private static final Duration SAML2_AUTHENTICATION_REQUEST_TIME_TO_LIVE = Duration.ofMinutes(30);

    @Bean
    AuthorizeHttpRequestContributor saml2MetadataAuthorizeHttpRequestContributor() {
        return new AuthorizeHttpRequestContributor() {

            @Override
            public List<String> getApiPermitAllRequestMatcherPaths() {
                return List.of("/saml2/metadata/**");
            }
        };
    }

    @Bean
    SpaWebFilterContributor saml2MetadataSpaWebFilterContributor() {
        return () -> List.of("/saml2/metadata");
    }

    @Bean
    Saml2AuthenticationRequestRepository<AbstractSaml2AuthenticationRequest> saml2AuthenticationRequestRepository(
        CacheManager cacheManager) {

        return new SharedCacheSaml2AuthenticationRequestRepository(cacheManager);
    }

    @Bean
    SharedCaches saml2AuthenticationRequestSharedCaches() {
        String cacheName = SharedCacheSaml2AuthenticationRequestRepository.AUTHENTICATION_REQUESTS_CACHE;

        return SharedCaches.of(cacheName)
            .withTimeToLive(cacheName, SAML2_AUTHENTICATION_REQUEST_TIME_TO_LIVE);
    }

    @Bean
    OAuth2LoginCustomizer ssoOAuth2LoginCustomizer(
        AuthorityService authorityService, ClientRegistrationRepository clientRegistrationRepository,
        CustomOAuth2UserService customOAuth2UserService, CustomOidcUserService customOidcUserService,
        RememberMeServices rememberMeServices, TenantService tenantService, UserService userService) {

        return http -> http.oauth2Login(oauth2 -> oauth2
            .authorizationEndpoint(endpoint -> endpoint
                .authorizationRequestRepository(new SocialRegistrationAuthorizationRequestRepository())
                .authorizationRequestResolver(
                    new SocialRegistrationAuthorizationRequestResolver(clientRegistrationRepository)))
            .userInfoEndpoint(endpoint -> endpoint
                .userService(customOAuth2UserService)
                .oidcUserService(customOidcUserService))
            .successHandler(
                new SsoOAuth2AuthenticationSuccessHandler(
                    authorityService, rememberMeServices, tenantService, userService))
            .failureHandler(new SsoOAuth2AuthenticationFailureHandler())
            .withObjectPostProcessor(new AuthorizationRequestFailureObjectPostProcessor())
            .withObjectPostProcessor(new RememberMeObjectPostProcessor(rememberMeServices)));
    }

    @Bean
    Saml2LoginCustomizer ssoSaml2LoginCustomizer(
        AuthorityService authorityService,
        DynamicRelyingPartyRegistrationRepository dynamicRelyingPartyRegistrationRepository,
        IdentityProviderService identityProviderService, RememberMeServices rememberMeServices,
        TenantService tenantService, UserService userService) {

        return http -> http.saml2Login(saml2 -> saml2
            .relyingPartyRegistrationRepository(dynamicRelyingPartyRegistrationRepository)
            .successHandler(
                new SsoSaml2AuthenticationSuccessHandler(
                    authorityService, identityProviderService, rememberMeServices, tenantService, userService))
            .failureHandler(new SsoSaml2AuthenticationFailureHandler())
            .withObjectPostProcessor(new RememberMeObjectPostProcessor(rememberMeServices)));
    }

    @Bean
    SecurityConfigurerContributor ssoEnforcementSecurityConfigurerContributor(
        IdentityProviderService identityProviderService, TenantService tenantService, UserService userService) {

        return new SecurityConfigurerContributor() {

            @Override
            @SuppressWarnings("unchecked")
            public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>>
                T getSecurityConfigurerAdapter() {

                return (T) new SsoEnforcementHttpConfigurer(
                    new SsoEnforcementFilter(identityProviderService, tenantService, userService));
            }
        };
    }

    private static final class AuthorizationRequestFailureObjectPostProcessor
        implements ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter> {

        @Override
        public <O extends OAuth2AuthorizationRequestRedirectFilter> O postProcess(O authorizationRequestFilter) {
            authorizationRequestFilter.setAuthenticationFailureHandler(new SsoOAuth2AuthenticationFailureHandler());

            return authorizationRequestFilter;
        }
    }

    private static final class RememberMeObjectPostProcessor
        implements ObjectPostProcessor<AbstractAuthenticationProcessingFilter> {

        private final RememberMeServices rememberMeServices;

        private RememberMeObjectPostProcessor(RememberMeServices rememberMeServices) {
            this.rememberMeServices = rememberMeServices;
        }

        @Override
        public <O extends AbstractAuthenticationProcessingFilter> O postProcess(O authenticationProcessingFilter) {
            authenticationProcessingFilter.setRememberMeServices(
                new HandlerIssuedRememberMeServices(rememberMeServices));

            return authenticationProcessingFilter;
        }
    }

    private record HandlerIssuedRememberMeServices(RememberMeServices rememberMeServices)
        implements RememberMeServices {

        @Override
        public @Nullable Authentication autoLogin(HttpServletRequest request, HttpServletResponse response) {
            return rememberMeServices.autoLogin(request, response);
        }

        @Override
        public void loginFail(HttpServletRequest request, HttpServletResponse response) {
            rememberMeServices.loginFail(request, response);
        }

        @Override
        public void loginSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication successfulAuthentication) {
        }
    }
}
