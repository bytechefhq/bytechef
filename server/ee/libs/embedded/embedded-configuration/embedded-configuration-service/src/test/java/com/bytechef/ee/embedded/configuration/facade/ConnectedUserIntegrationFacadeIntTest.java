/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityExpressionHandler;
import com.bytechef.automation.configuration.security.AutomationPermissionEvaluator;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.dto.ConfigurationMoveResultDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserIntegrationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionIntegrationInstanceWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionableIntegrationDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionableIntegrationDTO.ProvisionableIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.exception.EmbeddedIntegrationNotVisibleException;
import com.bytechef.ee.embedded.configuration.exception.IntegrationInstanceConfigurationErrorType;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.OAuth2AuthorizationParameters;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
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
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorageScopeDeleter.ScopeData;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.expression.MethodSecurityExpressionContributor;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class,
        ConnectedUserIntegrationFacadeIntTest.ConnectedUserServiceConfiguration.class,
        ConnectedUserIntegrationFacadeIntTest.RecordingDataStorageConfiguration.class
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
    ClusterElementDefinitionService.class, ComponentConnectionFacade.class, ComponentDefinitionFacade.class,
    ComponentDefinitionService.class, ConnectionDefinitionService.class, ConnectionFacade.class,
    ConnectionLifecycleFacade.class, ConnectionService.class, EnvironmentService.class, GitHubProxyClient.class,
    JobFacade.class, JobService.class, McpComponentService.class, McpIntegrationComponentService.class,
    McpIntegrationInstanceConfigurationService.class,
    McpIntegrationInstanceConfigurationWorkflowService.class, McpIntegrationInstanceToolService.class,
    McpIntegrationInstanceWorkflowService.class, McpAutomationRowFacade.class, McpIntegrationInstanceRowFacade.class,
    McpServerService.class, McpToolService.class, OAuth2ParametersFacade.class, OAuth2Service.class,
    PrincipalJobFacade.class, PrincipalJobService.class, ProjectFacade.class,
    TaskDispatcherDefinitionService.class, TaskExecutionService.class,
    TriggerDefinitionFacade.class, TriggerDefinitionService.class, TriggerExecutionService.class,
    TriggerLifecycleFacade.class, UserService.class, WorkflowCacheManager.class, WorkflowNodeParameterFacade.class,
    WorkflowNodeTestOutputService.class, WorkflowTestConfigurationFacade.class, WorkflowTestConfigurationService.class,
    WorkspaceConnectionFacade.class, WorkspaceFacade.class
})
class ConnectedUserIntegrationFacadeIntTest {

    private static final long CONNECTION_ID = 42L;
    private static final long MCP_INTEGRATION_INSTANCE_CONFIGURATION_ID = 501L;
    private static final long MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID = 701L;
    private static final long MCP_SERVER_ID = 601L;

    private static final String MULTI_TRIGGER_WORKFLOW_DEFINITION = """
        {"label":"%s","triggers":[{"name":"trigger_1","type":"workflow/v1/newWorkflowCall","parameters":{}},\
        {"name":"trigger_2","type":"slack/v1/newMessage","parameters":{}}],"tasks":[]}""";

    private static final String TOOL_ONLY_WORKFLOW_DEFINITION = """
        {"label":"%s","triggers":[{"name":"trigger_1","type":"workflow/v1/newWorkflowCall","parameters":{}}],\
        "tasks":[]}""";

    private static final String TRIGGER_WORKFLOW_DEFINITION = """
        {"label":"%s","triggers":[{"name":"trigger_1","type":"slack/v1/newMessage","parameters":{}}],\
        "tasks":[]}""";

    @Autowired
    private ConnectedUserConnectionService connectedUserConnectionService;

    @Autowired
    private ConnectedUserIntegrationFacade connectedUserIntegrationFacade;

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private ConnectionFacade connectionFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Autowired
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    @Autowired
    private McpIntegrationInstanceConfigurationService mcpIntegrationInstanceConfigurationService;

    @Autowired
    private McpIntegrationInstanceConfigurationWorkflowService mcpIntegrationInstanceConfigurationWorkflowService;

    @Autowired
    private McpIntegrationInstanceRowFacade mcpIntegrationInstanceRowFacade;

    @Autowired
    private McpIntegrationInstanceWorkflowService mcpIntegrationInstanceWorkflowService;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private RecordingDataStorage recordingDataStorage;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @MockitoBean
    private TriggerSubscriptionManager triggerSubscriptionManager;

    @Autowired
    private WorkflowService workflowService;

    private String disabledWorkflowId;
    private String enabledWorkflowId;
    private String enabledWorkflowUuid;
    private long integrationId;
    private long instanceConnectionId;
    private long integrationInstanceId;
    private String otherExternalUserId;
    private long ownerConnectedUserId;
    private String ownerExternalUserId;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @BeforeEach
    void beforeEach() {
        recordingDataStorage.reset();

        when(connectionService.fetchConnection(anyLong())).thenReturn(Optional.of(new Connection()));
        when(principalJobService.getJobIds(
            any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyInt()))
                .thenReturn(Page.empty());

        instanceConnectionId = UUID.randomUUID()
            .getMostSignificantBits() & Long.MAX_VALUE;

        ownerExternalUserId = "owner-" + UUID.randomUUID();
        otherExternalUserId = "other-" + UUID.randomUUID();

        ConnectedUser ownerConnectedUser = connectedUserService.createConnectedUser(
            ownerExternalUserId, Environment.PRODUCTION);

        ownerConnectedUserId = ownerConnectedUser.getId();

        connectedUserService.createConnectedUser(otherExternalUserId, Environment.PRODUCTION);

        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setName("Slack " + UUID.randomUUID());

        integration = integrationService.create(integration);

        integrationId = integration.getId();

        IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

        integrationInstanceConfiguration.setConnectionParameters(Map.of());
        integrationInstanceConfiguration.setEnvironment(Environment.PRODUCTION);
        integrationInstanceConfiguration.setIntegrationId(integration.getId());
        integrationInstanceConfiguration.setIntegrationVersion(1);
        integrationInstanceConfiguration.setName("Slack");

        integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
            integrationInstanceConfiguration);

        integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfiguration.getId(), true);

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            ownerConnectedUser.getId(), instanceConnectionId, integrationInstanceConfiguration.getId());

        integrationInstanceId = integrationInstance.getId();

        IntegrationWorkflow enabledIntegrationWorkflow = addWorkflow(integration.getId(), "workflow-enabled");

        enabledWorkflowId = enabledIntegrationWorkflow.getWorkflowId();
        enabledWorkflowUuid = enabledIntegrationWorkflow.getUuidAsString();

        IntegrationWorkflow disabledIntegrationWorkflow = addWorkflow(integration.getId(), "workflow-disabled");

        disabledWorkflowId = disabledIntegrationWorkflow.getWorkflowId();

        createIntegrationInstanceWorkflow(integrationInstanceConfiguration.getId(), enabledWorkflowId, true);
        createIntegrationInstanceWorkflow(integrationInstanceConfiguration.getId(), disabledWorkflowId, false);
    }

    @Test
    void testDeleteAllowedForOwner() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        assertThat(integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstanceId))
            .isEmpty();
        assertThat(integrationInstanceService.getIntegrationInstances(List.of(integrationInstanceId))).isEmpty();
    }

    @AfterEach
    void afterEach() {
        connectedUserConnectionService.deleteByConnectionId(instanceConnectionId);
    }

    @Test
    void testDeleteIntegrationInstanceDeletesItsRuns() {
        when(principalJobService.getJobIds(integrationInstanceId, PlatformType.EMBEDDED))
            .thenReturn(List.of(101L, 103L, 102L));

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        for (long jobId : List.of(101L, 102L, 103L)) {
            verify(principalJobService).deletePrincipalJobs(jobId, PlatformType.EMBEDDED);
            verify(triggerExecutionService).deleteJobTriggerExecution(jobId);
        }

        InOrder inOrder = inOrder(jobFacade);

        inOrder.verify(jobFacade)
            .deleteJob(103L);
        inOrder.verify(jobFacade)
            .deleteJob(102L);
        inOrder.verify(jobFacade)
            .deleteJob(101L);

        verifyNoMoreInteractions(jobFacade);
    }

    @Test
    void testDeleteAlsoDeletesTheUnusedConnectionOfTheInstance() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        verify(connectionService).delete(instanceConnectionId);

        assertThat(connectedUserConnectionService.getConnectionIds(ownerConnectedUserId)).isEmpty();
    }

    @Test
    void testDeleteHandsTheConnectionInUseToTheConnectedUser() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        when(connectionFacade.isConnectionUsed(instanceConnectionId)).thenReturn(true);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        verify(connectionService, never()).delete(anyLong());

        assertThat(connectedUserConnectionService.getConnectionIds(ownerConnectedUserId))
            .containsExactly(instanceConnectionId);
    }

    @Test
    void testDeleteHandsTheConnectionUsedByAProjectDeploymentToTheConnectedUser() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        createProjectDeploymentWorkflowUsingConnection(instanceConnectionId);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        verify(connectionService, never()).delete(anyLong());

        assertThat(connectedUserConnectionService.getConnectionIds(ownerConnectedUserId))
            .containsExactly(instanceConnectionId);
    }

    @Test
    void testDeleteDisablesTheTriggerSubscriptionsOfTheInstance() {
        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        verify(triggerSubscriptionManager).disableByIntegrationInstanceId(
            integrationInstanceId, TriggerSubscriptionDisableReason.INTEGRATION_INSTANCE_DELETED);
    }

    @Test
    void testDeleteDisablesTheEnabledWorkflowsOfAnEnabledInstanceBeforeDeletingThem() {
        List<Integer> integrationInstanceWorkflowCountsAtTriggerDisable = new ArrayList<>();

        doAnswer(invocation -> {
            integrationInstanceWorkflowCountsAtTriggerDisable.add(
                integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstanceId)
                    .size());

            return null;
        }).when(triggerLifecycleFacade)
            .executeTriggerDisable(any(), any(), any(), any(), any());

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdArgumentCaptor =
            ArgumentCaptor.forClass(WorkflowExecutionId.class);

        verify(triggerLifecycleFacade).executeTriggerDisable(
            eq(enabledWorkflowId), workflowExecutionIdArgumentCaptor.capture(), any(), any(), eq(instanceConnectionId));
        verifyNoMoreInteractions(triggerLifecycleFacade);

        WorkflowExecutionId workflowExecutionId = workflowExecutionIdArgumentCaptor.getValue();

        assertThat(workflowExecutionId.getJobPrincipalId()).isEqualTo(integrationInstanceId);
        assertThat(workflowExecutionId.getWorkflowUuid()).isEqualTo(enabledWorkflowUuid);

        assertThat(integrationInstanceWorkflowCountsAtTriggerDisable).containsExactly(2);

        assertThat(integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstanceId))
            .isEmpty();
        assertThat(integrationInstanceService.getIntegrationInstances(List.of(integrationInstanceId))).isEmpty();
    }

    @Test
    void testDeleteOfADisabledInstanceLeavesItsTriggersAlone() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        verifyNoInteractions(triggerLifecycleFacade);

        assertThat(integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstanceId))
            .isEmpty();
        assertThat(integrationInstanceService.getIntegrationInstances(List.of(integrationInstanceId))).isEmpty();
    }

    @Test
    void testDeleteIntegrationInstanceDeletesItsDataStorageAfterCommit() {
        integrationInstanceService.updateEnabled(integrationInstanceId, false);

        List<ScopeData> expectedScopeDataList = new ArrayList<>();

        expectedScopeDataList.add(
            new ScopeData(DataStorageScope.PRINCIPAL, String.valueOf(integrationInstanceId), PlatformType.EMBEDDED));

        for (IntegrationInstanceWorkflow integrationInstanceWorkflow : integrationInstanceWorkflowService
            .getIntegrationInstanceWorkflows(integrationInstanceId)) {

            expectedScopeDataList.add(
                new ScopeData(
                    DataStorageScope.WORKFLOW, String.valueOf(integrationInstanceWorkflow.getId()),
                    PlatformType.EMBEDDED));
        }

        assertThat(expectedScopeDataList).hasSize(3);

        connectedUserIntegrationFacade.deleteIntegrationInstance(ownerExternalUserId, integrationInstanceId);

        assertThat(recordingDataStorage.getDeletedScopeDataList()).containsExactlyInAnyOrderElementsOf(
            expectedScopeDataList);
    }

    @Test
    void testDeleteDeniedForNonOwner() {
        assertThatThrownBy(
            () -> connectedUserIntegrationFacade.deleteIntegrationInstance(otherExternalUserId, integrationInstanceId))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(triggerLifecycleFacade, triggerSubscriptionManager);

        assertThat(integrationInstanceWorkflowService.getIntegrationInstanceWorkflows(integrationInstanceId))
            .extracting(IntegrationInstanceWorkflow::isEnabled)
            .containsExactlyInAnyOrder(true, false);
        assertThat(integrationInstanceService.getIntegrationInstances(List.of(integrationInstanceId)))
            .extracting(IntegrationInstance::getId)
            .containsExactly(integrationInstanceId);
    }

    private IntegrationWorkflow addWorkflow(long integrationId, String label) {
        Workflow workflow = workflowService.create(
            TRIGGER_WORKFLOW_DEFINITION.formatted(label), Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return integrationWorkflowService.addWorkflow(integrationId, 1, workflow.getId());
    }

    private void createProjectDeploymentWorkflowUsingConnection(long connectionId) {
        Project project = projectService.create(
            Project.builder()
                .name("Deployment " + UUID.randomUUID())
                .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
                .build());

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setName("deployment-" + UUID.randomUUID());
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(1);

        projectDeployment = projectDeploymentService.create(projectDeployment);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(
            List.of(new ProjectDeploymentWorkflowConnection(connectionId, "slack", "postMessage1")));
        projectDeploymentWorkflow.setProjectDeploymentId(projectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(enabledWorkflowId);

        projectDeploymentWorkflowService.create(projectDeploymentWorkflow);
    }

    private void createIntegrationInstanceWorkflow(
        long integrationInstanceConfigurationId, String workflowId, boolean enabled) {

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflow = integrationInstanceConfigurationWorkflowService.create(
            integrationInstanceConfigurationWorkflow);

        IntegrationInstanceWorkflow integrationInstanceWorkflow =
            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstanceId, integrationInstanceConfigurationWorkflow.getId());

        integrationInstanceWorkflowService.updateEnabled(integrationInstanceWorkflow.getId(), enabled);
    }

    @Configuration
    @ComponentScan("com.bytechef.ee.embedded.connected.user.service")
    static class ConnectedUserServiceConfiguration {
    }

    @Configuration
    static class RecordingDataStorageConfiguration {

        @Bean
        RecordingDataStorage recordingDataStorage() {
            return new RecordingDataStorage();
        }
    }

    private void exposeAsMcpWorkflow(
        long integrationId, long integrationInstanceConfigurationId, IntegrationWorkflow mcpIntegrationWorkflow) {

        exposeAsMcpWorkflows(integrationId, integrationInstanceConfigurationId, List.of(mcpIntegrationWorkflow));
    }

    private void exposeAsMcpWorkflows(
        long integrationId, long integrationInstanceConfigurationId,
        List<IntegrationWorkflow> mcpIntegrationWorkflows) {

        when(mcpIntegrationInstanceConfigurationService.getMcpIntegrationInstanceConfigurationsByIntegrationId(
            integrationId))
                .thenReturn(List.of(
                    new McpIntegrationInstanceConfiguration(
                        MCP_INTEGRATION_INSTANCE_CONFIGURATION_ID, integrationInstanceConfigurationId,
                        MCP_SERVER_ID)));
        when(mcpIntegrationInstanceConfigurationService
            .getMcpIntegrationInstanceConfigurationsByIntegrationInstanceConfigurationId(
                integrationInstanceConfigurationId))
                    .thenReturn(List.of(
                        new McpIntegrationInstanceConfiguration(
                            MCP_INTEGRATION_INSTANCE_CONFIGURATION_ID, integrationInstanceConfigurationId,
                            MCP_SERVER_ID)));

        McpServer mcpServer = new McpServer("embedded-server", PlatformType.EMBEDDED, Environment.PRODUCTION, true);

        mcpServer.setId(MCP_SERVER_ID);

        when(mcpServerService.getEnabledMcpServers(PlatformType.EMBEDDED)).thenReturn(List.of(mcpServer));

        List<McpIntegrationInstanceConfigurationWorkflow> links = new ArrayList<>();

        for (IntegrationWorkflow mcpIntegrationWorkflow : mcpIntegrationWorkflows) {
            IntegrationInstanceConfigurationWorkflow mcpIntegrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    integrationInstanceConfigurationId, mcpIntegrationWorkflow.getWorkflowId());

            McpIntegrationInstanceConfigurationWorkflow link = new McpIntegrationInstanceConfigurationWorkflow(
                MCP_INTEGRATION_INSTANCE_CONFIGURATION_ID, mcpIntegrationInstanceConfigurationWorkflow.getId());

            link.setId(MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID + links.size());

            links.add(link);
        }

        when(mcpIntegrationInstanceConfigurationWorkflowService
            .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                MCP_INTEGRATION_INSTANCE_CONFIGURATION_ID))
                    .thenReturn(links);
    }

    @Nested
    class PermissionFilter {

        private static final String BETA_PERMISSION_EXPRESSION = "metadata['beta'] == 'true'";

        private static final String PRO_PLAN_PERMISSION_EXPRESSION = "metadata['plan'] == 'pro'";

        private static final String WORKFLOW_DEFINITION = """
            {"label":"%s","triggers":[],"tasks":[]}""";

        @Autowired
        private ComponentDefinitionService componentDefinitionService;

        @Autowired
        private ConnectionDefinitionService connectionDefinitionService;

        @Autowired
        private IntegrationFacade integrationFacade;

        @Autowired
        private IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;

        @Autowired
        private IntegrationWorkflowRepository integrationWorkflowRepository;

        @Autowired
        private OAuth2ParametersFacade oAuth2ParametersFacade;

        @BeforeEach
        void beforeEach() {
            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(new ComponentDefinition("slack"));
            when(connectionDefinitionService.getConnectionDefinition(anyString(), any()))
                .thenReturn(mock(ConnectionDefinition.class));
        }

        @Test
        void testNullExpressionIsVisible() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegration(null);

            assertThat(getVisibleIntegrationIds(externalUserId)).contains(newIntegrationId);
        }

        @Test
        void testMetadataMatchIsVisible() {
            String externalUserId = createConnectedUser(Map.of("plan", "pro"));

            long newIntegrationId = createIntegration(PRO_PLAN_PERMISSION_EXPRESSION);

            assertThat(getVisibleIntegrationIds(externalUserId)).contains(newIntegrationId);
        }

        @Test
        void testIntegrationVisibleWhenNoExpression() {
            String externalUserId = createConnectedUser(Map.of("plan", "free"));

            long newIntegrationId = createIntegration(null);

            assertThat(getVisibleIntegrationIds(externalUserId)).contains(newIntegrationId);
        }

        @Test
        void testIntegrationHiddenWhenExpressionMismatches() {
            String externalUserId = createConnectedUser(Map.of("plan", "free"));

            long hiddenIntegrationId = createIntegration(PRO_PLAN_PERMISSION_EXPRESSION);
            long visibleIntegrationId = createIntegration(null);

            assertThat(getVisibleIntegrationIds(externalUserId))
                .contains(visibleIntegrationId)
                .doesNotContain(hiddenIntegrationId);
        }

        @Test
        void testSelfServeSkipsConfigurationWhoseExpressionFails() {
            String externalUserId = createConnectedUser(Map.of("beta", "false"));
            String betaExternalUserId = createConnectedUser(Map.of("beta", "true"));

            long newIntegrationId = createIntegrationRow(null);
            long openConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);
            long betaConfigurationId =
                createConfigurationWithExpression(newIntegrationId, 2, BETA_PERMISSION_EXPRESSION);

            assertThat(getConnectedUserIntegration(externalUserId, newIntegrationId).integrationInstanceConfiguration()
                .id()).isEqualTo(openConfigurationId);
            assertThat(getConnectedUserIntegration(betaExternalUserId, newIntegrationId)
                .integrationInstanceConfiguration()
                .id()).isEqualTo(betaConfigurationId);

            stubConnectionCreation();

            assertThat(
                connectedUserIntegrationFacade.createIntegrationInstance(
                    externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION)
                    .getIntegrationInstanceConfigurationId()).isEqualTo(openConfigurationId);
            assertThat(
                connectedUserIntegrationFacade.createIntegrationInstance(
                    betaExternalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION)
                    .getIntegrationInstanceConfigurationId()).isEqualTo(betaConfigurationId);
        }

        @Test
        void testIntegrationStaysListedForUserPlacedOnConfigurationWhoseExpressionFails() {
            String externalUserId = createConnectedUser(Map.of("beta", "false"));

            stubSlackConnectionDefinition();
            stubConnection();

            long newIntegrationId = createIntegrationRow(null);
            long betaConfigurationId =
                createConfigurationWithExpression(newIntegrationId, 1, BETA_PERMISSION_EXPRESSION);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            integrationInstanceService.create(connectedUser.getId(), CONNECTION_ID, betaConfigurationId);

            assertThat(getVisibleIntegrationIds(externalUserId)).contains(newIntegrationId);

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, newIntegrationId, true, Environment.PRODUCTION);

            assertThat(connectedUserIntegrationDTO.integrationInstanceConfiguration()
                .id()).isEqualTo(betaConfigurationId);
            assertThat(connectedUserIntegrationDTO.integrationInstances()).hasSize(1);
        }

        @Test
        void testSelfActivatedIntegrationInstanceHasNoProvisionedBy() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
                externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION);

            assertThat(integrationInstanceService.getIntegrationInstance(integrationInstance.getId())
                .getProvisionedBy()).isNull();
        }

        @Test
        void testConnectCallsAddMissingRowsForIntegrationInstance() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
                externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION);

            verify(mcpIntegrationInstanceRowFacade).addMissingRowsForIntegrationInstance(integrationInstance.getId());
        }

        @Test
        void testConnectingFromAnMcpServersLinkSwitchesOnItsTools() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            SecurityContextHolder.getContext()
                .setAuthentication(
                    new EmbeddedApiKeyAuthenticationToken(
                        Environment.PRODUCTION.ordinal(), connectedUser.getId(),
                        new User(externalUserId, "", List.of()), false, null, true, 7L));

            try {
                IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
                    externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION);

                verify(mcpIntegrationInstanceRowFacade).addMissingRowsForIntegrationInstance(
                    integrationInstance.getId(), 7L);
            } finally {
                SecurityContextHolder.clearContext();
            }
        }

        @Test
        void testInstanceMcpWorkflowIsEnabledByItsRowAndKeepsTheInstanceWorkflowInputs() {
            String externalUserId = createConnectedUser(Map.of());

            stubSlackConnectionDefinition();
            stubConnection();

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 1, AuthorizationType.API_KEY);

            IntegrationWorkflow mcpIntegrationWorkflow = addWorkflowWithDefinition(
                TOOL_ONLY_WORKFLOW_DEFINITION.formatted("tool-only"), newIntegrationId,
                integrationInstanceConfigurationId, 1, true, null);

            exposeAsMcpWorkflow(newIntegrationId, integrationInstanceConfigurationId, mcpIntegrationWorkflow);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance integrationInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, integrationInstanceConfigurationId);

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    integrationInstanceConfigurationId, mcpIntegrationWorkflow.getWorkflowId());

            IntegrationInstanceWorkflow integrationInstanceWorkflow =
                integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                    integrationInstance.getId(), integrationInstanceConfigurationWorkflow.getId());

            integrationInstanceWorkflow.setInputs(Map.of("channel", "#ops"));

            integrationInstanceWorkflowService.update(integrationInstanceWorkflow);

            assertThat(getInstanceMcpWorkflows(externalUserId, newIntegrationId))
                .extracting(
                    mcpInstanceWorkflow -> mcpInstanceWorkflow.integrationInstanceWorkflow()
                        .isEnabled())
                .containsExactly(false);

            when(mcpIntegrationInstanceWorkflowService.fetchMcpIntegrationInstanceWorkflow(
                integrationInstance.getId(), MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID))
                    .thenReturn(
                        Optional.of(
                            new McpIntegrationInstanceWorkflow(
                                integrationInstance.getId(), MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID,
                                true)));

            List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow> mcpInstanceWorkflows =
                getInstanceMcpWorkflows(externalUserId, newIntegrationId);

            assertThat(mcpInstanceWorkflows).hasSize(1);

            ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow mcpInstanceWorkflow =
                mcpInstanceWorkflows.getFirst();

            IntegrationInstanceWorkflow listedIntegrationInstanceWorkflow =
                mcpInstanceWorkflow.integrationInstanceWorkflow();

            Map<String, ?> inputs = listedIntegrationInstanceWorkflow.getInputs();

            assertThat(mcpInstanceWorkflow.workflowUuid()).isEqualTo(mcpIntegrationWorkflow.getUuidAsString());
            assertThat(listedIntegrationInstanceWorkflow.isEnabled()).isTrue();
            assertThat(inputs).extractingByKey("channel")
                .isEqualTo("#ops");
            assertThat(
                integrationInstanceWorkflowService.getIntegrationInstanceWorkflow(
                    integrationInstance.getId(), mcpIntegrationWorkflow.getWorkflowId())
                    .isEnabled())
                        .isFalse();
        }

        @Test
        void testSelfServeConnectionCarriesTheConfigurationAuthorizationType() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            connectedUserIntegrationFacade.createIntegrationInstance(
                externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION);

            ArgumentCaptor<ConnectionDTO> connectionDTOCaptor = ArgumentCaptor.forClass(ConnectionDTO.class);

            verify(connectionFacade).create(connectionDTOCaptor.capture(), eq(PlatformType.EMBEDDED));

            assertThat(connectionDTOCaptor.getValue()
                .authorizationType()).isEqualTo(AuthorizationType.API_KEY);
        }

        @Test
        void testCreateIntegrationInstanceNotVisibleWhenIntegrationExpressionFails() {
            String externalUserId = createConnectedUser(Map.of("plan", "free"));

            long newIntegrationId = createIntegrationRow(PRO_PLAN_PERMISSION_EXPRESSION);

            createIntegrationInstanceConfiguration(newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            assertThatThrownBy(
                () -> connectedUserIntegrationFacade.createIntegrationInstance(
                    externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION))
                        .isInstanceOf(EmbeddedIntegrationNotVisibleException.class);

            verify(connectionFacade, never()).create(any(ConnectionDTO.class), any());
        }

        @Test
        void testCreateIntegrationInstanceSucceedsWhenIntegrationExpressionPasses() {
            String externalUserId = createConnectedUser(Map.of("plan", "pro"));

            long newIntegrationId = createIntegrationRow(PRO_PLAN_PERMISSION_EXPRESSION);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 1, AuthorizationType.API_KEY);

            stubConnectionCreation();

            IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
                externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION);

            assertThat(integrationInstance.getIntegrationInstanceConfigurationId())
                .isEqualTo(integrationInstanceConfigurationId);
        }

        @Test
        void testCreateIntegrationInstanceFailsWhenNoConfigurationQualifies() {
            String externalUserId = createConnectedUser(Map.of("beta", "false"));

            long newIntegrationId = createIntegrationRow(null);

            createConfigurationWithExpression(newIntegrationId, 1, BETA_PERMISSION_EXPRESSION);

            stubConnectionCreation();

            assertThatThrownBy(
                () -> connectedUserIntegrationFacade.createIntegrationInstance(
                    externalUserId, newIntegrationId, Map.of(), Environment.PRODUCTION))
                        .isInstanceOf(ConfigurationException.class)
                        .satisfies(
                            throwable -> assertThat(((ConfigurationException) throwable).getErrorKey()).isEqualTo(
                                IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_NOT_FOUND
                                    .getErrorKey()));
        }

        @Test
        void testMovedInstanceFollowsTargetMcpConfiguration() {
            String externalUserId = createConnectedUser(Map.of());

            stubSlackConnectionDefinition();
            stubConnection();

            long newIntegrationId = createIntegrationRow(null);
            long sourceConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 1, AuthorizationType.API_KEY);
            long targetConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 2, AuthorizationType.API_KEY);

            UUID workflowUuid = UUID.randomUUID();

            IntegrationWorkflow sourceIntegrationWorkflow = addWorkflowWithUuid(
                newIntegrationId, sourceConfigurationId, 1, "mcp-source", workflowUuid);
            IntegrationWorkflow targetIntegrationWorkflow = addWorkflowWithUuid(
                newIntegrationId, targetConfigurationId, 2, "mcp-target", workflowUuid);

            exposeAsMcpWorkflow(newIntegrationId, targetConfigurationId, targetIntegrationWorkflow);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance integrationInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, sourceConfigurationId);

            IntegrationInstanceConfigurationWorkflow sourceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    sourceConfigurationId, sourceIntegrationWorkflow.getWorkflowId());

            integrationInstanceWorkflowService.createIntegrationInstanceWorkflow(
                integrationInstance.getId(), sourceConfigurationWorkflow.getId());

            assertThat(getInstanceMcpWorkflowUuids(externalUserId, newIntegrationId)).isEmpty();

            ConfigurationMoveResultDTO configurationMoveResultDTO =
                integrationInstanceConfigurationFacade.moveConnectedUsers(
                    sourceConfigurationId, targetConfigurationId, List.of(connectedUser.getId()));

            assertThat(configurationMoveResultDTO.movedConnectedUserIds()).containsExactly(connectedUser.getId());

            assertThat(getInstanceMcpWorkflowUuids(externalUserId, newIntegrationId))
                .containsExactly(targetIntegrationWorkflow.getUuidAsString());
        }

        @Test
        void testFilterWorkflowsDropsHiddenWorkflowsAndKeepsOthers() {
            String externalUserId = createConnectedUser(Map.of("plan", "free"));

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

            String gatedWorkflowUuid =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "gated", true,
                    PRO_PLAN_PERMISSION_EXPRESSION)
                        .getUuidAsString();
            String openWorkflowUuid =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "open", true, null)
                    .getUuidAsString();

            assertThat(getVisibleWorkflowUuids(externalUserId, newIntegrationId))
                .containsExactly(openWorkflowUuid)
                .doesNotContain(gatedWorkflowUuid);
        }

        @Test
        void testPublishedVersionKeepsTheWorkflowPermissionExpression() {
            String freePlanExternalUserId = createConnectedUser(Map.of("plan", "free"));
            String proPlanExternalUserId = createConnectedUser(Map.of("plan", "pro"));

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

            String gatedWorkflowUuid =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "gated", true,
                    PRO_PLAN_PERMISSION_EXPRESSION)
                        .getUuidAsString();
            String openWorkflowUuid =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "open", true, null)
                    .getUuidAsString();

            assertThat(integrationFacade.publishIntegration(newIntegrationId, "first")).isEqualTo(2);

            assertThat(getVisibleWorkflowUuids(freePlanExternalUserId, newIntegrationId))
                .containsExactly(openWorkflowUuid);
            assertThat(getVisibleWorkflowUuids(proPlanExternalUserId, newIntegrationId))
                .containsExactlyInAnyOrder(gatedWorkflowUuid, openWorkflowUuid);
        }

        @Test
        void testFilterWorkflowsDropsDisabledAndMcpWorkflows() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

            String visibleWorkflowUuid =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "enabled", true, null)
                    .getUuidAsString();

            addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "disabled", false, null);

            IntegrationWorkflow mcpIntegrationWorkflow =
                addWorkflow(newIntegrationId, integrationInstanceConfigurationId, 1, "mcp", true, null);

            exposeAsMcpWorkflow(newIntegrationId, integrationInstanceConfigurationId, mcpIntegrationWorkflow);

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO = getConnectedUserIntegration(
                externalUserId, newIntegrationId);

            assertThat(connectedUserIntegrationDTO.mcpWorkflows())
                .extracting(ConnectedUserIntegrationDTO.McpWorkflowInfo::workflowUuid)
                .containsExactly(mcpIntegrationWorkflow.getUuidAsString());

            assertThat(getVisibleWorkflowUuids(externalUserId, newIntegrationId)).containsExactly(visibleWorkflowUuid);
        }

        @Test
        void testMultiTriggerMcpWorkflowIsListedAndMarked() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

            IntegrationWorkflow multiTriggerIntegrationWorkflow = addWorkflowWithDefinition(
                MULTI_TRIGGER_WORKFLOW_DEFINITION.formatted("multi-trigger"), newIntegrationId,
                integrationInstanceConfigurationId, 1, true, null);
            IntegrationWorkflow toolOnlyIntegrationWorkflow = addWorkflowWithDefinition(
                TOOL_ONLY_WORKFLOW_DEFINITION.formatted("tool-only"), newIntegrationId,
                integrationInstanceConfigurationId, 1, true, null);

            exposeAsMcpWorkflows(
                newIntegrationId, integrationInstanceConfigurationId,
                List.of(multiTriggerIntegrationWorkflow, toolOnlyIntegrationWorkflow));

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO = getConnectedUserIntegration(
                externalUserId, newIntegrationId);

            assertThat(connectedUserIntegrationDTO.mcpWorkflows())
                .extracting(
                    ConnectedUserIntegrationDTO.McpWorkflowInfo::workflowUuid,
                    ConnectedUserIntegrationDTO.McpWorkflowInfo::toolOnly)
                .containsExactlyInAnyOrder(
                    tuple(multiTriggerIntegrationWorkflow.getUuidAsString(), false),
                    tuple(toolOnlyIntegrationWorkflow.getUuidAsString(), true));

            assertThat(getVisibleWorkflowUuids(externalUserId, newIntegrationId))
                .containsExactly(multiTriggerIntegrationWorkflow.getUuidAsString());
        }

        @Test
        void testMcpWorkflowInputsLeaveOutInternalOnlyInputs() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);
            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

            IntegrationWorkflow mcpIntegrationWorkflow = addWorkflowWithDefinition(
                """
                    {"label":"mcp-inputs","inputs":[\
                    {"name":"apiKey","label":"API Key","type":"string","required":true,"internalOnly":true},\
                    {"name":"channel","label":"Channel","type":"string"}],\
                    "triggers":[{"name":"trigger_1","type":"workflow/v1/newWorkflowCall","parameters":{}}],\
                    "tasks":[]}""",
                newIntegrationId, integrationInstanceConfigurationId, 1, true, null);

            exposeAsMcpWorkflow(newIntegrationId, integrationInstanceConfigurationId, mcpIntegrationWorkflow);

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO = getConnectedUserIntegration(
                externalUserId, newIntegrationId);

            assertThat(connectedUserIntegrationDTO.mcpWorkflows())
                .singleElement()
                .extracting(ConnectedUserIntegrationDTO.McpWorkflowInfo::inputs)
                .asInstanceOf(InstanceOfAssertFactories.list(ConnectedUserIntegrationDTO.WorkflowInputInfo.class))
                .extracting(
                    ConnectedUserIntegrationDTO.WorkflowInputInfo::name,
                    ConnectedUserIntegrationDTO.WorkflowInputInfo::required,
                    ConnectedUserIntegrationDTO.WorkflowInputInfo::internalOnly)
                .containsExactly(tuple("channel", false, false));
        }

        @Test
        void testConnectedUserIntegrationOfAComponentWithoutAuthorizationHasNoConnectionConfig() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(newIntegrationId, 1);

            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(new ComponentDefinition(component("email").connection(connection().properties(
                    string("host")))));

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, newIntegrationId, true, Environment.PRODUCTION);

            assertThat(connectedUserIntegrationDTO.connectionConfig()).isNull();
        }

        @Test
        void testDiscoveryAuthorizationWithManualEndpointsCarriesTheOAuth2Parameters() {
            String externalUserId = createConnectedUser(Map.of());

            long integrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(
                integrationId, 1, AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE,
                Map.of(
                    "url", "https://api.elevenlabs.io/mcp", "authorizationUrl",
                    "https://elevenlabs.io/app/oauth/authorize", "tokenUrl",
                    "https://api.us.elevenlabs.io/v1/oauth/token", "clientId", "manual"));

            stubDiscoveryConnectionDefinition();

            OAuth2AuthorizationParameters oAuth2AuthorizationParameters = new OAuth2AuthorizationParameters(
                "https://elevenlabs.io/app/oauth/authorize", "manual", Map.of(), Map.of());

            when(oAuth2ParametersFacade.getOAuth2AuthorizationParameters(anyString(), anyInt(), any(), any()))
                .thenReturn(oAuth2AuthorizationParameters);

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, integrationId, true, Environment.PRODUCTION);

            assertThat(connectedUserIntegrationDTO.oAuth2AuthorizationParameters())
                .isEqualTo(oAuth2AuthorizationParameters);
            assertThat(connectedUserIntegrationDTO.connectionConfig()
                .oauth2()
                .oAuth2AuthorizationParameters()).isEqualTo(oAuth2AuthorizationParameters);
        }

        @Test
        void testManualEndpointsWithoutClientIdStillReadTheIntegrationWithoutOAuth2Parameters() {
            String externalUserId = createConnectedUser(Map.of());

            long integrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(
                integrationId, 1, AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE,
                Map.of(
                    "url", "https://mcp.example.com/mcp", "authorizationUrl", "https://auth.example.com/authorize",
                    "tokenUrl", "https://auth.example.com/token"));

            stubDiscoveryConnectionDefinition();

            when(oAuth2ParametersFacade.getOAuth2AuthorizationParameters(anyString(), anyInt(), any(), any()))
                .thenThrow(new ConfigurationException("Client Id required", OAuth2ErrorType.CLIENT_ID_REQUIRED));

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, integrationId, true, Environment.PRODUCTION);

            ConnectedUserIntegrationDTO.ConnectionConfig connectionConfig =
                connectedUserIntegrationDTO.connectionConfig();

            assertThat(connectedUserIntegrationDTO.oAuth2AuthorizationParameters()).isNull();
            assertThat(connectionConfig).isNotNull();
            assertThat(connectionConfig.oauth2()).isNull();
        }

        @Test
        void testOtherOAuth2ParameterFailuresStillFailTheIntegrationRead() {
            String externalUserId = createConnectedUser(Map.of());

            long integrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(
                integrationId, 1, AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE,
                Map.of(
                    "url", "https://mcp.example.com/mcp", "authorizationUrl", "https://auth.example.com/authorize",
                    "tokenUrl", "https://auth.example.com/token", "clientId", "manual"));

            stubDiscoveryConnectionDefinition();

            when(oAuth2ParametersFacade.getOAuth2AuthorizationParameters(anyString(), anyInt(), any(), any()))
                .thenThrow(new ConfigurationException("Not available", OAuth2ErrorType.DISCOVERY_NOT_AVAILABLE));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.getConnectedUserIntegration(
                externalUserId, integrationId, true, Environment.PRODUCTION))
                    .isInstanceOf(ConfigurationException.class);
        }

        @Test
        void testDiscoveryAuthorizationWithoutManualEndpointsSkipsTheOAuth2Parameters() {
            String externalUserId = createConnectedUser(Map.of());

            long integrationId = createIntegrationRow(null);

            createIntegrationInstanceConfiguration(
                integrationId, 1, AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE,
                Map.of("url", "https://mcp.example.com/mcp", "authorizationUrl", "https://auth.example.com/authorize"));

            stubDiscoveryConnectionDefinition();

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, integrationId, true, Environment.PRODUCTION);

            assertThat(connectedUserIntegrationDTO.oAuth2AuthorizationParameters()).isNull();
            assertThat(connectedUserIntegrationDTO.connectionConfig()
                .oauth2()).isNull();

            verify(oAuth2ParametersFacade, never()).getOAuth2AuthorizationParameters(
                anyString(), anyInt(), any(), any());
        }

        @Test
        void testIntegrationListsOnlyItsOwnInstancesWhenAnotherIntegrationSharesTheComponent() {
            String externalUserId = createConnectedUser(Map.of());

            long connectedIntegrationId = createIntegrationRow(null);
            long connectedIntegrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
                connectedIntegrationId, 1);
            long otherIntegrationId = createIntegration(null);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance integrationInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, connectedIntegrationInstanceConfigurationId);

            Connection connection = mock(Connection.class);

            when(connection.getId()).thenReturn(CONNECTION_ID);
            when(connectionService.getConnections(anyList())).thenReturn(List.of(connection));

            assertThat(getConnectedUserIntegration(externalUserId, connectedIntegrationId).integrationInstances())
                .extracting(ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance::integrationInstance)
                .extracting(IntegrationInstance::getId)
                .containsExactly(integrationInstance.getId());
            assertThat(getConnectedUserIntegration(externalUserId, otherIntegrationId).integrationInstances())
                .isEmpty();
        }

        @Test
        void testPinnedInstanceCarriesItsOwnConfigurationWorkflows() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);
            long version1ConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);
            long version2ConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 2);

            IntegrationWorkflow version1Workflow = addWorkflow(
                newIntegrationId, version1ConfigurationId, 1, "v1-only", true, null);
            IntegrationWorkflow version2Workflow = addWorkflow(
                newIntegrationId, version2ConfigurationId, 2, "v2-only", true, null);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance pinnedInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, version1ConfigurationId);

            stubConnection();

            ConnectedUserIntegrationDTO integration = getConnectedUserIntegration(externalUserId, newIntegrationId);

            assertThat(integration.integrationInstanceConfiguration()
                .integrationVersion()).isEqualTo(2);
            assertThat(integration.integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(version2Workflow.getUuidAsString());

            ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance instance =
                integration.integrationInstances()
                    .getFirst();

            assertThat(instance.integrationInstance()
                .getId()).isEqualTo(pinnedInstance.getId());
            assertThat(instance.integrationInstanceConfiguration()
                .integrationVersion()).isEqualTo(1);
            assertThat(instance.integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(version1Workflow.getUuidAsString());
        }

        @Test
        void testWorkflowToggleOnPinnedInstanceResolvesItsOwnVersion() {
            String externalUserId = createConnectedUser(Map.of());

            long newIntegrationId = createIntegrationRow(null);
            long version1ConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);
            long version2ConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 2);

            IntegrationWorkflow version1Workflow = addWorkflow(
                newIntegrationId, version1ConfigurationId, 1, "v1-only", true, null);

            addWorkflow(newIntegrationId, version2ConfigurationId, 2, "v2-only", true, null);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance pinnedInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, version1ConfigurationId);

            assertThat(integrationWorkflowService.getWorkflowId(
                pinnedInstance.getId(), version1Workflow.getUuidAsString()))
                    .isEqualTo(version1Workflow.getWorkflowId());
        }

        @Test
        void testPinnedInstanceThroughSingleIntegrationReadCarriesItsOwnConfiguration() {
            String externalUserId = createConnectedUser(Map.of());

            stubSlackConnectionDefinition();

            long newIntegrationId = createIntegrationRow(null);
            long version1ConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 1, AuthorizationType.BEARER_TOKEN);
            long version2ConfigurationId = createIntegrationInstanceConfiguration(
                newIntegrationId, 2, AuthorizationType.API_KEY);

            IntegrationWorkflow version1Workflow = addWorkflow(
                newIntegrationId, version1ConfigurationId, 1, "v1-only", true, null);
            IntegrationWorkflow version2Workflow = addWorkflow(
                newIntegrationId, version2ConfigurationId, 2, "v2-only", true, null);

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance pinnedInstance = integrationInstanceService.create(
                connectedUser.getId(), CONNECTION_ID, version1ConfigurationId);

            stubConnection();

            ConnectedUserIntegrationDTO integration = connectedUserIntegrationFacade.getConnectedUserIntegration(
                externalUserId, newIntegrationId, true, Environment.PRODUCTION);

            assertThat(integration.integrationInstanceConfiguration()
                .integrationVersion()).isEqualTo(2);
            assertThat(integration.integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(version2Workflow.getUuidAsString());
            assertThat(integration.connectionConfig()
                .authorizationType()).isEqualTo(AuthorizationType.API_KEY);

            ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance instance =
                integration.integrationInstances()
                    .getFirst();

            assertThat(instance.integrationInstance()
                .getId()).isEqualTo(pinnedInstance.getId());
            assertThat(instance.integrationInstanceConfiguration()
                .integrationVersion()).isEqualTo(1);
            assertThat(instance.integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(version1Workflow.getUuidAsString());
            assertThat(instance.connectionConfig()
                .authorizationType()).isEqualTo(AuthorizationType.BEARER_TOKEN);
            assertThat(instance.connectionConfig()
                .inputs())
                    .extracting(ConnectedUserIntegrationDTO.Input::name)
                    .containsExactly("token");
        }

        private void stubDiscoveryConnectionDefinition() {
            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(
                    new ComponentDefinition(
                        component("slack")
                            .connection(
                                connection()
                                    .authorizations(
                                        authorization(AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE)
                                            .properties(string("authorizationUrl"), string("tokenUrl"))
                                            .protectedResourceUrl(
                                                (connectionParameters, context) -> connectionParameters
                                                    .getRequiredString("url"))))));
        }

        private void stubSlackConnectionDefinition() {
            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(
                    new ComponentDefinition(
                        component("slack")
                            .connection(
                                connection()
                                    .authorizations(
                                        authorization(AuthorizationType.BEARER_TOKEN)
                                            .properties(string("token")),
                                        authorization(AuthorizationType.API_KEY)
                                            .properties(string("key"))))));
        }

        @Nested
        @ContextConfiguration(classes = MethodSecurity.MethodSecurityConfiguration.class)
        @MockitoBean(types = PermissionService.class)
        class MethodSecurity {

            @AfterEach
            void afterEach() {
                SecurityContextHolder.clearContext();
            }

            @Test
            void testConnectedUserReadsPinnedInstanceConfigurationWithoutTenantAdmin() {
                String externalUserId = createConnectedUser(Map.of());

                long newIntegrationId = createIntegrationRow(null);
                long version1ConfigurationId = createIntegrationInstanceConfiguration(newIntegrationId, 1);

                createIntegrationInstanceConfiguration(newIntegrationId, 2);

                ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                    externalUserId, Environment.PRODUCTION);

                integrationInstanceService.create(connectedUser.getId(), CONNECTION_ID, version1ConfigurationId);

                stubConnection();

                SecurityContextHolder.getContext()
                    .setAuthentication(
                        new EmbeddedApiKeyAuthenticationToken(
                            Environment.PRODUCTION.ordinal(), connectedUser.getId(),
                            new User(externalUserId, "", List.of()), false));

                ConnectedUserIntegrationDTO integration = getConnectedUserIntegration(externalUserId, newIntegrationId);

                assertThat(integration.integrationInstances()).hasSize(1);
                assertThat(integration.integrationInstances()
                    .getFirst()
                    .integrationInstanceConfiguration()
                    .integrationVersion()).isEqualTo(1);
            }

            @Configuration
            @EnableMethodSecurity
            static class MethodSecurityConfiguration {

                @Bean
                static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
                    @Lazy PermissionService permissionService,
                    ObjectProvider<MethodSecurityExpressionContributor> methodSecurityExpressionContributorProvider) {

                    return new AutomationMethodSecurityExpressionHandler(
                        permissionService, methodSecurityExpressionContributorProvider);
                }
            }
        }

        private IntegrationWorkflow addWorkflowWithUuid(
            long integrationId, long integrationInstanceConfigurationId, int integrationVersion, String label,
            UUID workflowUuid) {

            Workflow workflow = workflowService.create(
                WORKFLOW_DEFINITION.formatted(label), Workflow.Format.JSON, Workflow.SourceType.JDBC);

            IntegrationWorkflow integrationWorkflow = integrationWorkflowRepository.save(
                new IntegrationWorkflow(integrationId, integrationVersion, workflow.getId(), workflowUuid));

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                new IntegrationInstanceConfigurationWorkflow();

            integrationInstanceConfigurationWorkflow.setEnabled(true);
            integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
                integrationInstanceConfigurationId);
            integrationInstanceConfigurationWorkflow.setWorkflowId(workflow.getId());

            integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

            return integrationWorkflow;
        }

        private long createConfigurationWithExpression(
            long integrationId, int integrationVersion, String permissionExpression) {

            long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
                integrationId, integrationVersion);

            IntegrationInstanceConfiguration integrationInstanceConfiguration =
                integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                    integrationInstanceConfigurationId);

            integrationInstanceConfiguration.setPermissionExpression(permissionExpression);

            integrationInstanceConfigurationService.update(integrationInstanceConfiguration);

            assertThat(
                integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                    integrationInstanceConfigurationId)
                    .getPermissionExpression()).isEqualTo(permissionExpression);

            return integrationInstanceConfigurationId;
        }

        private List<String> getInstanceMcpWorkflowUuids(String externalUserId, long integrationId) {
            return getInstanceMcpWorkflows(externalUserId, integrationId)
                .stream()
                .map(ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow::workflowUuid)
                .toList();
        }

        private List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow> getInstanceMcpWorkflows(
            String externalUserId, long integrationId) {

            ConnectedUserIntegrationDTO connectedUserIntegrationDTO =
                connectedUserIntegrationFacade.getConnectedUserIntegration(
                    externalUserId, integrationId, true, Environment.PRODUCTION);

            return connectedUserIntegrationDTO.integrationInstances()
                .stream()
                .flatMap(connectedUserIntegrationInstance -> connectedUserIntegrationInstance.mcpWorkflows()
                    .stream())
                .toList();
        }

        private void stubConnectionCreation() {
            ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

            when(componentDefinition.getConnection()).thenReturn(mock(ConnectionDefinition.class));
            when(componentDefinitionService.getComponentDefinition(anyString(), any())).thenReturn(componentDefinition);
            when(connectionFacade.create(any(ConnectionDTO.class), eq(PlatformType.EMBEDDED)))
                .thenReturn(CONNECTION_ID);
        }

        private void stubConnection() {
            Connection connection = mock(Connection.class);

            when(connection.getId()).thenReturn(CONNECTION_ID);
            when(connectionService.getConnections(anyList())).thenReturn(List.of(connection));
        }

        private IntegrationWorkflow addWorkflow(
            long integrationId, long integrationInstanceConfigurationId, int integrationVersion, String label,
            boolean enabled, String permissionExpression) {

            return addWorkflowWithDefinition(
                WORKFLOW_DEFINITION.formatted(label), integrationId, integrationInstanceConfigurationId,
                integrationVersion, enabled, permissionExpression);
        }

        private IntegrationWorkflow addWorkflowWithDefinition(
            String workflowDefinition, long integrationId, long integrationInstanceConfigurationId,
            int integrationVersion, boolean enabled, String permissionExpression) {

            Workflow workflow = workflowService.create(
                workflowDefinition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

            IntegrationWorkflow integrationWorkflow = integrationWorkflowService.addWorkflow(
                integrationId, integrationVersion, workflow.getId());

            if (permissionExpression != null) {
                integrationWorkflow = integrationWorkflowService.updatePermissionExpression(
                    integrationWorkflow.getId(), permissionExpression);
            }

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                new IntegrationInstanceConfigurationWorkflow();

            integrationInstanceConfigurationWorkflow.setEnabled(enabled);
            integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
                integrationInstanceConfigurationId);
            integrationInstanceConfigurationWorkflow.setWorkflowId(workflow.getId());

            integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

            return integrationWorkflow;
        }

        private String createConnectedUser(Map<String, Object> metadata) {
            String externalUserId = "filter-user-" + UUID.randomUUID();

            connectedUserService.createConnectedUser(externalUserId, Environment.PRODUCTION);

            if (!metadata.isEmpty()) {
                connectedUserService.updateConnectedUser(externalUserId, Environment.PRODUCTION, metadata);
            }

            return externalUserId;
        }

        private long createIntegration(String permissionExpression) {
            long newIntegrationId = createIntegrationRow(permissionExpression);

            createIntegrationInstanceConfiguration(newIntegrationId, 1);

            return newIntegrationId;
        }

        private long createIntegrationInstanceConfiguration(long integrationId, int integrationVersion) {
            return createIntegrationInstanceConfiguration(integrationId, integrationVersion, null);
        }

        private long createIntegrationInstanceConfiguration(
            long integrationId, int integrationVersion, AuthorizationType authorizationType) {

            return createIntegrationInstanceConfiguration(integrationId, integrationVersion, authorizationType,
                Map.of());
        }

        private long createIntegrationInstanceConfiguration(
            long integrationId, int integrationVersion, AuthorizationType authorizationType,
            Map<String, Object> connectionParameters) {

            IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

            if (authorizationType != null) {
                integrationInstanceConfiguration.setAuthorizationType(authorizationType);
            }

            integrationInstanceConfiguration.setConnectionParameters(connectionParameters);
            integrationInstanceConfiguration.setEnvironment(Environment.PRODUCTION);
            integrationInstanceConfiguration.setIntegrationId(integrationId);
            integrationInstanceConfiguration.setIntegrationVersion(integrationVersion);
            integrationInstanceConfiguration.setName("Slack");

            integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
                integrationInstanceConfiguration);

            integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfiguration.getId(), true);

            return integrationInstanceConfiguration.getId();
        }

        private long createIntegrationRow(String permissionExpression) {
            Integration integration = new Integration();

            integration.setComponentName("slack");
            integration.setName("Slack " + UUID.randomUUID());
            integration.setPermissionExpression(permissionExpression);

            integration = integrationService.create(integration);

            return integration.getId();
        }

        private ConnectedUserIntegrationDTO getConnectedUserIntegration(String externalUserId, long integrationId) {
            return connectedUserIntegrationFacade
                .getConnectedUserIntegrations(externalUserId, true, Environment.PRODUCTION)
                .stream()
                .filter(connectedUserIntegrationDTO -> Objects.equals(getIntegrationId(connectedUserIntegrationDTO),
                    integrationId))
                .findFirst()
                .orElseThrow();
        }

        private static Long getIntegrationId(ConnectedUserIntegrationDTO connectedUserIntegrationDTO) {
            IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO =
                connectedUserIntegrationDTO.integrationInstanceConfiguration();

            return integrationInstanceConfigurationDTO.integrationId();
        }

        private List<Long> getVisibleIntegrationIds(String externalUserId) {
            return connectedUserIntegrationFacade
                .getConnectedUserIntegrations(externalUserId, true, Environment.PRODUCTION)
                .stream()
                .map(PermissionFilter::getIntegrationId)
                .toList();
        }

        private List<String> getVisibleWorkflowUuids(String externalUserId, long integrationId) {
            ConnectedUserIntegrationDTO connectedUserIntegrationDTO = getConnectedUserIntegration(
                externalUserId, integrationId);

            IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO =
                connectedUserIntegrationDTO.integrationInstanceConfiguration();

            return integrationInstanceConfigurationDTO.integrationInstanceConfigurationWorkflows()
                .stream()
                .map(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                .toList();
        }
    }

    @Nested
    class ConnectionName {

        @Autowired
        private ComponentDefinitionService componentDefinitionService;

        private final Map<Long, String> connectionNamesById = new HashMap<>();

        private long nextConnectionId = 1000L;

        @BeforeEach
        void beforeEach() {
            ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

            when(componentDefinition.getConnection()).thenReturn(mock(ConnectionDefinition.class));
            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(componentDefinition);

            when(connectionFacade.create(any(ConnectionDTO.class), eq(PlatformType.EMBEDDED)))
                .thenAnswer(invocation -> {
                    ConnectionDTO connectionDTO = invocation.getArgument(0);

                    long connectionId = nextConnectionId++;

                    connectionNamesById.put(connectionId, connectionDTO.name());

                    return connectionId;
                });

            when(connectionService.getConnections(anyList()))
                .thenAnswer(invocation -> {
                    List<Long> connectionIds = invocation.getArgument(0);

                    return connectionIds.stream()
                        .filter(connectionNamesById::containsKey)
                        .map(connectionId -> createConnection(connectionId, connectionNamesById.get(connectionId)))
                        .toList();
                });
        }

        @Test
        void testFirstConnectionKeepsTheConfigurationName() {
            String externalUserId = createConnectedUser();

            assertThat(connect(externalUserId)).isEqualTo("Slack");
        }

        @Test
        void testSecondConnectionGetsTheNextNumber() {
            String externalUserId = createConnectedUser();

            assertThat(connect(externalUserId)).isEqualTo("Slack");
            assertThat(connect(externalUserId)).isEqualTo("Slack 2");
        }

        @Test
        void testNextConnectionTakesTheLowestFreeNumber() {
            String externalUserId = createConnectedUser();

            assertThat(connect(externalUserId)).isEqualTo("Slack");
            assertThat(connect(externalUserId)).isEqualTo("Slack 2");
            assertThat(connect(externalUserId)).isEqualTo("Slack 3");

            deleteConnection(externalUserId, "Slack 2");

            assertThat(connect(externalUserId)).isEqualTo("Slack 2");
        }

        @Test
        void testAnotherConnectedUsersConnectionsDoNotAffectTheNumbering() {
            String secondExternalUserId = createConnectedUser();

            connect(secondExternalUserId);
            connect(secondExternalUserId);

            String externalUserId = createConnectedUser();

            assertThat(connect(externalUserId)).isEqualTo("Slack");
            assertThat(connect(externalUserId)).isEqualTo("Slack 2");
        }

        @Test
        void testConnectionTakesTheGivenName() {
            String externalUserId = createConnectedUser();

            assertThat(connect(externalUserId, " Work ")).isEqualTo("Work");
            assertThat(connect(externalUserId, "Work")).isEqualTo("Work 2");
            assertThat(connect(externalUserId, " ")).isEqualTo("Slack");
        }

        @Test
        void testConnectionNameIsCutToAReadableLength() {
            assertThat(connect(createConnectedUser(), "a".repeat(300))).hasSize(100);
        }

        private String connect(String externalUserId) {
            return connect(externalUserId, null);
        }

        private String connect(String externalUserId, @Nullable String connectionName) {
            IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
                externalUserId, integrationId, connectionName, Map.of(), Environment.PRODUCTION);

            return connectionNamesById.get(integrationInstance.getConnectionId());
        }

        private Connection createConnection(long connectionId, String name) {
            Connection connection = new Connection();

            connection.setId(connectionId);
            connection.setName(name);

            return connection;
        }

        private String createConnectedUser() {
            String externalUserId = "connection-name-user-" + UUID.randomUUID();

            connectedUserService.createConnectedUser(externalUserId, Environment.PRODUCTION);

            return externalUserId;
        }

        private void deleteConnection(String externalUserId, String name) {
            ConnectedUser connectedUser = connectedUserService.getConnectedUser(
                externalUserId, Environment.PRODUCTION);

            IntegrationInstance integrationInstance = integrationInstanceService
                .getIntegrationInstances(connectedUser.getId(), "slack", Environment.PRODUCTION)
                .stream()
                .filter(curIntegrationInstance -> Objects.equals(
                    connectionNamesById.get(curIntegrationInstance.getConnectionId()), name))
                .findFirst()
                .orElseThrow();

            integrationInstanceService.delete(integrationInstance.getId());

            connectionNamesById.remove(integrationInstance.getConnectionId());
        }
    }

    @Nested
    class ProvisioningTests {

        private static final String PRO_PLAN_PERMISSION_EXPRESSION = "metadata['plan'] == 'pro'";

        @Autowired
        private ComponentDefinitionService componentDefinitionService;

        @Autowired
        private ConnectionDefinitionService connectionDefinitionService;

        @Autowired
        private OAuth2ParametersFacade oAuth2ParametersFacade;

        @Autowired
        private OAuth2Service oAuth2Service;

        private long connectedUserId;
        private long provisioningIntegrationId;
        private long version1ConfigurationId;
        private String workflowIdA;
        private String workflowIdB;
        private String workflowUuidA;
        private String workflowUuidB;

        @BeforeEach
        void beforeEach() {
            when(componentDefinitionService.getComponentDefinition(anyString(), any()))
                .thenReturn(
                    new ComponentDefinition(
                        component("slack")
                            .connection(
                                connection()
                                    .authorizations(
                                        authorization(AuthorizationType.API_KEY)
                                            .properties(string("token"))))));
            when(connectionDefinitionService.getConnectionDefinition(anyString(), any()))
                .thenReturn(mock(ConnectionDefinition.class));
            when(connectionFacade.create(any(ConnectionDTO.class), eq(PlatformType.EMBEDDED)))
                .thenReturn(CONNECTION_ID);

            connectedUserId = createConnectedUser(Map.of());
            provisioningIntegrationId = createIntegrationRow(null);
            version1ConfigurationId = createConfiguration(
                provisioningIntegrationId, 1, Environment.PRODUCTION, true, Map.of("sharedKey", "shared"));

            IntegrationWorkflow integrationWorkflowA = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "workflow-a", null);

            workflowIdA = integrationWorkflowA.getWorkflowId();
            workflowUuidA = integrationWorkflowA.getUuidAsString();

            IntegrationWorkflow integrationWorkflowB = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "workflow-b", null);

            workflowIdB = integrationWorkflowB.getWorkflowId();
            workflowUuidB = integrationWorkflowB.getUuidAsString();
        }

        @Test
        void testProvisioningCreatesConnectionInstanceAndEnabledWorkflowsWithInputs() {
            long instanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of("token", "t"),
                List.of(new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of("channel", "#ops"))),
                "admin");

            IntegrationInstance instance = integrationInstanceService.getIntegrationInstance(instanceId);

            assertThat(instance.getIntegrationInstanceConfigurationId()).isEqualTo(version1ConfigurationId);
            assertThat(instance.getConnectionId()).isEqualTo(CONNECTION_ID);
            assertThat(instance.getConnectedUserId()).isEqualTo(connectedUserId);

            IntegrationInstanceWorkflow workflowA = integrationInstanceWorkflowService
                .fetchIntegrationInstanceWorkflow(instanceId, workflowIdA)
                .orElseThrow();

            Map<String, ?> workflowAInputs = workflowA.getInputs();

            assertThat(workflowA.isEnabled()).isTrue();
            assertThat(workflowAInputs).extractingByKey("channel")
                .isEqualTo("#ops");
            assertThat(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(instanceId, workflowIdB))
                .isEmpty();

            ArgumentCaptor<ConnectionDTO> connectionCaptor = ArgumentCaptor.forClass(ConnectionDTO.class);

            verify(connectionFacade).create(connectionCaptor.capture(), eq(PlatformType.EMBEDDED));

            ConnectionDTO connectionDTO = connectionCaptor.getValue();

            Map<String, ?> connectionParameters = connectionDTO.parameters();

            assertThat(connectionParameters).extractingByKey("token")
                .isEqualTo("t");
            assertThat(connectionParameters).extractingByKey("sharedKey")
                .isEqualTo("shared");
            assertThat(connectionDTO.authorizationType()).isEqualTo(AuthorizationType.API_KEY);

            verify(triggerLifecycleFacade).executeTriggerEnable(
                eq(workflowIdA), any(), any(), any(), eq(CONNECTION_ID), any(), anyLong());
            verify(triggerLifecycleFacade, never()).executeTriggerEnable(
                eq(workflowIdB), any(), any(), any(), any(), any(), anyLong());
        }

        @Test
        void testProvisionIntegrationInstanceRecordsProvisioningAdmin() {
            long instanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of("token", "t"), List.of(), "admin@localhost.com");

            assertThat(integrationInstanceService.getIntegrationInstance(instanceId)
                .getProvisionedBy()).isEqualTo("admin@localhost.com");
        }

        @Test
        void testProvisioningRefusesAConnectedUserWhoseExternalIdIsTooLongToOwnAConnection() {
            String externalUserId = "x".repeat(51);

            ConnectedUser connectedUser = connectedUserService.createConnectedUser(
                externalUserId, Environment.PRODUCTION);

            long longExternalIdConnectedUserId = connectedUser.getId();

            Map<String, Object> provisionConnectionParameters = Map.of("token", "t");
            List<ProvisionIntegrationInstanceWorkflowDTO> provisionWorkflows = List.of();

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                longExternalIdConnectedUserId, version1ConfigurationId, provisionConnectionParameters,
                provisionWorkflows, "admin"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("50");

            verify(connectionFacade, never()).create(any(ConnectionDTO.class), any());
        }

        @Test
        void testProvisionedConnectionIsOwnedByTheConnectedUserLogin() {
            connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of("token", "t"), List.of(), "admin");

            ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

            verify(connectionService).updateCreatedBy(CONNECTION_ID, connectedUser.getExternalId());
        }

        @Test
        void testProvisioningTreatsNullConnectionParametersAndWorkflowsAsEmpty() {
            long instanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, null, null, "admin");

            assertThat(integrationInstanceService.getIntegrationInstance(instanceId)
                .getIntegrationInstanceConfigurationId()).isEqualTo(version1ConfigurationId);

            ArgumentCaptor<ConnectionDTO> connectionCaptor = ArgumentCaptor.forClass(ConnectionDTO.class);

            verify(connectionFacade).create(connectionCaptor.capture(), eq(PlatformType.EMBEDDED));

            ConnectionDTO connectionDTO = connectionCaptor.getValue();

            assertThat(connectionDTO.parameters()).containsOnlyKeys("sharedKey");
        }

        @Test
        void testProvisioningEnablesAWorkflowThatAnMcpServerExposes() {
            IntegrationWorkflow mcpIntegrationWorkflow = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "mcp", null);

            exposeAsMcpWorkflow(provisioningIntegrationId, version1ConfigurationId, mcpIntegrationWorkflow);

            long instanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(),
                List.of(
                    new ProvisionIntegrationInstanceWorkflowDTO(mcpIntegrationWorkflow.getUuidAsString(), Map.of())),
                "admin");

            assertThat(
                integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(
                    instanceId, mcpIntegrationWorkflow.getWorkflowId()))
                        .hasValueSatisfying(
                            integrationInstanceWorkflow -> assertThat(integrationInstanceWorkflow.isEnabled())
                                .isTrue());
        }

        @Test
        void testProvisionableIntegrationsListAndMarkTheWorkflowsAnMcpServerExposes() {
            IntegrationWorkflow mcpIntegrationWorkflow = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "mcp", null);

            exposeAsMcpWorkflow(provisioningIntegrationId, version1ConfigurationId, mcpIntegrationWorkflow);

            ProvisionableIntegrationDTO provisionableIntegration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(connectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    provisioningIntegrationId))
                .findFirst()
                .orElseThrow();

            assertThat(provisionableIntegration.mcpWorkflowUuids())
                .containsExactly(mcpIntegrationWorkflow.getUuidAsString());
            assertThat(provisionableIntegration.toolOnlyMcpWorkflowUuids()).isEmpty();

            ProvisionableIntegrationInstanceConfiguration version1Configuration =
                provisionableIntegration.integrationInstanceConfigurations()
                    .stream()
                    .filter(configuration -> Objects.equals(
                        configuration.integrationInstanceConfiguration()
                            .id(),
                        version1ConfigurationId))
                    .findFirst()
                    .orElseThrow();

            assertThat(
                version1Configuration.integrationInstanceConfiguration()
                    .integrationInstanceConfigurationWorkflows())
                        .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                        .contains(mcpIntegrationWorkflow.getUuidAsString(), workflowUuidA, workflowUuidB);
        }

        @Test
        void testToolOnlyMcpWorkflowIsLeftOutOfTheWorkflowList() {
            IntegrationWorkflow toolOnlyIntegrationWorkflow = addConfigurationWorkflowWithDefinition(
                TOOL_ONLY_WORKFLOW_DEFINITION.formatted("tool-only"), provisioningIntegrationId,
                version1ConfigurationId, 1, null, true);

            exposeAsMcpWorkflow(provisioningIntegrationId, version1ConfigurationId, toolOnlyIntegrationWorkflow);

            ProvisionableIntegrationDTO provisionableIntegration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(connectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    provisioningIntegrationId))
                .findFirst()
                .orElseThrow();

            assertThat(provisionableIntegration.mcpWorkflowUuids()).isEmpty();
            assertThat(provisionableIntegration.toolOnlyMcpWorkflowUuids())
                .containsExactly(toolOnlyIntegrationWorkflow.getUuidAsString());

            ProvisionableIntegrationInstanceConfiguration version1Configuration =
                provisionableIntegration.integrationInstanceConfigurations()
                    .stream()
                    .filter(configuration -> Objects.equals(
                        configuration.integrationInstanceConfiguration()
                            .id(),
                        version1ConfigurationId))
                    .findFirst()
                    .orElseThrow();

            assertThat(
                version1Configuration.integrationInstanceConfiguration()
                    .integrationInstanceConfigurationWorkflows())
                        .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                        .containsExactlyInAnyOrder(workflowUuidA, workflowUuidB);
        }

        @Test
        void testProvisionIntegrationCallsAddMissingRowsOnce() {
            long instanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(),
                List.of(
                    new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of()),
                    new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidB, Map.of())),
                "admin");

            verify(mcpIntegrationInstanceRowFacade, times(1)).addMissingRowsForIntegrationInstance(instanceId);
        }

        @Test
        void testProvisioningRefusesADisabledConfiguration() {
            long disabledConfigurationId = createConfiguration(
                provisioningIntegrationId, 2, Environment.PRODUCTION, false, Map.of());

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, disabledConfigurationId, Map.of(), List.of(), "admin"))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                    .isEqualTo(IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_DISABLED.getErrorKey());

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningRefusesAConfigurationFromAnotherEnvironment() {
            long stagingConfigurationId = createConfiguration(
                provisioningIntegrationId, 1, Environment.STAGING, true, Map.of());

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, stagingConfigurationId, Map.of(), List.of(), "admin"))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                    .isEqualTo(
                        IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_NOT_FOUND.getErrorKey());

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningRefusesAWorkflowNotInTheConfiguration() {
            long version2ConfigurationId = createConfiguration(
                provisioningIntegrationId, 2, Environment.PRODUCTION, true, Map.of());

            IntegrationWorkflow version2OnlyWorkflow = addConfigurationWorkflow(
                provisioningIntegrationId, version2ConfigurationId, 2, "v2-only", null);

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(),
                List.of(
                    new ProvisionIntegrationInstanceWorkflowDTO(version2OnlyWorkflow.getUuidAsString(), Map.of())),
                "admin"))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                    .isEqualTo(
                        IntegrationInstanceConfigurationErrorType.WORKFLOW_NOT_IN_CONFIGURATION.getErrorKey());

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningRefusesADisabledConfigurationWorkflow() {
            IntegrationWorkflow disabledWorkflow = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "disabled", null, false);

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(),
                List.of(new ProvisionIntegrationInstanceWorkflowDTO(disabledWorkflow.getUuidAsString(), Map.of())),
                "admin"))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                    .isEqualTo(IntegrationInstanceConfigurationErrorType.WORKFLOW_NOT_IN_CONFIGURATION.getErrorKey());

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningRefusesAnIntegrationHiddenByThePermissionExpression() {
            long hiddenIntegrationId = createIntegrationRow(PRO_PLAN_PERMISSION_EXPRESSION);
            long hiddenConfigurationId = createConfiguration(
                hiddenIntegrationId, 1, Environment.PRODUCTION, true, Map.of());

            long freeConnectedUserId = createConnectedUser(Map.of("plan", "free"));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                freeConnectedUserId, hiddenConfigurationId, Map.of(), List.of(), "admin"))
                    .isInstanceOf(EmbeddedIntegrationNotVisibleException.class);

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(freeConnectedUserId))
                .isEmpty();

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningRefusesAWorkflowHiddenByThePermissionExpression() {
            IntegrationWorkflow gatedWorkflow = addConfigurationWorkflow(
                provisioningIntegrationId, version1ConfigurationId, 1, "gated", PRO_PLAN_PERMISSION_EXPRESSION);

            long freeConnectedUserId = createConnectedUser(Map.of("plan", "free"));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                freeConnectedUserId, version1ConfigurationId, Map.of(),
                List.of(new ProvisionIntegrationInstanceWorkflowDTO(gatedWorkflow.getUuidAsString(), Map.of())),
                "admin"))
                    .isInstanceOf(EmbeddedIntegrationNotVisibleException.class);

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(freeConnectedUserId))
                .isEmpty();

            verifyNoInteractions(connectionFacade);
        }

        @Test
        void testProvisioningAllowsASecondInstanceOnTheSameConfiguration() {
            long firstInstanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(), List.of(), "admin");
            long secondInstanceId = connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(), List.of(), "admin");

            assertThat(secondInstanceId).isNotEqualTo(firstInstanceId);
            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId))
                .extracting(IntegrationInstance::getId, IntegrationInstance::getIntegrationInstanceConfigurationId)
                .containsExactlyInAnyOrder(
                    tuple(firstInstanceId, version1ConfigurationId), tuple(secondInstanceId, version1ConfigurationId));
        }

        @Test
        void testProvisioningRollsBackInstanceConnectionAndTriggersWhenAWorkflowFailsToEnable() {
            doThrow(new IllegalStateException("trigger registration failed"))
                .when(triggerLifecycleFacade)
                .executeTriggerEnable(eq(workflowIdB), any(), any(), any(), any(), any(), anyLong());

            Map<String, Object> provisionConnectionParameters = Map.of();
            List<ProvisionIntegrationInstanceWorkflowDTO> provisionWorkflows = List.of(
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of()),
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidB, Map.of()));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, provisionConnectionParameters, provisionWorkflows,
                "admin"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("trigger registration failed");

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();

            verify(triggerLifecycleFacade).executeTriggerDisable(
                eq(workflowIdA), any(), any(), any(), eq(CONNECTION_ID));
            verify(connectionFacade).delete(CONNECTION_ID);
        }

        @Test
        void testFailedProvisioningDeletesTheRunsOfTheCreatedInstance() {
            doThrow(new IllegalStateException("trigger registration failed"))
                .when(triggerLifecycleFacade)
                .executeTriggerEnable(eq(workflowIdB), any(), any(), any(), any(), any(), anyLong());

            when(principalJobService.getJobIds(anyLong(), eq(PlatformType.EMBEDDED))).thenReturn(List.of(101L));

            Map<String, Object> provisionConnectionParameters = Map.of();
            List<ProvisionIntegrationInstanceWorkflowDTO> provisionWorkflows = List.of(
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of()),
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidB, Map.of()));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, provisionConnectionParameters, provisionWorkflows,
                "admin"))
                    .isInstanceOf(IllegalStateException.class);

            verify(triggerExecutionService).deleteJobTriggerExecution(101L);
            verify(principalJobService).deletePrincipalJobs(101L, PlatformType.EMBEDDED);
            verify(jobFacade).deleteJob(101L);

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();
        }

        @Test
        void testFailedProvisioningDeletesTheCreatedInstanceDataStorage() {
            doThrow(new IllegalStateException("trigger registration failed"))
                .when(triggerLifecycleFacade)
                .executeTriggerEnable(eq(workflowIdB), any(), any(), any(), any(), any(), anyLong());

            Map<String, Object> provisionConnectionParameters = Map.of();
            List<ProvisionIntegrationInstanceWorkflowDTO> provisionWorkflows = List.of(
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of()),
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidB, Map.of()));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, provisionConnectionParameters, provisionWorkflows,
                "admin"))
                    .isInstanceOf(IllegalStateException.class);

            List<ScopeData> deletedScopeDataList = recordingDataStorage.getDeletedScopeDataList();

            assertThat(deletedScopeDataList)
                .filteredOn(scopeData -> scopeData.scope() == DataStorageScope.PRINCIPAL)
                .singleElement()
                .satisfies(scopeData -> assertThat(scopeData.scopeId()).isNotEqualTo(
                    String.valueOf(integrationInstanceId)));
            assertThat(deletedScopeDataList)
                .filteredOn(scopeData -> scopeData.scope() == DataStorageScope.WORKFLOW)
                .isNotEmpty();
            assertThat(deletedScopeDataList)
                .extracting(ScopeData::type)
                .containsOnly(PlatformType.EMBEDDED);
        }

        @Test
        void testProvisioningDisablesTheWorkflowWhoseEnableFailedAfterItsTriggerWasRegistered() {
            IllegalStateException enableFailure = new IllegalStateException("trigger state save failed");

            doThrow(enableFailure)
                .when(triggerLifecycleFacade)
                .executeTriggerEnable(eq(workflowIdB), any(), any(), any(), any(), any(), anyLong());

            Map<String, Object> provisionConnectionParameters = Map.of();
            List<ProvisionIntegrationInstanceWorkflowDTO> provisionWorkflows = List.of(
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of()),
                new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidB, Map.of()));

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, provisionConnectionParameters, provisionWorkflows,
                "admin"))
                    .isSameAs(enableFailure);

            verify(triggerLifecycleFacade).executeTriggerDisable(
                eq(workflowIdB), any(), any(), any(), eq(CONNECTION_ID));
            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();
            verify(connectionFacade).delete(CONNECTION_ID);
        }

        @Test
        void testProvisioningKeepsTheEnableFailureWhenDisablingTheInFlightWorkflowFails() {
            IllegalStateException enableFailure = new IllegalStateException("trigger state save failed");
            IllegalStateException disableFailure = new IllegalStateException("trigger disable failed");

            doThrow(enableFailure)
                .when(triggerLifecycleFacade)
                .executeTriggerEnable(eq(workflowIdA), any(), any(), any(), any(), any(), anyLong());
            doThrow(disableFailure)
                .when(triggerLifecycleFacade)
                .executeTriggerDisable(eq(workflowIdA), any(), any(), any(), any());

            assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                connectedUserId, version1ConfigurationId, Map.of(),
                List.of(new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of())), "admin"))
                    .isSameAs(enableFailure)
                    .hasSuppressedException(disableFailure);

            assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();
            verify(connectionFacade).delete(CONNECTION_ID);
        }

        @Test
        void testProvisionableIntegrationsListsEnabledVisibleConfigurationsAndMarksTheSelfServeOne() {
            long listedIntegrationId = createIntegrationRow(null, 3);

            long listedVersion1ConfigurationId = createConfiguration(
                listedIntegrationId, 1, Environment.PRODUCTION, true, Map.of("clientId", "x"));
            long listedVersion2ConfigurationId = createConfiguration(
                listedIntegrationId, 2, Environment.PRODUCTION, true, Map.of());

            createConfiguration(listedIntegrationId, 3, Environment.PRODUCTION, false, Map.of());

            String visibleWorkflowUuid = addConfigurationWorkflow(
                listedIntegrationId, listedVersion1ConfigurationId, 1, "visible", null)
                    .getUuidAsString();

            addConfigurationWorkflow(
                listedIntegrationId, listedVersion1ConfigurationId, 1, "gated", PRO_PLAN_PERMISSION_EXPRESSION);
            addConfigurationWorkflow(listedIntegrationId, listedVersion1ConfigurationId, 1, "disabled", null, false);
            addConfigurationWorkflow(listedIntegrationId, listedVersion2ConfigurationId, 2, "v2", null);

            long hiddenIntegrationId = createIntegrationRow(PRO_PLAN_PERMISSION_EXPRESSION);

            createConfiguration(hiddenIntegrationId, 1, Environment.PRODUCTION, true, Map.of());

            long stagingIntegrationId = createIntegrationRow(null);

            createConfiguration(stagingIntegrationId, 1, Environment.STAGING, true, Map.of());

            long freeConnectedUserId = createConnectedUser(Map.of("plan", "free"));

            List<ProvisionableIntegrationDTO> integrations =
                connectedUserIntegrationFacade.getProvisionableIntegrations(freeConnectedUserId);

            assertThat(integrations)
                .extracting(integration -> integration.integration()
                    .id())
                .contains(listedIntegrationId)
                .doesNotContain(hiddenIntegrationId, stagingIntegrationId);

            ProvisionableIntegrationDTO listedIntegration = integrations.stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    listedIntegrationId))
                .findFirst()
                .orElseThrow();

            assertThat(listedIntegration.componentVersion()).isEqualTo(3);

            List<ProvisionableIntegrationInstanceConfiguration> configurations =
                listedIntegration.integrationInstanceConfigurations();

            assertThat(configurations)
                .extracting(
                    configuration -> configuration.integrationInstanceConfiguration()
                        .integrationVersion(),
                    ProvisionableIntegrationInstanceConfiguration::selfServe)
                .containsExactly(tuple(1, false), tuple(2, true));

            ProvisionableIntegrationInstanceConfiguration version1Configuration = configurations.getFirst();

            assertThat(version1Configuration.sharedConnectionParameterNames()).containsExactly("clientId");
            assertThat(version1Configuration.integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(visibleWorkflowUuid);
            assertThat(version1Configuration.oAuth2AuthorizationParameters()).isNull();
        }

        @Test
        void testProvisionableIntegrationsUseThePermissionExpressionOfTheConfigurationsOwnVersion() {
            long versionedIntegrationId = createIntegrationRow(null);

            long versionedVersion1ConfigurationId = createConfiguration(
                versionedIntegrationId, 1, Environment.PRODUCTION, true, Map.of());
            long versionedVersion2ConfigurationId = createConfiguration(
                versionedIntegrationId, 2, Environment.PRODUCTION, true, Map.of());

            IntegrationWorkflow version1Workflow = addConfigurationWorkflow(
                versionedIntegrationId, versionedVersion1ConfigurationId, 1, "versioned", null);

            IntegrationWorkflow version2Workflow = addConfigurationWorkflow(
                versionedIntegrationId, versionedVersion2ConfigurationId, 2, "versioned",
                PRO_PLAN_PERMISSION_EXPRESSION);

            version2Workflow.setUuid(version1Workflow.getUuidAsString());

            integrationWorkflowService.update(version2Workflow);

            long freeConnectedUserId = createConnectedUser(Map.of("plan", "free"));

            ProvisionableIntegrationDTO versionedIntegration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(freeConnectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    versionedIntegrationId))
                .findFirst()
                .orElseThrow();

            List<ProvisionableIntegrationInstanceConfiguration> configurations =
                versionedIntegration.integrationInstanceConfigurations();

            assertThat(configurations.getFirst()
                .integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .extracting(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
                    .containsExactly(version1Workflow.getUuidAsString());
            assertThat(configurations.getLast()
                .integrationInstanceConfiguration()
                .integrationInstanceConfigurationWorkflows())
                    .isEmpty();
        }

        @Test
        void testProvisionableIntegrationsCarryOAuth2ParametersAndRedirectUriOfAnOAuth2Configuration() {
            long oAuth2IntegrationId = createIntegrationRow(null);

            createConfiguration(
                oAuth2IntegrationId, 1, Environment.PRODUCTION, true, Map.of("clientId", "client"),
                AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

            OAuth2AuthorizationParameters oAuth2AuthorizationParameters = new OAuth2AuthorizationParameters(
                "https://slack.com/oauth", "client", Map.of(), Map.of());

            when(oAuth2ParametersFacade.getOAuth2AuthorizationParameters(
                eq("slack"), anyInt(), any(), eq(AuthorizationType.OAUTH2_AUTHORIZATION_CODE)))
                    .thenReturn(oAuth2AuthorizationParameters);
            when(oAuth2Service.getRedirectUri()).thenReturn("https://bytechef/callback");

            ProvisionableIntegrationDTO oAuth2Integration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(connectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    oAuth2IntegrationId))
                .findFirst()
                .orElseThrow();

            List<ProvisionableIntegrationInstanceConfiguration> configurations =
                oAuth2Integration.integrationInstanceConfigurations();

            ProvisionableIntegrationInstanceConfiguration configuration = configurations.getFirst();

            assertThat(configuration.oAuth2AuthorizationParameters()).isEqualTo(oAuth2AuthorizationParameters);
            assertThat(configuration.redirectUri()).isEqualTo("https://bytechef/callback");
            assertThat(configuration.sharedConnectionParameterNames()).containsExactly("clientId");
        }

        @Test
        void testProvisionableIntegrationsSkipAnIntegrationWhoseComponentDefinitionFailsToLoad() {
            long brokenIntegrationId = createIntegrationRow(null, 5);

            createConfiguration(brokenIntegrationId, 1, Environment.PRODUCTION, true, Map.of());

            when(componentDefinitionService.getComponentDefinition("slack", 5))
                .thenThrow(new IllegalStateException("component definition slack/v5 not found"));

            assertThat(connectedUserIntegrationFacade.getProvisionableIntegrations(connectedUserId))
                .extracting(integration -> integration.integration()
                    .id())
                .contains(provisioningIntegrationId)
                .doesNotContain(brokenIntegrationId);
        }

        @Test
        void testProvisionableIntegrationsSkipAConfigurationThatFailsToAssembleAndKeepTheSelfServeFlag() {
            long partlyBrokenIntegrationId = createIntegrationRow(null);

            long firstVersionConfigurationId = createConfiguration(
                partlyBrokenIntegrationId, 1, Environment.PRODUCTION, true, Map.of());

            createConfiguration(
                partlyBrokenIntegrationId, 2, Environment.PRODUCTION, true, Map.of("clientId", "client"),
                AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

            when(oAuth2ParametersFacade.getOAuth2AuthorizationParameters(
                eq("slack"), anyInt(), any(), eq(AuthorizationType.OAUTH2_AUTHORIZATION_CODE)))
                    .thenThrow(new IllegalStateException("OAuth2 parameters unavailable"));

            ProvisionableIntegrationDTO partlyBrokenIntegration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(connectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    partlyBrokenIntegrationId))
                .findFirst()
                .orElseThrow();

            assertThat(partlyBrokenIntegration.integrationInstanceConfigurations())
                .extracting(
                    configuration -> configuration.integrationInstanceConfiguration()
                        .id(),
                    ProvisionableIntegrationInstanceConfiguration::selfServe)
                .containsExactly(tuple(firstVersionConfigurationId, false));
        }

        @Test
        void testProvisionableIntegrationsSkipAConfigurationWhoseWorkflowFailsToLoadInATransactionalService() {
            long partlyBrokenIntegrationId = createIntegrationRow(null);

            long firstVersionConfigurationId = createConfiguration(
                partlyBrokenIntegrationId, 1, Environment.PRODUCTION, true, Map.of());
            long version2ConfigurationId = createConfiguration(
                partlyBrokenIntegrationId, 2, Environment.PRODUCTION, true, Map.of());

            String missingWorkflowId = "missing-" + UUID.randomUUID();

            integrationWorkflowService.addWorkflow(partlyBrokenIntegrationId, 2, missingWorkflowId);

            IntegrationInstanceConfigurationWorkflow brokenConfigurationWorkflow =
                new IntegrationInstanceConfigurationWorkflow();

            brokenConfigurationWorkflow.setEnabled(true);
            brokenConfigurationWorkflow.setIntegrationInstanceConfigurationId(version2ConfigurationId);
            brokenConfigurationWorkflow.setWorkflowId(missingWorkflowId);

            integrationInstanceConfigurationWorkflowService.create(brokenConfigurationWorkflow);

            ProvisionableIntegrationDTO partlyBrokenIntegration = connectedUserIntegrationFacade
                .getProvisionableIntegrations(connectedUserId)
                .stream()
                .filter(integration -> Objects.equals(
                    integration.integration()
                        .id(),
                    partlyBrokenIntegrationId))
                .findFirst()
                .orElseThrow();

            assertThat(partlyBrokenIntegration.integrationInstanceConfigurations())
                .extracting(
                    configuration -> configuration.integrationInstanceConfiguration()
                        .id())
                .containsExactly(firstVersionConfigurationId);
        }

        @Nested
        @ContextConfiguration(classes = ProvisioningMethodSecurity.MethodSecurityConfiguration.class)
        @MockitoBean(types = PermissionService.class)
        class ProvisioningMethodSecurity {

            @Autowired
            private IntegrationInstanceFacade integrationInstanceFacade;

            @Autowired
            private PermissionService permissionService;

            @AfterEach
            void afterEach() {
                SecurityContextHolder.clearContext();
            }

            @Test
            void testAMemberWithTheConnectedUserScopesProvisionsThroughTheGuardedChain() {
                SecurityContextHolder.getContext()
                    .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                            "user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

                when(permissionService.hasResourceScope(connectedUserId, "ConnectedUser", "CONNECTED_USER_VIEW"))
                    .thenReturn(true);
                when(permissionService.hasResourceScope(connectedUserId, "ConnectedUser", "CONNECTED_USER_MANAGE"))
                    .thenReturn(true);
                when(permissionService.hasResourceScope(anyLong(), eq("IntegrationInstance"), anyString()))
                    .thenReturn(true);

                assertThat(integrationInstanceFacade.getProvisionableIntegrations(connectedUserId))
                    .extracting(integration -> integration.integration()
                        .id())
                    .contains(provisioningIntegrationId);

                long instanceId = integrationInstanceFacade.provisionIntegrationInstance(
                    connectedUserId, version1ConfigurationId, Map.of("token", "t"),
                    List.of(new ProvisionIntegrationInstanceWorkflowDTO(workflowUuidA, Map.of("channel", "#ops"))));

                IntegrationInstanceWorkflow workflowA = integrationInstanceWorkflowService
                    .fetchIntegrationInstanceWorkflow(instanceId, workflowIdA)
                    .orElseThrow();

                assertThat(workflowA.isEnabled()).isTrue();
                assertThat(integrationInstanceService.getIntegrationInstance(instanceId)
                    .getConnectedUserId()).isEqualTo(connectedUserId);
                assertThat(integrationInstanceService.getIntegrationInstance(instanceId)
                    .getProvisionedBy()).isEqualTo("user");
            }

            @Test
            void testConnectedUserIsDeniedOnTheAdminAndSharedFacades() {
                ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

                SecurityContextHolder.getContext()
                    .setAuthentication(
                        new EmbeddedApiKeyAuthenticationToken(
                            Environment.PRODUCTION.ordinal(), connectedUserId,
                            new User(connectedUser.getExternalId(), "", List.of()), false));

                assertThatThrownBy(() -> integrationInstanceFacade.provisionIntegrationInstance(
                    connectedUserId, version1ConfigurationId, Map.of(), List.of()))
                        .isInstanceOf(AccessDeniedException.class);
                assertThatThrownBy(() -> integrationInstanceFacade.getProvisionableIntegrations(connectedUserId))
                    .isInstanceOf(AccessDeniedException.class);
                assertThatThrownBy(() -> connectedUserIntegrationFacade.provisionIntegrationInstance(
                    connectedUserId, version1ConfigurationId, Map.of(), List.of(), "admin"))
                        .isInstanceOf(AccessDeniedException.class);
                assertThatThrownBy(() -> connectedUserIntegrationFacade.getProvisionableIntegrations(connectedUserId))
                    .isInstanceOf(AccessDeniedException.class);

                assertThat(integrationInstanceService.getConnectedUserIntegrationInstances(connectedUserId)).isEmpty();

                verifyNoInteractions(connectionFacade);
            }

            @Configuration
            @EnableMethodSecurity
            static class MethodSecurityConfiguration {

                @Bean
                static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
                    @Lazy PermissionService permissionService,
                    ObjectProvider<MethodSecurityExpressionContributor> methodSecurityExpressionContributorProvider) {

                    AutomationMethodSecurityExpressionHandler handler = new AutomationMethodSecurityExpressionHandler(
                        permissionService, methodSecurityExpressionContributorProvider);

                    handler.setPermissionEvaluator(new AutomationPermissionEvaluator(permissionService));

                    return handler;
                }
            }
        }

        private IntegrationWorkflow addConfigurationWorkflow(
            long integrationId, long integrationInstanceConfigurationId, int integrationVersion, String label,
            String permissionExpression) {

            return addConfigurationWorkflow(
                integrationId, integrationInstanceConfigurationId, integrationVersion, label, permissionExpression,
                true);
        }

        private IntegrationWorkflow addConfigurationWorkflow(
            long integrationId, long integrationInstanceConfigurationId, int integrationVersion, String label,
            String permissionExpression, boolean enabled) {

            return addConfigurationWorkflowWithDefinition(
                TRIGGER_WORKFLOW_DEFINITION.formatted(label), integrationId, integrationInstanceConfigurationId,
                integrationVersion, permissionExpression, enabled);
        }

        private IntegrationWorkflow addConfigurationWorkflowWithDefinition(
            String workflowDefinition, long integrationId, long integrationInstanceConfigurationId,
            int integrationVersion, String permissionExpression, boolean enabled) {

            Workflow workflow = workflowService.create(
                workflowDefinition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

            IntegrationWorkflow integrationWorkflow = integrationWorkflowService.addWorkflow(
                integrationId, integrationVersion, workflow.getId());

            if (permissionExpression != null) {
                integrationWorkflow = integrationWorkflowService.updatePermissionExpression(
                    integrationWorkflow.getId(), permissionExpression);
            }

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                new IntegrationInstanceConfigurationWorkflow();

            integrationInstanceConfigurationWorkflow.setEnabled(enabled);
            integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
                integrationInstanceConfigurationId);
            integrationInstanceConfigurationWorkflow.setWorkflowId(workflow.getId());

            integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

            return integrationWorkflow;
        }

        private long createConfiguration(
            long integrationId, int integrationVersion, Environment environment, boolean enabled,
            Map<String, Object> connectionParameters) {

            return createConfiguration(
                integrationId, integrationVersion, environment, enabled, connectionParameters,
                AuthorizationType.API_KEY);
        }

        private long createConfiguration(
            long integrationId, int integrationVersion, Environment environment, boolean enabled,
            Map<String, Object> connectionParameters, AuthorizationType authorizationType) {

            IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

            integrationInstanceConfiguration.setAuthorizationType(authorizationType);
            integrationInstanceConfiguration.setConnectionParameters(connectionParameters);
            integrationInstanceConfiguration.setEnvironment(environment);
            integrationInstanceConfiguration.setIntegrationId(integrationId);
            integrationInstanceConfiguration.setIntegrationVersion(integrationVersion);
            integrationInstanceConfiguration.setName("Slack");

            integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
                integrationInstanceConfiguration);

            integrationInstanceConfigurationService.updateEnabled(integrationInstanceConfiguration.getId(), enabled);

            return integrationInstanceConfiguration.getId();
        }

        private long createConnectedUser(Map<String, Object> metadata) {
            String externalUserId = "pu-" + UUID.randomUUID();

            ConnectedUser connectedUser = connectedUserService.createConnectedUser(
                externalUserId, Environment.PRODUCTION);

            if (!metadata.isEmpty()) {
                connectedUserService.updateConnectedUser(externalUserId, Environment.PRODUCTION, metadata);
            }

            return connectedUser.getId();
        }

        private long createIntegrationRow(String permissionExpression) {
            return createIntegrationRow(permissionExpression, 1);
        }

        private long createIntegrationRow(String permissionExpression, int componentVersion) {
            Integration integration = new Integration();

            integration.setComponentName("slack");
            integration.setComponentVersion(componentVersion);
            integration.setName("Slack " + UUID.randomUUID());
            integration.setPermissionExpression(permissionExpression);

            integration = integrationService.create(integration);

            return integration.getId();
        }
    }
}
