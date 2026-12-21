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

package com.bytechef.platform.configuration.output;

import com.bytechef.component.definition.Property.Type;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.Property;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class SampleOutputSchemaMatcher {

    private static final int MAX_MISMATCHES = 10;

    private SampleOutputSchemaMatcher() {
    }

    public static List<String> findMismatches(Property outputSchema, @Nullable Object sampleOutput) {
        List<String> mismatches = new ArrayList<>();

        collectMismatches(outputSchema, sampleOutput, "", mismatches);

        return mismatches;
    }

    private static void collectMismatches(
        Property property, @Nullable Object value, String path, List<String> mismatches) {

        if (value == null || mismatches.size() >= MAX_MISMATCHES) {
            return;
        }

        switch (property) {
            case ObjectProperty objectProperty -> collectObjectMismatches(objectProperty, value, path, mismatches);
            case ArrayProperty arrayProperty -> collectArrayMismatches(arrayProperty, value, path, mismatches);
            default -> {
                if (!isOfType(property.getType(), value)) {
                    addMismatch(
                        mismatches, "%s must be %s, not %s".formatted(
                            describe(path), describe(property.getType()), describeValue(value)));
                }
            }
        }
    }

    private static void collectObjectMismatches(
        ObjectProperty objectProperty, Object value, String path, List<String> mismatches) {

        if (!(value instanceof Map<?, ?> map)) {
            addMismatch(mismatches, "%s must be an object, not %s".formatted(describe(path), describeValue(value)));

            return;
        }

        List<? extends Property> properties = objectProperty.getProperties();

        if (properties.isEmpty()) {
            return;
        }

        Set<String> propertyNames = new HashSet<>();

        for (Property property : properties) {
            String name = property.getName();

            propertyNames.add(name);

            String childPath = path.isEmpty() ? name : path + "." + name;

            if (map.containsKey(name)) {
                collectMismatches(property, map.get(name), childPath, mismatches);
            } else if (property.getRequired()) {
                addMismatch(mismatches, "required field '%s' is missing".formatted(childPath));
            }
        }

        List<? extends Property> additionalProperties = objectProperty.getAdditionalProperties();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String name = String.valueOf(entry.getKey());

            if (propertyNames.contains(name)) {
                continue;
            }

            String childPath = path.isEmpty() ? name : path + "." + name;

            if (additionalProperties.isEmpty()) {
                addMismatch(mismatches, "field '%s' is not in the output schema".formatted(childPath));
            } else if (additionalProperties.size() == 1) {
                collectMismatches(additionalProperties.getFirst(), entry.getValue(), childPath, mismatches);
            }
        }
    }

    private static void collectArrayMismatches(
        ArrayProperty arrayProperty, Object value, String path, List<String> mismatches) {

        if (!(value instanceof List<?> list)) {
            addMismatch(mismatches, "%s must be an array, not %s".formatted(describe(path), describeValue(value)));

            return;
        }

        List<? extends Property> items = arrayProperty.getItems();

        if (items.size() != 1) {
            return;
        }

        Property itemProperty = items.getFirst();

        for (int index = 0; index < list.size(); index++) {
            collectMismatches(itemProperty, list.get(index), path + "[" + index + "]", mismatches);
        }
    }

    private static boolean isOfType(Type type, Object value) {
        return switch (type) {
            case BOOLEAN -> value instanceof Boolean;
            case DATE, DATE_TIME, STRING, TIME -> value instanceof String;
            case FILE_ENTRY -> value instanceof Map;
            case INTEGER -> value instanceof Integer || value instanceof Long;
            case NUMBER -> value instanceof Number;
            default -> true;
        };
    }

    private static void addMismatch(List<String> mismatches, String mismatch) {
        if (mismatches.size() < MAX_MISMATCHES) {
            mismatches.add(mismatch);
        }
    }

    private static String describe(String path) {
        return path.isEmpty() ? "the output" : "field '" + path + "'";
    }

    private static String describe(Type type) {
        return switch (type) {
            case DATE, DATE_TIME, STRING, TIME -> "a string";
            case FILE_ENTRY -> "a file object";
            case INTEGER -> "an integer";
            default -> "a " + type.name()
                .toLowerCase();
        };
    }

    private static String describeValue(Object value) {
        return switch (value) {
            case Boolean _ -> "a boolean";
            case List<?> _ -> "an array";
            case Map<?, ?> _ -> "an object";
            case Number _ -> "a number";
            case String _ -> "a string";
            default -> "a " + value.getClass()
                .getSimpleName();
        };
    }
}
