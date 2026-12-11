/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.subflow;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.task.dispatcher.subflow.CallableAiAgentDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteCallableAiAgentDataSourceClient implements CallableAiAgentDataSource {

    private static final String CALLABLE_AI_AGENT_DATA_SOURCE = "/remote/callable-ai-agent-data-source";
    private static final String CONFIGURATION_APP = "configuration-app";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteCallableAiAgentDataSourceClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public List<CallableAiAgentEntry> getCallableAgents(@Nullable String search) {
        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(CONFIGURATION_APP)
                .path(CALLABLE_AI_AGENT_DATA_SOURCE + "/get-callable-agents")
                .build(),
            new GetCallableAgentsRequest(search), new ParameterizedTypeReference<>() {});
    }

    @Override
    public ResolvedAiAgent resolveAgent(
        String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {

        return loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(CONFIGURATION_APP)
                .path(CALLABLE_AI_AGENT_DATA_SOURCE + "/resolve-agent")
                .build(),
            new ResolveAgentRequest(agentUuid, callerWorkflowId, editorEnvironment), ResolvedAiAgent.class);
    }

    public record GetCallableAgentsRequest(@Nullable String search) {
    }

    public record ResolveAgentRequest(
        String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {
    }
}
