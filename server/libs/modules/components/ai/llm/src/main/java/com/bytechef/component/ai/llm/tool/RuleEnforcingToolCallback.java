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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.llm.util.ToolApprovalRequestUtils;
import com.bytechef.component.ai.llm.util.ToolEnabledUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.configuration.domain.ClusterElement;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
public final class RuleEnforcingToolCallback implements ToolCallback {

    static final String DEFERRED_RESULT =
        "{\"deferred\": true, \"reason\": \"Another tool call is awaiting approval. Retry this tool call after the " +
            "pending approval is resolved.\"}";

    private static final String NON_SUSPENDABLE_APPROVAL_REASON =
        "an agent that another agent calls cannot pause for an approval. Ask the user to run it from the main agent " +
            "instead.";

    private static final ApprovalChannel INBOX_APPROVAL_CHANNEL = new ApprovalChannel(
        "approvalTask", 1, "approvalTask", Map.of(), null);

    private static final String REVIEWER_NOTE =
        "\n\nAn administrator rule requires this approval, so the reviewer must be identified and must not be the " +
            "person who started the run. Decide it in ByteChef under Approval Tasks, or with the Approve and Discard " +
            "buttons of a Slack, Telegram, Discord or WhatsApp message. A form, a link or a Mattermost button can " +
            "only discard it, because it does not tell ByteChef who approved.";

    private static final Logger log = LoggerFactory.getLogger(RuleEnforcingToolCallback.class);

    private final @Nullable AgentStopSignal agentStopSignal;
    private final ClusterElement clusterElement;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;

    @Nullable
    private final Long connectionId;

    private final ToolCallback delegate;
    private final Function<Map<String, Object>, Map<String, ?>> inputParametersResolver;
    private final ActionContextAware runContext;

    @Nullable
    private final ActionContextAware suspendableContext;

    @SuppressFBWarnings("EI2")
    public RuleEnforcingToolCallback(
        ToolCallback delegate, ClusterElement clusterElement, List<ComponentRuleEnforcer> componentRuleEnforcers,
        @Nullable Long connectionId, ActionContext actionContext,
        ClusterElementDefinitionService clusterElementDefinitionService, boolean suspendable,
        Function<Map<String, Object>, Map<String, ?>> inputParametersResolver) {

        this.agentStopSignal = AgentStopSignal.fetchCurrent();
        this.delegate = delegate;
        this.inputParametersResolver = inputParametersResolver;
        this.clusterElement = clusterElement;
        this.componentRuleEnforcers = List.copyOf(componentRuleEnforcers);
        this.connectionId = connectionId;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.runContext = fetchRunContext(actionContext, clusterElement).orElseThrow(
            () -> new IllegalStateException(
                "The rules of tool '%s/%s' cannot be checked: its context does not lead to the run".formatted(
                    clusterElement.getComponentName(), clusterElement.getClusterElementName())));
        this.suspendableContext =
            suspendable && actionContext instanceof ActionContextAware actionContextAware ? actionContextAware : null;
    }

    static Optional<ActionContextAware> fetchRunContext(ActionContext context, ClusterElement clusterElement) {
        if (context instanceof ActionContextAware actionContextAware) {
            return Optional.of(actionContextAware);
        }

        if (context instanceof JobContextAware jobContextAware) {
            ActionContext runContext = jobContextAware.toActionContext(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName(), null);

            if (runContext instanceof ActionContextAware actionContextAware) {
                return Optional.of(actionContextAware);
            }
        }

        return Optional.empty();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        AgentStopSignal.throwIfStopped(agentStopSignal);

        ToolEnabledUtils.checkToolEnabled(clusterElement, getToolDefinition(), clusterElementDefinitionService);

        if (componentRuleEnforcers.isEmpty()) {
            return delegate.call(toolInput, toolContext);
        }

        ToolCall toolCall = toToolCall(toolInput, toolContext);

        // the rules allowed the call before its agents paused the run
        if (AgentToolPause.isResumed()) {
            return callDelegate(toolInput, toolContext, toolCall);
        }

        Decision decision = ComponentRuleEnforcerUtils.enforceBeforeCall(componentRuleEnforcers, toolCall);

        if (decision instanceof Decision.Block block) {
            return JsonUtils.write(ComponentRuleEnforcerUtils.toDenial(block.reason()));
        }

        if (decision instanceof Decision.RequireApproval requireApproval) {
            if (suspendableContext == null) {
                Optional<Map<String, Object>> denialOptional = ComponentRuleEnforcerUtils.fetchNonSuspendableDenial(
                    requireApproval, NON_SUSPENDABLE_APPROVAL_REASON);

                return JsonUtils.write(denialOptional.orElseThrow());
            }

            if (suspendableContext.getSuspend() != null) {
                return DEFERRED_RESULT;
            }

            String toolCallDescription = ToolApprovalRequestUtils.describeToolCall(
                toolCall.toolCallName(), toolInput, clusterElement, clusterElementDefinitionService);

            String formDescription = requireApproval.description() + "\n\n" + toolCallDescription + REVIEWER_NOTE;

            return ToolApprovalRequestUtils.raise(
                new ToolApprovalRequestUtils.Request(
                    toolCall.toolCallName(), toolInput, requireApproval.title(), formDescription,
                    requireApproval.expiresAt(), INBOX_APPROVAL_CHANNEL, requireApproval.approvalChannels(),
                    toContinueParameters(requireApproval, toolCall), clusterElementDefinitionService,
                    suspendableContext));
        }

        return callDelegate(toolInput, toolContext, toolCall);
    }

