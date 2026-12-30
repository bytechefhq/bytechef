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

package com.bytechef.platform.botframework;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class BotFrameworkMessagesTest {

    private static final String BOT_ID = "28:app-1";

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "<quoted messageId=\"1\"/> Graz | Graz", "<quoted messageId=\"1\" />Graz | Graz",
        "Graz <quoted messageId=\"1\"/> | Graz", "<quoted messageId=\"1\"/><at>Bot</at> Graz | Graz"
    })
    void testAQuoteMarkerIsRemoved(String text, String expectedText) {
        Map<String, Object> activity = createActivity(text);

        activity.put("entities", List.of(createMention()));

        assertThat(BotFrameworkMessages.getText(activity)).isEqualTo(expectedText);
    }

    @Test
    void testATypedQuoteMarkerStaysText() {
        assertThat(BotFrameworkMessages.getText(createActivity("&lt;quoted messageId=\"1\"/&gt; Graz")))
            .isEqualTo("<quoted messageId=\"1\"/> Graz");
    }

    @Test
    void testOnlyAQuoteMarkerIsNoText() {
        assertThat(BotFrameworkMessages.getText(createActivity("<quoted messageId=\"1\"/>"))).isEmpty();
    }

    @Test
    void testManyOpenQuoteMarkersAreReadQuickly() {
        String text = "<quoted ".repeat(25_000);

        assertThat(BotFrameworkMessages.getText(createActivity(text))).isEqualTo(text.strip());
    }

    @Test
    void testAMessageOfAPersonIsRecognized() {
        assertThat(BotFrameworkMessages.isPersonMessage(createActivity("Graz"))).isTrue();
    }

    @Test
    void testOtherActivitiesAreNoMessageOfAPerson() {
        assertThat(BotFrameworkMessages.isPersonMessage(createChangedActivity("type", "invoke"))).isFalse();
        assertThat(BotFrameworkMessages.isPersonMessage(createChangedActivity("conversation", Map.of()))).isFalse();
        assertThat(BotFrameworkMessages.isPersonMessage(createChangedActivity("from", Map.of("id", BOT_ID)))).isFalse();
        assertThat(BotFrameworkMessages.isPersonMessage(createChangedActivity("from", Map.of("id", "28:app-9"))))
            .isFalse();
        assertThat(BotFrameworkMessages.isPersonMessage(Map.of())).isFalse();
    }

    private static Map<String, Object> createActivity(String text) {
        Map<String, Object> activity = new HashMap<>();

        activity.put("type", "message");
        activity.put("text", text);
        activity.put("from", Map.of("id", "29:ana"));
        activity.put("recipient", Map.of("id", BOT_ID));
        activity.put("conversation", Map.of("id", "a:1"));

        return activity;
    }

    private static Map<String, Object> createChangedActivity(String key, Object value) {
        Map<String, Object> activity = createActivity("Graz");

        activity.put(key, value);

        return activity;
    }

    private static Map<String, Object> createMention() {
        return Map.of("type", "mention", "mentioned", Map.of("id", BOT_ID, "name", "Bot"), "text", "<at>Bot</at>");
    }
}
