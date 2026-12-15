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

package com.bytechef.component.ai.llm.util;

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.ObfuscateUtils;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.ai.tool.util.ToolPropertyUtils;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.ValueProperty;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * Describes the inputs a user has set on an agent's tool, for the model and for the person who approves a call.
 *
 * @author Ivica Cardic
 */
public final class FixedToolInputUtils {

    private static final int MAX_VALUE_LENGTH = 200;
    private static final String NOT_SHOWN = "(set, not shown)";
    private static final Pattern URL_QUERY_PATTERN = Pattern.compile(
        "(?i)(?<![a-z0-9+.-])([a-z][a-z0-9+.-]*+://[^?\\s]*)\\?\\S*");
    private static final Pattern URL_USER_INFO_PATTERN = Pattern.compile(
        "(?i)(?<![a-z0-9+.-])([a-z][a-z0-9+.-]*+://)[^/?#\\s]*@");

    private FixedToolInputUtils() {
    }

    /**
     * Lists every input that has a value the model does not choose, one per line. A secret, code or nested value is
     * named without its value.
     */
    public static @Nullable String describeFixedInputs(
        ClusterElement clusterElement, ClusterElementDefinition clusterElementDefinition) {

        if (clusterElementDefinition.isToolsProvider()) {
            return null;
        }

        List<? extends Property> properties = ToolPropertyUtils.withoutToolOverrideProperties(
            clusterElementDefinition.getProperties());

        Set<String> sensitiveNames = properties.stream()
            .filter(FixedToolInputUtils::isSensitive)
            .map(Property::getName)
            .collect(Collectors.toSet());

        Map<String, ?> parameters = clusterElement.getParameters();

        Map<String, String> fixedInputs = new LinkedHashMap<>();

        for (Property property : properties) {
            String name = property.getName();
            Object value = parameters.get(name);

            if (!property.getHidden() && isFixed(value)) {
                fixedInputs.put(name, sensitiveNames.contains(name) ? NOT_SHOWN : toText(value));
            }
        }

        if (fixedInputs.isEmpty()) {
            return null;
        }

        return fixedInputs.entrySet()
            .stream()
            .map(entry -> entry.getKey() + ": " + entry.getValue())
            .collect(Collectors.joining("\n"));
    }

    private static boolean isFixed(@Nullable Object value) {
        return switch (value) {
            case null -> false;
            case FromAiResult ignored -> false;
            case String string -> !string.isBlank() && !string.contains("fromAi(");
            case List<?> list -> list.stream()
                .anyMatch(FixedToolInputUtils::isFixed);
            case Map<?, ?> map -> !ConvertUtils.canConvert(map, FromAiResult.class) && map.values()
                .stream()
                .anyMatch(FixedToolInputUtils::isFixed);
            default -> true;
        };
    }

    private static boolean isSensitive(Property property) {
        if (ObfuscateUtils.isSensitiveKey(property.getName())) {
            return true;
        }

        if (!(property instanceof ValueProperty<?> valueProperty)) {
            return false;
        }

        ControlType controlType = valueProperty.getControlType();

        return controlType == ControlType.PASSWORD || controlType == ControlType.CODE_EDITOR;
    }

    private static String toText(Object value) {
        if (value instanceof Map<?, ?>) {
            return NOT_SHOWN;
        }

        if (!(value instanceof List<?> list)) {
            return toShownText(String.valueOf(value));
        }

        List<?> fixedItems = list.stream()
            .filter(FixedToolInputUtils::isFixed)
            .toList();

        if (fixedItems.stream()
            .anyMatch(item -> item instanceof Map<?, ?> || item instanceof List<?>)) {

            return NOT_SHOWN;
        }

        return toShownText(
            fixedItems.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", ")));
    }

    private static String toShownText(String value) {
        Matcher urlUserInfoMatcher = URL_USER_INFO_PATTERN.matcher(value);

        Matcher urlQueryMatcher = URL_QUERY_PATTERN.matcher(urlUserInfoMatcher.replaceAll("$1"));

        String text = urlQueryMatcher.replaceAll("$1?(not shown)");

        return StringUtils.abbreviate(StringUtils.normalizeSpace(text), MAX_VALUE_LENGTH);
    }
}
