/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiAgentEvalToolCallbacksFactory {

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiAgentEvalToolCallbacksFactory(AiAgentEvalFacade aiAgentEvalFacade) {
        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        return List.of(
            new GetAiAgentEvalConfigurationToolCallback(aiAgentEvalFacade),
            new ListAiAgentEvalRunsToolCallback(aiAgentEvalFacade),
            new GetAiAgentEvalRunToolCallback(aiAgentEvalFacade),
            new GetAiAgentEvalTranscriptToolCallback(aiAgentEvalFacade),
            new CompareAiAgentEvalRunsToolCallback(aiAgentEvalFacade));
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.addAll(
            List.of(
                new CreateAiAgentEvalTestToolCallback(aiAgentEvalFacade),
                new UpdateAiAgentEvalTestToolCallback(aiAgentEvalFacade),
                new CreateAiAgentEvalScenariosToolCallback(aiAgentEvalFacade),
                new UpdateAiAgentEvalScenarioToolCallback(aiAgentEvalFacade),
                new CreateAiAgentEvalJudgeToolCallback(aiAgentEvalFacade),
                new UpdateAiAgentEvalJudgeToolCallback(aiAgentEvalFacade),
                new SaveAiAgentEvalToolSimulationToolCallback(aiAgentEvalFacade),
                new DeleteAiAgentEvalItemToolCallback(aiAgentEvalFacade),
                new StartAiAgentEvalRunToolCallback(aiAgentEvalFacade)));

        return List.copyOf(toolCallbacks);
    }
}
