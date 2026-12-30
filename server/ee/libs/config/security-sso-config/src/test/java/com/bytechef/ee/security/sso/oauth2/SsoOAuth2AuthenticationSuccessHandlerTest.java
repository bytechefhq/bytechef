/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.oauth2.CustomOAuth2User;
import com.bytechef.security.web.oauth2.CustomOidcUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SsoOAuth2AuthenticationSuccessHandlerTest {

    private static final String EMAIL = "someone@example.com";
    private static final String TENANT_ID = "000003";
    private static final String TENANT_LOGIN = "someone";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final RememberMeServices rememberMeServices = mock(RememberMeServices.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final UserService userService = mock(UserService.class);

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void beforeEach() {
        when(authorityService.fetchAuthority(1L)).thenAnswer(invocation -> fetchAuthority());
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testOidcSignInUsesTheSingleTenantMatchingTheEmail() throws IOException {
        mockLinkedUserOfATenant();

        handler().onAuthenticationSuccess(request, response, oidcAuthentication());

        assertThat(request.getSession()
            .getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(TENANT_ID);
        assertThat(response.getRedirectedUrl()).isEqualTo("/oauth2/redirect");

        TenantUser tenantUser = captureRememberMePrincipal();

        assertThat(tenantUser.getUsername()).isEqualTo(TENANT_LOGIN);
        assertThat(tenantUser.getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testEmailMatchingSeveralTenantsIsRejected() throws IOException {
        MockHttpSession session = new MockHttpSession();

        request.setSession(session);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID, "000004"));
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(createUser()));

        handler().onAuthenticationSuccess(request, response, oidcAuthentication());

        assertThat(session.isInvalid()).isTrue();
        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices).loginFail(request, response);
        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void testSingleTenantSignInDoesNotLookUpTenants() throws IOException {
        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(tenantService.getTenantIdsByUserEmail(anyString())).thenThrow(new UnsupportedOperationException());
        when(tenantService.getTenantIdsByUserLogin(anyString())).thenThrow(new UnsupportedOperationException());
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(createUser()));

        CustomOAuth2User customOAuth2User = new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of("email", EMAIL));

        handler().onAuthenticationSuccess(
            request, response, new TestingAuthenticationToken(customOAuth2User, null, List.of()));

        assertThat(response.getRedirectedUrl()).isEqualTo("/oauth2/redirect");
        assertThat(captureRememberMePrincipal().getUsername()).isEqualTo(TENANT_LOGIN);
    }

    @Test
    void testSingleTenantSignInKeepsTheSignedInUserWhenTheProviderEmailBelongsToAnotherUser() throws IOException {
        User otherUser = new User();

        otherUser.setActivated(true);
        otherUser.setLogin("other");

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(userService.fetchUserByEmail("other@example.com")).thenReturn(Optional.of(otherUser));
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(createUser()));

        CustomOAuth2User customOAuth2User = new CustomOAuth2User(
            TENANT_LOGIN, List.of(), Map.of("email", "other@example.com"));

        handler().onAuthenticationSuccess(
            request, response, new TestingAuthenticationToken(customOAuth2User, null, List.of()));

        assertThat(captureRememberMePrincipal().getUsername()).isEqualTo(TENANT_LOGIN);
    }

    @Test
    void testLinkedUserReachesTheTenantOfTheStoredEmailWhenTheProviderEmailMatchesNoTenant() throws IOException {
        mockLinkedUserOfATenant();

        signIn(new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of("email", "renamed@example.com")));

        assertThat(captureRememberMePrincipal().getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testLinkedUserReachesTheTenantOfTheStoredEmailWithoutAProviderEmail() throws IOException {
        mockLinkedUserOfATenant();

        signIn(new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of()));

        assertThat(captureRememberMePrincipal().getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testLoginThatIsTheEmailOfAnotherTenantsUserIsNotUsed() throws IOException {
        User signedInUser = new User();

        signedInUser.setActivated(true);
        signedInUser.setEmail("attacker@example.com");
        signedInUser.setLogin(EMAIL);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> fetchTenantUser());
        when(userService.fetchUserByLogin(EMAIL)).thenReturn(Optional.of(signedInUser));

        signIn(new CustomOAuth2User(EMAIL, List.of(), Map.of()));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void testLinkedUserWithoutAnyEmailIsRejected() throws IOException {
        User signedInUser = new User();

        signedInUser.setActivated(true);
        signedInUser.setLogin(TENANT_LOGIN);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserLogin(TENANT_LOGIN)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(signedInUser));

        signIn(new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of()));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void testLoginOfALinkedUserWithoutAnyEmailIsNeverUsedAsAnEmail() throws IOException {
        User signedInUser = new User();

        signedInUser.setActivated(true);
        signedInUser.setLogin(EMAIL);

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> fetchTenantUser());
        when(userService.fetchUserByLogin(EMAIL)).thenReturn(Optional.of(signedInUser));

        signIn(new CustomOAuth2User(EMAIL, List.of(), Map.of()));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");
    }

    @Test
    void testLinkedUserReachesItsOwnTenantWhenTheProviderEmailBelongsToAUserOfAnotherTenant() throws IOException {
        mockLinkedUserOfATenant();

        when(tenantService.getTenantIdsByUserEmail("other@example.com")).thenReturn(List.of("000004"));
        when(userService.fetchUserByEmail("other@example.com")).thenAnswer(invocation -> {
            User otherUser = new User();

            otherUser.setActivated(true);
            otherUser.setLogin("other");

            return Optional.of(otherUser);
        });

        signIn(new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of("email", "other@example.com")));

        TenantUser tenantUser = captureRememberMePrincipal();

        assertThat(tenantUser.getTenantId()).isEqualTo(TENANT_ID);
        assertThat(tenantUser.getUsername()).isEqualTo(TENANT_LOGIN);
    }

    @Test
    void testLinkedUserWhoseStoredEmailMatchesSeveralTenantsIsRejected() throws IOException {
        mockLinkedUserOfATenant();

        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID, "000004"));
        when(tenantService.getTenantIdsByUserEmail("other@example.com")).thenReturn(List.of("000004"));
        when(userService.fetchUserByEmail("other@example.com")).thenReturn(Optional.of(createUser()));

        signIn(new CustomOAuth2User(TENANT_LOGIN, List.of(), Map.of("email", "other@example.com")));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");
    }

    @Test
    void testSessionHoldsTheLoginAndAuthoritiesOfTheTenantUser() throws IOException {
        mockLinkedUserOfATenant();

        List<SimpleGrantedAuthority> publicAuthorities = List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN));

        CustomOAuth2User customOAuth2User = new CustomOAuth2User(
            TENANT_LOGIN, publicAuthorities, Map.of("email", EMAIL));

        TestingAuthenticationToken authentication = new TestingAuthenticationToken(
            customOAuth2User, null, publicAuthorities);

        SecurityContextHolder.getContext()
            .setAuthentication(authentication);

        handler().onAuthenticationSuccess(request, response, authentication);

        TenantUser tenantUser = captureRememberMePrincipal();

        assertThat(tenantUser.getAuthorities()).extracting(GrantedAuthority::getAuthority)
            .containsExactly(AuthorityConstants.USER);
        assertThat(SecurityUtils.fetchCurrentUserLogin()).contains(TENANT_LOGIN);
        assertThat(SecurityUtils.fetchCurrentUserAuthorities()).containsExactly(AuthorityConstants.USER);
        assertThat(
            request.getSession()
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                    .isEqualTo(SecurityContextHolder.getContext());
    }

    @Test
    void testTenantUserWithAnotherLoginIsRejected() throws IOException {
        User signedInUser = createUser();

        signedInUser.setLogin("other");

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> fetchTenantUser());
        when(userService.fetchUserByLogin("other")).thenReturn(Optional.of(signedInUser));

        signIn(new CustomOAuth2User("other", List.of(), Map.of("email", EMAIL)));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void testDeactivatedTenantUserIsRejected() throws IOException {
        mockLinkedUserOfATenant();

        User tenantUser = createUser();

        tenantUser.setActivated(false);
        tenantUser.setId(2L);

        when(userService.activatePendingUser(2L)).thenReturn(Optional.empty());
        when(userService.fetchUserByEmail(EMAIL)).thenReturn(Optional.of(tenantUser));

        handler().onAuthenticationSuccess(request, response, oidcAuthentication());

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    @Test
    void testInvitedTenantUserIsActivatedInItsTenant() throws IOException {
        mockLinkedUserOfATenant();

        User tenantUser = createUser();

        tenantUser.setActivated(false);
        tenantUser.setId(2L);

        when(userService.activatePendingUser(2L)).thenAnswer(invocation -> fetchTenantUser());
        when(userService.fetchUserByEmail(EMAIL)).thenReturn(Optional.of(tenantUser));

        handler().onAuthenticationSuccess(request, response, oidcAuthentication());

        verify(userService).activatePendingUser(2L);

        assertThat(captureRememberMePrincipal().getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testDeactivatedSingleTenantUserIsRejected() throws IOException {
        User signedInUser = createUser();

        signedInUser.setActivated(false);

        when(tenantService.isMultiTenantEnabled()).thenReturn(false);
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(signedInUser));

        handler().onAuthenticationSuccess(request, response, oidcAuthentication());

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
    }

    private void mockLinkedUserOfATenant() {
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByEmail(EMAIL)).thenAnswer(invocation -> fetchTenantUser());
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(createUser()));
    }

    private void signIn(CustomOAuth2User customOAuth2User) throws IOException {
        handler().onAuthenticationSuccess(
            request, response, new TestingAuthenticationToken(customOAuth2User, null, List.of()));
    }

    @Test
    void testSsoSignInUsesTheTenantOfTheIdentityProvider() throws IOException {
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of(TENANT_ID));
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenAnswer(invocation -> fetchTenantUser());

        handler().onAuthenticationSuccess(request, response, ssoAuthentication("sso-000003-1"));

        assertThat(request.getSession()
            .getAttribute(TenantConstants.CURRENT_TENANT_ID)).isEqualTo(TENANT_ID);
        assertThat(response.getRedirectedUrl()).isEqualTo("/oauth2/redirect");
        assertThat(captureRememberMePrincipal().getTenantId()).isEqualTo(TENANT_ID);
    }

    @Test
    void testSsoSignInOfAUserInAnotherTenantIsRejected() throws IOException {
        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIdsByUserEmail(EMAIL)).thenReturn(List.of("000004"));
        when(userService.fetchUserByLogin(TENANT_LOGIN)).thenReturn(Optional.of(createUser()));

        handler().onAuthenticationSuccess(request, response, ssoAuthentication("sso-000003-1"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=oauth2");

        verify(rememberMeServices, never()).loginSuccess(any(), any(), any());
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
        user.setAuthorityIds(List.of(1L));

        return user;
    }

    private static Optional<Authority> fetchAuthority() {
        Authority authority = new Authority();

        authority.setName(
            TENANT_ID.equals(TenantContext.getCurrentTenantId()) ? AuthorityConstants.USER : AuthorityConstants.ADMIN);

        return Optional.of(authority);
    }

    private static Optional<User> fetchTenantUser() {
        if (!TENANT_ID.equals(TenantContext.getCurrentTenantId())) {
            return Optional.empty();
        }

        return Optional.of(createUser());
    }

    private SsoOAuth2AuthenticationSuccessHandler handler() {
        return new SsoOAuth2AuthenticationSuccessHandler(
            authorityService, rememberMeServices, tenantService, userService);
    }

    private static Authentication oidcAuthentication() {
        OidcUser oidcUser = mock(OidcUser.class);

        when(oidcUser.getClaims()).thenReturn(Map.of(StandardClaimNames.EMAIL, EMAIL));

        CustomOidcUser customOidcUser = new CustomOidcUser(TENANT_LOGIN, List.of(), oidcUser);

        return new TestingAuthenticationToken(customOidcUser, null, List.of());
    }

    private static Authentication ssoAuthentication(String registrationId) {
        OidcUser oidcUser = mock(OidcUser.class);

        when(oidcUser.getClaims()).thenReturn(Map.of(StandardClaimNames.EMAIL, EMAIL));

        CustomOidcUser customOidcUser = new CustomOidcUser(TENANT_LOGIN, List.of(), oidcUser);

        return new OAuth2AuthenticationToken(customOidcUser, List.of(), registrationId);
    }
}
