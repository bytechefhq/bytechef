/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.web.rest.subflow;

import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/subflow-ai-agent-data-source")
public class RemoteSubflowAiAgentDataSourceController {

    private final SubflowAiAgentDataSource subflowAiAgentDataSource;

    @SuppressFBWarnings("EI")
    public RemoteSubflowAiAgentDataSourceController(SubflowAiAgentDataSource subflowAiAgentDataSource) {
        this.subflowAiAgentDataSource = subflowAiAgentDataSource;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/get-callable-agents")
    public ResponseEntity<List<CallableAiAgentEntry>> getCallableAgents(
        @Valid @RequestBody GetCallableAgentsRequest getCallableAgentsRequest) {

        return ResponseEntity.ok(
            subflowAiAgentDataSource.getCallableAgents(
                getCallableAgentsRequest.callerWorkflowId, getCallableAgentsRequest.search));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resolve-agent")
    public ResponseEntity<ResolvedAiAgent> resolveAgent(@Valid @RequestBody ResolveAgentRequest resolveAgentRequest) {
        return ResponseEntity.ok(
            subflowAiAgentDataSource.resolveAgent(
                resolveAgentRequest.agentUuid, resolveAgentRequest.callerWorkflowId,
                resolveAgentRequest.editorEnvironment));
    }

    public record GetCallableAgentsRequest(@Nullable String callerWorkflowId, @Nullable String search) {
    }

    public record ResolveAgentRequest(
        String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {
    }
}
