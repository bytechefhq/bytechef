/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.embedded.configuration.domain.AutomationProjectConfiguration;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
class AutomationProjectConfigurationSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final AutomationProjectConfigurationService automationProjectConfigurationService;
    private final AutomationProjectSearchSource automationProjectSearchSource;

    AutomationProjectConfigurationSearchAssetProvider(
        AutomationProjectConfigurationService automationProjectConfigurationService,
        AutomationProjectSearchSource automationProjectSearchSource) {

        this.automationProjectConfigurationService = automationProjectConfigurationService;
        this.automationProjectSearchSource = automationProjectSearchSource;
    }

    @Override
    public List<AutomationProjectConfigurationSearchResult> search(
        String query, int limit, @Nullable Long environmentId) {

        Map<Long, String> projectNames = automationProjectSearchSource.getProjects()
            .stream()
            .collect(Collectors.toMap(Project::getId, Project::getName));

        if (projectNames.isEmpty()) {
            return List.of();
        }

        Comparator<AutomationProjectConfiguration> configurationComparator = Comparator
            .comparing(
                (AutomationProjectConfiguration configuration) -> !Strings.CI.contains(configuration.getName(), query))
            .thenComparing(AutomationProjectConfiguration::getName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(
                configuration -> projectNames.get(configuration.getProjectId()), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(AutomationProjectConfiguration::getId);

        return automationProjectConfigurationService.getConfigurations(projectNames.keySet())
            .stream()
            .filter(configuration -> environmentId == null || configuration.getEnvironmentId() == environmentId)
            .filter(configuration -> Strings.CI.contains(configuration.getName(), query) ||
                Strings.CI.contains(projectNames.get(configuration.getProjectId()), query))
            .sorted(configurationComparator)
            .limit(limit)
            .map(configuration -> new AutomationProjectConfigurationSearchResult(
                configuration.getId(), configuration.getName(), null, configuration.getProjectId(),
                projectNames.get(configuration.getProjectId())))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.AUTOMATION_PROJECT_CONFIGURATION;
    }
}
