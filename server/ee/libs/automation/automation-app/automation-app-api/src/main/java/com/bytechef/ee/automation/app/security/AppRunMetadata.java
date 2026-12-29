/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppRunMetadata {

    private AppRunMetadata() {
    }

    public static Map<String, Object> of(AppPrincipal appPrincipal) {
        AppUser appUser = appPrincipal.user();

        if (appUser == null) {
            return Map.of(MetadataConstants.STARTED_FROM_APP, true);
        }

        return Map.of(MetadataConstants.STARTED_FROM_APP, true, MetadataConstants.STARTED_BY, appUser.login());
    }
}
