/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.consent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.consent.ToolChangeConsents;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatChangeConsentService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubToolChangeConsentsTest {

    private static final long CHAT_ID = 11L;
    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 7L;

    private final AiHubChatChangeConsentService aiHubChatChangeConsentService = mock(
        AiHubChatChangeConsentService.class);
    private final AiHubChatService aiHubChatService = mock(AiHubChatService.class);
    private final ToolChangeConsents toolChangeConsents = new AiHubToolChangeConsentsImpl(
        aiHubChatChangeConsentService, aiHubChatService);

    @BeforeEach
    void beforeEach() {
        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setId(CHAT_ID);

        when(aiHubChatService.findByThreadIdAndUserId(any(), anyLong())).thenReturn(Optional.empty());
        when(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenReturn(Optional.of(aiHubChat));
    }

    @Test
    void testTheConsentBelongsToTheChatOfTheThreadAndUser() {
        when(aiHubChatChangeConsentService.isChangeAllowed(CHAT_ID, "APP", "5")).thenReturn(true);

        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isTrue();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isTrue();

        verify(aiHubChatChangeConsentService).allowChange(CHAT_ID, "APP", "5");
    }

    @Test
    void testAMissingThreadUserOrChatAllowsNothing() {
        assertThat(toolChangeConsents.allowChange(null, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.allowChange(THREAD_ID, null, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.allowChange("thread-2", USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(null, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, null, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed("thread-2", USER_ID, "APP", "5")).isFalse();

        verifyNoInteractions(aiHubChatChangeConsentService);
    }

    @Test
    void testAFailureAllowsNothing() {
        when(aiHubChatChangeConsentService.isChangeAllowed(CHAT_ID, "APP", "5")).thenThrow(
            new IllegalStateException("database down"));
        doThrow(new IllegalStateException("database down")).when(aiHubChatChangeConsentService)
            .allowChange(CHAT_ID, "APP", "5");

        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isFalse();

        when(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenThrow(
            new IllegalStateException("database down"));

        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isFalse();
    }

    @Test
    void testAConsentStoredByAnotherCallMeanwhileCounts() {
        when(aiHubChatChangeConsentService.isChangeAllowed(CHAT_ID, "APP", "5")).thenReturn(true);
        doThrow(new DuplicateKeyException("uk_ai_hub_chat_change_consent")).when(aiHubChatChangeConsentService)
            .allowChange(CHAT_ID, "APP", "5");

        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isTrue();
    }
}
