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

package com.bytechef.platform.workflow.validator;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SpringAgentValidatorTest {

    private static final String AGENTS = agent("a", "") + ", " + agent("b", "");

    private StringBuilder errors;
    private StringBuilder warnings;

    @BeforeEach
    void beforeEach() {
        errors = new StringBuilder();
        warnings = new StringBuilder();
    }

    @Test
    void testAcceptsRoutesToTheAgentsOfTheGroup() {
        validate(
            group(
                "graph_1", "graph",
                "'startNode': 'b', 'transitions': [{'from': 'b', 'to': 'a'}, {'from': 'a', 'to': 'b'}]", AGENTS),
            group("route", "conditional", "'branches': [{'condition': '=true', 'to': 'c'}]", agent("c", "")));

        assertThat(errors).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void testNamesARouteToAnAgentOfAnotherGroup() {
        validate(
            agent("outside", ""),
            group(
                "graph_1", "graph",
                "'startNode': 'x', 'transitions': [{'from': 'a', 'to': 'b'}, {'from': 'y', 'to': 'outside'}]", AGENTS),
            group("route", "conditional", "'branches': [{'to': 'a'}, {'to': 'c'}]", agent("c", "")));

        assertThat(errors.toString()
            .lines()).containsExactly(
                "[graph_1] 'startNode' names 'x', which is not one of its own agents: a, b",
                "[graph_1] 'transitions[1].from' names 'y', which is not one of its own agents: a, b",
                "[graph_1] 'transitions[1].to' names 'outside', which is not one of its own agents: a, b",
                "[route] 'branches[0].to' names 'a', which is not one of its own agents: c");
    }

    @Test
    void testDoesNotWarnWhenTheFirstAgentIsAnExpression() {
        validate(group("graph_1", "graph", "'startNode': '${trigger_1.agent}'", AGENTS));

        assertThat(errors).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void testWarnsAboutAnAgentThatNeverRuns() {
        validate(
            group("graph_1", "graph", "", AGENTS),
            group("route", "conditional", "'branches': [{'to': 'd'}]", agent("c", "") + ", " + agent("d", "")));

        assertThat(errors).isEmpty();
        assertThat(warnings.toString()
            .lines()).containsExactly(
                "[graph_1] no transition leads to 'b', so it never runs",
                "[route] no branch leads to 'c', so it never runs");
    }

    @Test
    void testDoesNotCheckATargetThatIsAnExpression() {
        validate(
            group("graph_1", "graph", "'transitions': [{'from': 'a', 'to': '=a.next'}]", AGENTS),
            group("route", "conditional", "'branches': [{'to': '${a.next}'}]", agent("c", "")));

        assertThat(errors).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void testWarnsAboutAGroupWithoutAgents() {
        validate(group("loop_1", "loop", "", ""));

        assertThat(warnings.toString()
            .lines()).containsExactly("[loop_1] It holds no agents, so the run fails. Add an agent.");
    }

    @Test
    void testRefusesAnApprovalWhereTheFirstResultIsUsed() {
        String gate = "{'name': 'gate_1', 'type': 'aiAgentUtils/v1/approvalToolGate'}";

        validate(group("parallel_1", "parallel", "'selection': 'ALL'", agent("a", gate)));

        assertThat(errors).isEmpty();

        validate(
            group(
                "parallel_1", "parallel", "'selection': 'FIRST'",
                group("sequence_1", "sequence", "", agent("a", gate))));

        assertThat(errors.toString()).startsWith("[gate_1] An agent cannot pause for an approval or a question when");
    }

    @Test
    void testRefusesAQuestionWhereTheFirstResultIsUsed() {
        validate(
            group(
                "parallel_1", "parallel", "'selection': 'FIRST'",
                agent("a", "{'name': 'ask_1', 'type': 'aiAgentUtils/v1/askUserQuestionTool'}")));

        assertThat(errors.toString()).startsWith("[ask_1] An agent cannot pause");
    }

    @Test
    void testAnApprovalInASpringAgentThatIsAToolNeedsACallerThatCanPause() {
        String gate = "{'name': 'gate_1', 'type': 'aiAgentUtils/v1/approvalToolGate'}";
        String tool = group("tool_1", "springAgent", "", agent("b", gate));

        validate(agent("a", tool));

        assertThat(errors).isEmpty();

        validate(group("parallel_1", "parallel", "'selection': 'FIRST'", agent("a", tool)));

        assertThat(errors.toString()).startsWith("[gate_1] An agent cannot pause for an approval or a question when");

        errors.setLength(0);

        validate(
            agent(
                "a",
                "{'name': 'task_1', 'type': 'aiAgentUtils/v1/taskTool', 'clusterElements': {'subagent': [{'name': " +
                    "'subagent_1', 'type': 'aiAgentUtils/v1/subagent', 'clusterElements': {'tools': [" + tool +
                    "]}}]}}"));

        assertThat(errors.toString()).startsWith("[gate_1] An agent cannot pause for an approval or a question when");
    }

    @Test
    void testWarnsAboutAGuardrailStepWithoutGuardrails() {
        validate("{'name': 'guardrail_1', 'type': 'springAgent/v1/guardrail'}", agent("a", ""));

        assertThat(errors).isEmpty();
        assertThat(warnings.toString()).startsWith("[guardrail_1] It holds no guardrails");
    }

    private static String agent(String name, String tools) {
        return "{'name': '" + name + "', 'type': 'springAgent/v1/agent', 'clusterElements': {'tools': [" + tools +
            "]}}";
    }

    private static String group(String name, String type, String parameters, String agents) {
        return "{'name': '" + name + "', 'type': 'springAgent/v1/" + type + "', 'parameters': {" + parameters +
            "}, 'clusterElements': {'agents': [" + agents + "]}}";
    }

    private void validate(String... agents) {
        String task = "{'name': 'springAgent_1', 'type': 'springAgent/v1/run', 'clusterElements': {'agents': [" +
            String.join(", ", agents) + "]}}";

        SpringAgentValidator.validate(List.of(JsonUtils.readTree(task.replace('\'', '"'))), errors, warnings);
    }
}
