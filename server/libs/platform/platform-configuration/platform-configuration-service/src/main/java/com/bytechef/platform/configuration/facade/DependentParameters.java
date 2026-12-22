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

import com.bytechef.platform.component.domain.DynamicPropertiesProperty;
import com.bytechef.platform.component.domain.OptionsDataSource;
import com.bytechef.platform.component.domain.OptionsDataSourceAware;
import com.bytechef.platform.component.domain.PropertiesDataSource;
import com.bytechef.platform.domain.BaseProperty;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class DependentParameters {

    private DependentParameters() {
    }

    static Set<String> find(List<? extends BaseProperty> properties, String parameterName) {
        Set<String> dependentNames = new LinkedHashSet<>();
        Deque<String> namesToCheck = new ArrayDeque<>();

        namesToCheck.add(parameterName);

        while (!namesToCheck.isEmpty()) {
            String currentName = namesToCheck.removeFirst();

            for (BaseProperty property : properties) {
                String propertyName = property.getName();

                if (!parameterName.equals(propertyName) && getLookupDependsOn(property).contains(currentName) &&
                    dependentNames.add(propertyName)) {

                    namesToCheck.add(propertyName);
                }
            }
        }

        return dependentNames;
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
}
