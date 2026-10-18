/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubAgents {

    private final Map<Mode, AiHubSpringAIAgent> agents = new EnumMap<>(Mode.class);

    public AiHubAgents(List<AiHubSpringAIAgent> agents) {
        for (AiHubSpringAIAgent aiHubSpringAIAgent : agents) {
            this.agents.put(aiHubSpringAIAgent.getMode(), aiHubSpringAIAgent);
        }
    }

    public AiHubSpringAIAgent get(Mode mode) {
        return Objects.requireNonNull(agents.get(mode), () -> "No AI Hub agent for mode " + mode);
    }

    public List<AiHubSpringAIAgent> getAll() {
        return List.copyOf(agents.values());
    }
}
