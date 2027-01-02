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

import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.platform.user.exception.InvalidEmailException;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * Resolves the ByteChef user behind an external identity, shared by every login path that maps a provider identity onto
 * an internal user so they cannot drift apart: OIDC (Google), plain OAuth2 (GitHub), and the enterprise SSO path.
 *
 * <p>
 * Its one behavioural job is to turn a refused provisioning attempt into an authentication failure. {@code UserService}
 * signals that with an {@link IllegalStateException}, which is not an {@code AuthenticationException} — left unwrapped
 * it escapes the filter chain, so the caller gets a 500 instead of a redirect back to the login page.
 *
 * @author Ivica Cardic
 */
public final class SocialUserResolver {

    private static final String EMAIL_NOT_ACCEPTED_ERROR_CODE = "email_not_accepted";
    private static final String ACCOUNT_NOT_PROVISIONED_ERROR_CODE = "account_not_provisioned";
    private static final String SIGN_IN_FAILED_ERROR_CODE = "sign_in_failed";

    private static final String EMAIL = "email";
    private static final String EMAIL_VERIFIED = "email_verified";

    private static final Logger log = LoggerFactory.getLogger(SocialUserResolver.class);

    private SocialUserResolver() {
    }

    public static @Nullable String getEmailUnlessUnverified(Map<String, Object> claims) {
        return isEmailUnverified(claims) ? null : getEmail(claims);
    }

    public static @Nullable String getVerifiedEmail(Map<String, Object> claims) {
        String emailVerified = getEmailVerified(claims);

        return emailVerified.equals("true") ? getEmail(claims) : null;
    }

    static void refuseUnverifiedEmail(String registrationId, Map<String, Object> claims) {
        if (isEmailUnverified(claims)) {
            logRefusedUnverifiedEmail(registrationId, claims);

            throw new OAuth2AuthenticationException(
                new OAuth2Error(EMAIL_NOT_ACCEPTED_ERROR_CODE),
                "The email is not verified by the provider " + registrationId);
        }
    }

    public static void logRefusedUnverifiedEmail(String registrationId, Map<String, Object> claims) {
        if (isEmailUnverified(claims)) {
            log.warn("Refusing a sign-in through {}: the provider sent email_verified false", registrationId);
        }
    }

    /**
     * Resolves a social-login identity: social login signs an invited user in rather than provisioning a new one, so
     * auto-provisioning is off and an unknown email is rejected. The two are coupled — the authority this path asks for
     * is {@code ROLE_ADMIN}, so provisioning here would let anyone holding an account at the configured provider, on
     * any email domain, self-escalate to instance admin. An email that already has a ByteChef account keeps the
     * authorities it already holds.
     */
    static User resolveInvitedUser(
        UserService userService, @Nullable String email, String firstName, String lastName, String imageUrl,
        String authProvider, String providerId) {

        return resolveUser(
            userService, email, firstName, lastName, imageUrl, authProvider, providerId, false,
            AuthorityConstants.ADMIN, null);
    }

