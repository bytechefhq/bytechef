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

package com.bytechef.platform.workflow.validator.outline;

import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Renders a workflow definition as an outline: one line per node with its name, type, label and validation markers,
 * nested by the slot that holds it. Parameters are left out, and so is a label that only repeats the component's or the
 * node's name.
 *
 * @author Ivica Cardic
 */
public final class WorkflowOutline {

    private static final String COLUMN_SEPARATOR = "  ";
    private static final String INDENT = "  ";

    private WorkflowOutline() {
    }

    public static String render(
        String definition, int version, Map<String, List<String>> errorsByNode,
        Map<String, List<String>> warningsByNode) {

        JsonNode definitionJsonNode;

        try {
            definitionJsonNode = JsonUtils.readTree(definition);
        } catch (JacksonException | IllegalArgumentException exception) {
            definitionJsonNode = null;
        }

        if (definitionJsonNode == null || !definitionJsonNode.isObject()) {
            return "version " + version + " | definition could not be read";
        }

        List<String> lines = new ArrayList<>();

        lines.add(header(definitionJsonNode, version));

        Markers markers = new Markers(errorsByNode, warningsByNode);

        for (JsonNode triggerJsonNode : WorkflowNodes.elements(definitionJsonNode.get("triggers"))) {
            lines.add("trigger" + COLUMN_SEPARATOR + nodeColumns(triggerJsonNode, markers));

            addClusterElements(lines, triggerJsonNode, 1, markers);
        }

        for (JsonNode taskJsonNode : WorkflowNodes.elements(definitionJsonNode.get("tasks"))) {
            addTask(lines, taskJsonNode, 0, markers);
        }

        return String.join("\n", lines);
    }

    private static void addTask(List<String> lines, JsonNode taskJsonNode, int depth, Markers markers) {
        lines.add(indent(depth) + "task" + COLUMN_SEPARATOR + nodeColumns(taskJsonNode, markers));

        addClusterElements(lines, taskJsonNode, depth + 1, markers);

        for (NestedTaskGroup nestedTaskGroup : NestedTaskSlots.nestedTaskGroups(
            WorkflowNodes.text(taskJsonNode, "type"), taskJsonNode.get("parameters"))) {

            if (nestedTaskGroup.tasks()
                .isEmpty()) {

                continue;
            }

            lines.add(indent(depth + 1) + nestedTaskGroup.label() + ":");

            for (JsonNode nestedTaskJsonNode : nestedTaskGroup.tasks()) {
                addTask(lines, nestedTaskJsonNode, depth + 2, markers);
            }
        }
    }

    private static void addClusterElements(List<String> lines, JsonNode nodeJsonNode, int depth, Markers markers) {
        JsonNode clusterElementsJsonNode = nodeJsonNode.get("clusterElements");

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (Map.Entry<String, JsonNode> entry : clusterElementsJsonNode.properties()) {
            JsonNode valueJsonNode = entry.getValue();

            if (valueJsonNode.isObject()) {
                lines.add(indent(depth) + entry.getKey() + ": " + nodeColumns(valueJsonNode, markers));

                addClusterElements(lines, valueJsonNode, depth + 1, markers);
            } else if (valueJsonNode.isArray()) {
                List<JsonNode> elementJsonNodes = WorkflowNodes.elements(valueJsonNode);

                if (elementJsonNodes.isEmpty()) {
                    continue;
                }

                if (isInline(elementJsonNodes, markers)) {
                    List<String> columns = elementJsonNodes.stream()
                        .map(elementJsonNode -> nodeColumns(elementJsonNode, markers))
                        .toList();

                    lines.add(indent(depth) + entry.getKey() + ": [" + String.join(", ", columns) + "]");
                } else {
                    lines.add(indent(depth) + entry.getKey() + ":");

                    for (JsonNode elementJsonNode : elementJsonNodes) {
                        lines.add(indent(depth + 1) + nodeColumns(elementJsonNode, markers));

                        addClusterElements(lines, elementJsonNode, depth + 2, markers);
                    }
                }
            }
        }
    }

    private static boolean isInline(List<JsonNode> elementJsonNodes, Markers markers) {
        for (JsonNode elementJsonNode : elementJsonNodes) {
            if (elementJsonNode.has("clusterElements") ||
                markers.has(WorkflowNodes.text(elementJsonNode, "name"))) {

                return false;
            }
        }

        return true;
    }

    private static String header(JsonNode definitionJsonNode, int version) {
        StringBuilder sb = new StringBuilder("version ").append(version);

        String label = labelText(definitionJsonNode);

        if (!label.isEmpty()) {
            sb.append(" | label \"")
                .append(label)
                .append('"');
        }

        List<String> inputs = new ArrayList<>();

        for (JsonNode inputJsonNode : WorkflowNodes.elements(definitionJsonNode.get("inputs"))) {
            List<String> attributes = new ArrayList<>();

            String type = WorkflowNodes.text(inputJsonNode, "type");

            if (!type.isEmpty()) {
                attributes.add(type);
            }

            JsonNode requiredJsonNode = inputJsonNode.get("required");

            if (requiredJsonNode != null && requiredJsonNode.asBoolean(false)) {
                attributes.add("required");
            }

            String name = WorkflowNodes.text(inputJsonNode, "name");

            inputs.add(attributes.isEmpty() ? name : name + " (" + String.join(", ", attributes) + ")");
        }

        if (!inputs.isEmpty()) {
            sb.append(" | inputs: ")
                .append(String.join(", ", inputs));
        }

        return sb.toString();
    }

    private static String nodeColumns(JsonNode nodeJsonNode, Markers markers) {
        String name = WorkflowNodes.text(nodeJsonNode, "name");
        String type = WorkflowNodes.text(nodeJsonNode, "type");

        return name + COLUMN_SEPARATOR + type + labelColumn(labelText(nodeJsonNode), name, type) + markers.of(name);
    }

    private static String labelColumn(String label, String name, String type) {
        if (label.isEmpty()) {
            return "";
        }

        String comparableLabel = toComparable(label);
        int slashIndex = type.indexOf('/');

        String componentName = slashIndex < 0 ? type : type.substring(0, slashIndex);

        if (!comparableLabel.isEmpty() &&
            (comparableLabel.equals(toComparable(componentName)) || comparableLabel.equals(toComparable(name)))) {

            return "";
        }

        return COLUMN_SEPARATOR + '"' + label + '"';
    }

    private static String labelText(JsonNode jsonNode) {
        return WorkflowNodes.text(jsonNode, "label")
            .replace('"', '\'')
            .replaceAll("\\s+", " ")
            .strip();
    }

    private static String toComparable(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]", "")
            .toLowerCase(Locale.ROOT);
    }

    private static String indent(int depth) {
        return INDENT.repeat(depth);
    }

    private record Markers(Map<String, List<String>> errorsByNode, Map<String, List<String>> warningsByNode) {

        boolean has(String name) {
            return !of(name).isEmpty();
        }

        String of(@Nullable String name) {
            if (name == null || name.isEmpty()) {
                return "";
            }

            StringBuilder sb = new StringBuilder();

            for (String error : errorsByNode.getOrDefault(name, List.of())) {
                sb.append(COLUMN_SEPARATOR)
                    .append("! ")
                    .append(error);
            }

            for (String warning : warningsByNode.getOrDefault(name, List.of())) {
                sb.append(COLUMN_SEPARATOR)
                    .append("? ")
                    .append(warning);
            }

            return sb.toString();
        }
    }
}
