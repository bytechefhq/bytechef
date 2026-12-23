/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.needs.AppNeeds;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ByteChefAppPublishSourceDTO(
    long appId, String appName, @Nullable Integer publishedProjectVersion, @Nullable String publishedSource,
    boolean publishedSourceMissing, String acceptedSource, String acceptedSha256, @Nullable AppNeeds publishedNeeds,
    AppNeeds acceptedNeeds, @Nullable String contentKey) {
}
