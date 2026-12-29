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

package com.bytechef.component.ai.agent.guardrails.pii.cluster;

import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.ENTITIES;
import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.TYPE;
import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.TYPE_ALL;
import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.TYPE_SELECTED;
import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.VALIDATE_INPUT_PROPERTY;
import static com.bytechef.component.ai.agent.guardrails.constant.GuardrailsConstants.VALIDATE_OUTPUT_PROPERTY;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.ai.agent.guardrails.util.MaskEntityMapUtils;
import com.bytechef.component.ai.agent.guardrails.util.PiiEntityOptions;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.SensitiveSpan;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailCheckFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailContext;
import com.bytechef.platform.component.definition.ai.agent.guardrails.GuardrailSanitizerFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.MaskResult;
import com.bytechef.platform.component.definition.ai.agent.guardrails.PreflightCheckFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.PreflightSanitizerFunction;
import com.bytechef.platform.component.definition.ai.agent.guardrails.Violation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Rule-based PII detection: emails, phone numbers, credit cards, IPs, IBANs, SSNs, and locale-specific identifiers.
 * Configurable via the {@code entities} parameter; runs at the PREFLIGHT stage so detected spans are masked before the
 * LLM stage.
 *
 * @author Ivica Cardic
 */
public final class Pii {

    public static ClusterElementDefinition<GuardrailCheckFunction> ofCheck() {
        return ComponentDsl.<GuardrailCheckFunction>clusterElement("piiCheck")
            .title("PII")
            .description("Flags the input when personally identifiable information is detected.")
            .type(GuardrailCheckFunction.CHECK_FOR_VIOLATIONS)
            .properties(sharedProperties())
            .object(() -> new PreflightCheckFunction() {

                @Override
                public Optional<Violation> apply(String text, GuardrailContext context) {
                    return applyCheck(text, context.inputParameters());
                }

                @Override
                public MaskResult mask(String text, GuardrailContext context) {
                    return MaskResult.entities(collectMaskEntities(text, context.inputParameters()));
                }
            });
    }

    public static ClusterElementDefinition<GuardrailSanitizerFunction> ofSanitize() {
        return ComponentDsl.<GuardrailSanitizerFunction>clusterElement("piiSanitize")
            .title("PII")
            .description("Detects Personally Identifiable Information (email, phone number...).")
            .type(GuardrailSanitizerFunction.SANITIZE_TEXT)
            .properties(sharedProperties())
            .object(() -> new PreflightSanitizerFunction() {

                @Override
                public String apply(String text, GuardrailContext context) {
                    return maskInline(text, context.inputParameters(), context.context());
                }

                @Override
                public MaskResult mask(String text, GuardrailContext context) {
                    return MaskResult.entities(collectMaskEntities(text, context.inputParameters()));
                }
            });
    }

    private Pii() {
    }

    private static Property[] sharedProperties() {
        return new Property[] {
            VALIDATE_INPUT_PROPERTY,
            VALIDATE_OUTPUT_PROPERTY,
            string(TYPE)
                .label("Type")
                .description("Detect all PII types or only selected types.")
                .options(
                    option("All", TYPE_ALL),
                    option("Selected", TYPE_SELECTED))
                .defaultValue(TYPE_ALL)
                .required(true),
            array(ENTITIES)
                .label("Entities")
                .description("Which PII types to scan for.")
                .items(string())
                .options(PiiEntityOptions.getPiiDetectionOptions())
                .displayCondition(TYPE + " == '" + TYPE_SELECTED + "'")
                .required(false)
        };
    }

    private static Optional<Violation> applyCheck(String text, Parameters parameters) {
        List<SensitiveSpan> spans = detect(text, parameters);

        if (spans.isEmpty()) {
            return Optional.empty();
        }

        List<String> values = spans.stream()
            .map(span -> valueOf(text, span))
            .toList();

        ArrayList<String> entityTypes = spans.stream()
            .map(SensitiveSpan::category)
            .distinct()
            .collect(Collectors.toCollection(ArrayList::new));

        return Optional.of(Violation.ofMatches("piiCheck", values, Map.of("entityTypes", entityTypes)));
    }

    private static String maskInline(String text, Parameters parameters, Context context) {
        if (text == null || text.isEmpty()) {
            return text;
        }

        Map<String, List<String>> entities = collectMaskEntities(text, parameters);

        if (entities.isEmpty()) {
            return text;
        }

        MaskEntityMapUtils maskEntityMap = new MaskEntityMapUtils(context);

        maskEntityMap.merge(entities);

        return maskEntityMap.applyTo(text);
    }

    private static Map<String, List<String>> collectMaskEntities(String text, Parameters parameters) {
        Map<String, List<String>> entities = new LinkedHashMap<>();

        for (SensitiveSpan span : detect(text, parameters)) {
            List<String> values = entities.computeIfAbsent(span.category(), category -> new ArrayList<>());
            String value = valueOf(text, span);

            if (!values.contains(value)) {
                values.add(value);
            }
        }

        return entities;
    }

    private static List<SensitiveSpan> detect(String text, Parameters parameters) {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(new RegexPiiDetector(PiiEntityOptions.selectedPatterns(parameters))));

        double minConfidence = TYPE_SELECTED.equals(parameters.getString(TYPE, TYPE_ALL))
            ? 0.0 : SensitiveDataRedactor.DEFAULT_MIN_CONFIDENCE;

        SensitiveDataRedactor.RedactionResult redactionResult = redactor.redactWithSpans(
            text, Set.of(SensitiveKind.PII), minConfidence, null);

        return redactionResult.accepted()
            .stream()
            .sorted(Comparator.comparingInt(SensitiveSpan::start))
            .toList();
    }

    private static String valueOf(String text, SensitiveSpan span) {
        return text.substring(span.start(), span.end());
    }
}
