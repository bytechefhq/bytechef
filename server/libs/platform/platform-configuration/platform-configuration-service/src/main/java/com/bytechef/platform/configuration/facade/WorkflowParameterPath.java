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

package com.bytechef.platform.configuration.facade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * @author Ivica Cardic
 */
final class WorkflowParameterPath implements Comparable<WorkflowParameterPath> {

    private static final Pattern STEP_PATTERN = Pattern.compile(
        "\\G(?:(?:^|(?!^)\\.)([^.\\[\\]]+)|(?!^)\\[(\\d{1,9})]|\\['([^']+)']|\\[\"([^\"]+)\"])");

    private static final Comparator<Step> STEP_COMPARATOR = Comparator
        .comparing(Step::name, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparingInt(Step::index);

    private final List<Step> steps;

    private WorkflowParameterPath(List<Step> steps) {
        this.steps = steps;
    }

    static WorkflowParameterPath root() {
        return new WorkflowParameterPath(List.of());
    }

    static WorkflowParameterPath parse(String path) {
        List<Step> steps = new ArrayList<>();

        Matcher matcher = STEP_PATTERN.matcher(path);
        int end = 0;

        while (matcher.find()) {
            String index = matcher.group(2);

            if (index == null) {
                String name = Stream.of(1, 3, 4)
                    .map(matcher::group)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElseThrow();

                steps.add(new Step(name, -1));
            } else {
                steps.add(new Step(null, Integer.parseInt(index)));
            }

            end = matcher.end();
        }

        if (steps.isEmpty() || end < path.length()) {
            throw new IllegalArgumentException("'" + path + "' is not a parameter path");
        }

        return new WorkflowParameterPath(steps);
    }

    @Override
    public int compareTo(WorkflowParameterPath other) {
        for (int position = 0; position < Math.min(steps.size(), other.steps.size()); position++) {
            int result = STEP_COMPARATOR.compare(steps.get(position), other.steps.get(position));

            if (result != 0) {
                return result;
            }
        }

        return Integer.compare(steps.size(), other.steps.size());
    }

    @Override
    public boolean equals(Object object) {
        return object instanceof WorkflowParameterPath other && steps.equals(other.steps);
    }

    @Override
    public int hashCode() {
        return steps.hashCode();
    }

    @Override
    public String toString() {
        return toPath(steps);
    }

    WorkflowParameterPath field(String name) {
        return append(new Step(name, -1));
    }

    WorkflowParameterPath item(int index) {
        return append(new Step(null, index));
    }

    /**
     * Returns the array when this path names an item of it, because deleting the item moves the items after it.
     */
    WorkflowParameterPath toDeletedPath() {
        Step lastStep = steps.getLast();

        return lastStep.isIndex() ? new WorkflowParameterPath(steps.subList(0, steps.size() - 1)) : this;
    }

    boolean contains(WorkflowParameterPath other) {
        return steps.size() <= other.steps.size() && steps.equals(other.steps.subList(0, steps.size()));
    }

    /**
     * Returns the path as component definitions write it in their lookup dependencies: without quotes, and with
     * {@code [index]} for every array index.
     */
    String toDefinitionPath() {
        StringBuilder sb = new StringBuilder();

        for (Step step : steps) {
            if (step.isIndex()) {
                sb.append("[index]");
            } else {
                sb.append(sb.isEmpty() ? "" : ".")
                    .append(step.name());
            }
        }

        return sb.toString();
    }

    /**
     * Returns whether both paths go through the same items of the arrays they share.
     */
    boolean hasSameIndexesAs(WorkflowParameterPath other) {
        for (int position = 0; position < Math.min(steps.size(), other.steps.size()); position++) {
            Step step = steps.get(position);
            Step otherStep = other.steps.get(position);

            if (!step.equals(otherStep)) {
                return !step.isIndex() || !otherStep.isIndex();
            }
        }

        return true;
    }

    private WorkflowParameterPath append(Step step) {
        List<Step> childSteps = new ArrayList<>(steps);

        childSteps.add(step);

        return new WorkflowParameterPath(childSteps);
    }

    String firstName() {
        Step step = steps.getFirst();

        return String.valueOf(step.name());
    }

    boolean startsWith(String name) {
        return name.equals(firstName());
    }

    boolean isFieldOfItemOtherThan(String fieldName) {
        if (steps.size() < 3) {
            return false;
        }

        Step itemStep = steps.get(1);
        Step fieldStep = steps.get(2);

        return itemStep.isIndex() && !fieldStep.isIndex() && !fieldName.equals(fieldStep.name());
    }

    void set(String nodeName, JsonNode parametersJsonNode, JsonNode valueJsonNode) {
        JsonNode containerJsonNode = parametersJsonNode;

        for (int position = 0; position < steps.size(); position++) {
            Step step = steps.get(position);

            checkContainer(nodeName, containerJsonNode, step, position);

            if (position == steps.size() - 1) {
                put(containerJsonNode, step, valueJsonNode);

                return;
            }

            JsonNode childJsonNode = get(containerJsonNode, step);

            if (childJsonNode == null || childJsonNode.isNull()) {
                Step nextStep = steps.get(position + 1);

                childJsonNode = nextStep.isIndex()
                    ? JsonNodeFactory.instance.arrayNode() : JsonNodeFactory.instance.objectNode();

                put(containerJsonNode, step, childJsonNode);
            }

            containerJsonNode = childJsonNode;
        }
    }

    boolean isSet(JsonNode parametersJsonNode) {
        return getValue(parametersJsonNode) != null;
    }

    @Nullable
    JsonNode getValue(JsonNode parametersJsonNode) {
        return get(getContainer(parametersJsonNode), steps.getLast());
    }

    void delete(JsonNode parametersJsonNode) {
        JsonNode containerJsonNode = getContainer(parametersJsonNode);
        Step lastStep = steps.getLast();

        if (containerJsonNode instanceof ArrayNode arrayNode) {
            arrayNode.remove(lastStep.index());
        } else if (containerJsonNode instanceof ObjectNode objectNode) {
            objectNode.remove(lastStep.name());
        }
    }

    /**
     * Returns the path with a key that contains a dot quoted, when this path misses such a key by reading it as
     * nesting.
     */
    @Nullable
    String findQuotedPath(JsonNode parametersJsonNode) {
        JsonNode containerJsonNode = parametersJsonNode;

        for (int position = 0; position < steps.size(); position++) {
            JsonNode childJsonNode = get(containerJsonNode, steps.get(position));

            if (childJsonNode == null) {
                return findQuotedPath(containerJsonNode, position);
            }

            containerJsonNode = childJsonNode;
        }

        return null;
    }

    private @Nullable String findQuotedPath(JsonNode containerJsonNode, int start) {
        StringBuilder sb = new StringBuilder();

        for (int position = start; position < steps.size(); position++) {
            Step step = steps.get(position);

            if (step.isIndex()) {
                return null;
            }

            sb.append(sb.isEmpty() ? "" : ".")
                .append(step.name());

            if (position > start && containerJsonNode.has(sb.toString())) {
                List<Step> quotedSteps = new ArrayList<>(steps.subList(0, start));

                quotedSteps.add(new Step(sb.toString(), -1));
                quotedSteps.addAll(steps.subList(position + 1, steps.size()));

                return toPath(quotedSteps);
            }
        }

        return null;
    }

    private @Nullable JsonNode getContainer(JsonNode parametersJsonNode) {
        JsonNode containerJsonNode = parametersJsonNode;

        for (Step step : steps.subList(0, steps.size() - 1)) {
            containerJsonNode = get(containerJsonNode, step);
        }

        return containerJsonNode;
    }

    private void checkContainer(String nodeName, JsonNode containerJsonNode, Step step, int position) {
        if (step.isIndex() ? !containerJsonNode.isArray() : !containerJsonNode.isObject()) {
            String containerPath = position == 0 ? "parameters" : pathTo(position);

            throw new IllegalArgumentException(
                "'" + containerPath + "' of '" + nodeName + "' is not an " + (step.isIndex() ? "array" : "object") +
                    "; set '" + containerPath + "' itself to replace it");
        }

        if (step.isIndex() && step.index() > containerJsonNode.size()) {
            throw new IllegalArgumentException(
                "'" + pathTo(position + 1) + "' is past the end of '" + pathTo(position) + "', which has " +
                    containerJsonNode.size() + " item(s)");
        }
    }

    private String pathTo(int stepCount) {
        return toPath(steps.subList(0, stepCount));
    }

    private static String toPath(List<Step> steps) {
        StringBuilder sb = new StringBuilder();

        for (Step step : steps) {
            if (step.isIndex()) {
                sb.append('[')
                    .append(step.index())
                    .append(']');
            } else if (step.needsQuotes()) {
                String quote = String.valueOf(step.name())
                    .contains("'") ? "\"" : "'";

                sb.append('[')
                    .append(quote)
                    .append(step.name())
                    .append(quote)
                    .append(']');
            } else {
                sb.append(sb.isEmpty() ? "" : ".")
                    .append(step.name());
            }
        }

        return sb.toString();
    }

    private static @Nullable JsonNode get(@Nullable JsonNode containerJsonNode, Step step) {
        if (containerJsonNode instanceof ArrayNode arrayNode && step.isIndex()) {
            return arrayNode.get(step.index());
        }

        if (containerJsonNode instanceof ObjectNode objectNode && !step.isIndex()) {
            return objectNode.get(step.name());
        }

        return null;
    }

    private static void put(JsonNode containerJsonNode, Step step, JsonNode valueJsonNode) {
        if (containerJsonNode instanceof ObjectNode objectNode) {
            objectNode.set(step.name(), valueJsonNode);
        } else if (containerJsonNode instanceof ArrayNode arrayNode) {
            if (step.index() == arrayNode.size()) {
                arrayNode.add(valueJsonNode);
            } else {
                arrayNode.set(step.index(), valueJsonNode);
            }
        }
    }

    private record Step(@Nullable String name, int index) {

        boolean isIndex() {
            return name == null;
        }

        boolean needsQuotes() {
            return name != null && (name.contains(".") || name.contains("[") || name.contains("]"));
        }
    }
}
