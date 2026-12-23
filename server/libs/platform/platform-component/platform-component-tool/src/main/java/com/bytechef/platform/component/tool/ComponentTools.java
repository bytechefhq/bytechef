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

package com.bytechef.platform.component.tool;

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ComponentCategory;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.exception.ComponentErrorType;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.document.Document;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * @author Marko Kriskovic
 */
@Component
public class ComponentTools {

    private static final Set<String> CLUSTER_ELEMENT_LOOKUP_TOOL_NAMES = Set.of(
        "getAction", "getClusterElement", "searchClusterElements");

    private static final int MAX_SEARCH_RESULTS = 30;

    private static final Logger log = LoggerFactory.getLogger(ComponentTools.class);

    private static final String TRIGGER_NOT_FOUND = "Trigger '%s' not found in component '%s'";
    private static final String ACTION_NOT_FOUND = "Action '%s' not found in component '%s'";
    private static final String OPERATION_NOT_FOUND = "Operation '%s' not found in component '%s'";
    private static final String CLUSTER_ELEMENT_TYPE_NOT_FOUND =
        "Cluster element type '%s' does not exist. The types are: %s";
    private static final String FAILED_TO_LIST_COMPONENTS = "Failed to list components";
    private static final String FAILED_TO_GET_COMPONENT = "Failed to get component";
    private static final String FAILED_TO_SEARCH_COMPONENTS = "Failed to search components";
    private static final String FAILED_TO_LIST_TRIGGERS = "Failed to list triggers";
    private static final String FAILED_TO_GET_TRIGGER = "Failed to get trigger";
    private static final String FAILED_TO_SEARCH_TRIGGERS = "Failed to search triggers";
    private static final String FAILED_TO_GENERATE_TRIGGER_DEFINITION = "Failed to generate trigger definition";
    private static final String FAILED_TO_LIST_ACTIONS = "Failed to list actions";
    private static final String FAILED_TO_GET_ACTION = "Failed to get action";
    private static final String FAILED_TO_SEARCH_ACTIONS = "Failed to search actions";
    private static final String FAILED_TO_GENERATE_ACTION_DEFINITION = "Failed to generate action definition";
    private static final String FAILED_TO_GET_PROPERTIES = "Failed to get properties";

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final ComponentDefinitionFacade componentDefinitionFacade;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final VectorStore vectorStore;

    private static final String DEFAULT_TRIGGER_DEFINITION = """
        {
            "label": "Function of the Trigger",
            "name": "{triggerName}_1",
            "type": "{componentName}/v{componentVersion}/{triggerName}",
            "parameters": {}
        }
        """;

    private static final String DEFAULT_ACTION_DEFINITION = """
        {
            "label": "Function of the Action",
            "name": "{actionName}_1",
            "type": "{componentName}/v{componentVersion}/{actionName}",
            "parameters": {}
        }
        """;

