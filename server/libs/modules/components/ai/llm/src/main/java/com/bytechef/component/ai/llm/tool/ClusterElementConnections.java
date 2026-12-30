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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An agent keeps the connections of all its elements in one map. Selects the ones that an element may see: all except
 * those that only its siblings use, so a tool never gets the connection of the model or of another tool.
 *
 * @author Ivica Cardic
 */
public final class ClusterElementConnections {

    private static final Logger log = LoggerFactory.getLogger(ClusterElementConnections.class);

    private static final String AI_AGENT_UTILS = "aiAgentUtils";
    private static final String SKILLS_TOOL = "skillsTool";

    private ClusterElementConnections() {
    }

    public static Map<String, ComponentConnection> of(
        ClusterElementMap clusterElementMap, ClusterElement clusterElement,
        Map<String, ComponentConnection> componentConnections) {

        Set<String> siblingConnectionNames = new HashSet<>();

        for (ClusterElement curClusterElement : getClusterElements(clusterElementMap)) {
            if (!Objects.equals(curClusterElement.getWorkflowNodeName(), clusterElement.getWorkflowNodeName())) {
                addConnectionNames(curClusterElement, siblingConnectionNames);
            }
        }

        Set<String> connectionNames = new HashSet<>();

        addConnectionNames(clusterElement, connectionNames);

        siblingConnectionNames.removeAll(connectionNames);

        if (isSkillsTool(clusterElement)) {
            logSkillConnectionsOfSiblings(clusterElement, siblingConnectionNames, componentConnections);
        }

        Map<String, ComponentConnection> clusterElementConnections = new HashMap<>(componentConnections);

        Set<String> clusterElementConnectionNames = clusterElementConnections.keySet();

        clusterElementConnectionNames.removeAll(siblingConnectionNames);

        return clusterElementConnections;
    }

    private static void addConnectionNames(ClusterElement clusterElement, Set<String> connectionNames) {
        Map<String, ?> extensions = clusterElement.getExtensions();

        connectionNames.add(clusterElement.getWorkflowNodeName());

        Map<String, ?> connections = MapUtils.getMap(extensions, WorkflowExtConstants.CONNECTIONS, Map.of());

        connectionNames.addAll(connections.keySet());

        for (ClusterElement nestedClusterElement : getClusterElements(ClusterElementMap.of(extensions))) {
            addConnectionNames(nestedClusterElement, connectionNames);
        }
    }

    private static boolean isSkillsTool(ClusterElement clusterElement) {
        return AI_AGENT_UTILS.equals(clusterElement.getComponentName()) &&
            SKILLS_TOOL.equals(clusterElement.getClusterElementName());
    }

    private static void logSkillConnectionsOfSiblings(
        ClusterElement clusterElement, Set<String> siblingConnectionNames,
        Map<String, ComponentConnection> componentConnections) {

        for (Map.Entry<String, ComponentConnection> entry : componentConnections.entrySet()) {
            String connectionName = entry.getKey();
            ComponentConnection componentConnection = entry.getValue();

            if (siblingConnectionNames.contains(connectionName) &&
                connectionName.equalsIgnoreCase(componentConnection.getComponentName())) {

                log.warn(
                    "The skills of {} cannot use the connection '{}', because another element of the agent has a " +
                        "connection with the same name. If a skill calls this component, rename the connection of " +
                        "the other element.",
                    clusterElement.getWorkflowNodeName(), connectionName);
            }
        }
    }

    private static List<ClusterElement> getClusterElements(ClusterElementMap clusterElementMap) {
        return clusterElementMap.values()
            .stream()
            .flatMap(value -> value instanceof List<?> list ? list.stream() : Stream.of(value))
            .map(ClusterElement.class::cast)
            .toList();
    }
}
