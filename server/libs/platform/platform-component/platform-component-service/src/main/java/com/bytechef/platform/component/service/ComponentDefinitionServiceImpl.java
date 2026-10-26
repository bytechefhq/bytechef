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

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ConnectionDefinition;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.AgentChannelDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.exception.ActionDefinitionErrorType;
import com.bytechef.platform.component.filter.ComponentDefinitionFilter;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service("componentDefinitionService")
public class ComponentDefinitionServiceImpl implements ComponentDefinitionService {

    private static final String COMPONENT_INPUT_ACTION_NAME = "__componentInput__";

    @Nullable
    private volatile List<ComponentDefinition> cachedComponentDefinitions;
    private final List<ComponentDefinitionFilter> componentDefinitionFilters;
    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final ContextFactory contextFactory;
    private final List<ComponentVisibilityProvider> componentVisibilityProviders;

    @SuppressFBWarnings("EI2")
    public ComponentDefinitionServiceImpl(
        List<ComponentDefinitionFilter> componentDefinitionFilters,
        @Lazy ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory,
        List<ComponentVisibilityProvider> componentVisibilityProviders) {

        this.componentDefinitionFilters = componentDefinitionFilters;
        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.contextFactory = contextFactory;
        this.componentVisibilityProviders = componentVisibilityProviders;
    }

    @Override
    public Optional<AgentChannelDefinition> fetchAgentChannelDefinition(String name) {
        return componentDefinitionRegistry.fetchAgentChannelDefinition(name);
    }

    @Override
    public Optional<ComponentDefinition> fetchComponentDefinition(String name, @Nullable Integer version) {
        return componentDefinitionRegistry.fetchComponentDefinition(name, version)
            .map(ComponentDefinition::new);
    }

    @Override
    public List<Option> executeWorkflowInputOptions(
        String componentName, int componentVersion, String groupName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @Nullable ComponentConnection componentConnection) {

        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, COMPONENT_INPUT_ACTION_NAME, null, null, null, null, null,
            componentConnection, null, null, true);

