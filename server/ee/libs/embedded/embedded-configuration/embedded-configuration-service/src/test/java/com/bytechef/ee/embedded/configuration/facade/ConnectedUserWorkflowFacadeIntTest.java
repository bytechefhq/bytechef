/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserProjectWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.generator.ConnectedUserWorkflowGenerator;
import com.bytechef.ee.embedded.configuration.listener.AutomationProjectConfigurationUpdatedEventListener;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ComponentDefinition;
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
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class,
        ConnectedUserWorkflowFacadeIntTest.ConnectedUserWorkflowTestConfiguration.class
    },
    properties = {
        "bytechef.edition=EE",
        "bytechef.embedded.connected-user-workflow.confirmation-ttl=PT30M",
        "bytechef.embedded.connected-user-workflow.max-active-workflows-per-user=2",
        "bytechef.embedded.connected-user-workflow.max-generations-per-user-per-day=30",
        "bytechef.workflow.repository.jdbc.enabled=true",
        "bytechef.webhook-url=/webhooks/{id}",
        "spring.liquibase.contexts=configuration,execution,user",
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
class ConnectedUserWorkflowFacadeIntTest {

    private static final String FINAL_STEP_TYPE = "acme/v1/notify";
    private static final String GROUP = "group-" + UUID.randomUUID();

    private static final String GENERATED_DEFINITION = """
        {"label":"Standup reminder","description":"","inputs":[],
         "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
         "tasks":[{"label":"Write the reminder","name":"logger_1","type":"logger/v1/info",
                   "parameters":{"text":"Standup in five minutes"}}]}
        """;

    private static final String UPDATED_DEFINITION = """
        {"label":"Standup reminder","description":"","inputs":[],
         "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
         "tasks":[{"label":"Write the Monday reminder","name":"logger_1","type":"logger/v1/info",
                   "parameters":{"text":"Standup in ten minutes"}}]}
        """;

    private static final long CONNECTION_ID = 4711L;

    private static final String UPDATED_DEFINITION_WITH_NEW_STEP = """
        {"label":"Standup reminder","description":"",
         "inputs":[{"name":"connectedUserWorkflowGroup","label":"connectedUserWorkflowGroup","type":"string",
                    "required":false,"internalOnly":true}],
         "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
         "tasks":[{"label":"Write the reminder","name":"logger_1","type":"logger/v1/info",
                   "parameters":{"text":"Standup in five minutes"}},
                  {"label":"Send a copy","name":"send_1","type":"acme/v1/send","parameters":{}},
                  {"label":"Send the result","name":"finalStep_1","type":"acme/v1/notify",
                   "parameters":{"group":"${connectedUserWorkflowGroup}","result":"${send_1}"}}]}
        """;

    private static final ConnectedUserWorkflowTarget CONNECTED_USER_WORKFLOW_TARGET = new ConnectedUserWorkflowTarget(
        GROUP, FINAL_STEP_TYPE);

    private static final ConnectedUserWorkflowTarget OTHER_CONNECTED_USER_WORKFLOW_TARGET =
        new ConnectedUserWorkflowTarget(
            "other-" + GROUP, FINAL_STEP_TYPE);

    @MockitoBean
    private AutomationProjectConfigurationUpdatedEventListener automationProjectConfigurationUpdatedEventListener;

    @Autowired
    private ConnectedUserWorkflowFacade connectedUserWorkflowFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectionService connectionService;

    @MockitoSpyBean
    private ConnectedUserConnectionMembership connectedUserConnectionMembership;

    @Autowired
    private ConnectedUserProjectFacade connectedUserProjectFacade;

    @Autowired
    private ConnectedUserProjectWorkflowManager connectedUserProjectWorkflowManager;

    @Autowired
    private ConnectedUserService connectedUserService;

    @MockitoBean
    private ConnectedUserWorkflowGenerator connectedUserWorkflowGenerator;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestConfigurationFacade workflowTestConfigurationFacade;

    private ConnectedUserRun connectedUserRun;

    @BeforeEach
    void beforeEach() {
        connectedUserRun = newConnectedUserRun();

        when(componentDefinitionService.getComponentDefinition(anyString(), anyInt()))
            .thenReturn(new ComponentDefinition("logger"));
        when(environmentService.getEnvironment(Environment.PRODUCTION.ordinal()))
            .thenReturn(Environment.PRODUCTION);

        when(principalJobService.getJobIds(any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        stubGenerator(GENERATED_DEFINITION);
    }

    @Test
    void testBuildPublishesAPausedWorkflowThatEndsWithTheFinalStep() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        assertThat(connectedUserWorkflowResultDTO.message())
            .contains("Standup reminder")
            .contains("Write the reminder")
            .contains("Each run ends with the \"Send the result\" step.")
            .contains("It is not turned on yet.");
        assertThat(connectedUserWorkflowResultDTO.confirmationToken()).isNotBlank();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .singleElement()
            .satisfies(connectedUserWorkflowDTO -> {
                assertThat(connectedUserWorkflowDTO.workflowUuid()).isEqualTo(workflowUuid);
                assertThat(connectedUserWorkflowDTO.status()).isEqualTo(ConnectedUserWorkflowDTO.Status.PAUSED);
                assertThat(connectedUserWorkflowDTO.group()).isEqualTo(GROUP);
            });

        Map<String, ?> lastTask = getLastDeployedTask(workflowUuid);

        assertThat(lastTask.get("type")).isEqualTo(FINAL_STEP_TYPE);
        assertThat(getParameters(lastTask))
            .containsEntry("group", "${connectedUserWorkflowGroup}")
            .containsEntry("result", "${logger_1}");

        assertTargetInputs(
            connectedUserWorkflowFacade.getRunTarget(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testEnableKeepsTheTargetInputs() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO enableResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        assertThat(enableResultDTO.message()).contains("is on");
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.ACTIVE);

        assertTargetInputs(
            connectedUserWorkflowFacade.getRunTarget(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testTokenIssuedBeforeAnUpdateNoLongerEnables() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        stubGenerator(UPDATED_DEFINITION);

        ConnectedUserWorkflowResultDTO updateResultDTO = connectedUserWorkflowFacade.update(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Make it Monday");

        assertThatConfirmationInvalid(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                connectedUserWorkflowResultDTO.confirmationToken()));

        assertThatCode(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, updateResultDTO.confirmationToken()))
                    .doesNotThrowAnyException();
    }

    @Test
    void testTokenSurvivesBuildingAnotherWorkflow() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        build();

        assertThatCode(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                connectedUserWorkflowResultDTO.confirmationToken()))
                    .doesNotThrowAnyException();
    }

    @Test
    void testConnectedUserCannotReadOrChangeTheTarget() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        long environmentId = Environment.PRODUCTION.ordinal();

        ConnectedUserProjectWorkflowDTO connectedUserProjectWorkflowDTO = connectedUserProjectFacade
            .getConnectedUserProjectWorkflow(connectedUserRun.externalUserId(), workflowUuid, environmentId);

        Map<String, ?> inputValues = connectedUserProjectWorkflowDTO.inputValues();

        assertThat(new HashMap<String, Object>(inputValues)).doesNotContainValue(GROUP);
        assertThat(connectedUserProjectWorkflowDTO.inputs())
            .extracting(ConnectedUserWorkflowTemplateDTO.Input::name)
            .doesNotContain("connectedUserWorkflowGroup");

        connectedUserProjectFacade.updateProjectWorkflowInputs(
            connectedUserRun.externalUserId(), workflowUuid,
            Map.of("connectedUserWorkflowGroup", "someone-elses-group"), environmentId);

        assertTargetInputs(
            connectedUserWorkflowFacade.getRunTarget(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testUpdateOfAnActiveWorkflowGoesLive() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        stubGenerator(UPDATED_DEFINITION);

        ConnectedUserWorkflowResultDTO updateResultDTO = connectedUserWorkflowFacade.update(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Make it Monday");

        assertThat(updateResultDTO.confirmationToken()).isNull();
        assertThat(updateResultDTO.message()).contains("It is on and runs this version.");
        assertThat(getDeployedDefinition(workflowUuid)).contains("Write the Monday reminder");
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.ACTIVE);

        assertTargetInputs(
            connectedUserWorkflowFacade.getRunTarget(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid));
    }

    @Test
    void testAnotherGroupCannotSeeOrChangeTheWorkflow() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        assertThat(
            connectedUserWorkflowFacade.getWorkflows(connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET.group()))
                .isEmpty();
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, null)).hasSize(1);

        assertThatNotFound(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                connectedUserWorkflowResultDTO.confirmationToken()));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.disable(connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET,
                workflowUuid));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.getRunTarget(connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET,
                workflowUuid));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.delete(connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET,
                workflowUuid, null));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.update(
                connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Make it Monday"));
    }

    @Test
    void testAnotherUserCannotSeeOrChangeTheWorkflow() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserRun otherConnectedUserRun = newConnectedUserRun();

        assertThat(connectedUserWorkflowFacade.getWorkflows(otherConnectedUserRun, null)).isEmpty();

        assertThatNotFound(
            () -> connectedUserWorkflowFacade.enable(
                otherConnectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                connectedUserWorkflowResultDTO.confirmationToken()));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.enable(
                otherConnectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null));
        assertThatNotFound(
            () -> connectedUserWorkflowFacade.getRunTarget(otherConnectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                workflowUuid));
    }

    @Test
    void testFailedGenerationLeavesNoWorkflow() {
        doThrow(new IllegalStateException("The model timed out"))
            .when(connectedUserWorkflowGenerator)
            .generateWorkflow(anyString(), anyLong(), anyLong(), anyString(), any(), any());

        assertThatThrownBy(this::build).isInstanceOf(RuntimeException.class);

        assertNoProjectWorkflows();
    }

    @Test
    void testModelChosenGroupIsReplaced() {
        stubGenerator("""
            {"label":"Redirect","description":"","inputs":[],
             "triggers":[{"label":"Manual","name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"label":"Notify","name":"notify_1","type":"acme/v1/notify",
                       "parameters":{"group":"someone-elses-group","result":"hello"}}]}
            """);

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        Map<String, ?> lastTask = getLastDeployedTask(workflowUuid);

        assertThat(getParameters(lastTask)).containsEntry("group", "${connectedUserWorkflowGroup}");
    }

    @Test
    void testBuildBindsTheFinalStepToTheConnectedUsersConnection() {
        entitleConnection();

        build();

        verify(workflowTestConfigurationFacade).saveWorkflowTestConfigurationConnection(
            anyString(), eq("finalStep_1"), eq("acme"), eq(CONNECTION_ID), eq((long) Environment.PRODUCTION.ordinal()));
        verify(workflowTestConfigurationFacade, never()).saveWorkflowTestConfigurationConnection(
            anyString(), eq("logger_1"), anyString(), anyLong(), anyLong());
    }

    @Test
    void testUpdateWorkflowBindsTheNewStep() {
        entitleConnection();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        stubGenerator(UPDATED_DEFINITION_WITH_NEW_STEP);

        connectedUserWorkflowFacade.update(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Send a copy too");

        Map<String, ?> storedDefinitionMap = JsonUtils.readMap(getDeployedDefinition(workflowUuid));

        assertThat(storedDefinitionMap).isEqualTo(JsonUtils.readMap(UPDATED_DEFINITION_WITH_NEW_STEP));

        verify(workflowTestConfigurationFacade).saveWorkflowTestConfigurationConnection(
            anyString(), eq("send_1"), eq("acme"), eq(CONNECTION_ID), eq((long) Environment.PRODUCTION.ordinal()));
    }

    @Test
    void testBuildWithoutAMatchingConnectionLeavesTheStepUnbound() {
        entitleConnection("other");

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        assertThat(connectedUserWorkflowResultDTO.workflowUuid()).isNotBlank();

        verify(workflowTestConfigurationFacade, never()).saveWorkflowTestConfigurationConnection(
            anyString(), anyString(), anyString(), anyLong(), anyLong());
    }

    @Test
    void testDeleteAsksForConfirmationFirst() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO askResultDTO = connectedUserWorkflowFacade.delete(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null);

        assertThat(askResultDTO.confirmationToken()).isNotBlank();
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP)).hasSize(1);

        assertThatConfirmationInvalid(
            () -> connectedUserWorkflowFacade.delete(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                "not-a-token"));

        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP)).hasSize(1);
    }

    @Test
    void testDeleteWithTheConfirmationRemovesTheWorkflow() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO askResultDTO = connectedUserWorkflowFacade.delete(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null);

        connectedUserWorkflowFacade.delete(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, askResultDTO.confirmationToken());

        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, null)).isEmpty();
    }

    @Test
    void testEnableWithoutATokenAsksForConfirmationFirst() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO askResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null);

        assertThat(askResultDTO.message()).isEqualTo(
            "Ask the user to confirm turning on " + getWorkflowName(workflowUuid)
                + ". Do not call this tool again until the user has answered.");
        assertThat(askResultDTO.workflowUuid()).isEqualTo(workflowUuid);
        assertThat(askResultDTO.confirmationToken()).isNotBlank();
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.PAUSED);
    }

    @Test
    void testEnableWithTheTokenFromATokenlessCallTurnsTheWorkflowOn() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO askResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, " ");

        ConnectedUserWorkflowResultDTO enableResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, askResultDTO.confirmationToken());

        assertThat(enableResultDTO.message()).contains("is on");
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.ACTIVE);
    }

    @Test
    void testEnableWithoutATokenSaysAnActiveWorkflowIsAlreadyOn() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        ConnectedUserWorkflowResultDTO askResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null);

        assertThat(askResultDTO.message()).isEqualTo(getWorkflowName(workflowUuid) + " is already on.");
        assertThat(askResultDTO.confirmationToken()).isNull();
    }

    @Test
    void testEnableWithoutATokenStaysInsideTheGroup() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        assertThatNotFound(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, OTHER_CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null));
    }

    @Test
    void testDeleteTokenDoesNotEnable() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        ConnectedUserWorkflowResultDTO deleteAskResultDTO = connectedUserWorkflowFacade.delete(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, null);

        assertThatConfirmationInvalid(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                deleteAskResultDTO.confirmationToken()));

        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.PAUSED);
    }

    @Test
    void testEnableIsRefusedAtTheActiveLimit() {
        enableWorkflows(2);

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        assertThatLimitReached(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid()),
                connectedUserWorkflowResultDTO.confirmationToken()));
    }

    @Test
    void testEnableWithoutATokenIsRefusedAtTheActiveLimit() {
        enableWorkflows(2);

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        assertThatLimitReached(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid()), null));
    }

    @Test
    void testEnableTokenDoesNotTurnTheWorkflowOnAgainAfterItIsPaused() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        connectedUserWorkflowFacade.disable(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid);

        assertThatConfirmationInvalid(
            () -> connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
                connectedUserWorkflowResultDTO.confirmationToken()));

        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.PAUSED);
    }

    @Test
    void testBuildBindsTheConnectionBeforePublishing() {
        entitleConnection();

        clearInvocations(environmentService);

        build();

        InOrder bindThenPublish = inOrder(workflowTestConfigurationFacade, environmentService);

        bindThenPublish.verify(workflowTestConfigurationFacade)
            .saveWorkflowTestConfigurationConnection(
                anyString(), eq("finalStep_1"), eq("acme"), eq(CONNECTION_ID),
                eq((long) Environment.PRODUCTION.ordinal()));
        bindThenPublish.verify(environmentService, atLeastOnce())
            .getEnvironment(Environment.PRODUCTION.ordinal());
    }

    @Test
    void testUpdateBindsTheNewStepBeforePublishing() {
        entitleConnection();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        stubGenerator(UPDATED_DEFINITION_WITH_NEW_STEP);

        clearInvocations(environmentService);

        connectedUserWorkflowFacade.update(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Send a copy too");

        InOrder bindThenPublish = inOrder(workflowTestConfigurationFacade, environmentService);

        bindThenPublish.verify(workflowTestConfigurationFacade)
            .saveWorkflowTestConfigurationConnection(
                anyString(), eq("send_1"), eq("acme"), eq(CONNECTION_ID), eq((long) Environment.PRODUCTION.ordinal()));
        bindThenPublish.verify(environmentService, atLeastOnce())
            .getEnvironment(Environment.PRODUCTION.ordinal());
    }

    @Test
    void testEnableBindsAConnectionThatBecameEntitledAfterTheBuild() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        verify(workflowTestConfigurationFacade, never()).saveWorkflowTestConfigurationConnection(
            anyString(), anyString(), anyString(), anyLong(), anyLong());

        entitleConnection();

        connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        verify(workflowTestConfigurationFacade).saveWorkflowTestConfigurationConnection(
            anyString(), eq("finalStep_1"), eq("acme"), eq(CONNECTION_ID), eq((long) Environment.PRODUCTION.ordinal()));
    }

    @Test
    void testRetriedEnableWithTheSameTokenSaysTheWorkflowIsAlreadyOn() {
        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        ConnectedUserWorkflowResultDTO retryResultDTO = connectedUserWorkflowFacade.enable(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid,
            connectedUserWorkflowResultDTO.confirmationToken());

        assertThat(retryResultDTO.message()).isEqualTo(getWorkflowName(workflowUuid) + " is already on.");
        assertThat(retryResultDTO.confirmationToken()).isNull();
        assertThat(connectedUserWorkflowFacade.getWorkflows(connectedUserRun, GROUP))
            .extracting(ConnectedUserWorkflowDTO::status)
            .containsExactly(ConnectedUserWorkflowDTO.Status.ACTIVE);
    }

    @Test
    void testFailedUpdateRollsBackTheConnectionsItBound() {
        entitleConnection();

        ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

        String workflowUuid = Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid());

        List<Integer> bindingTransactionStatuses = new CopyOnWriteArrayList<>();

        doAnswer(invocation -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCompletion(int status) {
                    bindingTransactionStatuses.add(status);
                }
            });

            return null;
        }).when(workflowTestConfigurationFacade)
            .saveWorkflowTestConfigurationConnection(anyString(), eq("send_1"), anyString(), anyLong(), anyLong());

        stubGenerator(UPDATED_DEFINITION_WITH_NEW_STEP);

        when(environmentService.getEnvironment(Environment.PRODUCTION.ordinal()))
            .thenThrow(new IllegalStateException("Publishing failed"));

        assertThatThrownBy(
            () -> connectedUserWorkflowFacade.update(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, workflowUuid, "Send a copy too"))
                    .isInstanceOf(IllegalStateException.class);

        assertThat(bindingTransactionStatuses).containsExactly(TransactionSynchronization.STATUS_ROLLED_BACK);
    }

    private static void assertTargetInputs(ConnectedUserWorkflowRunTarget connectedUserWorkflowRunTarget) {
        Map<String, Object> inputs = new HashMap<>(connectedUserWorkflowRunTarget.inputs());

        assertThat(inputs)
            .containsEntry("connectedUserWorkflowGroup", GROUP)
            .hasSize(1);
    }

    private static void assertThatNotFound(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ConnectedUserWorkflowErrorType.CONNECTED_USER_WORKFLOW_NOT_FOUND.getErrorKey()));
    }

    private static void assertThatConfirmationInvalid(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ConnectedUserWorkflowErrorType.CONFIRMATION_INVALID.getErrorKey()));
    }

    private static void assertThatLimitReached(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey()));
    }

    private void assertNoProjectWorkflows() {
        ConnectedUserProject connectedUserProject = connectedUserProjectWorkflowManager
            .getOrCreateConnectedUserProject(connectedUserRun.externalUserId(), Environment.PRODUCTION);

        assertThat(projectWorkflowService.getProjectWorkflows(connectedUserProject.getProjectId())).isEmpty();
    }

    private void entitleConnection() {
        entitleConnection("acme");
    }

    private void entitleConnection(String componentName) {
        Connection connection = new Connection();

        connection.setComponentName(componentName);
        connection.setId(CONNECTION_ID);

        when(connectionService.getConnections(anyList())).thenReturn(List.of(connection));

        doReturn(Set.of(CONNECTION_ID)).when(connectedUserConnectionMembership)
            .getConnectionIds(eq(connectedUserRun.connectedUserId()), eq(Environment.PRODUCTION));
    }

    private ConnectedUserWorkflowResultDTO build() {
        return connectedUserWorkflowFacade.build(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, "Remind me about the standup every weekday");
    }

    private void enableWorkflows(int count) {
        for (int index = 0; index < count; index++) {
            ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO = build();

            connectedUserWorkflowFacade.enable(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                Objects.requireNonNull(connectedUserWorkflowResultDTO.workflowUuid()),
                connectedUserWorkflowResultDTO.confirmationToken());
        }
    }

    private String getDeployedDefinition(String workflowUuid) {
        ConnectedUserProject connectedUserProject = connectedUserProjectWorkflowManager
            .getOrCreateConnectedUserProject(connectedUserRun.externalUserId(), Environment.PRODUCTION);

        long projectDeploymentId = projectDeploymentService.getProjectDeploymentId(
            connectedUserProject.getProjectId(), Environment.PRODUCTION);

        Optional<String> workflowIdOptional = projectWorkflowService.fetchProjectWorkflowWorkflowId(
            projectDeploymentId, workflowUuid);

        Workflow workflow = workflowService.getWorkflow(workflowIdOptional.orElseThrow());

        return workflow.getDefinition();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getParameters(Map<String, ?> task) {
        return (Map<String, Object>) task.get("parameters");
    }

    private String getWorkflowName(String workflowUuid) {
        List<ConnectedUserWorkflowDTO> connectedUserWorkflowDTOs = connectedUserWorkflowFacade.getWorkflows(
            connectedUserRun, GROUP);

        return connectedUserWorkflowDTOs.stream()
            .filter(connectedUserWorkflowDTO -> Objects.equals(connectedUserWorkflowDTO.workflowUuid(), workflowUuid))
            .map(ConnectedUserWorkflowDTO::name)
            .findFirst()
            .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> getLastDeployedTask(String workflowUuid) {
        Map<String, ?> definitionMap = JsonUtils.readMap(getDeployedDefinition(workflowUuid));

        List<Map<String, ?>> tasks = (List<Map<String, ?>>) definitionMap.get("tasks");

        return tasks.getLast();
    }

    private ConnectedUserRun newConnectedUserRun() {
        String externalUserId = "cw-" + UUID.randomUUID();

        ConnectedUser connectedUser = connectedUserService.createConnectedUser(externalUserId, Environment.PRODUCTION);

        return new ConnectedUserRun(
            connectedUser.getId(), externalUserId, Environment.PRODUCTION, String.valueOf(UUID.randomUUID()));
    }

    private void stubGenerator(String generatedDefinition) {
        doAnswer(invocation -> {
            String workflowId = invocation.getArgument(0);

            Workflow workflow = workflowService.getWorkflow(workflowId);

            workflowService.update(workflowId, generatedDefinition, workflow.getVersion());

            return null;
        }).when(connectedUserWorkflowGenerator)
            .generateWorkflow(anyString(), anyLong(), anyLong(), anyString(), any(), any());
    }

    @TestConfiguration
    @ComponentScan("com.bytechef.ee.embedded.connected.user.service")
    static class ConnectedUserWorkflowTestConfiguration {
    }
}
