/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.dto;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AiAgentEvalConfigurationDTO(
    AiAgentEvalAgentDTO agent, List<AiAgentJudge> judges, List<AiAgentEvalTestDTO> tests) {
}
