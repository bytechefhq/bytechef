/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.embedded.configuration.domain.AutomationProject;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AutomationProjectSearchSource {

    private final AutomationProjectService automationProjectService;
    private final ProjectService projectService;

    AutomationProjectSearchSource(AutomationProjectService automationProjectService, ProjectService projectService) {
        this.automationProjectService = automationProjectService;
        this.projectService = projectService;
    }

    List<Project> getProjects() {
        List<Long> projectIds = automationProjectService.getAutomationProjects()
            .stream()
            .map(AutomationProject::getProjectId)
            .toList();

        if (projectIds.isEmpty()) {
            return List.of();
        }

        return projectService.getProjects(projectIds)
            .stream()
            .filter(project -> Objects.equals(project.getWorkspaceId(), Workspace.DEFAULT_WORKSPACE_ID))
            .sorted(Comparator.comparing(Project::getName, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }
}
