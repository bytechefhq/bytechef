/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolCallbacksFactory;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfiguration
@ConditionalOnEEVersion
public class EmbeddedMcpServerToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean({
        AutomationProjectConfigurationFacade.class, AutomationProjectFacade.class, EmbeddedMcpServerFacade.class,
        IntegrationInstanceConfigurationFacade.class, McpAutomationProjectConfigurationFacade.class,
        McpIntegrationInstanceConfigurationFacade.class, McpIntegrationInstanceConfigurationWorkflowFacade.class
    })
    EmbeddedMcpServerToolCallbacksFactory embeddedMcpServerToolCallbacksFactory(
        AutomationProjectConfigurationFacade automationProjectConfigurationFacade,
        AutomationProjectFacade automationProjectFacade, EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade) {

        return new EmbeddedMcpServerToolCallbacksFactory(
            automationProjectConfigurationFacade, automationProjectFacade, embeddedMcpServerFacade,
            integrationInstanceConfigurationFacade, mcpAutomationProjectConfigurationFacade,
            mcpIntegrationInstanceConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade);
    }
}
