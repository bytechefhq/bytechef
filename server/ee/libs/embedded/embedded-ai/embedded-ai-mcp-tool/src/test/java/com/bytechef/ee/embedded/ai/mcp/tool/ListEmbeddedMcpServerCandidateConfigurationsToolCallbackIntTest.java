/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.readResult;
import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.mcp.domain.McpServer;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ListEmbeddedMcpServerCandidateConfigurationsToolCallbackIntTest extends AbstractEmbeddedMcpServerToolIntTest {

    @Autowired
    private EnvironmentService environmentService;

    private AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private AutomationProjectFacade automationProjectFacade;
    private ListEmbeddedMcpServerCandidateConfigurationsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        automationProjectConfigurationFacade = mock(AutomationProjectConfigurationFacade.class);
        automationProjectFacade = mock(AutomationProjectFacade.class);

        toolCallback = new ListEmbeddedMcpServerCandidateConfigurationsToolCallback(
            automationProjectConfigurationFacade, automationProjectFacade, embeddedMcpServerFacade,
            integrationInstanceConfigurationFacade);
    }

    @Test
    void testListsOnlyTheConfigurationsOfTheServerEnvironment() {
        McpServer mcpServer = createMcpServer(Environment.STAGING);

        long integrationId = createIntegration();

        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.STAGING);

        createIntegrationInstanceConfiguration(integrationId, Environment.PRODUCTION);

        long environmentId = Environment.STAGING.ordinal();

        when(environmentService.getEnvironment(environmentId)).thenReturn(Environment.STAGING);
        when(automationProjectFacade.getProjects(environmentId))
            .thenReturn(List.of(automationProject(31L, "CRM", 1), automationProject(32L, "Billing", 0)));
        when(automationProjectConfigurationFacade.getConfigurations(31L, environmentId))
            .thenReturn(List.of(automationProjectConfiguration(41L, Environment.STAGING, List.of())));

        JsonNode resultNode = readResult(
            toolCallback.call("{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.STAGING)));

        assertThat(resultNode.path("automationProjectConfigurations")
            .size()).isEqualTo(1);
        assertThat(resultNode.at("/automationProjectConfigurations/0/id")
            .asLong()).isEqualTo(41L);
        assertThat(resultNode.at("/automationProjectConfigurations/0/projectName")
            .asString()).isEqualTo("CRM");
        assertThat(resultNode.path("integrationInstanceConfigurations")
            .size()).isEqualTo(1);
        assertThat(resultNode.at("/integrationInstanceConfigurations/0/id")
            .asLong()).isEqualTo(integrationInstanceConfigurationId);
        assertThat(resultNode.at("/integrationInstanceConfigurations/0/integrationId")
            .asLong()).isEqualTo(integrationId);
    }

    private static AutomationProjectDTO automationProject(long id, String name, int configurationCount) {
        return new AutomationProjectDTO(
            id, name, null, null, List.of(), true, 1, 1, List.of(), null, false, true, configurationCount, null);
    }

    private static AutomationProjectConfigurationDTO automationProjectConfiguration(
        long id, Environment environment, List<AutomationProjectConfigurationDTO.Workflow> workflows) {

        return new AutomationProjectConfigurationDTO(
            id, 31L, environment.ordinal(), "Default", null, 1, true, true, 0, workflows, Instant.now(), null);
    }
}
