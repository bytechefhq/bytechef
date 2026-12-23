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

package com.bytechef.platform.ai.code;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.definition.WorkflowNodeType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Turns the cluster elements that code passes to a component action, such as the model and the tools of an AI agent,
 * into what the action gets from a workflow node. An element can have cluster elements of its own.
 *
 * <p>
 * The connection of an element is found by the name of the element, so names are unique in the whole tree: an element
 * without a name gets the name of its type, with a number when that name is taken. The keys are visited in alphabetical
 * order, so the same call always gets the same names.
 *
 * <p>
 * An agent of a Spring Agent can refer to the output of another one, such as {@code ${writer}}, as on the canvas.
 *
 * @author Ivica Cardic
 */
public final class ClusterElementComposer {

    private static final String CONNECTION = "connection";

    private static final String TOOL_NAME = "toolName";

    private final Map<String, ? extends ComponentConnection> componentConnections;
    private final Map<String, ComponentConnection> connections;
    private final Function<String, @Nullable ComponentConnection> defaultConnectionFunction;
    private final Set<String> names = new HashSet<>();

    private ClusterElementComposer(
        Map<String, ? extends ComponentConnection> componentConnections,
        Function<String, @Nullable ComponentConnection> defaultConnectionFunction) {

        this.componentConnections = componentConnections;
        this.connections = new LinkedHashMap<>(componentConnections);
        this.defaultConnectionFunction = defaultConnectionFunction;
    }

    /**
     * @param actionType                the type of the called action, the Chat action of the AI Agent for one
     * @param clusterElements           the elements by their type, a single one or a list of them
     * @param componentConnections      the connections the code can name
     * @param defaultConnectionFunction returns the connection of an element that names none, by its component
     */
    public static ComposedClusterElements compose(
        WorkflowNodeType actionType, @Nullable Map<String, ?> clusterElements,
        Map<String, ? extends ComponentConnection> componentConnections,
        Function<String, @Nullable ComponentConnection> defaultConnectionFunction) {

        ClusterElementComposer clusterElementComposer = new ClusterElementComposer(
            componentConnections, defaultConnectionFunction);

        if (clusterElements == null || clusterElements.isEmpty()) {
            return new ComposedClusterElements(Map.of(), clusterElementComposer.connections);
        }

        clusterElementComposer.reserveNames(clusterElements);

        Map<String, ?> extensions = MemberExpressions.keep(
            "%s/v%s/%s".formatted(actionType.name(), actionType.version(), actionType.operation()),
            Map.of(WorkflowExtConstants.CLUSTER_ELEMENTS, clusterElementComposer.toClusterElements(clusterElements)));

        return new ComposedClusterElements(extensions, clusterElementComposer.connections);
    }

    private void reserveNames(Map<?, ?> clusterElements) {
        for (Map.Entry<String, ?> entry : sort(clusterElements).entrySet()) {
            String clusterElementType = entry.getKey();
            Object value = entry.getValue();

            for (Object element : value instanceof List<?> list ? list : List.of(value)) {
                Map<?, ?> elementMap = toElementMap(clusterElementType, element);

                String name = getText(elementMap, WorkflowConstants.NAME);

                if (name != null && !isTool(clusterElementType) && !names.add(name)) {
                    throw new IllegalArgumentException(
                        "Two cluster elements have the name %s; give them different names".formatted(name));
                }

                reserveNames(getNestedClusterElements(clusterElementType, elementMap));
            }
        }
    }

    private Map<String, Object> toClusterElements(Map<?, ?> clusterElements) {
        Map<String, Object> composedClusterElements = new LinkedHashMap<>();

        for (Map.Entry<String, ?> entry : sort(clusterElements).entrySet()) {
            String clusterElementType = entry.getKey();
            Object value = entry.getValue();

            if (value instanceof List<?> list) {
                List<Map<String, ?>> elements = new ArrayList<>();

                for (Object element : list) {
                    elements.add(toClusterElement(clusterElementType, element));
                }

                composedClusterElements.put(clusterElementType, elements);
            } else {
                composedClusterElements.put(clusterElementType, toClusterElement(clusterElementType, value));
            }
        }

        return composedClusterElements;
    }

