/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.facade;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface SsoDiscoveryFacade {

    Optional<SsoDiscovery> discoverByCompanyName(@Nullable String companyName);

    Optional<SsoDiscovery> discoverByEmail(@Nullable String email);

    record SsoDiscovery(String signInPath, String providerName) {
    }
}
