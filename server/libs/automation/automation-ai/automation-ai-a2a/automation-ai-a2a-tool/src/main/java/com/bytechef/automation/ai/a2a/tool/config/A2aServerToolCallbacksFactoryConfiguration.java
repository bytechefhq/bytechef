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

package com.bytechef.automation.ai.a2a.tool.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactory;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class A2aServerToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean({
        A2aProjectFacade.class, A2aProjectWorkflowFacade.class, A2aServerFacade.class, ProjectDeploymentService.class,
        ProjectDeploymentWorkflowService.class, ProjectFacade.class, ProjectService.class, WorkflowService.class,
        WorkspaceFacade.class
    })
    A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory(
        A2aProjectFacade a2aProjectFacade, A2aProjectWorkflowFacade a2aProjectWorkflowFacade,
        A2aServerFacade a2aServerFacade, ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectFacade projectFacade,
        ProjectService projectService, WorkflowService workflowService, WorkspaceFacade workspaceFacade) {

        A2aServerToolSupport a2aServerToolSupport = new A2aServerToolSupport(
            a2aProjectFacade, a2aProjectWorkflowFacade, a2aServerFacade, projectDeploymentService,
            projectDeploymentWorkflowService, projectFacade, projectService, workflowService, workspaceFacade);

        return new A2aServerToolCallbacksFactory(
            a2aProjectFacade, a2aProjectWorkflowFacade, a2aServerFacade, a2aServerToolSupport);
    }
}
