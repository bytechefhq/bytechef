/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.oauth2;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.stereotype.Component;

/**
 * A dynamic {@link ClientRegistrationRepository} that resolves OIDC SSO providers from the database. Static social
 * login providers (Google, GitHub) are delegated to the auto-configured {@link InMemoryClientRegistrationRepository}.
 * Dynamic SSO providers use registration IDs in the format {@code sso-{idpId}}, or {@code sso-{tenantId}-{idpId}} when
 * the provider belongs to a tenant.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Primary
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.security.sso", name = "enabled", havingValue = "true")
public class DynamicClientRegistrationRepository implements ClientRegistrationRepository {

    private static final String OIDC_TYPE = "OIDC";
    private static final String SSO_PREFIX = "sso-";

    private final IdentityProviderService identityProviderService;
    private final SsoTenants ssoTenants;
    private final InMemoryClientRegistrationRepository staticRegistrations;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public DynamicClientRegistrationRepository(
        ObjectProvider<InMemoryClientRegistrationRepository> staticRegistrationsProvider,
        IdentityProviderService identityProviderService, TenantService tenantService) {

        this.identityProviderService = identityProviderService;
        this.ssoTenants = new SsoTenants(tenantService);
        this.staticRegistrations = staticRegistrationsProvider.getIfAvailable();
    }

    @Override
    public @Nullable ClientRegistration findByRegistrationId(String registrationId) {
        if (registrationId != null && registrationId.startsWith(SSO_PREFIX)) {
            return ssoTenants.fetchRegistration(registrationId)
                .map(this::buildDynamicRegistration)
                .orElse(null);
        }

        if (staticRegistrations == null) {
            return null;
        }

        return staticRegistrations.findByRegistrationId(registrationId);
    }

    private @Nullable ClientRegistration buildDynamicRegistration(SsoRegistration ssoRegistration) {
        return SsoTenants.callInTenant(
            ssoRegistration.tenantId(),
            () -> identityProviderService.fetchIdentityProvider(ssoRegistration.identityProviderId())
                .filter(identityProvider -> identityProvider.isEnabled() &&
                    OIDC_TYPE.equals(identityProvider.getType()))
                .map(identityProvider -> buildDynamicRegistration(ssoRegistration, identityProvider))
                .orElse(null));
    }

    private ClientRegistration buildDynamicRegistration(
        SsoRegistration ssoRegistration, IdentityProvider identityProvider) {

        String decryptedSecret = identityProviderService.getDecryptedClientSecret(identityProvider);

        String[] scopes = Arrays.stream(identityProvider.getScopes()
            .split(","))
            .map(String::trim)
            .filter(scope -> !scope.isEmpty())
            .toArray(String[]::new);

        return ClientRegistrations.fromIssuerLocation(identityProvider.getIssuerUri())
            .registrationId(ssoRegistration.getRegistrationId())
            .clientId(identityProvider.getClientId())
            .clientSecret(decryptedSecret)
            .scope(scopes)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .clientName(identityProvider.getName())
            .build();
    }
}
