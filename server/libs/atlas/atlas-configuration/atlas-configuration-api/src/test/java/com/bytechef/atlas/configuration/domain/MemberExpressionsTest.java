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

package com.bytechef.atlas.configuration.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class MemberExpressionsTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.create();
    private static final String TASK_TYPE = "springAgent/v1/run";

    @Test
    void testEvaluateKeepsOnlyTheExpressionsThatReferToAMember() {
        Map<String, Object> parameters = evaluateMemberParameters(
            Map.of(
                "condition", "=triage_1.category == trigger_1.expected",
                "plain", "Hello ${trigger_1.name}",
                "prompt", "${trigger_1.name} wants ${triage_1.category}"),
            Map.of("other_1", "unused", "trigger_1", Map.of("expected", "billing", "name", "Ana")));

        assertThat(parameters).containsEntry("plain", "Hello Ana");
        assertThat(parameters.get("condition")).isEqualTo(
            Map.of(
                MemberExpressions.EXPRESSION, "=triage_1.category == trigger_1.expected",
                MemberExpressions.CONTEXT,
                Map.of("trigger_1", Map.of("expected", "billing", "name", "Ana"))));
        assertThat(MemberExpressions.isMemberExpression(parameters.get("prompt"))).isTrue();
    }

    @Test
    void testEvaluateTwiceKeepsTheMemberExpression() {
        Map<String, ?> task = createTask(Map.of("prompt", "${triage_1.category} ${trigger_1}"));

        Map<String, ?> evaluatedOnce = MemberExpressions.evaluate(
            TASK_TYPE, task, Map.of("trigger_1", "first"), EVALUATOR);
        Map<String, ?> evaluatedTwice = MemberExpressions.evaluate(
            TASK_TYPE, evaluatedOnce, Map.of("trigger_1", "second"), EVALUATOR);

        assertThat(evaluatedTwice).isEqualTo(evaluatedOnce);
    }

    @Test
    void testKeepLetsTextReadTheOutputOfAMember() {
        Map<String, Object> parameters = keepMemberParameters(
            Map.of(
                "prompt", "Reply about ${triage_1.items[0]['first name']}", "other", "${currency}", "attempts", 2,
                "transitions", List.of(Map.of("condition", "=triage_1.category == 'billing'", "to", "billing"))));

        assertThat(parameters).containsEntry("other", "${currency}")
            .containsEntry("attempts", 2)
            .containsEntry(
                "prompt",
                Map.of(
                    MemberExpressions.EXPRESSION, "Reply about ${triage_1.items[0]['first name']}",
                    MemberExpressions.CONTEXT, Map.of()))
            .containsEntry(
                "transitions",
                List.of(
                    Map.of(
                        "condition",
                        Map.of(
                            MemberExpressions.EXPRESSION, "=triage_1.category == 'billing'",
                            MemberExpressions.CONTEXT, Map.of()),
                        "to", "billing")));
    }

    @Test
    void testKeepDoesNotMakeAFormulaOfTextFromOutside() {
        Map<String, Object> texts = Map.of(
            "formula", "=config('secret') + triage_1", "call", "${config('secret')} ${triage_1}", "nested",
            "${triage_1[config('secret')]}");

        assertThat(keepMemberParameters(texts)).isEqualTo(texts);

        Map<String, Object> parameters = keepMemberParameters(
            Map.of(
                "body",
                Map.of(MemberExpressions.EXPRESSION, "=config('secret')", MemberExpressions.CONTEXT, Map.of())));

        assertThat(MemberExpressions.isMemberExpression(parameters.get("body"))).isFalse();
    }

    @Test
    void testKeepReadsAConditionOnlyInAGroup() {
        Map<String, ?> tool = Map.of(
            "name", "tool_1", "type", "database/v1/query", "parameters", Map.of("condition", "=triage_1"));
        Map<String, ?> member = Map.of(
            "name", "triage_1", "type", "springAgent/v1/agent", "clusterElements", Map.of("tools", List.of(tool)));
        Map<String, ?> extensions = Map.of("clusterElements", Map.of("agents", List.of(member)));

        assertThat(MemberExpressions.keep(TASK_TYPE, extensions)).isEqualTo(extensions);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> keepMemberParameters(Map<String, ?> parameters) {
        Map<String, ?> member = Map.of("name", "triage_1", "type", "springAgent/v1/agent", "parameters", parameters);

        Map<String, ?> extensions = MemberExpressions.keep(
            TASK_TYPE, Map.of("clusterElements", Map.of("agents", List.of(member))));

        Map<String, List<Map<String, Object>>> clusterElements =
            (Map<String, List<Map<String, Object>>>) extensions.get("clusterElements");

        List<Map<String, Object>> agents = clusterElements.get("agents");

        return (Map<String, Object>) agents.getFirst()
            .get("parameters");
    }

    @Test
    void testEvaluateDropsAMemberExpressionThatComesFromTheContext() {
        Map<String, Object> parameters = evaluateMemberParameters(
            Map.of("body", "${trigger_1}"),
            Map.of(
                "trigger_1",
                Map.of(MemberExpressions.EXPRESSION, "=config('secret')", MemberExpressions.CONTEXT, Map.of())));

        assertThat(MemberExpressions.isMemberExpression(parameters.get("body"))).isFalse();
    }

    @Test
    void testEvaluateLeavesOtherTasksAlone() {
        Map<String, ?> evaluated = MemberExpressions.evaluate(
            "aiAgent/v1/chat", createTask(Map.of("prompt", "${triage_1.category}")), Map.of("triage_1", Map.of(
                "category", "billing")),
            EVALUATOR);

        assertThat(getMemberParameters(evaluated)).containsEntry("prompt", "billing");
    }

    @Test
    void testEvaluateKeepsTheExpressionsOfASpringAgentThatIsATool() {
        Map<String, Object> toolAgent = Map.of(
            "name", "expert_1", "parameters", Map.of("prompt", "${reader_1} for ${trigger_1}"), "type",
            "springAgent/v1/agent");

        Map<String, Object> tool = Map.of(
            "clusterElements",
            Map.of("agents", List.of(Map.of("name", "reader_1", "type", "springAgent/v1/agent"), toolAgent)), "name",
            "springAgent_1", "type", "springAgent/v1/springAgent");

        Map<String, Object> evaluated = MemberExpressions.evaluate(
            "aiAgent/v1/chat",
            Map.of(
                "clusterElements", Map.of("tools", List.of(tool)), "parameters", Map.of("userPrompt", "x${reader_1}")),
            Map.of("trigger_1", "Ana"), EVALUATOR);

        assertThat(evaluated.toString())
            .contains(MemberExpressions.EXPRESSION + "=${reader_1} for ${trigger_1}")
            .contains(MemberExpressions.CONTEXT + "={trigger_1=Ana}");
        assertThat(MemberExpressions.isMemberExpression(((Map<?, ?>) evaluated.get("parameters")).get("userPrompt")))
            .isFalse();
    }

    @Test
    void testGetMemberNamesIncludesNestedMembers() {
        assertThat(MemberExpressions.getMemberNames(createTask(Map.of()))).containsExactlyInAnyOrder(
            "sequence_1", "triage_1");
    }

    @Test
    void testIsReferenced() {
        assertThat(MemberExpressions.isReferenced("${triage_1.category}", "triage_1")).isTrue();
        assertThat(MemberExpressions.isReferenced("=size(triage_1) > 1", "triage_1")).isTrue();
        assertThat(MemberExpressions.isReferenced("triage_1 is a name", "triage_1")).isFalse();
        assertThat(MemberExpressions.isReferenced("${triage_10}", "triage_1")).isFalse();
        assertThat(MemberExpressions.isReferenced("${trigger_1.triage_1}", "triage_1")).isFalse();
        assertThat(MemberExpressions.isReferenced("=literal:${triage_1}", "triage_1")).isFalse();
    }

    private static Map<String, Object> evaluateMemberParameters(
        Map<String, ?> memberParameters, Map<String, ?> context) {

        return getMemberParameters(
            MemberExpressions.evaluate(TASK_TYPE, createTask(memberParameters), context, EVALUATOR));
    }

    private static Map<String, ?> createTask(Map<String, ?> memberParameters) {
        Map<String, ?> triage = Map.of(
            "name", "triage_1", "type", "springAgent/v1/agent", "parameters", memberParameters);
        Map<String, ?> sequence = Map.of(
            "name", "sequence_1", "type", "springAgent/v1/sequence", "clusterElements",
            Map.of("agents", List.of(triage)));

        return Map.of("name", "springAgent_1", "clusterElements", Map.of("agents", List.of(sequence)));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getMemberParameters(Map<String, ?> task) {
        Map<String, ?> sequence = getFirstMember(task);
        Map<String, ?> triage = getFirstMember(sequence);

        return (Map<String, Object>) triage.get("parameters");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> getFirstMember(Map<String, ?> container) {
        Map<String, List<Map<String, ?>>> clusterElements =
            (Map<String, List<Map<String, ?>>>) container.get("clusterElements");

        List<Map<String, ?>> members = clusterElements.get("agents");

        return members.getFirst();
    }
}
