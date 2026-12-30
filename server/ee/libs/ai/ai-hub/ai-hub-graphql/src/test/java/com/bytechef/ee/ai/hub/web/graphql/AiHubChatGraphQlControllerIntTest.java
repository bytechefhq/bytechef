/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.WorkflowChatRequestUpdate;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatPatch;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        AiHubChatGraphQlController.class, AiHubGraphQlTestConfiguration.class
    })
@GraphQlTest(
    controllers = AiHubChatGraphQlController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubChatGraphQlControllerIntTest {

    private static final long CHAT_ID = 42L;
    private static final long CURRENT_USER_ID = 10L;
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp() {
        User user = mock(User.class);

        when(user.getId()).thenReturn(CURRENT_USER_ID);
        when(userService.getCurrentUser()).thenReturn(user);
    }

    @Test
    void testChatsResolveIsOwnerFromTheRow() {
        when(aiHubChatFacade.getChats(WORKSPACE_ID, 1, AiHubChatStatus.ARCHIVED))
            .thenReturn(List.of(chat(CURRENT_USER_ID, WORKSPACE_ID), chat(11L, WORKSPACE_ID)));

        GraphQlTester.Response response = graphQlTester
            .document(
                "{ aiHubChats(workspaceId: \"7\", environment: 1, status: ARCHIVED) "
                    + "{ id isOwner status } }")
            .execute();

        response.path("aiHubChats[0].isOwner")
            .entity(Boolean.class)
            .isEqualTo(true);
        response.path("aiHubChats[0].status")
            .entity(String.class)
            .isEqualTo("ACTIVE");
        response.path("aiHubChats[1].isOwner")
            .entity(Boolean.class)
            .isEqualTo(false);
    }

    @Test
    void testAWorkflowChatResolvesItsKindAndBinding() {
        AiHubChat workflowChat = chat(CURRENT_USER_ID, WORKSPACE_ID);

        workflowChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        workflowChat.setWorkflowExecutionId("execution-1");

        when(aiHubChatFacade.getChats(WORKSPACE_ID, 0, null))
            .thenReturn(List.of(chat(CURRENT_USER_ID, WORKSPACE_ID), workflowChat));

        GraphQlTester.Response response = graphQlTester
            .document("{ aiHubChats(workspaceId: \"7\", environment: 0) { id kind workflowExecutionId } }")
            .execute();

        response.path("aiHubChats[0].kind")
            .entity(String.class)
            .isEqualTo("STANDARD");
        response.path("aiHubChats[0].workflowExecutionId")
            .valueIsNull();
        response.path("aiHubChats[1].kind")
            .entity(String.class)
            .isEqualTo("WORKFLOW_CHAT");
        response.path("aiHubChats[1].workflowExecutionId")
            .entity(String.class)
            .isEqualTo("execution-1");
    }

    @Test
    void testChatMessagesCarryTheirTimestampAsEpochMillis() {
        Instant timestamp = Instant.parse("2026-09-01T00:00:00Z");

        when(aiHubChatFacade.getChatMessages(WORKSPACE_ID, CHAT_ID))
            .thenReturn(List.of(new AiHubChatMessage("event-1", "user", "Hello", timestamp, null)));

        GraphQlTester.Response response = graphQlTester
            .document("{ aiHubChatMessages(workspaceId: \"7\", id: \"42\") { id role content timestamp } }")
            .execute();

        response.path("aiHubChatMessages[0].id")
            .entity(String.class)
            .isEqualTo("event-1");
        response.path("aiHubChatMessages[0].timestamp")
            .entity(Long.class)
            .isEqualTo(timestamp.toEpochMilli());
    }

    @Test
    void testActiveRunIdReturnsTheRunInFlight() {
        when(aiHubChatFacade.fetchActiveRunId(WORKSPACE_ID, CHAT_ID)).thenReturn(Optional.of("run-1"));

        graphQlTester
            .document("{ aiHubChatActiveRunId(workspaceId: \"7\", id: \"42\") }")
            .execute()
            .path("aiHubChatActiveRunId")
            .entity(String.class)
            .isEqualTo("run-1");
    }

    @Test
    void testActiveRunIdIsNullWithoutATurnInFlight() {
        when(aiHubChatFacade.fetchActiveRunId(WORKSPACE_ID, CHAT_ID)).thenReturn(Optional.empty());

        graphQlTester
            .document("{ aiHubChatActiveRunId(workspaceId: \"7\", id: \"42\") }")
            .execute()
            .path("aiHubChatActiveRunId")
            .valueIsNull();
    }

    @Test
    void testRunningChatIdsReturnsTheChatsWithATurnInFlight() {
        when(aiHubChatFacade.getRunningChatIds(WORKSPACE_ID, 0)).thenReturn(List.of(CHAT_ID));

        graphQlTester
            .document("{ aiHubRunningChatIds(workspaceId: \"7\", environment: 0) }")
            .execute()
            .path("aiHubRunningChatIds")
            .entityList(String.class)
            .containsExactly("42");
    }

    @Test
    void testUpdateChatPassesThePatch() {
        AiHubChatPatch aiHubChatPatch = new AiHubChatPatch("Renamed", null, AiHubChatStatus.ARCHIVED);

        when(aiHubChatFacade.updateChat(WORKSPACE_ID, CHAT_ID, aiHubChatPatch))
            .thenReturn(chat(CURRENT_USER_ID, WORKSPACE_ID));

        graphQlTester
            .document(
                "mutation { updateAiHubChat(input: {id: \"42\", workspaceId: \"7\", title: \"Renamed\", "
                    + "status: ARCHIVED}) { id } }")
            .execute()
            .path("updateAiHubChat.id")
            .entity(String.class)
            .isEqualTo("42");

        verify(aiHubChatFacade).updateChat(WORKSPACE_ID, CHAT_ID, aiHubChatPatch);
    }

    @Test
    void testTruncateReturnsTheDroppedEventCount() {
        when(aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, CHAT_ID, "event-5", true))
            .thenReturn(OptionalInt.of(3));

        graphQlTester
            .document(
                "mutation { truncateAiHubChatMessages(workspaceId: \"7\", id: \"42\", messageId: \"event-5\", "
                    + "keepMessage: true) }")
            .execute()
            .path("truncateAiHubChatMessages")
            .entity(Integer.class)
            .isEqualTo(3);
    }

    @Test
    void testTruncateReturnsNullForAMessageTheChatDoesNotHold() {
        when(aiHubChatFacade.truncateChatMessages(WORKSPACE_ID, CHAT_ID, "event-5", false))
            .thenReturn(OptionalInt.empty());

        graphQlTester
            .document(
                "mutation { truncateAiHubChatMessages(workspaceId: \"7\", id: \"42\", messageId: \"event-5\", "
                    + "keepMessage: false) }")
            .execute()
            .path("truncateAiHubChatMessages")
            .valueIsNull();
    }

    @Test
    void testCancelRunPassesTheRunId() {
        when(aiHubChatFacade.cancelRun(WORKSPACE_ID, CHAT_ID, "run-1")).thenReturn(true);

        graphQlTester.document("mutation { cancelAiHubRun(workspaceId: \"7\", id: \"42\", runId: \"run-1\") }")
            .execute()
            .path("cancelAiHubRun")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiHubChatFacade).cancelRun(WORKSPACE_ID, CHAT_ID, "run-1");
    }

    @Test
    void testCreateWorkflowChatPassesTheArguments() {
        when(aiHubChatFacade.createWorkflowChat(WORKSPACE_ID, 0, "exec-1", "Title"))
            .thenReturn(chat(CURRENT_USER_ID, WORKSPACE_ID));

        graphQlTester
            .document(
                "mutation { createWorkflowChatAiHubChat(workspaceId: \"7\", environment: 0, "
                    + "workflowExecutionId: \"exec-1\", title: \"Title\") { id } }")
            .execute()
            .path("createWorkflowChatAiHubChat.id")
            .entity(String.class)
            .isEqualTo("42");

        verify(aiHubChatFacade).createWorkflowChat(WORKSPACE_ID, 0, "exec-1", "Title");
    }

    @Test
    void testBulkArchiveWorkflowChatsReturnsTheArchivedCount() {
        when(aiHubChatFacade.bulkArchiveWorkflowChats(WORKSPACE_ID, 0)).thenReturn(3);

        graphQlTester.document("mutation { bulkArchiveWorkflowChatAiHubChats(workspaceId: \"7\", environment: 0) }")
            .execute()
            .path("bulkArchiveWorkflowChatAiHubChats")
            .entity(Integer.class)
            .isEqualTo(3);
    }

    @Test
    void testCancelWorkflowChatTurnReturnsWhetherATurnWasCancelled() {
        when(aiHubChatFacade.cancelWorkflowChatTurn(WORKSPACE_ID, CHAT_ID)).thenReturn(true);

        graphQlTester.document("mutation { cancelWorkflowChatTurn(workspaceId: \"7\", id: \"42\") }")
            .execute()
            .path("cancelWorkflowChatTurn")
            .entity(Boolean.class)
            .isEqualTo(true);
    }

    @Test
    void testDecideWorkflowChatApprovalReturnsTheRunThatStreamsTheAnswer() {
        when(
            aiHubChatFacade.decideWorkflowChatApproval(
                WORKSPACE_ID, CHAT_ID, "token", true, Map.of("comment", "Go ahead")))
                    .thenReturn("run-2");

        graphQlTester.document("""
            mutation ($data: Map) {
                decideAiHubWorkflowChatApproval(
                    workspaceId: "7", id: "42", resumeId: "token", approved: true, data: $data
                )
            }
            """)
            .variable("data", Map.of("comment", "Go ahead"))
            .execute()
            .path("decideAiHubWorkflowChatApproval")
            .entity(String.class)
            .isEqualTo("run-2");
    }

    @Test
    void testFollowWorkflowChatRequestsReturnsWhatTheLookFound() {
        when(aiHubChatFacade.followWorkflowChatRequests(WORKSPACE_ID, CHAT_ID))
            .thenReturn(
                new WorkflowChatRequestUpdate(List.of("closed-1", "closed-2"), List.of("open"), List.of("working")));

        GraphQlTester.Response response = graphQlTester.document("""
            mutation {
                followAiHubWorkflowChatRequests(workspaceId: "7", id: "42") {
                    closedResumeIds
                    openResumeIds
                    workingResumeIds
                }
            }
            """)
            .execute();

        response.path("followAiHubWorkflowChatRequests.closedResumeIds")
            .entityList(String.class)
            .containsExactly("closed-1", "closed-2");
        response.path("followAiHubWorkflowChatRequests.openResumeIds")
            .entityList(String.class)
            .containsExactly("open");
        response.path("followAiHubWorkflowChatRequests.workingResumeIds")
            .entityList(String.class)
            .containsExactly("working");
    }

    @Test
    void testDecideWorkflowChatApprovalTakesADecisionWithoutData() {
        when(aiHubChatFacade.decideWorkflowChatApproval(WORKSPACE_ID, CHAT_ID, "token", false, Map.of()))
            .thenReturn("run-2");

        graphQlTester.document("""
            mutation {
                decideAiHubWorkflowChatApproval(workspaceId: "7", id: "42", resumeId: "token", approved: false)
            }
            """)
            .execute()
            .path("decideAiHubWorkflowChatApproval")
            .entity(String.class)
            .isEqualTo("run-2");
    }

    @Test
    void testDecideWorkflowChatApprovalTakesAnAnswerWithoutADecision() {
        when(
            aiHubChatFacade.decideWorkflowChatApproval(
                WORKSPACE_ID, CHAT_ID, "token", null, Map.of("reason", "Late")))
                    .thenReturn("run-2");

        graphQlTester.document("""
            mutation ($data: Map) {
                decideAiHubWorkflowChatApproval(workspaceId: "7", id: "42", resumeId: "token", data: $data)
            }
            """)
            .variable("data", Map.of("reason", "Late"))
            .execute()
            .path("decideAiHubWorkflowChatApproval")
            .entity(String.class)
            .isEqualTo("run-2");
    }

    @Test
    void testDeleteChatReturnsTrue() {
        graphQlTester.document("mutation { deleteAiHubChat(workspaceId: \"7\", id: \"42\") }")
            .execute()
            .path("deleteAiHubChat")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiHubChatFacade).deleteChat(WORKSPACE_ID, CHAT_ID);
    }

    private static AiHubChat chat(long ownerUserId, Long workspaceId) {
        AiHubChat aiHubChat = new AiHubChat(ownerUserId);

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setThreadId("thread-1");
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChat;
    }
}
