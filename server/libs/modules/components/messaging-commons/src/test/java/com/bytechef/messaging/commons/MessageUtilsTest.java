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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class MessageUtilsTest {

    @Test
    void testShortTextStaysInOnePart() {
        assertEquals(List.of("Hello"), MessageUtils.split("Hello", 10));
        assertEquals(List.of("0123456789"), MessageUtils.split("0123456789", 10));
    }

    @Test
    void testSplitPrefersParagraphThenLineThenWord() {
        assertEquals(List.of("first a\nb", "second"), MessageUtils.split("first a\nb\n\nsecond", 12));
        assertEquals(List.of("first one", "second"), MessageUtils.split("first one\nsecond", 12));
        assertEquals(List.of("first", "second"), MessageUtils.split("first second", 8));
    }

    @Test
    void testSplitCutsALongWordAndKeepsEmojiWhole() {
        assertEquals(List.of("aaaa", "aaaa", "aa"), MessageUtils.split("aaaaaaaaaa", 4));
        assertEquals(List.of("aaa", "😀b"), MessageUtils.split("aaa😀b", 4));
    }

    @Test
    void testPartsNeverExceedTheLimitAndKeepAllWords() {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < 500; i++) {
            text.append("word")
                .append(i)
                .append(i % 7 == 0 ? "\n" : " ");
        }

        List<String> parts = MessageUtils.split(text.toString(), 100);

        assertTrue(
            parts.stream()
                .allMatch(part -> part.length() <= 100));
        assertEquals(
            List.of(
                text.toString()
                    .split("\\s+")),
            List.of(
                String.join(" ", parts)
                    .split("\\s+")));
    }

    @Test
    void testSendInPartsSendsInOrderAndReturnsTheLastResult() {
        List<String> sentParts = new ArrayList<>();

        Integer result = MessageUtils.sendInParts(
            "first second", 8, part -> {
                sentParts.add(part);

                return sentParts.size();
            });

        assertEquals(List.of("first", "second"), sentParts);
        assertEquals(2, result);
    }
}
