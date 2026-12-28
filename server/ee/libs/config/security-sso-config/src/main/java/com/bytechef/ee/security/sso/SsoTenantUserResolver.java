/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso;

import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import org.apache.commons.validator.routines.EmailValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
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
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public SsoTenantUserResolver(
        AuthorityService authorityService, TenantService tenantService, UserService userService) {

        this.authorityService = authorityService;
        this.tenantService = tenantService;
        this.userService = userService;
    }

    public Optional<TenantUser> resolveActivatedTenantUser(String identifier) {
        return resolveTenantUser(
            identifier,
            optionalUser -> optionalUser.filter(User::isActivated)
                .map(user -> createTenantUser(user, getAuthorities(user))));
    }

    public Optional<TenantUser> resolveTenantUser(
        String identifier, Collection<? extends GrantedAuthority> authorities) {

        return resolveTenantUser(
            identifier, optionalUser -> optionalUser.map(user -> createTenantUser(user, authorities)));
    }

    private static TenantUser createTenantUser(User user, Collection<? extends GrantedAuthority> authorities) {
        return new TenantUser(user.getLogin(), "", authorities, TenantContext.getCurrentTenantId());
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

    private Optional<TenantUser> resolveTenantUser(
        String identifier, Function<Optional<User>, Optional<TenantUser>> tenantUserFunction) {

        EmailValidator emailValidator = EmailValidator.getInstance();

        boolean email = emailValidator.isValid(identifier);

        if (!tenantService.isMultiTenantEnabled()) {
            return tenantUserFunction.apply(fetchUser(identifier, email));
        }

        List<String> tenantIds = email
            ? tenantService.getTenantIdsByUserEmail(identifier) : tenantService.getTenantIdsByUserLogin(identifier);

        if (tenantIds.size() != 1) {
            log.warn("Refusing the SSO sign-in of {}: it matches users in {} tenants", identifier, tenantIds.size());

            return Optional.empty();
        }

        return TenantContext.callWithTenantId(
            tenantIds.getFirst(), () -> tenantUserFunction.apply(fetchUser(identifier, email)));
    }

    private Optional<User> fetchUser(String identifier, boolean email) {
        if (email) {
            return userService.fetchUserByEmail(identifier);
        }

        return userService.fetchUserByLogin(identifier.toLowerCase(Locale.ENGLISH));
    }
}
