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

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Disables the tenant's project deployments, including those behind embedded trigger subscriptions. A deployment stays
 * enabled while one of its triggers cannot be disabled, which is how the next teardown finds it again.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnMultiTenant
public class ProjectDeploymentTenantTeardownContributor implements TenantTeardownContributor {

    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectDeploymentService projectDeploymentService;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentTenantTeardownContributor(
        ProjectDeploymentFacade projectDeploymentFacade, ProjectDeploymentService projectDeploymentService) {

        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectDeploymentService = projectDeploymentService;
    }

    @Override
    public List<String> tearDown() {
        List<String> failures = new ArrayList<>();

        for (ProjectDeployment projectDeployment : projectDeploymentService.getProjectDeployments()) {
            if (!projectDeployment.isEnabled()) {
                continue;
            }

            long projectDeploymentId = Objects.requireNonNull(projectDeployment.getId(), "id");

            try {
                List<String> triggerFailures = projectDeploymentFacade.disableProjectDeploymentTriggers(
                    projectDeploymentId);

                if (triggerFailures.isEmpty()) {
                    projectDeploymentService.updateEnabled(projectDeploymentId, false);
                }

                for (String triggerFailure : triggerFailures) {
                    failures.add("project deployment " + projectDeploymentId + ", " + triggerFailure);
                }
            } catch (RuntimeException runtimeException) {
                failures.add("project deployment " + projectDeploymentId + ": " + runtimeException.getMessage());
            }
        }

        return failures;
    }
}
