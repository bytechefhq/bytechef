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
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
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
public class CodeWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(CodeWorkflowTools.class);

    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public CodeWorkflowTools(ProjectCodeWorkflowFacade projectCodeWorkflowFacade, WorkspaceFacade workspaceFacade) {
        this.projectCodeWorkflowFacade = projectCodeWorkflowFacade;
        this.workspaceFacade = workspaceFacade;
    }

    @Tool(
        description = "Create a new empty code workflow project. Supported languages are JAVASCRIPT and " +
            "PYTHON (JAVA is not supported). Returns a confirmation message with the created project's ID and name.")
    public String createCodeWorkflow(
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        @ToolParam(description = "The name of the code workflow project") String name,
        @ToolParam(
            description = "Language of the code workflow: JAVASCRIPT or PYTHON") String language,
        ToolContext toolContext) {

        Language resolvedLanguage = resolveLanguage(language);

        long resolvedWorkspaceId = CodeWorkflowWorkspaceScope.requireWorkspaceId(
            workspaceId, toolContext, workspaceFacade, CodeWorkflowToolErrorType.CREATE);

        try {
            Project project = projectCodeWorkflowFacade.createEmptyCodeWorkflow(
                resolvedWorkspaceId, name, resolvedLanguage);

            if (log.isDebugEnabled()) {
                log.debug(
                    "createCodeWorkflow({}): Created code workflow project with id={}", name, project.getId());
            }

            return "Created code workflow project " + project.getId() + " (" + project.getName() + ").";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "createCodeWorkflow(" + name + ")", "Failed to create code workflow project", exception,
                CodeWorkflowToolErrorType.CREATE);
        }
    }

    @Tool(
        description = "Update the source code of an existing code workflow project. The source must load as a " +
            "project definition; if it does not, nothing is saved and the error says why. Returns the project id " +
            "and the new version of the source.")
    public CodeWorkflowSourceSaveInfo updateCodeWorkflowSource(
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        @ToolParam(description = "The ID of the code workflow project to update") long projectId,
        @ToolParam(description = "The new source code content of the code workflow") String content,
        @ToolParam(
            required = false,
            description = "The version returned by the getCodeWorkflowSource or updateCodeWorkflowSource call this " +
                "source is based on. Send it to avoid overwriting someone else's edit: if the source changed since " +
                "that version, nothing is saved and you read the source again with getCodeWorkflowSource. Without " +
                "it the save replaces whatever the current source is.") @Nullable Integer version,
        ToolContext toolContext) {

        long resolvedWorkspaceId = CodeWorkflowWorkspaceScope.requireWorkspaceId(
            workspaceId, toolContext, workspaceFacade, CodeWorkflowToolErrorType.UPDATE_SOURCE);

        try {
            CodeWorkflowWorkspaceScope.checkWorkspaceCodeWorkflowProject(
                projectCodeWorkflowFacade, projectId, resolvedWorkspaceId);

            int savedVersion = projectCodeWorkflowFacade.updateCodeWorkflowSource(projectId, content, version);

            if (log.isDebugEnabled()) {
                log.debug(
                    "updateCodeWorkflowSource({}): Updated code workflow source to version {}", projectId,
                    savedVersion);
            }

            return new CodeWorkflowSourceSaveInfo(projectId, savedVersion);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "updateCodeWorkflowSource(" + projectId + ")", "Failed to update code workflow source", exception,
                CodeWorkflowToolErrorType.UPDATE_SOURCE);
        }
    }

    private static Language resolveLanguage(String language) {
        if (StringUtils.isBlank(language)) {
            throw new ExecutionException(
                "Language must not be blank. Supported languages: JAVASCRIPT, PYTHON.",
                CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE);
        }

        Language resolvedLanguage;

        try {
            resolvedLanguage = Language.valueOf(
                language.trim()
                    .toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ExecutionException(
                "Unsupported language '" + language + "'. Supported languages: JAVASCRIPT, PYTHON.",
                CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE);
        }

        if (resolvedLanguage != Language.JAVASCRIPT && resolvedLanguage != Language.PYTHON) {
            throw new ExecutionException(
                "Unsupported language '" + language + "'. Supported languages: JAVASCRIPT, PYTHON.",
                CodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE);
        }

        return resolvedLanguage;
    }

    public record CodeWorkflowSourceSaveInfo(long projectId, int version) {
    }
}
