/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.usage.contributor;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.platform.ai.usage.contributor.AiUsageContributor;
import com.bytechef.ee.platform.ai.usage.domain.AiUsage;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectAiUsageContributor implements AiUsageContributor {

    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ProjectAiUsageContributor(ProjectService projectService, ProjectWorkflowService projectWorkflowService) {
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void contribute(AiUsage aiUsage, AiUsageContext aiUsageContext) {
        PlatformType platformType = aiUsageContext.platformType();

        if (platformType != null && platformType != PlatformType.AUTOMATION) {
            return;
        }

        ProjectWorkflow projectWorkflow = fetchProjectWorkflow(aiUsageContext.workflowId());

        if (projectWorkflow != null) {
            aiUsage.setProjectId(projectWorkflow.getProjectId());
            aiUsage.setWorkflowUuid(projectWorkflow.getUuidAsString());

            if (aiUsageContext.source() == AiUsageSource.WORKFLOW
                && projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT) {

                aiUsage.setSource(AiUsageSource.AGENT);
            }
        }

        if (aiUsage.getWorkspaceId() != null && aiUsage.getProjectId() != null) {
            return;
        }

        Project project = fetchProject(aiUsage.getProjectId(), platformType, aiUsageContext.jobPrincipalId());

        if (project != null) {
            aiUsage.setProjectId(project.getId());

            if (aiUsage.getWorkspaceId() == null) {
                aiUsage.setWorkspaceId(project.getWorkspaceId());
            }
        }
    }

    private @Nullable Project fetchProject(
        @Nullable Long projectId, @Nullable PlatformType platformType, @Nullable Long jobPrincipalId) {

        if (projectId != null) {
            return projectService.fetchProject(projectId)
                .orElse(null);
        }

        if (platformType == null || jobPrincipalId == null) {
            return null;
        }

        return projectService.getProjectDeploymentProject(jobPrincipalId);
    }

    private @Nullable ProjectWorkflow fetchProjectWorkflow(@Nullable String workflowId) {
        if (workflowId == null) {
            return null;
        }

        return projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)
            .orElse(null);
    }
}
