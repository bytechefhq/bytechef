/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedMcpServerToolCallbacksFactory {

    private final AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private final AutomationProjectFacade automationProjectFacade;
    private final EmbeddedMcpServerFacade embeddedMcpServerFacade;
    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;
    private final McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;
    private final McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public EmbeddedMcpServerToolCallbacksFactory(
        AutomationProjectConfigurationFacade automationProjectConfigurationFacade,
        AutomationProjectFacade automationProjectFacade, EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade) {

        this.automationProjectConfigurationFacade = automationProjectConfigurationFacade;
        this.automationProjectFacade = automationProjectFacade;
        this.embeddedMcpServerFacade = embeddedMcpServerFacade;
        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationFacade = mcpIntegrationInstanceConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationWorkflowFacade = mcpIntegrationInstanceConfigurationWorkflowFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new GetEmbeddedMcpServerToolCallback(embeddedMcpServerFacade));
        toolCallbacks.add(
            new ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallback(
                embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade));
        toolCallbacks.add(
            new ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallback(
                embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
                mcpIntegrationInstanceConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade));
        toolCallbacks.add(
            new ListEmbeddedMcpServerCandidateConfigurationsToolCallback(
                automationProjectConfigurationFacade, automationProjectFacade, embeddedMcpServerFacade,
                integrationInstanceConfigurationFacade));
        toolCallbacks.add(
            new ListEmbeddedMcpServerEligibleWorkflowsToolCallback(
                automationProjectConfigurationFacade, embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
                mcpAutomationProjectConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(new UpdateEmbeddedMcpServerToolCallback(embeddedMcpServerFacade));
        toolCallbacks.add(
            new UpdateEmbeddedMcpToolEnabledToolCallback(
                embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade,
                mcpIntegrationInstanceConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade));
        toolCallbacks.add(
            new SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallback(
                embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade));
        toolCallbacks.add(
            new RemoveEmbeddedMcpAutomationProjectConfigurationToolCallback(
                embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade));
        toolCallbacks.add(
            new SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallback(
                embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
                mcpIntegrationInstanceConfigurationFacade));
        toolCallbacks.add(
            new RemoveEmbeddedMcpIntegrationInstanceConfigurationToolCallback(
                embeddedMcpServerFacade, mcpIntegrationInstanceConfigurationFacade));

        return toolCallbacks;
    }
}
