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
class AiAgentToolInputUtilsTest {

    @Test
    void testRequiredInputsWithoutValueAreFilledByTheModelForAToolWithoutDecisions() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("firstNumber", null);
        parameters.put("second", "");

        assertThat(
            addModelFilledInputs(
                parameters, null, number("firstNumber").required(true), integer("second").required(true)))
                    .isEqualTo(
                        Map.of(
                            "firstNumber",
                            "=fromAi('firstNumber', 'NUMBER', {'description': 'FirstNumber', 'required': true})",
                            "second", "=fromAi('second', 'INTEGER', {'description': 'Second', 'required': true})"));
    }

    @Test
    void testOnlyTheListedInputsAreFilledByTheModelForAToolWithDecisions() {
        assertThat(
            addModelFilledInputs(
                Map.of("channel", "#general"), List.of("text", "thread"), string("channel").required(true),
                string("text").required(true), string("thread"), string("emoji").required(true)))
                    .isEqualTo(
                        Map.of(
                            "channel", "#general",
                            "text", "=fromAi('text', 'STRING', {'description': 'Text', 'required': true})",
                            "thread", "=fromAi('thread', 'STRING', {'description': 'Thread', 'required': false})"));
    }

    @Test
    void testInputsThatNeedNoDecisionAreStillFilledForAToolWithDecisions() {
        assertThat(
            addModelFilledInputs(
                Map.of(), List.of(), string("unit").defaultValue("C")
                    .required(true),
                string("postAt").displayCondition("scheduled == true")
                    .required(true)))
                        .containsOnlyKeys("unit", "postAt");
    }

    @Test
    void testTheModelDoesNotPickWhatTheToolRuns() {
        assertThat(
            addModelFilledInputs(
                Map.of(), List.of("toolName"), string("toolName").required(true),
                string("workflowUuid").required(true)))
                    .isEmpty();
    }

    @Test
    void testFixedAndOptionalInputsAreLeftAsTheyAre() {
        Map<String, Object> parameters = Map.of("channel", "#general", "text", "=fromAi('body')");

        assertThat(
            addModelFilledInputs(
                parameters, null, string("channel").required(true), string("text").required(true), string("thread")))
                    .isEqualTo(parameters);
    }

    @Test
    void testExpressionCarriesDescriptionDefaultValueAndOptions() {
        assertThat(
            addModelFilledInputs(
                Map.of(), null,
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
            addModelFilledInputs(
                Map.of(), null, string("q").label("Query")
                    .required(true)))
                        .containsEntry(
                            "q", "=fromAi('q', 'STRING', {'description': 'Query', 'required': true})");
    }

    @Test
    void testConditionalInputIsNotRequiredFromTheModel() {
        assertThat(
            addModelFilledInputs(
                Map.of(), null, string("postAt").displayCondition("scheduled == true")
                    .required(true)))
                        .containsEntry("postAt",
                            "=fromAi('postAt', 'STRING', {'description': 'PostAt', 'required': false})");
    }

    @Test
    void testInputsTheModelCannotFillAreSkipped() {
        assertThat(
            addModelFilledInputs(
                Map.of(), List.of("attachment", "secret"), fileEntry("attachment").required(true),
                string("secret").hidden(true)
                    .required(true)))
                        .isEmpty();
    }

    @Test
    void testRequiredInputsWithoutDefaultConditionOrValueNeedADecision() {
        List<Property> properties = toProperties(
            string("channel").required(true), string("text").required(true), string("thread"),
            string("unit").defaultValue("C")
                .required(true),
            string("postAt").displayCondition("scheduled == true")
                .required(true),
            string("format").advancedOption(true)
                .required(true),
            string("workflowUuid").required(true), fileEntry("attachment").required(true));

        assertThat(AiAgentToolInputUtils.getInputsToDecide(properties))
            .extracting(Property::getName)
            .containsExactly("channel", "text");
        assertThat(AiAgentToolInputUtils.getUndecidedInputNames(Map.of("channel", "#general"), null, properties))
            .containsExactly("text");
        assertThat(
            AiAgentToolInputUtils.getUndecidedInputNames(Map.of("channel", "#general"), List.of("text"), properties))
                .isEmpty();
        assertThat(AiAgentToolInputUtils.getModelFillableInputNames(properties))
            .containsExactly("channel", "text", "thread", "unit", "postAt", "format");
    }

    @Test
    void testAnInputWithAFixedValueCannotAlsoBeFilledByTheModel() {
        Map<String, Object> fixedInputs = new HashMap<>();

        fixedInputs.put("channel", "#general");
        fixedInputs.put("text", "Hello");
        fixedInputs.put("thread", "");
        fixedInputs.put("postAt", null);

        assertThat(
            AiAgentToolInputUtils.getFixedAndModelFilledInputNames(
                fixedInputs, List.of("text", "thread", "postAt", "format")))
                    .containsExactly("text");
    }

    private static Map<String, Object> addModelFilledInputs(
        Map<String, ?> parameters, List<String> modelFilledInputs,
        com.bytechef.component.definition.Property... properties) {

        return AiAgentToolInputUtils.addModelFilledInputs(parameters, toProperties(properties), modelFilledInputs);
    }

    private static List<Property> toProperties(com.bytechef.component.definition.Property... properties) {
        return Arrays.stream(properties)
            .<Property>map(Property::toProperty)
            .toList();
    }
}
