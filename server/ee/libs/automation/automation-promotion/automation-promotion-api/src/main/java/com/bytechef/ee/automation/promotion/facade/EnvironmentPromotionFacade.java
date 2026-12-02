/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.facade;

import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencyResult;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Promotes an environment-scoped resource from one environment to another.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EnvironmentPromotionFacade {

    EnvironmentPromotionPreview preview(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId);

    EnvironmentPromotionResult promote(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash);

    EnvironmentPromotionPreview preview(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<String, String> parameters);

    EnvironmentPromotionResult promote(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters);

    /**
     * Promotes resources that a resource uses without promoting the resource itself, in one transaction: a dependency
     * that exists in the target unchanged, or that the user cannot edit there, is left as it is.
     */
    PromotionDependencyResult promoteDependencies(
        List<PromotionDependency> dependencies, long sourceEnvironmentId, long targetEnvironmentId);

    List<PromotionLinkCandidate> linkCandidates(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId);

    void link(String resourceType, long sourceId, long sourceEnvironmentId, long targetId);
}
