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

package com.bytechef.automation.configuration.teardown;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ProjectDeploymentTenantTeardownContributorTest {

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectDeploymentTenantTeardownContributor projectDeploymentTenantTeardownContributor =
        new ProjectDeploymentTenantTeardownContributor(projectDeploymentFacade, projectDeploymentService);

    @Test
    void testTearDownKeepsADeploymentEnabledUntilItsTriggersAreDisabled() {
        List<ProjectDeployment> projectDeployments = List.of(
            projectDeployment(1L, true), projectDeployment(2L, false), projectDeployment(3L, true),
            projectDeployment(4L, true));

        when(projectDeploymentService.getProjectDeployments()).thenReturn(projectDeployments);
        when(projectDeploymentFacade.disableProjectDeploymentTriggers(1L)).thenReturn(List.of("trigger failed"));
        when(projectDeploymentFacade.disableProjectDeploymentTriggers(3L))
            .thenThrow(new IllegalStateException("not found"));
        when(projectDeploymentFacade.disableProjectDeploymentTriggers(4L)).thenReturn(List.of());

        assertThat(projectDeploymentTenantTeardownContributor.tearDown()).containsExactly(
            "project deployment 1, trigger failed", "project deployment 3: not found");

        verify(projectDeploymentFacade, never()).disableProjectDeploymentTriggers(2L);
        verify(projectDeploymentService, never()).updateEnabled(eq(1L), anyBoolean());
        verify(projectDeploymentService, never()).updateEnabled(eq(3L), anyBoolean());
        verify(projectDeploymentService).updateEnabled(4L, false);
    }

    private static ProjectDeployment projectDeployment(long id, boolean enabled) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnabled(enabled);
        projectDeployment.setId(id);

        return projectDeployment;
    }
}
