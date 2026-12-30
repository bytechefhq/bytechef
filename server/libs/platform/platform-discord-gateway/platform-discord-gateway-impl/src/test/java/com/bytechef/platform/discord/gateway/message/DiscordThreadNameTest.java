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

package com.bytechef.platform.discord.gateway.message;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.discord.gateway.message.DiscordMessage.Place;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DiscordThreadNameTest {

    @Test
    void testLongTextIsCutAfterEightyCharacters() {
        assertThat(getThreadName("a".repeat(2500), "Ana")).isEqualTo("a".repeat(80));
    }

    @Test
    void testLineBreaksBecomeSpaces() {
        assertThat(getThreadName("one\r\ntwo\n\nthree", "Ana")).isEqualTo("one two three");
    }

    @Test
    void testSurrogatePairIsNotCut() {
        assertThat(getThreadName("a".repeat(79) + "\uD83D\uDE00 more", "Ana")).isEqualTo("a".repeat(79));
    }

    @Test
    void testFileWithoutTextUsesThePersonName() {
        assertThat(getThreadName("", "Ana")).isEqualTo("Conversation with Ana");
        assertThat(getThreadName("", "b".repeat(200))).hasSize(100);
    }

    private static String getThreadName(String text, String personName) {
        return DiscordThreadName.of(
            new DiscordMessage(
                "1", "2", "3", "4", personName, text, List.of(), Place.CHANNEL, true, null, false, false));
    }
}
