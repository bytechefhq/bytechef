/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ReadCodeWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(ReadCodeWorkflowTools.class);

    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade;
    private final ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public ReadCodeWorkflowTools(
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier, WorkspaceFacade workspaceFacade) {

        this.projectCodeWorkflowFacade = projectCodeWorkflowFacade;
        this.projectCodeWorkflowInfoSupplier = projectCodeWorkflowInfoSupplier;
        this.workspaceFacade = workspaceFacade;
    }

    @Tool(
        description = "Read the source code of a code workflow project by its ID. Returns the project id, the " +
            "language, the source and its version. Pass the version to updateCodeWorkflowSource so the save is " +
            "refused if someone else changed the source after you read it.")
    public CodeWorkflowSourceDTO getCodeWorkflowSource(
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        @ToolParam(description = "The ID of the code workflow project") long projectId, ToolContext toolContext) {

        long resolvedWorkspaceId = CodeWorkflowWorkspaceScope.requireWorkspaceId(
            workspaceId, toolContext, workspaceFacade, CodeWorkflowToolErrorType.GET_SOURCE);

        try {
            CodeWorkflowWorkspaceScope.checkWorkspaceCodeWorkflowProject(
                projectCodeWorkflowFacade, projectId, resolvedWorkspaceId);

            CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getCodeWorkflowSource({}): Retrieved code workflow source version {}", projectId,
                    codeWorkflowSourceDTO.version());
            }

            return codeWorkflowSourceDTO;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "getCodeWorkflowSource(" + projectId + ")", "Failed to get code workflow source", exception,
                CodeWorkflowToolErrorType.GET_SOURCE);
        }
    }

    @Tool(
        description = "List the code workflow projects of a workspace. Returns each project's ID, name, and language.")
    public List<CodeWorkflowProjectInfo> listCodeWorkflows(
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        ToolContext toolContext) {

        long resolvedWorkspaceId = CodeWorkflowWorkspaceScope.requireWorkspaceId(
            workspaceId, toolContext, workspaceFacade, CodeWorkflowToolErrorType.LIST);

        try {
            List<Project> projects = CodeWorkflowWorkspaceScope.getWorkspaceCodeWorkflowProjects(
                projectCodeWorkflowFacade, resolvedWorkspaceId);

            List<CodeWorkflowProjectInfo> codeWorkflowProjectInfos = projects.stream()
                .map(project -> new CodeWorkflowProjectInfo(
                    project.getId(), project.getName(), resolveLanguage(project.getId())))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug("listCodeWorkflows(): Found {} code workflow project(s)", codeWorkflowProjectInfos.size());
            }

            return codeWorkflowProjectInfos;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "listCodeWorkflows()", "Failed to list code workflow projects", exception,
                CodeWorkflowToolErrorType.LIST);
        }
    }

    private String resolveLanguage(Long projectId) {
        Optional<CodeWorkflowInfo> codeWorkflowInfo = projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(
            projectId);

        return codeWorkflowInfo.map(CodeWorkflowInfo::language)
            .orElse(null);
    }

    public record CodeWorkflowProjectInfo(Long id, String name, String language) {
    }
}
