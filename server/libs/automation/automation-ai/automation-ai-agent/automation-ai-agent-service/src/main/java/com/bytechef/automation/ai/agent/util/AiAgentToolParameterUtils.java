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

package com.bytechef.automation.ai.agent.util;

import com.bytechef.component.definition.Property.Type;
import com.bytechef.platform.component.domain.IntegerProperty;
import com.bytechef.platform.component.domain.NumberProperty;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.ValueProperty;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * Hands the required tool inputs nobody set over to the agent's model. A tool's input schema contains only its
 * {@code fromAi} parameters, so a required input left empty would otherwise reach the tool as a missing value. Inputs
 * that choose what the tool runs stay empty, because the model must not pick the workflow or agent a tool calls.
 *
 * @author Ivica Cardic
 */
final class AiAgentToolParameterUtils {

    private static final Set<String> CONFIGURATION_INPUT_NAMES = Set.of(
        "agentUuid", "toolDescription", "toolName", "workflowUuid");

    private static final Set<Type> MODEL_SUPPLIED_TYPES = EnumSet.of(
        Type.ARRAY, Type.BOOLEAN, Type.DATE, Type.DATE_TIME, Type.INTEGER, Type.NUMBER, Type.OBJECT, Type.STRING,
        Type.TIME);

    private AiAgentToolParameterUtils() {
    }

    static Map<String, Object> addModelSuppliedInputs(
        Map<String, ?> parameters, List<? extends Property> properties) {

        Map<String, Object> toolParameters = new LinkedHashMap<>(parameters);

        for (Property property : properties) {
            String name = property.getName();

            if (name == null || !isUnset(toolParameters.get(name)) || !isModelSupplied(property)) {
                continue;
            }

            toolParameters.put(name, toFromAiExpression(name, property));
        }

        return toolParameters;
    }

    private static boolean isModelSupplied(Property property) {
        return property.getRequired() && !property.getHidden() &&
            !CONFIGURATION_INPUT_NAMES.contains(property.getName()) &&
            MODEL_SUPPLIED_TYPES.contains(property.getType());
    }

    private static boolean isUnset(@Nullable Object value) {
        return value == null || "".equals(value);
    }

    private static String toFromAiExpression(String name, Property property) {
        List<String> entries = new ArrayList<>();

        String description = getDescription(property);

        if (description != null) {
            entries.add("'description': " + toLiteral(description));
        }

        Object defaultValue = property instanceof ValueProperty<?> valueProperty
            ? valueProperty.getDefaultValue() : null;

        if (isScalar(defaultValue)) {
            entries.add("'defaultValue': " + toLiteral(defaultValue));
        }

        List<Option> options = getOptions(property);

        if (!options.isEmpty()) {
            String optionValues = options.stream()
                .map(Option::getValue)
                .map(AiAgentToolParameterUtils::toLiteral)
                .collect(Collectors.joining(", "));

            entries.add("'options': {" + optionValues + "}");
        }

        entries.add("'required': " + StringUtils.isBlank(property.getDisplayCondition()));

        return "=fromAi('%s', '%s', {%s})".formatted(name, property.getType(), String.join(", ", entries));
    }

    private static @Nullable String getDescription(Property property) {
        if (StringUtils.isNotBlank(property.getDescription())) {
            return property.getDescription();
        }

        return property instanceof ValueProperty<?> valueProperty
            ? StringUtils.trimToNull(valueProperty.getLabel()) : null;
    }

    private static List<Option> getOptions(Property property) {
        List<Option> options = switch (property) {
            case IntegerProperty integerProperty -> integerProperty.getOptions();
            case NumberProperty numberProperty -> numberProperty.getOptions();
            case StringProperty stringProperty -> stringProperty.getOptions();
            default -> null;
        };

        return options == null ? List.of() : options;
    }

    private static boolean isScalar(@Nullable Object value) {
        if (value instanceof String string) {
            return !string.isEmpty() && !string.startsWith("=");
        }

        return value instanceof Boolean || value instanceof Number;
    }

    private static String toLiteral(@Nullable Object value) {
        return "'" + StringUtils.replace(String.valueOf(value), "'", "''") + "'";
    }
}
