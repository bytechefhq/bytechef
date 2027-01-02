/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.contributor;

import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ProjectDeploymentPromotionExtension {

    default List<String> getDataTableNames(
        long projectId, int projectVersion, @Nullable Long sourceProjectDeploymentId) {

        return List.of();
    }

    Preview preview(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion, List<PromotionDependency> dependencies);

    void validate(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion);

    record Preview(List<PromotionChange> changes, List<String> warnings, List<String> fingerprints) {

        public Preview {
            changes = List.copyOf(changes);
            warnings = List.copyOf(warnings);
            fingerprints = List.copyOf(fingerprints);
        }

        public static Preview empty() {
            return new Preview(List.of(), List.of(), List.of());
        }
    }
}
