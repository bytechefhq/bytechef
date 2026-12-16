/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.component.rule.workspace;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.platform.component.rule.workspace.ComponentRuleWorkspaceResolver;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectComponentRuleWorkspaceResolver implements ComponentRuleWorkspaceResolver {

    private final ProjectService projectService;

    @SuppressFBWarnings("EI2")
    public ProjectComponentRuleWorkspaceResolver(ProjectService projectService) {
        this.projectService = projectService;
    }

    @Override
    public @Nullable Long fetchJobPrincipalWorkspaceId(long jobPrincipalId) {
        Project project = projectService.getProjectDeploymentProject(jobPrincipalId);

        return project.getWorkspaceId();
    }

    @Override
    public @Nullable Long fetchWorkflowWorkspaceId(String workflowId) {
        Optional<Project> projectOptional = projectService.fetchWorkflowProject(workflowId);

        return projectOptional.map(Project::getWorkspaceId)
            .orElse(null);
    }
}
