/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.ee.ai.hub.facade.AiHubChatSharingFacade;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        AiHubChatGraphQlController.class, AiHubChatSharingGraphQlController.class, AiHubGraphQlTestConfiguration.class
    })
@GraphQlTest(
    controllers = {
        AiHubChatGraphQlController.class, AiHubChatSharingGraphQlController.class
    },
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubChatSharingGraphQlControllerIntTest {

    private static final long CHAT_ID = 42L;
    private static final long CURRENT_USER_ID = 10L;
    private static final long OWNER_USER_ID = 11L;
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private AiHubChatFacade aiHubChatFacade;

    @MockitoBean
    private AiHubChatSharingFacade aiHubChatSharingFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp() {
        User user = mock(User.class);

        when(user.getId()).thenReturn(CURRENT_USER_ID);
        when(userService.getCurrentUser()).thenReturn(user);
        when(aiHubChatSharingFacade.getChatUsers(Set.of(OWNER_USER_ID)))
            .thenReturn(List.of(new AiHubChatUserDTO(OWNER_USER_ID, "Olivia Owner")));
    }

    @Test
    void testSharedChatsResolveTheirSharingFields() {
        AiHubChat sharedChat = chat(CHAT_ID);
        AiHubChat participantChat = chat(43L);

        sharedChat.setVisibility(ResourceVisibility.WORKSPACE);
        participantChat.setParticipation(AiHubChatParticipation.PARTICIPATE);

        when(aiHubChatSharingFacade.getSharedChats(WORKSPACE_ID, 1)).thenReturn(List.of(sharedChat, participantChat));
        when(aiHubChatSharingFacade.getParticipantChatIds(any())).thenReturn(Set.of(43L));

        graphQlTester
            .document(
                "{ aiHubSharedChats(workspaceId: \"7\", environment: 1) "
                    + "{ id isOwner canParticipate visibility participation owner { id displayName } } }")
            .execute()
            .path("aiHubSharedChats")
            .matchesJsonStrictly("""
                [
                    {
                        "id": "42", "isOwner": false, "canParticipate": false, "visibility": "WORKSPACE",
                        "participation": "VIEW", "owner": {"id": "11", "displayName": "Olivia Owner"}
                    },
                    {
                        "id": "43", "isOwner": false, "canParticipate": true, "visibility": "PRIVATE",
                        "participation": "PARTICIPATE", "owner": {"id": "11", "displayName": "Olivia Owner"}
                    }
                ]
                """);
    }

    @Test
    void testMessagesResolveTheirAuthor() {
        when(aiHubChatFacade.getChatMessages(WORKSPACE_ID, CHAT_ID)).thenReturn(
            List.of(
                new AiHubChatMessage("event-1", "user", "Hello", Instant.EPOCH, null, null, OWNER_USER_ID, false),
                new AiHubChatMessage("event-2", "assistant", "Hi", Instant.EPOCH, null, null, null, false),
                new AiHubChatMessage("event-3", "user", "Approved", Instant.EPOCH, null, null, null, true)));

        graphQlTester
            .document(
                "{ aiHubChatMessages(workspaceId: \"7\", id: \"42\") { id systemMessage author { displayName } } }")
            .execute()
            .path("aiHubChatMessages")
            .matchesJsonStrictly("""
                [
                    {"id": "event-1", "systemMessage": false, "author": {"displayName": "Olivia Owner"}},
                    {"id": "event-2", "systemMessage": false, "author": null},
                    {"id": "event-3", "systemMessage": true, "author": null}
                ]
                """);
    }

    @Test
    void testChatGrants() {
        when(aiHubChatSharingFacade.getChatGrants(WORKSPACE_ID, CHAT_ID))
            .thenReturn(List.of(new AiHubChatUserDTO(12L, "guest")));

        graphQlTester
            .document("{ aiHubChatGrants(workspaceId: \"7\", chatId: \"42\") { id displayName } }")
            .execute()
            .path("aiHubChatGrants")
            .matchesJsonStrictly("[{\"id\": \"12\", \"displayName\": \"guest\"}]");
    }

    @Test
    void testGrantAndRevokeChatAccess() {
        when(aiHubChatSharingFacade.grantChatAccess(WORKSPACE_ID, CHAT_ID, 12L)).thenReturn(chat(CHAT_ID));
        when(aiHubChatSharingFacade.revokeChatAccess(WORKSPACE_ID, CHAT_ID, 12L)).thenReturn(chat(CHAT_ID));

        for (String mutation : List.of("grantAiHubChatAccess", "revokeAiHubChatAccess")) {
            graphQlTester
                .document(
                    "mutation { " + mutation + "(workspaceId: \"7\", chatId: \"42\", userId: \"12\") { id } }")
                .execute()
                .path(mutation + ".id")
                .entity(String.class)
                .isEqualTo("42");
        }

        verify(aiHubChatSharingFacade).grantChatAccess(WORKSPACE_ID, CHAT_ID, 12L);
        verify(aiHubChatSharingFacade).revokeChatAccess(WORKSPACE_ID, CHAT_ID, 12L);
    }

    @Test
    void testSetChatVisibility() {
        AiHubChat aiHubChat = chat(CHAT_ID);

        aiHubChat.setVisibility(ResourceVisibility.WORKSPACE);

        when(
            aiHubChatSharingFacade.setChatVisibility(
                WORKSPACE_ID, CHAT_ID, ResourceVisibility.WORKSPACE, AiHubChatParticipation.PARTICIPATE))
                    .thenReturn(aiHubChat);

        graphQlTester
            .document(
                "mutation { setAiHubChatVisibility(workspaceId: \"7\", chatId: \"42\", visibility: WORKSPACE, "
                    + "participation: PARTICIPATE) { visibility } }")
            .execute()
            .path("setAiHubChatVisibility.visibility")
            .entity(String.class)
            .isEqualTo("WORKSPACE");
    }

    @Test
    void testOrganizationVisibilityIsNotInTheSchema() {
        graphQlTester
            .document(
                "mutation { setAiHubChatVisibility(workspaceId: \"7\", chatId: \"42\", visibility: ORGANIZATION, "
                    + "participation: VIEW) { visibility } }")
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).hasSize(1));

        verifyNoInteractions(aiHubChatSharingFacade);
    }

    @Test
    void testARefusedShareReportsItsErrorKey() {
        when(aiHubChatSharingFacade.grantChatAccess(anyLong(), anyLong(), anyLong()))
            .thenThrow(new ConfigurationException("Cannot be shared", AiHubChatErrorType.CHAT_NOT_SHAREABLE));

        graphQlTester
            .document(
                "mutation { grantAiHubChatAccess(workspaceId: \"7\", chatId: \"42\", userId: \"12\") { id } }")
            .execute()
            .errors()
            .satisfy(
                errors -> assertThat(errors)
                    .singleElement()
                    .satisfies(
                        error -> assertThat(error.getExtensions())
                            .containsAllEntriesOf(Map.of("errorKey", 111))));
    }

    private static AiHubChat chat(long id) {
        AiHubChat aiHubChat = new AiHubChat(OWNER_USER_ID);

        aiHubChat.setId(id);
        aiHubChat.setThreadId("thread-" + id);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        return aiHubChat;
    }
}
