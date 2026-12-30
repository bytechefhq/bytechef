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

package com.bytechef.security.web.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.authentication.TwoFactorAuthentication;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @author Ivica Cardic
 */
class DeactivatedUserFilterTest {

    private static final String LOGIN = "jane";
    private static final List<SimpleGrantedAuthority> USER_AUTHORITIES = List.of(
        new SimpleGrantedAuthority(AuthorityConstants.USER));

    private final List<String> lookupTenantIds = new ArrayList<>();
    private final UserService userService = mock(UserService.class);
    private DeactivatedUserFilter deactivatedUserFilter;
    private MockFilterChain filterChain;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void beforeEach() {
        @SuppressWarnings("unchecked")
        ObjectProvider<UserService> userServiceProvider = mock(ObjectProvider.class);

        when(userServiceProvider.getObject()).thenReturn(userService);

        deactivatedUserFilter = new DeactivatedUserFilter(userServiceProvider);
        filterChain = new MockFilterChain();
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testSessionOfAnActiveUserPassesWithOneLookup() throws Exception {
        mockActivated(true);

        MockHttpSession session = signIn(createAuthentication());

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(session.isInvalid()).isFalse();
        verify(userService).isUserActivated(LOGIN);
    }

    @Test
    void testSessionOfADeactivatedOrDeletedUserEnds() throws Exception {
        mockActivated(false);

        MockHttpSession session = signIn(createAuthentication());

        deactivatedUserFilter.doFilter(request, response, filterChain);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        assertThat(filterChain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(session.isInvalid()).isTrue();
        assertThat(securityContext.getAuthentication()).isNull();
    }

    @Test
    void testFailedLookupDoesNotLetTheRequestThrough() {
        when(userService.isUserActivated(LOGIN)).thenThrow(new IllegalStateException("failure"));

        signIn(createAuthentication());

        assertThatThrownBy(() -> deactivatedUserFilter.doFilter(request, response, filterChain))
            .hasRootCauseInstanceOf(IllegalStateException.class);
        assertThat(filterChain.getRequest()).isNull();
    }

    @Test
    void testRequestWithoutASessionPassesWithoutALookup() throws Exception {
        SecurityContextHolder.setContext(new SecurityContextImpl(createAuthentication()));

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(request.getSession(false)).isNull();
        verifyNoInteractions(userService);
    }

    @Test
    void testSessionWithoutASignInPassesWithoutALookup() throws Exception {
        request.setSession(new MockHttpSession());

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        verifyNoInteractions(userService);
    }

    @Test
    void testAnonymousSessionPassesWithoutALookup() throws Exception {
        signIn(
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority(AuthorityConstants.ANONYMOUS))));

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        verifyNoInteractions(userService);
    }

    @Test
    void testSessionWaitingForATwoFactorCodePassesWithoutALookup() throws Exception {
        MockHttpSession session = signIn(new TwoFactorAuthentication(createAuthentication()));

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(session.isInvalid()).isFalse();
        verifyNoInteractions(userService);
    }

    @Test
    void testInMemorySystemAdministratorPassesWithoutALookup() throws Exception {
        signIn(
            UsernamePasswordAuthenticationToken.authenticated(
                "system_admin", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.SYSTEM_ADMIN))));

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        verify(userService, never()).isUserActivated(anyString());
    }

    @Test
    void testTenantUserIsLookedUpInItsOwnTenant() throws Exception {
        mockActivated(true);

        TenantUser tenantUser = new TenantUser(LOGIN, "", USER_AUTHORITIES, "000002");

        MockHttpSession session = signIn(
            UsernamePasswordAuthenticationToken.authenticated(tenantUser, null, USER_AUTHORITIES));

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, "000003");

        TenantContext.setCurrentTenantId("000004");

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(lookupTenantIds).containsExactly("000002");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("000004");
    }

    @Test
    void testUserWithoutATenantIsLookedUpInTheTenantOfTheSession() throws Exception {
        mockActivated(true);

        MockHttpSession session = signIn(createAuthentication());

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, "000003");

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(lookupTenantIds).containsExactly("000003");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "a b", "x;y"
    })
    void testInvalidTenantOfTheSessionIsIgnored(String tenantId) throws Exception {
        mockActivated(true);

        MockHttpSession session = signIn(createAuthentication());

        session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantId);

        deactivatedUserFilter.doFilter(request, response, filterChain);

        assertPassed();
        assertThat(lookupTenantIds).containsExactly(TenantContext.DEFAULT_TENANT_ID);
    }

    private void assertPassed() {
        assertThat(filterChain.getRequest()).isSameAs(request);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private static Authentication createAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated(LOGIN, null, USER_AUTHORITIES);
    }

    private void mockActivated(boolean activated) {
        when(userService.isUserActivated(LOGIN)).thenAnswer(invocation -> {
            lookupTenantIds.add(TenantContext.getCurrentTenantId());

            return activated;
        });
    }

    private MockHttpSession signIn(Authentication authentication) {
        MockHttpSession session = new MockHttpSession();
        SecurityContext securityContext = new SecurityContextImpl(authentication);

        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);

        request.setSession(session);

        SecurityContextHolder.setContext(securityContext);

        return session;
    }
}
