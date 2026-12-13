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

package com.bytechef.component.assetfile.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.assetfile.util.AssetFileNameMatcher.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AssetFileNameMatcherTest {

    @Test
    void testContainsIgnoresCase() {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(Mode.CONTAINS, "Report");

        assertThat(nameMatcher.matches("monthly-REPORT.pdf")).isTrue();
        assertThat(nameMatcher.matches("invoice.pdf")).isFalse();
        assertThat(nameMatcher.matches(null)).isFalse();
    }

    @Test
    void testStartsWithEndsWithAndEquals() {
        assertThat(matches(Mode.STARTS_WITH, "inv", "Invoice.pdf")).isTrue();
        assertThat(matches(Mode.STARTS_WITH, "voice", "Invoice.pdf")).isFalse();
        assertThat(matches(Mode.ENDS_WITH, ".PDF", "invoice.pdf")).isTrue();
        assertThat(matches(Mode.ENDS_WITH, ".pdf", "invoice.pdf.txt")).isFalse();
        assertThat(matches(Mode.EQUALS, "INVOICE.pdf", "invoice.pdf")).isTrue();
        assertThat(matches(Mode.EQUALS, "invoice", "invoice.pdf")).isFalse();
    }

    @Test
    void testGlobMatchesTheWholeName() {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(Mode.GLOB, "invoice-*.pdf");

        assertThat(nameMatcher.matches("Invoice-2026-12.PDF")).isTrue();
        assertThat(nameMatcher.matches("old-invoice-2026-12.pdf")).isFalse();
        assertThat(nameMatcher.matches("invoice-2026-12.pdf.bak")).isFalse();
    }

    @Test
    void testGlobQuestionMarkMatchesOneCharacter() {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(Mode.GLOB, "page-?.png");

        assertThat(nameMatcher.matches("page-1.png")).isTrue();
        assertThat(nameMatcher.matches("page-12.png")).isFalse();
    }

    @Test
    void testGlobTreatsRegexCharactersLiterally() {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(Mode.GLOB, "report (final)+[v2].txt");

        assertThat(nameMatcher.matches("report (final)+[v2].txt")).isTrue();
        assertThat(nameMatcher.matches("report final+v2.txt")).isFalse();
    }

    @Test
    void testRegexFindsAMatchAnywhereUnlessAnchored() {
        assertThat(matches(Mode.REGEX, "\\d{4}-\\d{2}", "invoice-2026-12.pdf")).isTrue();
        assertThat(matches(Mode.REGEX, "^\\d{4}", "invoice-2026-12.pdf")).isFalse();
        assertThat(matches(Mode.REGEX, "^INVOICE-.*\\.pdf$", "invoice-2026-12.pdf")).isTrue();
    }

    @Test
    void testInvalidRegexIsRejected() {
        assertThatThrownBy(() -> AssetFileNameMatcher.of(Mode.REGEX, "invoice-("))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("The name filter is not a valid regular expression");
    }

    @Test
    void testTooLongPatternIsRejected() {
        String value = "a".repeat(AssetFileNameMatcher.MAX_PATTERN_LENGTH + 1);

        assertThatThrownBy(() -> AssetFileNameMatcher.of(Mode.CONTAINS, value))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("maximum is " + AssetFileNameMatcher.MAX_PATTERN_LENGTH);
    }

    @Test
    void testCatastrophicRegexStopsWhenTheTimeBudgetIsSpent() {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(
            Mode.REGEX, "^(.*a){12}$", Duration.ofMillis(50));

        String name = "a".repeat(40) + "!";

        assertThatThrownBy(() -> nameMatcher.matches(name))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("The name filter took too long to evaluate; use a simpler pattern");
    }

    private static boolean matches(Mode mode, String value, String name) {
        AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(mode, value);

        return nameMatcher.matches(name);
    }
}
