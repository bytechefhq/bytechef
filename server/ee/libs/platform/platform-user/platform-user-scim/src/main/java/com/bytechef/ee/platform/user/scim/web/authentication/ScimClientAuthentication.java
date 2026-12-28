/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.web.authentication;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ScimClientAuthentication extends AbstractAuthenticationToken {

    private static final int PRINCIPAL_MAX_LENGTH = 50;
    private static final String PRINCIPAL_PREFIX = "scim:";

    private final long identityProviderId;
    private final String principal;

    private ScimClientAuthentication(long identityProviderId, String principal) {
        super(List.of());

        this.identityProviderId = identityProviderId;
        this.principal = principal;
    }

    public static ScimClientAuthentication of(IdentityProvider identityProvider) {
        long identityProviderId = Objects.requireNonNull(identityProvider.getId());

        ScimClientAuthentication scimClientAuthentication = new ScimClientAuthentication(
            identityProviderId, toPrincipal(identityProviderId, identityProvider.getName()));

        scimClientAuthentication.setAuthenticated(true);

        return scimClientAuthentication;
    }

    public static long getCurrentIdentityProviderId() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        if (securityContext.getAuthentication() instanceof ScimClientAuthentication scimClientAuthentication) {
            return scimClientAuthentication.identityProviderId;
        }

        throw new InsufficientAuthenticationException("The caller is not a SCIM client");
    }

    @Override
    public @Nullable Object getCredentials() {
        return null;
    }

    public long getIdentityProviderId() {
        return identityProviderId;
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public boolean equals(Object object) {
        return super.equals(object) && object instanceof ScimClientAuthentication scimClientAuthentication &&
            identityProviderId == scimClientAuthentication.identityProviderId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), identityProviderId);
    }

    private static String toPrincipal(long identityProviderId, @Nullable String identityProviderName) {
        String suffix = " (" + identityProviderId + ")";
        String name = Objects.requireNonNullElse(identityProviderName, "");

        int maxNameLength = PRINCIPAL_MAX_LENGTH - PRINCIPAL_PREFIX.length() - suffix.length();

        if (name.length() > maxNameLength) {
            name = name.substring(0, Math.max(0, maxNameLength));
        }

        return PRINCIPAL_PREFIX + name + suffix;
    }
}
