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

package com.bytechef.evaluator;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class EvaluatorFunctionDefinitionsTest {

    private final EvaluatorFunctionDefinitions evaluatorFunctionDefinitions = new EvaluatorFunctionDefinitions();

    @Test
    void testOverloadsShareOneSummary() {
        Map<String, List<EvaluatorFunctionDefinition>> definitionsByName = groupDefinitionsByName();

        for (List<EvaluatorFunctionDefinition> overloads : definitionsByName.values()) {
            if (overloads.size() < 2) {
                continue;
            }

            List<String> summaries = overloads.stream()
                .map(EvaluatorFunctionDefinition::summary)
                .distinct()
                .toList();

            assertThat(summaries)
                .as("summaries of %s", overloads.getFirst()
                    .name())
                .hasSize(1);

            List<String> descriptions = overloads.stream()
                .map(EvaluatorFunctionDefinition::description)
                .toList();

            assertThat(descriptions)
                .as("descriptions of %s must not double as its summary", overloads.getFirst()
                    .name())
                .doesNotContain(summaries.getFirst());
        }
    }

    @Test
    void testSummaryDefaultsToDescriptionWithoutOverloads() {
        Map<String, List<EvaluatorFunctionDefinition>> definitionsByName = groupDefinitionsByName();

        List<EvaluatorFunctionDefinition> singleDefinitions = definitionsByName.values()
            .stream()
            .filter(overloads -> overloads.size() == 1)
            .map(List::getFirst)
            .toList();

        assertThat(singleDefinitions).isNotEmpty();

        for (EvaluatorFunctionDefinition definition : singleDefinitions) {
            assertThat(definition.summary())
                .as("summary of %s", definition.name())
                .isEqualTo(definition.description());
        }
    }

    private Map<String, List<EvaluatorFunctionDefinition>> groupDefinitionsByName() {
        List<EvaluatorFunctionDefinition> definitions = evaluatorFunctionDefinitions.getDefinitions();

        return definitions.stream()
            .collect(Collectors.groupingBy(EvaluatorFunctionDefinition::name));
    }
}
