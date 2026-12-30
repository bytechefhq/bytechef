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

/**
 * @author Ivica Cardic
 */
final class DiscordThreadName {

    private static final int MAX_LENGTH = 100;
    private static final int MAX_TEXT_LENGTH = 80;

    private DiscordThreadName() {
    }

    static String of(DiscordMessage discordMessage) {
        String text = discordMessage.text();

        String line = text.replaceAll("\\s+", " ")
            .strip();

        return line.isEmpty()
            ? cut("Conversation with " + discordMessage.personName(), MAX_LENGTH) : cut(line, MAX_TEXT_LENGTH);
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int length = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;

        return text.substring(0, length)
            .strip();
    }
}
