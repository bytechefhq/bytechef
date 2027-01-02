/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ToolArgumentNormalizer {

    private static final String ARRAY_TYPE = "array";
    private static final String NULL_TYPE = "null";
    private static final String OBJECT_TYPE = "object";

    private ToolArgumentNormalizer() {
    }

    static @Nullable String normalize(String inputSchema, @Nullable String toolInput) {
        JsonNode schemaNode = readTree(inputSchema);
        JsonNode argumentsNode = readTree(toolInput);

        if (schemaNode == null || !(argumentsNode instanceof ObjectNode objectNode)) {
            return toolInput;
        }

        return normalizeProperties(schemaNode, objectNode) ? JsonUtils.write(objectNode) : toolInput;
    }

    private static @Nullable String getContainerType(JsonNode schemaNode) {
        JsonNode typeNode = schemaNode.path("type");
        Set<String> types = new HashSet<>();

        if (typeNode.isString()) {
            types.add(typeNode.asString());
        } else if (typeNode.isArray()) {
            for (JsonNode memberNode : typeNode) {
                types.add(memberNode.asString());
            }

            types.remove(NULL_TYPE);
        }

        if (types.equals(Set.of(ARRAY_TYPE))) {
            return ARRAY_TYPE;
        }

        return types.equals(Set.of(OBJECT_TYPE)) ? OBJECT_TYPE : null;
    }

    private static boolean isOfType(@Nullable JsonNode valueNode, String containerType) {
        return ARRAY_TYPE.equals(containerType)
            ? valueNode instanceof ArrayNode : valueNode instanceof ObjectNode;
    }

    private static boolean normalizeChildren(JsonNode schemaNode, JsonNode valueNode) {
        if (valueNode instanceof ArrayNode arrayNode) {
            return normalizeItems(schemaNode, arrayNode);
        }

        return valueNode instanceof ObjectNode objectNode && normalizeProperties(schemaNode, objectNode);
    }

    private static boolean normalizeItems(JsonNode schemaNode, ArrayNode arrayNode) {
        JsonNode itemsNode = schemaNode.path("items");
        boolean changed = false;

        for (int index = 0; index < arrayNode.size(); index++) {
            JsonNode itemNode = arrayNode.get(index);
            JsonNode parsedNode = parse(itemsNode, itemNode);

            if (parsedNode != itemNode) {
                arrayNode.set(index, parsedNode);

                changed = true;
            }

            changed |= normalizeChildren(itemsNode, parsedNode);
        }

        return changed;
    }

    private static boolean normalizeProperties(JsonNode schemaNode, ObjectNode objectNode) {
        JsonNode propertiesNode = schemaNode.path("properties");
        boolean changed = false;

        List<Map.Entry<String, JsonNode>> entries = new ArrayList<>(objectNode.properties());

        for (Map.Entry<String, JsonNode> entry : entries) {
            JsonNode propertyNode = propertiesNode.path(entry.getKey());
            JsonNode valueNode = entry.getValue();

            JsonNode parsedNode = parse(propertyNode, valueNode);

            if (parsedNode != valueNode) {
                objectNode.set(entry.getKey(), parsedNode);

                changed = true;
            }

            changed |= normalizeChildren(propertyNode, parsedNode);
        }

        return changed;
    }

    private static JsonNode parse(JsonNode schemaNode, JsonNode valueNode) {
        String containerType = getContainerType(schemaNode);

        if (containerType == null || !valueNode.isString()) {
            return valueNode;
        }

        JsonNode parsedNode = readTree(valueNode.asString());

        return parsedNode != null && isOfType(parsedNode, containerType) ? parsedNode : valueNode;
    }

    private static @Nullable JsonNode readTree(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return null;
        }

        try {
            return JsonUtils.readTreeWithExactDecimals(json);
        } catch (JacksonException exception) {
            return null;
        }
    }
}
