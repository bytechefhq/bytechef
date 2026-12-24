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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.security.util.SecurityUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * @author Ivica Cardic
 */
class SocialPrincipalTest {

    private static final String LOGIN = "someone";

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCurrentUserLoginIsResolvedAfterGoogleSignIn() {
        signIn(new CustomOidcUser(LOGIN, List.of(), mock(OidcUser.class)), "google");

        assertThat(SecurityUtils.fetchCurrentUserLogin()).contains(LOGIN);
    }

    @Test
    void testCurrentUserLoginIsResolvedAfterGitHubSignIn() {
        signIn(new CustomOAuth2User(LOGIN, List.of(), Map.of("login", "github-login")), "github");

        assertThat(SecurityUtils.fetchCurrentUserLogin()).contains(LOGIN);
    }

    @Test
    void testGitHubAttributesMayBeNull() {
        Map<String, Object> attributes = new HashMap<>();

        attributes.put("email", null);
        attributes.put("login", "github-login");

        CustomOAuth2User customOAuth2User = new CustomOAuth2User(LOGIN, List.of(), attributes);

        assertThat(customOAuth2User.getAttributes()).isEqualTo(attributes);
    }

    private static void signIn(OAuth2User oAuth2User, String registrationId) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new OAuth2AuthenticationToken(oAuth2User, List.of(), registrationId));

        SecurityContextHolder.setContext(securityContext);
    }
}
