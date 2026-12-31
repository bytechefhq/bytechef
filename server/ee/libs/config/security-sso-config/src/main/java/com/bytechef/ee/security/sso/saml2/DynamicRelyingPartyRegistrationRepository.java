/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.saml2.Saml2Exception;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;
import org.springframework.stereotype.Component;

/**
 * A dynamic {@link RelyingPartyRegistrationRepository} that resolves SAML2 relying party registrations from the
 * database. Dynamic SAML providers use registration IDs in the format {@code saml-{idpId}}, or
 * {@code saml-{tenantId}-{idpId}} when the provider belongs to a tenant.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
public class DynamicRelyingPartyRegistrationRepository implements RelyingPartyRegistrationRepository {

    private final IdentityProviderService identityProviderService;
    private final ResourceLoader resourceLoader = new DefaultResourceLoader();
    private final SsoTenants ssoTenants;

    @SuppressFBWarnings("EI")
    public DynamicRelyingPartyRegistrationRepository(
        IdentityProviderService identityProviderService, TenantService tenantService) {

        this.identityProviderService = identityProviderService;
        this.ssoTenants = new SsoTenants(tenantService);
    }

    @Override
    public @Nullable RelyingPartyRegistration findByRegistrationId(String registrationId) {
        return ssoTenants.fetchRegistration(registrationId)
            .filter(SsoRegistration::saml)
            .map(this::buildRelyingPartyRegistration)
            .orElse(null);
    }

    private @Nullable RelyingPartyRegistration buildRelyingPartyRegistration(SsoRegistration ssoRegistration) {
        return SsoTenants.callInTenant(
            ssoRegistration.tenantId(),
            () -> identityProviderService.fetchIdentityProvider(ssoRegistration.identityProviderId())
                .filter(identityProvider -> identityProvider.isEnabled() &&
                    UserConstants.AUTH_PROVIDER_SAML.equals(identityProvider.getType()))
                .map(identityProvider -> buildRelyingPartyRegistration(
                    ssoRegistration.getRegistrationId(), identityProvider))
                .orElse(null));
    }

    private RelyingPartyRegistration buildRelyingPartyRegistration(
        String registrationId, IdentityProvider identityProvider) {

        return createRelyingPartyRegistrationBuilder(identityProvider)
            .registrationId(registrationId)
            .entityId("{baseUrl}/saml2/metadata/{registrationId}")
            .assertionConsumerServiceLocation("{baseUrl}/login/saml2/sso/{registrationId}")
            .assertingPartyMetadata(assertingPartyMetadata -> assertingPartyMetadata.wantAuthnRequestsSigned(false))
            .nameIdFormat(StringUtils.trimToNull(identityProvider.getNameIdFormat()))
            .build();
    }

    private RelyingPartyRegistration.Builder createRelyingPartyRegistrationBuilder(IdentityProvider identityProvider) {
        String metadataUri = identityProvider.getMetadataUri();
        String signingCertificate = identityProvider.getSigningCertificate();

        if (StringUtils.isBlank(signingCertificate)) {
            return RelyingPartyRegistrations.fromMetadataLocation(metadataUri);
        }

        Resource resource = resourceLoader.getResource(metadataUri);

        try (InputStream inputStream = resource.getInputStream()) {
            return RelyingPartyRegistrations.fromMetadata(
                SamlMetadataCertificates.addMissingSigningCertificate(inputStream, signingCertificate));
        } catch (IOException ioException) {
            throw new Saml2Exception(ioException);
        }
    }
}
