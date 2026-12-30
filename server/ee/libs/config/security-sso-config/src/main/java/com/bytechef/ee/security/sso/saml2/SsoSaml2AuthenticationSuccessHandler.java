/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoEmailPolicy;
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.ee.security.sso.SsoSecurityContextUtils;
import com.bytechef.ee.security.sso.SsoTenantUserResolver;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SsoSaml2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(SsoSaml2AuthenticationSuccessHandler.class);

    private final IdentityProviderService identityProviderService;
    private final RememberMeServices rememberMeServices;
    private final SsoTenantUserResolver ssoTenantUserResolver;
    private final SsoTenants ssoTenants;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SsoSaml2AuthenticationSuccessHandler(
        AuthorityService authorityService, IdentityProviderService identityProviderService,
        RememberMeServices rememberMeServices, TenantService tenantService, UserService userService) {

        this.identityProviderService = identityProviderService;
        this.rememberMeServices = rememberMeServices;
        this.ssoTenantUserResolver = new SsoTenantUserResolver(authorityService, tenantService, userService);
        this.ssoTenants = new SsoTenants(tenantService);
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public void onAuthenticationSuccess(
        HttpServletRequest request, HttpServletResponse response, Authentication authentication)
        throws IOException {

        boolean signedIn;

        try {
            signedIn = signIn(request, response, authentication);
        } catch (RuntimeException runtimeException) {
            log.warn("Refusing a SAML sign-in because of {}", runtimeException.getClass());

            log.debug("SAML sign-in failed", runtimeException);

            signedIn = false;
        }

        if (signedIn) {
            response.sendRedirect("/oauth2/redirect");
        } else {
            rejectSignIn(request, response);
        }
    }

    private boolean signIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        Optional<TenantUser> optionalTenantUser = resolveTenantUser(authentication);

        if (optionalTenantUser.isEmpty()) {
            return false;
        }

        TenantUser tenantUser = optionalTenantUser.get();

        if (tenantService.isMultiTenantEnabled()) {
            HttpSession session = request.getSession();

            session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantUser.getTenantId());
        }

        Authentication tenantUserAuthentication = SsoSecurityContextUtils.createAuthentication(
            tenantUser, authentication);

        SsoSecurityContextUtils.saveAuthentication(tenantUserAuthentication, request, response);

        rememberMeServices.loginSuccess(request, response, tenantUserAuthentication);

        return true;
    }

    private static Optional<SsoRegistration> fetchSsoRegistration(Authentication authentication) {
        if (authentication instanceof Saml2AssertionAuthentication saml2AssertionAuthentication) {
            return SsoRegistration.parse(saml2AssertionAuthentication.getRelyingPartyRegistrationId())
                .filter(SsoRegistration::saml);
        }

        return Optional.empty();
    }

    private Optional<TenantUser> resolveTenantUser(Authentication authentication) {
        Optional<SsoRegistration> ssoRegistrationOptional = fetchSsoRegistration(authentication);

        if (ssoRegistrationOptional.isEmpty()) {
            return Optional.empty();
        }

        SsoRegistration ssoRegistration = ssoRegistrationOptional.get();
        Saml2AuthenticatedPrincipal principal = (Saml2AuthenticatedPrincipal) Objects.requireNonNull(
            authentication.getPrincipal(), "principal");

        String tenantId = ssoRegistration.tenantId();

        return SsoTenants.callInTenant(tenantId, () -> findOrCreateUser(ssoRegistration, principal))
            .flatMap(user -> ssoTenantUserResolver.resolveTenantUser(user, tenantId));
    }

    private Optional<User> findOrCreateUser(SsoRegistration ssoRegistration, Saml2AuthenticatedPrincipal principal) {
        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(
            ssoRegistration.identityProviderId());

        String email = extractEmail(principal);

        if (!SsoEmailPolicy.isAccepted(identityProvider, email)) {
            log.warn(
                "Refusing a SAML sign-in: the email is missing or outside the domains of identity provider {}",
                identityProvider.getId());

            return Optional.empty();
        }

        if (ssoTenants.isUsedInAnotherTenant(email, ssoRegistration.tenantId())) {
            log.warn("Refusing a SAML sign-in: the email is used in another tenant");

            return Optional.empty();
        }

        String firstName = extractFirstAttribute(
            principal, "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/givenname");
        String lastName = extractFirstAttribute(
            principal, "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/surname");

        return Optional.of(
            userService.findOrCreateSocialUser(
                email, firstName, lastName, null, ssoRegistration.getAuthProvider(), principal.getName(),
                identityProvider.isAutoProvision(), identityProvider.getDefaultAuthority(), identityProvider.getId()));
    }

    private void rejectSignIn(HttpServletRequest request, HttpServletResponse response) throws IOException {

        rememberMeServices.loginFail(request, response);

        SecurityContextHolder.clearContext();

        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        response.sendRedirect("/login?error=saml");
    }

    private String extractEmail(Saml2AuthenticatedPrincipal principal) {
        List<Object> emailAttributes = principal.getAttribute(
            "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress");

        if (emailAttributes != null && !emailAttributes.isEmpty()) {
            return emailAttributes.getFirst()
                .toString();
        }

        return principal.getName();
    }

    private String extractFirstAttribute(Saml2AuthenticatedPrincipal principal, String attributeName) {
        List<Object> attributes = principal.getAttribute(attributeName);

        if (attributes != null && !attributes.isEmpty()) {
            return attributes.getFirst()
                .toString();
        }

        return null;
    }
}
