/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.constant.UserConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.NoSuchElementException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;
import org.springframework.stereotype.Component;

/**
 * A dynamic {@link RelyingPartyRegistrationRepository} that resolves SAML2 relying party registrations from the
 * database. Dynamic SAML providers use registration IDs in the format {@code saml-{idpId}}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
public class DynamicRelyingPartyRegistrationRepository implements RelyingPartyRegistrationRepository {

    public static final String SAML_PREFIX = "saml-";

    private static final Logger log = LoggerFactory.getLogger(DynamicRelyingPartyRegistrationRepository.class);

    private final IdentityProviderService identityProviderService;

    @SuppressFBWarnings("EI")
    public DynamicRelyingPartyRegistrationRepository(IdentityProviderService identityProviderService) {
        this.identityProviderService = identityProviderService;
    }

    @Override
    public RelyingPartyRegistration findByRegistrationId(String registrationId) {
        if (registrationId == null || !registrationId.startsWith(SAML_PREFIX)) {
            return null;
        }

        long identityProviderId;

        try {
            identityProviderId = Long.parseLong(registrationId.substring(SAML_PREFIX.length()));
        } catch (NumberFormatException numberFormatException) {
            log.debug("Invalid SAML registration ID format: {}", registrationId);

            return null;
        }

        IdentityProvider identityProvider;

        try {
            identityProvider = identityProviderService.getIdentityProvider(identityProviderId);
        } catch (NoSuchElementException noSuchElementException) {
            log.debug("Identity provider not found for ID: {}", identityProviderId);

            return null;
        }

        if (!identityProvider.isEnabled() || !UserConstants.AUTH_PROVIDER_SAML.equals(identityProvider.getType())) {
            return null;
        }

        return buildRelyingPartyRegistration(registrationId, identityProvider);
    }

    private RelyingPartyRegistration buildRelyingPartyRegistration(
        String registrationId, IdentityProvider identityProvider) {

        return RelyingPartyRegistrations
            .fromMetadataLocation(identityProvider.getMetadataUri())
            .registrationId(registrationId)
            .entityId("{baseUrl}/saml2/metadata/{registrationId}")
            .assertionConsumerServiceLocation("{baseUrl}/login/saml2/sso/{registrationId}")
            .assertingPartyMetadata(assertingPartyMetadata -> assertingPartyMetadata.wantAuthnRequestsSigned(false))
            .build();
    }
}
