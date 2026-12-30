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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.definition.ClusterRootComponentDefinition;
import com.bytechef.platform.component.exception.ClusterElementDefinitionErrorType;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class ClusterElementEnabledChecker {

    static final String CHECK_FAILED_TEXT =
        "The step was not run because ByteChef could not check whether an administrator disabled one of its elements. "
            +
            "Try again later.";

    private static final Logger log = LoggerFactory.getLogger(ClusterElementEnabledChecker.class);

    private static final Set<String> SKIPPED_TYPE_KEYS = Set.of(APPROVAL_CHANNELS.key(), TYPING_INDICATORS.key());

    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final List<ComponentVisibilityProvider> componentVisibilityProviders;

    ClusterElementEnabledChecker(
        ComponentDefinitionRegistry componentDefinitionRegistry,
        List<ComponentVisibilityProvider> componentVisibilityProviders) {

        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.componentVisibilityProviders = componentVisibilityProviders;
    }

    @SuppressWarnings("PMD.PreserveStackTrace")
    void checkClusterElementsEnabled(
        String componentName, int componentVersion, String actionName, @Nullable Map<String, ?> extensions) {

        if (componentVisibilityProviders.isEmpty() || !hasClusterElements(extensions)) {
            return;
        }

        try {
            Optional<ComponentDefinition> componentDefinitionOptional =
                componentDefinitionRegistry.fetchComponentDefinition(componentName, componentVersion);

            List<ClusterElementType> clusterElementTypes = componentDefinitionOptional
                .map(componentDefinition -> getActionClusterElementTypes(componentDefinition, actionName))
                .orElse(null);

            checkChildren("this step", clusterElementTypes, extensions);
        } catch (ComponentDisabledException componentDisabledException) {
            throw componentDisabledException;
        } catch (RuntimeException exception) {
            log.warn(
                "Could not check whether an element of {}/{} is disabled", componentName, actionName, exception);

            throw new IllegalStateException(CHECK_FAILED_TEXT);
        }
    }

    private void checkChildren(
        String parentLabel, @Nullable List<ClusterElementType> clusterElementTypes, Map<String, ?> extensions) {

        Map<String, Object> clusterElementMap = new TreeMap<>(ClusterElementMap.of(extensions));

        for (Map.Entry<String, Object> entry : clusterElementMap.entrySet()) {
            String typeKey = entry.getKey();

            if (SKIPPED_TYPE_KEYS.contains(typeKey)) {
                continue;
            }

            Optional<ClusterElementType> clusterElementTypeOptional = fetchClusterElementType(
                clusterElementTypes, typeKey);

            if (clusterElementTypes != null && clusterElementTypeOptional.isEmpty()) {
                log.debug("Skipping '{}' of {}, which takes no such elements", typeKey, parentLabel);

                continue;
            }

            String typeLabel = clusterElementTypeOptional.map(ClusterElementType::label)
                .orElse(typeKey);

            List<?> clusterElements = entry.getValue() instanceof List<?> list ? list : List.of(entry.getValue());

            for (Object clusterElement : clusterElements) {
                if (typeKey.equals(TOOLS.key())) {
                    checkTool((ClusterElement) clusterElement);
                } else {
                    checkClusterElement((ClusterElement) clusterElement, typeLabel, parentLabel);
                }
            }
        }
    }

    private void checkClusterElement(ClusterElement clusterElement, String typeLabel, String parentLabel) {
        String componentName = clusterElement.getComponentName();

        if (!isComponentVisible(componentName)) {
            throw new ComponentDisabledException(
                "The %s element '%s' of %s uses the component '%s', which is disabled by an administrator.".formatted(
                    typeLabel, clusterElement.getWorkflowNodeName(), parentLabel, componentName),
                ClusterElementDefinitionErrorType.COMPONENT_DISABLED);
        }

        String actionName = clusterElement.getClusterElementName();

        if (actionName != null && !isActionVisible(componentName, actionName)) {
            throw new ComponentDisabledException(
                ("The %s element '%s' of %s uses the action '%s' of the component '%s', which is disabled by an " +
                    "administrator.").formatted(
                        typeLabel, clusterElement.getWorkflowNodeName(), parentLabel, actionName, componentName),
                ClusterElementDefinitionErrorType.ACTION_DISABLED);
        }

        checkNestedClusterElements(clusterElement, fetchComponentDefinition(clusterElement));
    }

    private void checkTool(ClusterElement clusterElement) {
        String componentName = clusterElement.getComponentName();

        if (!hasClusterElements(clusterElement.getExtensions()) || !isComponentVisible(componentName)) {
            return;
        }

        Optional<ComponentDefinition> componentDefinitionOptional = fetchComponentDefinition(clusterElement);

        String actionName = componentDefinitionOptional
            .flatMap(componentDefinition -> fetchToolActionName(componentDefinition, clusterElement))
            .orElse(clusterElement.getClusterElementName());

        if (actionName != null && !isActionVisible(componentName, actionName)) {
            return;
        }

        checkNestedClusterElements(clusterElement, componentDefinitionOptional);
    }

    private void checkNestedClusterElements(
        ClusterElement clusterElement, Optional<ComponentDefinition> componentDefinitionOptional) {

        Map<String, ?> extensions = clusterElement.getExtensions();

        if (!hasClusterElements(extensions)) {
            return;
        }

        List<ClusterElementType> clusterElementTypes = componentDefinitionOptional
            .map(
                componentDefinition -> getNestedClusterElementTypes(
                    componentDefinition, clusterElement.getClusterElementName()))
            .orElse(null);

        checkChildren("'%s'".formatted(clusterElement.getWorkflowNodeName()), clusterElementTypes, extensions);
    }

    private Optional<ComponentDefinition> fetchComponentDefinition(ClusterElement clusterElement) {
        return componentDefinitionRegistry.fetchComponentDefinition(
            clusterElement.getComponentName(), clusterElement.getComponentVersion());
    }

    private static Optional<ClusterElementType> fetchClusterElementType(
        @Nullable List<ClusterElementType> clusterElementTypes, String typeKey) {

        if (clusterElementTypes == null) {
            return Optional.empty();
        }

        return clusterElementTypes.stream()
            .filter(clusterElementType -> typeKey.equals(clusterElementType.key()))
            .findFirst();
    }

    private static Optional<String> fetchToolActionName(
        ComponentDefinition componentDefinition, ClusterElement clusterElement) {

        List<ClusterElementDefinition<?>> clusterElementDefinitions = componentDefinition.getClusterElements();
        String clusterElementName = clusterElement.getClusterElementName();

        return clusterElementDefinitions.stream()
            .filter(
                clusterElementDefinition -> clusterElementDefinition.getName()
                    .equals(clusterElementName))
            .findFirst()
            .map(ClusterElementDefinitionServiceImpl::getToolActionName);
    }

    private static List<ClusterElementType> filterClusterElementTypes(
        List<ClusterElementType> clusterElementTypes, @Nullable List<String> namesOrKeys) {

        if (namesOrKeys == null) {
            return clusterElementTypes;
        }

        return clusterElementTypes.stream()
            .filter(
                clusterElementType -> namesOrKeys.contains(clusterElementType.name()) ||
                    namesOrKeys.contains(clusterElementType.key()))
            .toList();
    }

    private static List<ClusterElementType> getActionClusterElementTypes(
        ComponentDefinition componentDefinition, String actionName) {

        if (!(componentDefinition instanceof ClusterRootComponentDefinition clusterRootComponentDefinition)) {
            return List.of();
        }

        Map<String, List<String>> actionClusterElementTypes =
            clusterRootComponentDefinition.getActionClusterElementTypes();

        return filterClusterElementTypes(
            clusterRootComponentDefinition.getClusterElementTypes(), actionClusterElementTypes.get(actionName));
    }

    private static List<ClusterElementType> getNestedClusterElementTypes(
        ComponentDefinition componentDefinition, @Nullable String clusterElementName) {

        if (!(componentDefinition instanceof ClusterRootComponentDefinition clusterRootComponentDefinition)) {
            return List.of();
        }

        List<ClusterElementType> clusterElementTypes = clusterRootComponentDefinition.getClusterElementTypes();

        if (clusterElementName == null) {
            return clusterElementTypes;
        }

        Map<String, List<String>> nestedClusterElementTypes =
            clusterRootComponentDefinition.getClusterElementClusterElementTypes();

        return filterClusterElementTypes(clusterElementTypes, nestedClusterElementTypes.get(clusterElementName));
    }

    private static boolean hasClusterElements(@Nullable Map<String, ?> extensions) {
        return extensions != null && extensions.get(WorkflowExtConstants.CLUSTER_ELEMENTS) != null;
    }

    private boolean isActionVisible(String componentName, String actionName) {
        return componentVisibilityProviders.stream()
            .allMatch(
                componentVisibilityProvider -> componentVisibilityProvider.isActionVisible(componentName, actionName));
    }

    private boolean isComponentVisible(String componentName) {
        return componentVisibilityProviders.stream()
            .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isVisible(componentName));
    }
}
