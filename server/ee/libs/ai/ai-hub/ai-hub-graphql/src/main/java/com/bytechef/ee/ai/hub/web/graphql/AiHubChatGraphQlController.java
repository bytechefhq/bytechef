/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.WorkflowChatRequestUpdate;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnAiHub
public class AiHubChatGraphQlController {

    private final AiHubChatFacade aiHubChatFacade;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AiHubChatGraphQlController(AiHubChatFacade aiHubChatFacade, UserService userService) {
        this.aiHubChatFacade = aiHubChatFacade;
        this.userService = userService;
    }

    @QueryMapping
    public List<AiHubChat> aiHubChats(
        @Argument long workspaceId, @Argument int environment, @Argument @Nullable AiHubChatStatus status) {

        return aiHubChatFacade.getChats(workspaceId, environment, status);
    }

    @QueryMapping
    public @Nullable String aiHubChatActiveRunId(@Argument long workspaceId, @Argument long id) {
        return aiHubChatFacade.fetchActiveRunId(workspaceId, id)
            .orElse(null);
    }

    @QueryMapping
    public List<Long> aiHubRunningChatIds(@Argument long workspaceId, @Argument int environment) {
        return aiHubChatFacade.getRunningChatIds(workspaceId, environment);
    }

    @QueryMapping
    public List<AiHubChatMessage> aiHubChatMessages(@Argument long workspaceId, @Argument long id) {
        return aiHubChatFacade.getChatMessages(workspaceId, id);
    }

    @QueryMapping
    public List<AiHubChatArtifact> aiHubChatArtifactsByAiHubChat(@Argument long workspaceId, @Argument long id) {
        return aiHubChatFacade.getChatArtifacts(workspaceId, id);
    }

    @MutationMapping
    public AiHubChat createAiHubChat(
        @Argument long workspaceId, @Argument int environment, @Argument String threadId) {

        return aiHubChatFacade.createChat(workspaceId, environment, threadId);
    }

    @MutationMapping
    public AiHubChat createWorkflowChatAiHubChat(
        @Argument long workspaceId, @Argument int environment, @Argument String workflowExecutionId,
        @Argument @Nullable String title) {

        return aiHubChatFacade.createWorkflowChat(workspaceId, environment, workflowExecutionId, title);
    }

    @MutationMapping
    public int bulkArchiveWorkflowChatAiHubChats(@Argument long workspaceId, @Argument int environment) {
        return aiHubChatFacade.bulkArchiveWorkflowChats(workspaceId, environment);
    }

    @MutationMapping
    public boolean cancelWorkflowChatTurn(@Argument long workspaceId, @Argument long id) {
        return aiHubChatFacade.cancelWorkflowChatTurn(workspaceId, id);
    }

    @MutationMapping
    public String decideAiHubWorkflowChatApproval(
        @Argument long workspaceId, @Argument long id, @Argument String resumeId,
        @Argument @Nullable Boolean approved, @Argument @Nullable Map<String, Object> data) {

        return aiHubChatFacade.decideWorkflowChatApproval(
            workspaceId, id, resumeId, approved, data == null ? Map.of() : data);
    }

    @MutationMapping
    public WorkflowChatRequestUpdate followAiHubWorkflowChatRequests(
        @Argument long workspaceId, @Argument long id) {

        return aiHubChatFacade.followWorkflowChatRequests(workspaceId, id);
    }

    @MutationMapping
    public AiHubChat updateAiHubChat(@Argument AiHubChatPatchInput input) {
        AiHubChatPatch aiHubChatPatch = new AiHubChatPatch(input.title(), input.lastPreview(), input.status());

        return aiHubChatFacade.updateChat(input.workspaceId(), input.id(), aiHubChatPatch);
    }

    @MutationMapping
    public AiHubChat generateAiHubChatTitle(@Argument long workspaceId, @Argument long id) {
        return aiHubChatFacade.generateChatTitle(workspaceId, id);
    }

    @MutationMapping
    public boolean deleteAiHubChat(@Argument long workspaceId, @Argument long id) {
        aiHubChatFacade.deleteChat(workspaceId, id);

        return true;
    }

    @MutationMapping
    public boolean cancelAiHubRun(
        @Argument long workspaceId, @Argument long id, @Argument @Nullable String runId) {

        return aiHubChatFacade.cancelRun(workspaceId, id, runId);
    }

    @MutationMapping
    public @Nullable Integer truncateAiHubChatMessages(
        @Argument long workspaceId, @Argument long id, @Argument String messageId, @Argument boolean keepMessage) {

        OptionalInt deletedEventCount = aiHubChatFacade.truncateChatMessages(workspaceId, id, messageId, keepMessage);

        return deletedEventCount.isPresent() ? deletedEventCount.getAsInt() : null;
    }

    @SchemaMapping(typeName = "AiHubChat", field = "status")
    public String chatStatus(AiHubChat aiHubChat) {
        return aiHubChat.getStatus()
            .name();
    }

    @SchemaMapping(typeName = "AiHubChat", field = "isOwner")
    public boolean chatIsOwner(AiHubChat aiHubChat) {
        return aiHubChat.getUserId() == currentUserId();
    }

    @SchemaMapping(typeName = "AiHubChatMessage", field = "timestamp")
    public long messageTimestamp(AiHubChatMessage aiHubChatMessage) {
        return aiHubChatMessage.timestamp()
            .toEpochMilli();
    }

    private long currentUserId() {
        User user = userService.getCurrentUser();

        return Objects.requireNonNull(user.getId());
    }

    public record AiHubChatPatchInput(
        long id, long workspaceId, @Nullable String title, @Nullable String lastPreview,
        @Nullable AiHubChatStatus status) {
    }
}
