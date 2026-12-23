/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationTestSupport;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacadeIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.listener.AutomationProjectConfigurationUpdatedEventListener;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.OAuth2ParametersFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class,
        ConnectedUserRunResolverIntTest.ConnectedUserServiceConfiguration.class
    },
    properties = {
        "bytechef.edition=EE",
        "bytechef.workflow.repository.jdbc.enabled=true",
        "bytechef.webhook-url=/webhooks/{id}",
        "spring.liquibase.contexts=configuration,user",
        "spring.main.allow-bean-definition-overriding=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    ActionDefinitionFacade.class, ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class,
    ClusterElementDefinitionService.class, ComponentConnectionFacade.class, ComponentDefinitionService.class,
    ConnectionDefinitionService.class, ConnectionFacade.class, ConnectionLifecycleFacade.class,
    ConnectionService.class, EmbeddedPermissionEvaluator.class, EnvironmentService.class, GitHubProxyClient.class,
    JobFacade.class, JobService.class, McpComponentService.class, McpIntegrationComponentService.class,
    McpIntegrationInstanceConfigurationService.class,
    McpIntegrationInstanceConfigurationWorkflowService.class, McpIntegrationInstanceToolService.class,
    McpIntegrationInstanceWorkflowService.class, McpAutomationRowFacade.class, McpIntegrationInstanceRowFacade.class,
    McpServerService.class, McpToolService.class, OAuth2ParametersFacade.class, OAuth2Service.class,
    PermissionService.class,
    PrincipalJobFacade.class, PrincipalJobService.class,
    TaskDispatcherDefinitionService.class, TaskExecutionService.class,
    TriggerDefinitionFacade.class, TriggerDefinitionService.class, TriggerExecutionService.class,
    TriggerLifecycleFacade.class, UserService.class, WorkflowCacheManager.class, WorkflowNodeParameterFacade.class,
    WorkflowNodeTestOutputService.class, WorkflowTestConfigurationFacade.class, WorkflowTestConfigurationService.class,
    WorkspaceConnectionFacade.class, WorkspaceFacade.class
})
class ConnectedUserRunResolverIntTest {

    private static final AtomicLong NEXT_CONNECTION_ID = new AtomicLong(5000L);

    private static final String UNFIXED_TOOL_WORKFLOW_DEFINITION = """
        {"label":"Agent","triggers":[],"tasks":[{"name":"aiAgent1","type":"aiAgent/v1/chat","parameters":{},
         "clusterElements":{"tools":[{"name":"createWorkflow1","type":"connectedUserWorkflow/v1/createWorkflow",
                                      "parameters":{"group":"group-1"}}]}}]}
        """;

    private static final String SLACK_WORKFLOW_DEFINITION = """
        {"label":"Post","triggers":[],"tasks":[{"name":"postMessage1","type":"slack/v1/postMessage","parameters":{}}]}
        """;

    @Autowired
    private AutomationProjectConfigurationService automationProjectConfigurationService;

    @Autowired
    private AutomationProjectFacade automationProjectFacade;

    @MockitoBean
    private AutomationProjectConfigurationUpdatedEventListener automationProjectConfigurationUpdatedEventListener;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectedUserConnectionService connectedUserConnectionService;

    @Autowired
    private ConnectedUserProjectFacade connectedUserProjectFacade;

    @Autowired
    private ConnectedUserProjectService connectedUserProjectService;

    @Autowired
    private ConnectedUserRunResolver connectedUserRunResolver;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade;

    @Autowired
    private ConnectionFacade connectionFacade;

    @Autowired
    private ConnectionService connectionService;

    private final Map<Long, Connection> embeddedConnections = new ConcurrentHashMap<>();

