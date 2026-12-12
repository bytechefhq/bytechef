/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.messaging.commons;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.TriggerContext;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ReplyWindowUtilsTest {

    private static final String KEY = ReplyWindowUtils.getConversationKey("whatsapp:+15554449999", "+385 91 123");

    private final ActionContext actionContext = mock(ActionContext.class);

    @Test
    void testConversationKeyUsesTheDigitsOfBothNumbers() {
        assertEquals("conversation:15554449999:38591123", KEY);
    }

    @Test
    void testWindowIsOpenWithinTwentyFourHours() {
        stubLastMessageAt(Instant.now()
            .minus(Duration.ofHours(23)));

        assertFalse(ReplyWindowUtils.isReplyWindowClosed(KEY, actionContext));
    }

    @Test
    void testWindowIsClosedAfterTwentyFourHours() {
        stubLastMessageAt(Instant.now()
            .minus(Duration.ofHours(25)));

        assertTrue(ReplyWindowUtils.isReplyWindowClosed(KEY, actionContext));
    }

    @Test
    void testUnknownConversationCountsAsOpen() {
        when(actionContext.data(any())).thenReturn(Optional.empty());

        assertFalse(ReplyWindowUtils.isReplyWindowClosed(KEY, actionContext));
    }

    @Test
    void testUnreadableConversationCountsAsOpen() {
        when(actionContext.data(any())).thenThrow(new NullPointerException("environmentId"));

        assertFalse(ReplyWindowUtils.isReplyWindowClosed(KEY, actionContext));
    }

    @Test
    void testAFailingWriteDoesNotFailTheTrigger() {
        TriggerContext triggerContext = mock(TriggerContext.class);

        when(triggerContext.data(any())).thenThrow(new NullPointerException("environmentId"));

        assertDoesNotThrow(() -> ReplyWindowUtils.registerInboundMessage(KEY, triggerContext));
    }

    @Test
    void testTemplateParameterTextIsNormalizedAndShortened() {
        assertEquals("a b c", ReplyWindowUtils.getTemplateParameterText(" a\n b\t c ", 10));
        assertEquals("abcdefg...", ReplyWindowUtils.getTemplateParameterText("abcdefghijklmn", 10));
    }

    private void stubLastMessageAt(Instant lastMessageAt) {
        when(actionContext.data(any()))
            .thenReturn(Optional.of(Map.of("lastMessageAt", lastMessageAt.getEpochSecond())));
    }
}
