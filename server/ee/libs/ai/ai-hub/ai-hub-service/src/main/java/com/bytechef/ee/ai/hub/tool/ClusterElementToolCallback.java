/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnection;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnectionRequest;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MemoizationUtils;
import com.bytechef.component.ai.llm.util.ToolEnabledUtils;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.exception.AgentToolOnlyException;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.component.util.JsonSchemaGeneratorUtils;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ClusterElementToolCallback implements ToolCallback {

    static final String CONNECTION_ID = "connectionId";

    static final String EMPTY_INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{}}";

    static final String NON_SUSPENDABLE_APPROVAL_REASON =
        "an AI Hub chat cannot pause for an approval. Ask an administrator to change the rule, or run the tool from " +
            "a workflow agent instead.";

    public static final String TOOL_CONTEXT_THROW_REFUSAL_KEY = "bytechef.aiHub.throwRefusal";

    private static final Logger log = LoggerFactory.getLogger(ClusterElementToolCallback.class);

    private final String toolName;
    private final String description;
    private final String componentName;
    private final int componentVersion;
    private final String clusterElementName;
    private final Supplier<String> inputSchemaSupplier;
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;
    private final ConnectionDefinitionService connectionDefinitionService;
    private final AgentConnectionLister connectionLister;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ClusterElementToolCallback(
        String toolName, String description, String componentName, int componentVersion, String clusterElementName,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ConnectionDefinitionService connectionDefinitionService, AgentConnectionLister connectionLister,
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        this.toolName = toolName;
        this.description = description;
        this.componentName = componentName;
        this.componentVersion = componentVersion;
        this.clusterElementName = clusterElementName;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.componentRuleEnforcers = List.copyOf(componentRuleEnforcers);
        this.connectionDefinitionService = connectionDefinitionService;
        this.connectionLister = connectionLister;
        this.inputSchemaSupplier = MemoizationUtils.memoize(
            () -> addConnectionIdProperty(
                generateInputSchema(
                    clusterElementDefinitionService, toolName, componentName, componentVersion,
                    clusterElementName)));
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(toolName)
            .description(description)
            .inputSchema(inputSchemaSupplier.get())
            .build();
    }

    public String getToolName() {
        return toolName;
    }

    public String getComponentName() {
        return componentName;
    }

    public int getComponentVersion() {
        return componentVersion;
    }

    public String getClusterElementName() {
        return clusterElementName;
    }

    public Optional<String> fetchRefusal() {
        return fetchRefusalException()
            .map(refusal -> ToolErrors.toolError(String.valueOf(refusal.getMessage())));
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        Optional<RuntimeException> refusalOptional = fetchRefusalException();

        if (refusalOptional.isPresent()) {
            return refuse(refusalOptional.get(), toolContext);
        }

        try {
            Map<String, Object> inputParameters = toolInput == null || toolInput.isBlank()
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(JsonUtils.read(toolInput, Map.class));

            Object requestedConnectionId = inputParameters.remove(CONNECTION_ID);

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long environmentId = invocationContext == null ? null : invocationContext.environmentId();

            if (invocationContext == null || invocationContext.workspaceId() == null || environmentId == null) {
                return ToolErrors.toolError(
                    "This chat has no workspace and environment, so " + toolName + " cannot run.");
            }

            ConnectionResolution connectionResolution = resolveConnection(invocationContext, requestedConnectionId);

            if (connectionResolution.error() != null) {
                return connectionResolution.error();
            }

            ToolCall toolCall = new ToolCall(
                componentName, clusterElementName, toolName, inputParameters, connectionResolution.connectionId(),
                null, null, null, null, PlatformType.AUTOMATION, null, invocationContext.workspaceId());

            Decision decision = ComponentRuleEnforcerUtils.enforceBeforeCall(componentRuleEnforcers, toolCall);

            Optional<Map<String, Object>> denialOptional = ComponentRuleEnforcerUtils.fetchNonSuspendableDenial(
                decision, NON_SUSPENDABLE_APPROVAL_REASON);

            if (denialOptional.isPresent()) {
                return JsonUtils.write(denialOptional.get());
            }

            Object result = clusterElementDefinitionFacade.executeTool(
                componentName, componentVersion, clusterElementName, inputParameters,
                connectionResolution.connectionId(), environmentId, PlatformType.AUTOMATION);

            ComponentRuleEnforcerUtils.recordAfterCall(componentRuleEnforcers, toolCall, result);

            return JsonUtils.write(result);
        } catch (AgentToolOnlyException exception) {
            return ToolErrors.toolError(String.valueOf(exception.getMessage()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (ComponentDisabledException exception) {
            return refuse(exception, toolContext);
        } catch (IllegalArgumentException exception) {
            return ToolErrors.toolError(String.valueOf(exception.getMessage()));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(ClusterElementToolCallback.class, toolName, exception);
        }
    }

    private Optional<RuntimeException> fetchRefusalException() {
        try {
            clusterElementDefinitionFacade.checkToolEnabled(componentName, componentVersion, clusterElementName);

            return Optional.empty();
        } catch (ComponentDisabledException exception) {
            return Optional.of(exception);
        } catch (RuntimeException exception) {
            log.warn("Could not check whether tool {} is disabled", toolName, exception);

            return Optional.of(new IllegalStateException(ToolEnabledUtils.CHECK_FAILED_MESSAGE, exception));
        }
    }

    private static String refuse(RuntimeException refusal, @Nullable ToolContext toolContext) {
        if (!isRefusalThrown(toolContext)) {
            return ToolErrors.toolError(String.valueOf(refusal.getMessage()));
        }

        if (refusal instanceof ComponentDisabledException) {
            throw new IllegalStateException(refusal.getMessage() + " The tool was not run.", refusal);
        }

        throw refusal;
    }

    private static boolean isRefusalThrown(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return false;
        }

        Map<String, Object> context = toolContext.getContext();

        return Boolean.TRUE.equals(context.get(TOOL_CONTEXT_THROW_REFUSAL_KEY));
    }

    private ConnectionResolution resolveConnection(
        AgentToolInvocationContext invocationContext, @Nullable Object requestedConnectionId) {

        if (!definesConnection()) {
            return new ConnectionResolution(null, null);
        }

        AgentConnectionRequest request = invocationContext.toConnectionRequest(componentName, null);

        List<AgentConnection> connections = connectionLister.listConnections(request);

        if (connections.isEmpty()) {
            Map<String, Object> envelope = new LinkedHashMap<>();

            envelope.put("connectionRequired", true);
            envelope.put("componentName", componentName);
            envelope.put("componentVersion", componentVersion);
            envelope.put(
                "message",
                "No connection for component '" + componentName + "' in this workspace and environment. " +
                    "Ask the user to connect this component before calling " + toolName + ".");

            return new ConnectionResolution(null, JsonUtils.write(envelope));
        }

        if (requestedConnectionId != null) {
            Long connectionId = toConnectionId(requestedConnectionId);

            for (AgentConnection connection : connections) {
                if (connectionId != null && connection.id() == connectionId) {
                    return new ConnectionResolution(connection.id(), null);
                }
            }

            Map<String, Object> envelope = new LinkedHashMap<>();

            envelope.put("connectionNotFound", true);
            envelope.put("componentName", componentName);
            envelope.put("candidates", toCandidates(connections));
            envelope.put(
                "message",
                "Connection " + requestedConnectionId + " is not a connection of '" + componentName + "' in this " +
                    "workspace and environment. Call " + toolName + " again with " + CONNECTION_ID +
                    " set to the id of one of the candidates.");

            return new ConnectionResolution(null, JsonUtils.write(envelope));
        }

        if (connections.size() > 1) {
            Map<String, Object> envelope = new LinkedHashMap<>();

            envelope.put("connectionAmbiguous", true);
            envelope.put("componentName", componentName);
            envelope.put("candidates", toCandidates(connections));
            envelope.put(
                "message",
                "Multiple connections found for '" + componentName + "'. Ask the user which connection to use, " +
                    "then call " + toolName + " again with " + CONNECTION_ID + " set to the id of the chosen " +
                    "candidate.");

            return new ConnectionResolution(null, JsonUtils.write(envelope));
        }

        AgentConnection connection = connections.getFirst();

        return new ConnectionResolution(connection.id(), null);
    }

    private static List<Map<String, Object>> toCandidates(List<AgentConnection> connections) {
        return connections.stream()
            .map(connection -> Map.<String, Object>of("id", connection.id(), "name", connection.name()))
            .toList();
    }

    private static @Nullable Long toConnectionId(Object requestedConnectionId) {
        if (requestedConnectionId instanceof Number number) {
            return number.longValue();
        }

        try {
            return Long.valueOf(String.valueOf(requestedConnectionId));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private String addConnectionIdProperty(String inputSchema) {
        if (!definesConnection()) {
            return inputSchema;
        }

        Map<String, Object> schema = new LinkedHashMap<>(JsonUtils.read(inputSchema, Map.class));

        Map<String, Object> properties = schema.get("properties") instanceof Map<?, ?> propertiesMap
            ? new LinkedHashMap<>((Map<String, Object>) propertiesMap)
            : new LinkedHashMap<>();

        properties.put(
            CONNECTION_ID,
            Map.of(
                "type", "integer",
                "description",
                "Id of the connection to use. Leave it out unless a previous call reported several candidate " +
                    "connections."));

        schema.put("properties", properties);

        return JsonUtils.write(schema);
    }

    private boolean definesConnection() {
        try {
            connectionDefinitionService.getConnectionDefinition(componentName, componentVersion);

            return true;
        } catch (NoSuchElementException exception) {
            return false;
        }
    }

    private static String generateInputSchema(
        ClusterElementDefinitionService clusterElementDefinitionService, String toolName, String componentName,
        int componentVersion, String clusterElementName) {

        try {
            ClusterElementDefinition clusterElementDefinition =
                clusterElementDefinitionService.getClusterElementDefinition(
                    componentName, componentVersion, clusterElementName);

            return JsonSchemaGeneratorUtils.generateInputSchema(clusterElementDefinition.getProperties());
        } catch (RuntimeException exception) {
            log.warn(
                "Could not generate the input schema of tool {} ({} v{}), so it is offered with an empty schema",
                toolName, componentName, componentVersion, exception);

            return EMPTY_INPUT_SCHEMA;
        }
    }

    private record ConnectionResolution(@Nullable Long connectionId, @Nullable String error) {
    }
}
