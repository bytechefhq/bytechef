/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.contributor;

import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import java.util.List;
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

    /**
     * Returns the resources the source uses that are promoted together with it, such as the data tables and knowledge
     * bases a deployment's workflows use, and a warning for each resource it uses that exists in neither environment.
     * The facade promotes the dependencies before the source, in the same transaction. Empty for resource types without
     * dependencies.
     */
    default PromotionDependencies dependencies(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        return PromotionDependencies.empty();
    }

    /**
     * Returns where resources of this type are promoted among the dependencies of another resource: lower first, so a
     * resource that others can use is promoted before them.
     */
    default int dependencyOrder() {
        return Integer.MAX_VALUE;
    }

    /**
     * Returns the resources in the target environment that the source could be linked to, so that promoting it updates
     * one of them instead of creating a new one. Empty when the source already has a linked target, and for resource
     * types that do not support linking.
     */
    default List<PromotionLinkCandidate> linkCandidates(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        return List.of();
    }

    /**
     * Links the target resource to the source, so that later promotions of the source update it.
     */
    default void link(long sourceId, Environment sourceEnvironment, long targetId) {
        throw new ConfigurationException(
            "Resource type %s does not support linking".formatted(getResourceType()),
            EnvironmentPromotionErrorType.LINK_NOT_SUPPORTED);
    }
}
