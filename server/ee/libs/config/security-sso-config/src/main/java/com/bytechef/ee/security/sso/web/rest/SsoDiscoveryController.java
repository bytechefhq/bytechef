/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.web.rest;

import com.bytechef.ee.platform.user.facade.SsoDiscoveryFacade;
import com.bytechef.ee.platform.user.facade.SsoDiscoveryFacade.SsoDiscovery;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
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

    private final SsoDiscoveryFacade ssoDiscoveryFacade;

    @SuppressFBWarnings("EI")
    SsoDiscoveryController(SsoDiscoveryFacade ssoDiscoveryFacade) {
        this.ssoDiscoveryFacade = ssoDiscoveryFacade;
    }

    @PostMapping("/sso/discover")
    ResponseEntity<SsoDiscoveryResponse> discover(@RequestBody SsoDiscoveryRequest request) {
        return ResponseEntity.ok(toResponse(ssoDiscoveryFacade.discoverByEmail(request.email())));
    }

    @GetMapping("/sso/discover-by-name")
    ResponseEntity<SsoDiscoveryResponse> discoverByName(@RequestParam String company) {
        return ResponseEntity.ok(toResponse(ssoDiscoveryFacade.discoverByCompanyName(company)));
    }

    private static SsoDiscoveryResponse toResponse(Optional<SsoDiscovery> ssoDiscoveryOptional) {
        return ssoDiscoveryOptional
            .map(ssoDiscovery -> new SsoDiscoveryResponse(ssoDiscovery.signInPath(), ssoDiscovery.providerName()))
            .orElseGet(() -> new SsoDiscoveryResponse(null, null));
    }

    record SsoDiscoveryRequest(String email) {
    }

    record SsoDiscoveryResponse(String redirectUrl, String providerName) {
    }
}
