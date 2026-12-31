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

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.tool.FromAi;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentToolInputUtilsTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.builder()
        .methodExecutor("fromAi", new FromAi())
        .build();

    @Test
    void testRequiredInputsWithoutValueAreFilledByTheModelForAToolWithoutDecisions() {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("firstNumber", null);
        parameters.put("second", "");

        assertThat(
            fillUnsetInputs(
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
            fillUnsetInputs(
                Map.of("channel", "#general"), List.of("text", "thread"), string("channel").required(true),
                string("text").required(true), string("thread"), string("emoji").required(true)))
                    .isEqualTo(
                        Map.of(
                            "channel", "#general",
                            "text", "=fromAi('text', 'STRING', {'description': 'Text', 'required': true})",
                            "thread", "=fromAi('thread', 'STRING', {'description': 'Thread', 'required': false})"));
    }

    @Test
    void testInputsThatNeedNoDecisionUseTheirDefaultOrAreFilledByTheModel() {
        assertThat(
            fillUnsetInputs(
                Map.of(), List.of(), string("unit").defaultValue("C")
                    .required(true),
                string("postAt").displayCondition("scheduled == true")
                    .required(true)))
                        .isEqualTo(
                            Map.of(
                                "unit", "C", "postAt",
                                "=fromAi('postAt', 'STRING', {'description': 'PostAt', 'required': false})"));
    }

    @Test
    void testTheModelDoesNotPickWhatTheToolRuns() {
        assertThat(
            fillUnsetInputs(
                Map.of(), List.of("toolName"), string("toolName").required(true),
                string("workflowUuid").required(true)))
                    .isEmpty();
    }

    @Test
    void testFixedAndOptionalInputsAreLeftAsTheyAre() {
        Map<String, Object> parameters = Map.of("channel", "#general", "text", "=fromAi('body')");

        assertThat(
            fillUnsetInputs(
                parameters, null, string("channel").required(true), string("text").required(true), string("thread")))
                    .isEqualTo(parameters);
    }

    @Test
    void testExpressionCarriesDescriptionDefaultValueAndOptions() {
        assertThat(
            fillUnsetInputs(
                Map.of(), List.of("unit"),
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
            fillUnsetInputs(
                Map.of(), null, string("q").label("Query")
                    .required(true)))
                        .containsEntry(
                            "q", "=fromAi('q', 'STRING', {'description': 'Query', 'required': true})");
    }

    @Test
    void testConditionalInputIsNotRequiredFromTheModel() {
        assertThat(
            fillUnsetInputs(
                Map.of(), null, string("postAt").displayCondition("scheduled == true")
                    .required(true)))
                        .containsEntry("postAt",
                            "=fromAi('postAt', 'STRING', {'description': 'PostAt', 'required': false})");
    }

    @Test
    void testInputsTheModelCannotFillAreSkipped() {
        assertThat(
            fillUnsetInputs(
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
            string("workflowUuid").required(true), string("agentUrl").expressionEnabled(false)
                .required(true),
            fileEntry("attachment").required(true));

        assertThat(AiAgentToolInputUtils.getInputsToDecide(properties))
            .extracting(Property::getName)
            .containsExactly("channel", "text", "workflowUuid", "agentUrl");
        assertThat(AiAgentToolInputUtils.getUndecidedInputNames(Map.of("channel", "#general"), null, properties))
            .containsExactly("text", "workflowUuid", "agentUrl");
        assertThat(
            AiAgentToolInputUtils.getUndecidedInputNames(Map.of("channel", "#general"), List.of("text"), properties))
                .containsExactly("workflowUuid", "agentUrl");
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
        fixedInputs.put("format", "=fromAi('format', 'STRING')");

        assertThat(
            AiAgentToolInputUtils.getFixedAndModelFilledInputNames(
                fixedInputs, List.of("text", "thread", "postAt", "format")))
                    .containsExactly("text");
    }

    @Test
    void testGeneratedExpressionsAreReadByTheEvaluator() {
        Map<String, Object> inputs = fillUnsetInputs(
            Map.of(), List.of("unit", "text", "recipients", "lines", "amount"),
            string("unit").description("The user's unit")
                .defaultValue("C")
                .options(option("Celsius", "C"), option("Fahrenheit", "F")),
            string("text").description("First line.\nCall client.send(text) on a new Message(text) or T(x) of ${it}."),
            array("recipients").items(string()),
            array("lines").items(object().properties(string("sku"))), integer("amount").defaultValue(5));

        Map<String, Object> results = EVALUATOR.evaluate(inputs, Map.of());

        assertThat(results.get("unit")).isEqualTo(
            new FromAiResult("unit", "STRING", "The user's unit", "C", List.of("C", "F"), false));
        assertThat(results.get("text")).isInstanceOfSatisfying(
            FromAiResult.class,
            fromAiResult -> assertThat(fromAiResult.description()).startsWith("First line. Call client.send text"));
        assertThat(results.get("recipients")).isInstanceOfSatisfying(
            FromAiResult.class, fromAiResult -> assertThat(fromAiResult.itemType()).isEqualTo("STRING"));
        assertThat(results.get("lines")).isInstanceOfSatisfying(
            FromAiResult.class, fromAiResult -> assertThat(fromAiResult.itemType()).isEqualTo("OBJECT"));
        assertThat(results.get("amount")).isInstanceOfSatisfying(
            FromAiResult.class, fromAiResult -> assertThat(fromAiResult.defaultValue()).isEqualTo("5"));
    }

    @Test
    void testASubAgentMessageExpressionIsReadByTheEvaluator() {
        Map<String, Object> results = EVALUATOR.evaluate(
            Map.of("message", AiAgentConstants.MESSAGE_FROM_AI_EXPRESSION), Map.of());

        assertThat(results.get("message")).isInstanceOfSatisfying(
            FromAiResult.class, fromAiResult -> assertThat(fromAiResult.type()).isEqualTo("STRING"));
    }

    @Test
    void testADefaultTheEvaluatorWouldRefuseIsLeftOutOfTheExpression() {
        String script = "function perform(input, context) {\n    return null;\n}";

        assertThat(fillUnsetInputs(Map.of(), List.of("script"), string("script").defaultValue(script)))
            .containsEntry("script", "=fromAi('script', 'STRING', {'description': 'Script', 'required': false})");
        assertThat(
            fillUnsetInputs(
                Map.of(), null, string("script").defaultValue(script)
                    .required(true)))
                        .containsEntry("script", script);
    }

    @Test
    void testTheModelCannotFillInputsThatTakeNoExpressionOrListFiles() {
        List<Property> properties = toProperties(
            string("agentUrl").expressionEnabled(false), array("images").items(fileEntry()), array("ids"),
            array("labels").items(string()));

        assertThat(AiAgentToolInputUtils.getModelFillableInputNames(properties)).containsExactly("ids", "labels");
    }

    @Test
    void testModelFilledInputNamesAreTheOnesWithAnExpression() {
        assertThat(
            AiAgentToolInputUtils.getModelFilledInputNames(
                Map.of("text", "=fromAi('text', 'STRING')", "channel", "#general", "thread", "=channel")))
                    .containsExactly("text");
    }

    @Test
    void testCallerIsOnlyAWholeValue() {
        assertThat(
            AiAgentToolInputUtils.hasInvalidCallerValue(
                Map.of("filter", Map.of("owners", List.of("${__caller.login}")), "id", "${__caller.id}", "limit", 5)))
                    .isFalse();
        assertThat(AiAgentToolInputUtils.hasInvalidCallerValue(null)).isFalse();
        assertThat(AiAgentToolInputUtils.containsCaller(Map.of("filter", List.of(Map.of("a", "${__caller.id}")))))
            .isTrue();
        assertThat(AiAgentToolInputUtils.containsCaller(Map.of("filter", "${trigger_1.id}"))).isFalse();

        for (String value : List.of(
            "owner = ${__caller.login}", "${__caller.name}", "${__caller}", "=__caller.login",
            "=fromAi('owner', 'STRING', {'defaultValue': '${__caller.login}'})")) {

            assertThat(AiAgentToolInputUtils.hasInvalidCallerValue(Map.of("filter", List.of(value)))).as(value)
                .isTrue();
        }

        assertThat(AiAgentToolInputUtils.hasInvalidCallerValue(Map.of("${__caller.id}", "a"))).isTrue();
    }

    private static Map<String, Object> fillUnsetInputs(
        Map<String, ?> parameters, List<String> modelFilledInputs,
        com.bytechef.component.definition.Property... properties) {

        return AiAgentToolInputUtils.fillUnsetInputs(parameters, toProperties(properties), modelFilledInputs);
    }

    private static List<Property> toProperties(com.bytechef.component.definition.Property... properties) {
        return Arrays.stream(properties)
            .<Property>map(Property::toProperty)
            .toList();
    }
}
