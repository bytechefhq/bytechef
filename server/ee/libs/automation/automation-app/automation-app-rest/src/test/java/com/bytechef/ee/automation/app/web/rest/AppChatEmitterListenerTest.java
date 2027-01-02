/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatEmitterListenerTest {

    private final SseEmitter sseEmitter = mock(SseEmitter.class);

    @Test
    void testStreamClosesWithoutAccess() throws IOException {
        AppChatEmitterListener appChatEmitterListener = new AppChatEmitterListener(sseEmitter, () -> false);

        assertThatThrownBy(appChatEmitterListener::onWorking).isInstanceOf(AccessDeniedException.class);

        verify(sseEmitter).complete();
        verify(sseEmitter, never()).send(any(SseEventBuilder.class));
    }

    @Test
    void testStreamClosesWhenTheAccessCheckFails() throws IOException {
        AppChatEmitterListener appChatEmitterListener = new AppChatEmitterListener(sseEmitter, () -> {
            throw new IllegalStateException("No database");
        });

        assertThatThrownBy(appChatEmitterListener::onWorking).isInstanceOf(IllegalStateException.class);

        verify(sseEmitter).complete();
        verify(sseEmitter, never()).send(any(SseEventBuilder.class));
    }

    @Test
    void testGoneClientIsReportedToTheRegistry() throws IOException {
        doThrow(new IOException("Broken pipe")).when(sseEmitter)
            .send(any(SseEventBuilder.class));

        AppChatEmitterListener appChatEmitterListener = new AppChatEmitterListener(sseEmitter, () -> true);

        assertThatThrownBy(() -> appChatEmitterListener.onText(0, "Hello")).isInstanceOf(UncheckedIOException.class);
    }
}
