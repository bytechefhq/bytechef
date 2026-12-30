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

package com.bytechef.platform.component;

import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.platform.component.util.ClusterElementTypeUtils.isSameClusterElementType;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.MemoizationUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ConnectionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.OutputDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.PropertiesDataSource;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ArrayProperty;
import com.bytechef.component.definition.Property.ObjectProperty;
import com.bytechef.component.definition.PropertyGroup;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.PropertiesFunction;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Component.Registry;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.exception.ComponentErrorType;
import com.bytechef.platform.component.handler.DynamicComponentHandlerRegistry;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoader;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoader.ComponentHandlerEntry;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoader.ProviderEntry;
import com.bytechef.platform.component.handler.loader.ComponentHandlerLoaderKind;
import com.bytechef.platform.component.handler.loader.DefaultComponentHandlerLoader;
import com.bytechef.platform.component.index.ComponentIndex;
import com.bytechef.platform.component.jdbc.handler.loader.JdbcComponentHandlerLoader;
import com.bytechef.platform.component.oas.handler.loader.OpenApiComponentHandlerLoader;
import com.bytechef.platform.util.PropertyUtils;
import edu.umd.cs.findbugs.annotations.Nullable;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@SuppressFBWarnings({
    "CT", "EI"
})
public class ComponentDefinitionRegistry {

    private static final Logger log = LoggerFactory.getLogger(ComponentDefinitionRegistry.class);

    private static final ComponentDefinition MANUAL_COMPONENT_DEFINITION = component("manual")
        .title("Manual")
        .icon("path:assets/manual.svg")
        .triggers(trigger("manual").type(TriggerType.STATIC_WEBHOOK));

    private static final ComponentDefinition MISSING_COMPONENT_DEFINITION = component("missing")
        .title("Missing Component")
        .icon("path:assets/missing.svg")
        .version(1)
        .actions(ComponentDsl.action("missing")
            .title("Missing Action"));

    private static final List<ComponentHandlerLoader> COMPONENT_HANDLER_LOADERS = List.of(
        new DefaultComponentHandlerLoader(), new JdbcComponentHandlerLoader(), new OpenApiComponentHandlerLoader());

    private final ApplicationProperties applicationProperties;
    private final Supplier<List<com.bytechef.platform.component.domain.AgentChannelDefinition>> agentChannelDefinitionsSupplier;
    private final Supplier<List<ComponentDefinition>> allComponentDefinitionsSupplier;
    private final Supplier<Map<String, Map<Integer, ComponentDefinition>>> componentDefinitionsMapSupplier;
    private final List<ComponentHandler> componentHandlers;
    private final Supplier<Optional<ComponentIndex>> componentIndexSupplier;
    private final List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries;
    private final Map<String, List<ComponentDefinition>> loadedComponentDefinitionsByName = new ConcurrentHashMap<>();
    private final Supplier<List<ComponentDefinition>> stubComponentDefinitionsSupplier;

    public ComponentDefinitionRegistry(
        ApplicationProperties applicationProperties, List<ComponentHandler> componentHandlers,
        Supplier<List<ComponentHandlerEntry>> componentHandlerEntriesSupplier,
        List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries) {

        this(
            applicationProperties, componentHandlers, componentHandlerEntriesSupplier,
            dynamicComponentHandlerRegistries,
            MemoizationUtils.memoize(() -> ComponentIndex.load(ComponentDefinitionRegistry.class.getClassLoader())));
    }

    ComponentDefinitionRegistry(
        ApplicationProperties applicationProperties, List<ComponentHandler> componentHandlers,
        Supplier<List<ComponentHandlerEntry>> componentHandlerEntriesSupplier,
        List<DynamicComponentHandlerRegistry> dynamicComponentHandlerRegistries,
        Supplier<Optional<ComponentIndex>> componentIndexSupplier) {

        this.applicationProperties = applicationProperties;
        this.agentChannelDefinitionsSupplier = MemoizationUtils.memoize(this::loadAgentChannelDefinitions);
        this.componentHandlers = componentHandlers;
        this.allComponentDefinitionsSupplier = MemoizationUtils.memoize(this::loadAllComponentDefinitions);
        this.componentDefinitionsMapSupplier = MemoizationUtils.memoize(
            () -> loadComponentDefinitionsMap(
                applicationProperties, componentHandlers, componentHandlerEntriesSupplier));
        this.componentIndexSupplier = componentIndexSupplier;
        this.dynamicComponentHandlerRegistries = dynamicComponentHandlerRegistries;
        this.stubComponentDefinitionsSupplier = MemoizationUtils.memoize(this::loadStubComponentDefinitions);
    }

