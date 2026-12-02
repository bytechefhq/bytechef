/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.contributor;

import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EnvironmentPromotionContributor {

    String getResourceType();

    PlatformType getPlatformType();

    EnvironmentPromotionPreview preview(long sourceId, Environment sourceEnvironment, Environment targetEnvironment);

    EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash);

    default EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment, Map<String, String> parameters) {

        requireNoParameters(parameters);

        return preview(sourceId, sourceEnvironment, targetEnvironment);
    }

    default EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        requireNoParameters(parameters);

        return promote(
            sourceId, sourceEnvironment, targetEnvironment, connectionMappings, expectedDestructiveChangesHash);
    }

    private static void requireNoParameters(Map<String, String> parameters) {
        if (!parameters.isEmpty()) {
            throw new IllegalStateException("This contributor does not accept promotion parameters");
        }
    }
}
