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

package com.bytechef.ai.copilot.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.mcp.facade.McpProjectAccessFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowAccessFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.tool.DeploymentToolCallbacksFactory;
import com.bytechef.automation.ai.tool.McpServerToolCallbacksFactory;
import com.bytechef.automation.ai.tool.knowledgebase.KnowledgeBaseToolCallbacksFactory;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseFacade;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class ToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean({
        WorkspaceKnowledgeBaseFacade.class, KnowledgeBaseFacade.class, KnowledgeBaseDocumentFacade.class,
        KnowledgeBaseDocumentService.class
    })
    KnowledgeBaseToolCallbacksFactory knowledgeBaseToolCallbacksFactory(
        WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade, KnowledgeBaseFacade knowledgeBaseFacade,
        KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade,
        KnowledgeBaseDocumentService knowledgeBaseDocumentService) {

        return new KnowledgeBaseToolCallbacksFactory(
            workspaceKnowledgeBaseFacade, knowledgeBaseFacade, knowledgeBaseDocumentFacade,
            knowledgeBaseDocumentService);
    }

    @Bean
    @ConditionalOnBean(ProjectDeploymentFacade.class)
    DeploymentToolCallbacksFactory deploymentToolCallbacksFactory(ProjectDeploymentFacade projectDeploymentFacade) {
        return new DeploymentToolCallbacksFactory(projectDeploymentFacade);
    }

    @Bean
    @ConditionalOnBean({
        McpProjectFacade.class, McpProjectService.class, McpProjectWorkflowService.class,
        ProjectDeploymentWorkflowService.class, WorkflowService.class, WorkspaceMcpServerFacade.class
    })
    McpServerToolCallbacksFactory mcpServerToolCallbacksFactory(
        McpProjectFacade mcpProjectFacade, McpProjectAccessFacade mcpProjectAccessFacade,
        McpProjectWorkflowService mcpProjectWorkflowService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, WorkflowService workflowService,
        WorkspaceMcpServerFacade workspaceMcpServerFacade,
        McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade) {

        return new McpServerToolCallbacksFactory(
            mcpProjectFacade, mcpProjectAccessFacade, mcpProjectWorkflowService, projectDeploymentWorkflowService,
            workflowService, workspaceMcpServerFacade, mcpProjectWorkflowAccessFacade);
    }
}
