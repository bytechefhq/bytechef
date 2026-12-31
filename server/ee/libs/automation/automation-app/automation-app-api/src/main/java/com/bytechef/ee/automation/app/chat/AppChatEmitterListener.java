/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppChatEmitterListener implements AppChatListener {

    private final BooleanSupplier accessCheck;
    private final SseEmitter sseEmitter;

    @SuppressFBWarnings("EI2")
    public AppChatEmitterListener(SseEmitter sseEmitter, BooleanSupplier accessCheck) {
        this.accessCheck = accessCheck;
        this.sseEmitter = sseEmitter;
    }

    @Override
    public void onSnapshot(AppConversationMessageDTO answer) {
        send("snapshot", Map.of("message", answer));
    }

    @Override
    public void onText(int offset, String text) {
        send("text", Map.of("offset", offset, "text", text));
    }

    @Override
    public void onWorking() {
        boolean accessGranted = false;

        try {
            accessGranted = accessCheck.getAsBoolean();
        } finally {
            if (!accessGranted) {
                sseEmitter.complete();
            }
        }

        if (!accessGranted) {
            throw new AccessDeniedException("Access denied");
        }

        send("working", Map.of());
    }

    @Override
    public void onEnd(AppConversationMessageDTO answer) {
        send(answer.state() == AppConversationMessageState.FAILED ? "failed" : "done", Map.of("message", answer));

        sseEmitter.complete();
    }

    @Override
    public void onClose() {
        sseEmitter.complete();
    }

    private void send(String name, Map<String, ?> data) {
        try {
            sseEmitter.send(
                SseEmitter.event()
                    .name(name)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }
}
