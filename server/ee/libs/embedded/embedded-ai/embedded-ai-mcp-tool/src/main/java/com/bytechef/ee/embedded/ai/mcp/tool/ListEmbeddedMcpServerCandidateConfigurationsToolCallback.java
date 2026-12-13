/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ListEmbeddedMcpServerCandidateConfigurationsToolCallback extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "listEmbeddedMcpServerCandidateConfigurations";

    private static final String DESCRIPTION = """
        List the configurations in the environment of an Embedded MCP server whose workflows can become tools of
        that server. Returns {automationProjectConfigurations: [{id, name, projectId, projectName, projectVersion,
        enabled}], integrationInstanceConfigurations: [{id, name, integrationId, integrationVersion, enabled}]}.
        Use listEmbeddedMcpServerEligibleWorkflows to see which workflows of one configuration can be tools.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."}
            },
            "required": ["mcpServerId"]
        }""";

    private final AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private final AutomationProjectFacade automationProjectFacade;
    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListEmbeddedMcpServerCandidateConfigurationsToolCallback(
        AutomationProjectConfigurationFacade automationProjectConfigurationFacade,
        AutomationProjectFacade automationProjectFacade, EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.automationProjectConfigurationFacade = automationProjectConfigurationFacade;
        this.automationProjectFacade = automationProjectFacade;
        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        long environmentId = mcpServer.getEnvironmentId();

        List<AutomationProjectConfigurationCandidate> automationProjectConfigurations = new ArrayList<>();

        List<AutomationProjectDTO> automationProjects = automationProjectFacade.getProjects(environmentId);

        for (AutomationProjectDTO automationProject : automationProjects) {
            if (automationProject.configurationCount() == 0) {
                continue;
            }

            List<AutomationProjectConfigurationDTO> automationProjectConfigurationDTOs =
                automationProjectConfigurationFacade.getConfigurations(automationProject.id(), environmentId);

            for (AutomationProjectConfigurationDTO automationProjectConfiguration : automationProjectConfigurationDTOs) {
                automationProjectConfigurations.add(
                    new AutomationProjectConfigurationCandidate(
                        automationProjectConfiguration.id(), automationProjectConfiguration.name(),
                        automationProject.id(), automationProject.name(),
                        automationProjectConfiguration.projectVersion(), automationProjectConfiguration.enabled()));
            }
        }

        List<IntegrationInstanceConfigurationCandidate> integrationInstanceConfigurations =
            integrationInstanceConfigurationFacade.getIntegrationInstanceConfigurations(
                environmentId, null, null, false)
                .stream()
                .map(IntegrationInstanceConfigurationCandidate::of)
                .toList();

        return new CandidateConfigurations(automationProjectConfigurations, integrationInstanceConfigurations);
    }

    public record CandidateConfigurations(
        List<AutomationProjectConfigurationCandidate> automationProjectConfigurations,
        List<IntegrationInstanceConfigurationCandidate> integrationInstanceConfigurations) {

        public CandidateConfigurations {
            automationProjectConfigurations = List.copyOf(automationProjectConfigurations);
            integrationInstanceConfigurations = List.copyOf(integrationInstanceConfigurations);
        }
    }

    public record AutomationProjectConfigurationCandidate(
        long id, String name, long projectId, String projectName, int projectVersion, boolean enabled) {
    }

    public record IntegrationInstanceConfigurationCandidate(
        @Nullable Long id, @Nullable String name, long integrationId, @Nullable Integer integrationVersion,
        boolean enabled) {

        static IntegrationInstanceConfigurationCandidate of(
            IntegrationInstanceConfigurationDTO integrationInstanceConfiguration) {

            return new IntegrationInstanceConfigurationCandidate(
                integrationInstanceConfiguration.id(), integrationInstanceConfiguration.name(),
                integrationInstanceConfiguration.integrationId(), integrationInstanceConfiguration.integrationVersion(),
                integrationInstanceConfiguration.enabled());
        }
    }
}
