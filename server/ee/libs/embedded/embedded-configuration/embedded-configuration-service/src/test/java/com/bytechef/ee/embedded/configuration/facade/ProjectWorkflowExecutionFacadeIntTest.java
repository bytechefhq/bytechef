/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacadeImpl;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.listener.AutomationProjectConfigurationUpdatedEventListener;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserReferenceDeploymentService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.OAuth2ParametersFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class,
        ConnectedUserReferenceRolloutManagerIntTest.ConnectedUserServiceConfiguration.class,
        ProjectWorkflowExecutionFacadeIntTest.ProjectWorkflowExecutionFacadeConfiguration.class
    },
    properties = {
        "bytechef.edition=EE",
        "bytechef.workflow.repository.jdbc.enabled=true",
        "bytechef.webhook-url=/webhooks/{id}",
        "spring.liquibase.contexts=configuration,user,execution",
        "spring.main.allow-bean-definition-overriding=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    ActionDefinitionFacade.class, ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class,
    ClusterElementDefinitionService.class, ComponentConnectionFacade.class, ComponentDefinitionService.class,
    ConnectionDefinitionService.class, ConnectionFacade.class, ConnectionLifecycleFacade.class,
    ConnectionService.class, ContextService.class, EmbeddedPermissionEvaluator.class, EnvironmentService.class,
    GitHubProxyClient.class, JobFacade.class, JobService.class, McpComponentService.class,
    McpIntegrationComponentService.class,
    McpIntegrationInstanceConfigurationService.class, McpIntegrationInstanceConfigurationWorkflowService.class,
    McpIntegrationInstanceToolService.class,
    McpIntegrationInstanceWorkflowService.class, McpAutomationRowFacade.class, McpIntegrationInstanceRowFacade.class,
    McpServerService.class,
    McpToolService.class,
    OAuth2ParametersFacade.class, OAuth2Service.class, PrincipalJobFacade.class, PrincipalJobService.class,
    ProjectFacade.class, TaskDispatcherDefinitionService.class, TaskExecutionService.class, TaskFileStorage.class,
    TriggerDefinitionFacade.class, TriggerDefinitionService.class, TriggerExecutionService.class,
    TriggerFileStorage.class, TriggerLifecycleFacade.class, UserService.class, WorkflowCacheManager.class,
    WorkflowNodeParameterFacade.class, WorkflowNodeTestOutputService.class, WorkflowTestConfigurationFacade.class,
    WorkflowTestConfigurationService.class, WorkspaceConnectionFacade.class, WorkspaceFacade.class
})
class ProjectWorkflowExecutionFacadeIntTest {

    private static final long COPY_JOB_ID = 1L;
    private static final long OTHER_TEMPLATE_COPY_JOB_ID = 6L;
    private static final long OTHER_USER_JOB_ID = 3L;
    private static final long REFERENCE_JOB_ID = 2L;
    private static final long TEMPLATE_COPY_JOB_ID = 4L;
    private static final long TEMPLATE_REFERENCE_JOB_ID = 5L;

    @MockitoBean
    private AutomationProjectConfigurationUpdatedEventListener automationProjectConfigurationUpdatedEventListener;

    @Autowired
    private ConnectedUserProjectService connectedUserProjectService;

    @Autowired
    private ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService;

    @Autowired
    private ConnectedUserReferenceDeploymentService connectedUserReferenceDeploymentService;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @MockitoBean
    private WorkflowExecutionRowService workflowExecutionRowService;

    private final List<Long> matchedJobIds = new ArrayList<>();
    private final List<ExecutionRow> executionRows = new ArrayList<>();

    @BeforeEach
    void beforeEach() {
        matchedJobIds.clear();
        executionRows.clear();

        when(workflowExecutionRowService.getWorkflowExecutionRows(
            any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyList(), anyInt()))
                .thenAnswer(invocation -> {
                    List<Long> projectDeploymentIds = invocation.getArgument(3);
                    List<String> workflowIds = invocation.getArgument(5);

                    List<WorkflowExecutionRowDTO> rows = executionRows.stream()
                        .filter(executionRow -> projectDeploymentIds.contains(executionRow.projectDeploymentId()) &&
                            workflowIds.contains(executionRow.workflowId()))
                        .map(executionRow -> new WorkflowExecutionRowDTO(
                            WorkflowExecutionRowDTO.Kind.JOB, executionRow.jobId()))
                        .toList();

                    rows.forEach(row -> matchedJobIds.add(row.id()));

                    return new PageImpl<>(rows);
                });
    }

