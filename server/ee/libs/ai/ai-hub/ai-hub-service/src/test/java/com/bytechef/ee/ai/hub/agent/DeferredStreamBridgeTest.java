/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.job.sync.SseStreamBridge;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class DeferredStreamBridgeTest {

    @Test
    void testHeldSignalsAreReplayedInOrderOnAttach() {
        DeferredStreamBridge deferredStreamBridge = new DeferredStreamBridge();
        RecordingStreamBridge recordingStreamBridge = new RecordingStreamBridge();

        deferredStreamBridge.onEvent("first");
        deferredStreamBridge.onEvent("second");
        deferredStreamBridge.onSuspend();

        deferredStreamBridge.attach(recordingStreamBridge);

        deferredStreamBridge.onEvent("after");

        assertThat(recordingStreamBridge.signals).containsExactly("first", "second", "suspend", "after");
    }

    @Test
    void testASignalThatAReplayedSignalSendsIsReplayedAfterIt() {
        DeferredStreamBridge deferredStreamBridge = new DeferredStreamBridge();

        RecordingStreamBridge recordingStreamBridge = new RecordingStreamBridge() {

            @Override
            public void onEvent(Object payload) {
                super.onEvent(payload);

                if ("first".equals(payload)) {
                    deferredStreamBridge.onEvent("re-entered");
                }
            }
        };

        deferredStreamBridge.onEvent("first");
        deferredStreamBridge.onEvent("second");
        deferredStreamBridge.onComplete();

        deferredStreamBridge.attach(recordingStreamBridge);

        assertThat(recordingStreamBridge.signals).containsExactly("first", "second", "complete", "re-entered");
    }

    private static class RecordingStreamBridge implements SseStreamBridge {

        private final List<String> signals = new CopyOnWriteArrayList<>();

        @Override
        public void onEvent(Object payload) {
            signals.add(String.valueOf(payload));
        }

        @Override
        public void onComplete() {
            signals.add("complete");
        }

        @Override
        public void onSuspend() {
            signals.add("suspend");
        }

        @Override
        public void onError(Throwable throwable) {
            signals.add("error");
        }
    }
}
