/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomOidcUserServiceTest {

    private static final String EMAIL = "someone@example.com";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final IdentityProviderService identityProviderService = mock(IdentityProviderService.class);
    private final UserService userService = mock(UserService.class);

    private final CustomOidcUserService customOidcUserService = new CustomOidcUserService(
        authorityService, identityProviderService, userService);

    @Test
    void testSocialSignInRejectsUnknownEmail() {
        mockUnknownEmail();

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("google")))
            .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void testSsoSignInProvisionsWhenTheIdentityProviderAllowsIt() {
        mockUnknownEmail();
        mockIdentityProvider(true);

        OidcUser oidcUser = customOidcUserService.loadUser(createOidcUserRequest("sso-1"));

        assertThat(oidcUser.getName()).isEqualTo("someone");
    }

    @Test
    void testSsoSignInRejectsUnknownEmailWhenTheIdentityProviderDoesNotProvision() {
        mockUnknownEmail();
        mockIdentityProvider(false);

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-1")))
            .isInstanceOf(OAuth2AuthenticationException.class);
    }

    private void mockIdentityProvider(boolean autoProvision) {
        IdentityProvider identityProvider = mock(IdentityProvider.class);

        when(identityProvider.isAutoProvision()).thenReturn(autoProvision);
        when(identityProvider.getDefaultAuthority()).thenReturn(AuthorityConstants.USER);
        when(identityProvider.getDomains()).thenReturn(Set.of(new IdentityProviderDomain("example.com")));
        when(identityProviderService.getIdentityProvider(1L)).thenReturn(identityProvider);
    }

    private void mockUnknownEmail() {
        User user = new User();

        user.setLogin("someone");

        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), eq(true),
                eq(AuthorityConstants.USER), eq(1L)))
                    .thenReturn(user);
        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), eq(false), any(),
                any()))
                    .thenThrow(new IllegalStateException("Auto-provisioning is disabled"));
    }

    private static OidcUserRequest createOidcUserRequest(String registrationId) {
        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId(registrationId)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .authorizationUri("https://idp.example.com/authorize")
            .clientId("client-id")
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .scope("openid")
            .tokenUri("https://idp.example.com/token")
            .build();

        Instant issuedAt = Instant.now();

        Instant expiresAt = issuedAt.plusSeconds(60);

        OAuth2AccessToken accessToken = new OAuth2AccessToken(
            OAuth2AccessToken.TokenType.BEARER, "access-token", issuedAt, expiresAt);

        OidcIdToken idToken = OidcIdToken.withTokenValue("id-token")
            .claim("given_name", "Some")
            .claim("family_name", "One")
            .claim("picture", "https://example.com/avatar.png")
            .claim("email", EMAIL)
            .expiresAt(expiresAt)
            .issuedAt(issuedAt)
            .subject("subject")
            .build();

        return new OidcUserRequest(clientRegistration, accessToken, idToken);
    }
}