        try {
            Parameters inputParametersInstance = ParametersFactory.create(inputParameters);
            Parameters connectionParameters = ParametersFactory.create(componentConnection);
            Map<String, String> lookupDependsOnPathsMap = MapUtils.toMap(
                lookupDependsOnPaths, path -> path.substring(path.lastIndexOf(".") + 1), path -> path);

            DynamicOptionsProperty<?> dynamicOptionsProperty =
                (DynamicOptionsProperty<?>) componentDefinitionRegistry.getComponentInputProperty(
                    componentName, componentVersion, groupName, propertyName, inputParametersInstance,
                    connectionParameters, lookupDependsOnPathsMap, actionContext);

            OptionsDataSource<?> optionsDataSource = dynamicOptionsProperty.getOptionsDataSource()
                .orElseThrow(() -> new IllegalArgumentException("Options data source is not defined."));

            OptionsFunction<?> optionsFunction = (OptionsFunction<?>) optionsDataSource.getOptions();

            return optionsFunction
                .apply(
                    inputParametersInstance, connectionParameters, lookupDependsOnPathsMap, searchText, actionContext)
                .stream()
                .map(Option::new)
                .toList();
        } catch (Exception e) {
            if (e instanceof ProviderException providerException) {
                throw providerException;
            }

            throw new ConfigurationException(e, inputParameters, ActionDefinitionErrorType.EXECUTE_OPTIONS);
        }
    }

    @Override
    public List<AgentChannelDefinition> getAgentChannelDefinitions() {
        return componentDefinitionRegistry.getAgentChannelDefinitions();
    }

    @Override
    public ComponentDefinition getComponentDefinition(String name, @Nullable Integer version) {
        com.bytechef.component.definition.ComponentDefinition componentDefinition =
            componentDefinitionRegistry.getComponentDefinition(name, version);

        ComponentDefinition componentDefinitionDTO = new ComponentDefinition(componentDefinition);

        List<ActionDefinition> visibleActions = componentDefinitionDTO.getActions()
            .stream()
            .filter(actionDefinition -> componentVisibilityProviders.stream()
                .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isActionVisible(
                    name, actionDefinition.getName())))
            .toList();

        List<TriggerDefinition> visibleTriggers = componentDefinitionDTO.getTriggers()
            .stream()
            .filter(triggerDefinition -> componentVisibilityProviders.stream()
                .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isTriggerVisible(
                    name, triggerDefinition.getName())))
            .toList();

        if (visibleActions.size() == componentDefinitionDTO.getActionsCount()
            && visibleTriggers.size() == componentDefinitionDTO.getTriggersCount()) {

            return componentDefinitionDTO;
        }

        return new ComponentDefinition(componentDefinitionDTO, visibleActions, visibleTriggers);
    }

    @Override
    public List<ComponentDefinition> getComponentDefinitions() {
        List<ComponentDefinition> componentDefinitions = this.cachedComponentDefinitions;

        if (componentDefinitions == null) {
            componentDefinitions = filterLatestVersions(
                componentDefinitionRegistry.getStaticComponentDefinitions()
                    .stream()
                    .map(ComponentDefinition::new)
                    .toList());

            this.cachedComponentDefinitions = componentDefinitions;
        }

        List<ComponentDefinition> dynamicComponentDefinitions = componentDefinitionRegistry
            .getDynamicComponentDefinitions()
            .stream()
            .map(ComponentDefinition::new)
            .toList();

        if (dynamicComponentDefinitions.isEmpty()) {
            return componentDefinitions;
        }

        List<ComponentDefinition> mergedComponentDefinition = new ArrayList<>(componentDefinitions);

        mergedComponentDefinition.addAll(dynamicComponentDefinitions);
        mergedComponentDefinition.sort(Comparator.comparing(ComponentDefinition::getName));

        return mergedComponentDefinition;
    }

    @Override
    public List<ComponentDefinition> getComponentDefinitions(
        Boolean actionDefinitions, Boolean clusterElementDefinitions, Boolean connectionDefinitions,
        Boolean triggerDefinitions, @Nullable List<String> include, @Nullable PlatformType platformType) {

        Predicate<ComponentDefinition> platformFilter = getPlatformFilter(platformType);

        List<ComponentDefinition> components = filterLatestVersions(
            getComponentDefinitions()
                .stream()
                .filter(platformFilter)
                .filter(componentDefinition -> isComponentVisible(componentDefinition.getName()))
                .filter(
                    filter(
                        actionDefinitions, clusterElementDefinitions, connectionDefinitions, triggerDefinitions,
                        include))
                .distinct()
                .toList());

        if (include != null && !include.isEmpty()) {
            components = new ArrayList<>(components);

            components.sort(Comparator.comparing(component -> include.indexOf(component.getName())));
        }

        return components;
    }

    @Override
    public List<ComponentDefinition> getComponentDefinitions(String query, @Nullable PlatformType platformType) {
        String lowerCaseQuery = query.toLowerCase();

        Predicate<ComponentDefinition> platformFilter = getPlatformFilter(platformType);

        return filterLatestVersions(
            getComponentDefinitions()
                .stream()
                .filter(platformFilter)
                .filter(componentDefinition -> isComponentVisible(componentDefinition.getName()))
                .filter(componentDefinition -> hasMatchingComponent(componentDefinition, lowerCaseQuery) ||
                    hasMatchingAction(componentDefinition.getActions(), lowerCaseQuery) ||
                    hasMatchingTrigger(componentDefinition.getTriggers(), lowerCaseQuery))
                .toList());
    }

    @Override
    public List<ComponentDefinition> getComponentDefinitionVersions(String name) {
        return componentDefinitionRegistry.getComponentDefinitions(name)
            .stream()
            .map(ComponentDefinition::new)
            .sorted(Comparator.comparingInt(ComponentDefinition::getVersion))
            .toList();
    }

    @Override
    public ComponentDefinition getConnectionComponentDefinition(String name, int connectionVersion) {
        return componentDefinitionRegistry.getComponentDefinitions()
            .stream()
            .filter(componentDefinition -> {
                if (name.equals(componentDefinition.getName())) {
                    Optional<ConnectionDefinition> connectionDefinitionOptional = componentDefinition.getConnection();

                    if (connectionDefinitionOptional.isEmpty()) {
                        return false;
                    }

                    ConnectionDefinition connectionDefinition = connectionDefinitionOptional.get();

                    return connectionDefinition.getVersion() == connectionVersion;
                }

                return false;
            })
            .findFirst()
            .map(ComponentDefinition::new)
            .orElseThrow(() -> new IllegalArgumentException(
                "Connection component definition with name: %s, connectionVersion: %d not found".formatted(
                    name, connectionVersion)));
    }

    @Override
    public boolean hasComponentDefinition(String name, @Nullable Integer version) {
        return componentDefinitionRegistry.hasComponentDefinition(name, version);
    }

    private boolean isComponentVisible(String componentName) {
        return componentVisibilityProviders.stream()
            .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isVisible(componentName));
    }

    private static Predicate<ComponentDefinition> filter(
        @Nullable Boolean actionDefinitions, @Nullable Boolean clusterElementDefinitions,
        @Nullable Boolean connectionDefinitions, @Nullable Boolean triggerDefinitions, @Nullable List<String> include) {

        return componentDefinition -> {
            if (include == null || include.contains(componentDefinition.getName())) {
                if (actionDefinitions != null && !CollectionUtils.isEmpty(componentDefinition.getActions())) {
                    return true;
                }

                if (clusterElementDefinitions != null &&
                    !CollectionUtils.isEmpty(componentDefinition.getClusterElements())) {

                    return true;
                }

                if (connectionDefinitions != null && componentDefinition.getConnection() != null) {
                    return true;
                }

                if (triggerDefinitions != null && !CollectionUtils.isEmpty(componentDefinition.getTriggers())) {
                    return true;
                }
            }

            return include == null && actionDefinitions == null && clusterElementDefinitions == null &&
                connectionDefinitions == null && triggerDefinitions == null;
        };
    }

    private Predicate<ComponentDefinition> getPlatformFilter(@Nullable PlatformType platformType) {
        if (platformType == null) {
            return componentDefinition -> true;
        }

        ComponentDefinitionFilter componentDefinitionFilter = componentDefinitionFilters.stream()
            .filter(curComponentDefinitionFilter -> curComponentDefinitionFilter.supports(platformType))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unsupported mode type: " + platformType));

        return componentDefinitionFilter::filter;
    }

    private static List<ComponentDefinition> filterLatestVersions(List<ComponentDefinition> componentDefinitions) {
        Map<String, ComponentDefinition> latestComponentDefinitionMap = new LinkedHashMap<>();

        for (ComponentDefinition componentDefinition : componentDefinitions) {
            latestComponentDefinitionMap.merge(
                componentDefinition.getName(), componentDefinition,
                (currentComponentDefinition, candidateComponentDefinition) -> {
                    if (candidateComponentDefinition.getVersion() > currentComponentDefinition.getVersion()) {
                        return candidateComponentDefinition;
                    }

                    return currentComponentDefinition;
                });
        }

        return List.copyOf(latestComponentDefinitionMap.values());
    }

    private static boolean hasMatchingAction(List<ActionDefinition> actions, String lowerCaseQuery) {
        return actions.stream()
            .anyMatch(action -> Strings.CS.contains(StringUtils.lowerCase(action.getName()), lowerCaseQuery) ||
                (action.getTitle() != null &&
                    Strings.CS.contains(StringUtils.lowerCase(action.getTitle()), lowerCaseQuery)));
    }

    private static boolean hasMatchingComponent(ComponentDefinition componentDefinition, String lowerCaseQuery) {
        return Strings.CS.contains(
            StringUtils.lowerCase(componentDefinition.getName()), lowerCaseQuery) ||
            (componentDefinition.getTitle() != null &&
                Strings.CS.contains(
                    StringUtils.lowerCase(componentDefinition.getTitle()), lowerCaseQuery));
    }

    private static boolean hasMatchingTrigger(List<TriggerDefinition> triggers, String lowerCaseQuery) {
        return triggers.stream()
            .anyMatch(trigger -> Strings.CS.contains(
                StringUtils.lowerCase(trigger.getName()), lowerCaseQuery) ||
                (trigger.getTitle() != null &&
                    Strings.CS.contains(StringUtils.lowerCase(trigger.getTitle()), lowerCaseQuery)));
    }
}
