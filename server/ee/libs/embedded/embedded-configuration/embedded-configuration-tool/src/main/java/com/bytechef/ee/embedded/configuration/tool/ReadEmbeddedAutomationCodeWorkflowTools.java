/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowSourceDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowStateDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationCodeWorkflowToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationCodeWorkflowInfo;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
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
public class ReadEmbeddedAutomationCodeWorkflowTools {

    private static final Logger log = LoggerFactory.getLogger(ReadEmbeddedAutomationCodeWorkflowTools.class);

    private final AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade;
    private final AutomationProjectFacade automationProjectFacade;

    @SuppressFBWarnings("EI")
    public ReadEmbeddedAutomationCodeWorkflowTools(
        AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade,
        AutomationProjectFacade automationProjectFacade) {

        this.automationProjectCodeWorkflowFacade = automationProjectCodeWorkflowFacade;
        this.automationProjectFacade = automationProjectFacade;
    }

    @Tool(
        description = "Read the source code of an Embedded automation authored as a code workflow, by the automation's ID. Returns the source code as text.")
    public String getEmbeddedAutomationCodeWorkflowSource(
        @ToolParam(description = "The ID of the Embedded automation") long automationProjectId) {

        try {
            AutomationProjectCodeWorkflowSourceDTO codeWorkflowSource =
                automationProjectCodeWorkflowFacade.getCodeWorkflowSource(automationProjectId);

            return codeWorkflowSource.content();
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "getEmbeddedAutomationCodeWorkflowSource(" + automationProjectId + ")",
                "Failed to get Embedded automation code workflow source", exception,
                EmbeddedAutomationCodeWorkflowToolErrorType.GET_SOURCE);
        }
    }

    @Tool(
        description = "List the Embedded automations authored as code workflows. Returns each automation's ID, name and language.")
    public List<EmbeddedAutomationCodeWorkflowInfo> listEmbeddedAutomationCodeWorkflows() {
        try {
            return automationProjectFacade.getProjects()
                .stream()
                .filter(AutomationProjectDTO::codeWorkflowProject)
                .map(automationProject -> new EmbeddedAutomationCodeWorkflowInfo(
                    automationProject.id(), automationProject.name(), resolveLanguage(automationProject.id())))
                .toList();
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "listEmbeddedAutomationCodeWorkflows()", "Failed to list Embedded automation code workflows",
                exception, EmbeddedAutomationCodeWorkflowToolErrorType.LIST);
        }
    }

    private @Nullable String resolveLanguage(long automationProjectId) {
        return automationProjectCodeWorkflowFacade.getCodeWorkflowState(automationProjectId)
            .map(AutomationProjectCodeWorkflowStateDTO::language)
            .map(Enum::name)
            .orElse(null);
    }
}
