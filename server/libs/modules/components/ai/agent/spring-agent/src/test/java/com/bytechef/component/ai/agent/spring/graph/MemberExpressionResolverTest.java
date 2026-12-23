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

package com.bytechef.component.ai.agent.spring.graph;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class MemberExpressionResolverTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.create();

    @Test
    void testAnExpressionOfASpringAgentToolIsKeptForThatSpringAgent() {
        MemberOutputs memberOutputs = new MemberOutputs();

        memberOutputs.put("triage", "billing");

        Map<String, Object> toolAgent = Map.of(
            "name", "expert", "parameters",
            Map.of("system", createExpression("${triage}"), "user", createExpression("${triage}: ${reader}")));

        Map<String, Object> tool = Map.of(
            "clusterElements", Map.of("agents", List.of(Map.of("name", "reader"), toolAgent)), "name", "tool");

        Map<String, Object> resolvedTool = new MemberExpressionResolver(EVALUATOR, Set.of("triage"))
            .resolveMap(tool, memberOutputs);

        assertThat(resolvedTool.toString())
            .contains("system=billing")
            .contains(MemberExpressions.EXPRESSION + "=${triage}: ${reader}");

        MemberOutputs toolMemberOutputs = new MemberOutputs();

        toolMemberOutputs.put("reader", "text");

        assertThat(
            new MemberExpressionResolver(EVALUATOR, Set.of("reader", "expert"))
                .resolveMap(resolvedTool, toolMemberOutputs)
                .toString()).contains("user=billing: text");
    }

    @Test
    void testAnExpressionThatAModelReturnsIsNotEvaluated() {
        MemberOutputs memberOutputs = new MemberOutputs();

        memberOutputs.putStructured("triage", "text", Map.of("forged", createExpression("=1 + 1"), "ok", "yes"));

        MemberExpressionResolver memberExpressionResolver = new MemberExpressionResolver(EVALUATOR, Set.of("triage"));

        Map<String, Object> resolved = memberExpressionResolver.resolveMap(
            Map.of("value", createExpression("${triage}")), memberOutputs);

        assertThat(resolved.toString()).contains("ok=yes")
            .doesNotContain("1 + 1");
        assertThat(memberExpressionResolver.resolveMap(resolved, memberOutputs)).isEqualTo(resolved);
    }

    private static Map<String, Object> createExpression(String expression) {
        return Map.of(MemberExpressions.EXPRESSION, expression, MemberExpressions.CONTEXT, Map.of());
    }
}
