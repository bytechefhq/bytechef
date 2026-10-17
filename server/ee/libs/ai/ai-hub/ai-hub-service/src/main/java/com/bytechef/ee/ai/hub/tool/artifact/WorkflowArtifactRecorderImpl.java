/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import com.bytechef.ai.tool.artifact.WorkflowArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class WorkflowArtifactRecorderImpl implements WorkflowArtifactRecorder {

    private static final Logger log = LoggerFactory.getLogger(WorkflowArtifactRecorderImpl.class);

    private final AiHubChatArtifactService chatArtifactService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public WorkflowArtifactRecorderImpl(AiHubChatArtifactService chatArtifactService) {
        this.chatArtifactService = chatArtifactService;
    }

    @Override
    public void recordWorkflowArtifact(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null || invocationContext.conversationId() == null) {
            return;
        }

        String kind = created ? AiHubChatArtifactKinds.WORKFLOW_CREATED : AiHubChatArtifactKinds.WORKFLOW_UPDATED;

        try {
            chatArtifactService.recordWorkflowArtifact(
                invocationContext.conversationId(), invocationContext.userId(), kind, workflowId, projectId,
                projectWorkflowId, workflowName);
        } catch (RuntimeException exception) {
            log.warn("Failed to record workflow artifact (workflowId={})", workflowId, exception);
        }
    }
}
