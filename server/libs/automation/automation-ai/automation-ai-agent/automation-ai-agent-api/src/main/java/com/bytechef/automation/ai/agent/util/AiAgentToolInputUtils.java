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
 * @author Ivica Cardic
 */
public final class AiAgentToolInputUtils {

    private static final Set<String> CONFIGURATION_INPUT_NAMES = Set.of(
        "agentUuid", "toolDescription", "toolName", "workflowUuid");

    private static final Set<Type> MODEL_FILLABLE_TYPES = EnumSet.of(
        Type.ARRAY, Type.BOOLEAN, Type.DATE, Type.DATE_TIME, Type.INTEGER, Type.NUMBER, Type.OBJECT, Type.STRING,
        Type.TIME);

    private AiAgentToolInputUtils() {
    }

    public static Map<String, Object> addModelFilledInputs(
        Map<String, ?> fixedInputs, List<? extends Property> properties, @Nullable List<String> modelFilledInputs) {

        Map<String, Object> toolParameters = new LinkedHashMap<>(fixedInputs);

        for (Property property : properties) {
            String name = property.getName();

            if (name == null || !isUnset(toolParameters.get(name)) || !isModelFillable(property)) {
                continue;
            }

            boolean listed = modelFilledInputs != null && modelFilledInputs.contains(name);

            if (listed || (property.getRequired() && (modelFilledInputs == null || !needsDecision(property)))) {
                toolParameters.put(name, toFromAiExpression(name, property));
            }
        }

        return toolParameters;
    }

    public static List<Property> getInputsToDecide(List<? extends Property> properties) {
        return properties.stream()
            .filter(AiAgentToolInputUtils::needsDecision)
            .map(property -> (Property) property)
            .toList();
    }

    public static @Nullable String getDescription(Property property) {
        if (StringUtils.isNotBlank(property.getDescription())) {
            return property.getDescription();
        }

        return property instanceof ValueProperty<?> valueProperty
            ? StringUtils.trimToNull(valueProperty.getLabel()) : null;
    }

    public static List<String> getFixedAndModelFilledInputNames(
        Map<String, ?> fixedInputs, List<String> modelFilledInputs) {

        return modelFilledInputs.stream()
            .filter(name -> !isUnset(fixedInputs.get(name)))
            .toList();
    }

    public static List<String> getModelFillableInputNames(List<? extends Property> properties) {
        return properties.stream()
            .filter(AiAgentToolInputUtils::isModelFillable)
            .map(Property::getName)
            .toList();
    }

    public static List<String> getUndecidedInputNames(
        Map<String, ?> fixedInputs, @Nullable List<String> modelFilledInputs, List<? extends Property> properties) {

        return properties.stream()
            .filter(AiAgentToolInputUtils::needsDecision)
            .map(Property::getName)
            .filter(name -> isUnset(fixedInputs.get(name)))
            .filter(name -> modelFilledInputs == null || !modelFilledInputs.contains(name))
            .toList();
    }

    public static List<Option> getOptions(Property property) {
        List<Option> options = switch (property) {
            case IntegerProperty integerProperty -> integerProperty.getOptions();
            case NumberProperty numberProperty -> numberProperty.getOptions();
            case StringProperty stringProperty -> stringProperty.getOptions();
            default -> null;
        };

        return options == null ? List.of() : options;
    }

    private static boolean isModelFillable(Property property) {
        return !property.getHidden() && !CONFIGURATION_INPUT_NAMES.contains(property.getName()) &&
            MODEL_FILLABLE_TYPES.contains(property.getType());
    }

    private static boolean needsDecision(Property property) {
        return property.getRequired() && isModelFillable(property) && !property.getAdvancedOption() &&
            StringUtils.isBlank(property.getDisplayCondition()) && !hasDefaultValue(property);
    }

    private static boolean hasDefaultValue(Property property) {
        return property instanceof ValueProperty<?> valueProperty && isScalar(valueProperty.getDefaultValue());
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
                .map(AiAgentToolInputUtils::toLiteral)
                .collect(Collectors.joining(", "));

            entries.add("'options': {" + optionValues + "}");
        }

        entries.add(
            "'required': " + (property.getRequired() && StringUtils.isBlank(property.getDisplayCondition())));

        return "=fromAi('%s', '%s', {%s})".formatted(name, property.getType(), String.join(", ", entries));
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
