/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_NODE_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_CONVERSATION_ID_EXPRESSION;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryConversationKeys;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatAgentReader {

    private static final String CONVERSATION_ID = "conversationId";
    private static final ChatMemory NO_MEMORY = new ChatMemory(false, null);

    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppChatAgentReader(WorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    public ChatMemory readMemory(String workflowId) {
        return workflowService.fetchWorkflow(workflowId)
            .flatMap(AppChatAgentReader::fetchMemoryElement)
            .map(AppChatAgentReader::toChatMemory)
            .orElse(NO_MEMORY);
    }

    private static Optional<ClusterElement> fetchMemoryElement(Workflow workflow) {
        List<WorkflowTask> workflowTasks = workflow.getTasks();

        return workflowTasks.stream()
            .filter(workflowTask -> AI_AGENT_NODE_NAME.equals(workflowTask.getName()))
            .findFirst()
            .map(workflowTask -> ClusterElementMap.of(workflowTask.getExtensions()))
            .flatMap(clusterElementMap -> clusterElementMap.fetchClusterElement(ChatMemoryFunction.CHAT_MEMORY));
    }

    private static ChatMemory toChatMemory(ClusterElement clusterElement) {
        Map<String, ?> parameters = clusterElement.getParameters();

        if (!CHAT_MEMORY_COMPONENT.equals(clusterElement.getComponentName()) ||
            !CHAT_MEMORY_CONVERSATION_ID_EXPRESSION.equals(parameters.get(CONVERSATION_ID))) {

            return new ChatMemory(true, null);
        }

        Object conversationScope = parameters.get(ChatMemoryFunction.CONVERSATION_SCOPE);

        return new ChatMemory(
            true,
            new BuiltInMemory(
                clusterElement.getComponentVersion(), Objects.toString(conversationScope, null)));
    }

    public record ChatMemory(boolean remembers, @Nullable BuiltInMemory builtInMemory) {
    }

    public record BuiltInMemory(int version, @Nullable String conversationScope) {

        public String getKey(long environmentId, String memoryId) {
            return ChatMemoryConversationKeys.getKey(conversationScope, environmentId, false, memoryId);
        }
    }
}