    private static Map<String, Map<Integer, ComponentDefinition>> loadComponentDefinitionsMap(
        ApplicationProperties applicationProperties, List<ComponentHandler> componentHandlers,
        Supplier<List<ComponentHandlerEntry>> componentHandlerEntriesSupplier) {

        long startTime = System.currentTimeMillis();

        List<ComponentHandler> mergedComponentHandlers = CollectionUtils.concat(
            componentHandlers,
            CollectionUtils.map(componentHandlerEntriesSupplier.get(), ComponentHandlerEntry::componentHandler));

        List<ComponentDefinition> componentDefinitions = CollectionUtils.concat(
            CollectionUtils.map(mergedComponentHandlers, ComponentHandler::getDefinition),
            MANUAL_COMPONENT_DEFINITION, MISSING_COMPONENT_DEFINITION);

        ApplicationProperties.Component component = applicationProperties.getComponent();

        Registry registry = component.getRegistry();

        List<String> exclude = registry.getExclude();

        if (!CollectionUtils.isEmpty(exclude)) {
            componentDefinitions = componentDefinitions.stream()
                .filter(componentDefinition -> !containsIgnoreCase(exclude, componentDefinition.getName()))
                .toList();
        }

        // Validate

        validate(componentDefinitions);

        Map<String, Map<Integer, ComponentDefinition>> componentDefinitionsMap = new HashMap<>();

        for (ComponentDefinition componentDefinition : componentDefinitions) {
            componentDefinitionsMap
                .computeIfAbsent(StringUtils.upperCase(componentDefinition.getName()), key -> new HashMap<>())
                .put(componentDefinition.getVersion(), componentDefinition);
        }

        if (log.isInfoEnabled()) {
            log.info(
                "Loaded, validated and indexed {} component definitions in {} ms", componentDefinitions.size(),
                System.currentTimeMillis() - startTime);
        }

        return componentDefinitionsMap;
    }

    private List<String> getExcludedComponentNames() {
        ApplicationProperties.Component component = applicationProperties.getComponent();

        Registry registry = component.getRegistry();

        List<String> exclude = registry.getExclude();

        return exclude == null ? List.of() : exclude;
    }

    private String getComponentDefinitionNotFoundMessage(String name, @Nullable Integer version) {
        String message = String.format("Component definition with name '%s' and version '%s' not found", name, version);

        if (isDisabledByProperty(name)) {
            message += String.format(
                ". The component is turned off. An administrator can turn it on with bytechef.component.%s.enabled=true",
                StringUtils.lowerCase(name));
        }

        return message;
    }

    private boolean isDisabledByProperty(String componentName) {
        ApplicationProperties.Component component = applicationProperties.getComponent();

        if ("bash".equalsIgnoreCase(componentName)) {
            ApplicationProperties.Component.Bash bash = component.getBash();

            return !bash.isEnabled();
        }

        if ("filesystem".equalsIgnoreCase(componentName)) {
            ApplicationProperties.Component.Filesystem filesystem = component.getFilesystem();

            return !filesystem.isEnabled();
        }

        return false;
    }

    private boolean isExcluded(String componentName) {
        return containsIgnoreCase(getExcludedComponentNames(), componentName);
    }

    private static boolean containsIgnoreCase(List<String> componentNames, String componentName) {
        return CollectionUtils.anyMatch(componentNames,
            curComponentName -> curComponentName.equalsIgnoreCase(componentName));
    }

    private List<ComponentDefinition> getComponentDefinitionsFromIndex(String name, ComponentIndex componentIndex) {
        return getComponentDefinitionsFromIndex(
            name, componentIndex,
            entry -> getComponentHandlerLoader(entry.loaderKind()).loadComponentHandler(entry.providerClassName()));
    }

    private List<ComponentDefinition> getComponentDefinitionsFromIndex(
        String name, ComponentIndex componentIndex,
        Function<ComponentIndex.Entry, Optional<ComponentHandlerEntry>> componentHandlerEntryResolver) {

        if (isExcluded(name)) {
            return List.of();
        }

        if (name.equalsIgnoreCase(MANUAL_COMPONENT_DEFINITION.getName())) {
            return List.of(MANUAL_COMPONENT_DEFINITION);
        }

        if (name.equalsIgnoreCase(MISSING_COMPONENT_DEFINITION.getName())) {
            return List.of(MISSING_COMPONENT_DEFINITION);
        }

        return loadedComponentDefinitionsByName.computeIfAbsent(
            StringUtils.upperCase(name),
            key -> loadComponentDefinitionsByName(name, componentIndex, componentHandlerEntryResolver));
    }

