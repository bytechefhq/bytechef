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

package com.bytechef.automation.configuration.instance.accessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class ProjectDeploymentJobPrincipalAccessorTest {

    private static final long CONNECTED_USER_PROJECT_DEPLOYMENT_ID = 2;
    private static final long PROJECT_DEPLOYMENT_ID = 1;
    private static final String WORKFLOW_UUID = "workflowUuid";

    @Mock
    private ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;

    @Mock
    private ObjectProvider<ConnectedUserProjectDeploymentResolver> connectedUserProjectDeploymentResolverProvider;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowVariablesResolver workflowVariablesResolver;

    @Mock
    private ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider;

    @BeforeEach
    void beforeEach() {
        lenient().when(connectedUserProjectDeploymentResolverProvider.getIfAvailable())
            .thenReturn(connectedUserProjectDeploymentResolver);
        lenient()
            .when(
                connectedUserProjectDeploymentResolver.isConnectedUserProjectDeployment(
                    CONNECTED_USER_PROJECT_DEPLOYMENT_ID))
            .thenReturn(true);
        lenient().when(projectDeploymentService.isProjectDeploymentEnabled(anyLong()))
            .thenReturn(true);
        lenient().when(projectDeploymentWorkflowService.isProjectDeploymentWorkflowEnabled(anyLong(), any()))
            .thenReturn(true);
    }

    @Test
    void testIsWorkflowEnabledWhenBothPartsAreEnabled() {
        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, true);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isTrue();
        assertThat(accessor.isWorkflowEnabled(CONNECTED_USER_PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isTrue();

        verifyNoInteractions(connectedUserProjectDeploymentResolver);
    }

    @Test
    void testIsWorkflowEnabledKeepsConnectedUserWorkflowsWhenAutomationIsDisabled() {
        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(false, true);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isFalse();
        assertThat(accessor.isWorkflowEnabled(CONNECTED_USER_PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isTrue();
    }

    @Test
    void testIsWorkflowEnabledStopsConnectedUserWorkflowsWhenEmbeddedIsDisabled() {
        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, false);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isTrue();
        assertThat(accessor.isWorkflowEnabled(CONNECTED_USER_PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isFalse();
    }

    @Test
    void testIsWorkflowEnabledIsFalseWhenDeploymentIsDisabled() {
        when(projectDeploymentService.isProjectDeploymentEnabled(anyLong())).thenReturn(false);

        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, true);
        ProjectDeploymentJobPrincipalAccessor embeddedAccessor = createAccessor(false, true);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isFalse();
        assertThat(embeddedAccessor.isWorkflowEnabled(CONNECTED_USER_PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isFalse();
    }

    @Test
    void testIsWorkflowEnabledIsFalseWhenDeploymentWorkflowIsDisabled() {
        when(projectDeploymentWorkflowService.isProjectDeploymentWorkflowEnabled(anyLong(), any())).thenReturn(false);

        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, true);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isFalse();
    }

    @Test
    void testIsWorkflowEnabledTreatsDeploymentsAsAutomationWithoutResolver() {
        lenient().when(connectedUserProjectDeploymentResolverProvider.getIfAvailable())
            .thenReturn(null);

        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, false);

        assertThat(accessor.isWorkflowEnabled(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)).isTrue();

        verify(projectDeploymentService).isProjectDeploymentEnabled(PROJECT_DEPLOYMENT_ID);
    }

    @Test
    void testGetInputMapAddsTheDeploymentVariables() {
        mockProjectDeploymentWorkflowInputs();

        when(workflowVariablesResolverObjectProvider.getIfAvailable()).thenReturn(workflowVariablesResolver);
        when(workflowVariablesResolver.resolveForJobPrincipal(PROJECT_DEPLOYMENT_ID, PlatformType.AUTOMATION))
            .thenReturn(Map.of("CHANNEL", "alerts"));

        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, true);

        assertThat(Map.<String, Object>copyOf(accessor.getInputMap(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)))
            .containsEntry("channel", "general")
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("CHANNEL", "alerts"));
    }

    @Test
    void testGetInputMapWithoutAResolverReturnsTheStoredInputs() {
        mockProjectDeploymentWorkflowInputs();

        ProjectDeploymentJobPrincipalAccessor accessor = createAccessor(true, true);

        assertThat(Map.<String, Object>copyOf(accessor.getInputMap(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID)))
            .containsExactly(Map.entry("channel", "general"));
    }

    private void mockProjectDeploymentWorkflowInputs() {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setInputs(Map.of("channel", "general"));

        when(projectWorkflowService.getProjectWorkflowWorkflowId(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn("workflow");
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, "workflow"))
            .thenReturn(projectDeploymentWorkflow);
    }

    private ProjectDeploymentJobPrincipalAccessor createAccessor(boolean automationEnabled, boolean embeddedEnabled) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        automation.setEnabled(automationEnabled);
        embedded.setEnabled(embeddedEnabled);

        return new ProjectDeploymentJobPrincipalAccessor(
            applicationProperties, connectedUserProjectDeploymentResolverProvider, projectDeploymentService,
            projectDeploymentWorkflowService, projectService, projectWorkflowService,
            workflowVariablesResolverObjectProvider);
    }
}
