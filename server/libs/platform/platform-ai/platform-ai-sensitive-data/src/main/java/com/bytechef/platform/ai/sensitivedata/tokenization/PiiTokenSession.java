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

package com.bytechef.platform.ai.sensitivedata.tokenization;

import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.SensitiveSpan;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * @author Ivica Cardic
 */
public final class PiiTokenSession {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String SESSION_ID_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int SESSION_ID_LENGTH = 4;

    private final Object lock = new Object();
    private final String sessionId;
    private final Map<String, String> tokenToValue = new LinkedHashMap<>();
    private final Map<String, String> valueToToken = new LinkedHashMap<>();

    private PiiTokenSession(String sessionId) {
        this.sessionId = sessionId;
    }

    public static PiiTokenSession create() {
        StringBuilder sb = new StringBuilder(SESSION_ID_LENGTH);

        for (int index = 0; index < SESSION_ID_LENGTH; index++) {
            sb.append(SESSION_ID_ALPHABET.charAt(SECURE_RANDOM.nextInt(SESSION_ID_ALPHABET.length())));
        }

        return new PiiTokenSession(sb.toString());
    }

    String tokenFor(String category, String value) {
        synchronized (lock) {
            String existingToken = valueToToken.get(value);

            if (existingToken != null) {
                return existingToken;
            }

            String token = "[PII_" + category + "_" + (tokenToValue.size() + 1) + "_" + sessionId + "]";

            tokenToValue.put(token, value);
            valueToToken.put(value, token);

            return token;
        }
    }

    public Function<SensitiveSpan, String> replacerFor(String text) {
        return span -> span.kind() == SensitiveKind.SECRET
            ? span.placeholder() : tokenFor(span.category(), text.substring(span.start(), span.end()));
    }

    public Map<String, String> tokens() {
        synchronized (lock) {
            return Collections.unmodifiableMap(new LinkedHashMap<>(tokenToValue));
        }
    }
}
