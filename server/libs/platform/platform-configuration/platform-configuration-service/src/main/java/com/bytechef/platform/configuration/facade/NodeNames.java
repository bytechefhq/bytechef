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

import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * The names that nodes and inputs of a workflow use. A freed name can be used again, but is not generated again.
 *
 * @author Ivica Cardic
 */
final class NodeNames {

    private static final Pattern DASH_PATTERN = Pattern.compile("-+([a-zA-Z0-9])");
    private static final Pattern NUMBERED_NAME_PATTERN = Pattern.compile("(.+)_(\\d{1,18})");

    private final Map<String, Long> highestNumbers = new HashMap<>();
    private final Set<String> names = new HashSet<>();

    private NodeNames() {
    }

    static NodeNames of(JsonNode definitionJsonNode) {
        NodeNames nodeNames = new NodeNames();

        for (String name : WorkflowNodes.locations(definitionJsonNode)
            .keySet()) {

            nodeNames.register(name);
        }

        for (JsonNode inputJsonNode : definitionJsonNode.path("inputs")) {
            JsonNode nameJsonNode = inputJsonNode.path("name");

            if (nameJsonNode.isString()) {
                nodeNames.register(nameJsonNode.asString());
            }
        }

        return nodeNames;
    }

    String next(String componentName) {
        Matcher matcher = DASH_PATTERN.matcher(componentName);

        String prefix = matcher.replaceAll(
            matchResult -> matchResult.group(1)
                .toUpperCase(Locale.ROOT));

        return prefix + "_" + (highestNumbers.getOrDefault(prefix, 0L) + 1);
    }

    void add(String name) {
        if (names.contains(name)) {
            throw new IllegalArgumentException("the name '" + name + "' is already used");
        }

        register(name);
    }

    /**
     * Keeps the given names from being generated, without taking them.
     */
    void reserve(Collection<String> reservedNames) {
        for (String reservedName : reservedNames) {
            registerNumber(reservedName);
        }
    }

    void free(Collection<String> freedNames) {
        names.removeAll(freedNames);
    }

    private void register(String name) {
        names.add(name);

        registerNumber(name);
    }

    private void registerNumber(String name) {
        Matcher matcher = NUMBERED_NAME_PATTERN.matcher(name);

        if (matcher.matches()) {
            highestNumbers.merge(matcher.group(1), Long.valueOf(matcher.group(2)), Math::max);
        }
    }
}
