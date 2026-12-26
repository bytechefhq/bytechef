/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubChatChangeConsent;
import com.bytechef.ee.ai.hub.repository.AiHubChatChangeConsentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatChangeConsentServiceTest {

    private final AiHubChatChangeConsentRepository aiHubChatChangeConsentRepository = mock(
        AiHubChatChangeConsentRepository.class);
    private final AiHubChatChangeConsentService aiHubChatChangeConsentService = new AiHubChatChangeConsentServiceImpl(
        aiHubChatChangeConsentRepository);

    @Test
    void testAllowChangeStoresTheConsentOfTheChat() {
        aiHubChatChangeConsentService.allowChange(1L, "APP", "5");

        ArgumentCaptor<AiHubChatChangeConsent> consentArgumentCaptor = ArgumentCaptor.forClass(
            AiHubChatChangeConsent.class);

        verify(aiHubChatChangeConsentRepository).save(consentArgumentCaptor.capture());

        AiHubChatChangeConsent aiHubChatChangeConsent = consentArgumentCaptor.getValue();

        assertThat(aiHubChatChangeConsent.getChatId()).isEqualTo(1L);
        assertThat(aiHubChatChangeConsent.getResourceType()).isEqualTo("APP");
        assertThat(aiHubChatChangeConsent.getResourceId()).isEqualTo("5");
    }

    @Test
    void testAllowChangeStoresAConsentOnce() {
        when(aiHubChatChangeConsentRepository.existsByChatIdAndResourceTypeAndResourceId(1L, "APP", "5"))
            .thenReturn(true);

        aiHubChatChangeConsentService.allowChange(1L, "APP", "5");

        verify(aiHubChatChangeConsentRepository, never()).save(any());
    }

    @Test
    void testIsChangeAllowedReadsTheStoredConsent() {
        when(aiHubChatChangeConsentRepository.existsByChatIdAndResourceTypeAndResourceId(1L, "APP", "5"))
            .thenReturn(true);

        assertThat(aiHubChatChangeConsentService.isChangeAllowed(1L, "APP", "5")).isTrue();
        assertThat(aiHubChatChangeConsentService.isChangeAllowed(1L, "APP", "6")).isFalse();
    }
}
