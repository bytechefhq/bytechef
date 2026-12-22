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

package com.bytechef.platform.workflow.validator.outline;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowOutlineTest {

    @Test
    void testAnInputWhoseRequiredIsNotABooleanStillRenders() {
        assertThat(
            WorkflowOutline.render(
                "{\"inputs\": [{\"name\": \"city\", \"required\": \"maybe\"}], \"tasks\": []}", 1, Map.of(),
                Map.of())).isEqualTo("version 1 | inputs: city");
    }

    @Test
    void testRendersTheSpecExample() {
        String outline = WorkflowOutline.render(
            OutlineFixtures.SPEC_EXAMPLE, 7, Map.of("slack_1", List.of("missing required: channel")), Map.of());

        assertThat(outline).isEqualTo(
            """
                version 7 | label "Lead to Slack" | inputs: email (string, required), limit (integer)
                trigger  trigger_1  hubspot/v1/newContact
                task  condition_1  condition/v1
                  caseTrue:
                    task  slack_1  slack/v1/sendChannelMessage  ! missing required: channel
                  caseFalse:
                    task  gmail_1  gmail/v1/sendEmail
                task  aiAgent_1  aiAgent/v1/chat
                  model: openAiModel_1  openAi/v1/model
                  tools: [slack_2  slack/v1/sendChannelMessage]""");
    }

    @Test
    void testNestsThreeLevels() {
        String definition = """
            {"tasks": [{"name": "branch_1", "type": "branch/v1", "parameters": {"cases": [{"key": "urgent", "tasks": [
                {"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                    {"name": "condition_1", "type": "condition/v1", "parameters": {"caseTrue": [
                        {"name": "slack_1", "type": "slack/v1/send"}]}}]}}]}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1
                task  branch_1  branch/v1
                  cases[urgent]:
                    task  loop_1  loop/v1
                      iteratee:
                        task  condition_1  condition/v1
                          caseTrue:
                            task  slack_1  slack/v1/send""");
    }

    @Test
    void testEachIterateeObjectAndMapIterateeArray() {
        String definition = """
            {"tasks": [
                {"name": "each_1", "type": "each/v1", "parameters": {"iteratee": {"name": "a_1", "type": "a/v1/x"}}},
                {"name": "map_1", "type": "map/v1", "parameters": {"iteratee": [{"name": "b_1", "type": "b/v1/x"}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1
                task  each_1  each/v1
                  iteratee:
                    task  a_1  a/v1/x
                task  map_1  map/v1
                  iteratee:
                    task  b_1  b/v1/x""");
    }

    @Test
    void testForkJoinBranchesAndOnErrorSlots() {
        String definition = """
            {"tasks": [
                {"name": "forkJoin_1", "type": "fork-join/v1", "parameters": {"branches": [
                    [{"name": "a_1", "type": "a/v1/x"}], [{"name": "b_1", "type": "b/v1/x"}]]}},
                {"name": "onError_1", "type": "on-error/v1", "parameters": {
                    "main-branch": [{"name": "c_1", "type": "c/v1/x"}],
                    "on-error-branch": [{"name": "d_1", "type": "d/v1/x"}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1
                task  forkJoin_1  fork-join/v1
                  branches[0]:
                    task  a_1  a/v1/x
                  branches[1]:
                    task  b_1  b/v1/x
                task  onError_1  on-error/v1
                  main-branch:
                    task  c_1  c/v1/x
                  on-error-branch:
                    task  d_1  d/v1/x""");
    }

    @Test
    void testGraphNodes() {
        String definition = """
            {"tasks": [{"name": "graph_1", "type": "graph/v1", "parameters": {
                "nodes": [{"name": "a_1", "type": "a/v1/x"}, {"name": "b_1", "type": "b/v1/x"}],
                "transitions": [{"from": "a_1", "to": "b_1"}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1
                task  graph_1  graph/v1
                  nodes:
                    task  a_1  a/v1/x
                    task  b_1  b/v1/x""");
    }

    @Test
    void testNestedClusterElements() {
        String definition = """
            {"tasks": [{"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                "model": {"name": "openAiModel_1", "type": "openAi/v1/model"},
                "tools": [
                    {"name": "subAgent_1", "type": "aiAgent/v1/subAgent", "clusterElements": {
                        "model": {"name": "openAiModel_2", "type": "openAi/v1/model"}}},
                    {"name": "slack_1", "type": "slack/v1/send"}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1
                task  aiAgent_1  aiAgent/v1/chat
                  model: openAiModel_1  openAi/v1/model
                  tools:
                    subAgent_1  aiAgent/v1/subAgent
                      model: openAiModel_2  openAi/v1/model
                    slack_1  slack/v1/send""");
    }

    @Test
    void testMarkersErrorsThenWarnings() {
        String outline = WorkflowOutline.render(
            OutlineFixtures.SPEC_EXAMPLE, 7, Map.of("gmail_1", List.of("e1", "e2")),
            Map.of("gmail_1", List.of("w1"), "slack_2", List.of("w2")));

        assertThat(outline).contains("    task  gmail_1  gmail/v1/sendEmail  ! e1  ! e2  ? w1\n")
            .contains("  tools:\n    slack_2  slack/v1/sendChannelMessage  ? w2");
    }

    @Test
    void testIssuesWithoutNodeAreNotShown() {
        String outline = WorkflowOutline.render(
            OutlineFixtures.SPEC_EXAMPLE, 7, Map.of("", List.of("workflow error")), Map.of());

        assertThat(outline).doesNotContain("workflow error");
    }

    @Test
    void testShowsTheLabelOfEveryNodeKind() {
        String definition = """
            {"label": "Leads", "triggers": [
                {"name": "trigger_1", "type": "webhook/v1/autoRespond", "label": "New lead"}],
            "tasks": [
                {"name": "slack_1", "type": "slack/v1/send", "label": "Notify sales"},
                {"name": "condition_1", "type": "condition/v1", "label": "Is it big?", "parameters": {"caseTrue": [
                    {"name": "slack_2", "type": "slack/v1/send", "label": "Notify the boss"}]}},
                {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                    "model": {"name": "openAi_1", "type": "openAi/v1/model", "label": "Cheap model"},
                    "tools": [
                        {"name": "gmail_1", "type": "gmail/v1/send", "label": "Reply"},
                        {"name": "gmail_2", "type": "gmail/v1/get"}]}}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of("slack_1", List.of("e1")), Map.of())).isEqualTo(
            """
                version 1 | label "Leads"
                trigger  trigger_1  webhook/v1/autoRespond  "New lead"
                task  slack_1  slack/v1/send  "Notify sales"  ! e1
                task  condition_1  condition/v1  "Is it big?"
                  caseTrue:
                    task  slack_2  slack/v1/send  "Notify the boss"
                task  aiAgent_1  aiAgent/v1/chat
                  model: openAi_1  openAi/v1/model  "Cheap model"
                  tools: [gmail_1  gmail/v1/send  "Reply", gmail_2  gmail/v1/get]""");
    }

    @ParameterizedTest
    @CsvSource({
        "httpClient/v1/get, HTTP Client", "fork-join/v1, Fork/Join", "openAi/v1/model, OpenAI",
        "slack/v1/send, slack_1",
        "slack/v1/send, ' '"
    })
    void testLeavesOutALabelThatRepeatsTheComponentOrTheName(String type, String label) {
        String definition =
            "{\"tasks\": [{\"name\": \"slack_1\", \"type\": \"%s\", \"label\": \"%s\"}]}".formatted(type, label);

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            "version 1\ntask  slack_1  " + type);
    }

    @Test
    void testKeepsALabelOnOneLine() {
        String definition = """
            {"label": "Leads\\ntask  x_1", "tasks": [
                {"name": "slack_1", "type": "slack/v1/send", "label": "Say \\"hi\\"\\n  task  fake_1  gmail/v1/send"}]}
            """;

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            """
                version 1 | label "Leads task x_1"
                task  slack_1  slack/v1/send  "Say 'hi' task fake_1 gmail/v1/send\"""");
    }

    @Test
    void testKeepsALabelInAnotherScript() {
        String definition =
            "{\"tasks\": [{\"name\": \"slack_1\", \"type\": \"slack/v1/send\", \"label\": \"\u901a\u77e5\"}]}";

        assertThat(WorkflowOutline.render(definition, 1, Map.of(), Map.of())).isEqualTo(
            "version 1\ntask  slack_1  slack/v1/send  \"\u901a\u77e5\"");
    }

    @Test
    void testUnreadableDefinition() {
        assertThat(WorkflowOutline.render("{not json", 4, Map.of(), Map.of()))
            .isEqualTo("version 4 | definition could not be read");
    }

    @Test
    void testNoTasks() {
        assertThat(
            WorkflowOutline.render(
                "{\"triggers\": [{\"name\": \"trigger_1\", \"type\": \"manual/v1/manual\"}]}", 2, Map.of(), Map.of()))
                    .isEqualTo("version 2\ntrigger  trigger_1  manual/v1/manual");
    }
}
