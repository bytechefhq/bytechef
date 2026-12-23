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

package com.bytechef.component.ai.agent.spring.cluster;

import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants;
import com.bytechef.platform.component.definition.SpringAgentComponentDefinition;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.Arrays;

/**
 * What a member of a Spring Agent is: an agent, a check of the text between agents, or a group of members.
 *
 * @author Ivica Cardic
 */
public enum MemberType {

    AGENT(SpringAgentComponentDefinition.AGENT),
    CONDITIONAL(SpringAgentComponentDefinition.CONDITIONAL),
    GRAPH(SpringAgentComponentDefinition.GRAPH),
    GUARDRAIL(SpringAgentComponentDefinition.GUARDRAIL),
    LOOP(SpringAgentComponentDefinition.LOOP),
    PARALLEL(SpringAgentComponentDefinition.PARALLEL),
    SEQUENCE(SpringAgentComponentDefinition.SEQUENCE);

    private final String clusterElementName;

    MemberType(String clusterElementName) {
        this.clusterElementName = clusterElementName;
    }

    public static MemberType of(ClusterElement clusterElement) {
        if (SpringAgentConstants.SPRING_AGENT.equals(clusterElement.getComponentName())) {
            String clusterElementName = clusterElement.getClusterElementName();

            return Arrays.stream(values())
                .filter(memberType -> memberType.clusterElementName.equals(clusterElementName))
                .findFirst()
                .orElseThrow(() -> createUnknownTypeException(clusterElement));
        }

        throw createUnknownTypeException(clusterElement);
    }

    public String getClusterElementName() {
        return clusterElementName;
    }

    private static IllegalArgumentException createUnknownTypeException(ClusterElement clusterElement) {
        return new IllegalArgumentException(
            "'%s' of type '%s' cannot be a member of a Spring Agent".formatted(
                clusterElement.getWorkflowNodeName(), clusterElement.getType()));
    }
}
