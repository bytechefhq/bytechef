/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;
import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 * @author Ivica Cardic
 */
final class AiAgentEvalModels {

    private AiAgentEvalModels() {
    }

    static @Nullable ClusterElement fetchConnectedModel(Map<String, ?> extensions, Set<String> connectedNames) {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

        Optional<ClusterElement> modelOptional = clusterElementMap.fetchClusterElement(MODEL)
            .filter(model -> connectedNames.contains(model.getWorkflowNodeName()));

        if (modelOptional.isPresent()) {
            return modelOptional.get();
        }

        for (ClusterElement agent : clusterElementMap.getClusterElements(AGENTS)) {
            ClusterElement model = fetchConnectedModel(agent.getExtensions(), connectedNames);

            if (model != null) {
                return model;
            }
        }

        return null;
    }
}
