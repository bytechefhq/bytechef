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

import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.util.ToolEnabledUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.util.JobInputUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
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

    private static final String AI_AGENT = "aiAgent";

    private final AiAgentToolFacade aiAgentToolFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;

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

        return build(clusterElement, componentConnections, null, context);
    }

    public List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context) {

        return build(clusterElement, componentConnections, subagentConversationId, context, true, false);
    }

    public List<ToolCallback> buildNonSuspending(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections, ActionContext context) {

        ActionContext nonSuspendingContext = context;

        if (context instanceof ActionContextAware actionContextAware && actionContextAware.isPausableTestRun()) {
            nonSuspendingContext = actionContextAware.withoutTestRunPause();
        }

        return build(clusterElement, componentConnections, null, nonSuspendingContext, false, false);
    }

    private List<ToolCallback> build(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        @Nullable String subagentConversationId, ActionContext context, boolean suspendable,
        boolean askFirstToolsIncluded) {

        Object clusterElementFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        List<ToolCallback> toolCallbacks = doBuild(
            clusterElementFunction, clusterElement, componentConnections, subagentConversationId, context);

        if (!askFirstToolsIncluded) {
            toolCallbacks = toolCallbacks.stream()
                .filter(toolCallback -> McpToolMetadata.getPermission(
                    toolCallback.getToolMetadata()) != McpToolPermission.ASK)
                .toList();
        }

        if (isCallerRequired(clusterElement)) {
            toolCallbacks = toolCallbacks.stream()
                .map(toolCallback -> (ToolCallback) new CallerRequiredToolCallback(
                    toolCallback, () -> aiAgentToolFacade.isCallerKnown(clusterElement, context)))
                .toList();
        }

        toolCallbacks = toolCallbacks.stream()
            .map(ClusterElementToolCallbacks::toStopAwareToolCallback)
            .toList();

        if (componentRuleEnforcers.isEmpty()) {
            return toolCallbacks;
        }

        ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

        Long connectionId = componentConnection == null ? null : componentConnection.connectionId();

        Function<Map<String, Object>, Map<String, ?>> inputParametersResolver =
            getInputParametersResolver(clusterElementFunction, clusterElement);

        List<ToolCallback> ruleEnforcingToolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            if (DelegatingToolCallback.unwrap(toolCallback) instanceof RuleEnforcingToolCallback) {
                ruleEnforcingToolCallbacks.add(toolCallback);

                continue;
            }

            ruleEnforcingToolCallbacks.add(
                new RuleEnforcingToolCallback(
                    toolCallback, clusterElement, componentRuleEnforcers, connectionId, context,
                    clusterElementDefinitionService, suspendable, inputParametersResolver));
        }

        return ruleEnforcingToolCallbacks;
    }

    public List<ToolCallback> buildForApprovalGate(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections, ActionContext context) {

        return build(clusterElement, componentConnections, null, context, true, true);
    }

    public Optional<ToolCallback> fetchDisabledToolCallback(
        List<ClusterElement> toolClusterElements, String workflowNodeName, String toolName) {

        for (ClusterElement toolClusterElement : toolClusterElements) {
            Optional<ClusterElement> clusterElementOptional = fetchClusterElement(toolClusterElement, workflowNodeName);

            if (clusterElementOptional.isPresent()) {
                return fetchDisabledToolCallback(toolClusterElement, clusterElementOptional.get(), toolName);
            }
        }

        return Optional.empty();
    }

    public void recordRuleApprovalResolution(
        List<Long> ruleIds, String componentName, String toolName, String toolCallName, boolean approved,
        @Nullable String approvedBy, @Nullable String rejectionReason, @Nullable Long jobId,
        @Nullable Long taskExecutionId) {

        ComponentRuleEnforcerUtils.recordApprovalResolution(
            componentRuleEnforcers,
            new ToolCall(componentName, toolName, toolCallName, Map.of(), null, jobId, taskExecutionId, approvedBy,
                null, null),
            ruleIds, approved, approvedBy, rejectionReason);
    }

    private Optional<ToolCallback> fetchDisabledToolCallback(
        ClusterElement toolClusterElement, ClusterElement clusterElement, String toolName) {

        return ToolEnabledUtils.fetchRefusal(toolClusterElement, clusterElementDefinitionService)
            .or(() -> ToolEnabledUtils.fetchRefusal(clusterElement, clusterElementDefinitionService))
            .map(refusal -> new AttributedToolCallback(new DisabledToolCallback(toolName, refusal), clusterElement));
    }

    private List<ToolCallback> doBuild(
        Object clusterElementFunction, ClusterElement clusterElement,
        Map<String, ComponentConnection> componentConnections, @Nullable String subagentConversationId,
        ActionContext context) {

        if (isToolCallbackProvider(clusterElementFunction)) {
            Optional<RuntimeException> refusalOptional = ToolEnabledUtils.fetchRefusal(
                clusterElement, clusterElementDefinitionService);

            if (refusalOptional.isPresent()) {
                return List.of(new DisabledToolCallback(clusterElement.getWorkflowNodeName(), refusalOptional.get()));
            }
        }

        if (clusterElementFunction instanceof MultipleConnectionsToolCallbackProviderFunction providerFunction) {
            try {
                return openToolCallbacks(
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

                return openToolCallbacks(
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
                    clusterElement, componentConnections, subagentConversationId,
                    toToolContext(clusterElement, context)));
        } else {
            ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

            return List.of(
                aiAgentToolFacade.getFunctionToolCallback(clusterElement, componentConnection, context));
        }
    }

    private static Optional<ClusterElement> fetchClusterElement(
        ClusterElement toolClusterElement, String workflowNodeName) {

        if (workflowNodeName.equals(toolClusterElement.getWorkflowNodeName())) {
            return Optional.of(toolClusterElement);
        }

        ClusterElementMap clusterElementMap = ClusterElementMap.of(toolClusterElement.getExtensions());

        return clusterElementMap.getClusterElements(BaseToolFunction.TOOLS)
            .stream()
            .filter(clusterElement -> workflowNodeName.equals(clusterElement.getWorkflowNodeName()))
            .findFirst();
    }

    private static ActionContext toToolContext(ClusterElement clusterElement, ActionContext context) {
        if (!AI_AGENT.equals(clusterElement.getComponentName()) ||
            !AI_AGENT.equals(clusterElement.getClusterElementName())) {

            return context;
        }

        Optional<ActionContextAware> runContextOptional = RuleEnforcingToolCallback.fetchRunContext(
            context, clusterElement);

        return runContextOptional.isPresent() ? runContextOptional.get() : context;
    }

    private Function<Map<String, Object>, Map<String, ?>> getInputParametersResolver(
        Object clusterElementFunction, ClusterElement clusterElement) {

        if (isToolCallbackProvider(clusterElementFunction)) {
            return inputParameters -> inputParameters;
        }

        return inputParameters -> aiAgentToolFacade.resolveToolParameters(clusterElement, inputParameters);
    }

    private static boolean isToolCallbackProvider(Object clusterElementFunction) {
        return clusterElementFunction instanceof MultipleConnectionsToolCallbackProviderFunction ||
            clusterElementFunction instanceof ToolCallbackProviderFunction;
    }

    private static List<ToolCallback> openToolCallbacks(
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

    private static boolean isCallerRequired(ClusterElement clusterElement) {
        return MapUtils.getBoolean(clusterElement.getExtensions(), WorkflowExtConstants.CALLER_REQUIRED, false) ||
            JobInputUtils.containsCaller(clusterElement.getParameters());
    }

    private static ToolCallback toStopAwareToolCallback(ToolCallback toolCallback) {
        ToolCallback unwrapped = DelegatingToolCallback.unwrap(toolCallback);

        if (unwrapped instanceof StopAwareToolCallback || unwrapped instanceof RuleEnforcingToolCallback) {
            return toolCallback;
        }

        return new StopAwareToolCallback(toolCallback);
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

            ToolCallback currentToolCallback = Arrays.stream(toolCallbackProvider.getToolCallbacks())
                .filter(toolCallback -> {
                    ToolDefinition currentToolDefinition = toolCallback.getToolDefinition();

                    return toolName.equals(currentToolDefinition.name());
                })
                .findFirst()
                .orElseThrow(() -> new ToolExecutionException(
                    toolDefinition,
                    new IllegalStateException("The tool '" + toolName + "' is no longer offered by its provider.")));

            McpToolPermission mcpToolPermission = McpToolMetadata.getPermission(toolMetadata);
            McpToolPermission currentMcpToolPermission = McpToolMetadata.getPermission(
                currentToolCallback.getToolMetadata());

            if (mcpToolPermission != null && currentMcpToolPermission != null &&
                currentMcpToolPermission.isStricterThan(mcpToolPermission)) {

                throw new ToolExecutionException(
                    toolDefinition,
                    new IllegalStateException(
                        "The permission of the tool '" + toolName + "' became stricter since it was offered."));
            }

            return currentToolCallback;
        }
    }
}
