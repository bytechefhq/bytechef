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

package com.bytechef.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @author Ivica Cardic
 */
class SessionLoginUpdaterTest {

    private static final List<GrantedAuthority> AUTHORITIES = List.of(
        new SimpleGrantedAuthority(AuthorityConstants.USER));
    private static final String LOGIN = "jane";
    private static final String NEW_LOGIN = "jane@example.com";

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testSessionOfTheCurrentUserTakesTheNewLogin() {
        UsernamePasswordAuthenticationToken authentication = createAuthentication(new User(LOGIN, "", AUTHORITIES));

        authentication.setDetails("details");

        signIn(authentication, authentication);

        SessionLoginUpdater.updateLogin(request, response, NEW_LOGIN);

        Authentication sessionAuthentication = getSessionAuthentication();

        assertThat(sessionAuthentication).isNotNull();
        assertThat(sessionAuthentication.getName()).isEqualTo(NEW_LOGIN);
        assertThat(sessionAuthentication.isAuthenticated()).isTrue();
        assertThat(sessionAuthentication.getDetails()).isEqualTo("details");
        assertThat(sessionAuthentication.getPrincipal()).isExactlyInstanceOf(User.class);
        assertThat(sessionAuthentication.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly(AuthorityConstants.USER);
    }

    @Test
    void testTenantOfTheUserIsKept() {
        Authentication authentication = createAuthentication(new TenantUser(LOGIN, "", AUTHORITIES, "000002"));

        signIn(authentication, authentication);

        SessionLoginUpdater.updateLogin(request, response, NEW_LOGIN);

        Authentication sessionAuthentication = getSessionAuthentication();

        assertThat(sessionAuthentication).isNotNull();
        assertThat(sessionAuthentication.getPrincipal()).isEqualTo(
            new TenantUser(NEW_LOGIN, "", AUTHORITIES, "000002"));
    }

    @Test
    void testCallerWithoutASessionGetsNone() {
        SecurityContextHolder.setContext(
            new SecurityContextImpl(createAuthentication(new User(LOGIN, "", AUTHORITIES))));

        SessionLoginUpdater.updateLogin(request, response, NEW_LOGIN);

        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void testSessionWaitingForATwoFactorCodeIsLeftAlone() {
        Authentication authentication = createAuthentication(new User(LOGIN, "", AUTHORITIES));
        Authentication sessionAuthentication = new TwoFactorAuthentication(authentication);

        signIn(authentication, sessionAuthentication);

        SessionLoginUpdater.updateLogin(request, response, NEW_LOGIN);

        assertThat(getSessionAuthentication()).isSameAs(sessionAuthentication);
    }

    @Test
    void testSessionOfAnotherUserIsLeftAlone() {
        Authentication sessionAuthentication = createAuthentication(new User("other", "", AUTHORITIES));

        signIn(createAuthentication(new User(LOGIN, "", AUTHORITIES)), sessionAuthentication);

        SessionLoginUpdater.updateLogin(request, response, NEW_LOGIN);

        assertThat(getSessionAuthentication()).isSameAs(sessionAuthentication);
    }

    private static UsernamePasswordAuthenticationToken createAuthentication(User user) {
        return UsernamePasswordAuthenticationToken.authenticated(user, null, AUTHORITIES);
    }

    private @Nullable Authentication getSessionAuthentication() {
        MockHttpSession session = (MockHttpSession) request.getSession(false);

        assertThat(session).isNotNull();

        SecurityContext securityContext = (SecurityContext) session.getAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);

        assertThat(securityContext).isNotNull();

        return securityContext.getAuthentication();
    }

    private void signIn(Authentication currentAuthentication, Authentication sessionAuthentication) {
        MockHttpSession session = new MockHttpSession();

        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            new SecurityContextImpl(sessionAuthentication));

        request.setSession(session);

        SecurityContextHolder.setContext(new SecurityContextImpl(currentAuthentication));
    }
}
