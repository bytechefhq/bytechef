/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso;

import com.bytechef.ee.platform.user.util.SsoTenants;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class SsoTenantUserResolver {

    private static final Logger log = LoggerFactory.getLogger(SsoTenantUserResolver.class);

    private final AuthorityService authorityService;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public SsoTenantUserResolver(AuthorityService authorityService, TenantService tenantService) {
        this.authorityService = authorityService;
        this.tenantService = tenantService;
    }

    public Optional<TenantUser> resolveTenantUser(User signedInUser, String tenantId) {
        if (tenantService.isMultiTenantEnabled()) {
            String email = signedInUser.getEmail();

            if (email == null || !List.of(tenantId)
                .equals(tenantService.getTenantIdsByUserEmail(email))) {

                log.warn(
                    "Refusing the SSO sign-in of {}: its email is not used in tenant {} alone", signedInUser.getLogin(),
                    tenantId);

                return Optional.empty();
            }
        }

        return SsoTenants.callInTenant(tenantId, () -> createTenantUser(signedInUser));
    }

    private Optional<TenantUser> createTenantUser(User user) {
        if (!user.isActivated()) {
            return Optional.empty();
        }

        return Optional.of(
            new TenantUser(user.getLogin(), "", getAuthorities(user), TenantContext.getCurrentTenantId()));
    }

    private List<SimpleGrantedAuthority> getAuthorities(User user) {
        return user.getAuthorityIds()
            .stream()
            .map(authorityService::fetchAuthority)
            .flatMap(Optional::stream)
            .map(Authority::getName)
            .map(SimpleGrantedAuthority::new)
            .toList();
    }
}
