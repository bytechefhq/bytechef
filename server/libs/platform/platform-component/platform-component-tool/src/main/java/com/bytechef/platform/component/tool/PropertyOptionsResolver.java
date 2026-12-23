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

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class PropertyOptionsResolver {

    private final SecurityContextRehydrator securityContextRehydrator;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public PropertyOptionsResolver(SecurityContextRehydrator securityContextRehydrator) {
        this.securityContextRehydrator = securityContextRehydrator;
    }

    /**
     * Delegates security context rehydration to {@link SecurityContextRehydrator}. See that class for the full
     * behaviour contract.
     */
    public <T> T withUserSecurityContext(@Nullable Long userId, Supplier<T> action) {
        return securityContextRehydrator.withUserSecurityContext(userId, action);
    }

    public Map<String, Object> buildSuccessEnvelope(
        String componentName, String entityKey, String entityName, String propertyName, List<Option> options,
        boolean truncated) {

        List<Map<String, Object>> optionRows = new ArrayList<>(options.size());

        for (Option option : options) {
            Map<String, Object> optionRow = new LinkedHashMap<>();

            optionRow.put("label", option.getLabel());
            optionRow.put("value", option.getValue());

            optionRows.add(optionRow);
        }

        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("componentName", componentName);
        envelope.put(entityKey, entityName);
        envelope.put("propertyName", propertyName);
        envelope.put("options", optionRows);
        envelope.put("truncated", truncated);

        return envelope;
    }

    /**
     * Builds the {@code connection_required} error envelope returned when the LLM invoked the lookup without a
     * {@code connectionId} for a property whose options provider needs an active connection.
     */
    public Map<String, Object> connectionRequiredEnvelope(String componentName) {
        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("error", "connection_required");
        envelope.put("componentName", componentName);
        envelope.put(
            "hint",
            "No connectionId supplied. Call listConnectionsForComponent (listConnections over the management MCP " +
                "server) for '" + componentName + "' to pick an existing one, or create a connection in ByteChef, " +
                "then retry.");

        return envelope;
    }

    /**
     * Builds the {@code dependency_missing} error envelope returned when the options provider requires sibling input
     * properties that the LLM did not include in {@code inputParameters}.
     */
    public Map<String, Object> dependencyMissingEnvelope(List<String> missing) {
        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("error", "dependency_missing");
        envelope.put("missing", missing);
        envelope.put("hint", "Place values for these siblings first and include them in inputParameters, then retry.");

        return envelope;
    }

    /**
     * Builds the {@code no_options_for_property} error envelope returned when the resolved property has no dynamic
     * options provider — typically a free-form string / number property whose value the LLM should set directly.
     */
    public Map<String, Object> noOptionsForPropertyEnvelope() {
        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("error", "no_options_for_property");
        envelope.put(
            "hint",
            "This property does not have dynamic options. Set the value directly per the property's description.");

        return envelope;
    }

    public Map<String, Object> entityNotFoundEnvelope(
        String errorCode, String entityKey, String requested, List<String> valid) {

        Map<String, Object> envelope = new LinkedHashMap<>();

        envelope.put("error", errorCode);
        envelope.put(entityKey, requested);
        envelope.put("valid", valid);
        envelope.put(
            "hint",
            "No " + entityKey + " '" + requested + "' exists on this component. Retry with one of the names listed in" +
                " 'valid'.");

        return envelope;
    }

    /**
     * Outcome of a property-options resolution: either a structured {@link Failure} envelope (with the metric tag the
     * caller should record) or a {@link Success} carrying the capped options. Lets the lookup callbacks (which format
     * success as an LLM envelope) and the select callbacks (which format it as a client render marker) share the entire
     * gating + fetch sequence.
     */
    public sealed interface OptionsLookupResult {

        @SuppressFBWarnings({
            "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
        })
        record Failure(Map<String, Object> envelope, String metricTag) implements OptionsLookupResult {
        }

        @SuppressFBWarnings({
            "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
        })
        record Success(List<Option> options, boolean truncated) implements OptionsLookupResult {
        }
    }

    /**
     * Runs the full action-property options gating + fetch sequence. Returns a {@link OptionsLookupResult.Failure} with
     * the matching error envelope + metric tag at the first failing gate, or {@link OptionsLookupResult.Success} with
     * the options capped at {@code maxOptions}.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OptionsLookupResult resolveActionPropertyOptions(
        ActionDefinitionService actionDefinitionService, ActionDefinitionFacade actionDefinitionFacade,
        @Nullable AgentToolInvocationContext invocationContext, String componentName, int componentVersion,
        String actionName, String propertyName, @Nullable Map<String, Object> inputParameters,
        @Nullable Long connectionId, @Nullable String searchText, int maxOptions) {

        List<String> validActionNames = actionDefinitionService.getActionDefinitions(componentName, componentVersion)
            .stream()
            .map(ActionDefinition::getName)
            .toList();

        if (!validActionNames.contains(actionName)) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope("action_not_found", "actionName", actionName, validActionNames),
                "action_not_found");
        }

        ActionDefinition actionDefinition = actionDefinitionService.getActionDefinition(
            componentName, componentVersion, actionName);

        List<String> validPropertyNames = actionDefinition.getProperties()
            .stream()
            .map(Property::getName)
            .toList();

        if (!validPropertyNames.contains(topPropertySegment(propertyName))) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope("property_not_found", "propertyName", propertyName, validPropertyNames),
                "property_not_found");
        }

        if (!actionDefinitionService.propertyHasOptionsDataSource(
            componentName, componentVersion, actionName, propertyName)) {

            return new OptionsLookupResult.Failure(noOptionsForPropertyEnvelope(), "no_options");
        }

        List<String> lookupDependsOnPaths = actionDefinitionService.getPropertyLookupDependsOn(
            componentName, componentVersion, actionName, propertyName);

        Map<String, Object> parameters = inputParameters == null ? Map.of() : inputParameters;

        List<String> missing = lookupDependsOnPaths.stream()
            .filter(path -> !parameters.containsKey(path) &&
                !parameters.containsKey(path.substring(path.lastIndexOf('.') + 1)))
            .toList();

        if (!missing.isEmpty()) {
            return new OptionsLookupResult.Failure(dependencyMissingEnvelope(missing), "dependency_missing");
        }

        if (connectionId == null
            && actionDefinitionService.actionDefinesConnection(componentName, componentVersion, actionName)) {

            return new OptionsLookupResult.Failure(connectionRequiredEnvelope(componentName), "connection_required");
        }

        List<Option> options = withUserSecurityContext(
            invocationContext == null ? null : invocationContext.userId(),
            () -> actionDefinitionFacade.executeOptions(
                componentName, componentVersion, actionName, propertyName, parameters, lookupDependsOnPaths,
                searchText == null ? "" : searchText, connectionId));

        return capOptions(options, searchText, maxOptions);
    }

    /**
     * Trigger twin of {@link #resolveActionPropertyOptions}; uses {@code trigger_not_found} and
     * {@code triggerDefinesConnection}.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OptionsLookupResult resolveTriggerPropertyOptions(
        TriggerDefinitionService triggerDefinitionService, TriggerDefinitionFacade triggerDefinitionFacade,
        @Nullable AgentToolInvocationContext invocationContext, String componentName, int componentVersion,
        String triggerName, String propertyName, @Nullable Map<String, Object> inputParameters,
        @Nullable Long connectionId, @Nullable String searchText, int maxOptions) {

        List<String> validTriggerNames = triggerDefinitionService.getTriggerDefinitions(componentName, componentVersion)
            .stream()
            .map(TriggerDefinition::getName)
            .toList();

        if (!validTriggerNames.contains(triggerName)) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope("trigger_not_found", "triggerName", triggerName, validTriggerNames),
                "trigger_not_found");
        }

        TriggerDefinition triggerDefinition =
            triggerDefinitionService.getTriggerDefinition(componentName, componentVersion, triggerName);

        List<String> validPropertyNames = triggerDefinition.getProperties()
            .stream()
            .map(Property::getName)
            .toList();

        if (!validPropertyNames.contains(topPropertySegment(propertyName))) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope("property_not_found", "propertyName", propertyName, validPropertyNames),
                "property_not_found");
        }

        if (!triggerDefinitionService.propertyHasOptionsDataSource(
            componentName, componentVersion, triggerName, propertyName)) {

            return new OptionsLookupResult.Failure(noOptionsForPropertyEnvelope(), "no_options");
        }

        List<String> lookupDependsOnPaths = triggerDefinitionService.getPropertyLookupDependsOn(
            componentName, componentVersion, triggerName, propertyName);

        Map<String, Object> parameters = inputParameters == null ? Map.of() : inputParameters;

        List<String> missing = lookupDependsOnPaths.stream()
            .filter(path -> !parameters.containsKey(path) &&
                !parameters.containsKey(path.substring(path.lastIndexOf('.') + 1)))
            .toList();

        if (!missing.isEmpty()) {
            return new OptionsLookupResult.Failure(dependencyMissingEnvelope(missing), "dependency_missing");
        }

        if (connectionId == null &&
            triggerDefinitionService.triggerDefinesConnection(componentName, componentVersion, triggerName)) {

            return new OptionsLookupResult.Failure(connectionRequiredEnvelope(componentName), "connection_required");
        }

        List<Option> options = withUserSecurityContext(
            invocationContext == null ? null : invocationContext.userId(),
            () -> triggerDefinitionFacade.executeOptions(
                componentName, componentVersion, triggerName, propertyName, parameters, lookupDependsOnPaths,
                searchText == null ? "" : searchText, connectionId));

        return capOptions(options, searchText, maxOptions);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public OptionsLookupResult resolveClusterElementPropertyOptions(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        @Nullable AgentToolInvocationContext invocationContext, String componentName, int componentVersion,
        String clusterElementName, String propertyName, @Nullable Map<String, Object> inputParameters,
        @Nullable Long connectionId, @Nullable String searchText, int maxOptions) {

        List<String> validClusterElementNames = clusterElementDefinitionService
            .getClusterElementDefinitions(componentName, componentVersion)
            .stream()
            .map(ClusterElementDefinition::getName)
            .toList();

        if (!validClusterElementNames.contains(clusterElementName)) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope(
                    "cluster_element_not_found", "clusterElementName", clusterElementName, validClusterElementNames),
                "cluster_element_not_found");
        }

        ClusterElementDefinition clusterElementDefinition = clusterElementDefinitionService
            .getClusterElementDefinition(componentName, componentVersion, clusterElementName);

        List<String> validPropertyNames = clusterElementDefinition.getProperties()
            .stream()
            .map(Property::getName)
            .toList();

        if (!validPropertyNames.contains(topPropertySegment(propertyName))) {
            return new OptionsLookupResult.Failure(
                entityNotFoundEnvelope("property_not_found", "propertyName", propertyName, validPropertyNames),
                "property_not_found");
        }

        if (!clusterElementDefinitionService.propertyHasOptionsDataSource(
            componentName, componentVersion, clusterElementName, propertyName)) {

            return new OptionsLookupResult.Failure(noOptionsForPropertyEnvelope(), "no_options");
        }

        List<String> lookupDependsOnPaths = clusterElementDefinitionService.getPropertyLookupDependsOn(
            componentName, componentVersion, clusterElementName, propertyName);

        Map<String, Object> parameters = inputParameters == null ? Map.of() : inputParameters;

        List<String> missing = lookupDependsOnPaths.stream()
            .filter(path -> !parameters.containsKey(path) &&
                !parameters.containsKey(path.substring(path.lastIndexOf('.') + 1)))
            .toList();

        if (!missing.isEmpty()) {
            return new OptionsLookupResult.Failure(dependencyMissingEnvelope(missing), "dependency_missing");
        }

        if (connectionId == null &&
            clusterElementDefinitionService.clusterElementDefinesConnection(
                componentName, componentVersion, clusterElementName)) {

            return new OptionsLookupResult.Failure(connectionRequiredEnvelope(componentName), "connection_required");
        }

        List<Option> options = withUserSecurityContext(
            invocationContext == null ? null : invocationContext.userId(),
            () -> clusterElementDefinitionFacade.executeOptions(
                componentName, componentVersion, clusterElementName, propertyName, parameters, Map.of(),
                lookupDependsOnPaths, searchText == null ? "" : searchText, connectionId, Map.of(), Map.of()));

        return capOptions(options, searchText, maxOptions);
    }

    /**
     * Top-level container segment of a (possibly dotted / array) property path: {@code parent.child} → {@code parent},
     * {@code items[].id} → {@code items}, {@code channel} → {@code channel}. Existence is checked only at the top
     * level.
     */
    public static String topPropertySegment(String propertyName) {
        int dot = propertyName.indexOf('.');
        int bracket = propertyName.indexOf('[');

        int cut;

        if (dot >= 0 && bracket >= 0) {
            cut = Math.min(dot, bracket);
        } else if (dot >= 0) {
            cut = dot;
        } else {
            cut = bracket;
        }

        return cut >= 0 ? propertyName.substring(0, cut) : propertyName;
    }

    private static OptionsLookupResult capOptions(
        List<Option> options, @Nullable String searchText, int maxOptions) {

        if (options.size() <= maxOptions) {
            return new OptionsLookupResult.Success(options, false);
        }

        List<Option> sortedOptions = new ArrayList<>(options);

        if (searchText != null && !searchText.isBlank()) {
            String searchTerm = searchText.strip();

            sortedOptions.sort(Comparator.comparing(option -> !matches(option, searchTerm)));
        }

        return new OptionsLookupResult.Success(List.copyOf(sortedOptions.subList(0, maxOptions)), true);
    }

    private static boolean matches(Option option, String searchTerm) {
        return Strings.CI.contains(option.getLabel(), searchTerm) ||
            Strings.CI.contains(String.valueOf(option.getValue()), searchTerm);
    }
}
