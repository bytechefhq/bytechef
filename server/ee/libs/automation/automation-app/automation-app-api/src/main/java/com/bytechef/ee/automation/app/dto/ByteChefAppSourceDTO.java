/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.platform.configuration.domain.Environment;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ByteChefAppSourceDTO(
    String source, String sha256, String appName, Environment environment, @Nullable String ownerName,
    @Nullable String publicUrl, long maxFileSizeBytes, boolean hasIcon) {
}
