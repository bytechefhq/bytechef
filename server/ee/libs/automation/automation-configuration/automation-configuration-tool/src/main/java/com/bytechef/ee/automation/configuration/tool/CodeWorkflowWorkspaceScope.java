/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.WorkspaceNotAccessibleException;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class CodeWorkflowWorkspaceScope {

    private CodeWorkflowWorkspaceScope() {
    }

    static long requireWorkspaceId(
        @Nullable Long workspaceId, @Nullable ToolContext toolContext, WorkspaceFacade workspaceFacade,
        ErrorType errorType) {

        Long resolvedWorkspaceId;

        try {
            resolvedWorkspaceId = AutomationToolInvocationContext.resolveWorkspaceId(
                workspaceId, toolContext, workspaceFacade);
        } catch (WorkspaceNotAccessibleException exception) {
            throw new ExecutionException(exception.getMessage(), exception, errorType);
        }

        if (resolvedWorkspaceId == null) {
            throw new ExecutionException(
                "workspaceId is required - call listWorkspaces to find the workspace id.", errorType);
        }

        return resolvedWorkspaceId;
    }

    static List<Project> getWorkspaceCodeWorkflowProjects(
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade, long workspaceId) {

        List<Project> projects = projectCodeWorkflowFacade.getCodeWorkflowProjects();

        return projects.stream()
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .toList();
    }

    static void checkWorkspaceCodeWorkflowProject(
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade, long projectId, long workspaceId) {

        List<Project> projects = getWorkspaceCodeWorkflowProjects(projectCodeWorkflowFacade, workspaceId);

        boolean found = projects.stream()
            .anyMatch(project -> Objects.equals(project.getId(), projectId));

        if (!found) {
            throw new IllegalArgumentException(
                "Code workflow project " + projectId + " was not found in workspace " + workspaceId);
        }
    }
}
