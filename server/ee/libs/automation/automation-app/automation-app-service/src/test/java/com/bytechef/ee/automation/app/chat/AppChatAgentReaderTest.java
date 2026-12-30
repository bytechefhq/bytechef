/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.BuiltInMemory;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.ChatMemory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatAgentReaderTest {

    private static final String CONVERSATION_ID = AiAgentConstants.CHAT_MEMORY_CONVERSATION_ID_EXPRESSION;
    private static final String WORKFLOW_ID = "workflow-1";

    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final AppChatAgentReader appChatAgentReader = new AppChatAgentReader(workflowService);

    @Test
    void testMemoryIsReadWithoutTheTools() {
        stubMemory("chatMemory/v2/chatMemory", CONVERSATION_ID, "agent-uuid");

        ChatMemory chatMemory = appChatAgentReader.readMemory(WORKFLOW_ID);

        assertThat(chatMemory).isEqualTo(new ChatMemory(true, new BuiltInMemory(2, "agent-uuid")));
        assertThat(chatMemory.builtInMemory()
            .getKey(3L, "memory-id")).isEqualTo("agent-uuid:3:live:memory-id");

        verify(workflowService).fetchWorkflow(WORKFLOW_ID);
        verifyNoMoreInteractions(workflowService);
    }

    @Test
    void testFirstVersionOfTheMemoryIsKnown() {
        stubMemory("chatMemory/v1/chatMemory", CONVERSATION_ID, null);

        ChatMemory chatMemory = appChatAgentReader.readMemory(WORKFLOW_ID);

        assertThat(chatMemory).isEqualTo(new ChatMemory(true, new BuiltInMemory(1, null)));
        assertThat(chatMemory.builtInMemory()
            .getKey(3L, "memory-id")).isEqualTo("memory-id");
    }

    @Test
    void testMemoryOfAnotherKindHasNoKey() {
        stubMemory("redisChatMemory/v1/chatMemory", CONVERSATION_ID, "agent-uuid");

        assertThat(appChatAgentReader.readMemory(WORKFLOW_ID)).isEqualTo(new ChatMemory(true, null));
    }

    @Test
    void testMemoryWithItsOwnConversationIdHasNoKey() {
        stubMemory("chatMemory/v2/chatMemory", "shared", "agent-uuid");

        assertThat(appChatAgentReader.readMemory(WORKFLOW_ID)).isEqualTo(new ChatMemory(true, null));
    }

    @Test
    void testAgentWithoutMemoryHasNoKey() {
        stubClusterElements("\"tools\": []");

        assertThat(appChatAgentReader.readMemory(WORKFLOW_ID)).isEqualTo(new ChatMemory(false, null));
    }

    @Test
    void testMissingWorkflowHasNoMemory() {
        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.empty());

        assertThat(appChatAgentReader.readMemory(WORKFLOW_ID)).isEqualTo(new ChatMemory(false, null));
    }

    private void stubClusterElements(String clusterElements) {
        String definition = """
            {
              "label": "Support",
              "tasks": [{
                "name": "aiAgent_1",
                "type": "aiAgent/v1/chat",
                "clusterElements": {CLUSTER_ELEMENTS}
              }]
            }
            """.replace("CLUSTER_ELEMENTS", clusterElements);

        when(workflowService.fetchWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(new Workflow(WORKFLOW_ID, definition, Format.JSON)));
    }

    private void stubMemory(String type, String conversationId, String conversationScope) {
        String scope = conversationScope == null ? "" : ", \"conversationScope\": \"%s\"".formatted(conversationScope);

        stubClusterElements("""
            "tools": [],
            "chatMemory": {
              "name": "chatMemory_1",
              "type": "TYPE",
              "parameters": {"conversationId": "CONVERSATION_ID"SCOPE}
            }
            """.replace("TYPE", type)
            .replace("CONVERSATION_ID", conversationId)
            .replace("SCOPE", scope));
    }
}
