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

package com.bytechef.ai.copilot.service;

import com.agui.server.LocalAgent;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.copilot.util.Source;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Synchronously drives the {@code workflow_editor_build} agent end-to-end so the embedded public API can return a fresh
 * workflow uuid after the agent has populated the workflow via its tools.
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCopilot
public class CopilotWorkflowGeneratorImpl implements CopilotWorkflowGenerator {

    private static final Logger log = LoggerFactory.getLogger(CopilotWorkflowGeneratorImpl.class);

    private static final long DEFAULT_TIMEOUT_MINUTES = 10;
    private static final String WORKFLOW_EDITOR_AGENT_NAME = "WORKFLOW_EDITOR";

    private final Map<String, LocalAgent> localAgentMap;

    @SuppressFBWarnings("EI")
    public CopilotWorkflowGeneratorImpl(List<LocalAgent> localAgents) {
        this.localAgentMap = localAgents.stream()
            .collect(Collectors.toMap(LocalAgent::getAgentId, localAgent -> localAgent));
    }

    @Override
    public void generateWorkflow(
        String workflowId, long projectId, long environmentId, String prompt, @Nullable String systemPrompt,
        Set<String> allowedComponentNames) {

        String agentId = Source.agentId(WORKFLOW_EDITOR_AGENT_NAME, Mode.BUILD);

        LocalAgent localAgent = localAgentMap.get(agentId);

        if (localAgent == null) {
            throw new IllegalStateException("Workflow editor BUILD agent not available: " + agentId);
        }

        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", workflowId);
        stateMap.put("mode", Mode.BUILD.name());
        stateMap.put("autonomous", true);
        stateMap.put(CopilotConstants.STATE_EMBEDDED, true);
        stateMap.put(CopilotConstants.STATE_TENANT_ID, TenantContext.getCurrentTenantId());
        stateMap.put(AgentStateConstants.STATE_ENVIRONMENT_ID, environmentId);
        stateMap.put(CopilotConstants.STATE_SCOPED_PROJECT_ID, projectId);

        Authentication authentication = SecurityContextHolder.getContext()
            .getAuthentication();

        if (authentication != null) {
            stateMap.put(CopilotConstants.STATE_AUTHENTICATION, authentication);
        }

        if (systemPrompt != null && !systemPrompt.isBlank()) {
            stateMap.put(CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT, systemPrompt.strip());
        }

        if (allowedComponentNames != null && !allowedComponentNames.isEmpty()) {
            stateMap.put(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, allowedComponentNames);
        }

        try {
            CopilotAgentRunner.runToCompletion(
                localAgent, stateMap, prompt, DEFAULT_TIMEOUT_MINUTES,
                "Workflow generation for workflowId=" + workflowId);
        } catch (IllegalStateException illegalStateException) {
            log.error("Workflow generation failed for workflowId={}", workflowId, illegalStateException);

            throw illegalStateException;
        }
    }
}
