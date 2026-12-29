/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AutomationProjectSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final AutomationProjectSearchSource automationProjectSearchSource;

    AutomationProjectSearchAssetProvider(AutomationProjectSearchSource automationProjectSearchSource) {
        this.automationProjectSearchSource = automationProjectSearchSource;
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public List<AutomationProjectSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        return automationProjectSearchSource.getProjects()
            .stream()
            .filter(project -> Strings.CI.contains(project.getName(), query) ||
                Strings.CI.contains(project.getDescription(), query))
            .limit(limit)
            .map(project -> new AutomationProjectSearchResult(
                project.getId(), project.getName(), project.getDescription()))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.AUTOMATION_PROJECT;
    }
}
