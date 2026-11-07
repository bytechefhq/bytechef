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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
public class ClusterElementToolCallbacks {

    private final AiAgentToolFacade aiAgentToolFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;

    public ClusterElementToolCallbacks(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService) {

        this(aiAgentToolFacade, clusterElementDefinitionService, List.of());
    }

    @SuppressFBWarnings("EI")
    public ClusterElementToolCallbacks(
        AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        this.aiAgentToolFacade = aiAgentToolFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentRuleEnforcers = List.copyOf(componentRuleEnforcers);
    }

    public List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections, ActionContext context) {

        return build(clusterElement, componentConnections, null, context, List.of());
    }

    public List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context) {

        return build(clusterElement, componentConnections, subagentConversationId, context, List.of());
    }

    public List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections, ActionContext context,
        List<ClusterElement> approvalChannelClusterElements) {

        return build(clusterElement, componentConnections, null, context, approvalChannelClusterElements);
    }

    public List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context,
        List<ClusterElement> approvalChannelClusterElements) {

        return build(
            clusterElement, componentConnections, subagentConversationId, context, approvalChannelClusterElements,
            true);
    }

    public List<ToolCallback> buildNonSuspending(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections, ActionContext context) {

        return build(clusterElement, componentConnections, null, context, List.of(), false);
    }

    private List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context,
        List<ClusterElement> approvalChannelClusterElements, boolean suspendable) {

        List<ToolCallback> toolCallbacks = doBuild(
            clusterElement, componentConnections, subagentConversationId, context);

        if (componentRuleEnforcers.isEmpty()) {
            return toolCallbacks;
        }

        ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

        Long connectionId = componentConnection == null ? null : componentConnection.connectionId();

        List<ToolCallback> ruleEnforcingToolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            if (DelegatingToolCallback.unwrap(toolCallback) instanceof RuleEnforcingToolCallback) {
                ruleEnforcingToolCallbacks.add(toolCallback);

                continue;
            }

            ruleEnforcingToolCallbacks.add(
                new RuleEnforcingToolCallback(
                    toolCallback, clusterElement, componentRuleEnforcers, connectionId, context,
                    approvalChannelClusterElements, componentConnections, clusterElementDefinitionService,
                    suspendable));
        }

        return ruleEnforcingToolCallbacks;
    }

    public void recordRuleApprovalResolution(
        List<Long> ruleIds, String componentName, String toolName, String toolCallName, boolean approved,
        @Nullable String approvedBy, @Nullable Long jobId) {

        RuleEnforcingToolCallback.recordApprovalResolution(
            componentRuleEnforcers,
            new ToolCall(componentName, toolName, toolCallName, Map.of(), null, jobId, null, approvedBy, null, null),
            ruleIds, approved, approvedBy);
    }

    private List<ToolCallback> doBuild(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context) {

        Object clusterElementFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        if (clusterElementFunction instanceof MultipleConnectionsToolCallbackProviderFunction providerFunction) {
            try {
                return getProviderToolCallbacks(
                    () -> providerFunction.apply(
                        ParametersFactory.create(clusterElement.getParameters()),
                        getConnectionParameters(componentConnections, clusterElement),
                        ParametersFactory.create(clusterElement.getExtensions()),
                        componentConnections, context),
                    context);
            } catch (Exception exception) {
                throw initializationException(clusterElement, exception, context);
            }
        } else if (clusterElementFunction instanceof ToolCallbackProviderFunction toolCallbackProviderFunction) {
            try {
                ComponentConnection componentConnection = componentConnections.get(
                    clusterElement.getWorkflowNodeName());

                return getProviderToolCallbacks(
                    () -> toolCallbackProviderFunction.apply(
                        ParametersFactory.create(clusterElement.getParameters()),
                        ParametersFactory.create(componentConnection), context),
                    context);
            } catch (Exception exception) {
                throw initializationException(clusterElement, exception, context);
            }
        } else if (clusterElementFunction instanceof MultipleConnectionsToolFunction) {
            return List.of(
                aiAgentToolFacade.getFunctionToolCallback(
                    clusterElement, componentConnections, subagentConversationId, context));
        } else {
            ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

            return List.of(
                aiAgentToolFacade.getFunctionToolCallback(clusterElement, componentConnection, context));
        }
    }

    private static List<ToolCallback> getProviderToolCallbacks(
        ToolCallbackProviderOpener toolCallbackProviderOpener, ActionContext context) throws Exception {

        ToolCallbackProvider toolCallbackProvider = toolCallbackProviderOpener.open();

        if (!(toolCallbackProvider instanceof AutoCloseable autoCloseable)) {
            return Arrays.asList(toolCallbackProvider.getToolCallbacks());
        }

        try {
            return Arrays.stream(toolCallbackProvider.getToolCallbacks())
                .map(toolCallback -> (ToolCallback) new SessionPerCallToolCallback(
                    toolCallback.getToolDefinition(), toolCallback.getToolMetadata(), toolCallbackProviderOpener,
                    context))
                .toList();
        } finally {
            closeQuietly(autoCloseable, context);
        }
    }

    private static void closeQuietly(AutoCloseable autoCloseable, ActionContext context) {
        try {
            autoCloseable.close();
        } catch (Exception exception) {
            context.log(log -> log.warn("Closing a tool callback provider failed: {}", exception.getMessage()));
        }
    }

    private static Parameters getConnectionParameters(
        Map<String, ComponentConnection> componentConnections, ClusterElement clusterElement) {

        ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

        return ParametersFactory.create(componentConnection);
    }

    private static RuntimeException initializationException(
        ClusterElement clusterElement, Throwable cause, ActionContext context) {

        Class<? extends Throwable> causeClass = cause.getClass();

        String message = String.format(
            "Failed to initialize tool callback for cluster element '%s' (component=%s v%d): %s",
            clusterElement.getClusterElementName(), clusterElement.getComponentName(),
            clusterElement.getComponentVersion(),
            cause.getMessage() == null ? causeClass.getSimpleName() : cause.getMessage());

        context.log(log -> log.error(message, cause));

        return new IllegalStateException(message, cause);
    }

    @FunctionalInterface
    private interface ToolCallbackProviderOpener {

        ToolCallbackProvider open() throws Exception;
    }

    private static final class SessionPerCallToolCallback implements ToolCallback {

        private final ActionContext context;
        private final ToolCallbackProviderOpener toolCallbackProviderOpener;
        private final ToolDefinition toolDefinition;
        private final ToolMetadata toolMetadata;

        private SessionPerCallToolCallback(
            ToolDefinition toolDefinition, ToolMetadata toolMetadata,
            ToolCallbackProviderOpener toolCallbackProviderOpener, ActionContext context) {

            this.context = context;
            this.toolCallbackProviderOpener = toolCallbackProviderOpener;
            this.toolDefinition = toolDefinition;
            this.toolMetadata = toolMetadata;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return toolMetadata;
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            ToolCallbackProvider toolCallbackProvider;

            try {
                toolCallbackProvider = toolCallbackProviderOpener.open();
            } catch (Exception exception) {
                throw new ToolExecutionException(toolDefinition, exception);
            }

            try {
                ToolCallback toolCallback = findToolCallback(toolCallbackProvider);

                return toolContext == null ? toolCallback.call(toolInput) : toolCallback.call(toolInput, toolContext);
            } finally {
                if (toolCallbackProvider instanceof AutoCloseable autoCloseable) {
                    closeQuietly(autoCloseable, context);
                }
            }
        }

        private ToolCallback findToolCallback(ToolCallbackProvider toolCallbackProvider) {
            String toolName = toolDefinition.name();

            return Arrays.stream(toolCallbackProvider.getToolCallbacks())
                .filter(toolCallback -> {
                    ToolDefinition currentToolDefinition = toolCallback.getToolDefinition();

                    return toolName.equals(currentToolDefinition.name());
                })
                .findFirst()
                .orElseThrow(() -> new ToolExecutionException(
                    toolDefinition,
                    new IllegalStateException("The tool '" + toolName + "' is no longer offered by its provider.")));
        }
    }
}
