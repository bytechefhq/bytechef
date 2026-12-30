/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso;

import com.bytechef.ee.platform.user.util.SsoRegistration;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class SsoTenants {

    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public SsoTenants(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    public static <V> V callInTenant(String tenantId, Supplier<V> supplier) {
        String previousTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(tenantId);

        try {
            return supplier.get();
        } finally {
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    public Optional<SsoRegistration> fetchRegistration(@Nullable String registrationId) {
        return SsoRegistration.parse(registrationId)
            .filter(ssoRegistration -> isKnownTenant(ssoRegistration.tenantId()));
    }

    public Optional<String> fetchTenantIdByUsername(String username) {
        if (!tenantService.isMultiTenantEnabled()) {
            return Optional.of(TenantContext.getCurrentTenantId());
        }

        List<String> tenantIds = tenantService.getTenantIdsByUserEmail(username);

        if (tenantIds.isEmpty()) {
            tenantIds = tenantService.getTenantIdsByUserLogin(username);
        }

        return tenantIds.size() == 1 ? Optional.of(tenantIds.getFirst()) : Optional.empty();
    }

    public boolean isMultiTenantEnabled() {
        return tenantService.isMultiTenantEnabled();
    }

    public boolean isUsedInAnotherTenant(String email, String tenantId) {
        if (!tenantService.isMultiTenantEnabled()) {
            return false;
        }

        return Stream.concat(
            tenantService.getTenantIdsByUserEmail(email)
                .stream(),
            tenantService.getTenantIdsByUserLogin(email)
                .stream())
            .anyMatch(userTenantId -> !userTenantId.equals(tenantId));
    }

    private boolean isKnownTenant(String tenantId) {
        if (!tenantService.isMultiTenantEnabled()) {
            return TenantContext.DEFAULT_TENANT_ID.equals(tenantId);
        }

        List<String> tenantIds = tenantService.getTenantIds();

        return tenantIds.contains(tenantId);
    }
}
