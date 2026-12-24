/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.grpc;

import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.ActionDefinition.WebSocketHandler.WebSocketEmitter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends what a WebSocket action emits as the events of a streaming task. The platform does not hand the messages of the
 * WebSocket client to an action and does not forward binary data, so both are left out here too.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class TaskHandlerWebSocketEmitter implements WebSocketEmitter {

    private static final Logger log = LoggerFactory.getLogger(TaskHandlerWebSocketEmitter.class);

    private final List<Runnable> closeListeners = new CopyOnWriteArrayList<>();
    private final SseEmitter sseEmitter;

    TaskHandlerWebSocketEmitter(SseEmitter sseEmitter) {
        this.sseEmitter = sseEmitter;
    }

    @Override
    public void addBinaryMessageListener(Consumer<byte[]> binaryMessageListener) {
        log.debug("Binary messages of the WebSocket client are not delivered to an action");
    }

    @Override
    public void addCloseListener(Runnable closeListener) {
        closeListeners.add(closeListener);
    }

    @Override
    public void addMessageListener(Consumer<Object> messageListener) {
        log.debug("Messages of the WebSocket client are not delivered to an action");
    }

    @Override
    public void addTimeoutListener(Runnable timeoutListener) {
        sseEmitter.addTimeoutListener(timeoutListener);
    }

    @Override
    public void complete() {
        runCloseListeners();

        sseEmitter.complete();
    }

    @Override
    public void error(Throwable throwable) {
        sseEmitter.error(throwable);

        runCloseListeners();
    }

    @Override
    public void send(Object data) {
        sseEmitter.send(data);
    }

    @Override
    public void sendBinary(byte[] data) {
        log.debug("Binary data of an action is not sent to the WebSocket client");
    }

    private void runCloseListeners() {
        for (Runnable closeListener : closeListeners) {
            if (!closeListeners.remove(closeListener)) {
                continue;
            }

            try {
                closeListener.run();
            } catch (RuntimeException runtimeException) {
                log.warn("A close listener of a WebSocket action failed", runtimeException);
            }
        }
    }
}
