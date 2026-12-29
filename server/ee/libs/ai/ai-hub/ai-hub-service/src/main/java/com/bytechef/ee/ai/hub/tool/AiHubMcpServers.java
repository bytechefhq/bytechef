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
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.facade.WorkspaceConnectionSharingFacade;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubMcpServers {

    static final String MCP_CLIENT_COMPONENT_NAME = "mcpClient";

    static final String MCP_TOOLS_ELEMENT_NAME = "mcpTools";

    static final int MAX_RESULT_LENGTH = 50_000;

    private static final int MCP_CLIENT_COMPONENT_VERSION = 1;

    private static final Logger log = LoggerFactory.getLogger(AiHubMcpServers.class);

    private final AiHubDisabledToolPolicy aiHubDisabledToolPolicy;
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;
    private final AgentConnectionLister connectionLister;
    private final @Nullable WorkspaceConnectionSharingFacade workspaceConnectionSharingFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    AiHubMcpServers(
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy, ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        AgentConnectionLister connectionLister, List<ComponentRuleEnforcer> componentRuleEnforcers,
        @Nullable WorkspaceConnectionSharingFacade workspaceConnectionSharingFacade) {

        this.aiHubDisabledToolPolicy = aiHubDisabledToolPolicy;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.componentRuleEnforcers = List.copyOf(componentRuleEnforcers);
        this.connectionLister = connectionLister;
        this.workspaceConnectionSharingFacade = workspaceConnectionSharingFacade;
    }

    static boolean hasScope(AgentToolInvocationContext invocationContext) {
        return invocationContext != null && invocationContext.workspaceId() != null &&
            invocationContext.environmentId() != null;
    }

    List<AgentConnection> getServers(AgentToolInvocationContext invocationContext) {
        List<AgentConnection> connections = connectionLister.listConnections(
            invocationContext.toConnectionRequest(MCP_CLIENT_COMPONENT_NAME, null));

        Set<Long> grantedConnectionIds = getGrantedConnectionIds(invocationContext, connections);

        return connections.stream()
            .filter(AgentConnection::executable)
            .filter(
                connection -> !connection.privateToOtherUser() || grantedConnectionIds.contains(connection.id()))
            .filter(connection -> !aiHubDisabledToolPolicy.isMcpServerDisabled(invocationContext, connection.id()))
            .toList();
    }

    Optional<AgentConnection> fetchServer(AgentToolInvocationContext invocationContext, long connectionId) {
        return getServers(invocationContext).stream()
            .filter(connection -> connection.id() == connectionId)
            .findFirst();
    }

    List<McpRemoteTool> getTools(AgentConnection server) {
        return clusterElementDefinitionFacade.listMcpTools(
            MCP_CLIENT_COMPONENT_NAME, MCP_CLIENT_COMPONENT_VERSION, MCP_TOOLS_ELEMENT_NAME, Map.of(), server.id());
    }

    String callTool(
        AgentToolInvocationContext invocationContext, AgentConnection server, String toolName,
        Map<String, Object> arguments) {

        ToolCall toolCall = new ToolCall(
            MCP_CLIENT_COMPONENT_NAME, MCP_TOOLS_ELEMENT_NAME, toolName, arguments, server.id(), null, null, null,
            null, PlatformType.AUTOMATION, null, invocationContext.workspaceId());

        Decision decision = ComponentRuleEnforcerUtils.enforceBeforeCall(componentRuleEnforcers, toolCall);

        Optional<Map<String, Object>> denialOptional = ComponentRuleEnforcerUtils.fetchNonSuspendableDenial(
            decision, ClusterElementToolCallback.NON_SUSPENDABLE_APPROVAL_REASON);

        if (denialOptional.isPresent()) {
            return JsonUtils.write(denialOptional.get());
        }

        Map<String, Object> result;

        try {
            result = clusterElementDefinitionFacade.callMcpTool(
                MCP_CLIENT_COMPONENT_NAME, MCP_CLIENT_COMPONENT_VERSION, MCP_TOOLS_ELEMENT_NAME, Map.of(), server.id(),
                toolName, arguments);
        } catch (RuntimeException exception) {
            return callFailure(server, toolName, exception);
        }

        ComponentRuleEnforcerUtils.recordAfterCall(componentRuleEnforcers, toolCall, result);

        return JsonUtils.write(toResponse(server, toolName, result));
    }

    private String callFailure(AgentConnection server, String toolName, RuntimeException exception) {
        if (isIllegalArgument(exception) && isToolMissing(server, toolName)) {
            return ToolErrors.toolError(
                "MCP server '" + server.name() + "' has no tool named '" + toolName + "'. Call " +
                    ListMcpServerToolsToolCallback.TOOL_NAME + " with its connectionId to see its tools.");
        }

        log.warn("A tool call on MCP server connection {} failed", server.id(), exception);

        return ToolErrors.toolError(
            "MCP server '" + server.name() + "' did not confirm the call, so the action may or may not have run. " +
                "Check whether it ran before you try again. The server may be slow or unreachable, or its login may " +
                "have expired. The user can check its connection.");
    }

    private Set<Long> getGrantedConnectionIds(
        AgentToolInvocationContext invocationContext, List<AgentConnection> connections) {

        List<Long> privateConnectionIds = connections.stream()
            .filter(AgentConnection::privateToOtherUser)
            .map(AgentConnection::id)
            .toList();

        Long userId = invocationContext.userId();

        if (privateConnectionIds.isEmpty() || userId == null || workspaceConnectionSharingFacade == null) {
            return Set.of();
        }

        return workspaceConnectionSharingFacade.filterGrantedConnectionIds(userId, privateConnectionIds);
    }

    private static boolean isIllegalArgument(RuntimeException exception) {
        return exception instanceof IllegalArgumentException ||
            exception.getCause() instanceof IllegalArgumentException;
    }

    private boolean isToolMissing(AgentConnection server, String toolName) {
        try {
            return getTools(server).stream()
                .noneMatch(mcpRemoteTool -> toolName.equals(mcpRemoteTool.name()));
        } catch (RuntimeException exception) {
            log.debug("Could not list the tools of MCP server connection {}", server.id(), exception);

            return false;
        }
    }

    static String serverFailure(AgentConnection server, RuntimeException exception) {
        log.warn("MCP server connection {} failed", server.id(), exception);

        return ToolErrors.toolError(
            "MCP server '" + server.name() + "' did not complete the request. It may be unreachable, or its login " +
                "may have expired. The user can check its connection.");
    }

    static String unknownServer(long connectionId) {
        return ToolErrors.toolError(
            "MCP server " + connectionId + " is not available in this chat. Call " +
                ListMcpServerToolsToolCallback.TOOL_NAME + " without arguments to see the available servers.");
    }

    private static Map<String, Object> toResponse(
        AgentConnection server, String toolName, Map<String, Object> result) {

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("server", server.name());
        response.put("toolName", toolName);

        String resultJson = JsonUtils.write(result);

        if (resultJson.length() > MAX_RESULT_LENGTH) {
            response.put("result", resultJson.substring(0, MAX_RESULT_LENGTH));
            response.put("truncated", true);
        } else {
            response.put("result", result);
        }

        return response;
    }
}