    private List<ComponentDefinition> loadComponentDefinitionsByName(
        String name, ComponentIndex componentIndex,
        Function<ComponentIndex.Entry, Optional<ComponentHandlerEntry>> componentHandlerEntryResolver) {

        List<ComponentDefinition> componentDefinitions = new ArrayList<>();

        for (ComponentHandler componentHandler : componentHandlers) {
            ComponentDefinition componentDefinition = componentHandler.getDefinition();

            if (name.equalsIgnoreCase(componentDefinition.getName())) {
                validate(List.of(componentDefinition));

                componentDefinitions.add(componentDefinition);
            }
        }

        for (ComponentIndex.Entry entry : componentIndex.entries()) {
            if (!name.equalsIgnoreCase(entry.name())) {
                continue;
            }

            ComponentDefinition componentDefinition = componentHandlerEntryResolver.apply(entry)
                .map(componentHandlerEntry -> componentHandlerEntry.componentHandler()
                    .getDefinition())
                .orElse(null);

            if (componentDefinition == null) {
                log.warn(
                    "Component index entry '{}' v{} points to provider '{}' which is not present on the classpath",
                    entry.name(), entry.version(), entry.providerClassName());

                continue;
            }

            validate(List.of(componentDefinition));

            componentDefinitions.add(componentDefinition);
        }

        componentDefinitions.sort(Comparator.comparing(ComponentDefinition::getVersion));

        if (log.isDebugEnabled() && !componentDefinitions.isEmpty()) {
            log.debug("Loaded component '{}' on demand ({} version(s))", name, componentDefinitions.size());
        }

        return componentDefinitions;
    }

    private static ComponentHandlerLoader getComponentHandlerLoader(ComponentHandlerLoaderKind loaderKind) {
        return COMPONENT_HANDLER_LOADERS.stream()
            .filter(componentHandlerLoader -> componentHandlerLoader.getKind() == loaderKind)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Unknown component loader kind: " + loaderKind));
    }

    private List<ComponentDefinition> loadAllComponentDefinitions() {
        ComponentIndex componentIndex = getRequiredComponentIndex();

        Set<ComponentHandlerLoaderKind> loaderKinds = EnumSet.noneOf(ComponentHandlerLoaderKind.class);

        for (ComponentIndex.Entry entry : componentIndex.entries()) {
            loaderKinds.add(entry.loaderKind());
        }

        Map<String, ComponentHandlerEntry> componentHandlerEntriesByProviderClassName = new HashMap<>();

        for (ComponentHandlerLoader componentHandlerLoader : COMPONENT_HANDLER_LOADERS) {
            if (!loaderKinds.contains(componentHandlerLoader.getKind())) {
                continue;
            }

            for (ProviderEntry providerEntry : componentHandlerLoader.loadProviderEntries()) {
                componentHandlerEntriesByProviderClassName.put(
                    providerEntry.providerClassName(), providerEntry.componentHandlerEntry());
            }
        }

        Function<ComponentIndex.Entry, Optional<ComponentHandlerEntry>> componentHandlerEntryResolver =
            entry -> Optional.ofNullable(componentHandlerEntriesByProviderClassName.get(entry.providerClassName()));

        List<ComponentDefinition> componentDefinitions = new ArrayList<>();

        Set<String> names = new LinkedHashSet<>();

        for (ComponentHandler componentHandler : componentHandlers) {
            ComponentDefinition componentDefinition = componentHandler.getDefinition();

            names.add(componentDefinition.getName());
        }

        for (ComponentIndex.Entry entry : componentIndex.entries()) {
            names.add(entry.name());
        }

        for (String name : names) {
            componentDefinitions.addAll(
                getComponentDefinitionsFromIndex(name, componentIndex, componentHandlerEntryResolver));
        }

        if (!isExcluded(MANUAL_COMPONENT_DEFINITION.getName())) {
            componentDefinitions.add(MANUAL_COMPONENT_DEFINITION);
        }

        if (!isExcluded(MISSING_COMPONENT_DEFINITION.getName())) {
            componentDefinitions.add(MISSING_COMPONENT_DEFINITION);
        }

        return componentDefinitions;
    }

    private List<ComponentDefinition> loadStubComponentDefinitions() {
        ComponentIndex componentIndex = getRequiredComponentIndex();

        List<ComponentDefinition> componentDefinitions = new ArrayList<>();

        for (ComponentHandler componentHandler : componentHandlers) {
            componentDefinitions.add(componentHandler.getDefinition());
        }

        for (ComponentIndex.Entry entry : componentIndex.entries()) {
            try {
                componentDefinitions.add(ComponentIndex.toStubComponentDefinition(entry));
            } catch (RuntimeException exception) {
                log.warn(
                    "Failed to build the list-view stub for component '{}' v{} from the index; falling back to full "
                        + "component loading for the components list",
                    entry.name(), entry.version(), exception);

                return CollectionUtils.sort(allComponentDefinitionsSupplier.get(), this::compare);
            }
        }

        componentDefinitions.add(MANUAL_COMPONENT_DEFINITION);
        componentDefinitions.add(MISSING_COMPONENT_DEFINITION);

        List<String> excludedComponentNames = getExcludedComponentNames();

        if (!excludedComponentNames.isEmpty()) {
            componentDefinitions = componentDefinitions.stream()
                .filter(componentDefinition -> !containsIgnoreCase(
                    excludedComponentNames, componentDefinition.getName()))
                .toList();
        }

        return CollectionUtils.sort(componentDefinitions, this::compare);
    }

