/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.a2a.tool;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.a2a.tool.config.A2aServerToolIntTestConfiguration;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.githubproxy.client.WorkflowTemplateProxyClient;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class, ComponentConnectionFacade.class,
    ComponentDefinitionService.class, ConnectionFacade.class, ConnectionLifecycleFacade.class,
    ConnectionService.class, EnvironmentService.class, GitHubProxyClient.class, JobFacade.class, JobService.class,
    PermissionService.class, PrincipalJobFacade.class, PrincipalJobService.class, SharedTemplateFileStorage.class,
    TaskExecutionService.class,
    TriggerDefinitionService.class, TriggerExecutionService.class, TriggerLifecycleFacade.class, UserService.class,
    WorkflowCacheManager.class, WorkflowNodeParameterFacade.class, WorkflowNodeTestOutputService.class,
    WorkflowTemplateProxyClient.class, WorkflowTestConfigurationService.class
})
@SpringBootTest(classes = A2aServerToolIntTestConfiguration.class)
abstract class AbstractA2aServerToolIntTest {

    @Autowired
    protected A2aProjectFacade a2aProjectFacade;

    @Autowired
    protected A2aProjectWorkflowFacade a2aProjectWorkflowFacade;

    @Autowired
    protected A2aServerFacade a2aServerFacade;

    @Autowired
    protected A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PermissionService permissionService;

    @Autowired
    protected PrincipalJobService principalJobService;

    @Autowired
    protected ProjectRepository projectRepository;

    @Autowired
    protected ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    protected WorkflowService workflowService;

    @Autowired
    protected WorkspaceRepository workspaceRepository;

    protected long workspaceId;

    @BeforeEach
    void beforeEachA2aServerToolIntTest() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        SecurityContextHolder.setContext(securityContext);

        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);

        workspaceId = createWorkspace("Support");
    }

    @AfterEach
    void afterEachA2aServerToolIntTest() {
        jdbcTemplate.execute("TRUNCATE TABLE a2a_server, project, workflow, workspace CASCADE");

        SecurityContextHolder.clearContext();
    }

    protected A2aProject attachProject(A2aServer a2aServer, Project project, String... workflowIds) {
        return a2aProjectFacade.createA2aProject(a2aServer.getId(), project.getId(), 1, List.of(workflowIds));
    }

    protected JsonNode callTool(String toolName, String toolInput) {
        return JsonUtils.readTree(callToolForText(toolName, toolInput, workspaceId));
    }

    protected String callToolForText(String toolName, String toolInput, long contextWorkspaceId) {
        ToolCallback toolCallback = getToolCallback(toolName);

        return toolCallback.call(
            toolInput,
            new ToolContext(
                Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, contextWorkspaceId)));
    }

    protected A2aServer createA2aServer(long serverWorkspaceId) {
        return a2aServerFacade.createA2aServer(
            serverWorkspaceId, new A2aServer("Support agent", "Answers tickets", Environment.PRODUCTION));
    }

    protected Project createProject(long projectWorkspaceId, String name) {
        Project project = Project.builder()
            .description(name)
            .name(name)
            .workspaceId(projectWorkspaceId)
            .build();

        return projectRepository.save(project);
    }

    protected Project createPublishedProject(long projectWorkspaceId, String name, String... workflowIds) {
        Project project = createProject(projectWorkspaceId, name);

        project.publish("v1");

        project = projectRepository.save(project);

        for (String workflowId : workflowIds) {
            projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 1, workflowId, UUID.randomUUID()));
        }

        return project;
    }

    protected String createWorkflow(String label) {
        return createWorkflow(label, "workflow/v1/newWorkflowCall");
    }

    protected String createWorkflow(String label, String triggerType) {
        String definition = JsonUtils.write(
            Map.of(
                "label", label, "tasks", List.of(),
                "triggers", List.of(Map.of("name", "trigger_1", "type", triggerType))));

        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return workflow.getId();
    }

    protected long createWorkspace(String name) {
        Workspace workspace = workspaceRepository.save(new Workspace(name));

        return workspace.getId();
    }

    protected A2aServer getA2aServer(long a2aServerId) {
        List<A2aServer> a2aServers = a2aServerFacade.getWorkspaceA2aServers(workspaceId);

        return a2aServers.stream()
            .filter(a2aServer -> a2aServer.getId() == a2aServerId)
            .findFirst()
            .orElseThrow();
    }

    protected List<A2aProjectWorkflow> getSkills(A2aProject a2aProject) {
        return a2aProjectWorkflowFacade.getA2aProjectA2aProjectWorkflows(a2aProject.getId());
    }

    protected ToolCallback getToolCallback(String toolName) {
        List<ToolCallback> toolCallbacks = a2aServerToolCallbacksFactory.writeToolCallbacks();

        return toolCallbacks.stream()
            .filter(toolCallback -> toolName.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }
}
