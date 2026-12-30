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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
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
    private static final String TENANT_ID = "000001";

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final UserRegistrationFacade userRegistrationFacade = mock(UserRegistrationFacade.class);
    private final SocialOidcUserService socialOidcUserService = new SocialOidcUserService(
        authorityService, userRegistrationFacade);

    @Test
    void testLoadUserRejectsUnknownEmail() {
        when(userRegistrationFacade.signInSocialUser(any(), eq(false)))
            .thenThrow(new AccountResourceException("No account was found", AccountErrorType.ACCOUNT_NOT_FOUND));

        assertThatThrownBy(() -> socialOidcUserService.loadUser(createOidcUserRequest("google", true)))
            .isInstanceOfSatisfying(
                OAuth2AuthenticationException.class,
                exception -> assertThat(exception.getError()
                    .getErrorCode()).isEqualTo("account_not_found"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "false", "other"
    })
    void testLoadUserPassesNoUnverifiedEmailOn(String emailVerified) {
        when(userRegistrationFacade.signInSocialUser(createSocialUserDTO(null), false))
            .thenReturn(createTenantUserDTO());

        OidcUser oidcUser = socialOidcUserService.loadUser(createOidcUserRequest("google", emailVerified));

        assertThat(oidcUser.getName()).isEqualTo("someone");
        assertThat(oidcUser.getEmail()).isNull();
        assertThat(oidcUser.getAttributes()).doesNotContainKey("email");
    }

    @Test
    void testLoadUserSignsInWithAVerifiedEmail() {
        when(userRegistrationFacade.signInSocialUser(createSocialUserDTO(EMAIL), false))
            .thenReturn(createTenantUserDTO());

        OidcUser oidcUser = socialOidcUserService.loadUser(createOidcUserRequest("google", true));

        assertThat(oidcUser.getName()).isEqualTo("someone");
        assertThat(oidcUser).isInstanceOfSatisfying(
            TenantPrincipal.class,
            tenantPrincipal -> assertThat(tenantPrincipal.getTenantId()).isEqualTo(TENANT_ID));
    }

    private static OidcUserRequest createOidcUserRequest(String registrationId, Object emailVerified) {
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

    private static SocialUserDTO createSocialUserDTO(String email) {
        return new SocialUserDTO("GOOGLE", "subject", email, "Some", "One", "https://example.com/avatar.png");
    }

    private static TenantUserDTO createTenantUserDTO() {
        User user = new User();

        user.setLogin("someone");

        return new TenantUserDTO(user, TENANT_ID);
    }
}
