/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.platform.user.constant.UserConstants;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.TenantIdValidator;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record SsoRegistration(boolean saml, String tenantId, long identityProviderId) {

    private static final String OIDC_PREFIX = "sso-";
    private static final String SAML_PREFIX = "saml-";
    private static final char SEPARATOR = '-';

    public static SsoRegistration of(IdentityProvider identityProvider) {
        return new SsoRegistration(
            UserConstants.AUTH_PROVIDER_SAML.equals(identityProvider.getType()), TenantContext.getCurrentTenantId(),
            Objects.requireNonNull(identityProvider.getId(), "id"));
    }

    public static Optional<SsoRegistration> parse(@Nullable String registrationId) {
        if (registrationId == null) {
            return Optional.empty();
        }

        if (registrationId.startsWith(SAML_PREFIX)) {
            return parse(registrationId, SAML_PREFIX, true);
        }

        if (registrationId.startsWith(OIDC_PREFIX)) {
            return parse(registrationId, OIDC_PREFIX, false);
        }

        return Optional.empty();
    }

    public String getAuthProvider() {
        return (saml ? UserConstants.AUTH_PROVIDER_SAML : "SSO") + SEPARATOR + identityProviderId;
    }

    public String getRegistrationId() {
        String prefix = saml ? SAML_PREFIX : OIDC_PREFIX;

        if (TenantContext.DEFAULT_TENANT_ID.equals(tenantId)) {
            return prefix + identityProviderId;
        }

        return prefix + tenantId + SEPARATOR + identityProviderId;
    }

    public String getSignInPath() {
        return (saml ? "/saml2/authenticate/" : "/oauth2/authorization/") + getRegistrationId();
    }

    private static Optional<SsoRegistration> parse(String registrationId, String prefix, boolean saml) {
        String value = registrationId.substring(prefix.length());

        int separatorIndex = value.lastIndexOf(SEPARATOR);

        String tenantId = separatorIndex == -1 ? TenantContext.DEFAULT_TENANT_ID : value.substring(0, separatorIndex);

        if (!TenantIdValidator.isValid(tenantId)) {
            return Optional.empty();
        }

        long identityProviderId;

        try {
            identityProviderId = Long.parseLong(value.substring(separatorIndex + 1));
        } catch (NumberFormatException numberFormatException) {
            return Optional.empty();
        }

        SsoRegistration ssoRegistration = new SsoRegistration(saml, tenantId, identityProviderId);

        return registrationId.equals(ssoRegistration.getRegistrationId())
            ? Optional.of(ssoRegistration) : Optional.empty();
    }
}
