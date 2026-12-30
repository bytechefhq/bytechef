/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflowConnection;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver.ConnectedUserJob;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowExecutionRestartValidatorTest {

    private static final long CONFIGURATION_ID = 20L;
    private static final long CONFIGURATION_WORKFLOW_ID = 30L;
    private static final long CONNECTED_USER_ID = 7L;
    private static final long INSTANCE_CONNECTION_ID = 100L;
    private static final long JOB_ID = 1L;
    private static final long PRINCIPAL_ID = 500L;
    private static final long ROW_CONNECTION_ID = 101L;
    private static final String WORKFLOW_ID = "workflow-1";

    private final Map<Long, Connection> connections = new HashMap<>();
    private final IntegrationInstance integrationInstance = new IntegrationInstance();
    private final IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
        new IntegrationInstanceConfigurationWorkflow();
    private final IntegrationInstanceWorkflow integrationInstanceWorkflow = new IntegrationInstanceWorkflow();
    private final ProjectDeployment projectDeployment = new ProjectDeployment();
    private final ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

    @Mock
    private ConnectedUserProjectService connectedUserProjectService;

    @Mock
    private ConnectionService connectionService;

    @Mock
    private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    @Mock
    private IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;

    @Mock
    private IntegrationInstanceService integrationInstanceService;

    @Mock
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Mock
    private IntegrationService integrationService;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    private WorkflowExecutionRestartValidator workflowExecutionRestartValidator;

    @Mock
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        workflowExecutionRestartValidator = new WorkflowExecutionRestartValidator(
            connectedUserProjectService, connectionService, integrationInstanceConfigurationService,
            integrationInstanceConfigurationWorkflowService, integrationInstanceService,
            integrationInstanceWorkflowService, integrationService, projectDeploymentService,
            projectDeploymentWorkflowService, workflowService);

        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.VALID);
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.VALID);

        when(connectionService.getConnections(anyList())).thenAnswer(invocation -> {
            List<Long> connectionIds = invocation.getArgument(0);

            return connectionIds.stream()
                .filter(connections::containsKey)
                .map(connections::get)
                .toList();
        });

        stubIntegration();
        stubAutomation();
        stubWorkflow("""
            {"name": "slack_1", "type": "slack/v1/sendMessage"},
            {"name": "github_1", "type": "github/v1/createIssue"}
            """);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, mode = EnumSource.Mode.EXCLUDE, names = "FAILED")
    void testValidateRejectsAStatusOtherThanFailed(Job.Status status) {
        for (PlatformType type : List.of(PlatformType.EMBEDDED, PlatformType.AUTOMATION)) {
            Job job = createFailedJob();

            job.setStatus(status);

            assertRejected(job, type, Reason.NOT_FAILED);
        }

        verifyNoInteractions(integrationInstanceService, projectDeploymentService);
    }

    @ParameterizedTest
    @EnumSource(value = PlatformType.class, names = {
        "AUTOMATION", "EMBEDDED"
    })
    void testValidateRejectsASubflow(PlatformType type) {
        Job job = createFailedJob();

        job.setParentTaskExecutionId(9L);

        assertRejected(job, type, Reason.SUBFLOW_EXECUTION);
    }

    @ParameterizedTest
    @EnumSource(value = PlatformType.class, names = {
        "AUTOMATION", "EMBEDDED"
    })
    void testValidateRejectsARunStartedByAnAgent(PlatformType type) {
        AgentSubflowLink agentSubflowLink = new AgentSubflowLink(3L, "resume-id", null);

        Job job = createFailedJob();

        job.setMetadata(agentSubflowLink.toMetadata());

        assertRejected(job, type, Reason.SUBFLOW_EXECUTION);
    }

    @ParameterizedTest
    @EnumSource(value = PlatformType.class, names = {
        "AUTOMATION", "EMBEDDED"
    })
    void testValidateRejectsARunWhoseWorkflowDefinitionIsGone(PlatformType type) {
        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.empty());

        assertRejected(createFailedJob(), type, Reason.WORKFLOW_VERSION_UNAVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(value = PlatformType.class, names = {
        "AUTOMATION", "EMBEDDED"
    })
    void testValidateAcceptsAValidRun(PlatformType type) {
        assertAccepted(type);
    }

    @ParameterizedTest
    @EnumSource(value = PlatformType.class, names = {
        "AUTOMATION", "EMBEDDED"
    })
    void testValidateLoadsNoConnectionsForAWorkflowThatUsesNone(PlatformType type) {
        stubWorkflow("{\"name\": \"logger_1\", \"type\": \"logger/v1/info\"}");

        assertAccepted(type);

        verifyNoInteractions(connectionService);
    }

    @Test
    void testValidateRejectsADisabledIntegrationInstance() {
        integrationInstance.setEnabled(false);

        assertRejected(PlatformType.EMBEDDED, Reason.INSTANCE_DISABLED);
    }

    @Test
    void testValidateRejectsADisabledIntegrationInstanceConfiguration() {
        when(integrationInstanceConfigurationService.isIntegrationInstanceConfigurationEnabled(CONFIGURATION_ID))
            .thenReturn(false);

        assertRejected(PlatformType.EMBEDDED, Reason.INSTANCE_DISABLED);
    }

    @Test
    void testValidateReportsADisabledInstanceBeforeAMissingVersion() {
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());
        when(projectDeploymentWorkflowService.fetchDeployedProjectDeploymentWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());

        integrationInstance.setEnabled(false);
        projectDeployment.setEnabled(false);

        assertRejected(PlatformType.EMBEDDED, Reason.INSTANCE_DISABLED);
        assertRejected(PlatformType.AUTOMATION, Reason.INSTANCE_DISABLED);
    }

    @Test
    void testValidateReportsAMissingVersionBeforeAnInvalidConnection() {
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);
        stubDeploymentConnection("github_1");

        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());
        when(projectDeploymentWorkflowService.fetchDeployedProjectDeploymentWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());

        assertRejected(PlatformType.EMBEDDED, Reason.WORKFLOW_VERSION_UNAVAILABLE);
        assertRejected(PlatformType.AUTOMATION, Reason.WORKFLOW_VERSION_UNAVAILABLE);
    }

    @Test
    void testValidateRejectsAWorkflowMissingInTheConfiguration() {
        integrationInstanceConfigurationWorkflow.setWorkflowId("workflow-2");

        assertRejected(PlatformType.EMBEDDED, Reason.WORKFLOW_VERSION_UNAVAILABLE);
    }

    @Test
    void testValidateRejectsAMissingIntegrationInstanceWorkflow() {
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());

        assertRejected(PlatformType.EMBEDDED, Reason.WORKFLOW_VERSION_UNAVAILABLE);
    }

    @Test
    void testValidateRejectsAWorkflowDisabledInTheConfiguration() {
        integrationInstanceConfigurationWorkflow.setEnabled(false);

        assertRejected(PlatformType.EMBEDDED, Reason.WORKFLOW_DISABLED);
    }

    @Test
    void testValidateRejectsAWorkflowDisabledForTheConnectedUser() {
        integrationInstanceWorkflow.setEnabled(false);

        assertRejected(PlatformType.EMBEDDED, Reason.WORKFLOW_DISABLED);
    }

    @Test
    void testValidateRejectsAnInvalidIntegrationInstanceConnection() {
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);

        assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateRejectsAnInvalidIntegrationInstanceConnectionThatATaskDeclares() {
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);
        stubWorkflow("""
            {
                "name": "script_1", "type": "script/v1/javascript",
                "connections": {"slack": {"componentName": "slack", "componentVersion": 1}}
            }
            """);

        assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateIgnoresAnInvalidIntegrationInstanceConnectionThatNoTaskUses() {
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);
        stubWorkflow("{\"name\": \"github_1\", \"type\": \"github/v1/createIssue\"}");

        assertAccepted(PlatformType.EMBEDDED);
    }

    @Test
    void testValidateRejectsAnInvalidIntegrationRowConnection() {
        stubConfigurationConnection("github_1");
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);

        assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateRejectsAMissingIntegrationRowConnection() {
        stubConfigurationConnection("github_1");

        connections.remove(ROW_CONNECTION_ID);

        assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateLogsTheInvalidAndTheMissingConnections() {
        stubConfigurationConnection("github_1");
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);

        connections.remove(ROW_CONNECTION_ID);

        Logger logger = (Logger) LoggerFactory.getLogger(WorkflowExecutionRestartValidator.class);

        Level level = logger.getLevel();

        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);
        logger.setLevel(Level.INFO);

        try {
            assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
        } finally {
            logger.detachAppender(listAppender);
            logger.setLevel(level);
        }

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .containsExactly(
                "Workflow execution id=1 uses connections that cannot be used: invalid ids=[100], missing ids=[101]");
    }

    @Test
    void testValidateIgnoresAnInvalidRowConnectionThatTheInstanceConnectionOverrides() {
        stubConfigurationConnection("slack_1");
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);

        assertAccepted(PlatformType.EMBEDDED);
    }

    @Test
    void testValidateUsesTheRowInsteadOfTheInstanceForADeclaredConnection() {
        stubConfigurationConnection("script_1", "slack");
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);
        stubWorkflow("""
            {
                "name": "script_1", "type": "script/v1/javascript",
                "connections": {"slack": {"componentName": "slack", "componentVersion": 1}}
            }
            """);

        assertAccepted(PlatformType.EMBEDDED);

        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);

        assertRejected(PlatformType.EMBEDDED, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateRejectsADisabledProjectDeployment() {
        projectDeployment.setEnabled(false);

        assertRejected(PlatformType.AUTOMATION, Reason.INSTANCE_DISABLED);
    }

    @Test
    void testValidateRejectsAWorkflowThatIsNoLongerDeployed() {
        when(projectDeploymentWorkflowService.fetchDeployedProjectDeploymentWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.empty());

        assertRejected(PlatformType.AUTOMATION, Reason.WORKFLOW_VERSION_UNAVAILABLE);
    }

    @Test
    void testValidateRejectsADisabledProjectDeploymentWorkflow() {
        projectDeploymentWorkflow.setEnabled(false);

        assertRejected(PlatformType.AUTOMATION, Reason.WORKFLOW_DISABLED);
    }

    @Test
    void testValidateAcceptsAnOlderVersionThroughTheRowOfALaterOne() {
        projectDeploymentWorkflow.setWorkflowId("workflow-2");

        stubDeploymentConnection("github_1");

        assertAccepted(PlatformType.AUTOMATION);
    }

    @Test
    void testValidateIgnoresAnInvalidConnectionOfATaskThatOnlyTheLaterVersionHas() {
        projectDeploymentWorkflow.setWorkflowId("workflow-2");

        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);
        stubDeploymentConnection("github_2");

        assertAccepted(PlatformType.AUTOMATION);
    }

    @Test
    void testValidateRejectsAnInvalidAutomationRowConnection() {
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);
        stubDeploymentConnection("github_1");

        assertRejected(PlatformType.AUTOMATION, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateIgnoresAnInvalidConnectionOfADisabledTask() {
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);
        stubDeploymentConnection("github_1");
        stubWorkflow("{\"name\": \"github_1\", \"type\": \"github/v1/createIssue\", \"disabled\": true}");

        assertAccepted(PlatformType.AUTOMATION);
    }

    @ParameterizedTest
    @CsvSource({
        "false, true", "true, false"
    })
    @SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
    void testValidateIgnoresAnInvalidConnectionOfADisabledNestedTask(boolean loopDisabled, boolean taskDisabled) {
        stubConnection(ROW_CONNECTION_ID, CredentialStatus.INVALID);
        stubDeploymentConnection("github_1");
        stubWorkflow("""
            {
                "name": "loop_1", "type": "loop/v1", "disabled": %s,
                "parameters": {
                    "iteratee": [{"name": "github_1", "type": "github/v1/createIssue", "disabled": %s}]
                }
            }
            """.formatted(loopDisabled, taskDisabled));

        assertAccepted(PlatformType.AUTOMATION);
    }

    @Test
    void testValidateReadsTheInstanceOfAComponentOnceInCopyMode() {
        stubCopyMode();
        stubWorkflow("""
            {"name": "slack_1", "type": "slack/v1/sendMessage"},
            {"name": "slack_2", "type": "slack/v1/sendMessage"}
            """);

        assertAccepted(PlatformType.AUTOMATION);

        verify(integrationInstanceService).fetchIntegrationInstance(
            CONNECTED_USER_ID, "slack", Environment.PRODUCTION);
    }

    @Test
    void testValidateRejectsAnInvalidInstanceConnectionInCopyMode() {
        stubCopyMode();
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);

        when(
            integrationInstanceService.fetchIntegrationInstance(CONNECTED_USER_ID, "slack", Environment.PRODUCTION))
                .thenReturn(Optional.of(integrationInstance));

        assertRejected(PlatformType.AUTOMATION, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateRejectsAnInvalidInstanceConnectionOfANestedTaskInCopyMode() {
        stubCopyMode();
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);
        stubWorkflow("""
            {
                "name": "loop_1", "type": "loop/v1",
                "parameters": {"iteratee": [{"name": "slack_1", "type": "slack/v1/sendMessage"}]}
            }
            """);

        when(
            integrationInstanceService.fetchIntegrationInstance(CONNECTED_USER_ID, "slack", Environment.PRODUCTION))
                .thenReturn(Optional.of(integrationInstance));

        assertRejected(PlatformType.AUTOMATION, Reason.CONNECTION_INVALID);
    }

    @Test
    void testValidateAcceptsCopyModeWithoutAnInstanceForTheComponent() {
        stubCopyMode();

        assertAccepted(PlatformType.AUTOMATION);

        verify(integrationInstanceService).fetchIntegrationInstance(
            CONNECTED_USER_ID, "slack", Environment.PRODUCTION);
    }

    @Test
    void testValidateUsesTheRowInsteadOfTheInstanceInCopyMode() {
        stubCopyMode();
        stubDeploymentConnection("github_1");

        assertAccepted(PlatformType.AUTOMATION);

        verify(integrationInstanceService, never()).fetchIntegrationInstance(
            CONNECTED_USER_ID, "github", Environment.PRODUCTION);
    }

    @Test
    void testValidateNeverReadsTheInstanceInReferenceMode() {
        stubConnection(INSTANCE_CONNECTION_ID, CredentialStatus.INVALID);

        assertAccepted(PlatformType.AUTOMATION);

        verify(integrationInstanceService, never()).fetchIntegrationInstance(anyLong(), anyString(), any());
    }

    private void assertAccepted(PlatformType type) {
        assertThatCode(() -> validate(createFailedJob(), type)).doesNotThrowAnyException();
    }

    private void assertRejected(PlatformType type, Reason reason) {
        assertRejected(createFailedJob(), type, reason);
    }

    private void assertRejected(Job job, PlatformType type, Reason reason) {
        assertThatThrownBy(() -> validate(job, type))
            .isInstanceOfSatisfying(
                WorkflowExecutionRestartException.class,
                exception -> assertThat(exception.getReason())
                    .isEqualTo(reason));
    }

    private static Job createFailedJob() {
        Job job = new Job(JOB_ID);

        job.setStatus(Job.Status.FAILED);
        job.setWorkflowId(WORKFLOW_ID);

        return job;
    }

    private void stubAutomation() {
        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setId(PRINCIPAL_ID);

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

        when(projectDeploymentService.getProjectDeployment(PRINCIPAL_ID)).thenReturn(projectDeployment);
        when(projectDeploymentWorkflowService.fetchDeployedProjectDeploymentWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.of(projectDeploymentWorkflow));
    }

    private void stubConfigurationConnection(String workflowNodeName) {
        stubConfigurationConnection(workflowNodeName, workflowNodeName);
    }

    private void stubConfigurationConnection(String workflowNodeName, String workflowConnectionKey) {
        integrationInstanceConfigurationWorkflow.setConnections(
            List.of(
                new IntegrationInstanceConfigurationWorkflowConnection(
                    ROW_CONNECTION_ID, workflowConnectionKey, workflowNodeName)));
    }

    private void stubConnection(long connectionId, CredentialStatus credentialStatus) {
        Connection connection = new Connection();

        connection.setCredentialStatus(credentialStatus);
        connection.setId(connectionId);

        connections.put(connectionId, connection);
    }

    private void stubCopyMode() {
        when(connectedUserProjectService.containsProjectDeployment(PRINCIPAL_ID)).thenReturn(true);
    }

    private void stubDeploymentConnection(String workflowNodeName) {
        projectDeploymentWorkflow.setConnections(
            List.of(
                new ProjectDeploymentWorkflowConnection(ROW_CONNECTION_ID, workflowNodeName, workflowNodeName)));
    }

    private void stubIntegration() {
        Integration integration = new Integration();

        integration.setComponentName("slack");

        integrationInstance.setConnectedUserId(CONNECTED_USER_ID);
        integrationInstance.setConnectionId(INSTANCE_CONNECTION_ID);
        integrationInstance.setEnabled(true);
        integrationInstance.setId(PRINCIPAL_ID);
        integrationInstance.setIntegrationInstanceConfigurationId(CONFIGURATION_ID);

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setId(CONFIGURATION_WORKFLOW_ID);
        integrationInstanceConfigurationWorkflow.setWorkflowId(WORKFLOW_ID);

        integrationInstanceWorkflow.setEnabled(true);

        when(integrationInstanceConfigurationService.isIntegrationInstanceConfigurationEnabled(CONFIGURATION_ID))
            .thenReturn(true);
        when(
            integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflows(
                CONFIGURATION_ID))
                    .thenReturn(List.of(integrationInstanceConfigurationWorkflow));
        when(integrationInstanceService.getIntegrationInstance(PRINCIPAL_ID)).thenReturn(integrationInstance);
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(PRINCIPAL_ID, WORKFLOW_ID))
            .thenReturn(Optional.of(integrationInstanceWorkflow));
        when(integrationService.getIntegrationInstanceIntegration(PRINCIPAL_ID)).thenReturn(integration);
    }

    private void stubWorkflow(String tasks) {
        Workflow workflow = new Workflow(
            WORKFLOW_ID, "{\"label\": \"Workflow\", \"tasks\": [" + tasks + "]}", Workflow.Format.JSON);

        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.of(workflow));
    }

    private void validate(Job job, PlatformType type) {
        workflowExecutionRestartValidator.validate(
            new ConnectedUserJob(job, CONNECTED_USER_ID, PRINCIPAL_ID, type));
    }
}
