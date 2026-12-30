/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.WorkflowChatRequestUpdate;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatFacade {

    String CHAT_NOT_FOUND = "CHAT_NOT_FOUND";

    String TURN_IN_FLIGHT = "TURN_IN_FLIGHT";

    SseEmitter attachTurn(String threadId, String runId);

    int bulkArchiveWorkflowChats(long workspaceId, int environment);

    boolean cancelRun(long workspaceId, long id, @Nullable String runId);

    boolean cancelWorkflowChatTurn(long workspaceId, long id);

    AiHubChat createChat(long workspaceId, int environment, String threadId);

    AiHubChat createWorkflowChat(
        long workspaceId, int environment, String workflowExecutionId, @Nullable String title);

    String decideWorkflowChatApproval(
        long workspaceId, long id, String resumeId, @Nullable Boolean approved, Map<String, ?> formData);

    void deleteChat(long workspaceId, long id);

    Optional<String> fetchActiveRunId(long workspaceId, long id);

    Optional<AiHubChat> fetchWorkflowChat(long workspaceId, String threadId);

    WorkflowChatRequestUpdate followWorkflowChatRequests(long workspaceId, long id);

    AiHubChat generateChatTitle(long workspaceId, long id);

    List<AiHubChatArtifact> getChatArtifacts(long workspaceId, long id);

    List<AiHubChatMessage> getChatMessages(long workspaceId, long id);

    List<AiHubChat> getChats(long workspaceId, int environment, @Nullable AiHubChatStatus aiHubChatStatus);

    List<Long> getRunningChatIds(long workspaceId, int environment);

    SseEmitter startTurn(
        long workspaceId, Mode mode, String threadId, @Nullable Long environmentId, AgUiParameters agUiParameters);

    OptionalInt truncateChatMessages(long workspaceId, long id, String messageId, boolean keepMessage);

    AiHubChat updateChat(long workspaceId, long id, AiHubChatPatch aiHubChatPatch);
}
