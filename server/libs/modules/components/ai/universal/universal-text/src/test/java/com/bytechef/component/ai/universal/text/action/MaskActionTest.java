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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ArrayProperty;
import com.bytechef.platform.ai.sensitivedata.exception.SensitiveDataDetectionException;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class MaskActionTest {

    @Test
    void testMasksOnlyTheSelectedTypesAndReturnsTheMap() {
        Map<String, Object> output = perform(
            Map.of("text", "mail bob@acme.io or call 555-123-4567", "piiDetection", List.of("EMAIL_ADDRESS")));

        assertThat(getText(output)).matches("mail \\[PII_EMAIL_ADDRESS_1_\\w{4}] or call 555-123-4567");
        assertThat(getMaskMap(output)).containsValue("bob@acme.io")
            .hasSize(1);
    }

    @Test
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    void testSavedStepWithTheOldFieldsAndTypeNamesStillRuns() {
        Map<String, Object> output = perform(
            Map.of(
                "provider", "OPEN_AI", "model", "gpt-4o", "maxTokens", 100, "temperature", 0.5, "text",
                "mail bob@acme.io, call 555-123-4567, ssn 078-05-1120, card 4111 1111 1111 1111, ip 10.0.0.1",
                "piiDetection", List.of("EMAIL", "PHONE", "SSN", "CREDIT_CARD", "IP_ADDRESS")));

        assertThat(getMaskMap(output)).containsValues(
            "bob@acme.io", "555-123-4567", "078-05-1120", "4111 1111 1111 1111", "10.0.0.1")
            .hasSize(5);
    }

    @Test
    void testNoSelectionMasksEveryTypeExceptDatesAndLocations() {
        Map<String, Object> output = perform(Map.of("text", "mail bob@acme.io on 2026-09-04"));

        assertThat(getText(output)).doesNotContain("bob@acme.io")
            .contains("2026-09-04");
    }

    @Test
    void testAnUnknownTypeFailsEvenNextToAKnownOne() {
        assertThatThrownBy(
            () -> perform(Map.of("text", "mail bob@acme.io", "piiDetection", List.of("EMAIL", "PASSPORTS"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PASSPORTS");
    }

    @Test
    void testSecretsAreRemovedAndNeverEnterTheMap() {
        Map<String, Object> output = perform(
            Map.of("text", "key AKIAIOSFODNN7EXAMPLE here", "sensitiveKeywords", List.of("AKIAIOSFODNN7EXAMPLE")));

        assertThat(getText(output)).matches("key \\[REDACTED_[A-Z0-9_]+] here");
        assertThat(getMaskMap(output)).isEmpty();
    }

    @Test
    void testMasksKeywordsAndCustomPatterns() {
        Map<String, Object> output = perform(
            Map.of(
                "text", "Project Falcon and FALCON ship order ACME-1234", "sensitiveKeywords", List.of("falcon"),
                "customRegexPatterns", List.of("ACME-\\d{4}")));

        assertThat(getText(output)).matches(
            "Project \\[PII_KEYWORD_1_\\w{4}] and \\[PII_KEYWORD_2_\\w{4}] ship order \\[PII_CUSTOM_3_\\w{4}]");
        assertThat(getMaskMap(output)
            .values()).containsExactly("Falcon", "FALCON", "ACME-1234");
    }

    @Test
    void testKeywordPositionsStayRightAfterACharacterThatChangesLengthInLowerCase() {
        Map<String, Object> output = perform(
            Map.of("text", "İİ falcon nest", "sensitiveKeywords", List.of("falcon")));

        assertThat(getText(output)).matches("İİ \\[PII_KEYWORD_1_\\w{4}] nest");
    }

    @Test
    void testBlankKeywordsAndPatternsAndEmptyMatchesAreIgnored() {
        Map<String, Object> input = new HashMap<>();

        input.put("text", "plain text");
        input.put("sensitiveKeywords", Arrays.asList(null, "", "  "));
        input.put("customRegexPatterns", Arrays.asList(null, "", "z*"));

        Map<String, Object> output = perform(input);

        assertThat(getText(output)).isEqualTo("plain text");
        assertThat(getMaskMap(output)).isEmpty();
    }

    @Test
    void testAnInvalidCustomPatternFails() {
        assertThatThrownBy(() -> perform(Map.of("text", "text", "customRegexPatterns", List.of("ACME-["))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ACME-[");
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testACustomPatternThatRunsTooLongFailsInsteadOfReturningUnmaskedText() {
        assertThatThrownBy(
            () -> perform(Map.of("text", "x".repeat(1000), "customRegexPatterns", List.of("(x+x+)+y"))))
                .isInstanceOf(SensitiveDataDetectionException.class)
                .hasMessageContaining("mask-custom-patterns");
    }

    @Test
    void testEveryPiiTypeIsOfferedOnce() {
        ActionDefinition actionDefinition = MaskAction.of();

        List<? extends Property> properties = actionDefinition.getProperties();

        ArrayProperty arrayProperty = properties.stream()
            .filter(property -> "piiDetection".equals(property.getName()))
            .map(ArrayProperty.class::cast)
            .findFirst()
            .orElseThrow();

        List<String> values = arrayProperty.getOptions()
            .stream()
            .map(Option::getValue)
            .map(String::valueOf)
            .toList();

        assertThat(values).contains("EMAIL_ADDRESS", "PHONE_NUMBER", "US_SSN")
            .doesNotHaveDuplicates();
    }

    @Test
    void testASelectedTypeIsMaskedWithoutAContextWord() {
        assertThat(
            getMaskMap(perform(Map.of("text", "pay to 123456789012", "piiDetection", List.of("US_BANK_NUMBER")))))
                .containsValue("123456789012");
        assertThat(getMaskMap(perform(Map.of("text", "doc C12345678", "piiDetection", List.of("US_PASSPORT")))))
            .containsValue("C12345678");
        assertThat(getMaskMap(perform(Map.of("text", "5551234567", "piiDetection", List.of("PHONE")))))
            .containsValue("5551234567");
    }

    @Test
    void testBothPartsOfOverlappingMatchesAreMasked() {
        Map<String, Object> output = perform(
            Map.of("text", "John Smith Jones", "sensitiveKeywords", List.of("John Smith", "Smith Jones")));

        assertThat(getText(output)).doesNotContain("John", "Smith", "Jones");

        output = perform(Map.of("text", "Acme bob@acme.io", "sensitiveKeywords", List.of("Acme bob")));

        assertThat(getText(output)).matches("\\[PII_KEYWORD_1_\\w{4}] \\[PII_EMAIL_ADDRESS_2_\\w{4}]");
    }

    @Test
    void testACustomMatchAroundASecretIsMaskedAndTheSecretStaysOutOfTheMap() {
        Map<String, Object> output = perform(
            Map.of(
                "text", "user=bob.smith token=AKIAIOSFODNN7EXAMPLE end", "customRegexPatterns",
                List.of("user=\\S+ token=\\S+")));

        assertThat(getText(output)).matches("\\[PII_CUSTOM_1_\\w{4}]\\[REDACTED_SECRET] end");
        assertThat(getMaskMap(output)
            .values()).containsExactly("user=bob.smith token=");
    }

    @Test
    void testAKeywordMatchesAcrossDifferentWhitespace() {
        Map<String, Object> output = perform(
            Map.of("text", "John  Doe, John\u00A0Doe, John\nDoe", "sensitiveKeywords", List.of("John Doe")));

        assertThat(getText(output)).doesNotContain("John", "Doe");
    }

    @Test
    void testAnAddressThatStartsLikeATokenCanBeRestored() {
        Map<String, Object> output = perform(Map.of("text", "write to eyal.cohen.dev@acme.com"));

        assertThat(getMaskMap(output)).containsValue("eyal.cohen.dev@acme.com");
    }

    @Test
    void testAnEmptyPiiTypeFails() {
        Map<String, Object> input = new HashMap<>();

        input.put("text", "text");
        input.put("piiDetection", Arrays.asList("EMAIL", null));

        assertThatThrownBy(() -> perform(input)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("PII Detection");
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void testManyMatchesAreResolvedQuickly() {
        Map<String, Object> output = perform(
            Map.of("text", "1a".repeat(100000), "customRegexPatterns", List.of("[0-9]")));

        assertThat(getMaskMap(output)).hasSize(1);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> getMaskMap(Map<String, Object> output) {
        return (Map<String, String>) output.get("maskMap");
    }

    private static String getText(Map<String, Object> output) {
        return (String) output.get("text");
    }

    private static Map<String, Object> perform(Map<String, Object> input) {
        return MaskAction.perform(
            ParametersFactory.create(input), ParametersFactory.create(Map.of()), mock(ActionContext.class));
    }
}
