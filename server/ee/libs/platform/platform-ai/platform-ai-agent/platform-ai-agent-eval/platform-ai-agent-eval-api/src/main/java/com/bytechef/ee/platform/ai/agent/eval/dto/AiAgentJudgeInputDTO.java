/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.dto;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AiAgentJudgeInputDTO(
    @Nullable String name, @Nullable AiAgentJudgeType type, @Nullable Map<String, Object> configuration) {
}