    private ComponentIndex getRequiredComponentIndex() {
        return componentIndexSupplier.get()
            .orElseThrow(() -> new IllegalStateException("Component index is not present"));
    }

    private Optional<ComponentIndex> fetchComponentIndex() {
        return componentIndexSupplier.get();
    }

    public Optional<Authorization> fetchAuthorization(
        String componentName, int connectionVersion, AuthorizationType authorizationType) {

        return fetchConnectionDefinition(componentName, connectionVersion)
            .map(ConnectionDefinition::getAuthorizations)
            .orElse(List.of())
            .stream()
            .filter(authorization -> authorization.getType() == authorizationType)
            .map(authorization -> (Authorization) authorization)
            .findFirst();
    }

    public Optional<ComponentDefinition> fetchComponentDefinition(String name, @Nullable Integer version) {
        ComponentDefinition componentDefinition = null;

        if (version == null || version == -1) {
            List<ComponentDefinition> filteredComponentDefinitions = getComponentDefinitions(name);

            if (!filteredComponentDefinitions.isEmpty()) {
                componentDefinition = filteredComponentDefinitions.getLast();
            }
        } else {
            Optional<ComponentIndex> componentIndexOptional = fetchComponentIndex();

            if (componentIndexOptional.isPresent()) {
                componentDefinition = getComponentDefinitionsFromIndex(name, componentIndexOptional.get())
                    .stream()
                    .filter(curComponentDefinition -> curComponentDefinition.getVersion() == version)
                    .findFirst()
                    .orElse(null);
            } else {
                Map<Integer, ComponentDefinition> componentDefinitionMap = componentDefinitionsMapSupplier.get()
                    .get(StringUtils.upperCase(name));

                if (componentDefinitionMap != null) {
                    componentDefinition = componentDefinitionMap.get(version);
                }
            }

            if (componentDefinition == null) {
                componentDefinition = dynamicComponentHandlerRegistries.stream()
                    .map(dynamicComponentHandlerRegistry -> dynamicComponentHandlerRegistry.fetchComponentHandler(
                        name, version))
                    .filter(Optional::isPresent)
                    .map(Optional::get)
                    .findFirst()
                    .map(ComponentHandler::getDefinition)
                    .orElse(null);
            }
        }

        return Optional.ofNullable(componentDefinition);
    }

    public Optional<ConnectionDefinition> fetchConnectionDefinition(String componentName, int connectionVersion) {
        return findConnectionDefinition(getComponentDefinitions(componentName), connectionVersion)
            .or(() -> findConnectionDefinition(
                getUnlistedComponentDefinitions(componentName), connectionVersion));
    }

    public List<ComponentDefinition> getComponentDefinitions() {
        List<ComponentDefinition> staticComponentDefinitions;

        if (fetchComponentIndex().isPresent()) {
            staticComponentDefinitions = allComponentDefinitionsSupplier.get();
        } else {
            staticComponentDefinitions = componentDefinitionsMapSupplier.get()
                .values()
                .stream()
                .flatMap(map -> CollectionUtils.stream(map.values()))
                .toList();
        }

        return CollectionUtils.sort(
            CollectionUtils.concat(
                staticComponentDefinitions,
                dynamicComponentHandlerRegistries.stream()
                    .flatMap(dynamicComponentHandlerRegistry -> CollectionUtils.stream(
                        dynamicComponentHandlerRegistry.getComponentHandlers()))
                    .map(ComponentHandler::getDefinition)
                    .toList()),
            this::compare);
    }

    public List<com.bytechef.platform.component.domain.AgentChannelDefinition> getAgentChannelDefinitions() {
        return agentChannelDefinitionsSupplier.get();
    }

    public Optional<com.bytechef.platform.component.domain.AgentChannelDefinition> fetchAgentChannelDefinition(
        String name) {

        return getAgentChannelDefinitions()
            .stream()
            .filter(agentChannelDefinition -> Objects.equals(agentChannelDefinition.getName(), name))
            .findFirst();
    }

