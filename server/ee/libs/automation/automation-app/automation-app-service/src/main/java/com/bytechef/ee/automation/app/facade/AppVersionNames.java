/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import org.apache.commons.lang3.Validate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppVersionNames {

    private AppVersionNames() {
    }

    static String normalize(String versionName) {
        Validate.notBlank(versionName, "versionName");

        String normalizedVersionName = versionName.trim();

        for (int index = 0; index < normalizedVersionName.length(); index++) {
            if (Character.isISOControl(normalizedVersionName.charAt(index))) {
                throw new IllegalArgumentException("The version name must not contain control characters");
            }
        }

        return normalizedVersionName;
    }
}
