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

package com.bytechef.ee.platform.ai.agent.eval.judge;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import io.github.markpollack.judge.Judge;
import io.github.markpollack.judge.JudgeType;
import io.github.markpollack.judge.Judges;
import io.github.markpollack.judge.completion.CompletionEvidence;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * Factory that converts persisted judge configuration (type + configuration map) into agent-judge {@link Judge}
 * instances, wrapped with {@link io.github.markpollack.judge.NamedJudge} for name-based lookups.
 *
 * @author ByteChef
 */
@Component
public class AiAgentJudgeFactory {

    @SuppressWarnings("unchecked")
    public Judge createJudge(
        String name, AiAgentJudgeType type, Map<String, Object> configuration, ChatClient.Builder chatClientBuilder,
        Supplier<CompletionEvidence> evidence) {

        Judge judge = switch (type) {
            case LLM_RULE -> new LlmRuleJudge(
                evidence, name, chatClientBuilder, (String) configuration.get("rule"),
                Boolean.TRUE.equals(configuration.get("truncateLongConversations")));
            case CONTAINS_TEXT -> new ContainsTextJudge(
                evidence, (String) configuration.get("text"),
                AiAgentJudgeConfigurations.getContainsTextMode(configuration));
            case REGEX_MATCH -> new RegexMatchJudge(
                evidence, (String) configuration.get("pattern"),
                AiAgentJudgeConfigurations.getRegexMatchMode(configuration));
            case RESPONSE_LENGTH -> {
                Number maxLengthValue = (Number) configuration.get("maxLength");
                Number minLengthValue = (Number) configuration.get("minLength");

                yield new ResponseLengthJudge(
                    evidence, maxLengthValue != null ? maxLengthValue.intValue() : null,
                    minLengthValue != null ? minLengthValue.intValue() : null);
            }
            case JSON_SCHEMA -> new JsonSchemaJudge(evidence, JsonSchemaJudge.toSchema(configuration.get("schema")));
            case SIMILARITY -> new SimilarityJudge(
                evidence, (String) configuration.get("expectedOutput"),
                ((Number) configuration.get("threshold")).doubleValue(),
                (String) configuration.get("algorithm"));
            case STRING_EQUALS -> new StringEqualsJudge(
                evidence, Objects.requireNonNull(
                    (String) configuration.get("expectedValue"),
                    "STRING_EQUALS judge requires 'expectedValue' in configuration"),
                Boolean.TRUE.equals(configuration.getOrDefault("caseSensitive", true)));
            case TOOL_USAGE -> new ToolUsageJudge(
                evidence, Objects.requireNonNull(
                    (String) configuration.get("toolName"),
                    "TOOL_USAGE judge requires 'toolName' in configuration"),
                (String) configuration.getOrDefault("position", "ANYWHERE"),
                (String) configuration.getOrDefault("comparison", "AT_LEAST"),
                configuration.containsKey("count")
                    ? ((Number) configuration.get("count")).intValue()
                    : 1);
        };

        JudgeType judgeType = (type == AiAgentJudgeType.LLM_RULE) ? JudgeType.LLM_POWERED : JudgeType.DETERMINISTIC;

        return Judges.named(judge, name, type.name(), judgeType);
    }

}
