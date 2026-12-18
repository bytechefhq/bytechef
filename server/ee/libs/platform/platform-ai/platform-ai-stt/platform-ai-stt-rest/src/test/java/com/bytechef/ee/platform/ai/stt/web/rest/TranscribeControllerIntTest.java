/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.platform.ai.stt.SttProvider.TranscriptResult;
import com.bytechef.ee.platform.ai.stt.service.TranscribeService;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = TranscribeControllerIntTest.TranscribeControllerTestConfiguration.class)
@WebMvcTest(
    controllers = TranscribeController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.edition=ee"
    })
class TranscribeControllerIntTest {

    private static final byte[] AUDIO = {
        1, 2, 3
    };
    private static final String MIME_TYPE = "audio/webm;codecs=opus";
    private static final String TRANSCRIBE_PATH = "/api/platform/internal/ai/transcribe";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TranscribeService transcribeService;

    @Test
    void testTranscribeBindsTheRequestOfTheComposer() throws Exception {
        when(transcribeService.transcribe(eq(3L), eq(2), any(InputStream.class), eq(MIME_TYPE), isNull()))
            .thenReturn(new TranscriptResult("hello world", 0L, null));

        mockMvc
            .perform(
                multipart(TRANSCRIBE_PATH)
                    .file(new MockMultipartFile("file", "audio.webm", MIME_TYPE, AUDIO))
                    .param("environmentId", "2")
                    .param("workspaceId", "3")
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.text").value("hello world"));

        ArgumentCaptor<InputStream> audioCaptor = ArgumentCaptor.forClass(InputStream.class);

        verify(transcribeService).transcribe(eq(3L), eq(2), audioCaptor.capture(), eq(MIME_TYPE), isNull());

        InputStream audio = audioCaptor.getValue();

        assertThat(audio.readAllBytes()).isEqualTo(AUDIO);
    }

    @Configuration
    @Import(TranscribeController.class)
    static class TranscribeControllerTestConfiguration {
    }
}
