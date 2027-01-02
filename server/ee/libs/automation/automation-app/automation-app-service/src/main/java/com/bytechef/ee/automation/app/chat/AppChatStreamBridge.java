/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.platform.job.sync.SseStreamBridge;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppChatStreamBridge implements SseStreamBridge {

    private static final Logger log = LoggerFactory.getLogger(AppChatStreamBridge.class);

    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatLiveAnswer appChatLiveAnswer;
    private final AtomicBoolean ended = new AtomicBoolean();

    AppChatStreamBridge(AppChatAnswerRegistry appChatAnswerRegistry, AppChatLiveAnswer appChatLiveAnswer) {
        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatLiveAnswer = appChatLiveAnswer;
    }

    @Override
    public void onEvent(Object payload) {
        if (payload instanceof String text) {
            handle(() -> appChatAnswerRegistry.append(appChatLiveAnswer, text));
        } else {
            log.trace("Dropped an event of an app chat that is not text");
        }
    }

    @Override
    public void onComplete() {
        end(() -> appChatAnswerRegistry.completeText(appChatLiveAnswer));
    }

    @Override
    public void onSuspend() {
        end(() -> appChatAnswerRegistry.pauseText(appChatLiveAnswer));
    }

    @Override
    public void onError(Throwable throwable) {
        log.debug("The stream of answer {} failed", appChatLiveAnswer.getAnswerId(), throwable);

        end(() -> appChatAnswerRegistry.completeText(appChatLiveAnswer));
    }

    @Override
    public boolean receivesProgress() {
        return false;
    }

    private void end(Runnable runnable) {
        if (ended.compareAndSet(false, true)) {
            handle(runnable);
        }
    }

    private void handle(Runnable runnable) {
        try {
            runnable.run();
        } catch (RuntimeException runtimeException) {
            log.debug("Could not take the text of answer {}", appChatLiveAnswer.getAnswerId(), runtimeException);
        }
    }
}
