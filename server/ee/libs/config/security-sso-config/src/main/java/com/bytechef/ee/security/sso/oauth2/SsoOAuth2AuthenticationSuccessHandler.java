/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.oauth2;

import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.ee.security.sso.SsoSecurityContextUtils;
import com.bytechef.ee.security.sso.SsoTenantUserResolver;
import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.oauth2.SignedInSession;
import com.bytechef.security.web.oauth2.SocialAccountLink;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SsoOAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(SsoOAuth2AuthenticationSuccessHandler.class);

    private final RememberMeServices rememberMeServices;
    private final SsoTenantUserResolver ssoTenantUserResolver;
    private final TenantService tenantService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SsoOAuth2AuthenticationSuccessHandler(
        AuthorityService authorityService, RememberMeServices rememberMeServices, TenantService tenantService,
        UserService userService) {

        this.rememberMeServices = rememberMeServices;
        this.ssoTenantUserResolver = new SsoTenantUserResolver(authorityService, tenantService);
        this.tenantService = tenantService;
        this.userService = userService;
    }

    @Override
    public void onAuthenticationSuccess(
        HttpServletRequest request, HttpServletResponse response, Authentication authentication)
        throws IOException {

        if (SocialAccountLink.complete(request, response)) {
            return;
        }

        boolean signedIn;

        try {
            signedIn = signIn(request, response, authentication);
        } catch (RuntimeException runtimeException) {
            log.warn("Refusing an SSO sign-in because of {}", runtimeException.getClass());

            log.debug("SSO sign-in failed", runtimeException);

            signedIn = false;
        }

        if (signedIn) {
            response.sendRedirect("/oauth2/redirect");
        } else {
            rejectSignIn(request, response);
        }
    }

    private void rejectSignIn(HttpServletRequest request, HttpServletResponse response) throws IOException {
        SignedInSession.end(request);

        rememberMeServices.loginFail(request, response);

        SecurityContextHolder.clearContext();

        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        response.sendRedirect("/login?error=oauth2");
    }

    private static Optional<SsoRegistration> fetchSsoRegistration(Authentication authentication) {
        if (authentication instanceof OAuth2AuthenticationToken oAuth2AuthenticationToken) {
            return SsoRegistration.parse(oAuth2AuthenticationToken.getAuthorizedClientRegistrationId());
        }

        return Optional.empty();
    }

    private static Optional<TenantUser> fetchSocialTenantUser(Authentication authentication) {
        if (authentication.getPrincipal() instanceof OAuth2User oAuth2User &&
            oAuth2User instanceof TenantPrincipal tenantPrincipal) {

            return Optional.of(
                new TenantUser(oAuth2User.getName(), "", oAuth2User.getAuthorities(), tenantPrincipal.getTenantId()));
        }

        return Optional.empty();
    }

    private Optional<TenantUser> resolveTenantUser(Authentication authentication) {
        Optional<SsoRegistration> ssoRegistrationOptional = fetchSsoRegistration(authentication);

        if (ssoRegistrationOptional.isEmpty()) {
            return fetchSocialTenantUser(authentication);
        }

        String login = authentication.getName();
        SsoRegistration ssoRegistration = ssoRegistrationOptional.get();

        String tenantId = ssoRegistration.tenantId();

        return SsoTenants.callInTenant(tenantId, () -> userService.fetchUserByLogin(login))
            .flatMap(user -> ssoTenantUserResolver.resolveTenantUser(user, tenantId));
    }

    private boolean signIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        Optional<TenantUser> optionalTenantUser = resolveTenantUser(authentication);

        if (optionalTenantUser.isEmpty()) {
            return false;
        }

        TenantUser tenantUser = optionalTenantUser.get();

        Authentication tenantUserAuthentication = SsoSecurityContextUtils.createAuthentication(
            tenantUser, authentication);

        if (tenantService.isMultiTenantEnabled()) {
            HttpSession session = request.getSession();

            session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantUser.getTenantId());

            SsoSecurityContextUtils.saveAuthentication(tenantUserAuthentication, request, response);
        }

        rememberMeServices.loginSuccess(request, response, tenantUserAuthentication);

        return true;
    }
}
