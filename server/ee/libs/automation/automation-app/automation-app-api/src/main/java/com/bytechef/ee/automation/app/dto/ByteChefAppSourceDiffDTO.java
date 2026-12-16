/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ByteChefAppSourceDiffDTO(
    long assetFileId, String currentSource, String currentSha256, boolean accepted, @Nullable String acceptedSha256,
    @Nullable String acceptedSource, boolean acceptedSourceAvailable) {
}
