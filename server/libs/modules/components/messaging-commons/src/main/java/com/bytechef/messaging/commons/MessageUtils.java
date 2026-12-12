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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * @author Ivica Cardic
 */
public class MessageUtils {

    private MessageUtils() {
    }

    public static <R> R sendInParts(String text, int maxLength, Function<String, R> sendFunction) {
        R result = null;

        for (String part : split(text, maxLength)) {
            result = sendFunction.apply(part);
        }

        return result;
    }

    public static List<String> split(String text, int maxLength) {
        if (maxLength < 2) {
            throw new IllegalArgumentException("'maxLength' must be at least 2");
        }

        List<String> parts = new ArrayList<>();
        String rest = text;

        while (rest.length() > maxLength) {
            int end = getPartEnd(rest, maxLength);

            String part = rest.substring(0, end);

            if (!part.isBlank()) {
                parts.add(part.stripTrailing());
            }

            rest = rest.substring(end)
                .stripLeading();
        }

        if (!rest.isBlank() || parts.isEmpty()) {
            parts.add(rest);
        }

        return parts;
    }

    private static int getPartEnd(String text, int maxLength) {
        int minLength = maxLength / 2;

        for (String separator : List.of("\n\n", "\n", " ")) {
            int index = text.lastIndexOf(separator, maxLength);

            if (index >= minLength) {
                return index;
            }
        }

        return Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
    }
}
