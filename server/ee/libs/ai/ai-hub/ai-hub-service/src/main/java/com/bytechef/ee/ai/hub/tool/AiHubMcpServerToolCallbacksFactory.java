/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.automation.configuration.facade.WorkspaceConnectionSharingFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public final class AiHubMcpServerToolCallbacksFactory {

    private final @Nullable AiHubMcpServers aiHubMcpServers;

    @SuppressFBWarnings("EI")
    public AiHubMcpServerToolCallbacksFactory(
        AiHubDisabledToolPolicy aiHubDisabledToolPolicy,
        ObjectProvider<ClusterElementDefinitionFacade> clusterElementDefinitionFacadeProvider,
        @Qualifier("workspaceAgentConnectionLister") //
        ObjectProvider<AgentConnectionLister> workspaceAgentConnectionListerProvider,
        List<ComponentRuleEnforcer> componentRuleEnforcers,
        ObjectProvider<WorkspaceConnectionSharingFacade> workspaceConnectionSharingFacadeProvider) {

        ClusterElementDefinitionFacade clusterElementDefinitionFacade =
            clusterElementDefinitionFacadeProvider.getIfAvailable();
        AgentConnectionLister connectionLister = workspaceAgentConnectionListerProvider.getIfAvailable();

        this.aiHubMcpServers = clusterElementDefinitionFacade == null || connectionLister == null
            ? null
            : new AiHubMcpServers(
                aiHubDisabledToolPolicy, clusterElementDefinitionFacade, connectionLister, componentRuleEnforcers,
                workspaceConnectionSharingFacadeProvider.getIfAvailable());
    }

    public List<ToolCallback> getAskToolCallbacks() {
        return aiHubMcpServers == null ? List.of() : List.of(new ListMcpServerToolsToolCallback(aiHubMcpServers));
    }

    public List<ToolCallback> getBuildToolCallbacks() {
        return aiHubMcpServers == null
            ? List.of()
            : List.of(
                new ListMcpServerToolsToolCallback(aiHubMcpServers),
                new CallMcpServerToolToolCallback(aiHubMcpServers));
    }
}
