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

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A new deployment as the deployment tools report it to the model.
 *
 * @author Ivica Cardic
 */
public record DeploymentOutput(
    long projectDeploymentId, long projectId, int projectVersion, String environment, boolean enabled,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String enableError, List<DeployedWorkflow> workflows) {

    public DeploymentOutput {
        workflows = List.copyOf(workflows);
    }
}
