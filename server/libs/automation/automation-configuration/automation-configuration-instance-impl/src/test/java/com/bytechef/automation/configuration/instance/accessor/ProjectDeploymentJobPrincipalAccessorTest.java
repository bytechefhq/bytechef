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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class ProjectDeploymentJobPrincipalAccessorTest {

    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private ProjectWorkflowService projectWorkflowService;

    @BeforeEach
    void beforeEach() {
        projectDeploymentWorkflowService = mock(ProjectDeploymentWorkflowService.class);
        projectWorkflowService = mock(ProjectWorkflowService.class);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setInputs(Map.of("channel", "general"));

        when(projectWorkflowService.getProjectWorkflowWorkflowId(5L, "uuid")).thenReturn("workflow");
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(5L, "workflow"))
            .thenReturn(projectDeploymentWorkflow);
    }

    @Test
    void testGetInputMapAddsTheDeploymentVariables() {
        WorkflowVariablesResolver workflowVariablesResolver = mock(WorkflowVariablesResolver.class);

        when(workflowVariablesResolver.resolveForJobPrincipal(5L, PlatformType.AUTOMATION))
            .thenReturn(Map.of("CHANNEL", "alerts"));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("workflowVariablesResolver", workflowVariablesResolver);

        ProjectDeploymentJobPrincipalAccessor projectDeploymentJobPrincipalAccessor = createAccessor(beanFactory);

        assertThat(Map.<String, Object>copyOf(projectDeploymentJobPrincipalAccessor.getInputMap(5L, "uuid")))
            .containsEntry("channel", "general")
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("CHANNEL", "alerts"));
    }

    @Test
    void testGetInputMapWithoutAResolverReturnsTheStoredInputs() {
        ProjectDeploymentJobPrincipalAccessor projectDeploymentJobPrincipalAccessor =
            createAccessor(new StaticListableBeanFactory());

        assertThat(Map.<String, Object>copyOf(projectDeploymentJobPrincipalAccessor.getInputMap(5L, "uuid")))
            .containsExactly(Map.entry("channel", "general"));
    }

    private ProjectDeploymentJobPrincipalAccessor createAccessor(StaticListableBeanFactory beanFactory) {
        return new ProjectDeploymentJobPrincipalAccessor(
            mock(ProjectDeploymentService.class), projectDeploymentWorkflowService, mock(ProjectService.class),
            projectWorkflowService, beanFactory.getBeanProvider(WorkflowVariablesResolver.class));
    }
}
