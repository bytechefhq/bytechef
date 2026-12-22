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
import com.bytechef.platform.component.domain.DynamicPropertiesProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.OptionsDataSource;
import com.bytechef.platform.component.domain.OptionsDataSourceAware;
import com.bytechef.platform.component.domain.PropertiesDataSource;
import com.bytechef.platform.domain.BaseProperty;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
final class DependentParameters {

    private final List<DeclaredParameter> declaredParameters = new ArrayList<>();

    private DependentParameters() {
    }

    static DependentParameters of(List<? extends BaseProperty> properties, JsonNode parametersJsonNode) {
        DependentParameters dependentParameters = new DependentParameters();

        dependentParameters.addFields(WorkflowParameterPath.root(), properties, parametersJsonNode);

        return dependentParameters;
    }

    /**
     * Returns the parameters that other parameters depend on, in the order they are declared.
     */
    List<WorkflowParameterPath> getLookupPaths() {
        return declaredParameters.stream()
            .map(DeclaredParameter::path)
            .filter(path -> declaredParameters.stream()
                .anyMatch(declaredParameter -> declaredParameter.dependsOn(path)))
            .toList();
    }

    Set<WorkflowParameterPath> find(WorkflowParameterPath changedPath) {
        Set<WorkflowParameterPath> dependentPaths = new LinkedHashSet<>();
        Deque<WorkflowParameterPath> pathsToCheck = new ArrayDeque<>();

        pathsToCheck.add(changedPath);

        while (!pathsToCheck.isEmpty()) {
            WorkflowParameterPath currentPath = pathsToCheck.removeFirst();

            for (DeclaredParameter declaredParameter : declaredParameters) {
                WorkflowParameterPath path = declaredParameter.path();

                if (!changedPath.equals(path) && declaredParameter.dependsOn(currentPath) &&
                    dependentPaths.add(path)) {

                    pathsToCheck.add(path);
                }
            }
        }

        return dependentPaths;
    }

    private void addFields(
        WorkflowParameterPath parentPath, List<? extends BaseProperty> properties, JsonNode parentJsonNode) {

        for (BaseProperty property : properties) {
            String name = property.getName();

            if (name != null) {
                add(parentPath.field(name), property, parentJsonNode.path(name));
            }
        }
    }

    private void add(WorkflowParameterPath path, BaseProperty property, JsonNode valueJsonNode) {
        declaredParameters.add(new DeclaredParameter(path, getLookupDependsOn(property)));

        if (property instanceof ObjectProperty objectProperty) {
            addFields(path, objectProperty.getProperties(), valueJsonNode);
        } else if (property instanceof ArrayProperty arrayProperty && valueJsonNode.isArray()) {
            for (int index = 0; index < valueJsonNode.size(); index++) {
                for (BaseProperty itemProperty : arrayProperty.getItems()) {
                    add(path.item(index), itemProperty, valueJsonNode.get(index));
                }
            }
        }
    }

    private static List<String> getLookupDependsOn(BaseProperty property) {
        if (property instanceof OptionsDataSourceAware optionsDataSourceAware) {
            OptionsDataSource optionsDataSource = optionsDataSourceAware.getOptionsDataSource();

            return optionsDataSource == null ? List.of() : optionsDataSource.getOptionsLookupDependsOn();
        }

        if (property instanceof DynamicPropertiesProperty dynamicPropertiesProperty) {
            PropertiesDataSource propertiesDataSource = dynamicPropertiesProperty.getPropertiesDataSource();

            return propertiesDataSource == null ? List.of() : propertiesDataSource.getPropertiesLookupDependsOn();
        }

        return List.of();
    }

    private record DeclaredParameter(WorkflowParameterPath path, List<String> lookupDependsOn) {

        boolean dependsOn(WorkflowParameterPath otherPath) {
            return lookupDependsOn.contains(otherPath.toDefinitionPath()) && path.hasSameIndexesAs(otherPath);
        }
    }
}
