/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.ai.mcp.tool.config.EmbeddedMcpToolIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = EmbeddedMcpToolIntTestConfiguration.class)
abstract class AbstractEmbeddedMcpServerToolIntTest {

    protected static final String FIRST_WORKFLOW_UUID = "7eed0000-0000-0000-0000-0000000000a1";
    protected static final String SECOND_WORKFLOW_UUID = "7eed0000-0000-0000-0000-0000000000a2";
    protected static final String FIRST_WORKFLOW_ID = "5eed0000-0000-0000-0000-0000000000b1";
    protected static final String SECOND_WORKFLOW_ID = "5eed0000-0000-0000-0000-0000000000b2";

    @Autowired
    protected EmbeddedMcpServerFacade embeddedMcpServerFacade;

    @Autowired
    protected IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;

    @Autowired
    protected IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    protected IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Autowired
    protected IntegrationService integrationService;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;

    @Autowired
    protected McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;

    @Autowired
    protected McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade;

    @Autowired
    protected PermissionService permissionService;

    @BeforeEach
    void beforeEachEmbeddedMcpServerToolIntTest() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        SecurityContextHolder.setContext(securityContext);

        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(permissionService.hasEmbeddedScope(anyString())).thenReturn(true);
        when(permissionService.hasEmbeddedScope(anyString(), any())).thenReturn(true);
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any())).thenReturn(true);
    }

    @AfterEach
    void afterEachEmbeddedMcpServerToolIntTest() {
        jdbcTemplate.execute("TRUNCATE TABLE mcp_server, integration, project, workflow CASCADE");

        SecurityContextHolder.clearContext();
    }

    protected long createAutomationProjectConfiguration() {
        long projectId = Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO project (name, uuid, workspace_id, created_date, created_by, last_modified_date,
                        last_modified_by, version)
                    VALUES ('CRM', gen_random_uuid(), 1049, now(), 'system', now(), 'system', 0)
                    RETURNING id
                    """,
                Long.class));

        long automationProjectConfigurationId = Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO automation_project_configuration (uuid, project_id, environment_id, project_version,
                        enabled, automation_hub_visible, name, created_date, created_by, last_modified_date,
                        last_modified_by, version)
                    VALUES (gen_random_uuid(), ?, 0, 1, true, true, 'Default', now(), 'system', now(), 'system', 1)
                    RETURNING id
                    """,
                Long.class, projectId));

        for (String workflowUuid : List.of(FIRST_WORKFLOW_UUID, SECOND_WORKFLOW_UUID)) {
            String workflowId = "wf-" + workflowUuid;

            jdbcTemplate.update(
                """
                    INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date,
                        last_modified_by, version)
                    VALUES (?, '{"label":"Workflow","triggers":[{"name":"newWorkflowCall_1","type":"workflow/v1/newWorkflowCall","parameters":{}}],"tasks":[]}',
                        0, now(), 'system', now(), 'system', 0)
                    """,
                workflowId);
            jdbcTemplate.update(
                """
                    INSERT INTO project_workflow (project_id, project_version, workflow_id, uuid, created_date,
                        created_by, last_modified_date, last_modified_by, version)
                    VALUES (?, 1, ?, ?, now(), 'system', now(), 'system', 0)
                    """,
                projectId, workflowId, UUID.fromString(workflowUuid));
        }

        return automationProjectConfigurationId;
    }

    protected long createIntegration() {
        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack");

        integration = integrationService.create(integration);

        return Objects.requireNonNull(integration.getId());
    }

    protected long createIntegrationInstanceConfiguration(long integrationId, Environment environment) {
        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(environment);
        integrationInstanceConfiguration.setIntegrationId(integrationId);
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Slack configuration");

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        long integrationInstanceConfigurationId = Objects.requireNonNull(integrationInstanceConfiguration.getId());

        for (String workflowId : List.of(FIRST_WORKFLOW_ID, SECOND_WORKFLOW_ID)) {
            jdbcTemplate.update(
                """
                    INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date,
                        last_modified_by, version)
                    VALUES (?, '{"tasks":[]}', 0, now(), 'system', now(), 'system', 0)
                    ON CONFLICT DO NOTHING
                    """,
                workflowId);

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                new IntegrationInstanceConfigurationWorkflow();

            integrationInstanceConfigurationWorkflow.setEnabled(true);
            integrationInstanceConfigurationWorkflow.setInputs(Map.of());
            integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
                integrationInstanceConfigurationId);
            integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

            integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);
        }

        return integrationInstanceConfigurationId;
    }

    protected McpComponent createMcpComponent(long mcpServerId, long integrationId) {
        return embeddedMcpServerFacade.createEmbeddedMcpComponent(
            new McpComponent("slack", 1, mcpServerId, null), integrationId,
            List.of(new McpTool("sendMessage", Map.of("channel", "general"))));
    }

    protected McpServer createMcpServer(Environment environment) {
        return createMcpServer("Support", environment);
    }

    protected McpServer createMcpServer(String name, Environment environment) {
        return embeddedMcpServerFacade.createEmbeddedMcpServer(name, environment, true);
    }

    protected McpTool getMcpTool(McpComponent mcpComponent) {
        List<McpTool> mcpTools = embeddedMcpServerFacade.getEmbeddedMcpComponentMcpTools(mcpComponent.getId());

        return mcpTools.getFirst();
    }

    protected List<McpAutomationProjectConfigurationDTO> getMcpAutomationProjectConfigurations(long mcpServerId) {
        return mcpAutomationProjectConfigurationFacade.getMcpServerMcpAutomationProjectConfigurations(mcpServerId);
    }

    protected List<Long> getMcpIntegrationInstanceConfigurationWorkflowIds(long mcpIntegrationInstanceConfigurationId) {
        List<McpIntegrationInstanceConfigurationWorkflow> mcpIntegrationInstanceConfigurationWorkflows =
            mcpIntegrationInstanceConfigurationWorkflowFacade
                .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                    mcpIntegrationInstanceConfigurationId);

        return mcpIntegrationInstanceConfigurationWorkflows.stream()
            .map(McpIntegrationInstanceConfigurationWorkflow::getIntegrationInstanceConfigurationWorkflowId)
            .toList();
    }

    protected long getIntegrationInstanceConfigurationWorkflowId(
        long integrationInstanceConfigurationId, String workflowId) {

        List<IntegrationInstanceConfigurationWorkflow> integrationInstanceConfigurationWorkflows =
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflows(
                integrationInstanceConfigurationId);

        return integrationInstanceConfigurationWorkflows.stream()
            .filter(integrationInstanceConfigurationWorkflow -> workflowId.equals(
                integrationInstanceConfigurationWorkflow.getWorkflowId()))
            .map(IntegrationInstanceConfigurationWorkflow::getId)
            .findFirst()
            .orElseThrow();
    }
}
