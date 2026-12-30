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

package com.bytechef.component.ai.agent.utils.cluster;

import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.component.ai.llm.tool.GatedToolCallback;
import com.bytechef.component.ai.llm.util.ToolApprovalRequestUtils;
import com.bytechef.component.ai.llm.util.ToolEnabledUtils;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
public class ApprovalGateToolCallback implements GatedToolCallback {

    private final @Nullable AgentStopSignal agentStopSignal;
    private final ToolCallback delegate;
    private final @Nullable String gateName;
    private final ClusterElement gatedClusterElement;

    private final List<ClusterElement> approvalChannelClusterElements;
    private final Map<String, ComponentConnection> componentConnections;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ActionContextAware actionContext;

    @Nullable
    private final Duration approvalExpiry;

    @Nullable
    private final List<Respondent> respondents;

    public ApprovalGateToolCallback(
        ToolCallback delegate, ClusterElement gatedClusterElement, @Nullable String gateName,
        List<ClusterElement> approvalChannelClusterElements, Map<String, ComponentConnection> componentConnections,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext,
        @Nullable Duration approvalExpiry) {

        this(
            delegate, gatedClusterElement, gateName, approvalChannelClusterElements, componentConnections,
            clusterElementDefinitionService, actionContext, approvalExpiry, null);
    }

    public ApprovalGateToolCallback(
        ToolCallback delegate, ClusterElement gatedClusterElement, @Nullable String gateName,
        List<ClusterElement> approvalChannelClusterElements, Map<String, ComponentConnection> componentConnections,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext,
        @Nullable Duration approvalExpiry, @Nullable List<Respondent> respondents) {

        this.agentStopSignal = AgentStopSignal.fetchCurrent();
        this.delegate = delegate;
        this.gateName = gateName;
        this.gatedClusterElement = gatedClusterElement;
        this.approvalChannelClusterElements = List.copyOf(approvalChannelClusterElements);
        this.componentConnections = Map.copyOf(componentConnections);
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.actionContext = actionContext;
        this.approvalExpiry = approvalExpiry;
        this.respondents = respondents == null ? null : List.copyOf(respondents);
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolCallback getDelegate() {
        return delegate;
    }

    @Override
    public String getGatedComponentName() {
        return gatedClusterElement.getComponentName();
    }

    @Override
    public String getGatedWorkflowNodeName() {
        return gatedClusterElement.getWorkflowNodeName();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        AgentStopSignal.throwIfStopped(agentStopSignal);

        ToolEnabledUtils.checkToolEnabled(
            gatedClusterElement, getToolDefinition(), clusterElementDefinitionService);

        String toolName = getName();

        Instant expiresAt = Instant.now()
            .plus(approvalExpiry != null ? approvalExpiry : ActionContextAware.DEFAULT_APPROVAL_EXPIRY);

        String formTitle = gateName == null || gateName.isBlank()
            ? "Approve tool call: " + toolName : gateName + ": approve tool call " + toolName;
        String formDescription = ToolApprovalRequestUtils.describeToolCall(
            toolName, toolInput, gatedClusterElement, clusterElementDefinitionService);

        return ToolApprovalRequestUtils.raise(
            new ToolApprovalRequestUtils.Request(
                toolName, toolInput, formTitle, formDescription, expiresAt, null, getApprovalChannels(),
                getAdditionalContinueParameters(), clusterElementDefinitionService, actionContext));
    }

    private Map<String, Object> getAdditionalContinueParameters() {
        if (respondents == null) {
            return Map.of();
        }

        return Respondents.toContinueParameters(
            respondents, getApprovalChannels().stream()
                .map(ApprovalChannel::componentConnection)
                .toList());
    }

    private List<ApprovalChannel> getApprovalChannels() {
        return approvalChannelClusterElements.stream()
            .map(clusterElement -> new ApprovalChannel(
                clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                clusterElement.getClusterElementName(), clusterElement.getParameters(),
                componentConnections.get(clusterElement.getWorkflowNodeName())))
            .toList();
    }

    private String getName() {
        ToolDefinition toolDefinition = delegate.getToolDefinition();

        return toolDefinition.name();
    }
}
