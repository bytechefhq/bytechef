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
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.oauth2.CustomOidcUser;
import com.bytechef.security.web.oauth2.SocialOidcUser;
import com.bytechef.security.web.oauth2.SocialUserResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/**
 * Enterprise OIDC user service for SSO login: like the CE {@code SocialOidcUserService}, but for a per-tenant external
 * identity provider (see {@link SsoRegistration}) it reads that provider's {@code autoProvision} and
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

    private final AuthorityService authorityService;
    private final IdentityProviderService identityProviderService;
    private final UserRegistrationFacade userRegistrationFacade;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public CustomOidcUserService(
        AuthorityService authorityService, IdentityProviderService identityProviderService,
        UserRegistrationFacade userRegistrationFacade, UserService userService) {

        this.authorityService = authorityService;
        this.identityProviderService = identityProviderService;
        this.userRegistrationFacade = userRegistrationFacade;
        this.userService = userService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);

        if (oidcUser == null) {
            throw new OAuth2AuthenticationException("No user returned by OIDC provider");
        }

        String registrationId = userRequest.getClientRegistration()
            .getRegistrationId();

        try {
            return resolveUser(oidcUser, registrationId);
        } catch (AuthenticationException authenticationException) {
            throw authenticationException;
        } catch (RuntimeException runtimeException) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error(SIGN_IN_FAILED_ERROR_CODE), "OIDC sign-in failed", runtimeException);
        }
    }

    private OidcUser createOidcUser(OidcUser oidcUser, @Nullable String email, User user) {
        List<SimpleGrantedAuthority> grantedAuthorities = user.getAuthorityIds()
            .stream()
            .map(authorityService::fetchAuthority)
            .map(Optional::get)
            .map(Authority::getName)
            .map(SimpleGrantedAuthority::new)
            .toList();

        return new CustomOidcUser(user.getLogin(), grantedAuthorities, oidcUser, email != null);
    }

    private OidcUser resolveSocialUser(OidcUser oidcUser, String registrationId) {
        String email = SocialUserResolver.getVerifiedEmail(oidcUser.getClaims());

        SocialUserDTO socialUserDTO = new SocialUserDTO(
            registrationId.toUpperCase(Locale.ROOT), oidcUser.getSubject(), email, oidcUser.getGivenName(),
            oidcUser.getFamilyName(), oidcUser.getPicture());

        TenantUser tenantUser = SocialUserResolver.resolveSocialUser(
            authorityService, userRegistrationFacade, socialUserDTO);

        return new SocialOidcUser(tenantUser, oidcUser, email != null);
    }

    private OidcUser resolveSsoUser(
        OidcUser oidcUser, String registrationId, SsoRegistration ssoRegistration) {

        String email = SocialUserResolver.getEmailUnlessUnverified(oidcUser.getClaims());
        long identityProviderId = ssoRegistration.identityProviderId();

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(identityProviderId);

        if (!SsoEmailPolicy.isAccepted(identityProvider, email)) {
            SocialUserResolver.logRefusedUnverifiedEmail(registrationId, oidcUser.getClaims());

            throw new OAuth2AuthenticationException(
                new OAuth2Error(EMAIL_NOT_ACCEPTED_ERROR_CODE),
                "The email is not verified or outside the domains of identity provider " + identityProviderId);
        }

        User user = SocialUserResolver.resolveUser(
            userService, email, oidcUser.getGivenName(), oidcUser.getFamilyName(), oidcUser.getPicture(),
            ssoRegistration.getAuthProvider(), oidcUser.getSubject(), identityProvider.isAutoProvision(),
            identityProvider.getDefaultAuthority(), identityProviderId);

        return createOidcUser(oidcUser, email, user);
    }

    private OidcUser resolveUser(OidcUser oidcUser, String registrationId) {
        Optional<SsoRegistration> ssoRegistrationOptional = SsoRegistration.parse(registrationId);

        if (ssoRegistrationOptional.isEmpty()) {
            return resolveSocialUser(oidcUser, registrationId);
        }

        SsoRegistration ssoRegistration = ssoRegistrationOptional.get();

        return SsoTenants.callInTenant(
            ssoRegistration.tenantId(), () -> resolveSsoUser(oidcUser, registrationId, ssoRegistration));
    }
}