    private List<com.bytechef.platform.component.domain.AgentChannelDefinition> loadAgentChannelDefinitions() {
        Map<String, com.bytechef.platform.component.domain.AgentChannelDefinition> definitionsByName =
            new LinkedHashMap<>();

        for (ComponentDefinition componentDefinition : getComponentDefinitions()) {
            for (AgentChannelDefinition agentChannelDefinition : componentDefinition.getAgentChannels()) {
                validateAgentChannel(componentDefinition, agentChannelDefinition);

                com.bytechef.platform.component.domain.AgentChannelDefinition previous = definitionsByName.get(
                    agentChannelDefinition.getName());

                if (previous != null) {
                    if (!Objects.equals(previous.getComponentName(), componentDefinition.getName())) {
                        throw new IllegalStateException(
                            "Agent channel name '%s' is declared by both component '%s' and component '%s'".formatted(
                                agentChannelDefinition.getName(), previous.getComponentName(),
                                componentDefinition.getName()));
                    }

                    if (previous.getComponentVersion() >= componentDefinition.getVersion()) {
                        continue;
                    }
                }

                definitionsByName.put(
                    agentChannelDefinition.getName(),
                    new com.bytechef.platform.component.domain.AgentChannelDefinition(
                        agentChannelDefinition, componentDefinition.getName(), componentDefinition.getVersion()));
            }
        }

        return List.copyOf(definitionsByName.values());
    }

    private static void validateAgentChannel(
        ComponentDefinition componentDefinition, AgentChannelDefinition agentChannelDefinition) {

        String componentName = componentDefinition.getName();
        String triggerName = agentChannelDefinition.getTrigger()
            .getName();

        List<? extends TriggerDefinition> triggerDefinitions = componentDefinition.getTriggers();

        boolean triggerRegistered = triggerDefinitions.stream()
            .anyMatch(triggerDefinition -> Objects.equals(triggerDefinition.getName(), triggerName));

        if (!triggerRegistered) {

            throw new IllegalStateException(
                "Agent channel '%s' references trigger '%s' which component '%s' does not register".formatted(
                    agentChannelDefinition.getName(), triggerName, componentName));
        }

        agentChannelDefinition.getReplyAction()
            .ifPresent(replyAction -> {
                List<? extends ActionDefinition> actionDefinitions = componentDefinition.getActions();

                boolean actionRegistered = actionDefinitions.stream()
                    .anyMatch(actionDefinition -> Objects.equals(actionDefinition.getName(), replyAction.getName()));

                if (!actionRegistered) {

                    throw new IllegalStateException(
                        "Agent channel '%s' references action '%s' which component '%s' does not register".formatted(
                            agentChannelDefinition.getName(), replyAction.getName(), componentName));
                }
            });

        agentChannelDefinition.getApprovalChannelName()
            .ifPresent(
                approvalChannelName -> validateAgentChannelClusterElement(
                    componentDefinition, agentChannelDefinition, "approval channel", approvalChannelName,
                    APPROVAL_CHANNELS));
        agentChannelDefinition.getTypingIndicatorName()
            .ifPresent(
                typingIndicatorName -> validateAgentChannelClusterElement(
                    componentDefinition, agentChannelDefinition, "typing indicator", typingIndicatorName,
                    TYPING_INDICATORS));
    }

    private static void validateAgentChannelClusterElement(
        ComponentDefinition componentDefinition, AgentChannelDefinition agentChannelDefinition, String kind,
        String clusterElementName, ClusterElementType clusterElementType) {

        List<? extends ClusterElementDefinition<?>> clusterElementDefinitions =
            componentDefinition.getClusterElements();

        boolean clusterElementDeclared = clusterElementDefinitions.stream()
            .anyMatch(
                clusterElementDefinition -> Objects.equals(clusterElementDefinition.getName(), clusterElementName) &&
                    Objects.equals(clusterElementDefinition.getType(), clusterElementType));

        if (!clusterElementDeclared) {
            throw new IllegalStateException(
                "Agent channel '%s' references %s '%s' which component '%s' does not declare".formatted(
                    agentChannelDefinition.getName(), kind, clusterElementName, componentDefinition.getName()));
        }
    }

    public ActionDefinition getActionDefinition(String componentName, int componentVersion, String actionName) {
        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getActions()
            .stream()
            .filter(actionDefinition -> actionName.equalsIgnoreCase(actionDefinition.getName()))
            .findFirst()
            .orElseThrow(
                () -> new IllegalArgumentException(
                    "The component '%s' does not contain the '%s' action.".formatted(componentName, actionName)));
    }

    public List<? extends ActionDefinition> getActionDefinitions(String componentName, int componentVersion) {
        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getActions();
    }

    public Property getActionProperty(
        String componentName, int componentVersion, String actionName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ActionContext context) throws Exception {

        ActionDefinition actionDefinition = getActionDefinition(componentName, componentVersion, actionName);

        List<? extends Property> properties = actionDefinition.getProperties();

        return getProperty(
            propertyName, properties, inputParameters, connectionParameters, lookupDependsOnPaths, context);
    }

