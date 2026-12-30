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

package com.bytechef.component.ai.agent.action;

import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.List;
import org.springframework.ai.model.tool.ToolCallingManager;

/**
 * @author Ivica Cardic
 */
class TestAiAgentChatAction extends AbstractAiAgentChatAction {

    TestAiAgentChatAction(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        ToolCallingManager toolCallingManager) {

        this(aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, List.of());
    }

    TestAiAgentChatAction(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        ToolCallingManager toolCallingManager, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        super(aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of(), List.of(),
            workspaceGuardrailsProviders);
    }
}
