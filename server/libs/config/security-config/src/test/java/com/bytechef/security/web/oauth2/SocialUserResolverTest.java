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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

/**
 * @author Ivica Cardic
 */
class SocialUserResolverTest {

    private static final String EMAIL = "someone@example.com";

    @ParameterizedTest
    @MethodSource("emailVerifiedValues")
    void testEmailDependsOnTheVerifiedClaim(Object emailVerified, boolean verified, boolean unverified) {
        Map<String, Object> claims = new HashMap<>();

        claims.put("email", EMAIL);

        if (emailVerified != null) {
            claims.put("email_verified", emailVerified);
        }

        assertThat(SocialUserResolver.getVerifiedEmail(claims)).isEqualTo(verified ? EMAIL : null);
        assertThat(SocialUserResolver.getEmailUnlessUnverified(claims)).isEqualTo(unverified ? null : EMAIL);
    }

    @Test
    void testResolveInvitedUserDisablesAutoProvisioning() {
        UserService userService = mock(UserService.class);

        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean(),
                anyString(), nullable(Long.class)))
                    .thenReturn(new User());

        SocialUserResolver.resolveInvitedUser(
            userService, EMAIL, "Some", "One", "https://example.com/avatar.png", "GOOGLE", "provider-id");

        ArgumentCaptor<Boolean> autoProvisionCaptor = ArgumentCaptor.forClass(Boolean.class);
        ArgumentCaptor<String> defaultAuthorityCaptor = ArgumentCaptor.forClass(String.class);

        verify(userService).findOrCreateSocialUser(
            anyString(), anyString(), anyString(), anyString(), anyString(), anyString(),
            autoProvisionCaptor.capture(), defaultAuthorityCaptor.capture(), isNull());

        assertThat(autoProvisionCaptor.getValue())
            .as("auto-provisioning must stay off: this path asks for %s, so provisioning through social login would "
                + "grant instance admin to any account at the configured provider", AuthorityConstants.ADMIN)
            .isFalse();

        assertThat(defaultAuthorityCaptor.getValue())
            .as("unused while auto-provisioning is off, but pinned so that turning provisioning on here has to be a "
                + "reviewed change rather than a silent grant of %s", AuthorityConstants.ADMIN)
            .isEqualTo(AuthorityConstants.ADMIN);
    }

    @Test
    void testBusyRegistrationKeepsItsReason() {
        UserRegistrationFacade userRegistrationFacade = mock(UserRegistrationFacade.class);

        when(userRegistrationFacade.signInSocialUser(any(), anyBoolean()))
            .thenThrow(new AccountResourceException("Registration is busy", AccountErrorType.REGISTRATION_BUSY));

        SocialUserDTO socialUserDTO = new SocialUserDTO("GOOGLE", "provider-id", EMAIL, null, null, null);

        assertThatThrownBy(
            () -> SocialUserResolver.resolveSocialUser(
                mock(AuthorityService.class), userRegistrationFacade, socialUserDTO))
                    .isInstanceOfSatisfying(
                        OAuth2AuthenticationException.class,
                        exception -> assertThat(exception.getError()
                            .getErrorCode()).isEqualTo("registration_busy"));
    }

    @Test
    void testResolveUserPassesProvisioningSettingsThrough() {
        UserService userService = mock(UserService.class);

        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean(),
                anyString(), nullable(Long.class)))
                    .thenReturn(new User());

        SocialUserResolver.resolveUser(
            userService, EMAIL, "Some", "One", "https://example.com/avatar.png", "SSO", "provider-id", true,
            AuthorityConstants.USER, 5L);

        ArgumentCaptor<Boolean> autoProvisionCaptor = ArgumentCaptor.forClass(Boolean.class);
        ArgumentCaptor<String> defaultAuthorityCaptor = ArgumentCaptor.forClass(String.class);

        verify(userService).findOrCreateSocialUser(
            anyString(), anyString(), anyString(), anyString(), anyString(), anyString(),
            autoProvisionCaptor.capture(), defaultAuthorityCaptor.capture(), eq(5L));

        // The enterprise SSO path reads both from the tenant's IdentityProvider record; overriding either here would
        // silently ignore what the administrator configured.
        assertThat(autoProvisionCaptor.getValue())
            .as("the caller's auto-provisioning setting must reach the service unchanged")
            .isTrue();

        assertThat(defaultAuthorityCaptor.getValue())
            .as("the caller's default authority must reach the service unchanged")
            .isEqualTo(AuthorityConstants.USER);
    }

    @Test
    void testResolveInvitedUserRejectsUnknownEmail() {
        UserService userService = mock(UserService.class);

        IllegalStateException illegalStateException = new IllegalStateException("Auto-provisioning is disabled");

        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean(),
                anyString(), nullable(Long.class)))
                    .thenThrow(illegalStateException);

        // The failure has to arrive as an AuthenticationException, or OAuth2AuthenticationFailureHandler never sees it
        // and the unknown-account case surfaces as a 500 instead of a redirect back to the login page.
        assertThatThrownBy(
            () -> SocialUserResolver.resolveInvitedUser(
                userService, EMAIL, "Some", "One", "https://example.com/avatar.png", "GOOGLE", "provider-id"))
                    .isInstanceOf(OAuth2AuthenticationException.class)
                    .hasCause(illegalStateException);
    }

    private static Stream<Arguments> emailVerifiedValues() {
        return Stream.of(
            Arguments.of(true, true, false),
            Arguments.of("true", true, false),
            Arguments.of("TRUE", true, false),
            Arguments.of(false, false, true),
            Arguments.of("false", false, true),
            Arguments.of("False", false, true),
            Arguments.of(null, false, false),
            Arguments.of("other", false, false));
    }

    @Test
    void testResolveUserTurnsAnyFailureIntoARejectedSignIn() {
        UserService userService = mock(UserService.class);

        DataIntegrityViolationException dataIntegrityViolationException = new DataIntegrityViolationException(
            "value too long");

        when(
            userService.findOrCreateSocialUser(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyBoolean(),
                anyString(), nullable(Long.class)))
                    .thenThrow(dataIntegrityViolationException);

        assertThatThrownBy(
            () -> SocialUserResolver.resolveInvitedUser(
                userService, EMAIL, "Some", "One", "https://example.com/avatar.png", "GOOGLE", "provider-id"))
                    .isInstanceOf(OAuth2AuthenticationException.class)
                    .hasCause(dataIntegrityViolationException);
    }
}
