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
import com.bytechef.platform.ai.skill.generator.AiSkillGenerator;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCopilot
public class CopilotAiSkillGeneratorImpl implements AiSkillGenerator {

    private static final Logger log = LoggerFactory.getLogger(CopilotAiSkillGeneratorImpl.class);

    private static final String CREATE_SKILL_INTENT = "create_skill";
    private static final long DEFAULT_TIMEOUT_MINUTES = 5;
    private static final String SKILLS_AGENT_NAME = "SKILLS";

    private final Map<String, LocalAgent> localAgentMap;

    @SuppressFBWarnings("EI")
    public CopilotAiSkillGeneratorImpl(List<LocalAgent> localAgents) {
        this.localAgentMap = localAgents.stream()
            .collect(Collectors.toMap(LocalAgent::getAgentId, localAgent -> localAgent));
    }

    @Override
    public void generateAiSkill(long aiSkillId, String brief, long environmentId) {
        String agentId = Source.agentId(SKILLS_AGENT_NAME, Mode.BUILD);

        LocalAgent localAgent = localAgentMap.get(agentId);

        if (localAgent == null) {
            throw new IllegalStateException("Skills BUILD agent not available: " + agentId);
        }

        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("autonomous", true);
        stateMap.put("mode", Mode.BUILD.name());
        stateMap.put("parameters", Map.of("intent", CREATE_SKILL_INTENT, "skillId", String.valueOf(aiSkillId)));
        stateMap.put(AgentStateConstants.STATE_ENVIRONMENT_ID, environmentId);
        stateMap.put(CopilotConstants.STATE_TENANT_ID, TenantContext.getCurrentTenantId());

        Authentication authentication = SecurityContextHolder.getContext()
            .getAuthentication();

        if (authentication != null) {
            stateMap.put(CopilotConstants.STATE_AUTHENTICATION, authentication);
        }

        try {
            CopilotAgentRunner.runToCompletion(
                localAgent, stateMap, brief, DEFAULT_TIMEOUT_MINUTES, "Skill generation for skillId=" + aiSkillId);
        } catch (IllegalStateException illegalStateException) {
            log.error("Skill generation failed for skillId={}", aiSkillId, illegalStateException);

            throw illegalStateException;
        }
    }
}
