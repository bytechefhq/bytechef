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

package com.bytechef.platform.ai.guardrails;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public final class SecretLabels {

    private static final String SEPARATOR = "(?:\\\\*_|%5F|\\\\+u005F)";

    private static final Pattern LABEL_PATTERN = Pattern.compile(
        "REDACTED" + SEPARATOR + "SECRET" + SEPARATOR + "\\d+" + SEPARATOR + "[0-9a-f]{8}",
        Pattern.CASE_INSENSITIVE);

    private SecretLabels() {
    }

    public static boolean contains(String text) {
        Matcher matcher = LABEL_PATTERN.matcher(text);

        return matcher.find();
    }
}
