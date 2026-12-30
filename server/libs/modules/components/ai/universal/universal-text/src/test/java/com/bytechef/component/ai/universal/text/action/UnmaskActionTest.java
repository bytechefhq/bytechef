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

package com.bytechef.component.ai.universal.text.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UnmaskActionTest {

    @Test
    void testRestoresKnownTokensAndLeavesUnknownOnesAlone() {
        String text = unmask(
            Map.of(
                "text", "mail [PII_EMAIL_ADDRESS_1_abcd] not [PII_EMAIL_ADDRESS_2_zzzz]", "maskMap",
                Map.of("[PII_EMAIL_ADDRESS_1_abcd]", "bob@acme.io")));

        assertThat(text).isEqualTo("mail bob@acme.io not [PII_EMAIL_ADDRESS_2_zzzz]");
    }

    @Test
    void testRestoresAMapCreatedBeforeTheTokenFormatChanged() {
        String text = unmask(
            Map.of(
                "provider", "OPEN_AI", "model", "gpt-4o", "text", "[REDACTED_1] and [EMAIL_1]", "maskMap",
                Map.of("[REDACTED_1]", "John Doe", "[EMAIL_1]", "john@example.com")));

        assertThat(text).isEqualTo("John Doe and john@example.com");
    }

    @Test
    void testARestoredValueIsNotReplacedAgain() {
        String text = unmask(Map.of("text", "[A] [B]", "maskMap", Map.of("[A]", "[B]", "[B]", "[A]")));

        assertThat(text).isEqualTo("[B] [A]");
    }

    @Test
    void testTheLongestTokenWinsAndSpecialCharactersAreKept() {
        String text =
            unmask(Map.of("text", "EMAIL_1 EMAIL_10", "maskMap", Map.of("EMAIL_1", "$1", "EMAIL_10", "a\\b")));

        assertThat(text).isEqualTo("$1 a\\b");
    }

    @Test
    void testAMissingMapLeavesTheTextUnchanged() {
        assertThat(unmask(Map.of("text", "[EMAIL_1]"))).isEqualTo("[EMAIL_1]");
    }

    @Test
    void testRestoresWhatMaskProduced() {
        String original = "Falcon: mail bob@acme.io and amy@acme.io, again bob@acme.io";

        Map<String, Object> output = MaskAction.perform(
            ParametersFactory.create(Map.of("text", original, "sensitiveKeywords", List.of("falcon"))),
            ParametersFactory.create(Map.of()), mock(ActionContext.class));

        assertThat(output.get("text")).isNotEqualTo(original);
        assertThat(unmask(output)).isEqualTo(original);
    }

    @Test
    void testRestoresOverlappingAndSpecialMatches() {
        String original = "Bob\u2019s mail bob@acme.io, Acme bob@acme.io, FALCON falcon ORD-1$1 ORD-2\\\\x end";

        Map<String, Object> output = MaskAction.perform(
            ParametersFactory.create(
                Map.of(
                    "text", original, "sensitiveKeywords", List.of("bob", "Acme bob", "falcon"), "customRegexPatterns",
                    List.of("ORD-\\S+"))),
            ParametersFactory.create(Map.of()), mock(ActionContext.class));

        assertThat((String) output.get("text")).doesNotContainIgnoringCase("bob", "acme", "falcon", "ORD-");
        assertThat(unmask(output)).isEqualTo(original);
    }

    @Test
    void testEntriesWithoutAValueOrATokenAreSkipped() {
        Map<String, Object> maskMap = new HashMap<>();

        maskMap.put("[EMAIL_1]", null);
        maskMap.put("", "x");
        maskMap.put("[EMAIL_2]", "amy@acme.io");

        assertThat(unmask(Map.of("text", "[EMAIL_1] [EMAIL_2]", "maskMap", maskMap)))
            .isEqualTo("[EMAIL_1] amy@acme.io");
    }

    @Test
    void testWarnsAboutTokensThatAreNotInTheMap() {
        ActionContext actionContext = mock(ActionContext.class);

        UnmaskAction.perform(
            ParametersFactory.create(Map.of("text", "Hello [PII_KEYWORD_1_k3n9]")), ParametersFactory.create(Map.of()),
            actionContext);

        verify(actionContext).log(any());
    }

    private static String unmask(Map<String, Object> input) {
        return UnmaskAction.perform(
            ParametersFactory.create(input), ParametersFactory.create(Map.of()), mock(ActionContext.class));
    }
}
