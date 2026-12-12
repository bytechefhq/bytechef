/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.judge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentJudgeConfigurationsTest {

    @Test
    void testContainsTextDefaultsToMustContain() {
        assertThat(toConfiguration(AiAgentJudgeType.CONTAINS_TEXT, Map.of("text", "refund")))
            .containsOnly(entry("text", "refund"), entry("mode", "MUST_CONTAIN"), entry("mustNotContain", false));
    }

    @Test
    void testContainsTextAcceptsTheNegatedFlagOfTheDialog() {
        assertThat(
            toConfiguration(AiAgentJudgeType.CONTAINS_TEXT, Map.of("text", "refund", "mustNotContain", true)))
                .containsEntry("mode", "MUST_NOT_CONTAIN")
                .containsEntry("mustNotContain", true);
    }

    @Test
    void testRegexMatchSetsBothTheModeAndTheNegatedFlag() {
        assertThat(
            toConfiguration(AiAgentJudgeType.REGEX_MATCH, Map.of("pattern", "\\d+", "mode", "MUST_NOT_MATCH")))
                .containsOnly(
                    entry("pattern", "\\d+"), entry("mode", "MUST_NOT_MATCH"), entry("mustNotMatch", true));
    }

    @Test
    void testRegexMatchRejectsAnInvalidPattern() {
        assertRejected(AiAgentJudgeType.REGEX_MATCH, Map.of("pattern", "("), "not a valid regular expression");
    }

    @Test
    void testUnknownModeIsRejected() {
        assertRejected(
            AiAgentJudgeType.CONTAINS_TEXT, Map.of("text", "refund", "mode", "CONTAINS"), "'mode' must be one of");
    }

    @Test
    void testResponseLengthNeedsAtLeastOneOrderedLimit() {
        assertThat(toConfiguration(AiAgentJudgeType.RESPONSE_LENGTH, Map.of("maxLength", 200)))
            .containsOnly(entry("maxLength", 200));

        assertRejected(AiAgentJudgeType.RESPONSE_LENGTH, Map.of(), "'minLength', 'maxLength' or both");
        assertRejected(
            AiAgentJudgeType.RESPONSE_LENGTH, Map.of("minLength", 20, "maxLength", 10), "must not be greater");
    }

    @Test
    void testJsonSchemaNeedsAnObject() {
        Map<String, Object> schema = Map.of("type", "object", "required", List.of("id"));

        assertThat(toConfiguration(AiAgentJudgeType.JSON_SCHEMA, Map.of("schema", schema)))
            .containsOnly(entry("schema", schema));

        assertRejected(AiAgentJudgeType.JSON_SCHEMA, Map.of("schema", "{}"), "a JSON object");
    }

    @Test
    void testSimilarityDefaultsAndLeavesOutAMissingExpectedOutput() {
        assertThat(toConfiguration(AiAgentJudgeType.SIMILARITY, Map.of()))
            .containsOnly(entry("threshold", 0.8), entry("algorithm", "COSINE"));

        assertRejected(AiAgentJudgeType.SIMILARITY, Map.of("threshold", 2), "between 0 and 1");
    }

    @Test
    void testStringEqualsIsCaseSensitiveByDefault() {
        assertThat(toConfiguration(AiAgentJudgeType.STRING_EQUALS, Map.of("expectedValue", "SPAM")))
            .containsOnly(entry("expectedValue", "SPAM"), entry("caseSensitive", true));
    }

    @Test
    void testToolUsageDefaults() {
        assertThat(toConfiguration(AiAgentJudgeType.TOOL_USAGE, Map.of("toolName", "GMAIL_SEND_EMAIL")))
            .containsOnly(
                entry("toolName", "GMAIL_SEND_EMAIL"), entry("position", "ANYWHERE"), entry("comparison", "AT_LEAST"),
                entry("count", 1));
    }

    @Test
    void testLlmRuleNeedsARule() {
        assertRejected(AiAgentJudgeType.LLM_RULE, Map.of("rule", " "), "needs 'rule'");
    }

    @Test
    void testLlmRuleRejectsANewConnection() {
        assertRejected(
            AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is polite", "connectionId", 7), "'connectionId' cannot be set");
    }

    @Test
    void testLlmRuleKeepsTheExistingModel() {
        Map<String, Object> existingConfiguration = Map.of(
            "rule", "Is polite", "componentName", "openAi", "componentVersion", 1, "connectionId", 7, "model", "gpt");

        assertThat(
            AiAgentJudgeConfigurations.toConfiguration(
                AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is short", "connectionId", 7), existingConfiguration))
                    .containsOnly(
                        entry("rule", "Is short"), entry("componentName", "openAi"), entry("componentVersion", 1),
                        entry("connectionId", 7), entry("model", "gpt"));
    }

    @Test
    void testLlmRuleTakesTheModelFromTheJudgeDialog() {
        Map<String, Object> existingConfiguration = Map.of(
            "rule", "Is polite", "componentName", "openAi", "componentVersion", 1, "connectionId", 7, "model", "gpt");

        Map<String, Object> configuration = AiAgentJudgeConfigurations.toConfiguration(
            AiAgentJudgeType.LLM_RULE,
            Map.of("rule", "Is short", "componentName", "anthropic", "connectionId", 8, "model", "claude"),
            existingConfiguration, true);

        assertThat(configuration).containsOnly(
            entry("rule", "Is short"), entry("componentName", "anthropic"), entry("connectionId", 8),
            entry("model", "claude"));
    }

    @Test
    void testLlmRuleDropsTheModelTheJudgeDialogCleared() {
        Map<String, Object> configuration = AiAgentJudgeConfigurations.toConfiguration(
            AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is short"),
            Map.of("rule", "Is polite", "componentName", "openAi", "model", "gpt"), true);

        assertThat(configuration).containsOnly(entry("rule", "Is short"));
    }

    private static void assertRejected(AiAgentJudgeType type, Map<String, ?> configuration, String message) {
        assertThatThrownBy(() -> toConfiguration(type, configuration))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    private static Map<String, Object> toConfiguration(AiAgentJudgeType type, Map<String, ?> configuration) {
        return AiAgentJudgeConfigurations.toConfiguration(type, configuration, Map.of());
    }
}
