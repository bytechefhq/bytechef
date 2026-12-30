/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.facade;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.service.IdentityProviderService;
import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class SsoDiscoveryFacadeImpl implements SsoDiscoveryFacade {

    private final IdentityProviderService identityProviderService;
    private final SsoTenants ssoTenants;

    @SuppressFBWarnings("EI")
    SsoDiscoveryFacadeImpl(IdentityProviderService identityProviderService, TenantService tenantService) {
        this.identityProviderService = identityProviderService;
        this.ssoTenants = new SsoTenants(tenantService);
    }

    @Override
    public Optional<SsoDiscovery> discoverByCompanyName(@Nullable String companyName) {
        if (companyName == null || companyName.isBlank() || ssoTenants.isMultiTenantEnabled()) {
            return Optional.empty();
        }

        return toSsoDiscovery(identityProviderService.fetchByName(companyName.trim()));
    }

    @Override
    public Optional<SsoDiscovery> discoverByEmail(@Nullable String email) {
        if (email == null || !email.contains("@")) {
            return Optional.empty();
        }

        String trimmedEmail = email.trim();

        String domain = trimmedEmail.substring(trimmedEmail.lastIndexOf('@') + 1);

        return ssoTenants.fetchTenantIdByUsername(trimmedEmail)
            .flatMap(tenantId -> SsoTenants.callInTenant(
                tenantId, () -> toSsoDiscovery(identityProviderService.fetchByDomain(domain))));
    }

    private static Optional<SsoDiscovery> toSsoDiscovery(Optional<IdentityProvider> identityProviderOptional) {
        return identityProviderOptional.filter(IdentityProvider::isEnabled)
            .map(identityProvider -> {
                SsoRegistration ssoRegistration = SsoRegistration.of(identityProvider);

                return new SsoDiscovery(ssoRegistration.getSignInPath(), identityProvider.getName());
            });
    }
}
