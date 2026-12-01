/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ProjectVersionDetails {

    private ProjectVersionDetails() {
    }

    public static String version(int projectVersion) {
        return "v" + projectVersion;
    }

    public static @Nullable String versionMove(int targetProjectVersion, int sourceProjectVersion) {
        if (targetProjectVersion == sourceProjectVersion) {
            return null;
        }

        return version(targetProjectVersion) + " → " + version(sourceProjectVersion);
    }
}
