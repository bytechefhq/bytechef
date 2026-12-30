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
import com.bytechef.ee.security.sso.SsoTenantUserResolver;
import com.bytechef.platform.user.constant.UserConstants;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SsoSaml2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(SsoSaml2AuthenticationSuccessHandler.class);

    private final IdentityProviderService identityProviderService;
    private final RememberMeServices rememberMeServices;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
    private final SsoTenantUserResolver ssoTenantUserResolver;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SsoSaml2AuthenticationSuccessHandler(
        AuthorityService authorityService, IdentityProviderService identityProviderService,
        RememberMeServices rememberMeServices, TenantService tenantService, UserService userService) {

        this.identityProviderService = identityProviderService;
        this.rememberMeServices = rememberMeServices;
        this.ssoTenantUserResolver = new SsoTenantUserResolver(authorityService, tenantService, userService);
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
        Optional<IdentityProvider> optionalIdentityProvider = fetchIdentityProvider(authentication);

        if (optionalIdentityProvider.isEmpty()) {
            return false;
        }

        IdentityProvider identityProvider = optionalIdentityProvider.get();
        Saml2AuthenticatedPrincipal principal = (Saml2AuthenticatedPrincipal) Objects.requireNonNull(
            authentication.getPrincipal(), "principal");

        String email = extractEmail(principal);

        if (!SsoEmailPolicy.isAccepted(identityProvider, email)) {
            log.warn(
                "Refusing a SAML sign-in: the email is missing or outside the domains of identity provider {}",
                identityProvider.getId());

            return false;
        }

        String firstName = extractFirstAttribute(
            principal, "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/givenname");
        String lastName = extractFirstAttribute(
            principal, "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/surname");

        User user = userService.findOrCreateSocialUser(
            email, firstName, lastName, null, UserConstants.AUTH_PROVIDER_SAML + "-" + identityProvider.getId(),
            principal.getName(), identityProvider.isAutoProvision(), identityProvider.getDefaultAuthority(),
            identityProvider.getId());

        Optional<TenantUser> optionalTenantUser = ssoTenantUserResolver.resolveTenantUser(user);

        if (optionalTenantUser.isEmpty()) {
            return false;
        }

        TenantUser tenantUser = optionalTenantUser.get();

        if (tenantService.isMultiTenantEnabled()) {
            HttpSession session = request.getSession();

            session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantUser.getTenantId());
        }

        Authentication tenantUserAuthentication = UsernamePasswordAuthenticationToken.authenticated(
            tenantUser, null, tenantUser.getAuthorities());

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(tenantUserAuthentication);

        SecurityContextHolder.setContext(securityContext);

        securityContextRepository.saveContext(securityContext, request, response);

        rememberMeServices.loginSuccess(request, response, tenantUserAuthentication);

        return true;
    }

    private Optional<IdentityProvider> fetchIdentityProvider(Authentication authentication) {
        if (!(authentication instanceof Saml2AssertionAuthentication saml2AssertionAuthentication)) {
            return Optional.empty();
        }

        String registrationId = saml2AssertionAuthentication.getRelyingPartyRegistrationId();

        if (registrationId == null
            || !registrationId.startsWith(DynamicRelyingPartyRegistrationRepository.SAML_PREFIX)) {

            return Optional.empty();
        }

        long identityProviderId = Long.parseLong(
            registrationId.substring(DynamicRelyingPartyRegistrationRepository.SAML_PREFIX.length()));

        return Optional.of(identityProviderService.getIdentityProvider(identityProviderId));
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
