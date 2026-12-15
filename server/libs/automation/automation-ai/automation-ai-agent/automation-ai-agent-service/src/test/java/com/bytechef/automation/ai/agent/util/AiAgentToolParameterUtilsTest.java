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

package com.bytechef.automation.ai.agent.util;

import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.component.domain.Property;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiAgentToolParameterUtilsTest {

    @Test
    void testRequiredInputsWithoutValueAreSuppliedByTheModel() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("firstNumber", null);
        parameters.put("second", "");

        assertThat(
            addModelSuppliedInputs(parameters, number("firstNumber").required(true), integer("second").required(true)))
                .isEqualTo(
                    Map.of(
                        "firstNumber",
                        "=fromAi('firstNumber', 'NUMBER', {'description': 'FirstNumber', 'required': true})",
                        "second", "=fromAi('second', 'INTEGER', {'description': 'Second', 'required': true})"));
    }

    @Test
    void testTheModelDoesNotPickWhatTheToolRuns() {
        assertThat(
            addModelSuppliedInputs(
                Map.of(), string("toolName").required(true), string("workflowUuid").required(true)))
                    .isEmpty();
    }

    @Test
    void testFixedAndOptionalInputsAreLeftAsTheyAre() {
        Map<String, Object> parameters = Map.of("channel", "#general", "text", "=fromAi('body')");

        assertThat(
            addModelSuppliedInputs(
                parameters, string("channel").required(true), string("text").required(true), string("thread")))
                    .isEqualTo(parameters);
    }

    @Test
    void testExpressionCarriesDescriptionDefaultValueAndOptions() {
        assertThat(
            addModelSuppliedInputs(
                Map.of(),
                string("unit").description("The user's unit")
                    .defaultValue("C")
                    .options(option("Celsius", "C"), option("Fahrenheit", "F"))
                    .required(true)))
                        .containsEntry(
                            "unit",
                            "=fromAi('unit', 'STRING', {'description': 'The user''s unit', 'defaultValue': 'C', " +
                                "'options': {'C', 'F'}, 'required': true})");
    }

    @Test
    void testLabelDescribesAnInputWithoutDescription() {
        assertThat(
            addModelSuppliedInputs(
                Map.of(), string("q").label("Query")
                    .required(true)))
                        .containsEntry(
                            "q", "=fromAi('q', 'STRING', {'description': 'Query', 'required': true})");
    }

    @Test
    void testConditionalInputIsNotRequiredFromTheModel() {
        assertThat(
            addModelSuppliedInputs(
                Map.of(), string("postAt").displayCondition("scheduled == true")
                    .required(true)))
                        .containsEntry("postAt",
                            "=fromAi('postAt', 'STRING', {'description': 'PostAt', 'required': false})");
    }

    @Test
    void testInputsTheModelCannotSupplyAreSkipped() {
        assertThat(
            addModelSuppliedInputs(
                Map.of(), fileEntry("attachment").required(true),
                string("secret").hidden(true)
                    .required(true)))
                        .isEmpty();
    }

    private static Map<String, Object> addModelSuppliedInputs(
        Map<String, ?> parameters, com.bytechef.component.definition.Property... properties) {

        List<Property> toolProperties = Arrays.stream(properties)
            .<Property>map(Property::toProperty)
            .toList();

        return AiAgentToolParameterUtils.addModelSuppliedInputs(parameters, toolProperties);
    }
}