    @SuppressFBWarnings("EI")
    public ComponentTools(
        ActionDefinitionFacade actionDefinitionFacade, ComponentDefinitionFacade componentDefinitionFacade,
        TriggerDefinitionFacade triggerDefinitionFacade,
        @Autowired(required = false) @Qualifier("copilotPgVectorStore") VectorStore vectorStore) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.componentDefinitionFacade = componentDefinitionFacade;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.vectorStore = vectorStore;
    }

    @Tool(
        description = "Get comprehensive information about a specific component. Returns detailed project information including: name, description, triggers and actions")
    public ComponentInfo getComponent(
        @ToolParam(description = "The name of the component to retrieve in camel case") String componentName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_COMPONENT);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            if (log.isDebugEnabled()) {
                log.debug("getComponent({}, {}): Retrieved component {}", componentName, version, componentName);
            }

            String extraInstructions = findReadme(componentName);

            return new ComponentInfo(
                componentDefinition.getName(),
                componentDefinition.getDescription(),
                componentDefinition.getVersion(),
                componentDefinition.getComponentCategories()
                    .stream()
                    .map(ComponentCategory::getName)
                    .toList(),
                componentDefinition.getTriggers()
                    .stream()
                    .map(TriggerDefinition::getName)
                    .toList(),
                componentDefinition.getActions()
                    .stream()
                    .map(ActionDefinition::getName)
                    .toList(),
                extraInstructions);
        } catch (Exception e) {
            log.error("getComponent({}, {}): Failed to get component {}", componentName, version, componentName, e);

            throw new ExecutionException(FAILED_TO_GET_COMPONENT, e, ComponentErrorType.GET_COMPONENT);
        }
    }

    private @Nullable String findReadme(String componentName) {
        if (vectorStore == null) {
            return null;
        }

        Filter.Expression filterExpression = new Filter.Expression(
            Filter.ExpressionType.AND,
            new Filter.Expression(Filter.ExpressionType.EQ, new Filter.Key("category"), new Filter.Value("readme")),
            new Filter.Expression(Filter.ExpressionType.EQ, new Filter.Key("name"), new Filter.Value(componentName)));

        List<Document> documents;

        try {
            documents = vectorStore.similaritySearch(
                SearchRequest.builder()
                    .query(componentName)
                    .filterExpression(filterExpression)
                    .topK(1)
                    .build());
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug("getComponent({}): readme lookup failed; returning the component without it", componentName,
                    exception);
            }

            return null;
        }

        if (documents.isEmpty()) {
            return null;
        }

        Document document = documents.getFirst();

        return document.getText();
    }

    @Tool(
        description = "Get detailed information about a specific trigger. Returns comprehensive trigger information including properties and configuration")
    public TriggerDetailedInfo getTrigger(
        @ToolParam(
            description = "The name of the component that contains the trigger in camel case") String componentName,
        @ToolParam(description = "The name of the trigger to retrieve in camel case") String triggerName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_TRIGGER);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            return componentDefinition.getTriggers()
                .stream()
                .filter(trigger -> trigger.getName()
                    .equals(triggerName))
                .findFirst()
                .map(trigger -> {
                    String outputPropertiesJson = null;
                    OutputResponse outputResponse = trigger.getOutputResponse();

                    if (outputResponse != null && outputResponse.outputSchema() != null) {
                        outputPropertiesJson = ToolUtils.generateOutputPropertiesJson(outputResponse.outputSchema());
                    }

                    com.bytechef.component.definition.TriggerDefinition.TriggerType type = trigger.getType();

                    return new TriggerDetailedInfo(
                        trigger.getName(), trigger.getTitle(), trigger.getDescription(), componentDefinition.getName(),
                        type.name(), ToolUtils.generateParametersJson(trigger.getProperties()), outputPropertiesJson);
                })
                .orElseThrow(() -> new ExecutionException(
                    String.format(TRIGGER_NOT_FOUND, triggerName, componentName), ComponentErrorType.GET_TRIGGER));

        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getTrigger({}, {}, {}): Failed to get trigger '{}' from component '{}'", componentName, triggerName,
                version, triggerName, componentName, e);

            throw new ExecutionException(FAILED_TO_GET_TRIGGER, e, ComponentErrorType.GET_TRIGGER);
        }
    }

    @Tool(
        description = "Get the trigger definition template for the specific trigger. Returns a structured JSON with template and conditional parameters")
    public String getTriggerDefinition(
        @ToolParam(
            description = "The name of the component that contains the trigger in camel case") String componentName,
        @ToolParam(description = "The name of the trigger to generate definition for in camel case") String triggerName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GENERATE_TRIGGER_DEFINITION);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            // Get the actual trigger to extract its properties
            var trigger = componentDefinition.getTriggers()
                .stream()
                .filter(triggerDefinition -> {
                    String name = triggerDefinition.getName();

                    return name.equals(triggerName);
                })
                .findFirst()
                .orElseThrow(() -> new ExecutionException(
                    String.format(TRIGGER_NOT_FOUND, triggerName, componentName),
                    ComponentErrorType.GENERATE_TRIGGER_DEFINITION));
            String parametersJson = ToolUtils.generateParametersJson(trigger.getProperties());

            // Generate the trigger definition using the template with actual parameters
            String triggerDefinition = DEFAULT_TRIGGER_DEFINITION
                .replace("{triggerName}", triggerName)
                .replace("{componentName}", componentName)
                .replace("{componentVersion}", String.valueOf(componentDefinition.getVersion()))
                .replace("\"parameters\": {}", "\"parameters\": " + parametersJson);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getTriggerDefinition({}, {}, {}): Generated trigger definition for {}:{}", componentName,
                    triggerName, version, componentName, triggerName);
            }

            return triggerDefinition;
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getTriggerDefinition({}, {}, {}): Failed to generate trigger definition for '{}:{}'",
                componentName, triggerName, version, componentName, triggerName, e);

            throw new ExecutionException(
                FAILED_TO_GENERATE_TRIGGER_DEFINITION, e, ComponentErrorType.GENERATE_TRIGGER_DEFINITION);
        }
    }

    @Tool(
        description = "List all actions from all components. Returns a list of actions with their basic information including name, description and component")
    public List<ActionMinimalInfo> listActions(@Nullable ToolContext toolContext) {
        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            List<ActionMinimalInfo> actions = componentDefinitions.stream()
                .flatMap(component -> component.getActions()
                    .stream()
                    .map(action -> new ActionMinimalInfo(
                        action.getName(), action.getDescription(), component.getName())))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug("listActions(): Found {} actions across all components", actions.size());
            }

            return actions;
        } catch (Exception e) {
            log.error("listActions(): " + FAILED_TO_LIST_ACTIONS, e);

            throw new ExecutionException(FAILED_TO_LIST_ACTIONS, e, ComponentErrorType.LIST_ACTIONS);
        }
    }

    @Tool(
        description = "List all components in a project. Returns a list of components with their basic information including name and description")
    public List<ComponentMinimalInfo> listComponents(@Nullable ToolContext toolContext) {
        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            if (log.isDebugEnabled()) {
                log.debug("listComponents(): Found {} components", componentDefinitions.size());
            }

            return componentDefinitions.stream()
                .map(component -> new ComponentMinimalInfo(
                    component.getName(), component.getDescription(), component.getVersion()))
                .toList();
        } catch (Exception e) {
            log.error("listComponents(): " + FAILED_TO_LIST_COMPONENTS, e);

            throw new ExecutionException(FAILED_TO_LIST_COMPONENTS, e, ComponentErrorType.LIST_COMPONENTS);
        }
    }

    @Tool(
        description = "List all triggers from all components. Returns a list of triggers with their basic information including name, description, component, and type")
    public List<TriggerMinimalInfo> listTriggers(@Nullable ToolContext toolContext) {
        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            List<TriggerMinimalInfo> triggers = componentDefinitions.stream()
                .flatMap(component -> component.getTriggers()
                    .stream()
                    .map(trigger -> new TriggerMinimalInfo(
                        trigger.getName(), trigger.getDescription(), component.getName())))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug("listTriggers(): Found {} triggers across all components", triggers.size());
            }

            return triggers;
        } catch (Exception e) {
            log.error("listTriggers(): " + FAILED_TO_LIST_TRIGGERS, e);

            throw new ExecutionException(FAILED_TO_LIST_TRIGGERS, e, ComponentErrorType.LIST_TRIGGERS);
        }
    }

    @Tool(
        description = "Full-text search across components. Returns at most 30 components matching a word of the search query in name or description, best first.")
    public List<ComponentMinimalInfo> searchComponents(
        @ToolParam(description = "The search query to match against component names and descriptions") String query,
        @Nullable ToolContext toolContext) {

        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);
            String lowerQuery = query.toLowerCase()
                .trim();

            List<ComponentMinimalInfo> matchingComponents = componentDefinitions.stream()
                .filter(component -> ToolUtils.matchesQuery(
                    component.getName(), component.getDescription(), null, null, lowerQuery))
                .map(component -> new ComponentMinimalInfo(
                    component.getName(), component.getDescription(), component.getVersion()))
                .sorted((component1, component2) -> ToolUtils.compareTasks(
                    component1.name(), component1.description(), null, component2.name(), component2.description(),
                    null, lowerQuery))
                .limit(MAX_SEARCH_RESULTS)
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchComponents({}): Found {} components matching query '{}'", query, matchingComponents.size(),
                    query);
            }

            return matchingComponents;
        } catch (Exception e) {
            log.error("searchComponents({}): Failed to search components with query '{}'", query, query, e);

            throw new ExecutionException(FAILED_TO_SEARCH_COMPONENTS, e, ComponentErrorType.SEARCH_COMPONENTS);
        }
    }

    @Tool(
        description = "Search triggers across all components. Returns at most 30 triggers matching a word of the search query, best first")
    public List<TriggerMinimalInfo> searchTriggers(
        @ToolParam(description = "The search query to match against trigger names and descriptions") String query,
        @Nullable ToolContext toolContext) {

        List<TriggerMinimalInfo> matchingTriggers = findTriggers(query, toolContext);

        return matchingTriggers.stream()
            .limit(MAX_SEARCH_RESULTS)
            .toList();
    }

    List<TriggerMinimalInfo> findTriggers(String query, @Nullable ToolContext toolContext) {
        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            String lowerQuery = query.toLowerCase()
                .trim();

            List<TriggerMinimalInfo> matchingTriggers = componentDefinitions.stream()
                .flatMap(component -> component.getTriggers()
                    .stream()
                    .filter(trigger -> ToolUtils.matchesQuery(
                        trigger.getName(), trigger.getDescription(), component.getName(), component.getDescription(),
                        lowerQuery))
                    .map(trigger -> new TriggerMinimalInfo(
                        trigger.getName(), trigger.getDescription(), component.getName())))
                .sorted((trigger1, trigger2) -> ToolUtils.compareTasks(
                    trigger1.name(), trigger1.description(), trigger1.componentName(), trigger2.name(),
                    trigger2.description(), trigger2.componentName(), lowerQuery))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchTriggers({}): Found {} triggers matching query '{}'", query, matchingTriggers.size(), query);
            }

            return matchingTriggers;
        } catch (Exception e) {
            log.error("searchTriggers({}): Failed to search triggers with query '{}'", query, query, e);

            throw new ExecutionException(FAILED_TO_SEARCH_TRIGGERS, e, ComponentErrorType.SEARCH_TRIGGERS);
        }
    }

    @Tool(
        description = "Get detailed information about a specific action. Returns comprehensive action information including properties and configuration")
    public ActionDetailedInfo getAction(
        @ToolParam(
            description = "The name of the component that contains the action in camel case") String componentName,
        @ToolParam(description = "The name of the action to retrieve in camel case") String actionName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_ACTION);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            ActionDetailedInfo actionDetailedInfo = componentDefinition.getActions()
                .stream()
                .filter(actionDefinition -> {
                    String name = actionDefinition.getName();

                    return name.equals(actionName);
                })
                .findFirst()
                .map(action -> {
                    String outputPropertiesJson = null;
                    OutputResponse outputResponse = action.getOutputResponse();

                    if (outputResponse != null && outputResponse.outputSchema() != null) {
                        outputPropertiesJson = ToolUtils.generateOutputPropertiesJson(outputResponse.outputSchema());
                    }

                    Map<String, String> clusterElementTypeKeys = getClusterElementTypeKeys(
                        componentDefinition, componentDefinition.getActionClusterElementTypes(), actionName);

                    return new ActionDetailedInfo(
                        action.getName(), action.getTitle(), action.getDescription(), componentDefinition.getName(),
                        ToolUtils.generateParametersJson(action.getProperties()), clusterElementTypeKeys,
                        outputPropertiesJson);
                })
                .orElseThrow(() -> new ExecutionException(
                    String.format(ACTION_NOT_FOUND, actionName, componentName), ComponentErrorType.GET_ACTION));

            if (log.isDebugEnabled()) {
                log.debug(
                    "getAction({}, {}, {}): Found action '{}' from component '{}'", componentName, actionName, version,
                    actionName, componentName);
            }

            return actionDetailedInfo;
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getAction({}, {}, {}): Failed to get action '{}' from component '{}'", componentName, actionName,
                version, actionName, componentName, e);

            throw new ExecutionException(FAILED_TO_GET_ACTION, e, ComponentErrorType.GET_ACTION);
        }
    }

    @Tool(
        description = "Search components that support a specific cluster element type. Returns a list of components that have cluster elements matching the given cluster element type key")
    public List<ComponentInfo> searchClusterElements(
        @ToolParam(
            description = "The cluster element type key to search for in snake_case") String clusterElementType,
        @ToolParam(
            required = false,
            description = "Filter results by the name of the component. Default is null") String componentName,
        @Nullable ToolContext toolContext) {

        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            List<ComponentInfo> matchingComponents = componentDefinitions.stream()
                .filter(component -> !component.getClusterElements()
                    .isEmpty())
                .filter(component -> component.getClusterElements()
                    .stream()
                    .anyMatch(clusterElement -> {
                        String curClusterElementName = clusterElement.getName();
                        ClusterElementType curClusterElementType = clusterElement.getType();

                        String curClusterElementTypeName = curClusterElementType.name();

                        if (componentName == null || componentName.isEmpty()) {
                            return Objects.equals(curClusterElementName, clusterElementType) ||
                                Objects.equals(curClusterElementType.key(), clusterElementType) ||
                                Objects.equals(curClusterElementTypeName.toLowerCase(), clusterElementType);
                        }

                        return Objects.equals(curClusterElementName, clusterElementType)
                            || ((Objects.equals(curClusterElementType.key(), clusterElementType) ||
                                Objects.equals(curClusterElementTypeName.toLowerCase(), clusterElementType)) &&
                                Objects.equals(clusterElement.getComponentName(), componentName));
                    }))
                .map(component -> new ComponentInfo(
                    component.getName(),
                    component.getDescription(),
                    component.getVersion(),
                    null,
                    null,
                    component.getClusterElements()
                        .stream()
                        .map(ClusterElementDefinition::getName)
                        .toList(),
                    null))
                .toList();

            if (matchingComponents.isEmpty()) {
                checkClusterElementType(clusterElementType, componentDefinitions);
            }

            if (log.isDebugEnabled()) {
                log.debug("searchClusterElements({}, {}): Found {} components matching cluster element type '{}'",
                    clusterElementType, componentName, matchingComponents.size(), clusterElementType);
            }

            return matchingComponents;
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error("searchClusterElements({}, {}): Failed to search cluster elements with type '{}'",
                clusterElementType, componentName, clusterElementType, e);

            throw new ExecutionException(FAILED_TO_SEARCH_ACTIONS, e, ComponentErrorType.SEARCH_ACTIONS);
        }
    }

    @Tool(
        description = "Get detailed information about a specific cluster element. Returns comprehensive cluster element information including properties and configuration")
    public ActionDetailedInfo getClusterElement(
        @ToolParam(
            description = "The name of the component that contains the cluster element in camel case") String componentName,
        @ToolParam(description = "The name of the cluster element to retrieve in camel case") String clusterElementName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_ACTION);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            ActionDetailedInfo actionDetailedInfo = componentDefinition.getClusterElements()
                .stream()
                .filter(clusterElementDefinition -> clusterElementDefinition.getName()
                    .equals(clusterElementName))
                .findFirst()
                .map(clusterElement -> {
                    String outputPropertiesJson = null;
                    OutputResponse outputResponse = clusterElement.getOutputResponse();

                    if (outputResponse != null && outputResponse.outputSchema() != null) {
                        outputPropertiesJson = ToolUtils.generateOutputPropertiesJson(outputResponse.outputSchema());
                    }

                    Map<String, String> clusterElementTypeKeys = null;
                    if (componentDefinition.isClusterElement()) {
                        clusterElementTypeKeys = getClusterElementTypeKeys(
                            componentDefinition, componentDefinition.getClusterElementClusterElementTypes(),
                            clusterElementName);
                    }

                    return new ActionDetailedInfo(
                        clusterElement.getName(), clusterElement.getTitle(), clusterElement.getDescription(),
                        componentDefinition.getName(),
                        ToolUtils.generateParametersJson(clusterElement.getProperties()), clusterElementTypeKeys,
                        outputPropertiesJson);
                })
                .orElseThrow(() -> new ExecutionException(
                    String.format(ACTION_NOT_FOUND, clusterElementName, componentName),
                    ComponentErrorType.GET_ACTION));

            if (log.isDebugEnabled()) {
                log.debug("getClusterElement({}, {}, {}): Found cluster element '{}' from component '{}'",
                    componentName, clusterElementName, version, clusterElementName, componentName);
            }

            return actionDetailedInfo;

        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getClusterElement({}, {}, {}): Failed to get cluster element '{}' from component '{}'", componentName,
                clusterElementName, version, clusterElementName, componentName, e);

            throw new ExecutionException(FAILED_TO_GET_ACTION, e, ComponentErrorType.GET_ACTION);
        }
    }

    @Tool(
        description = "Search actions across all components. Returns at most 30 actions matching a word of the search query, best first")
    public List<ActionMinimalInfo> searchActions(
        @ToolParam(description = "The search query to match against action names and descriptions") String query,
        @Nullable ToolContext toolContext) {

        List<ActionMinimalInfo> matchingActions = findActions(query, toolContext);

        return matchingActions.stream()
            .limit(MAX_SEARCH_RESULTS)
            .toList();
    }

    List<ActionMinimalInfo> findActions(String query, @Nullable ToolContext toolContext) {
        try {
            List<ComponentDefinition> componentDefinitions = getAllowedComponentDefinitions(toolContext);

            String lowerQuery = StringUtils.trim(query.toLowerCase());

            List<ActionMinimalInfo> matchingActions = componentDefinitions.stream()
                .flatMap(component -> component.getActions()
                    .stream()
                    .filter(actionDefinition -> ToolUtils.matchesQuery(
                        actionDefinition.getName(), actionDefinition.getDescription(), component.getName(),
                        component.getDescription(), lowerQuery))
                    .map(actionDefinition -> new ActionMinimalInfo(
                        actionDefinition.getName(), actionDefinition.getDescription(), component.getName())))
                .sorted((action1, action2) -> ToolUtils.compareTasks(
                    action1.name(), action1.description(), action1.componentName(), action2.name(),
                    action2.description(), action2.componentName(), lowerQuery))
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchActions({}): Found {} actions matching query '{}'", query, matchingActions.size(), query);
            }

            return matchingActions;
        } catch (Exception e) {
            log.error("searchActions({}): Failed to search actions with query '{}'", query, query, e);

            throw new ExecutionException(FAILED_TO_SEARCH_ACTIONS, e, ComponentErrorType.SEARCH_ACTIONS);
        }
    }

    @Tool(
        description = "Get the action definition template for the specific action. Returns a structured JSON with template and conditional parameters")
    public String getActionDefinition(
        @ToolParam(
            description = "The name of the component that contains the action in camel case") String componentName,
        @ToolParam(description = "The name of the action to generate definition for in camel case") String actionName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GENERATE_ACTION_DEFINITION);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            // Get the actual action to extract its properties
            var action = componentDefinition.getActions()
                .stream()
                .filter(actionDefinition -> Objects.equals(actionDefinition.getName(), actionName))
                .findFirst()
                .orElseThrow(() -> new ExecutionException(
                    String.format(ACTION_NOT_FOUND, actionName, componentName),
                    ComponentErrorType.GENERATE_ACTION_DEFINITION));
            String parametersJson = ToolUtils.generateParametersJson(action.getProperties());

            // Generate the action definition using the template with actual parameters
            String actionDefinition = DEFAULT_ACTION_DEFINITION
                .replace("{actionName}", actionName)
                .replace("{componentName}", componentName)
                .replace("{componentVersion}", String.valueOf(componentDefinition.getVersion()))
                .replace("\"parameters\": {}", "\"parameters\": " + parametersJson);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getActionDefinition({}, {}, {}): Generated action definition for {}:{}", componentName, actionName,
                    version, componentName, actionName);
            }

            return actionDefinition;
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getActionDefinition({}, {}, {}): Failed to generate action definition for '{}:{}'", componentName,
                actionName, version, componentName, actionName, e);

            throw new ExecutionException(
                FAILED_TO_GENERATE_ACTION_DEFINITION, e, ComponentErrorType.GENERATE_ACTION_DEFINITION);
        }
    }

    @Tool(
        description = "Get the output property of a specific trigger, action or cluster element. Returns the structure of the output property")
    public PropertyInfo getOutputProperty(
        @ToolParam(
            description = "The name of the component that contains the trigger, action or cluster element in camel case") String componentName,
        @ToolParam(
            description = "The name of the trigger, action or cluster element to retrieve output properties for in camel case") String operationName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_OUTPUT_PROPERTIES);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            OutputResponse outputResponse = null;

            // First, try to find in triggers
            var triggerOptional = componentDefinition.getTriggers()
                .stream()
                .filter(trigger -> {
                    String name = trigger.getName();

                    return name.equals(operationName);
                })
                .findFirst();

            if (triggerOptional.isPresent()) {
                var trigger = triggerOptional.get();

                if (trigger.isOutputDefined()) {
                    if (trigger.isOutputSchemaDefined()) {
                        outputResponse = trigger.getOutputResponse();
                    } else if (trigger.isOutputFunctionDefined()) {
                        outputResponse = triggerDefinitionFacade.executeOutput(
                            componentDefinition.getName(), componentDefinition.getVersion(), trigger.getName(),
                            Map.of(), null);
                    }
                }
            } else {
                // If not found in triggers, try actions
                var actionOptional = componentDefinition.getActions()
                    .stream()
                    .filter(action -> Objects.equals(action.getName(), operationName))
                    .findFirst();

                if (actionOptional.isPresent()) {
                    var actionDefinition = actionOptional.get();

                    if (actionDefinition.isOutputDefined()) {
                        if (actionDefinition.isOutputSchemaDefined()) {
                            outputResponse = actionDefinition.getOutputResponse();
                        } else if (actionDefinition.isOutputFunctionDefined()) {
                            outputResponse = executeActionOutput(componentDefinition, actionDefinition);
                        }
                    }
                } else {
                    // If not found in actions, try cluster elements
                    var clusterElementOptional = componentDefinition.getClusterElements()
                        .stream()
                        .filter(clusterElement -> Objects.equals(clusterElement.getName(), operationName))
                        .findFirst();

                    if (clusterElementOptional.isPresent()) {
                        var clusterElement = clusterElementOptional.get();

                        if (clusterElement.isOutputDefined() && clusterElement.isOutputSchemaDefined()) {
                            outputResponse = clusterElement.getOutputResponse();
                        }
                    } else {
                        throw new ExecutionException(
                            String.format(OPERATION_NOT_FOUND, operationName, componentName),
                            ComponentErrorType.OPERATION_NOT_FOUND);
                    }
                }
            }

            BaseProperty outputSchema = outputResponse == null ? null : outputResponse.outputSchema();

            if (outputSchema == null) {
                return null;
            }

            if (log.isDebugEnabled()) {
                log.debug(
                    "getOutputProperty({}, {}, {}): Retrieved output properties for {}:{}", componentName,
                    operationName, version, componentName, operationName);
            }

            return ToolUtils.convertToPropertyInfo(outputSchema);
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getOutputProperty({}, {}, {}): Failed to get output properties for '{}:{}'", componentName,
                operationName, version, componentName, operationName, e);

            throw ToolUtils.toToolExecutionException(
                "get output properties", e, ComponentErrorType.GET_OUTPUT_PROPERTIES);
        }
    }

    @Tool(
        description = "Get all properties of a specific trigger, action or cluster element. Returns a hierarchical list of properties including nested properties")
    public List<PropertyInfo> getProperties(
        @ToolParam(
            description = "The name of the component that contains the trigger, action or cluster element in camel case") String componentName,
        @ToolParam(
            description = "The name of the trigger, action or cluster element to retrieve properties for in camel case") String operationName,
        @ToolParam(required = false, description = "The version of the component") Integer version,
        @Nullable ToolContext toolContext) {

        checkAllowedComponent(componentName, toolContext, ComponentErrorType.GET_PROPERTIES);

        try {
            ComponentDefinition componentDefinition = getComponentDefinition(componentName, version);

            List<? extends BaseProperty> properties;

            // First try to find in triggers
            var triggerOptional = componentDefinition.getTriggers()
                .stream()
                .filter(triggerDefinition -> {
                    String name = triggerDefinition.getName();

                    return name.equals(operationName);
                })
                .findFirst();

            if (triggerOptional.isPresent()) {
                TriggerDefinition triggerDefinition = triggerOptional.get();

                properties = triggerDefinition.getProperties();
            } else {
                // If not found in triggers, try actions
                var actionOptional = componentDefinition.getActions()
                    .stream()
                    .filter(actionDefinition -> {
                        String name = actionDefinition.getName();

                        return name.equals(operationName);
                    })
                    .findFirst();

                if (actionOptional.isPresent()) {
                    ActionDefinition actionDefinition = actionOptional.get();

                    properties = actionDefinition.getProperties();
                } else {
                    // If not found in actions, try cluster elements
                    var clusterElementOptional = componentDefinition.getClusterElements()
                        .stream()
                        .filter(clusterElement -> Objects.equals(clusterElement.getName(), operationName))
                        .findFirst();

                    if (clusterElementOptional.isPresent()) {
                        properties = clusterElementOptional.get()
                            .getProperties();
                    } else {
                        throw new ExecutionException(
                            String.format(OPERATION_NOT_FOUND, operationName, componentName),
                            ComponentErrorType.OPERATION_NOT_FOUND);
                    }
                }
            }

            if (log.isDebugEnabled()) {
                log.debug("getProperties({}, {}, {}): Retrieved {} properties for {}:{}", componentName,
                    operationName, version, properties.size(), componentName, operationName);
            }

            return ToolUtils.convertToPropertyInfoList(properties);
        } catch (ExecutionException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                "getProperties({}, {}, {}): Failed to get properties for '{}:{}'", componentName, operationName,
                version, componentName, operationName, e);

            throw new ExecutionException(FAILED_TO_GET_PROPERTIES, e, ComponentErrorType.GET_PROPERTIES);
        }
    }

    /**
     * Returns the slots of one action or cluster element. A component that does not say which of its slots belong to it
     * has all of them there.
     */
    private static Map<String, String> getClusterElementTypeKeys(
        ComponentDefinition componentDefinition, @Nullable Map<String, List<String>> operationClusterElementTypes,
        String operationName) {

        List<String> namesOrKeys = operationClusterElementTypes == null
            ? null : operationClusterElementTypes.get(operationName);

        return componentDefinition.getClusterElementTypes()
            .stream()
            .filter(
                clusterElementType -> namesOrKeys == null || namesOrKeys.contains(clusterElementType.name()) ||
                    namesOrKeys.contains(clusterElementType.key()))
            .collect(
                Collectors.toMap(
                    ClusterElementType::key,
                    clusterElementType -> clusterElementType.multipleElements() ? "array" : "object"));
    }

    private static void checkClusterElementType(
        String clusterElementType, List<ComponentDefinition> componentDefinitions) {

        List<ClusterElementDefinition> clusterElementDefinitions =
            componentDefinitions.stream()
                .flatMap(componentDefinition -> componentDefinition.getClusterElements()
                    .stream())
                .toList();

        boolean known = clusterElementDefinitions.stream()
            .anyMatch(clusterElementDefinition -> {
                ClusterElementType curClusterElementType = clusterElementDefinition.getType();
                String curClusterElementTypeName = curClusterElementType.name();

                return Objects.equals(clusterElementDefinition.getName(), clusterElementType) ||
                    Objects.equals(curClusterElementType.key(), clusterElementType) ||
                    Objects.equals(curClusterElementTypeName.toLowerCase(), clusterElementType);
            });

        if (known) {
            return;
        }

        String clusterElementTypeNames = clusterElementDefinitions.stream()
            .map(ClusterElementDefinition::getType)
            .map(curClusterElementType -> curClusterElementType.name()
                .toLowerCase())
            .distinct()
            .sorted()
            .collect(Collectors.joining(", "));

        throw new ExecutionException(
            CLUSTER_ELEMENT_TYPE_NOT_FOUND.formatted(clusterElementType, clusterElementTypeNames),
            ComponentErrorType.SEARCH_ACTIONS);
    }

    private static void checkAllowedComponent(
        String componentName, @Nullable ToolContext toolContext, ComponentErrorType componentErrorType) {

        if (!AllowedComponentNamesUtils.isAllowed(componentName, toolContext)) {
            throw new ExecutionException(
                AllowedComponentNamesUtils.getNotAllowedMessage(List.of(componentName)), componentErrorType);
        }
    }

    private List<ComponentDefinition> getAllowedComponentDefinitions(@Nullable ToolContext toolContext) {
        return AllowedComponentNamesUtils.filter(
            componentDefinitionFacade.getComponentDefinitions(), ComponentDefinition::getName, toolContext);
    }

    /**
     * Minimal component information record for the response.
     */
    private OutputResponse executeActionOutput(
        ComponentDefinition componentDefinition, ActionDefinition actionDefinition) {

        String componentName = componentDefinition.getName();
        String actionName = actionDefinition.getName();

        try {
            return actionDefinitionFacade.executeOutput(
                componentName, componentDefinition.getVersion(), actionName, Map.of(), Map.of());
        } catch (RuntimeException exception) {
            log.warn(
                "getOutputProperty: output function of '{}:{}' failed: {}", componentName, actionName,
                exception.toString(), exception);

            Class<? extends RuntimeException> exceptionClass = exception.getClass();

            String cause = exceptionClass.getSimpleName();

            if (componentDefinition.isConnectionRequired()) {
                throw new ExecutionException(
                    String.format(
                        "The output of action '%s' is computed by an output function that needs a %s connection " +
                            "and could not be computed without one (cause: %s). The output becomes available " +
                            "once the task runs with a %s connection.",
                        actionName, componentName, cause, componentName),
                    exception, ComponentErrorType.GET_OUTPUT_PROPERTIES);
            }

            throw new ExecutionException(
                String.format("The output function of action '%s' failed: %s", actionName, cause), exception,
                ComponentErrorType.GET_OUTPUT_PROPERTIES);
        }
    }

    private ComponentDefinition getComponentDefinition(String componentName, Integer version) {
        return version != null
            ? componentDefinitionFacade.getComponentDefinition(componentName, version)
            : componentDefinitionFacade.getComponentDefinition(componentName, null);
    }

    /**
     * Detailed action information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record ActionDetailedInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the action") String name,
        @JsonProperty("title") @JsonPropertyDescription("The title of the action") String title,
        @JsonProperty("description") @JsonPropertyDescription("The description of the action") String description,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component that contains this action") String componentName,
        @JsonProperty("properties") @JsonPropertyDescription("The properties defined in the action") String properties,
        @JsonProperty("clusterElements") @JsonPropertyDescription("The cluster elements defined in the action. Value contains information on containing multiple elements") Map<String, String> clusterElements,
        @JsonProperty("outputProperties") @JsonPropertyDescription("The output properties of the action (if output is defined)") String outputProperties) {
    }

    /**
     * Action information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record ActionMinimalInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the action") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the action") String description,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component that contains this action") String componentName) {
    }

    @SuppressFBWarnings("EI")
    public record ComponentInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the component") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the component") String description,
        @JsonProperty("version") @JsonPropertyDescription("The version of the component") int version,
        @JsonProperty("categories") @JsonPropertyDescription("The categories that the component belongs to") List<String> category,
        @JsonProperty("triggers") @JsonPropertyDescription("Triggers that are defined in the component") List<String> triggers,
        @JsonProperty("actions") @JsonPropertyDescription("Actions that are defined in the component") List<String> actions,
        @JsonProperty("extra instructions") @JsonPropertyDescription("Optional extra instructions on using this component") String readme) {
    }

    /**
     * Minimal component information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record ComponentMinimalInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the component") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the component") String description,
        @JsonProperty("version") @JsonPropertyDescription("The version of the component") int version) {
    }

    /**
     * Detailed trigger information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TriggerDetailedInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the trigger") String name,
        @JsonProperty("title") @JsonPropertyDescription("The title of the trigger") String title,
        @JsonProperty("description") @JsonPropertyDescription("The description of the trigger") String description,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component that contains this trigger") String componentName,
        @JsonProperty("type") @JsonPropertyDescription("The type of the trigger") String type,
        @JsonProperty("properties") @JsonPropertyDescription("The properties defined in the trigger") String properties,
        @JsonProperty("outputProperties") @JsonPropertyDescription("The output properties of the trigger (if output is defined)") String outputProperties) {
    }

    /**
     * Trigger information record for the response.
     */
    @SuppressFBWarnings("EI")
    public record TriggerMinimalInfo(
        @JsonProperty("name") @JsonPropertyDescription("The name of the trigger") String name,
        @JsonProperty("description") @JsonPropertyDescription("The description of the trigger") String description,
        @JsonProperty("componentName") @JsonPropertyDescription("The name of the component that contains this trigger") String componentName) {
    }

    public static List<ToolCallback> clusterElementLookupToolCallbacks(ComponentTools componentTools) {
        return Arrays.stream(ToolCallbacks.from(componentTools))
            .filter(toolCallback -> CLUSTER_ELEMENT_LOOKUP_TOOL_NAMES.contains(
                toolCallback.getToolDefinition()
                    .name()))
            .toList();
    }
}