    /**
     * Resolves an identity under caller-chosen provisioning settings, for the SSO path where they come from the
     * tenant's {@code IdentityProvider} record. Both are passed through untouched — an administrator who turned
     * auto-provisioning off gets a rejected login rather than a provisioned account.
     */
    public static User resolveUser(
        UserService userService, @Nullable String email, String firstName, String lastName, String imageUrl,
        String authProvider, String providerId, boolean autoProvision, String defaultAuthority,
        @Nullable Long identityProviderId) {

        try {
            return userService.findOrCreateSocialUser(
                email, firstName, lastName, imageUrl, authProvider, providerId, autoProvision, defaultAuthority,
                identityProviderId);
        } catch (IllegalStateException illegalStateException) {
            String description = email == null
                ? "The provider " + authProvider + " supplied no verified email address"
                : "No ByteChef account exists for " + email;

            throw new OAuth2AuthenticationException(
                new OAuth2Error(ACCOUNT_NOT_PROVISIONED_ERROR_CODE, description, null), illegalStateException);
        } catch (RuntimeException runtimeException) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error(SIGN_IN_FAILED_ERROR_CODE), "The sign-in failed", runtimeException);
        }
    }

    public static TenantUser resolveSocialUser(
        AuthorityService authorityService, UserRegistrationFacade userRegistrationFacade,
        SocialUserDTO socialUserDTO) {

        try {
            TenantUserDTO tenantUserDTO = signInOrLinkSocialUser(userRegistrationFacade, socialUserDTO);

            return TenantContext.callWithTenantId(
                tenantUserDTO.tenantId(),
                () -> createTenantUser(authorityService, tenantUserDTO.user(), tenantUserDTO.tenantId()));
        } catch (OAuth2AuthenticationException oAuth2AuthenticationException) {
            throw oAuth2AuthenticationException;
        } catch (AccountResourceException accountResourceException) {
            String errorCode = SocialLoginErrorCode.fetchByErrorKey(accountResourceException.getErrorKey())
                .map(SocialLoginErrorCode::getCode)
                .orElse(SIGN_IN_FAILED_ERROR_CODE);

            log.info(
                "Refusing a {} sign-in: {}", socialUserDTO.authProvider(), accountResourceException.getMessage());

            throw new OAuth2AuthenticationException(
                new OAuth2Error(errorCode), "The sign-in was refused", accountResourceException);
        } catch (RuntimeException runtimeException) {
            logFailure(socialUserDTO.authProvider(), runtimeException);

            throw new OAuth2AuthenticationException(
                new OAuth2Error(SIGN_IN_FAILED_ERROR_CODE), "The sign-in failed", runtimeException);
        }
    }

    private static TenantUser createTenantUser(AuthorityService authorityService, User user, String tenantId) {
        List<SimpleGrantedAuthority> grantedAuthorities = user.getAuthorityIds()
            .stream()
            .map(authorityId -> authorityService.fetchAuthority(authorityId)
                .orElseThrow(() -> new IllegalStateException(
                    "Unknown authority id " + authorityId + " for user " + user.getId())))
            .map(Authority::getName)
            .map(SimpleGrantedAuthority::new)
            .toList();

        return new TenantUser(user.getLogin(), "", grantedAuthorities, tenantId);
    }

    private static void logFailure(String authProvider, RuntimeException runtimeException) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(runtimeException);

        if (cause instanceof IllegalStateException) {
            log.warn("Refusing a {} sign-in: {}", authProvider, cause.getMessage());
        } else if (cause instanceof InvalidEmailException) {
            log.warn("Refusing a {} sign-in: its email address or domain is not accepted", authProvider);
        } else {
            log.error("A {} sign-in failed", authProvider, runtimeException);
        }
    }

    private static TenantUserDTO signInOrLinkSocialUser(
        UserRegistrationFacade userRegistrationFacade, SocialUserDTO socialUserDTO) {

        if (SocialAccountLink.isRequested()) {
            SocialAccountLink.SignedInUser signedInUser = SocialAccountLink.getSignedInUser();

            return userRegistrationFacade.linkSocialUser(
                socialUserDTO, signedInUser.tenantId(), signedInUser.login());
        }

        return userRegistrationFacade.signInSocialUser(
            socialUserDTO, SocialRegistrationAuthorizationRequestRepository.isRegistration());
    }

    private static @Nullable String getEmail(Map<String, Object> claims) {
        return claims.get(EMAIL) instanceof String email ? email : null;
    }

    private static boolean isEmailUnverified(Map<String, Object> claims) {
        String emailVerified = getEmailVerified(claims);

        return emailVerified.equals("false");
    }

    private static String getEmailVerified(Map<String, Object> claims) {
        return UserIdentifierUtils.normalize(String.valueOf(claims.get(EMAIL_VERIFIED)));
    }
}
