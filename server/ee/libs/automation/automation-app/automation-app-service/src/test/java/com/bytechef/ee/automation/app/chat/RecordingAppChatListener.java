/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class RecordingAppChatListener implements AppChatListener {

    private final List<String> events = new CopyOnWriteArrayList<>();

    @Override
    public void onSnapshot(AppConversationMessageDTO answer) {
        events.add("snapshot %s %s".formatted(answer.state(), answer.text()));
    }

    @Override
    public void onText(int offset, String text) {
        events.add("text %d %s".formatted(offset, text));
    }

    @Override
    public void onWorking() {
        events.add("working");
    }

    @Override
    public void onEnd(AppConversationMessageDTO answer) {
        events.add("end %s %s".formatted(answer.state(), answer.text()));
    }

    @Override
    public void onClose() {
        events.add("close");
    }

    List<String> getEvents() {
        return events;
    }
}