    @Test
    void testGetWorkflowExecutionsOfConnectedUserIncludesCopiesAndReferences() {
        long workspaceId = insertWorkspace();
        String suffix = UUID.randomUUID()
            .toString();

        ConnectedUser connectedUser = createConnectedUser("copy-and-reference-user-" + suffix);
        ConnectedUser otherConnectedUser = createConnectedUser("other-user-" + suffix);

        long copyProjectId = insertProject(workspaceId, "copy-" + suffix);
        long catalogProjectId = insertProject(workspaceId, "catalog-" + suffix);
        long otherUserProjectId = insertProject(workspaceId, "other-" + suffix);

        String copyWorkflowId = "copy-workflow-" + suffix;
        String referenceWorkflowId = "reference-workflow-" + suffix;
        String otherUserWorkflowId = "other-user-workflow-" + suffix;

        projectWorkflowService.addWorkflow(copyProjectId, 1, copyWorkflowId);
        projectWorkflowService.addWorkflow(catalogProjectId, 1, referenceWorkflowId);
        projectWorkflowService.addWorkflow(otherUserProjectId, 1, otherUserWorkflowId);

        connectedUserProjectService.create(Objects.requireNonNull(connectedUser.getId()), copyProjectId);
        connectedUserProjectService.create(Objects.requireNonNull(otherConnectedUser.getId()), otherUserProjectId);

        long copyProjectDeploymentId = insertProjectDeployment(copyProjectId, "__EMBEDDED__copy-" + suffix);
        long referenceProjectDeploymentId = insertProjectDeployment(
            catalogProjectId, "__EMBEDDED__reference-" + suffix);
        long otherUserProjectDeploymentId = insertProjectDeployment(
            otherUserProjectId, "__EMBEDDED__other-" + suffix);

        connectedUserReferenceDeploymentService.create(
            connectedUser.getId(), catalogProjectId, referenceProjectDeploymentId);

        executionRows.add(new ExecutionRow(COPY_JOB_ID, copyProjectDeploymentId, copyWorkflowId));
        executionRows.add(new ExecutionRow(REFERENCE_JOB_ID, referenceProjectDeploymentId, referenceWorkflowId));
        executionRows.add(new ExecutionRow(OTHER_USER_JOB_ID, otherUserProjectDeploymentId, otherUserWorkflowId));

        projectWorkflowExecutionFacade.getWorkflowExecutions(
            true, null, null, null, null, null, null, connectedUser.getId(), null, null, workspaceId, 0);

        assertThat(matchedJobIds).containsExactlyInAnyOrder(COPY_JOB_ID, REFERENCE_JOB_ID);
    }

    @Test
    void testGetEmbeddedWorkflowExecutionsOfTemplateWorkflowUuidIncludesReferencesAndCopies() {
        TemplateFixture templateFixture = createTemplateFixture();

        projectWorkflowExecutionFacade.getWorkflowExecutions(
            true, null, null, null, null, null, null, null, templateFixture.templateWorkflowUuid(), null,
            templateFixture.workspaceId(), 0);

        assertThat(matchedJobIds).containsExactlyInAnyOrder(TEMPLATE_COPY_JOB_ID, TEMPLATE_REFERENCE_JOB_ID);
    }

    @Test
    void testGetNonEmbeddedWorkflowExecutionsOfTemplateWorkflowUuidExcludesCopies() {
        TemplateFixture templateFixture = createTemplateFixture();

        projectWorkflowExecutionFacade.getWorkflowExecutions(
            null, null, null, null, null, null, null, null, templateFixture.templateWorkflowUuid(), null,
            templateFixture.workspaceId(), 0);

        assertThat(matchedJobIds).containsExactly(TEMPLATE_REFERENCE_JOB_ID);
    }

