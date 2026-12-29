/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubDisabledToolPolicy {

    private final AiHubDisabledToolService aiHubDisabledToolService;

    @SuppressFBWarnings("EI")
    public AiHubDisabledToolPolicy(AiHubDisabledToolService aiHubDisabledToolService) {
        this.aiHubDisabledToolService = aiHubDisabledToolService;
    }

    public Set<String> getDisabledToolNames(
        @Nullable AgentToolInvocationContext invocationContext,
        Collection<ClusterElementToolCallback> clusterElementToolCallbacks) {

        List<AiHubDisabledTool> disabledTools = getDisabledTools(invocationContext);

        if (disabledTools.isEmpty()) {
            return Set.of();
        }

        Set<String> disabledToolNames = new HashSet<>();

        for (ClusterElementToolCallback clusterElementToolCallback : clusterElementToolCallbacks) {
            if (isDisabled(disabledTools, clusterElementToolCallback)) {
                disabledToolNames.add(clusterElementToolCallback.getToolName());
            }
        }

        return disabledToolNames;
    }

    public boolean isDisabled(
        @Nullable AgentToolInvocationContext invocationContext,
        ClusterElementToolCallback clusterElementToolCallback) {

        return isDisabled(getDisabledTools(invocationContext), clusterElementToolCallback);
    }

    public boolean isMcpServerDisabled(AgentToolInvocationContext invocationContext, long connectionId) {
        String serverToolName = String.valueOf(connectionId);

        return getDisabledTools(invocationContext).stream()
            .filter(disabledTool -> AiHubMcpServers.MCP_CLIENT_COMPONENT_NAME.equals(disabledTool.getComponentName()))
            .map(AiHubDisabledTool::getToolName)
            .anyMatch(
                toolName -> toolName == null || toolName.equals(AiHubMcpServers.MCP_TOOLS_ELEMENT_NAME) ||
                    toolName.equals(serverToolName));
    }

    public ToolCallback wrap(ToolCallback toolCallback, ClusterElementToolCallback clusterElementToolCallback) {
        return new AiHubDisabledToolCallback(toolCallback, clusterElementToolCallback, this);
    }

    private List<AiHubDisabledTool> getDisabledTools(@Nullable AgentToolInvocationContext invocationContext) {
        if (invocationContext == null) {
            return List.of();
        }

        Long userId = invocationContext.userId();
        Long workspaceId = invocationContext.workspaceId();

        if (userId == null || workspaceId == null) {
            return List.of();
        }

        String threadId = invocationContext.conversationId();
        String tenantId = invocationContext.tenantId();

        if (tenantId == null) {
            return aiHubDisabledToolService.getDisabledTools(userId, workspaceId, threadId);
        }

        return TenantContext.callWithTenantId(
            tenantId, () -> aiHubDisabledToolService.getDisabledTools(userId, workspaceId, threadId));
    }

    private static boolean isDisabled(
        List<AiHubDisabledTool> disabledTools, ClusterElementToolCallback clusterElementToolCallback) {

        String componentName = clusterElementToolCallback.getComponentName();
        String clusterElementName = clusterElementToolCallback.getClusterElementName();

        for (AiHubDisabledTool disabledTool : disabledTools) {
            String disabledToolName = disabledTool.getToolName();

            if (componentName.equals(disabledTool.getComponentName()) &&
                (disabledToolName == null || disabledToolName.equals(clusterElementName))) {

                return true;
            }
        }

        return false;
    }
}
