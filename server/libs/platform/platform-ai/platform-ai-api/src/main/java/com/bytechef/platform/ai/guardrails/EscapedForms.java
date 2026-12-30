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

import com.bytechef.commons.util.JsonUtils;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class EscapedForms {

    private static final int MAX_ESCAPE_DEPTH = 3;

    private EscapedForms() {
    }

    public static Set<String> of(String value) {
        Set<String> escapedForms = new LinkedHashSet<>();
        String unescapedValue = value;

        for (int depth = 0; depth < MAX_ESCAPE_DEPTH; depth++) {
            escapedForms.add(unescapedValue);

            unescapedValue = unescape(unescapedValue);
        }

        String escapedValue = unescapedValue;

        escapedForms.add(escapedValue);

        for (int depth = 0; depth < MAX_ESCAPE_DEPTH; depth++) {
            String quotedValue = JsonUtils.write(escapedValue);

            escapedValue = quotedValue.substring(1, quotedValue.length() - 1);

            escapedForms.add(escapedValue);
        }

        return escapedForms;
    }

    private static String unescape(String value) {
        try {
            return JsonUtils.read("\"" + value + "\"", String.class);
        } catch (RuntimeException exception) {
            return value;
        }
    }
}