    private TemplateFixture createTemplateFixture() {
        long workspaceId = insertWorkspace();
        String suffix = UUID.randomUUID()
            .toString();

        ConnectedUser referencingConnectedUser = createConnectedUser("referencing-user-" + suffix);
        ConnectedUser copyingConnectedUser = createConnectedUser("copying-user-" + suffix);

        long templateProjectId = insertProject(workspaceId, "template-" + suffix);
        long copyProjectId = insertProject(workspaceId, "template-copy-" + suffix);
        long otherTemplateCopyProjectId = insertProject(workspaceId, "other-template-copy-" + suffix);

        String templateWorkflowId = "template-workflow-" + suffix;
        String copyWorkflowId = "template-copy-workflow-" + suffix;
        String otherTemplateCopyWorkflowId = "other-template-copy-workflow-" + suffix;

        ProjectWorkflow templateProjectWorkflow = projectWorkflowService.addWorkflow(
            templateProjectId, 1, templateWorkflowId);
        ProjectWorkflow copyProjectWorkflow = projectWorkflowService.addWorkflow(copyProjectId, 1, copyWorkflowId);
        ProjectWorkflow otherTemplateCopyProjectWorkflow = projectWorkflowService.addWorkflow(
            otherTemplateCopyProjectId, 1, otherTemplateCopyWorkflowId);

        String templateWorkflowUuid = templateProjectWorkflow.getUuidAsString();

        long templateProjectDeploymentId = insertProjectDeployment(
            templateProjectId, "__EMBEDDED__template-reference-" + suffix);
        long copyProjectDeploymentId = insertProjectDeployment(copyProjectId, "__EMBEDDED__template-copy-" + suffix);
        long otherTemplateCopyProjectDeploymentId = insertProjectDeployment(
            otherTemplateCopyProjectId, "__EMBEDDED__other-template-copy-" + suffix);

        connectedUserReferenceDeploymentService.create(
            Objects.requireNonNull(referencingConnectedUser.getId()), templateProjectId, templateProjectDeploymentId);

        createWorkflowCopy(copyingConnectedUser, copyProjectId, copyProjectWorkflow, templateWorkflowUuid);
        createWorkflowCopy(
            copyingConnectedUser, otherTemplateCopyProjectId, otherTemplateCopyProjectWorkflow,
            UUID.randomUUID()
                .toString());

        executionRows.add(new ExecutionRow(TEMPLATE_REFERENCE_JOB_ID, templateProjectDeploymentId, templateWorkflowId));
        executionRows.add(new ExecutionRow(TEMPLATE_COPY_JOB_ID, copyProjectDeploymentId, copyWorkflowId));
        executionRows.add(
            new ExecutionRow(
                OTHER_TEMPLATE_COPY_JOB_ID, otherTemplateCopyProjectDeploymentId, otherTemplateCopyWorkflowId));

        return new TemplateFixture(templateWorkflowUuid, workspaceId);
    }

    private void createWorkflowCopy(
        ConnectedUser connectedUser, long copyProjectId, ProjectWorkflow copyProjectWorkflow,
        String copiedFromWorkflowUuid) {

        ConnectedUserProject connectedUserProject = connectedUserProjectService.create(
            Objects.requireNonNull(connectedUser.getId()), copyProjectId);

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setConnectedUserProjectId(connectedUserProject.getId());
        connectedUserProjectWorkflow.setCopiedFromWorkflowUuid(copiedFromWorkflowUuid);
        connectedUserProjectWorkflow.setProjectWorkflowId(copyProjectWorkflow.getId());
        connectedUserProjectWorkflow.setWorkflowVersion(1);

        connectedUserProjectWorkflowService.create(connectedUserProjectWorkflow);
    }

    private ConnectedUser createConnectedUser(String externalUserId) {
        connectedUserService.createConnectedUser(externalUserId, Environment.PRODUCTION);

        return connectedUserService.getConnectedUser(externalUserId, Environment.PRODUCTION);
    }

    private long insertWorkspace() {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version)
                    VALUES (?, now(), 'test', now(), 'test', 0)
                    RETURNING id
                    """,
                Long.class, "test-" + UUID.randomUUID()),
            "workspace id");
    }

    private long insertProject(long workspaceId, String name) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO project
                        (name, uuid, workspace_id, created_date, created_by, last_modified_date, last_modified_by,
                         version)
                    VALUES (?, gen_random_uuid(), ?, now(), 'test', now(), 'test', 0)
                    RETURNING id
                    """,
                Long.class, name, workspaceId),
            "project id");
    }

    private long insertProjectDeployment(long projectId, String name) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO project_deployment
                        (project_id, project_version, name, enabled, environment, created_date, created_by,
                         last_modified_date, last_modified_by, version, uuid)
                    VALUES (?, 1, ?, true, 2, now(), 'test', now(), 'test', 0, gen_random_uuid())
                    RETURNING id
                    """,
                Long.class, projectId, name),
            "project deployment id");
    }

    private record ExecutionRow(long jobId, long projectDeploymentId, String workflowId) {
    }

    private record TemplateFixture(String templateWorkflowUuid, long workspaceId) {
    }

    @Configuration
    @Import(ProjectWorkflowExecutionFacadeImpl.class)
    static class ProjectWorkflowExecutionFacadeConfiguration {
    }
}
