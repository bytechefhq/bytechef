/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso;

import com.bytechef.security.web.authentication.TenantUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class SsoSecurityContextUtils {

    private SsoSecurityContextUtils() {
    }

    public static Authentication createAuthentication(TenantUser tenantUser, Authentication providerAuthentication) {
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
            tenantUser, null, tenantUser.getAuthorities());

        authentication.setDetails(providerAuthentication.getDetails());

        return authentication;
    }

    public static void saveAuthentication(
        Authentication authentication, HttpServletRequest request, HttpServletResponse response) {

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        HttpSessionSecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

        securityContextRepository.saveContext(securityContext, request, response);
    }
}
