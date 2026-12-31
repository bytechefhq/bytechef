/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.constant.PlatformType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConversationRemoverTest {

    private static final long CONVERSATION_ID = 61L;
    private static final String MEMORY_KEY = "agent-uuid:2:live:memory-id";
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    private final ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);
    private final AppConversation appConversation = new AppConversation();
    private final AppChatFileStore appChatFileStore = mock(AppChatFileStore.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);

    private final AppConversationRemover appConversationRemover = new AppConversationRemover(
        actionDefinitionFacade, appChatFileStore, appConversationService, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void beforeEach() {
        appConversation.setId(CONVERSATION_ID);
        appConversation.setMemoryKey(MEMORY_KEY);
        appConversation.setMemoryVersion(2);

        when(appConversationService.startDeletion(appConversation, NOW)).thenReturn(true);
    }

    @Test
    void testConversationIsClosedThenForgottenThenDeleted() {
        assertThat(appConversationRemover.remove(appConversation)).isTrue();

        InOrder inOrder = inOrder(appChatFileStore, appConversationService, actionDefinitionFacade);

        inOrder.verify(appConversationService)
            .startDeletion(appConversation, NOW);
        inOrder.verify(appChatFileStore)
            .deleteConversationFiles(CONVERSATION_ID);
        inOrder.verify(actionDefinitionFacade)
            .executePerform(
                "chatMemory", 2, "deleteConversation", null, null, null, null, null,
                Map.of("conversationId", MEMORY_KEY), Map.of(), Map.of(), null, PlatformType.AUTOMATION, false, null,
                null, null);
        inOrder.verify(appConversationService)
            .deleteConversation(CONVERSATION_ID);
    }

    @Test
    void testConversationWithARunningAnswerStays() {
        when(appConversationService.startDeletion(appConversation, NOW)).thenReturn(false);

        assertThat(appConversationRemover.remove(appConversation)).isFalse();

        verifyNoInteractions(actionDefinitionFacade);
        verify(appConversationService, never()).deleteConversation(anyLong());
    }

    @Test
    void testConversationWithoutAMemoryIsDeleted() {
        appConversation.setMemoryKey(null);
        appConversation.setMemoryVersion(null);

        assertThat(appConversationRemover.remove(appConversation)).isTrue();

        verifyNoInteractions(actionDefinitionFacade);
        verify(appConversationService).deleteConversation(CONVERSATION_ID);
    }

    @Test
    void testFailingMemoryKeepsTheRowButNotTheMessages() {
        failMemory();

        assertThat(appConversationRemover.remove(appConversation)).isFalse();

        verify(appConversationService).deleteMessages(CONVERSATION_ID);
        verify(appConversationService, never()).deleteConversation(anyLong());
    }

    @Test
    void testFailingMemoryIsGivenUpAfterSevenDays() {
        failMemory();

        appConversation.setDeletionStartDate(NOW.minus(Duration.ofDays(6)));

        assertThat(appConversationRemover.remove(appConversation)).isFalse();

        appConversation.setDeletionStartDate(NOW.minus(Duration.ofDays(7)));

        assertThat(appConversationRemover.remove(appConversation)).isTrue();

        verify(appConversationService).deleteConversation(CONVERSATION_ID);
        verify(appConversationService, never()).startDeletion(any(), any());
    }

    private void failMemory() {
        when(actionDefinitionFacade.executePerform(
            anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            anyBoolean(), any(), any(), any())).thenThrow(new IllegalStateException("no store"));
    }
}
