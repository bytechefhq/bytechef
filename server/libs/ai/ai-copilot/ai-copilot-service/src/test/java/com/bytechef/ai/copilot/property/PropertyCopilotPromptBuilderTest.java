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

package com.bytechef.ai.copilot.property;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PropertyCopilotPromptBuilderTest {

    private final PropertyCopilotPromptBuilder promptBuilder = new PropertyCopilotPromptBuilder();

    @Test
    void testBuildTextModeStringDynamicIncludesPromptAndOutputsAndPillInstruction() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "greet the customer by first name", PropertyCopilotMode.TEXT, "wf1", "node2", "message", "STRING", true,
            0, null);

        String prompt = promptBuilder.build(request, "trigger_1: {\"firstName\":\"Ada\"}\n", "");

        assertThat(prompt).contains("greet the customer by first name");
        assertThat(prompt).contains("trigger_1");
        assertThat(prompt).contains("${");
        assertThat(prompt).contains("data pill");
        assertThat(prompt).contains("Only if no available output matches");
        assertThat(prompt).doesNotContain("function");
    }

    @Test
    void testBuildTextModeNonStringReturnsConstantOnly() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "the maximum retry count", PropertyCopilotMode.TEXT, "wf1", "node2", "maxRetries", "INTEGER", true, 0,
            null);

        String prompt = promptBuilder.build(request, "trigger_1: {\"firstName\":\"Ada\"}\n", "");

        assertThat(prompt).contains("the maximum retry count");
        assertThat(prompt).contains("constant literal value");
        assertThat(prompt).contains("Do not reference previous step outputs");
        assertThat(prompt).doesNotContain("Only if no available output matches");
    }

    @Test
    void testBuildTextModeDynamicFalseReturnsConstantOnly() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "greet the customer by first name", PropertyCopilotMode.TEXT, "wf1", "node2", "message", "STRING", false,
            0, null);

        String prompt = promptBuilder.build(request, "trigger_1: {\"firstName\":\"Ada\"}\n", "");

        assertThat(prompt).contains("greet the customer by first name");
        assertThat(prompt).contains("constant literal value");
        assertThat(prompt).contains("Do not reference previous step outputs");
        assertThat(prompt).doesNotContain("Only if no available output matches");
    }

    @Test
    void testBuildFormulaModeIncludesFunctionCatalogAndFormulaInstruction() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "uppercase the city", PropertyCopilotMode.FORMULA, "wf1", "node2", "city", "STRING", true, 0, null);

        String prompt = promptBuilder.build(
            request, "trigger_1: {\"city\":\"paris\"}\n", "- upperCase(value): converts to upper case\n");

        assertThat(prompt).contains("uppercase the city");
        assertThat(prompt).contains("upperCase");
        assertThat(prompt).contains("=");
        assertThat(prompt).contains("trigger_1");
    }

    @Test
    void testBuildWithoutCurrentValueOmitsTheCurrentValueSection() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "greet", PropertyCopilotMode.TEXT, "wf1", "n1", "greeting", "STRING", true, 0, null);

        String prompt = promptBuilder.build(request, "", "");

        assertThat(prompt).doesNotContain("Current value of the target property");
    }

    @Test
    void testBuildExplanationForAValidFormulaAsksWhatItComputes() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "", PropertyCopilotMode.FORMULA, "wf1", "n1", "total", "NUMBER", true, 0, "=${trigger_1.total} * 1.2");

        String prompt = promptBuilder.buildExplanation(request, "trigger_1: {\"total\":10}\n", "- round: rounds\n",
            null);

        assertThat(prompt).contains("Target property: total (type NUMBER)")
            .contains("Formula:\n=${trigger_1.total} * 1.2")
            .contains("trigger_1: {\"total\":10}")
            .contains("- round: rounds")
            .contains("explain what the formula computes")
            .doesNotContain("fails with");
    }

    @Test
    void testBuildExplanationForABrokenFormulaIncludesTheError() {
        PropertyCopilotRequest request = new PropertyCopilotRequest(
            "", PropertyCopilotMode.FORMULA, "wf1", "n1", "total", null, true, 0, "=${trigger_1.total} *");

        String prompt = promptBuilder.buildExplanation(request, "", "", "Unexpected end of expression");

        assertThat(prompt).contains("Target property: total\n")
            .contains("fails with: Unexpected end of expression")
            .contains("why it fails, and how to fix it");
    }
}
