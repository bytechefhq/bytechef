/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalModelsTest {

    private static final Map<String, ?> EXTENSIONS = Map.of(
        "clusterElements",
        Map.of(
            "model", model("model_1"),
            "agents",
            List.of(
                Map.of(
                    "name", "sequence_1", "type", "springAgent/v1/sequence", "clusterElements",
                    Map.of("agents", List.of(agent("agent_1", "model_2")))),
                agent("agent_2", "model_3"))));

    @Test
    void testTheModelOfTheStepComesFirst() {
        assertThat(fetchModelName(Set.of("model_1", "model_2", "model_3"))).isEqualTo("model_1");
    }

    @Test
    void testTheFirstConnectedAgentIsUsedOtherwise() {
        assertThat(fetchModelName(Set.of("model_2", "model_3"))).isEqualTo("model_2");
        assertThat(fetchModelName(Set.of("model_3"))).isEqualTo("model_3");
    }

    @Test
    void testNoModelIsConnected() {
        assertThat(AiAgentEvalModels.fetchConnectedModel(EXTENSIONS, Set.of("tool_1"))).isNull();
    }

    private static Map<String, ?> agent(String name, String modelName) {
        return Map.of(
            "name", name, "type", "springAgent/v1/agent", "clusterElements", Map.of("model", model(modelName)));
    }

    private static String fetchModelName(Set<String> connectedNames) {
        ClusterElement model = AiAgentEvalModels.fetchConnectedModel(EXTENSIONS, connectedNames);

        assertThat(model).isNotNull();

        return model.getWorkflowNodeName();
    }

    private static Map<String, ?> model(String name) {
        return Map.of("name", name, "type", "openAi/v1/model");
    }
}
