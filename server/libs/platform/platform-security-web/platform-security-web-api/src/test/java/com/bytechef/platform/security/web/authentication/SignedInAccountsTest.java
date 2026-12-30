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

package com.bytechef.platform.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

/**
 * @author Ivica Cardic
 */
class SignedInAccountsTest {

    private static final List<SimpleGrantedAuthority> AUTHORITIES = List.of(new SimpleGrantedAuthority("ROLE_USER"));

    private final UserDetails userDetails = new User("admin", "password", AUTHORITIES);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testPasswordSignInGivesTheLogin() {
        assertThat(fetchLogin(UsernamePasswordAuthenticationToken.authenticated(userDetails, null, AUTHORITIES)))
            .contains("admin");
    }

    @Test
    void testRememberMeSignInGivesTheLogin() {
        assertThat(fetchLogin(new RememberMeAuthenticationToken("key", userDetails, AUTHORITIES))).contains("admin");
    }

    @Test
    void testOAuth2SignInGivesTheLogin() {
        DefaultOAuth2User oAuth2User = new DefaultOAuth2User(AUTHORITIES, Map.of("login", "admin"), "login");

        assertThat(fetchLogin(new OAuth2AuthenticationToken(oAuth2User, AUTHORITIES, "github"))).contains("admin");
    }

    @Test
    void testNoSignInGivesNothing() {
        assertThat(fetchLogin(null)).isEmpty();
    }

    @Test
    void testASignInThatIsNotAuthenticatedGivesNothing() {
        assertThat(fetchLogin(UsernamePasswordAuthenticationToken.unauthenticated(userDetails, null))).isEmpty();
    }

    @Test
    void testAnyOtherKindOfSignInGivesNothing() {
        assertThat(fetchLogin(new TestingAuthenticationToken(userDetails, null, "ROLE_USER"))).isEmpty();
    }

    private static Optional<String> fetchLogin(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        return SignedInAccounts.fetchLogin(authentication);
    }
}
