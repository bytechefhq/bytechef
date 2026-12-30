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

import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.CUSTOM_PATTERNS;
import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.MASK_MAP;
import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.PII_DETECTION;
import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.SENSITIVE_KEYWORDS;
import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.TEXT;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.sampleOutput;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.ai.universal.text.constant.AiTextConstants;
import com.bytechef.component.ai.universal.text.util.MaskPatternDetector;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.sensitivedata.PiiPatternCatalog;
import com.bytechef.platform.ai.sensitivedata.PiiPatternCatalog.PiiPattern;
import com.bytechef.platform.ai.sensitivedata.PiiPatternLabels;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.tokenization.PiiTokenSession;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author Marko Kriskovic
 * @author Ivica Cardic
 */
public final class MaskAction {

    private static final Map<String, String> LEGACY_TYPES = Map.of(
        "EMAIL", "EMAIL_ADDRESS", "PHONE", "PHONE_NUMBER", "SSN", "US_SSN");

    private MaskAction() {
    }

    public static ModifiableActionDefinition of() {
        return action(AiTextConstants.MASK)
            .title("Mask")
            .description(
                "Replaces personal data with tokens and returns a map that the Unmask action uses to restore the " +
                    "values. API keys and secrets in known formats are removed for good and are not in the map.")
            .properties(
                string(TEXT)
                    .label("Text")
                    .description("The text to process.")
                    .required(true),
                array(SENSITIVE_KEYWORDS)
                    .label("Sensitive Keywords")
                    .description(
                        "Words or phrases to mask. Upper and lower case are treated the same, and a keyword is also " +
                            "masked inside a longer word.")
                    .items(string()),
                array(PII_DETECTION)
                    .label("PII Detection")
                    .description(
                        "The types of personal data to mask. Leave empty to mask every type except dates and " +
                            "locations; numbers that could be something else are then masked only next to a word " +
                            "such as passport.")
                    .items(string())
                    .options(getPiiDetectionOptions()),
                array(CUSTOM_PATTERNS)
                    .label("Custom Patterns")
                    .description("Java regular expressions. Every match is masked. Example: ORD-[0-9]+")
                    .items(string()))
            .output(
                outputSchema(
                    object()
                        .properties(
                            string(TEXT)
                                .description("The text with sensitive content replaced."),
                            object(MASK_MAP)
                                .description("Mapping of tokens to their original values.")
                                .additionalProperties(string()))),
                sampleOutput(
                    Map.of(
                        TEXT, "Hello, my name is [PII_KEYWORD_1_k3n9] and my email is [PII_EMAIL_ADDRESS_2_k3n9].",
                        MASK_MAP,
                        Map.of(
                            "[PII_KEYWORD_1_k3n9]", "John Doe", "[PII_EMAIL_ADDRESS_2_k3n9]", "john@example.com"))))
            .help("", "https://docs.bytechef.io/reference/components/ai-text_v1#mask")
            .perform(MaskAction::perform);
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        String text = inputParameters.getRequiredString(TEXT);

        List<String> keywords = inputParameters.getList(SENSITIVE_KEYWORDS, String.class, List.of());
        List<String> customPatterns = inputParameters.getList(CUSTOM_PATTERNS, String.class, List.of());
        List<String> selectedTypes = inputParameters.getList(PII_DETECTION, String.class, List.of());

        warnAboutBlankValues("Sensitive Keywords", keywords, context);
        warnAboutBlankValues("Custom Patterns", customPatterns, context);

        SensitiveDataRedactor strictRedactor = SensitiveDataRedactor.strict(
            List.of(
                MaskPatternDetector.ofKeywords(keywords), MaskPatternDetector.ofCustomPatterns(customPatterns),
                new RegexPiiDetector(getPiiPatterns(selectedTypes)), new RegexSecretDetector()));

        SensitiveDataRedactor redactor = strictRedactor.withOverlapRemaindersRedacted();

        double minConfidence = selectedTypes.isEmpty() ? SensitiveDataRedactor.DEFAULT_MIN_CONFIDENCE : 0.0;

        PiiTokenSession piiTokenSession = PiiTokenSession.create();

        SensitiveDataRedactor.RedactionResult redactionResult = redactor.redactWithSpans(
            text, Set.of(SensitiveKind.PII, SensitiveKind.SECRET), minConfidence, null,
            List.of(), piiTokenSession.replacerFor(text));

        return Map.of(TEXT, redactionResult.text(), MASK_MAP, piiTokenSession.tokens());
    }

    private static List<Option<String>> getPiiDetectionOptions() {
        return PiiPatternCatalog.ALL.stream()
            .map(PiiPattern::type)
            .distinct()
            .<Option<String>>map(type -> option(PiiPatternLabels.labelOf(type), type))
            .toList();
    }

    private static List<PiiPattern> getPiiPatterns(List<String> selectedTypes) {
        if (selectedTypes.isEmpty()) {
            return PiiPatternCatalog.curatedDefault();
        }

        if (selectedTypes.stream()
            .anyMatch(type -> type == null || type.isBlank())) {

            throw new IllegalArgumentException("PII Detection contains an empty type");
        }

        List<String> types = selectedTypes.stream()
            .map(type -> LEGACY_TYPES.getOrDefault(type, type))
            .toList();

        List<PiiPattern> piiPatterns = PiiPatternCatalog.filterByTypes(types);

        List<String> knownTypes = piiPatterns.stream()
            .map(PiiPattern::type)
            .toList();

        List<String> unknownTypes = types.stream()
            .filter(type -> !knownTypes.contains(type))
            .toList();

        if (!unknownTypes.isEmpty()) {
            throw new IllegalArgumentException("Unknown PII Detection types: " + String.join(", ", unknownTypes));
        }

        return piiPatterns;
    }

    private static void warnAboutBlankValues(String label, List<String> values, ActionContext context) {
        long blankCount = values.stream()
            .filter(value -> value == null || value.isBlank())
            .count();

        if (blankCount > 0) {
            context.log(log -> log.warn("%s: %d empty values were skipped".formatted(label, blankCount)));
        }
    }
}