    public Authorization getAuthorization(
        String componentName, int connectionVersion, AuthorizationType authorizationType) {

        ConnectionDefinition connectionDefinition = getConnectionDefinition(componentName, connectionVersion);

        return connectionDefinition.getAuthorizations()
            .stream()
            .filter(authorization -> {
                AuthorizationType curAuthorizationType = authorization.getType();

                return curAuthorizationType == authorizationType;
            })
            .findFirst()
            .orElseThrow(IllegalArgumentException::new);
    }

    public ClusterElementDefinition<?> getClusterElementDefinition(
        String componentName, int componentVersion, String clusterElementName) {

        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getClusterElements()
            .stream()
            .filter(clusterElementDefinition -> clusterElementName.equalsIgnoreCase(clusterElementDefinition.getName()))
            .findFirst()
            .orElseThrow(
                () -> new IllegalArgumentException(
                    "The component '%s' does not contain the '%s' cluster element.".formatted(
                        componentName, clusterElementName)));
    }

    public ClusterElementDefinition<?> getClusterElementDefinition(
        String componentName, int componentVersion, String clusterElementName,
        ClusterElementDefinition.ClusterElementType clusterElementType) {

        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getClusterElements()
            .stream()
            .filter(clusterElementDefinition -> clusterElementName.equalsIgnoreCase(clusterElementDefinition.getName()))
            .filter(clusterElementDefinition -> isSameClusterElementType(
                clusterElementType, clusterElementDefinition.getType()))
            .findFirst()
            .orElseThrow(
                () -> new IllegalArgumentException(
                    "The component '%s' does not contain the '%s' cluster element with type '%s'.".formatted(
                        componentName, clusterElementName, clusterElementType.name())));
    }

    public Property getClusterElementProperty(
        String componentName, int componentVersion, String clusterElementName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ClusterElementContext context) throws Exception {

        ClusterElementDefinition<?> clusterElementDefinition = getClusterElementDefinition(
            componentName, componentVersion, clusterElementName);

        List<? extends Property> properties = clusterElementDefinition.getProperties();

        return getProperty(
            propertyName, properties, inputParameters, connectionParameters, lookupDependsOnPaths, context);
    }

    public ComponentDefinition getComponentDefinition(String name, @Nullable Integer version) {
        return fetchComponentDefinition(name, version)
            .orElseThrow(() -> new IllegalArgumentException(getComponentDefinitionNotFoundMessage(name, version)));
    }

    public List<ComponentDefinition> getComponentDefinitions(String name) {
        List<ComponentDefinition> filteredComponentDefinitions = List.of();

        Optional<ComponentIndex> componentIndexOptional = fetchComponentIndex();

        if (componentIndexOptional.isPresent()) {
            filteredComponentDefinitions = getComponentDefinitionsFromIndex(name, componentIndexOptional.get());
        } else {
            Map<Integer, ComponentDefinition> integerComponentDefinitionMap = componentDefinitionsMapSupplier.get()
                .get(StringUtils.upperCase(name));

            if (integerComponentDefinitionMap != null) {
                filteredComponentDefinitions = integerComponentDefinitionMap.values()
                    .stream()
                    .toList();
            }
        }

        if (filteredComponentDefinitions.isEmpty()) {
            filteredComponentDefinitions = dynamicComponentHandlerRegistries.stream()
                .flatMap(dynamicComponentHandlerRegistry -> CollectionUtils.stream(
                    dynamicComponentHandlerRegistry.getComponentHandlers()))
                .map(ComponentHandler::getDefinition)
                .filter(componentDefinition -> Objects.equals(componentDefinition.getName(), name))
                .toList();
        }

        return filteredComponentDefinitions;
    }

    public Property getComponentInputProperty(
        String componentName, int componentVersion, String groupName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        Context context) throws Exception {

        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        List<? extends PropertyGroup> inputs = componentDefinition.getInputs();

        PropertyGroup propertyGroup = CollectionUtils.getFirst(
            inputs, group -> Objects.equals(group.getName(), groupName),
            "Input group '%s' not found in component '%s'".formatted(groupName, componentName));

        return getProperty(
            propertyName, propertyGroup.getProperties(), inputParameters, connectionParameters, lookupDependsOnPaths,
            context);
    }

    public ConnectionDefinition getConnectionDefinition(String componentName, int connectionVersion) {
        return fetchConnectionDefinition(componentName, connectionVersion)
            .orElseThrow(() -> new NoSuchElementException(
                "Connection definition of component '%s' with version '%s' not found".formatted(
                    componentName, connectionVersion)));
    }

    public List<ComponentDefinition> getDynamicComponentDefinitions() {
        return dynamicComponentHandlerRegistries.stream()
            .flatMap(dynamicComponentHandlerRegistry -> CollectionUtils.stream(
                dynamicComponentHandlerRegistry.getComponentHandlers()))
            .map(ComponentHandler::getDefinition)
            .toList();
    }

