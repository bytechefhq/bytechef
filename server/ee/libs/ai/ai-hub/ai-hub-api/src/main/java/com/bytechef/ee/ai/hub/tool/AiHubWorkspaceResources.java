/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubWorkspaceResources {

    Optional<ChatWorkflow> fetchChatWorkflow(long workspaceId, String workflowExecutionId);

    Optional<Set<String>> fetchExistingWorkflowIds(Collection<String> workflowIds);

    List<ChatWorkflow> getChatWorkflows(long workspaceId, @Nullable Long environmentId);

    boolean hasAiAgents();

    boolean hasCodeWorkflows();

    boolean isAiAgentVisible(long aiAgentId);

    boolean isCodeWorkflowProjectVisible(long projectId);

    boolean isWorkflowInProject(String workflowId, String projectId);

    record ChatWorkflow(long projectDeploymentId, long projectId, String workflowExecutionId, String workflowLabel) {
    }
}
