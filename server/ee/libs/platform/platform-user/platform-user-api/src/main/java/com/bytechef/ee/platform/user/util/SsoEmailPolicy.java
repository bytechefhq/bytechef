/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class SsoEmailPolicy {

    private SsoEmailPolicy() {
    }

    public static boolean isAccepted(IdentityProvider identityProvider, @Nullable String email) {
        Set<IdentityProviderDomain> identityProviderDomains = identityProvider.getDomains();

        if (email == null || identityProviderDomains == null) {
            return false;
        }

        int separatorIndex = email.lastIndexOf('@');

        if (separatorIndex <= 0) {
            return false;
        }

        String emailDomain = email.substring(separatorIndex + 1)
            .toLowerCase(Locale.ROOT);

        return identityProviderDomains.stream()
            .map(IdentityProviderDomain::getDomain)
            .map(domain -> domain.toLowerCase(Locale.ROOT))
            .anyMatch(emailDomain::equals);
    }
}