    public List<ComponentDefinition> getStaticComponentDefinitions() {
        if (fetchComponentIndex().isPresent()) {
            return stubComponentDefinitionsSupplier.get();
        }

        return CollectionUtils.sort(
            componentDefinitionsMapSupplier.get()
                .values()
                .stream()
                .flatMap(map -> CollectionUtils.stream(map.values()))
                .toList(),
            this::compare);
    }

    public TriggerDefinition getTriggerDefinition(String componentName, int componentVersion, String triggerName) {
        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getTriggers()
            .stream()
            .filter(triggerDefinition -> triggerName.equalsIgnoreCase(triggerDefinition.getName()))
            .findFirst()
            .orElseThrow(
                () -> new IllegalArgumentException(
                    "The component '%s' does not contain the '%s' trigger.".formatted(
                        componentName, triggerName)));
    }

    public List<? extends TriggerDefinition> getTriggerDefinitions(String componentName, int componentVersion) {
        ComponentDefinition componentDefinition = getComponentDefinition(componentName, componentVersion);

        return componentDefinition.getTriggers();
    }

    public Property getTriggerProperty(
        String componentName, int componentVersion, String triggerName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        TriggerContext context) throws Exception {

        TriggerDefinition triggerDefinition = getTriggerDefinition(componentName, componentVersion, triggerName);

        List<? extends Property> properties = triggerDefinition.getProperties();

        return getProperty(
            propertyName, properties, inputParameters, connectionParameters, lookupDependsOnPaths, context);
    }

    public boolean hasComponentDefinition(String name, @Nullable Integer version) {
        return fetchComponentDefinition(name, version)
            .isPresent();
    }

    private static Optional<ConnectionDefinition> findConnectionDefinition(
        List<ComponentDefinition> componentDefinitions, int connectionVersion) {

        return componentDefinitions.stream()
            .map(ComponentDefinition::getConnection)
            .flatMap(Optional::stream)
            .filter(connectionDefinition -> connectionDefinition.getVersion() == connectionVersion)
            .findFirst();
    }

    private List<ComponentDefinition> getUnlistedComponentDefinitions(String name) {
        return dynamicComponentHandlerRegistries.stream()
            .flatMap(dynamicComponentHandlerRegistry -> CollectionUtils.stream(
                dynamicComponentHandlerRegistry.getComponentHandlers(name)))
            .map(ComponentHandler::getDefinition)
            .toList();
    }

    private int compare(ComponentDefinition o1, ComponentDefinition o2) {
        String o1Name = o1.getName();

        return o1Name.compareTo(o2.getName());
    }

    private static Property getProperty(
        String propertyName, List<? extends Property> properties, Parameters inputParameters,
        Parameters connectionParameters, Map<String, String> lookupDependsOnPaths, Context context) throws Exception {

        List<String> subProperties = Arrays.asList(propertyName.split("\\."));

        if (subProperties.size() == 1) {
            if (propertyName.endsWith("]")) {
                ArrayProperty arrayProperty = (ArrayProperty) CollectionUtils.getFirst(
                    properties,
                    curProperty -> Objects.equals(
                        curProperty.getName(), propertyName.substring(0, propertyName.length() - 3)));

                List<? extends Property> items = arrayProperty.getItems();

                return items.getFirst();
            } else {
                return CollectionUtils.getFirst(
                    properties, property -> Objects.equals(propertyName, property.getName()),
                    "Property '%s' not found in component properties".formatted(propertyName));
            }
        } else {
            String firstSubPropertyName = getFirstSubPropertyName(subProperties);

            Property firstProperty = CollectionUtils.getFirst(
                properties, property -> Objects.equals(property.getName(), firstSubPropertyName));

            if (firstProperty instanceof Property.DynamicPropertiesProperty dynamicPropertiesProperty) {
                PropertiesDataSource<?> dynamicPropertiesDataSource = dynamicPropertiesProperty
                    .getDynamicPropertiesDataSource();

                PropertiesDataSource.BasePropertiesFunction propertiesFunction = dynamicPropertiesDataSource
                    .getProperties();

                List<? extends Property.ValueProperty<?>> dynamicPropertyProperties;

                if (propertiesFunction instanceof ActionDefinition.PropertiesFunction actionPropertiesFunction) {
                    dynamicPropertyProperties = actionPropertiesFunction.apply(
                        inputParameters, connectionParameters, lookupDependsOnPaths, (ActionContext) context);
                } else if (propertiesFunction instanceof ClusterElementDefinition.PropertiesFunction clusterElementPropertiesFunction) {

                    dynamicPropertyProperties = clusterElementPropertiesFunction.apply(
                        inputParameters, connectionParameters, lookupDependsOnPaths,
                        (ClusterElementContext) context);
                } else {
                    dynamicPropertyProperties = ((PropertiesFunction) propertiesFunction).apply(
                        inputParameters, connectionParameters, lookupDependsOnPaths, (TriggerContext) context);
                }

                return getProperty(
                    String.join(".", subProperties.subList(1, subProperties.size())),
                    dynamicPropertyProperties, inputParameters, connectionParameters, lookupDependsOnPaths, context);
            } else if (firstProperty instanceof ArrayProperty arrayProperty) {
                List<? extends Property.ValueProperty<?>> items = getArrayElementProperties(
                    arrayProperty, subProperties.getFirst());

                return getProperty(
                    String.join(".", subProperties.subList(1, subProperties.size())), items, inputParameters,
                    connectionParameters, lookupDependsOnPaths, context);
            } else {
                ObjectProperty objectProperty = (ObjectProperty) CollectionUtils.getFirst(
                    properties, property -> Objects.equals(property.getName(), subProperties.getFirst()));

                for (int i = 1; i < subProperties.size() - 1; i++) {
                    String subProperty = subProperties.get(i);

                    if (subProperty.endsWith("]")) {
                        List<? extends Property.ValueProperty<?>> objectPropertyProperties = objectProperty
                            .getProperties();

                        ArrayProperty arrayProperty = (ArrayProperty) CollectionUtils.getFirst(
                            objectPropertyProperties,
                            curProperty -> Objects.equals(
                                curProperty.getName(), subProperty.substring(0, subProperty.length() - 3)));

                        List<? extends Property> items = arrayProperty.getItems();

                        objectProperty = (ObjectProperty) items.getFirst();
                    } else {
                        List<? extends Property.ValueProperty<?>> objectPropertyProperties = objectProperty
                            .getProperties();

                        objectProperty = (ObjectProperty) CollectionUtils.getFirst(
                            objectPropertyProperties,
                            curProperty -> Objects.equals(curProperty.getName(), subProperty));
                    }
                }

                List<? extends Property.ValueProperty<?>> objectPropertyProperties = objectProperty.getProperties();

                return CollectionUtils.getFirst(
                    objectPropertyProperties,
                    curProperty -> Objects.equals(curProperty.getName(), subProperties.getLast()));
            }
        }
    }

