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

package com.bytechef.automation.configuration.tool;

import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.WORKSPACE_ID;
import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.stubProjectWorkspace;
import static com.bytechef.automation.configuration.tool.DeleteProjectDeploymentToolCallbackTest.toolContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ProjectDeploymentLineage;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter.PromotedDependencies;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class PromoteWorkflowToolCallbackTest {

    private static final UUID LINEAGE_UUID = UUID.fromString("6f1c2d3e-4a5b-4c6d-8e7f-8091a2b3c4d5");

    private static final String ENABLE_INPUT =
        "{\"projectId\":42,\"projectVersion\":3,\"targetEnvironment\":\"PRODUCTION\",\"enable\":true}";

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectFacade projectFacade = mock(ProjectFacade.class);
    private final PromoteWorkflowToolCallback callback = new PromoteWorkflowToolCallback(
        projectDeploymentFacade, projectFacade);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void beforeEach() {
        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, null, Environment.PRODUCTION))
            .thenReturn(new ProjectDeploymentLineage(null, null));
    }

    @Test
    void testAnApiKeyCannotPromoteToAnotherEnvironment() {
        authenticateApiKey(Environment.STAGING);
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");

        verify(projectDeploymentFacade, never()).deployProject(42L, 3, Environment.PRODUCTION, null, null, null);
    }

    @Test
    void testAnApiKeyPromotesToItsOwnEnvironment() {
        authenticateApiKey(Environment.PRODUCTION);
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testRefusesANewDeploymentThatLoosensTheApprovalsOfAnAgent() {
        ProjectDeploymentDependencyPromoter dependencyPromoter = mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 3))
            .thenReturn(Optional.of("Locked"));

        PromoteWorkflowToolCallback promotingCallback = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, dependencyPromoter);

        assertThat(promotingCallback.call(ENABLE_INPUT)).isEqualTo("{\"error\":\"Locked\"}");

        verify(projectDeploymentFacade, never()).deployProject(anyLong(), anyInt(), any(), any(), any(), any());
        verifyNoInteractions(dependencyPromoter);
    }

    @Test
    void testRefusesAnUpgradeThatLoosensTheApprovalsOfAnAgent() {
        ProjectDeploymentDependencyPromoter dependencyPromoter = mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, null, Environment.PRODUCTION))
            .thenReturn(new ProjectDeploymentLineage(LINEAGE_UUID, 77L));
        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, 77L, 3)).thenReturn(Optional.of("Locked"));

        PromoteWorkflowToolCallback promotingCallback = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, dependencyPromoter);

        assertThat(promotingCallback.call(ENABLE_INPUT)).isEqualTo("{\"error\":\"Locked\"}");

        verify(projectDeploymentFacade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
        verifyNoInteractions(dependencyPromoter);
    }

    @Test
    void testRefusesToEnableAnExistingDeploymentThatLoosensTheApprovalsOfAnAgent() {
        stubLinkedTarget(3, false);

        when(projectDeploymentFacade.fetchAgentApprovalLockReason(42L, Environment.PRODUCTION, 3))
            .thenReturn(Optional.of("Locked"));

        assertThat(callback.call(ENABLE_INPUT)).isEqualTo("{\"error\":\"Locked\"}");

        verify(projectDeploymentFacade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());
        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());
    }

    @Test
    void testEnablesADeploymentWithAReadyWorkflow() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade).enableProjectDeployment(99L, true);

        assertThat(result).isEqualTo(
            "{\"projectDeploymentId\":99,\"projectId\":42,\"projectVersion\":3,\"environment\":\"PRODUCTION\"," +
                "\"upgraded\":false,\"enabled\":true,\"workflows\":[" +
                "{\"workflow\":\"Daily report\",\"enabled\":true,\"missing\":[]}]}");
    }

    @Test
    void testDeploymentStaysDisabledWhenNoWorkflowIsReady() {
        stubDeployProject(DeployedWorkflow.of("Support agent", List.of("slack connection of slack_1")));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result)
            .contains("\"environment\":\"PRODUCTION\",\"upgraded\":false,\"enabled\":false")
            .contains("slack connection of slack_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", ",\"enable\":false"
    })
    void testDeploymentStaysDisabledWhenEnablingWasNotAskedFor(String enable) {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"targetEnvironment\":\"PRODUCTION\"" + enable + "}");

        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result).contains("\"environment\":\"PRODUCTION\",\"upgraded\":false,\"enabled\":false");
    }

    @Test
    void testReportsTheCreatedDeploymentWhenEnablingFails() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(new IllegalArgumentException("Webhook rejected by GitHub"))
            .when(projectDeploymentFacade)
            .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"environment\":\"PRODUCTION\",\"upgraded\":false,\"enabled\":false")
            .contains("\"enableError\":\"Webhook rejected by GitHub\"");
    }

    @Test
    void testReportsTheMessageOfAProviderWhenEnablingFails() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(new ProviderException(401, "Bad credentials"))
            .when(projectDeploymentFacade)
            .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"enabled\":false,\"enableError\":\"Bad credentials\"");
    }

    @Test
    void testReportsTheCauseOfATriggerThatCouldNotBeEnabled() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        doThrow(
            new ExecutionException(
                new ProviderException(422, "Webhook limit reached"), ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED))
                    .when(projectDeploymentFacade)
                    .enableProjectDeployment(99L, true);

        String result = callback.call(ENABLE_INPUT);

        assertThat(result)
            .contains("\"projectDeploymentId\":99")
            .contains("\"enabled\":false,\"enableError\":\"Webhook limit reached\"");
    }

    @Test
    void testRefusesAProjectOfAnotherWorkspace() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));
        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID + 1);

        String result = callback.call(ENABLE_INPUT, toolContext());

        assertThat(result).isEqualTo("{\"error\":\"Project 42 not found in the current workspace\"}");

        verify(projectDeploymentFacade, never()).deployProject(42L, 3, Environment.PRODUCTION, null, null, null);
    }

    @Test
    void testPromotesAProjectOfTheCurrentWorkspace() {
        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));
        stubProjectWorkspace(projectFacade, 42L, WORKSPACE_ID);

        String result = callback.call(ENABLE_INPUT, toolContext());

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testSurfacesAFailureToDeploy() {
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null, null))
            .thenThrow(new IllegalArgumentException("Project 42 has no workflows in version 3"));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).isEqualTo("{\"error\":\"Project 42 has no workflows in version 3\"}");
    }

    @Test
    void testCreatesADeploymentLinkedToTheProjectsOtherDeployments() {
        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, null, Environment.PRODUCTION))
            .thenReturn(new ProjectDeploymentLineage(LINEAGE_UUID, null));
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null, LINEAGE_UUID))
            .thenReturn(new DeployedProject(99L, List.of(DeployedWorkflow.of("Daily report", List.of()))));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("\"projectDeploymentId\":99", "\"upgraded\":false");
    }

    @Test
    void testUpgradesTheLinkedDeploymentInTheTargetEnvironment() {
        stubLinkedTarget(2, true);

        when(projectDeploymentFacade.changeProjectDeploymentVersion(77L, 3))
            .thenReturn(List.of(new AddedWorkflow("workflow-2", "Weekly report", List.of())));

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade, never()).deployProject(
            anyLong(), anyInt(), any(), any(), any(), any());
        verify(projectDeploymentFacade).enableProjectDeploymentWorkflow(77L, "workflow-2", true);
        verify(projectDeploymentFacade, never()).enableProjectDeployment(anyLong(), anyBoolean());

        assertThat(result).isEqualTo(
            "{\"projectDeploymentId\":77,\"projectId\":42,\"projectVersion\":3,\"environment\":\"PRODUCTION\"," +
                "\"upgraded\":true,\"enabled\":true,\"addedWorkflows\":[" +
                "{\"workflowId\":\"workflow-2\",\"workflow\":\"Weekly report\",\"enabled\":true,\"missing\":[]}]}");
    }

    @Test
    void testPromotesTheDataTablesAndKnowledgeBasesOfTheVersionBeforeDeployingIt() {
        ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter =
            mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentDependencyPromoter.promoteDependencies(42L, 3, Environment.PRODUCTION))
            .thenReturn(
                new PromotedDependencies(
                    List.of("DATA_TABLE:11"), List.of("Data table \"orders\": rows are not promoted")));

        stubDeployProject(DeployedWorkflow.of("Daily report", List.of()));

        String result = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, projectDeploymentDependencyPromoter).call(ENABLE_INPUT);

        InOrder inOrder = inOrder(projectDeploymentDependencyPromoter, projectDeploymentFacade);

        inOrder.verify(projectDeploymentDependencyPromoter)
            .promoteDependencies(42L, 3, Environment.PRODUCTION);
        inOrder.verify(projectDeploymentFacade)
            .deployProject(42L, 3, Environment.PRODUCTION, null, null, null);

        assertThat(result)
            .contains("\"promotedDependencies\":[\"DATA_TABLE:11\"]")
            .contains("\"warnings\":[\"Data table \\\"orders\\\": rows are not promoted\"]");
    }

    @Test
    void testUpgradeReportsThePromotedDependencies() {
        ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter =
            mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentDependencyPromoter.promoteDependencies(42L, 3, Environment.PRODUCTION))
            .thenReturn(new PromotedDependencies(List.of("KNOWLEDGE_BASE:21"), List.of()));

        stubLinkedTarget(3, true);

        String result = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, projectDeploymentDependencyPromoter).call(ENABLE_INPUT);

        assertThat(result).contains("\"upgraded\":true")
            .contains("\"promotedDependencies\":[\"KNOWLEDGE_BASE:21\"]");
    }

    @Test
    void testDeploysNothingWhenTheUserCannotPromoteADependency() {
        ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter =
            mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentDependencyPromoter.promoteDependencies(42L, 3, Environment.PRODUCTION))
            .thenThrow(new AccessDeniedException("Access Denied"));

        String result = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, projectDeploymentDependencyPromoter).call(ENABLE_INPUT);

        assertThat(result)
            .contains("You cannot promote the data tables or knowledge bases this version uses to PRODUCTION");

        verify(projectDeploymentFacade, never()).deployProject(anyLong(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void testDeploysNothingWhenADependencyCannotBePromoted() {
        ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter =
            mock(ProjectDeploymentDependencyPromoter.class);

        when(projectDeploymentDependencyPromoter.promoteDependencies(42L, 3, Environment.PRODUCTION))
            .thenThrow(
                new ConfigurationException(
                    "Data table 'orders' has no columns", ProjectDeploymentErrorType.INVALID_PROJECT_VERSION));

        String result = new PromoteWorkflowToolCallback(
            projectDeploymentFacade, projectFacade, projectDeploymentDependencyPromoter).call(ENABLE_INPUT);

        assertThat(result).contains("Data table 'orders' has no columns");

        verify(projectDeploymentFacade, never()).deployProject(anyLong(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void testUpgradeEnablesADisabledDeploymentWhenAsked() {
        stubLinkedTarget(2, false);

        when(projectDeploymentFacade.changeProjectDeploymentVersion(77L, 3)).thenReturn(List.of());

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade).enableProjectDeployment(77L, true);

        assertThat(result).contains("\"upgraded\":true,\"enabled\":true");
    }

    @Test
    void testUpgradeToTheVersionAlreadyDeployedChangesNothing() {
        stubLinkedTarget(3, true);

        String result = callback.call(ENABLE_INPUT);

        verify(projectDeploymentFacade, never()).changeProjectDeploymentVersion(anyLong(), anyInt());

        assertThat(result).contains("\"projectDeploymentId\":77", "\"upgraded\":true");
    }

    @Test
    void testPassesTheChosenDeploymentToTheLineageLookup() {
        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, 5L, Environment.PRODUCTION))
            .thenReturn(new ProjectDeploymentLineage(LINEAGE_UUID, null));
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null, LINEAGE_UUID))
            .thenReturn(new DeployedProject(99L, List.of(DeployedWorkflow.of("Daily report", List.of()))));

        String result = callback.call(
            "{\"projectId\":42,\"projectVersion\":3,\"targetEnvironment\":\"PRODUCTION\",\"projectDeploymentId\":5}");

        assertThat(result).contains("\"projectDeploymentId\":99");
    }

    @Test
    void testSurfacesDeploymentsThatAreNotLinked() {
        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, null, Environment.PRODUCTION))
            .thenThrow(
                new ConfigurationException(
                    "Project id=42 has deployments that are not linked to each other",
                    ProjectDeploymentErrorType.AMBIGUOUS_DEPLOYMENT_LINEAGE));

        String result = callback.call(ENABLE_INPUT);

        assertThat(result).contains("has deployments that are not linked to each other");

        verify(projectDeploymentFacade, never()).deployProject(
            anyLong(), anyInt(), any(), any(), any(), any());
    }

    private static void authenticateApiKey(Environment environment) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, 10L));
    }

    private void stubLinkedTarget(int projectVersion, boolean enabled) {
        when(projectDeploymentFacade.resolveProjectDeploymentLineage(42L, null, Environment.PRODUCTION))
            .thenReturn(new ProjectDeploymentLineage(LINEAGE_UUID, 77L));
        when(projectDeploymentFacade.getProjectDeployment(77L))
            .thenReturn(
                ProjectDeploymentDTO.builder()
                    .enabled(enabled)
                    .environment(Environment.PRODUCTION)
                    .id(77L)
                    .projectId(42L)
                    .projectVersion(projectVersion)
                    .build());
    }

    private void stubDeployProject(DeployedWorkflow deployedWorkflow) {
        when(projectDeploymentFacade.deployProject(42L, 3, Environment.PRODUCTION, null, null, null))
            .thenReturn(new DeployedProject(99L, List.of(deployedWorkflow)));
    }
}
