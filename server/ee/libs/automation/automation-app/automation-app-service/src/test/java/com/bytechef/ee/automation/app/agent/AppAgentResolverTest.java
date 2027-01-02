/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppAgentResolverTest {

    private static final long PROJECT_DEPLOYMENT_ID = 11L;
    private static final long PROJECT_ID = 3L;
    private static final UUID PROJECT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000001");
    private static final String UNAVAILABLE_MESSAGE =
        "Agent 'helper' is unavailable: its deployment is gone, is switched off or no longer runs this agent";
    private static final String WORKFLOW_ID = "workflow-1";
    private static final String WORKFLOW_UUID = "0b0f3a3e-0000-4000-8000-000000000002";
    private static final long WORKSPACE_ID = 1L;

    @Mock
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    private AppAgentResolver appAgentResolver;

    @BeforeEach
    void beforeEach() {
        appAgentResolver = new AppAgentResolverImpl(
            appCallableWorkflowResolver, projectService, projectWorkflowService);

        CallableWorkflow callableWorkflow = new CallableWorkflow(
            WORKFLOW_ID, "newWorkflowCall_1", "Order helper", null, null, null, Map.of("region", "eu"));

        lenient()
            .when(
                appCallableWorkflowResolver.resolve(
                    WORKSPACE_ID, Environment.PRODUCTION, PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.of(callableWorkflow));

        stubProjectWorkflow(ProjectWorkflowType.AI_AGENT);
        stubProject(PROJECT_UUID);
    }

    @Test
    void testGetAgent() {
        ResolvedAgent resolvedAgent = appAgentResolver.getAgent(
            WORKSPACE_ID, Environment.PRODUCTION, newAgentReach(PROJECT_DEPLOYMENT_ID));

        assertThat(resolvedAgent).isEqualTo(
            new ResolvedAgent(
                PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, "newWorkflowCall_1", "Order helper", Map.of("region", "eu")));
    }

    @Test
    void testNoDeployment() {
        assertUnavailable(
            newAgentReach(null),
            "Agent 'helper' is unavailable: no Development deployment of the project is chosen");

        verifyNoInteractions(appCallableWorkflowResolver);
    }

    @Test
    void testUnavailableDeployment() {
        assertUnavailable(newAgentReach(12L), UNAVAILABLE_MESSAGE);
        assertThat(resolve(12L)).isEmpty();
    }

    @Test
    void testNormalWorkflowIsNotAnAgent() {
        stubProjectWorkflow(ProjectWorkflowType.WORKFLOW);

        assertUnavailable(newAgentReach(PROJECT_DEPLOYMENT_ID), UNAVAILABLE_MESSAGE);
        assertThat(resolve(PROJECT_DEPLOYMENT_ID)).isEmpty();
    }

    @Test
    void testDeploymentOfAnotherProject() {
        stubProject(UUID.fromString("0b0f3a3e-0000-4000-8000-000000000009"));

        assertUnavailable(newAgentReach(PROJECT_DEPLOYMENT_ID), UNAVAILABLE_MESSAGE);
        assertThat(resolve(PROJECT_DEPLOYMENT_ID)).isEmpty();
    }

    private void assertUnavailable(AgentReach agentReach, String message) {
        assertThatThrownBy(() -> appAgentResolver.getAgent(WORKSPACE_ID, Environment.PRODUCTION, agentReach))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .extracting("errorKey")
            .isEqualTo(AppErrorType.APP_AGENT_UNAVAILABLE.getErrorKey());
    }

    private static AgentReach newAgentReach(Long projectDeploymentId) {
        return new AgentReach(5L, "helper", newNeed(), projectDeploymentId);
    }

    private static AgentNeed newNeed() {
        return new AgentNeed(PROJECT_UUID, WORKFLOW_UUID, "Old title");
    }

    private Optional<ResolvedAgent> resolve(long projectDeploymentId) {
        return appAgentResolver.resolve(WORKSPACE_ID, Environment.PRODUCTION, projectDeploymentId, newNeed());
    }

    private void stubProject(UUID projectUuid) {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setUuid(String.valueOf(projectUuid));

        lenient().when(projectService.fetchProject(PROJECT_ID))
            .thenReturn(Optional.of(project));
    }

    private void stubProjectWorkflow(ProjectWorkflowType type) {
        lenient().when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(
                Optional.of(new ProjectWorkflow(PROJECT_ID, 1, WORKFLOW_ID, UUID.fromString(WORKFLOW_UUID), type)));
    }
}
