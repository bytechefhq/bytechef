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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
@ExtendWith(OutputCaptureExtension.class)
class CustomOidcUserServiceTest {

    private static final String EMAIL = "someone@example.com";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final IdentityProviderService identityProviderService = mock(IdentityProviderService.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);

    private final CustomOidcUserService customOidcUserService = new CustomOidcUserService(
        authorityService, identityProviderService, tenantService, userService);

    @Test
    void testSocialSignInRejectsUnknownEmail() {
        mockUnknownEmail();

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("google", true)))
            .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = false)
    void testSocialSignInDoesNotIdentifyAUserByAnUnverifiedEmail(Boolean emailVerified) {
        mockUnverifiedEmail("GOOGLE");

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("google", emailVerified)))
            .isInstanceOf(OAuth2AuthenticationException.class);

        verifyNoEmailWasUsed();
    }

    @Test
    void testSsoSignInDoesNotIdentifyAUserByAnEmailTheIdentityProviderCallsUnverified() {
        mockUnverifiedEmail("SSO-1");
        mockIdentityProvider(true);

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-1", false)))
            .isInstanceOf(OAuth2AuthenticationException.class);

        verifyNoEmailWasUsed();
    }

    @Test
    void testRefusalOfAnEmailTheIdentityProviderCallsUnverifiedIsLogged(CapturedOutput capturedOutput) {
        mockUnverifiedEmail("SSO-1");
        mockIdentityProvider(true);

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-1", false)))
            .isInstanceOf(OAuth2AuthenticationException.class);

        assertThat(capturedOutput.getAll()).contains("WARN")
            .contains("sso-1")
            .contains("email_verified")
            .doesNotContain(EMAIL);
    }

    @Test
    void testSocialSignInOfALinkedUserHidesAnUnverifiedEmail() {
        User user = new User();

        user.setLogin("someone");

        when(
            userService.findOrCreateSocialUser(
                isNull(), any(), any(), any(), eq("GOOGLE"), eq("subject"), anyBoolean(), any(), any()))
                    .thenReturn(user);

        OidcUser oidcUser = customOidcUserService.loadUser(createOidcUserRequest("google", false));

        assertThat(oidcUser.getName()).isEqualTo("someone");
        assertThat(oidcUser.getEmail()).isNull();
        assertThat(oidcUser.<String>getAttribute("email")).isNull();
    }

    @Test
    void testSsoSignInProvisionsWhenTheIdentityProviderAllowsIt() {
        mockUnknownEmail();
        mockIdentityProvider(true);

        OidcUser oidcUser = customOidcUserService.loadUser(createOidcUserRequest("sso-1", null));

        assertThat(oidcUser.getName()).isEqualTo("someone");
    }

    @Test
    void testSsoSignInRejectsUnknownEmailWhenTheIdentityProviderDoesNotProvision() {
        mockUnknownEmail();
        mockIdentityProvider(false);

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-1", null)))
            .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void testSsoSignInRunsInTheTenantOfTheIdentityProvider() {
        mockUnknownEmail();
        mockIdentityProvider(true);

        List<String> tenantIds = new ArrayList<>();

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(1L);

        when(identityProviderService.getIdentityProvider(1L)).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return identityProvider;
        });
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);

        customOidcUserService.loadUser(createOidcUserRequest("sso-000003-1", null));

        assertThat(tenantIds).containsExactly("000003");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);

        verify(userService).findOrCreateSocialUser(
            EMAIL, "Some", "One", "https://example.com/avatar.png", "SSO-1", "subject", true, AuthorityConstants.USER,
            1L);
    }

    @Test
    void testSsoSignInWithTheEmailOrLoginOfAnotherTenantIsRefused() {
        mockUnknownEmail();
        mockIdentityProvider(true);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of("000004"));

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-000003-1", null)))
            .isInstanceOf(OAuth2AuthenticationException.class);

        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of("000003"));
        when(tenantService.getTenantIdsByUserLogin(EMAIL)).thenReturn(List.of("000004"));

        assertThatThrownBy(() -> customOidcUserService.loadUser(createOidcUserRequest("sso-000003-1", null)))
            .isInstanceOf(OAuth2AuthenticationException.class);

        verify(userService, never()).findOrCreateSocialUser(
            any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any());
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

    private void mockUnverifiedEmail(String authProvider) {
        when(
            userService.findOrCreateSocialUser(
                isNull(), any(), any(), any(), eq(authProvider), eq("subject"), anyBoolean(), any(), any()))
                    .thenThrow(new IllegalStateException("No verified email"));
    }

    private void verifyNoEmailWasUsed() {
        verify(userService, never()).findOrCreateSocialUser(
            anyString(), any(), any(), any(), any(), any(), anyBoolean(), any(), any());
    }

    private static OidcUserRequest createOidcUserRequest(String registrationId, Boolean emailVerified) {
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
            .claims(claims -> {
                if (emailVerified != null) {
                    claims.put("email_verified", emailVerified);
                }
            })
            .expiresAt(expiresAt)
            .issuedAt(issuedAt)
            .subject("subject")
            .build();

        return new OidcUserRequest(clientRegistration, accessToken, idToken);
    }
}
