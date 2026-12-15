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

package com.bytechef.platform.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ProblemReportRedactorTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "mail jane.doe+x@acme.co.uk now|jane.doe|[email removed]",
        "open https://acme.example.com/a?b=c now|acme|[url removed]",
        "open postgres://admin:pw@db/prod now|admin|[url removed]",
        "open www.acme.com/x now|acme|[url removed]",
        "used sk-abcdefghijklmnop now|abcdefghijklmnop|[secret removed]",
        "used 9f86d081884c7d659a2feaa0c55ad015 now|9f86d081|[secret removed]",
        "jwt eyJhbGciOi.eyJzdWIi.c2ln now|eyJ|[secret removed]",
        "header Authorization: Bearer abcdefgh now|abcdefgh|[secret removed]",
        "sent bearer abc12345 now|abc12345|[secret removed]",
        "with password=hunter2 now|hunter2|[secret removed]",
        "with client_secret: hunter2 now|hunter2|[secret removed]",
        "id 123e4567-e89b-12d3-a456-426614174000 now|123e4567|[id removed]",
        "read /Users/jane/report.csv now|jane|[path removed]",
        "host 10.20.30.40 now|10.20|[address removed]",
        "call +385 91 123 4567 now|4567|[number removed]"
    })
    void testRedactRemovesSensitiveValues(String text, String sensitiveValue, String replacement) {
        String redactedText = ProblemReportRedactor.redact(text);

        assertThat(redactedText)
            .doesNotContain(sensitiveValue)
            .contains(replacement)
            .endsWith(" now");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "The googleSheets/v1/insertRow action got the wrong column",
            "A basic understanding of the token limit", "ByteChef 0.40.0 on 2026-12-15 failed with a TypeError",
            "IllegalArgumentException in updateWorkflow"
        })
    void testRedactKeepsOrdinaryText(String text) {
        assertThat(ProblemReportRedactor.redact(text)).isEqualTo(text);
    }

    @Test
    void testRedactDefusesMentions() {
        assertThat(ProblemReportRedactor.redact("ask @octocat")).isEqualTo("ask octocat");
    }

    @Test
    void testRedactOfNullIsEmpty() {
        assertThat(ProblemReportRedactor.redact(null)).isEmpty();
    }
}