    private Map<String, ?> toClusterElement(String clusterElementType, @Nullable Object element) {
        Map<?, ?> elementMap = toElementMap(clusterElementType, element);

        String type = getText(elementMap, WorkflowConstants.TYPE);

        if (type == null) {
            throw new IllegalArgumentException(
                "Cluster element %s requires a type, such as openAi/v1/model".formatted(clusterElementType));
        }

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);
        String declaredName = getText(elementMap, WorkflowConstants.NAME);
        Map<String, Object> parameters = new LinkedHashMap<>();

        if (elementMap.get(WorkflowConstants.PARAMETERS) instanceof Map<?, ?> declaredParameters) {
            for (Map.Entry<?, ?> parameterEntry : declaredParameters.entrySet()) {
                parameters.put(String.valueOf(parameterEntry.getKey()), parameterEntry.getValue());
            }
        }

        String name;

        if (declaredName == null) {
            name = createName(Objects.requireNonNullElse(workflowNodeType.operation(), workflowNodeType.name()));
        } else if (isTool(clusterElementType)) {
            parameters.putIfAbsent(TOOL_NAME, declaredName);

            name = createName(declaredName);
        } else {
            name = declaredName;
        }

        addConnection(name, workflowNodeType.name(), getText(elementMap, CONNECTION));

        Map<String, Object> clusterElement = new LinkedHashMap<>();

        clusterElement.put(WorkflowConstants.NAME, name);
        clusterElement.put(WorkflowConstants.TYPE, type);
        clusterElement.put(WorkflowConstants.PARAMETERS, parameters);

        for (String key : List.of(WorkflowConstants.LABEL, WorkflowConstants.DESCRIPTION)) {
            String text = getText(elementMap, key);

            if (text != null) {
                clusterElement.put(key, text);
            }
        }

        Map<?, ?> nestedClusterElements = getNestedClusterElements(clusterElementType, elementMap);

        if (!nestedClusterElements.isEmpty()) {
            clusterElement.put(WorkflowExtConstants.CLUSTER_ELEMENTS, toClusterElements(nestedClusterElements));
        }

        return clusterElement;
    }

    private void addConnection(String name, String componentName, @Nullable String connectionName) {
        ComponentConnection componentConnection;

        if (connectionName == null) {
            componentConnection = defaultConnectionFunction.apply(componentName);
        } else {
            componentConnection = componentConnections.get(connectionName);

            if (componentConnection == null) {
                throw new IllegalArgumentException(
                    "Connection with name %s does not exist".formatted(connectionName));
            }
        }

        if (componentConnection != null) {
            connections.put(name, componentConnection);
        }
    }

    private String createName(String baseName) {
        String name = baseName;

        for (int number = 2; !names.add(name); number++) {
            name = baseName + "_" + number;
        }

        return name;
    }

    private static Map<?, ?> getNestedClusterElements(String clusterElementType, Map<?, ?> elementMap) {
        Object clusterElements = elementMap.get(WorkflowExtConstants.CLUSTER_ELEMENTS);

        if (clusterElements == null) {
            return Map.of();
        }

        if (clusterElements instanceof Map<?, ?> clusterElementMap) {
            return clusterElementMap;
        }

        throw new IllegalArgumentException(
            "The clusterElements of cluster element %s must be an object, such as {model: {type: \"openAi/v1/model\"}}"
                .formatted(clusterElementType));
    }

    private static @Nullable String getText(Map<?, ?> elementMap, String key) {
        return elementMap.get(key) instanceof String text && !text.isBlank() ? text : null;
    }

    private static boolean isTool(String clusterElementType) {
        return Objects.equals(clusterElementType, TOOLS.key());
    }

    private static Map<String, Object> sort(Map<?, ?> clusterElements) {
        Map<String, Object> sortedClusterElements = new TreeMap<>();

        for (Map.Entry<?, ?> entry : clusterElements.entrySet()) {
            if (entry.getValue() != null) {
                sortedClusterElements.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }

        return sortedClusterElements;
    }

    private static Map<?, ?> toElementMap(String clusterElementType, @Nullable Object element) {
        if (element instanceof Map<?, ?> elementMap) {
            return elementMap;
        }

        throw new IllegalArgumentException(
            "Cluster element %s must be an object, such as {type: \"openAi/v1/model\"}".formatted(clusterElementType));
    }

    /**
     * @param extensions  the extensions of the action call
     * @param connections the given connections and the connection of each element under the name of the element
     */
    @SuppressFBWarnings("EI")
    public record ComposedClusterElements(Map<String, ?> extensions, Map<String, ComponentConnection> connections) {
    }
}
