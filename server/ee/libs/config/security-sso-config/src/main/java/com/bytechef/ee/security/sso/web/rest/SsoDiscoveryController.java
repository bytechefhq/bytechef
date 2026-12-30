/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.web.rest;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.security.sso.SsoTenants;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for SSO discovery. Given an email address or company name, returns the redirect URL for the matching
 * identity provider (if one is configured for the email's domain or company name).
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("/api")
@ConditionalOnEEVersion
final class SsoDiscoveryController {

    private final IdentityProviderService identityProviderService;
    private final SsoTenants ssoTenants;

    @SuppressFBWarnings("EI")
    SsoDiscoveryController(
        ObjectProvider<IdentityProviderService> identityProviderServiceProvider, TenantService tenantService) {

        this.identityProviderService = identityProviderServiceProvider.getIfAvailable();
        this.ssoTenants = new SsoTenants(tenantService);
    }

    @PostMapping("/sso/discover")
    ResponseEntity<SsoDiscoveryResponse> discover(@RequestBody SsoDiscoveryRequest request) {
        String email = request.email();

        if (identityProviderService == null || email == null || !email.contains("@")) {
            return ResponseEntity.ok(new SsoDiscoveryResponse(null, null));
        }

        String domain = email.substring(email.lastIndexOf('@') + 1);

        SsoDiscoveryResponse response = ssoTenants.fetchTenantIdByUsername(email)
            .map(tenantId -> SsoTenants.callInTenant(
                tenantId, () -> createResponse(identityProviderService.fetchByDomain(domain))))
            .orElseGet(() -> new SsoDiscoveryResponse(null, null));

        return ResponseEntity.ok(response);
    }

    @GetMapping("/sso/discover-by-name")
    ResponseEntity<SsoDiscoveryResponse> discoverByName(@RequestParam String company) {
        if (identityProviderService == null || company == null || company.isBlank() ||
            ssoTenants.isMultiTenantEnabled()) {

            return ResponseEntity.ok(new SsoDiscoveryResponse(null, null));
        }

        return ResponseEntity.ok(createResponse(identityProviderService.fetchByName(company.trim())));
    }

    private static SsoDiscoveryResponse createResponse(Optional<IdentityProvider> identityProviderOptional) {
        return identityProviderOptional.filter(IdentityProvider::isEnabled)
            .map(identityProvider -> {
                SsoRegistration ssoRegistration = SsoRegistration.of(identityProvider);

                return new SsoDiscoveryResponse(ssoRegistration.getSignInPath(), identityProvider.getName());
            })
            .orElseGet(() -> new SsoDiscoveryResponse(null, null));
    }

    record SsoDiscoveryRequest(String email) {
    }

    record SsoDiscoveryResponse(String redirectUrl, String providerName) {
    }
}
