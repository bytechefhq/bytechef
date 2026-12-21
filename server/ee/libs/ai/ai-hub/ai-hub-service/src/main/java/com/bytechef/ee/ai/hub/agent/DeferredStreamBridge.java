/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.platform.job.sync.SseStreamBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Holds the events of a resumed run until the bridge that streams them to the chat is attached, then passes them on in
 * the order they arrived. An approval decision resumes the run before the chat's continuation stream starts, so the
 * first events can arrive before there is a subscriber to send them to.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
final class DeferredStreamBridge implements SseStreamBridge {

    private final List<Consumer<SseStreamBridge>> heldSignals = new ArrayList<>();
    private @Nullable SseStreamBridge targetBridge;

    synchronized void attach(SseStreamBridge sseStreamBridge) {
        while (!heldSignals.isEmpty()) {
            Consumer<SseStreamBridge> heldSignal = heldSignals.removeFirst();

            heldSignal.accept(sseStreamBridge);
        }

        targetBridge = sseStreamBridge;
    }

    @Override
    public void onEvent(Object payload) {
        deliver(sseStreamBridge -> sseStreamBridge.onEvent(payload));
    }

    @Override
    public void onComplete() {
        deliver(SseStreamBridge::onComplete);
    }

    @Override
    public void onSuspend() {
        deliver(SseStreamBridge::onSuspend);
    }

    @Override
    public void onError(Throwable throwable) {
        deliver(sseStreamBridge -> sseStreamBridge.onError(throwable));
    }

    private synchronized void deliver(Consumer<SseStreamBridge> signal) {
        if (targetBridge == null) {
            heldSignals.add(signal);
        } else {
            signal.accept(targetBridge);
        }
    }
}