    @Autowired
    private EmbeddedPermissionEvaluator embeddedPermissionEvaluator;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @BeforeEach
    void setUp() {
        when(componentDefinitionService.getComponentDefinition(anyString(), anyInt()))
            .thenReturn(new ComponentDefinition("slack"));
        when(connectionService.getConnections(PlatformType.EMBEDDED))
            .thenReturn(List.of());
        when(environmentService.getEnvironment(Environment.PRODUCTION.ordinal()))
            .thenReturn(Environment.PRODUCTION);

        when(principalJobService.getJobIds(
            any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyInt()))
                .thenReturn(Page.empty());

        when(embeddedPermissionEvaluator.evaluate(any(), any()))
            .thenReturn(true);

        ComponentConnection slot = new ComponentConnection("slack", 1, "postMessage1", "slack", true);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(slot));
        when(componentConnectionFacade.getComponentConnection(anyString(), eq("postMessage1"), eq("slack")))
            .thenReturn(slot);
        when(connectionFacade.getConnections(anyList(), eq(PlatformType.EMBEDDED)))
            .thenAnswer(invocation -> {
                List<Long> connectionIds = invocation.getArgument(0);

                return connectionIds.stream()
                    .map(connectionId -> ConnectionDTO.builder()
                        .componentName("slack")
                        .id(connectionId)
                        .build())
                    .toList();
            });
        when(connectionService.getConnections(anyList()))
            .thenAnswer(invocation -> {
                List<Long> connectionIds = invocation.getArgument(0);

                return connectionIds.stream()
                    .map(embeddedConnections::get)
                    .filter(Objects::nonNull)
                    .toList();
            });
        when(connectionService.getConnection(anyLong()))
            .thenAnswer(invocation -> {
                Connection connection = new Connection();

                connection.setComponentName("slack");
                connection.setId(invocation.getArgument(0));

                return connection;
            });
    }

    @Test
    void testResolvesUserCopyRun() {
        long automationProjectId = createAutomationProject("Copy Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        String copyWorkflowUuid = connectedUserProjectFacade.copyWorkflowTemplate(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        connectedUserProjectFacade.publishProjectWorkflow(
            connectedUser.getExternalId(), copyWorkflowUuid, "published", null);

        ConnectedUserProject connectedUserProject = connectedUserProjectService
            .fetchConnectUserProject(connectedUser.getExternalId(), Environment.PRODUCTION)
            .orElseThrow();

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), Environment.PRODUCTION);

        String workflowId = projectWorkflowService
            .fetchProjectWorkflowWorkflowId(projectDeploymentId, copyWorkflowUuid)
            .orElseThrow();

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(
            mockDeployedRun(projectDeploymentId, workflowId));

        assertThat(connectedUserRun).contains(
            new ConnectedUserRun(
                Objects.requireNonNull(connectedUser.getId()), connectedUser.getExternalId(), Environment.PRODUCTION,
                copyWorkflowUuid));
    }

    @Test
    void testResolvesRunThatStartedBeforeTheProjectWasRepublished() {
        long automationProjectId = createAutomationProject("Republished Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        String copyWorkflowUuid = connectedUserProjectFacade.copyWorkflowTemplate(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        connectedUserProjectFacade.publishProjectWorkflow(
            connectedUser.getExternalId(), copyWorkflowUuid, "first", null);

        ConnectedUserProject connectedUserProject = connectedUserProjectService
            .fetchConnectUserProject(connectedUser.getExternalId(), Environment.PRODUCTION)
            .orElseThrow();

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), Environment.PRODUCTION);

        String firstWorkflowId = projectWorkflowService
            .fetchProjectWorkflowWorkflowId(projectDeploymentId, copyWorkflowUuid)
            .orElseThrow();

        connectedUserProjectFacade.publishProjectWorkflow(
            connectedUser.getExternalId(), copyWorkflowUuid, "second", null);

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(
            mockDeployedRun(projectDeploymentId, firstWorkflowId));

        assertThat(connectedUserRun).contains(
            new ConnectedUserRun(
                Objects.requireNonNull(connectedUser.getId()), connectedUser.getExternalId(), Environment.PRODUCTION,
                copyWorkflowUuid));
    }

    @Test
    void testResolvesProvisionedReferenceRun() {
        long automationProjectId = createAutomationProject("Reference Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        givenOwnedConnection(connectedUser);

        ConnectedUserProjectWorkflow reference = connectedUserWorkflowReferenceFacade.getOrCreateReference(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        long projectDeploymentId = Objects.requireNonNull(reference.getProjectDeploymentId());

        String workflowId = projectWorkflowService
            .fetchProjectWorkflowWorkflowId(projectDeploymentId, templateWorkflowUuid)
            .orElseThrow();

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(
            mockDeployedRun(projectDeploymentId, workflowId));

        assertThat(connectedUserRun).contains(
            new ConnectedUserRun(
                Objects.requireNonNull(connectedUser.getId()), connectedUser.getExternalId(), Environment.PRODUCTION,
                templateWorkflowUuid));
    }

    @Test
    void testResolvesUserCopyEditorRun() {
        long automationProjectId = createAutomationProject("Copy Editor Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        String copyWorkflowUuid = connectedUserProjectFacade.copyWorkflowTemplate(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        String workflowId = projectWorkflowService.getLastWorkflowId(copyWorkflowUuid);

        Optional<ConnectedUserRun> connectedUserRun = connectedUserRunResolver.resolve(mockEditorRun(workflowId));

        assertThat(connectedUserRun).contains(
            new ConnectedUserRun(
                Objects.requireNonNull(connectedUser.getId()), connectedUser.getExternalId(), Environment.PRODUCTION,
                copyWorkflowUuid));
    }

    @Test
    void testAgentWorkflowThatLetsTheModelChooseTheTargetIsRefused() {
        long automationProjectId = createAutomationProject("Unfixed Target");

        String templateWorkflowUuid = automationProjectFacade.createProjectWorkflow(
            automationProjectId, UNFIXED_TOOL_WORKFLOW_DEFINITION, null);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        String copyWorkflowUuid = connectedUserProjectFacade.copyWorkflowTemplate(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        String workflowId = projectWorkflowService.getLastWorkflowId(copyWorkflowUuid);

        assertThatThrownBy(() -> connectedUserRunResolver.resolve(mockEditorRun(workflowId)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set finalStepType of createWorkflow1 in the agent workflow. The model must not choose it.");
    }

    @Test
    void testAdminProjectRunResolvesEmpty() {
        long automationProjectId = createAutomationProject("Admin Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setName("admin");
        projectDeployment.setProjectId(automationProjectId);
        projectDeployment.setProjectVersion(1);

        projectDeployment = projectDeploymentService.create(projectDeployment);

        long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId());

        String workflowId = projectWorkflowService
            .fetchProjectWorkflow(automationProjectId, 1, templateWorkflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .orElseThrow();

        String lastWorkflowId = projectWorkflowService.getLastWorkflowId(templateWorkflowUuid);

        assertThat(connectedUserRunResolver.resolve(mockDeployedRun(projectDeploymentId, workflowId))).isEmpty();
        assertThat(connectedUserRunResolver.resolve(mockEditorRun(lastWorkflowId))).isEmpty();
    }

    @Test
    void testEmbeddedApiKeyAuthenticationWithoutWorkflowResolvesTheConnectedUser() {
        ConnectedUser connectedUser = connectedUserService.createConnectedUser(
            "user-" + UUID.randomUUID(), Environment.PRODUCTION);

        long connectedUserId = Objects.requireNonNull(connectedUser.getId());

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new EmbeddedApiKeyAuthenticationToken(
                Environment.PRODUCTION.ordinal(), connectedUserId,
                new User(connectedUser.getExternalId(), "", List.of()), true));

        try {
            Optional<ConnectedUserRun> connectedUserRunOptional = connectedUserRunResolver.resolve(
                mock(ActionContextAware.class));

            assertThat(connectedUserRunOptional).hasValueSatisfying(connectedUserRun -> {
                assertThat(connectedUserRun.connectedUserId()).isEqualTo(connectedUserId);
                assertThat(connectedUserRun.externalUserId()).isEqualTo(connectedUser.getExternalId());
                assertThat(connectedUserRun.environment()).isEqualTo(Environment.PRODUCTION);
                assertThat(connectedUserRun.agentWorkflowUuid()).isNull();
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void testOtherPlatformTypeResolvesEmpty() {
        long automationProjectId = createAutomationProject("Embedded Run");

        String templateWorkflowUuid = addAutomation(automationProjectId);

        publishAndPinProject(automationProjectId);

        ConnectedUser connectedUser = createConnectedUser();

        givenOwnedConnection(connectedUser);

        ConnectedUserProjectWorkflow reference = connectedUserWorkflowReferenceFacade.getOrCreateReference(
            connectedUser.getExternalId(), templateWorkflowUuid, Environment.PRODUCTION);

        long projectDeploymentId = Objects.requireNonNull(reference.getProjectDeploymentId());

        String workflowId = projectWorkflowService
            .fetchProjectWorkflowWorkflowId(projectDeploymentId, templateWorkflowUuid)
            .orElseThrow();

        ActionContextAware actionContext = mockDeployedRun(projectDeploymentId, workflowId);

        when(actionContext.getPlatformType()).thenReturn(PlatformType.EMBEDDED);

        assertThat(connectedUserRunResolver.resolve(actionContext)).isEmpty();
    }

    private String addAutomation(long automationProjectId) {
        return automationProjectFacade.createProjectWorkflow(automationProjectId, SLACK_WORKFLOW_DEFINITION, null);
    }

    private long createAutomationProject(String name) {
        return automationProjectFacade.createProject(name + " " + UUID.randomUUID(), "", null, List.of(), null);
    }

    private ConnectedUser createConnectedUser() {
        return connectedUserService.createConnectedUser(
            "run-resolver-user-" + UUID.randomUUID(), Environment.PRODUCTION);
    }

    private void givenOwnedConnection(ConnectedUser connectedUser) {
        long connectionId = NEXT_CONNECTION_ID.getAndIncrement();

        Environment environment = connectedUser.getEnvironment();
        Connection connection = new Connection();

        connection.setEnvironmentId(environment.ordinal());
        connection.setId(connectionId);
        connection.setType(PlatformType.EMBEDDED);

        embeddedConnections.put(connectionId, connection);

        connectedUserConnectionService.create(Objects.requireNonNull(connectedUser.getId()), connectionId);
    }

    private static ActionContextAware mockDeployedRun(long projectDeploymentId, String workflowId) {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getJobPrincipalId()).thenReturn(projectDeploymentId);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getWorkflowId()).thenReturn(workflowId);

        return actionContext;
    }

    private static ActionContextAware mockEditorRun(String workflowId) {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getWorkflowId()).thenReturn(workflowId);
        when(actionContext.isEditorEnvironment()).thenReturn(true);

        return actionContext;
    }

    private void publishAndPinProject(long projectId) {
        AutomationProjectConfigurationTestSupport.publishAndPinProject(
            automationProjectFacade, automationProjectConfigurationService, projectId);
    }

    @Configuration
    @ComponentScan("com.bytechef.ee.embedded.connected.user.service")
    static class ConnectedUserServiceConfiguration {
    }
}
