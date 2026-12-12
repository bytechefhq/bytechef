/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.dto;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AiAgentEvalScenarioInputDTO(
    @Nullable String name, @Nullable AiAgentScenarioType type, @Nullable String userMessage,
    @Nullable String expectedOutput, @Nullable String personaPrompt, @Nullable Integer maxTurns,
    @Nullable Integer numberOfRuns, @Nullable List<AiAgentJudgeInputDTO> judges,
    @Nullable List<AiAgentToolSimulationInputDTO> toolSimulations) {
}
