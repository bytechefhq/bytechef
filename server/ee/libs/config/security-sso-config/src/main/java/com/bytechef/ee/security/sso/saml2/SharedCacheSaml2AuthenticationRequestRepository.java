/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.saml2.core.Saml2ParameterNames;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;
import org.springframework.security.saml2.provider.service.authentication.Saml2RedirectAuthenticationRequest;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.web.Saml2AuthenticationRequestRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SharedCacheSaml2AuthenticationRequestRepository
    implements Saml2AuthenticationRequestRepository<AbstractSaml2AuthenticationRequest> {

    public static final String AUTHENTICATION_REQUESTS_CACHE =
        "com.bytechef.ee.security.sso.saml2.SharedCacheSaml2AuthenticationRequestRepository.authenticationRequests";

    private static final String AUTHENTICATION_REQUEST_URI = "authenticationRequestUri";
    private static final String ID = "id";
    private static final String RELYING_PARTY_REGISTRATION_ID = "relyingPartyRegistrationId";
    private static final String SAML_REQUEST = "samlRequest";

    private final CacheManager cacheManager;

    @SuppressFBWarnings("EI")
    public SharedCacheSaml2AuthenticationRequestRepository(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @Override
    public @Nullable AbstractSaml2AuthenticationRequest loadAuthenticationRequest(HttpServletRequest request) {
        String relayState = request.getParameter(Saml2ParameterNames.RELAY_STATE);

        if (relayState == null) {
            return null;
        }

        Map<?, ?> attributes = getCache().get(relayState, Map.class);

        if (attributes == null) {
            return null;
        }

        String authenticationRequestUri = (String) attributes.get(AUTHENTICATION_REQUEST_URI);

        RelyingPartyRegistration relyingPartyRegistration = RelyingPartyRegistration
            .withRegistrationId((String) attributes.get(RELYING_PARTY_REGISTRATION_ID))
            .assertingPartyMetadata(assertingPartyMetadata -> assertingPartyMetadata
                .entityId(authenticationRequestUri)
                .singleSignOnServiceLocation(authenticationRequestUri))
            .build();

        return Saml2RedirectAuthenticationRequest.withRelyingPartyRegistration(relyingPartyRegistration)
            .id((String) attributes.get(ID))
            .relayState(relayState)
            .samlRequest((String) attributes.get(SAML_REQUEST))
            .build();
    }

    @Override
    public @Nullable AbstractSaml2AuthenticationRequest removeAuthenticationRequest(
        HttpServletRequest request, HttpServletResponse response) {

        AbstractSaml2AuthenticationRequest authenticationRequest = loadAuthenticationRequest(request);

        if (authenticationRequest != null) {
            getCache().evict(Objects.requireNonNull(authenticationRequest.getRelayState()));
        }

        return authenticationRequest;
    }

    @Override
    public void saveAuthenticationRequest(
        AbstractSaml2AuthenticationRequest authenticationRequest, HttpServletRequest request,
        HttpServletResponse response) {

        String relayState = Objects.requireNonNull(authenticationRequest.getRelayState(), "relayState");

        getCache().put(
            relayState,
            Map.of(
                AUTHENTICATION_REQUEST_URI, authenticationRequest.getAuthenticationRequestUri(),
                ID, Objects.requireNonNull(authenticationRequest.getId(), "id"),
                RELYING_PARTY_REGISTRATION_ID,
                Objects.requireNonNull(authenticationRequest.getRelyingPartyRegistrationId(), "registrationId"),
                SAML_REQUEST, authenticationRequest.getSamlRequest()));
    }

    private Cache getCache() {
        return Objects.requireNonNull(cacheManager.getCache(AUTHENTICATION_REQUESTS_CACHE), "cache");
    }
}
