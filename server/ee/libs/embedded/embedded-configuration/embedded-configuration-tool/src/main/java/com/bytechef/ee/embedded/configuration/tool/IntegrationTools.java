/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ee.embedded.configuration.domain.IntegrationVersion.Status;
import com.bytechef.ee.embedded.configuration.dto.IntegrationDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.IntegrationToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationDetailInfo;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationInfo;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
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
public class IntegrationTools {

    private static final Logger log = LoggerFactory.getLogger(IntegrationTools.class);

    private final IntegrationFacade integrationFacade;

    @SuppressFBWarnings("EI")
    public IntegrationTools(IntegrationFacade integrationFacade) {
        this.integrationFacade = integrationFacade;
    }

    @Tool(
        description = "List all integrations in ByteChef. Returns a list of integrations with their basic information including id, name, description, wrapped component, and status.")
    public List<IntegrationInfo> listIntegrations() {
        try {
            List<IntegrationInfo> integrationInfos = integrationFacade.getIntegrations(null, false, null, null, false)
                .stream()
                .map(IntegrationTools::getIntegrationInfo)
                .toList();

            if (log.isDebugEnabled()) {
                log.debug("listIntegrations(): Found {} integrations", integrationInfos.size());
            }

            return integrationInfos;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "listIntegrations()", "Failed to list integrations", exception,
                IntegrationToolErrorType.LIST_INTEGRATIONS);
        }
    }

    @Tool(
        description = "Get comprehensive information about a specific integration. Returns detailed information including id, name, description, wrapped component, status, and the integration_workflow_ids of its workflows.")
    public IntegrationDetailInfo getIntegration(
        @ToolParam(description = "The ID of the integration to retrieve") long integrationId) {

        try {
            IntegrationDTO integrationDTO = integrationFacade.getIntegration(integrationId);

            if (log.isDebugEnabled()) {
                log.debug("getIntegration({}): Retrieved integration", integrationId);
            }

            return getIntegrationDetailInfo(integrationDTO);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "getIntegration(" + integrationId + ")", "Failed to get integration", exception,
                IntegrationToolErrorType.GET_INTEGRATION);
        }
    }

    @Tool(
        description = "Full-text search across all integrations. Returns a list of integrations matching the search query in name or description.")
    public List<IntegrationInfo> searchIntegrations(
        @ToolParam(description = "The search query to match against integration names and descriptions") String query) {

        try {
            String lowerQuery = query.trim()
                .toLowerCase();

            List<IntegrationInfo> matchingIntegrations = integrationFacade
                .getIntegrations(null, false, null, null, false)
                .stream()
                .filter(integrationDTO -> {
                    String name = StringUtils.defaultString(integrationDTO.name())
                        .toLowerCase();
                    String description = StringUtils.defaultString(integrationDTO.description())
                        .toLowerCase();

                    return name.contains(lowerQuery) || description.contains(lowerQuery);
                })
                .map(IntegrationTools::getIntegrationInfo)
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchIntegrations({}): Found {} integrations matching query", query, matchingIntegrations.size());
            }

            return matchingIntegrations;
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "searchIntegrations(" + query + ")", "Failed to search integrations", exception,
                IntegrationToolErrorType.SEARCH_INTEGRATIONS);
        }
    }

    @Tool(
        description = "Create a new integration that wraps a component. Returns the created integration information. An integration is bound to a single component identified by componentName/componentVersion.")
    public IntegrationInfo createIntegration(
        @ToolParam(description = "The name of the component the integration wraps (e.g. 'slack')") String componentName,
        @ToolParam(description = "The version of the component the integration wraps") int componentVersion,
        @ToolParam(required = false, description = "The name of the new integration") String name,
        @ToolParam(required = false, description = "The description of the new integration") String description,
        @ToolParam(
            required = false,
            description = "Whether the integration allows multiple connected instances (defaults to false)") Boolean multipleInstances) {

        try {
            IntegrationDTO integrationDTO = new IntegrationDTO(
                null, false, null, componentName, componentVersion, null, null, StringUtils.trimToNull(description),
                null, null, null, List.of(), List.of(), null, null, null, null, null,
                multipleInstances != null && multipleInstances, StringUtils.trimToNull(name), null, List.of(), null, 0,
                false);

            long integrationId = integrationFacade.createIntegration(integrationDTO);

            IntegrationDTO createdIntegrationDTO = integrationFacade.getIntegration(integrationId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "createIntegration({}, {}, {}): Created integration {}", componentName, componentVersion, name,
                    integrationId);
            }

            return getIntegrationInfo(createdIntegrationDTO);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "createIntegration(" + componentName + ", " + componentVersion + ", " + name + ")",
                "Failed to create integration", exception, IntegrationToolErrorType.CREATE_INTEGRATION);
        }
    }

    @Tool(
        description = "Update an integration's name and/or description. Returns the updated integration information.")
    public IntegrationInfo updateIntegration(
        @ToolParam(description = "The ID of the integration to update") long integrationId,
        @ToolParam(required = false, description = "The new name of the integration") String name,
        @ToolParam(required = false, description = "The new description of the integration") String description) {

        try {
            IntegrationDTO existing = integrationFacade.getIntegration(integrationId);

            String newName = StringUtils.isBlank(name) ? existing.name() : name.trim();
            String newDescription = description != null ? description : existing.description();

            IntegrationDTO integrationDTO = new IntegrationDTO(
                existing.category(), existing.codeWorkflow(), existing.codeWorkflowLanguage(), existing.componentName(),
                existing.componentVersion(), existing.createdBy(), existing.createdDate(), newDescription,
                existing.developmentConfigurationCount(), existing.icon(), existing.id(),
                existing.integrationVersions(), existing.integrationWorkflowIds(),
                existing.lastModifiedBy(), existing.lastModifiedDate(), existing.lastPublishedDate(),
                existing.lastStatus(), existing.lastIntegrationVersion(), existing.multipleInstances(), newName,
                existing.permissionExpression(), existing.tags(), existing.title(), existing.version(),
                existing.unpublishedChanges());

            integrationFacade.updateIntegration(integrationDTO);

            IntegrationDTO updatedIntegrationDTO = integrationFacade.getIntegration(integrationId);

            if (log.isDebugEnabled()) {
                log.debug("updateIntegration({}, {}): Updated integration", integrationId, name);
            }

            return getIntegrationInfo(updatedIntegrationDTO);
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "updateIntegration(" + integrationId + ", " + name + ")", "Failed to update integration",
                exception, IntegrationToolErrorType.UPDATE_INTEGRATION);
        }
    }

    @Tool(
        description = "Delete an integration and all its workflows. Returns a confirmation message.")
    public String deleteIntegration(
        @ToolParam(description = "The ID of the integration to delete") long integrationId) {

        try {
            IntegrationDTO integrationDTO = integrationFacade.getIntegration(integrationId);

            String name = integrationDTO.name();

            integrationFacade.deleteIntegration(integrationId);

            if (log.isDebugEnabled()) {
                log.debug("deleteIntegration({}): Deleted integration", integrationId);
            }

            return "Integration '" + name + "' (ID: " + integrationId +
                ") has been successfully deleted along with all its workflows.";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "deleteIntegration(" + integrationId + ")", "Failed to delete integration", exception,
                IntegrationToolErrorType.DELETE_INTEGRATION);
        }
    }

    @Tool(
        description = "Publish an integration version for deployment. Returns a confirmation message.")
    public String publishIntegration(
        @ToolParam(description = "The ID of the integration to publish") long integrationId,
        @ToolParam(required = false, description = "The description for this published version") String description) {

        try {
            integrationFacade.publishIntegration(integrationId, StringUtils.trimToNull(description));

            if (log.isDebugEnabled()) {
                log.debug("publishIntegration({}, {}): Published integration", integrationId, description);
            }

            return "Integration (ID: " + integrationId + ") has been successfully published.";
        } catch (RuntimeException exception) {
            throw ToolFailures.toExecutionException(
                log, "publishIntegration(" + integrationId + ", " + description + ")", "Failed to publish integration",
                exception, IntegrationToolErrorType.PUBLISH_INTEGRATION);
        }
    }

    private static IntegrationInfo getIntegrationInfo(IntegrationDTO integrationDTO) {
        return new IntegrationInfo(
            integrationDTO.id(), integrationDTO.name(), integrationDTO.description(), integrationDTO.componentName(),
            resolveStatus(integrationDTO), integrationDTO.createdDate(), integrationDTO.lastModifiedDate());
    }

    private static IntegrationDetailInfo getIntegrationDetailInfo(IntegrationDTO integrationDTO) {
        List<Long> integrationWorkflowIds = integrationDTO.integrationWorkflowIds();

        return new IntegrationDetailInfo(
            integrationDTO.id(), integrationDTO.name(), integrationDTO.description(), integrationDTO.componentName(),
            integrationDTO.componentVersion(), resolveStatus(integrationDTO), integrationDTO.multipleInstances(),
            integrationWorkflowIds == null ? List.of() : integrationWorkflowIds, integrationDTO.createdDate(),
            integrationDTO.lastModifiedDate(),
            integrationDTO.lastPublishedDate());
    }

    private static Status resolveStatus(IntegrationDTO integrationDTO) {
        Status status = integrationDTO.lastStatus();

        if (status != null) {
            return status;
        }

        return integrationDTO.lastPublishedDate() == null ? Status.DRAFT : Status.PUBLISHED;
    }
}
