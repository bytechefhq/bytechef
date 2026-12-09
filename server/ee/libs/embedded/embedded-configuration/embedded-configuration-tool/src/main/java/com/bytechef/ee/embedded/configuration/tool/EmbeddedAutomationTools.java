/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationInfo;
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
public class EmbeddedAutomationTools {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedAutomationTools.class);

    private final AutomationProjectFacade automationProjectFacade;

    @SuppressFBWarnings("EI")
    public EmbeddedAutomationTools(AutomationProjectFacade automationProjectFacade) {
        this.automationProjectFacade = automationProjectFacade;
    }

    @Tool(
        description = "List the Embedded automations: the automation projects an admin builds and publishes to connected users through the Automation Hub. Returns each automation's id, name, description and publication state.")
    public List<EmbeddedAutomationInfo> listEmbeddedAutomations() {
        try {
            return automationProjectFacade.getProjects()
                .stream()
                .map(EmbeddedAutomationInfo::of)
                .toList();
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "listEmbeddedAutomations()", "Failed to list Embedded automations", exception,
                EmbeddedAutomationToolErrorType.LIST);
        }
    }

    @Tool(description = "Get one Embedded automation by id, with its publication state.")
    public EmbeddedAutomationInfo getEmbeddedAutomation(
        @ToolParam(description = "The ID of the Embedded automation") long projectId) {

        try {
            return EmbeddedAutomationInfo.of(automationProjectFacade.getProject(projectId));
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "getEmbeddedAutomation(" + projectId + ")", "Failed to get Embedded automation", exception,
                EmbeddedAutomationToolErrorType.GET);
        }
    }

    @Tool(
        description = "Create an Embedded automation. Returns it; add workflows with createEmbeddedAutomationWorkflow, using its id as projectId.")
    public EmbeddedAutomationInfo createEmbeddedAutomation(
        @ToolParam(description = "The name of the Embedded automation") String name,
        @ToolParam(
            required = false,
            description = "The description of the Embedded automation") @Nullable String description) {

        try {
            long projectId = automationProjectFacade.createProject(
                name, StringUtils.defaultString(description), null, List.of(), null);

            AutomationProjectDTO automationProjectDTO = automationProjectFacade.getProject(projectId);

            return EmbeddedAutomationInfo.of(automationProjectDTO);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "createEmbeddedAutomation(" + name + ")", "Failed to create Embedded automation", exception,
                EmbeddedAutomationToolErrorType.CREATE);
        }
    }

    @Tool(
        description = "Publish the current draft of an Embedded automation as a new version for connected users. Returns the published version number.")
    public String publishEmbeddedAutomation(
        @ToolParam(description = "The ID of the Embedded automation to publish") long projectId,
        @ToolParam(
            required = false,
            description = "The description for this published version") @Nullable String description) {

        try {
            int version = automationProjectFacade.publishProject(projectId, StringUtils.trimToNull(description));

            return "Embedded automation (ID: " + projectId + ") has been published as version " + version + ".";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "publishEmbeddedAutomation(" + projectId + ")", "Failed to publish Embedded automation",
                exception, EmbeddedAutomationToolErrorType.PUBLISH);
        }
    }
}
