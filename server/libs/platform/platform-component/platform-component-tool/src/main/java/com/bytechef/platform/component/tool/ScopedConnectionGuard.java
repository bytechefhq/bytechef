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

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnection;
import com.bytechef.ai.tool.connection.AgentConnectionLister.AgentConnectionRequest;
import com.bytechef.ai.tool.connection.WorkspaceConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Limits a confined run (one that carries a scoped project or skips automation authorization) to the connections its
 * caller is entitled to use.
 *
 * @author Ivica Cardic
 */
@Component
public class ScopedConnectionGuard {

    public static final String NOT_ENTITLED_MESSAGE = "This chat can only use connections its user is entitled to use.";
    public static final String UNVERIFIED_MESSAGE =
        "This chat could not verify that its user may use the connection. Try again later.";
    public static final String NO_WORKSPACE_MESSAGE =
        "This chat has no workspace and environment, so it cannot use a connection. Retry without connectionId.";

    private static final Logger log = LoggerFactory.getLogger(ScopedConnectionGuard.class);

    private final ObjectProvider<AgentConnectionLister> connectionListersProvider;
    private final ObjectProvider<WorkspaceConnectionLister> workspaceConnectionListerProvider;

    @SuppressFBWarnings("EI")
    public ScopedConnectionGuard(
        ObjectProvider<AgentConnectionLister> connectionListersProvider,
        ObjectProvider<WorkspaceConnectionLister> workspaceConnectionListerProvider) {

        this.connectionListersProvider = connectionListersProvider;
        this.workspaceConnectionListerProvider = workspaceConnectionListerProvider;
    }

    public boolean isEntitled(
        @Nullable String componentName, @Nullable Long connectionId, @Nullable ToolContext toolContext) {

        return fetchDenialMessage(componentName, connectionId, toolContext) == null;
    }

    public @Nullable String toolErrorIfNotEntitled(
        @Nullable String componentName, @Nullable Long connectionId, @Nullable ToolContext toolContext) {

        String denialMessage = fetchDenialMessage(componentName, connectionId, toolContext);

        return denialMessage == null ? null : ToolErrors.toolError(denialMessage);
    }

    public @Nullable String fetchDenialMessage(
        @Nullable String componentName, @Nullable Long connectionId, @Nullable ToolContext toolContext) {

        if (connectionId == null) {
            return null;
        }

        if (!ScopedProjectToolContext.isConfined(toolContext)) {
            return fetchWorkspaceDenialMessage(
                componentName, connectionId, AgentToolInvocationContext.fromToolContext(toolContext));
        }

        if (ScopedProjectToolContext.fetchScopedProjectId(toolContext) == null) {
            log.warn(
                "Rejected connection {} for component {}: the run skips automation authorization but carries no "
                    + "scoped project",
                connectionId, componentName);

            return NOT_ENTITLED_MESSAGE;
        }

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            log.warn(
                "Rejected connection {} for component {}: the scoped run carries no invocation context", connectionId,
                componentName);

            return UNVERIFIED_MESSAGE;
        }

        AgentConnectionRequest request = invocationContext.toConnectionRequest(componentName, null);

        List<AgentConnectionLister> connectionListers = connectionListersProvider.orderedStream()
            .toList();

        Optional<AgentConnectionLister> connectionListerOptional = AgentConnectionLister.findSupporting(
            connectionListers, request);

        if (connectionListerOptional.isEmpty()) {
            log.warn(
                "Rejected connection {} for component {}: no connection lister supports the scoped run", connectionId,
                componentName);

            return UNVERIFIED_MESSAGE;
        }

        AgentConnectionLister connectionLister = connectionListerOptional.get();

        return fetchListedDenialMessage(componentName, connectionId, connectionLister::listConnections, request);
    }

    private @Nullable String fetchWorkspaceDenialMessage(
        @Nullable String componentName, long connectionId, @Nullable AgentToolInvocationContext invocationContext) {

        if (invocationContext == null || invocationContext.workspaceId() == null ||
            invocationContext.environmentId() == null) {

            log.warn(
                "Rejected connection {} for component {}: the run carries no workspace and environment", connectionId,
                componentName);

            return NO_WORKSPACE_MESSAGE;
        }

        WorkspaceConnectionLister workspaceConnectionLister = workspaceConnectionListerProvider.getIfAvailable();

        if (workspaceConnectionLister == null) {
            log.warn(
                "Rejected connection {} for component {}: no workspace connection lister is available", connectionId,
                componentName);

            return UNVERIFIED_MESSAGE;
        }

        AgentConnectionRequest request = invocationContext.toConnectionRequest(componentName, null);

        return fetchListedDenialMessage(componentName, connectionId, workspaceConnectionLister, request);
    }

    private static @Nullable String fetchListedDenialMessage(
        @Nullable String componentName, long connectionId, WorkspaceConnectionLister connectionLister,
        AgentConnectionRequest request) {

        List<AgentConnection> connections;

        try {
            connections = connectionLister.listConnections(request);
        } catch (RuntimeException exception) {
            log.warn(
                "Rejected connection {} for component {}: listing the caller's connections failed", connectionId,
                componentName, exception);

            return UNVERIFIED_MESSAGE;
        }

        boolean entitled = connections.stream()
            .map(AgentConnection::id)
            .anyMatch(id -> Objects.equals(id, connectionId));

        return entitled ? null : NOT_ENTITLED_MESSAGE;
    }
}
