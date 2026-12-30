/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2ResponseAssertionAccessor;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SsoSaml2AuthenticationSuccessHandlerTest {

    private static final String EMAIL_CLAIM = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress";
    private static final String EMAIL = "someone@example.com";
    private static final String TENANT_ID = "000003";
    private static final String TENANT_LOGIN = "someone";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final IdentityProviderService identityProviderService = mock(IdentityProviderService.class);
    private final RememberMeServices rememberMeServices = mock(RememberMeServices.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);

    private final HttpServletRequest request = mock(HttpServletRequest.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);
    private final HttpSession session = mock(HttpSession.class);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testRefusedProvisioningEndsTheAuthenticatedSession() throws IOException {
        when(
            userService.findOrCreateSocialUser(
                anyString(), nullable(String.class), nullable(String.class), nullable(String.class), anyString(),
                anyString(), anyBoolean(), anyString(), anyLong()))
                    .thenThrow(new IllegalStateException("Auto-provisioning is disabled for this identity provider"));

        when(request.getSession(false)).thenReturn(session);

        Authentication authentication = authentication();

        SecurityContextHolder.getContext()
            .setAuthentication(authentication);

        handler().onAuthenticationSuccess(request, response, authentication);

        assertThat(SecurityContextHolder.getContext()
            .getAuthentication())
                .as("the session the filter already authenticated must not survive a refused provisioning")
                .isNull();

        verify(session).invalidate();
        verify(rememberMeServices).loginFail(request, response);
        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
        verify(response).sendRedirect("/login?error=saml");
        verify(response, never()).sendRedirect("/oauth2/redirect");
    }

    @Test
    void testProvisionedUserReachesTheApplicationInTheTenantOfTheIdentityProvider() throws IOException {
        when(
            userService.findOrCreateSocialUser(
                anyString(), nullable(String.class), nullable(String.class), nullable(String.class), eq("SAML-7"),
                anyString(), anyBoolean(), anyString(), eq(7L)))
                    .thenAnswer(invocation -> getTenantUser());

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(request.getSession()).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication("saml-000003-7"));

        verify(session).setAttribute(TenantConstants.CURRENT_TENANT_ID, TENANT_ID);
        verify(response).sendRedirect("/oauth2/redirect");
        verify(session, never()).invalidate();

        TenantUser tenantUser = captureRememberMePrincipal();

        assertThat(tenantUser.getUsername()).isEqualTo(TENANT_LOGIN);
        assertThat(tenantUser.getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testEmailMatchingSeveralTenantsIsRejected() throws IOException {
        stubProvisioning();

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID, "000004"));
        when(request.getSession()).thenReturn(session);
        when(request.getSession(false)).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication("saml-000003-7"));

        verify(session, never()).setAttribute(eq(TenantConstants.CURRENT_TENANT_ID), any());
        verify(session).invalidate();
        verify(rememberMeServices).loginFail(request, response);
        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
        verify(response).sendRedirect("/login?error=saml");
    }

    @Test
    void testSingleTenantSignInIssuesRememberMeForTheByteChefLogin() throws IOException {
        stubProvisioning();

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(tenantService.getTenantIdsByUserEmail(anyString())).thenThrow(new UnsupportedOperationException());
        when(request.getSession()).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication());

        verify(response).sendRedirect("/oauth2/redirect");
        verify(session, never()).invalidate();

        assertThat(captureRememberMePrincipal().getUsername()).isEqualTo(TENANT_LOGIN);
    }

    @Test
    void testProvisioningFollowsTheSettingsOfTheIdentityProvider() throws IOException {
        stubProvisioning();

        when(request.getSession()).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication());

        verify(userService).findOrCreateSocialUser(
            EMAIL, null, null, null, "SAML-7", "saml-name-id", false,
            AuthorityConstants.USER, 7L);
    }

    @Test
    void testSignInThatNamesNoIdentityProviderIsRejected() throws IOException {
        when(request.getSession(false)).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication("other"));

        verify(userService, never()).findOrCreateSocialUser(
            any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any());
        verify(session).invalidate();
        verify(response).sendRedirect("/login?error=saml");
    }

    @Test
    void testDeactivatedUserIsRejected() throws IOException {
        User user = createUser();

        user.setActivated(false);

        stubProvisioning(user);

        when(request.getSession(false)).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication());

        verify(session).invalidate();
        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
        verify(response).sendRedirect("/login?error=saml");
    }

    @Test
    void testSingleTenantSignInKeepsTheLinkedUserWhenTheAssertedEmailBelongsToAnotherUser() throws IOException {
        User linkedUser = createUser();

        linkedUser.setEmail("linked@example.com");

        User otherUser = new User();

        otherUser.setActivated(true);
        otherUser.setLogin("other");

        stubProvisioning(linkedUser);

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(userService.fetchUserByEmail(EMAIL)).thenReturn(Optional.of(otherUser));
        when(request.getSession()).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication());

        assertThat(captureRememberMePrincipal().getUsername()).isEqualTo(TENANT_LOGIN);
        assertThat(SecurityUtils.fetchCurrentUserLogin()).contains(TENANT_LOGIN);
    }

    @Test
    void testLinkedUserReachesItsOwnTenantWhenTheAssertedEmailBelongsToAUserOfAnotherTenant() throws IOException {
        User linkedUser = createUser();

        linkedUser.setEmail("linked@example.com");

        stubProvisioning(linkedUser);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail("linked@example.com")).thenReturn(List.of(TENANT_ID));
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of("000004"));
        when(request.getSession()).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication("saml-000003-7"));

        assertThat(captureRememberMePrincipal().getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testDeactivatedTenantUserIsRejected() throws IOException {
        User tenantUser = createUser();

        tenantUser.setActivated(false);

        stubProvisioning(tenantUser);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(request.getSession(false)).thenReturn(session);

        handler().onAuthenticationSuccess(request, response, authentication("saml-000003-7"));

        verify(session).invalidate();
        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
        verify(response).sendRedirect("/login?error=saml");
    }

    private TenantUser captureRememberMePrincipal() {
        ArgumentCaptor<Authentication> authenticationArgumentCaptor = ArgumentCaptor.forClass(Authentication.class);

        verify(rememberMeServices).loginSuccess(eq(request), eq(response), authenticationArgumentCaptor.capture());

        Authentication authentication = authenticationArgumentCaptor.getValue();

        assertThat(authentication.getPrincipal()).isInstanceOf(TenantUser.class);

        return (TenantUser) authentication.getPrincipal();
    }

    private static User createUser() {
        User user = new User();

        user.setActivated(true);
        user.setEmail(EMAIL);
        user.setLogin(TENANT_LOGIN);

        return user;
    }

    private static User getTenantUser() {
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TENANT_ID);

        return createUser();
    }

    private void stubProvisioning() {
        stubProvisioning(createUser());
    }

    private void stubProvisioning(User user) {
        when(
            userService.findOrCreateSocialUser(
                anyString(), nullable(String.class), nullable(String.class), nullable(String.class), anyString(),
                anyString(), anyBoolean(), anyString(), anyLong()))
                    .thenReturn(user);
    }

    private Authentication authentication() {
        return authentication("saml-7");
    }

    private Authentication authentication(String registrationId) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setAutoProvision(false);
        identityProvider.setDefaultAuthority(AuthorityConstants.USER);
        identityProvider.setDomains(Set.of(new IdentityProviderDomain("example.com")));
        identityProvider.setId(7L);

        when(identityProviderService.getIdentityProvider(7)).thenReturn(identityProvider);

        Saml2AuthenticatedPrincipal principal = mock(Saml2AuthenticatedPrincipal.class);

        when(principal.getAttribute(EMAIL_CLAIM)).thenReturn(List.of(EMAIL));
        when(principal.getName()).thenReturn("saml-name-id");

        return new Saml2AssertionAuthentication(
            principal, mock(Saml2ResponseAssertionAccessor.class), List.of(), registrationId);
    }

    private SsoSaml2AuthenticationSuccessHandler handler() {
        return new SsoSaml2AuthenticationSuccessHandler(
            authorityService, identityProviderService, rememberMeServices, tenantService, userService);
    }
}
