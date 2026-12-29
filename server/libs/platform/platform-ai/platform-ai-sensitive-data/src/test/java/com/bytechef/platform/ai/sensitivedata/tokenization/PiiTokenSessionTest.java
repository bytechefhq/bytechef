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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PiiTokenSessionTest {

    @Test
    void testTheSameValueAlwaysGetsTheSameToken() {
        PiiTokenSession session = PiiTokenSession.create();

        String token = session.tokenFor("EMAIL_ADDRESS", "bob@acme.io");

        assertThat(token).matches("\\[PII_EMAIL_ADDRESS_1_[a-z0-9]{4}]");
        assertThat(session.tokenFor("EMAIL_ADDRESS", "bob@acme.io")).isEqualTo(token);
        assertThat(session.tokenFor("EMAIL_ADDRESS", "amy@acme.io")).isNotEqualTo(token);
    }

    @Test
    void testTokensKeepTheOrderTheyWereCreatedInAndCannotBeChanged() {
        PiiTokenSession session = PiiTokenSession.create();

        String firstToken = session.tokenFor("EMAIL_ADDRESS", "bob@acme.io");
        String secondToken = session.tokenFor("PHONE_NUMBER", "555-123-4567");

        Map<String, String> tokens = session.tokens();

        assertThat(tokens).containsExactly(entry(firstToken, "bob@acme.io"), entry(secondToken, "555-123-4567"));
        assertThatThrownBy(tokens::clear).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void testTheReplacerNumbersTokensInReadingOrderAndKeepsSecretsOut() {
        String text = "bob@acme.io and amy@acme.io use AKIAIOSFODNN7EXAMPLE";
        PiiTokenSession session = PiiTokenSession.create();

        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(new RegexPiiDetector(), new RegexSecretDetector()));

        SensitiveDataRedactor.RedactionResult result = redactor.redactWithSpans(
            text, Set.of(SensitiveKind.PII, SensitiveKind.SECRET), SensitiveDataRedactor.DEFAULT_MIN_CONFIDENCE, null,
            List.of(), session.replacerFor(text));

        assertThat(result.text()).matches(
            "\\[PII_EMAIL_ADDRESS_1_\\w{4}] and \\[PII_EMAIL_ADDRESS_2_\\w{4}] use \\[REDACTED_[A-Z0-9_]+]");
        assertThat(session.tokens()
            .values()).containsExactly("bob@acme.io", "amy@acme.io");
    }

    @Test
    void testTokensOfDifferentSessionsDiffer() {
        Set<String> tokens = Stream.generate(PiiTokenSession::create)
            .limit(20)
            .map(session -> session.tokenFor("EMAIL_ADDRESS", "bob@acme.io"))
            .collect(Collectors.toSet());

        assertThat(tokens).hasSizeGreaterThan(1);
    }
}
