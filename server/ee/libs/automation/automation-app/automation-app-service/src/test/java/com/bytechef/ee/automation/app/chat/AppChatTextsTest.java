/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.chat.AppChatTexts.Reply;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatTextsTest {

    @Test
    void testReplyInsideLiveTextKeepsTheLiveText() {
        assertThat(join("Let me add.\n\nThe sum is 42.", "The sum is 42.")).isEqualTo("Let me add.\n\nThe sum is 42.");
        assertThat(join("Let me add. 42\n", "42")).isEqualTo("Let me add. 42\n");
        assertThat(join("Let me add. 42", "42\n")).isEqualTo("Let me add. 42");
        assertThat(join("Only text before a tool", "")).isEqualTo("Only text before a tool");
    }

    @Test
    void testCutLiveTextIsCompleted() {
        assertThat(join("Let me add. The sum of both numbers", "The sum of both numbers is 42."))
            .isEqualTo("Let me add. The sum of both numbers is 42.");
    }

    @Test
    void testLostStartUsesTheReply() {
        assertThat(join("both numbers is 42.", "The sum of both numbers is 42.")).isEqualTo(
            "The sum of both numbers is 42.");
        assertThat(join("", "The sum")).isEqualTo("The sum");
    }

    @Test
    void testShortMatchUsesTheReply() {
        assertThat(join("Let me add. The", "The sum of both numbers is 42.")).isEqualTo(
            "The sum of both numbers is 42.");
        assertThat(join("Let me add. " + "a".repeat(19), "a".repeat(19) + "b")).isEqualTo("a".repeat(19) + "b");
        assertThat(join("Let me add. " + "a".repeat(20), "a".repeat(20) + "b")).isEqualTo(
            "Let me add. " + "a".repeat(20) + "b");
    }

    @Test
    void testLongRepeatedTextIsJoinedFast() {
        String liveText = "a".repeat(199_999) + "b";
        String reply = "a".repeat(200_000);

        Assertions.assertTimeoutPreemptively(
            Duration.ofSeconds(10), () -> assertThat(join(liveText, reply)).isEqualTo(reply));
    }

    @Test
    void testGuardrailReplyReplacesTheLiveText() {
        Reply reply = AppChatTexts.toReply(Map.of("guardrail", Map.of("action", "masked"), "response", "Hidden"));

        assertThat(AppChatTexts.join("The number is 1234. Hidden", reply)).isEqualTo("Hidden");
    }

    @Test
    void testStructuredReplyIsShownAsJson() {
        assertThat(AppChatTexts.join("", AppChatTexts.toReply(Map.of("total", 42)))).isEqualTo("{\"total\":42}");
        assertThat(AppChatTexts.join("{\"total\":42}", AppChatTexts.toReply(Map.of("total", 42)))).isEqualTo(
            "{\"total\":42}");
        assertThat(AppChatTexts.join("", AppChatTexts.toReply(List.of(1, 2)))).isEqualTo("[1,2]");
        assertThat(AppChatTexts.join("", AppChatTexts.toReply(null))).isEmpty();
    }

    private static String join(String liveText, String reply) {
        return AppChatTexts.join(liveText, AppChatTexts.toReply(reply));
    }
}
