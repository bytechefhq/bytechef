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

import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.domain.BaseProperty;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
final class UndeclaredParameters {

    private final JsonNode previousParametersJsonNode;
    private final Set<String> toolParameters;
    private final List<String> messages = new ArrayList<>();

    private UndeclaredParameters(JsonNode previousParametersJsonNode, Set<String> toolParameters) {
        this.previousParametersJsonNode = previousParametersJsonNode;
        this.toolParameters = toolParameters;
    }

    /**
     * Returns a message for every parameter that is new and that the properties do not declare.
     */
    static List<String> find(
        List<? extends BaseProperty> properties, JsonNode parametersJsonNode, JsonNode previousParametersJsonNode,
        Set<String> toolParameters) {

        UndeclaredParameters undeclaredParameters = new UndeclaredParameters(
            previousParametersJsonNode, toolParameters);

        undeclaredParameters.checkFields(WorkflowParameterPath.root(), "it", properties, parametersJsonNode);

        return undeclaredParameters.messages;
    }

    private void checkFields(
        WorkflowParameterPath parentPath, String parentLabel, List<? extends BaseProperty> properties,
        JsonNode parentJsonNode) {

        Map<String, BaseProperty> propertiesByName = new LinkedHashMap<>();

        for (BaseProperty property : properties) {
            if (property.getName() != null) {
                propertiesByName.put(property.getName(), property);
            }
        }

        for (Map.Entry<String, JsonNode> entry : parentJsonNode.properties()) {
            String name = entry.getKey();
            WorkflowParameterPath path = parentPath.field(name);
            BaseProperty property = propertiesByName.get(name);

            if (property != null) {
                checkValue(path, property, entry.getValue());
            } else if (!path.isSet(previousParametersJsonNode) && !toolParameters.contains(path.toString())) {
                messages.add(
                    "'" + path + "' is not a declared parameter; " + parentLabel + " " +
                        (propertiesByName.isEmpty()
                            ? "takes no parameters" : "has " + String.join(", ", propertiesByName.keySet()))
                        +
                        ". Delete '" + path + "' if it is a mistake");
            }
        }
    }

    private void checkValue(WorkflowParameterPath path, BaseProperty property, JsonNode valueJsonNode) {
        if (property instanceof ObjectProperty objectProperty) {
            List<? extends BaseProperty> properties = objectProperty.getProperties();
            List<? extends BaseProperty> additionalProperties = objectProperty.getAdditionalProperties();

            if (!properties.isEmpty() && additionalProperties.isEmpty()) {
                checkFields(path, "'" + path + "'", properties, valueJsonNode);
            }
        } else if (property instanceof ArrayProperty arrayProperty && valueJsonNode.isArray()) {
            List<? extends BaseProperty> items = arrayProperty.getItems();

            if (items.size() == 1) {
                for (int index = 0; index < valueJsonNode.size(); index++) {
                    checkValue(path.item(index), items.getFirst(), valueJsonNode.get(index));
                }
            }
        }
    }
}
