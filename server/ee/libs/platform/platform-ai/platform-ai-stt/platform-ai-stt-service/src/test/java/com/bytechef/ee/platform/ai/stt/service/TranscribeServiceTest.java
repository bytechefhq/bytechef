/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.service;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import java.io.ByteArrayInputStream;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TranscribeServiceTest {

    private static final int ENVIRONMENT_ID = 2;

    @Test
    void testTranscribeThrowsWhenConfiguredProviderIsUnavailable() {
        ApplicationProperties applicationProperties = mock(ApplicationProperties.class, RETURNS_DEEP_STUBS);

        when(applicationProperties.getAi()
            .getStt()
            .getProvider()).thenReturn(ApplicationProperties.Ai.Stt.Provider.OPENAI);

        TranscribeServiceImpl transcribeService = new TranscribeServiceImpl(
            mock(AiProviderFacade.class), applicationProperties, List.of());

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(
            () -> transcribeService.transcribe(
                1L, ENVIRONMENT_ID, new ByteArrayInputStream(new byte[0]), "audio/webm", null));
    }
}
