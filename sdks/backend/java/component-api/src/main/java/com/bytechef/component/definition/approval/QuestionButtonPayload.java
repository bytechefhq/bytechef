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

package com.bytechef.component.definition.approval;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public sealed interface QuestionButtonPayload {

    String TICK_MARK = "✓ ";

    Pattern PICK_PATTERN = Pattern.compile("p(\\d{1,9})\\.(\\d{1,9}):(.+)");
    Pattern TICK_PATTERN = Pattern.compile("([tr])(\\d{1,9})\\.(\\d{1,9})");

    static String send(String shortId) {
        requireShortId(shortId);

        return "s:" + shortId;
    }

    static String sendForm(String shortId) {
        requireShortId(shortId);

        return "f:" + shortId;
    }

    static String pick(int questionIndex, int optionIndex, String shortId) {
        requireShortId(shortId);

        return "p" + questionIndex + "." + optionIndex + ":" + shortId;
    }

    static String tick(int questionIndex, int optionIndex) {
        return "t" + questionIndex + "." + optionIndex;
    }

    static String tickSingle(int questionIndex, int optionIndex) {
        return "r" + questionIndex + "." + optionIndex;
    }

    static String write(String shortId) {
        requireShortId(shortId);

        return "w:" + shortId;
    }

    static String answerForm(String shortId) {
        requireShortId(shortId);

        return "a:" + shortId;
    }

    private static void requireShortId(String shortId) {
        if (shortId.length() < 2) {
            throw new IllegalArgumentException("shortId must have at least 2 characters");
        }
    }

    static boolean fits(String payload, int maxBytes) {
        return payload.getBytes(StandardCharsets.UTF_8).length <= maxBytes;
    }

    static Optional<QuestionButtonPayload> parse(@Nullable String data) {
        if (data == null || data.length() < 3) {
            return Optional.empty();
        }

        String shortId = data.substring(2);

        if (data.startsWith("s:")) {
            return Optional.of(new Send(shortId));
        }

        if (data.startsWith("f:")) {
            return Optional.of(new SendForm(shortId));
        }

        if (data.startsWith("w:")) {
            return Optional.of(new Write(shortId));
        }

        if (data.startsWith("a:")) {
            return Optional.of(new AnswerForm(shortId));
        }

        Matcher pickMatcher = PICK_PATTERN.matcher(data);

        if (pickMatcher.matches()) {
            return Optional.of(
                new Pick(
                    Integer.parseInt(pickMatcher.group(1)), Integer.parseInt(pickMatcher.group(2)),
                    pickMatcher.group(3)));
        }

        Matcher tickMatcher = TICK_PATTERN.matcher(data);

        if (tickMatcher.matches()) {
            int questionIndex = Integer.parseInt(tickMatcher.group(2));
            int optionIndex = Integer.parseInt(tickMatcher.group(3));

            if ("t".equals(tickMatcher.group(1))) {
                return Optional.of(new Tick(questionIndex, optionIndex));
            }

            return Optional.of(new TickSingle(questionIndex, optionIndex));
        }

        return Optional.empty();
    }

    record Send(String shortId) implements QuestionButtonPayload {
    }

    record SendForm(String shortId) implements QuestionButtonPayload {
    }

    record Pick(int questionIndex, int optionIndex, String shortId) implements QuestionButtonPayload {
    }

    record Tick(int questionIndex, int optionIndex) implements QuestionButtonPayload {
    }

    record TickSingle(int questionIndex, int optionIndex) implements QuestionButtonPayload {
    }

    record Write(String shortId) implements QuestionButtonPayload {
    }

    record AnswerForm(String shortId) implements QuestionButtonPayload {
    }
}
