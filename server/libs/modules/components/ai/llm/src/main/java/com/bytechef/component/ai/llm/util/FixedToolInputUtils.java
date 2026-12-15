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

import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.ValueProperty;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class FixedToolInputUtils {

    private static final int MAX_VALUE_LENGTH = 200;

    private FixedToolInputUtils() {
    }

    public static @Nullable String describeFixedInputs(
        ClusterElement clusterElement, @Nullable ClusterElementDefinition clusterElementDefinition) {

        if (clusterElementDefinition == null || clusterElementDefinition.isToolsProvider()) {
            return null;
        }

        Map<String, ?> parameters = clusterElement.getParameters();

        List<String> fixedInputs = new ArrayList<>();

        for (Property property : clusterElementDefinition.getProperties()) {
            if (property.getHidden() || isSensitive(property)) {
                continue;
            }

            String value = toText(parameters.get(property.getName()));

            if (value != null) {
                fixedInputs.add(property.getName() + ": " + value);
            }
        }

        return fixedInputs.isEmpty() ? null : String.join("\n", fixedInputs);
    }

    private static boolean isSensitive(Property property) {
        if (!(property instanceof ValueProperty<?> valueProperty)) {
            return false;
        }

        ControlType controlType = valueProperty.getControlType();

        return controlType == ControlType.PASSWORD || controlType == ControlType.CODE_EDITOR;
    }

    private static @Nullable String toText(@Nullable Object value) {
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }

        if (!(value instanceof String string) || string.isBlank() || string.contains("fromAi(")) {
            return null;
        }

        return StringUtils.abbreviate(StringUtils.normalizeSpace(string), MAX_VALUE_LENGTH);
    }
}
