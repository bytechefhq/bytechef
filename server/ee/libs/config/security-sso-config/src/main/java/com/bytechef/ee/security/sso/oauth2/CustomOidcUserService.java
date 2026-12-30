/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.oauth2;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoEmailPolicy;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.oauth2.CustomOidcUser;
import com.bytechef.security.web.oauth2.SocialUserResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/**
 * Enterprise OIDC user service for SSO login: like the CE {@code SocialOidcUserService}, but for a per-tenant external
 * identity provider (registration id {@code sso-{id}}) it reads that provider's {@code autoProvision} and
 * {@code defaultAuthority} from the {@code IdentityProvider} record instead of using the social-login defaults.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
public class CustomOidcUserService extends OidcUserService {

    private static final String EMAIL_NOT_ACCEPTED_ERROR_CODE = "email_not_accepted";
    private static final String SIGN_IN_FAILED_ERROR_CODE = "sign_in_failed";
    private static final String SSO_PREFIX = "sso-";

    private final AuthorityService authorityService;
    private final IdentityProviderService identityProviderService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public CustomOidcUserService(
        AuthorityService authorityService, IdentityProviderService identityProviderService, UserService userService) {

        this.authorityService = authorityService;
        this.identityProviderService = identityProviderService;
        this.userService = userService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);

        if (oidcUser == null) {
            throw new OAuth2AuthenticationException("No user returned by OIDC provider");
        }

        String email = oidcUser.getEmail();

        if (email == null) {
            throw new OAuth2AuthenticationException("Email not available from OIDC provider");
        }

        String registrationId = userRequest.getClientRegistration()
            .getRegistrationId();

        try {
            return resolveUser(oidcUser, email, registrationId);
        } catch (AuthenticationException authenticationException) {
            throw authenticationException;
        } catch (RuntimeException runtimeException) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error(SIGN_IN_FAILED_ERROR_CODE), "OIDC sign-in failed", runtimeException);
        }
    }

    private static boolean isEmailUnverified(OidcUser oidcUser) {
        Object emailVerified = oidcUser.getClaims()
            .get(StandardClaimNames.EMAIL_VERIFIED);

        return emailVerified != null && "false".equalsIgnoreCase(emailVerified.toString());
    }

    private OidcUser resolveUser(OidcUser oidcUser, String email, String registrationId) {
        String authProvider = registrationId.toUpperCase(Locale.ROOT);

        boolean autoProvision = false;
        String defaultAuthority = AuthorityConstants.USER;
        Long identityProviderId = null;

        if (registrationId.startsWith(SSO_PREFIX)) {
            identityProviderId = Long.valueOf(registrationId.substring(SSO_PREFIX.length()));

            IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);

            if (isEmailUnverified(oidcUser) || !SsoEmailPolicy.isAccepted(identityProvider, email)) {
                throw new OAuth2AuthenticationException(
                    new OAuth2Error(EMAIL_NOT_ACCEPTED_ERROR_CODE),
                    "The email is not verified or outside the domains of identity provider " + identityProviderId);
            }

            autoProvision = identityProvider.isAutoProvision();
            defaultAuthority = identityProvider.getDefaultAuthority();
        }

        User user = SocialUserResolver.resolveUser(
            userService, email, oidcUser.getGivenName(), oidcUser.getFamilyName(), oidcUser.getPicture(), authProvider,
            oidcUser.getSubject(), autoProvision, defaultAuthority, identityProviderId);

        List<SimpleGrantedAuthority> grantedAuthorities = user.getAuthorityIds()
            .stream()
            .map(authorityService::fetchAuthority)
            .map(Optional::get)
            .map(Authority::getName)
            .map(SimpleGrantedAuthority::new)
            .toList();

        return new CustomOidcUser(user.getLogin(), grantedAuthorities, oidcUser);
    }
}
