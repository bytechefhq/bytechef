/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.dto;

import java.util.List;

/**
 * The outcome of promoting the dependencies of a resource without the resource itself.
 *
 * @param promotedDependencies the promoted dependencies, each as {@code RESOURCE_TYPE:sourceId}
 * @param warnings             the warnings of the promoted and skipped dependencies
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PromotionDependencyResult(List<String> promotedDependencies, List<String> warnings) {

    public PromotionDependencyResult {
        promotedDependencies = List.copyOf(promotedDependencies);
        warnings = List.copyOf(warnings);
    }
}
