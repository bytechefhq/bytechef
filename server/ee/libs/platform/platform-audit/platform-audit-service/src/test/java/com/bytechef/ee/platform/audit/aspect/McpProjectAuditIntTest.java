/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.audit.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.mcp.audit.McpProjectAuditEvents;
import com.bytechef.automation.ai.mcp.audit.McpProjectAuditMapper;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.facade.McpProjectAccessFacadeImpl;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacadeImpl;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowAccessFacadeImpl;
import com.bytechef.automation.ai.mcp.security.McpComponentConnectionSecurity;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.platform.audit.config.AuditIntTestConfiguration;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.mcp.facade.McpServerAccessFacade;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AuditIntTestConfiguration.class)
@ActiveProfiles("testint")
@Import({
    McpProjectAuditMapper.class, McpProjectAccessFacadeImpl.class, McpProjectFacadeImpl.class,
    McpProjectWorkflowAccessFacadeImpl.class, PostgreSQLContainerConfiguration.class
})
@MockitoBean(types = {
    ComponentConnectionFacade.class, ConnectionService.class, McpComponentConnectionSecurity.class,
    McpProjectService.class,
    McpProjectWorkflowService.class, McpServerAccessFacade.class, McpServerService.class, ProjectDeploymentFacade.class,
    ProjectDeploymentService.class, ProjectDeploymentWorkflowService.class, ProjectService.class,
    ProjectWorkflowService.class, WorkflowService.class, WorkflowTestConfigurationService.class,
    WorkspaceMcpServerService.class
})
class McpProjectAuditIntTest {

    private static final long MCP_PROJECT_ID = 7L;
    private static final long MCP_SERVER_ID = 2L;
    private static final long PROJECT_DEPLOYMENT_ID = 11L;
    private static final long PROJECT_ID = 3L;

    @Autowired
    private McpProjectFacade mcpProjectFacade;

    @Autowired
    private McpProjectService mcpProjectService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectService projectService;

    @BeforeEach
    void beforeEach() {
        persistenceAuditEventRepository.deleteAll();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("alice", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testDeleteRecordsTheMcpProjectId() {
        when(mcpProjectService.fetchMcpProject(MCP_PROJECT_ID))
            .thenReturn(Optional.of(new McpProject(MCP_PROJECT_ID, PROJECT_DEPLOYMENT_ID, MCP_SERVER_ID)));

        mcpProjectFacade.deleteMcpProject(MCP_PROJECT_ID);

        verify(projectDeploymentFacade).deleteProjectDeployment(PROJECT_DEPLOYMENT_ID);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(McpProjectAuditEvents.MCP_PROJECT_DELETED);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo("alice");
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("mcpProjectId", "7");
    }

    @Test
    void testFailedCreateThroughTheShortOverloadRecordsExactlyOneError() {
        when(projectService.getProject(PROJECT_ID)).thenThrow(new NoSuchElementException("Project 3 not found"));

        assertThatThrownBy(() -> mcpProjectFacade.createMcpProject(MCP_SERVER_ID, PROJECT_ID, 1, List.of("workflow1")))
            .isInstanceOf(NoSuchElementException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(McpProjectAuditEvents.MCP_PROJECT_CREATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("errorClass", NoSuchElementException.class.getName())
            .containsEntry("mcpServerId", "2")
            .containsEntry("projectId", "3")
            .containsEntry("projectVersion", "1")
            .doesNotContainKey("mcpProjectId");
    }

    @Test
    void testUpdateThroughTheShortOverloadRecordsTheMcpProjectAndItsWorkflowsOnce() {
        when(mcpProjectService.fetchMcpProject(MCP_PROJECT_ID))
            .thenReturn(Optional.of(new McpProject(MCP_PROJECT_ID, PROJECT_DEPLOYMENT_ID, MCP_SERVER_ID)));

        mcpProjectFacade.updateMcpProject(MCP_PROJECT_ID, List.of());

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(McpProjectAuditEvents.MCP_PROJECT_UPDATED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "SUCCESS")
            .containsEntry("mcpProjectId", "7")
            .containsEntry("mcpServerId", "2")
            .containsEntry("workflowIds", "[]")
            .doesNotContainKey("dataError");
    }

    @Test
    void testCloneOfAnUnknownMcpProjectRecordsTheSourceAndTheTargetServer() {
        when(mcpProjectService.fetchMcpProject(MCP_PROJECT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mcpProjectFacade.cloneMcpProject(MCP_PROJECT_ID, MCP_SERVER_ID, 1))
            .isInstanceOf(IllegalArgumentException.class);

        PersistentAuditEvent persistentAuditEvent = findSingleEvent();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(McpProjectAuditEvents.MCP_PROJECT_CLONED);
        assertThat(persistentAuditEvent.getData())
            .containsEntry("result", "ERROR")
            .containsEntry("sourceMcpProjectId", "7")
            .containsEntry("mcpServerId", "2")
            .doesNotContainKeys("mcpProjectId", "dataError");
    }

    private PersistentAuditEvent findSingleEvent() {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }
}
