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

package com.bytechef.automation.knowledgebase.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.platform.constant.PlatformType;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AutomationKnowledgeBaseWorkspaceResolverTest {

    private final ProjectService projectService = mock(ProjectService.class);

    private final AutomationKnowledgeBaseWorkspaceResolver automationKnowledgeBaseWorkspaceResolver =
        new AutomationKnowledgeBaseWorkspaceResolver(projectService);

    @Test
    void testResolveByWorkflowIdReturnsTheProjectWorkspace() {
        Project project = new Project();

        project.setWorkspaceId(7L);

        when(projectService.fetchWorkflowProject("workflow-1")).thenReturn(Optional.of(project));

        assertThat(automationKnowledgeBaseWorkspaceResolver.resolveByWorkflowId("workflow-1"))
            .isEqualTo(OptionalLong.of(7L));
    }

    @Test
    void testResolveByWorkflowIdIsEmptyWithoutAProject() {
        when(projectService.fetchWorkflowProject("workflow-1")).thenReturn(Optional.empty());

        assertThat(automationKnowledgeBaseWorkspaceResolver.resolveByWorkflowId("workflow-1")).isEmpty();
    }

    @Test
    void testResolveByJobPrincipalIdReturnsTheDeploymentProjectWorkspace() {
        Project project = new Project();

        project.setWorkspaceId(8L);

        when(projectService.getProjectDeploymentProject(1051L)).thenReturn(project);

        assertThat(automationKnowledgeBaseWorkspaceResolver.resolveByJobPrincipalId(1051L, PlatformType.AUTOMATION))
            .isEqualTo(OptionalLong.of(8L));
    }

    @Test
    void testResolveByJobPrincipalIdIsEmptyForEmbedded() {
        assertThat(automationKnowledgeBaseWorkspaceResolver.resolveByJobPrincipalId(1051L, PlatformType.EMBEDDED))
            .isEmpty();

        verifyNoInteractions(projectService);
    }
}
