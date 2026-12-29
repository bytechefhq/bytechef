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

import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.MASK_MAP;
import static com.bytechef.component.ai.universal.text.constant.AiTextConstants.TEXT;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.sampleOutput;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.ai.universal.text.constant.AiTextConstants;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import java.util.Comparator;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * @author Marko Kriskovic
 * @author Ivica Cardic
 */
public final class UnmaskAction {

    private static final Pattern MASK_TOKEN_PATTERN = Pattern.compile("\\[PII_[A-Z0-9_]+_\\d+_[a-z0-9]{4}]");

    private UnmaskAction() {
    }

    public static ModifiableActionDefinition of() {
        return action(AiTextConstants.UNMASK)
            .title("Unmask")
            .description("Restores the original values in a text with the map that the Mask action returned.")
            .properties(
                string(TEXT)
                    .label("Text")
                    .description("The text to process.")
                    .required(true),
                object(MASK_MAP)
                    .label("Masked map")
                    .description("Map of tokens and the values to restore.")
                    .additionalProperties(string()))
            .output(
                outputSchema(string().description("The text with the original values restored.")),
                sampleOutput("Hello, my name is John Doe and my email is john@example.com."))
            .help("", "https://docs.bytechef.io/reference/components/ai-text_v1#unmask")
            .perform(UnmaskAction::perform);
    }

    public static String perform(Parameters inputParameters, Parameters connectionParameters, ActionContext context) {
        String text = inputParameters.getRequiredString(TEXT);
        Map<String, String> maskMap = inputParameters.getMap(MASK_MAP, String.class, Map.of());

        String unmaskedText = restore(text, maskMap);

        long unresolvedTokenCount = MASK_TOKEN_PATTERN.matcher(text)
            .results()
            .map(MatchResult::group)
            .filter(token -> maskMap.get(token) == null)
            .distinct()
            .count();

        if (unresolvedTokenCount > 0) {
            context.log(
                log -> log.warn(
                    "%d tokens in the text have no value in the Masked map and were left as they are".formatted(
                        unresolvedTokenCount)));
        }

        return unmaskedText;
    }

    private static String restore(String text, Map<String, String> maskMap) {
        String tokens = maskMap.entrySet()
            .stream()
            .filter(entry -> !entry.getKey()
                .isEmpty() && entry.getValue() != null)
            .map(Map.Entry::getKey)
            .sorted(
                Comparator.comparingInt(String::length)
                    .reversed())
            .map(Pattern::quote)
            .collect(Collectors.joining("|"));

        if (tokens.isEmpty()) {
            return text;
        }

        Pattern pattern = Pattern.compile(tokens);

        Matcher matcher = pattern.matcher(text);

        return matcher
            .replaceAll((MatchResult matchResult) -> Matcher.quoteReplacement(maskMap.get(matchResult.group())));
    }
}