    private static List<? extends Property.ValueProperty<?>> getArrayElementProperties(
        ArrayProperty arrayProperty, String subPropertyName) {

        List<? extends Property.ValueProperty<?>> items = arrayProperty.getItems();

        long indexCount = subPropertyName.chars()
            .filter(character -> character == '[')
            .count();

        for (long level = 1; level < indexCount; level++) {
            if (items.isEmpty() || !(items.getFirst() instanceof ArrayProperty nestedArrayProperty)) {
                break;
            }

            items = nestedArrayProperty.getItems();
        }

        if (!items.isEmpty() && items.getFirst() instanceof ObjectProperty objectProperty) {
            items = objectProperty.getProperties();
        }

        return items;
    }

    private static String getFirstSubPropertyName(List<String> subProperties) {
        String firstSubPropertyName = subProperties.getFirst();

        if (firstSubPropertyName.endsWith("]")) {
            firstSubPropertyName = firstSubPropertyName.substring(0, firstSubPropertyName.indexOf("["));
        }
        return firstSubPropertyName;
    }

    private static void validate(List<ComponentDefinition> componentDefinitions) {
        for (ComponentDefinition componentDefinition : componentDefinitions) {
            List<? extends ActionDefinition> actionDefinitions = componentDefinition.getActions();

            for (ActionDefinition actionDefinition : actionDefinitions) {
                if (log.isTraceEnabled()) {
                    log.trace("Validating %s.%s".formatted(componentDefinition.getName(), actionDefinition.getName()));
                }

                List<? extends Property> properties = actionDefinition.getProperties();

                PropertyUtils.checkInputProperties(properties);
                PropertyUtils.checkOutputProperty(
                    actionDefinition.getOutputDefinition()
                        .map(OutputDefinition::getOutputSchema)
                        .orElse(null));
            }

            List<? extends TriggerDefinition> triggerDefinitions = componentDefinition.getTriggers();

            for (TriggerDefinition triggerDefinition : triggerDefinitions) {
                if (log.isTraceEnabled()) {
                    log.trace("Validating %s.%s".formatted(componentDefinition.getName(), triggerDefinition.getName()));
                }

                List<? extends Property> properties = triggerDefinition.getProperties();

                PropertyUtils.checkInputProperties(properties);
                PropertyUtils.checkOutputProperty(
                    triggerDefinition.getOutputDefinition()
                        .map(OutputDefinition::getOutputSchema)
                        .orElse(null));

                if (triggerDefinition.getType() == null) {
                    throw new ConfigurationException(
                        "Trigger type for trigger=%s is not defined".formatted(triggerDefinition.getName()),
                        ComponentErrorType.UNKNOWN_TRIGGER_TYPE);
                }
            }
        }
    }
}
