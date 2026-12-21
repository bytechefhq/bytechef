/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.dto;

import org.jspecify.annotations.Nullable;

/**
 * A resource that the promoted resource uses and that is promoted with it, such as a data table a deployment's
 * workflows read.
 *
 * @param resourceType           the dependency's promotion resource type, such as {@code DATA_TABLE}
 * @param sourceId               the dependency's id in the source environment
 * @param name                   the dependency's name, for messages
 * @param missingInTargetWarning the warning to show when the dependency is not promoted with the resource and does not
 *                               exist in the target environment; null when it exists there
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PromotionDependency(
    String resourceType, long sourceId, String name, @Nullable String missingInTargetWarning) {
}
