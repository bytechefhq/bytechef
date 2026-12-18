/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationCodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
public class EmbeddedAutomationCodeWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedAutomationCodeWorkflowTools.class);

    private final AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade;

    @SuppressFBWarnings("EI")
    public EmbeddedAutomationCodeWorkflowTools(
        AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade) {

        this.automationProjectCodeWorkflowFacade = automationProjectCodeWorkflowFacade;
    }

    @Tool(
        description = "Create a new Embedded automation authored as a code workflow, from a starter template. Supported languages are JAVASCRIPT and PYTHON (JAVA is not supported). Returns a confirmation message with the created automation's ID.")
    public String createEmbeddedAutomationCodeWorkflow(
        @ToolParam(description = "The name of the Embedded automation; it must be unique") String name,
        @ToolParam(description = "Language of the code workflow: JAVASCRIPT or PYTHON") String language,
        @ToolParam(
            required = false,
            description = "The description of the Embedded automation") @Nullable String description) {

        Language resolvedLanguage = CodeWorkflowLanguages.resolveEditableLanguage(
            language, EmbeddedAutomationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE);

        try {
            long automationProjectId = automationProjectCodeWorkflowFacade.createEmptyCodeWorkflow(
                name, resolvedLanguage, StringUtils.trimToNull(description), null, List.of(), null);

            return "Created Embedded automation code workflow " + automationProjectId + " (" + name + ").";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "createEmbeddedAutomationCodeWorkflow(" + name + ")",
                "Failed to create Embedded automation code workflow", exception,
                EmbeddedAutomationCodeWorkflowToolErrorType.CREATE);
        }
    }

    @Tool(
        description = "Replace the source code of an Embedded automation authored as a code workflow. The source is compiled first and nothing is saved if it fails. Saving changes only the draft. Returns a confirmation message.")
    public String updateEmbeddedAutomationCodeWorkflowSource(
        @ToolParam(description = "The ID of the Embedded automation to update") long automationProjectId,
        @ToolParam(description = "The new source code of the code workflow") String content) {

        try {
            automationProjectCodeWorkflowFacade.updateCodeWorkflowSource(automationProjectId, content);

            return "Updated Embedded automation code workflow " + automationProjectId + ".";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "updateEmbeddedAutomationCodeWorkflowSource(" + automationProjectId + ")",
                "Failed to update Embedded automation code workflow source", exception,
                EmbeddedAutomationCodeWorkflowToolErrorType.UPDATE_SOURCE);
        }
    }
}
