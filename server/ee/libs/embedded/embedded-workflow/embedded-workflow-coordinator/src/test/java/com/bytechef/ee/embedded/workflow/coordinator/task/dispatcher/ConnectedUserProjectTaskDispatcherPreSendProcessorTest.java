/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.coordinator.task.dispatcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class ConnectedUserProjectTaskDispatcherPreSendProcessorTest {

    private static final long CONNECTED_USER_ID = 5L;
    private static final long INSTANCE_CONNECTION_ID = 88L;
    private static final long JOB_ID = 1L;
    private static final long PROJECT_DEPLOYMENT_ID = 10L;
    private static final long ROW_CONNECTION_ID = 77L;
    private static final String WORKFLOW_ID = "workflow1";

    @Mock
    private ConnectedUserProjectService connectedUserProjectService;

    @Mock
    private EnvironmentService environmentService;

    @Mock
    private IntegrationInstanceService integrationInstanceService;

    @Mock
    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;

    @Mock
    private JobService jobService;

    @Mock
    private PrincipalJobService principalJobService;

    @InjectMocks
    private ConnectedUserProjectTaskDispatcherPreSendProcessor processor;

    @Mock
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @BeforeEach
    void beforeEach() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(JOB_ID);
        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(principalJobService.getJobPrincipalId(JOB_ID, PlatformType.AUTOMATION)).thenReturn(PROJECT_DEPLOYMENT_ID);

        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);

        long environmentId = Environment.PRODUCTION.ordinal();

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getEnvironmentId(PROJECT_DEPLOYMENT_ID)).thenReturn(environmentId);
        when(environmentService.getEnvironment(environmentId)).thenReturn(Environment.PRODUCTION);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(projectDeploymentWorkflow.getId()).thenReturn(20L);
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
            .thenReturn(projectDeploymentWorkflow);

        IntegrationInstance integrationInstance = mock(IntegrationInstance.class);

        when(integrationInstance.getConnectionId()).thenReturn(INSTANCE_CONNECTION_ID);
        when(connectedUserProjectService.fetchConnectedUserId(PROJECT_DEPLOYMENT_ID))
            .thenReturn(Optional.of(CONNECTED_USER_ID));
        when(integrationInstanceService.fetchIntegrationInstance(CONNECTED_USER_ID, "slack", Environment.PRODUCTION))
            .thenReturn(Optional.of(integrationInstance));
    }

    @Test
    void testProcessUsesTheConnectionOfTheDeployment() {
        when(
            projectDeploymentWorkflowService.getProjectDeploymentWorkflowConnections(
                PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, "slack_1"))
                    .thenReturn(
                        List.of(new ProjectDeploymentWorkflowConnection(ROW_CONNECTION_ID, "slack", "slack_1")));

        TaskExecution taskExecution = processor.process(createTaskExecution("slack_1", "slack/v1/sendMessage"));

        assertConnectionIds(taskExecution, Map.of("slack", ROW_CONNECTION_ID));

        verifyNoInteractions(integrationInstanceService);
    }

    @Test
    void testProcessFallsBackToTheConnectionOfTheIntegrationInstance() {
        TaskExecution taskExecution = processor.process(createTaskExecution("slack_1", "slack/v1/sendMessage"));

        assertConnectionIds(taskExecution, Map.of("slack_1", INSTANCE_CONNECTION_ID));
    }

    @Test
    void testProcessSetsNoConnectionWithoutAnIntegrationInstanceOfTheComponent() {
        TaskExecution taskExecution = processor.process(createTaskExecution("github_1", "github/v1/createIssue"));

        Map<String, ?> metadata = taskExecution.getMetadata();

        assertThat(metadata.containsKey(MetadataConstants.CONNECTION_IDS)).isFalse();
    }

    private static void assertConnectionIds(TaskExecution taskExecution, Map<String, Long> connectionIds) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS)).isEqualTo(connectionIds);
    }

    private static TaskExecution createTaskExecution(String taskName, String taskType) {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(taskName);
        when(workflowTask.getType()).thenReturn(taskType);

        return TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();
    }
}
