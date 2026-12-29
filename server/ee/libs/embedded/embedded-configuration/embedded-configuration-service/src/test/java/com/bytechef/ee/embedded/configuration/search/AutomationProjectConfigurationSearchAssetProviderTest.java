/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.embedded.configuration.domain.AutomationProjectConfiguration;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AutomationProjectConfigurationSearchAssetProviderTest {

    private final AutomationProjectConfigurationService automationProjectConfigurationService =
        mock(AutomationProjectConfigurationService.class);
    private final AutomationProjectSearchSource automationProjectSearchSource =
        mock(AutomationProjectSearchSource.class);
    private final AutomationProjectConfigurationSearchAssetProvider searchAssetProvider =
        new AutomationProjectConfigurationSearchAssetProvider(
            automationProjectConfigurationService, automationProjectSearchSource);

    @BeforeEach
    void beforeEach() {
        List<Project> projects = List.of(createProject(5L, "Acme"), createProject(6L, "Billing"));
        List<AutomationProjectConfiguration> configurations = List.of(
            createConfiguration(1L, "Default", 5L, 2L), createConfiguration(2L, "For Acme", 6L, 2L),
            createConfiguration(3L, "Acme development", 6L, 0L), createConfiguration(4L, "Other", 6L, 2L));

        when(automationProjectSearchSource.getProjects()).thenReturn(projects);
        when(automationProjectConfigurationService.getConfigurations(Set.of(5L, 6L))).thenReturn(configurations);
    }

    @Test
    void testReturnsMatchesByNameBeforeMatchesByProjectInTheEnvironment() {
        List<AutomationProjectConfigurationSearchResult> results = searchAssetProvider.search("acme", 10, 2L);

        assertThat(results).containsExactly(
            new AutomationProjectConfigurationSearchResult(2L, "For Acme", null, 6L, "Billing"),
            new AutomationProjectConfigurationSearchResult(1L, "Default", null, 5L, "Acme"));
        assertThat(searchAssetProvider.getAssetType())
            .isEqualTo(EmbeddedSearchAssetType.AUTOMATION_PROJECT_CONFIGURATION);
    }

    @Test
    void testReturnsConfigurationsOfEveryEnvironmentWithoutEnvironment() {
        List<AutomationProjectConfigurationSearchResult> results = searchAssetProvider.search("acme", 10, null);

        assertThat(results).extracting(AutomationProjectConfigurationSearchResult::id)
            .containsExactly(3L, 2L, 1L);
    }

    private static AutomationProjectConfiguration createConfiguration(
        long id, String name, long projectId, long environmentId) {

        AutomationProjectConfiguration configuration = mock(AutomationProjectConfiguration.class);

        when(configuration.getEnvironmentId()).thenReturn(environmentId);
        when(configuration.getId()).thenReturn(id);
        when(configuration.getName()).thenReturn(name);
        when(configuration.getProjectId()).thenReturn(projectId);

        return configuration;
    }

    private static Project createProject(long id, String name) {
        Project project = mock(Project.class);

        when(project.getId()).thenReturn(id);
        when(project.getName()).thenReturn(name);

        return project;
    }
}
