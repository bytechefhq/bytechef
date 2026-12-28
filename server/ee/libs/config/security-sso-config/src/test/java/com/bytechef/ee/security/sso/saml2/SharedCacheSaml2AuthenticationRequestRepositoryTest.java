/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;
import org.springframework.security.saml2.provider.service.authentication.Saml2RedirectAuthenticationRequest;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SharedCacheSaml2AuthenticationRequestRepositoryTest {

    private static final String RELAY_STATE = "relay-state";

    private final ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void testAnotherNodeLoadsTheRequestByItsRelayState() {
        save();

        AbstractSaml2AuthenticationRequest authenticationRequest = Objects.requireNonNull(
            repository().loadAuthenticationRequest(request(RELAY_STATE)));

        assertThat(authenticationRequest.getAuthenticationRequestUri()).isEqualTo("https://idp.example.com/sso");
        assertThat(authenticationRequest.getId()).isEqualTo("request-id");
        assertThat(authenticationRequest.getRelayState()).isEqualTo(RELAY_STATE);
        assertThat(authenticationRequest.getRelyingPartyRegistrationId()).isEqualTo("saml-1");
        assertThat(authenticationRequest.getSamlRequest()).isEqualTo("saml-request");
    }

    @Test
    void testARemovedRequestIsGone() {
        save();

        assertThat(repository().removeAuthenticationRequest(request(RELAY_STATE), response)).isNotNull();
        assertThat(repository().loadAuthenticationRequest(request(RELAY_STATE))).isNull();
        assertThat(repository().removeAuthenticationRequest(request(RELAY_STATE), response)).isNull();
    }

    @Test
    void testAMissingOrUnknownRelayStateLoadsNothing() {
        save();

        assertThat(repository().loadAuthenticationRequest(request(null))).isNull();
        assertThat(repository().loadAuthenticationRequest(request("other"))).isNull();
        assertThat(repository().removeAuthenticationRequest(request(null), response)).isNull();
    }

    private SharedCacheSaml2AuthenticationRequestRepository repository() {
        return new SharedCacheSaml2AuthenticationRequestRepository(cacheManager);
    }

    private static MockHttpServletRequest request(String relayState) {
        MockHttpServletRequest request = new MockHttpServletRequest();

        if (relayState != null) {
            request.setParameter("RelayState", relayState);
        }

        return request;
    }

    private void save() {
        RelyingPartyRegistration relyingPartyRegistration = RelyingPartyRegistration.withRegistrationId("saml-1")
            .assertingPartyMetadata(assertingPartyMetadata -> assertingPartyMetadata
                .entityId("https://idp.example.com")
                .singleSignOnServiceLocation("https://idp.example.com/sso"))
            .build();

        Saml2RedirectAuthenticationRequest authenticationRequest = Saml2RedirectAuthenticationRequest
            .withRelyingPartyRegistration(relyingPartyRegistration)
            .id("request-id")
            .relayState(RELAY_STATE)
            .samlRequest("saml-request")
            .build();

        repository().saveAuthenticationRequest(authenticationRequest, request(null), response);
    }
}
