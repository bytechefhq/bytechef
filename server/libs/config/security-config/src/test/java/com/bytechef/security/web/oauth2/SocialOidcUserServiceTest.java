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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * @author Ivica Cardic
 */
class SocialOidcUserServiceTest {

    private static final String EMAIL = "someone@example.com";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final UserService userService = mock(UserService.class);

    @Test
    void testLoadUserRejectsUnknownEmail() {
        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), eq(true), any(),
                any()))
                    .thenReturn(createUser());
        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), eq(false), any(),
                any()))
                    .thenThrow(new IllegalStateException("Auto-provisioning is disabled"));

        SocialOidcUserService socialOidcUserService = new SocialOidcUserService(authorityService, userService);

        assertThatThrownBy(() -> socialOidcUserService.loadUser(createOidcUserRequest("google")))
            .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void testLoadUserSignsInvitedUserIn() {
        when(
            userService.findOrCreateSocialUser(
                eq(EMAIL), anyString(), anyString(), anyString(), eq("GOOGLE"), eq("subject"), eq(false), any(),
                isNull()))
                    .thenReturn(createUser());

        SocialOidcUserService socialOidcUserService = new SocialOidcUserService(authorityService, userService);

        OidcUser oidcUser = socialOidcUserService.loadUser(createOidcUserRequest("google"));

        assertThat(oidcUser.getName()).isEqualTo("someone");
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

    private static User createUser() {
        User user = new User();

        user.setLogin("someone");

        return user;
    }
}
