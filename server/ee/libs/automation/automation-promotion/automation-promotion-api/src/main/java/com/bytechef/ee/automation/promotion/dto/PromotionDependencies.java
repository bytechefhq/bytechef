/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.dto;

import java.util.List;

/**
 * The resources a promoted resource uses, with the warnings for the ones it uses that cannot be promoted with it.
 *
 * @param dependencies       the resources that exist in the source environment and are promoted with the resource
 * @param unresolvedWarnings one warning for each resource that the resource uses and that exists in neither the source
 *                           nor the target environment
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PromotionDependencies(List<PromotionDependency> dependencies, List<String> unresolvedWarnings) {

    public PromotionDependencies {
        dependencies = List.copyOf(dependencies);
        unresolvedWarnings = List.copyOf(unresolvedWarnings);
    }

    public static PromotionDependencies empty() {
        return new PromotionDependencies(List.of(), List.of());
    }
}
