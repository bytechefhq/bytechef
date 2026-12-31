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

package com.bytechef.platform.ai.tool.util;

import com.bytechef.platform.component.allowlist.AllowedComponentUtils;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public final class AllowedComponentNamesUtils {

    public static final String TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY = "allowedComponentNames";

    private AllowedComponentNamesUtils() {
    }

    @SuppressWarnings("unchecked")
    public static @Nullable Set<String> getAllowedComponentNames(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        if (context == null) {
            return null;
        }

        Object value = context.get(TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY);

        if (value instanceof Set<?> set && !set.isEmpty()) {
            return (Set<String>) set;
        }

        return null;
    }

    public static boolean isAllowed(@Nullable String componentName, @Nullable ToolContext toolContext) {
        Set<String> allowedComponentNames = getAllowedComponentNames(toolContext);

        return allowedComponentNames == null || componentName == null ||
            allowedComponentNames.contains(componentName);
    }

    public static <T> List<T> filter(
        List<T> items, Function<T, @Nullable String> componentNameFunction, @Nullable ToolContext toolContext) {

        Set<String> allowedComponentNames = getAllowedComponentNames(toolContext);

        if (allowedComponentNames == null) {
            return items;
        }

        List<T> filteredItems = new ArrayList<>();

        for (T item : items) {
            String componentName = componentNameFunction.apply(item);

            if (componentName == null || allowedComponentNames.contains(componentName)) {
                filteredItems.add(item);
            }
        }

        return filteredItems;
    }

    public static List<String> getDisallowedComponentNames(
        @Nullable String definition, @Nullable ToolContext toolContext,
        ComponentDefinitionFacade componentDefinitionFacade) {

        Set<String> allowedComponentNames = getAllowedComponentNames(toolContext);

        if (allowedComponentNames == null) {
            return List.of();
        }

        return AllowedComponentUtils.getDisallowedComponentNames(
            definition, allowedComponentNames,
            componentName -> isConnectionRequired(componentName, componentDefinitionFacade));
    }

    public static String getNotAllowedMessage(Collection<String> componentNames) {
        return AllowedComponentUtils.getNotAllowedMessage(componentNames);
    }

    private static boolean isConnectionRequired(
        String componentName, ComponentDefinitionFacade componentDefinitionFacade) {

        Optional<ComponentDefinition> componentDefinitionOptional = componentDefinitionFacade.fetchComponentDefinition(
            componentName, null);

        return componentDefinitionOptional.map(ComponentDefinition::isConnectionRequired)
            .orElse(false);
    }
}