    private String callDelegate(String toolInput, @Nullable ToolContext toolContext, ToolCall toolCall) {
        String result = delegate.call(toolInput, toolContext);

        // the call has no result yet: a marker of the pause is not what a rule should check

        if (ToolSuspension.isDeferredToolResult(result) ||
            ToolSuspension.isSuspendedToolResult(result, actionContext.getSuspend())) {

            return result;
        }

        ComponentRuleEnforcerUtils.recordAfterCall(componentRuleEnforcers, toolCall, parseResult(result));

        return result;
    }

    private ToolCall toToolCall(String toolInput, @Nullable ToolContext toolContext) {
        ToolDefinition toolDefinition = delegate.getToolDefinition();
        boolean persistedJob = !runContext.isEditorEnvironment();

        return new ToolCall(
            clusterElement.getComponentName(), clusterElement.getClusterElementName(), toolDefinition.name(),
            resolveInputParameters(toolInput), connectionId, persistedJob ? runContext.getJobId() : null,
            persistedJob ? runContext.getTaskExecutionId() : null, fetchApprovedBy(toolContext),
            runContext.getJobPrincipalId(), runContext.getPlatformType(), runContext.getWorkflowId(), null);
    }

    private static Map<String, Object> toContinueParameters(
        Decision.RequireApproval requireApproval, ToolCall toolCall) {

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true);
        continueParameters.put(ToolSuspendConstants.RULE_IDS, requireApproval.ruleIds());
        continueParameters.put(ToolSuspendConstants.RULE_COMPONENT_NAME, toolCall.componentName());
        continueParameters.put(ToolSuspendConstants.RULE_TOOL_NAME, toolCall.toolName());

        if (requireApproval.triggeredBy() != null) {
            continueParameters.put(ToolSuspendConstants.RULE_TRIGGERED_BY, requireApproval.triggeredBy());
        }

        if (requireApproval.approverWorkspaceId() != null) {
            continueParameters.put(ToolSuspendConstants.RULE_WORKSPACE_ID, requireApproval.approverWorkspaceId());
        }

        return continueParameters;
    }

    @Nullable
    private static Object parseResult(@Nullable String result) {
        if (result == null) {
            return null;
        }

        try {
            Object output = JsonUtils.read(result);

            return output instanceof Map<?, ?> || output instanceof List<?> ? output : result;
        } catch (RuntimeException exception) {
            return result;
        }
    }

    private Map<String, ?> resolveInputParameters(String toolInput) {
        Map<String, ?> inputParameters = parseToolInput(toolInput);

        try {
            return inputParametersResolver.apply(new HashMap<>(inputParameters));
        } catch (RuntimeException exception) {
            log.warn(
                "Could not resolve the configured parameters of tool '{}'; evaluating rules on the model arguments",
                clusterElement.getClusterElementName(), exception);

            return inputParameters;
        }
    }

    private static Map<String, ?> parseToolInput(String toolInput) {
        try {
            return JsonUtils.readMap(toolInput);
        } catch (RuntimeException exception) {
            return Map.of();
        }
    }

    @Nullable
    private static String fetchApprovedBy(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        return context.get(AiAgentToolContext.APPROVED_BY_KEY) instanceof String approvedBy ? approvedBy : null;
    }
}
