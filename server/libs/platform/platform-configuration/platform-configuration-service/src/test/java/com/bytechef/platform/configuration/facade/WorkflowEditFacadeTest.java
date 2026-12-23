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

package com.bytechef.platform.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.DynamicPropertiesProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.OptionsDataSource;
import com.bytechef.platform.component.domain.PropertiesDataSource;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.DeleteParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutClusterElement;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutTask;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.TaskPosition;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowEditResult;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowOperation;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowEditFacadeTest {

    private static final String DEFINITION = """
        {
            "label": "Leads",
            "custom": {"kept": true},
            "metadata": {"ui": {"nodePosition": {"x": 1.5, "y": 2}}},
            "triggers": [{"name": "trigger_1", "type": "webhook/v1/autoRespond", "parameters": {"path": "a"}}],
            "tasks": [
                {"name": "slack_1", "type": "slack/v1/sendChannelMessage", "metadata": {"ui": {"z": 1, "a": 2}},
                    "parameters": {
                        "text": "Hello", "count": 9007199254740993, "default": "x", "rows": "=trigger_1.rows",
                        "items": [{"name": "first"}], "a": {"b": 1, "c": 2}}},
                {"name": "bare_1", "type": "http/v1/get"},
                {"name": "condition_1", "type": "condition/v1", "parameters": {"caseTrue": [
                    {"name": "gmail_1", "type": "gmail/v1/sendEmail", "parameters": {"to": "a@example.com"}}
                ]}},
                {"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                    {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                        "model": {"name": "model_1", "type": "openAi/v1/model", "parameters": {"model": "old"}}
                    }}
                ]}},
                {"name": "parallel_1", "type": "parallel/v1", "parameters": {"tasks": [
                    {"name": "wait_1", "type": "delay/v1/sleep"}]}},
                {"name": "forkJoin_1", "type": "fork-join/v1", "parameters": {"branches": [[
                    {"name": "wait_2", "type": "delay/v1/sleep"}]]}},
                {"name": "onError_1", "type": "on-error/v1", "parameters": {"main-branch": [
                    {"name": "wait_3", "type": "delay/v1/sleep"}]}},
                {"name": "graph_1", "type": "graph/v1", "parameters": {"nodes": [
                    {"name": "wait_4", "type": "delay/v1/sleep"}]}},
                {"name": "branch_1", "type": "branch/v1", "parameters": {
                    "cases": [{"key": "old", "tasks": [{"name": "wait_5", "type": "delay/v1/sleep"}]}],
                    "default": [{"name": "wait_6", "type": "delay/v1/sleep"}]}}
            ]
        }
        """;

    private static final String DEPENDENTS_DEFINITION = """
        {
            "triggers": [{"name": "trigger_1", "type": "slack/v1/newMessage",
                "parameters": {"channel": "A", "thread": "1"}}],
            "tasks": [
                {"name": "slack_1", "type": "slack/v1/sendChannelMessage",
                    "parameters": {"channel": "A", "thread": "1", "fields": {"x": 1}}},
                {"name": "slack_2", "type": "slack/v1/sendChannelMessage", "parameters": {"channel": "A"}},
                {"name": "loop_1", "type": "loop/v1", "parameters": {"channel": "A", "thread": "1", "iteratee": []}},
                {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                    "tools": [{"name": "slackTool_1", "type": "slack/v1/sendMessage",
                        "parameters": {"channel": "A", "thread": "1"}}]
                }}
            ]
        }
        """;

    private static final String AGENT_DEFINITION = """
        {
            "triggers": [{"name": "trigger_1", "type": "aiAgent/v1/newMessage"}],
            "tasks": [
                {"name": "slack_2", "type": "slack/v1/sendChannelMessage"},
                {"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                    {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                        "model": {"label": "OpenAI", "name": "model_1", "type": "openAi/v1/model",
                            "parameters": {"model": "old"}},
                        "tools": [
                            {"label": "Team chat", "name": "slack_1", "type": "slack/v1/sendMessage",
                                "metadata": {"ui": {"nodePosition": {"x": 1}}},
                                "parameters": {"channel": "A", "text": "t"}},
                            {"name": "gate_1", "type": "aiAgentUtils/v1/approvalToolGate", "clusterElements": {
                                "tools": [{"name": "jira_1", "type": "jira/v1/createIssue"}]}}
                        ]}}
                ]}}
            ]
        }
        """;

    private static final String X = "{'name': 'x_1', 'type': 'logger/v1/info'}";
    private static final String THREAD_WARNING = "'channel' changed; check 'thread', which depends on it";

    private final ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService = mock(
        TaskDispatcherDefinitionService.class);
    private final TriggerDefinitionService triggerDefinitionService = mock(TriggerDefinitionService.class);

    private final WorkflowEditFacade workflowEditFacade = new WorkflowEditFacadeImpl(
        actionDefinitionService, clusterElementDefinitionService, componentDefinitionService, JsonMapper.builder()
            .build(),
        taskDispatcherDefinitionService, triggerDefinitionService);

    @Test
    void testSetsAParameterAndLeavesTheRestAsItWas() {
        stubActionProperties();

        WorkflowEditResult workflowEditResult = apply(new SetParameters("slack_1", Map.of("text", "Hi")));

        assertThat(JsonUtils.readTree(workflowEditResult.definition())
            .toString()).isEqualTo(
                JsonUtils.readTree(DEFINITION.replace("\"Hello\"", "\"Hi\""))
                    .toString());
        assertThat(workflowEditResult.definition()).contains("9007199254740993");
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    @Test
    void testKeepsTheDecimalsOfOtherNodesAsTheyWere() {
        String definition = """
            {"tasks": [{"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {"text": "a"}},
                {"name": "pay_1", "type": "pay/v1/charge",
                    "parameters": {"amount": 100.00, "rate": 0.12345678901234567890}}]}""";

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition, List.of(new SetParameters("slack_1", Map.of("text", "b"))));

        assertThat(workflowEditResult.definition()).contains("100.00", "0.12345678901234567890");
    }

    @Test
    void testReportsNoChangeWhenTheValuesStayTheSame() {
        String definition = """
            {"tasks": [{"name": "pay_1", "type": "pay/v1/charge", "parameters": {"amount": 100.00, "to": ["a"]}},
                {"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {"text": "a"}}]}""";

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition,
            List.of(
                new SetParameters("pay_1", Map.of("amount", 100, "to", List.of("a"))),
                new SetParameters("slack_1", Map.of("text", "b")),
                new SetParameters("slack_1", Map.of("text", "a"))));

        assertThat(workflowEditResult.modified()).isFalse();
        assertThat(workflowEditResult.changed()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "headers['X.Y']", "headers[\"X.Y\"]"
    })
    void testSetsAndDeletesAKeyThatContainsADot(String path) {
        String definition = """
            {"tasks": [{"name": "http_1", "type": "http/v1/get", "parameters": {"headers": {"X.Y": "a", "b": 1}}}]}""";

        assertThat(
            parameters(
                workflowEditFacade.applyOperations(
                    definition, List.of(new SetParameters("http_1", Map.of(path, "b")))),
                "http_1")).hasToString("{\"headers\":{\"X.Y\":\"b\",\"b\":1}}");
        assertThat(
            parameters(
                workflowEditFacade.applyOperations(
                    definition, List.of(new DeleteParameters("http_1", List.of(path)))),
                "http_1")).hasToString("{\"headers\":{\"b\":1}}");
    }

    @Test
    void testSetsAFieldBehindAKeyThatContainsABracket() {
        WorkflowEditResult workflowEditResult = apply(new SetParameters("bare_1", Map.of("body['a[0]'].id[0]", 7)));

        assertThat(parameters(workflowEditResult, "bare_1")).hasToString("{\"body\":{\"a[0]\":{\"id\":[7]}}}");
    }

    @Test
    void testSuggestsTheQuotedKeyInsteadOfNesting() {
        String definition = """
            {"tasks": [{"name": "http_1", "type": "http/v1/get", "parameters": {"headers": {"X.Y": {"z": 1}}}}]}""";

        for (WorkflowOperation workflowOperation : List.of(
            new SetParameters("http_1", Map.of("headers.X.Y.z", 2)),
            new DeleteParameters("http_1", List.of("headers.X.Y.z")))) {

            assertThatThrownBy(() -> workflowEditFacade.applyOperations(definition, List.of(workflowOperation)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                    "operations[0]: 'headers.X.Y.z' of 'http_1' is not set; did you mean \"headers['X.Y'].z\"?");
        }
    }

    @Test
    void testCreatesMissingObjectsOnTheWay() {
        WorkflowEditResult workflowEditResult = apply(new SetParameters("bare_1", Map.of("body.customer.id", 7)));

        assertThat(parameters(workflowEditResult, "bare_1")).hasToString("{\"body\":{\"customer\":{\"id\":7}}}");
    }

    @Test
    void testSetsAndAppendsArrayItems() {
        WorkflowEditResult workflowEditResult = apply(
            new SetParameters("slack_1", Map.of("items[0].name", "changed")),
            new SetParameters("slack_1", Map.of("items[1]", Map.of("name", "second"))));

        assertThat(parameters(workflowEditResult, "slack_1").get("items"))
            .hasToString("[{\"name\":\"changed\"},{\"name\":\"second\"}]");
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
    }

    @Test
    void testRefusesAnArrayIndexPastTheEnd() {
        assertRefused(
            "operations[0]: 'items[5]' is past the end of 'items', which has 1 item(s)",
            new SetParameters("slack_1", Map.of("items[5]", "x")));
    }

    @Test
    void testRefusesAPathThroughAValue() {
        assertRefused(
            "operations[0]: 'rows' of 'slack_1' is not an array; set 'rows' itself to replace it",
            new SetParameters("slack_1", Map.of("rows[0].name", "x")));
        assertRefused(
            "operations[0]: 'text' of 'slack_1' is not an object; set 'text' itself to replace it",
            new SetParameters("slack_1", Map.of("text.value", "x")));
    }

    @Test
    void testSetsParametersOfATriggerANestedTaskAndAClusterElement() {
        WorkflowEditResult workflowEditResult = apply(
            new SetParameters("trigger_1", Map.of("path", "b")),
            new SetParameters("gmail_1", Map.of("to", "b@example.com")),
            new SetParameters("model_1", Map.of("model", "new")));

        assertThat(parameters(workflowEditResult, "trigger_1")).hasToString("{\"path\":\"b\"}");
        assertThat(parameters(workflowEditResult, "gmail_1")).hasToString("{\"to\":\"b@example.com\"}");
        assertThat(parameters(workflowEditResult, "model_1")).hasToString("{\"model\":\"new\"}");
        assertThat(workflowEditResult.changed()).containsExactly("trigger_1", "gmail_1", "model_1");
    }

    @Test
    void testDeletesParameters() {
        WorkflowEditResult workflowEditResult = apply(new DeleteParameters("slack_1", List.of("a.b", "items[0]")));

        assertThat(parameters(workflowEditResult, "slack_1").get("a")).hasToString("{\"c\":2}");
        assertThat(parameters(workflowEditResult, "slack_1").get("items")).hasToString("[]");
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
    }

    @Test
    void testDeletesTheArrayItemsNamedByTheirIndexesBeforeTheOperation() {
        String definition = """
            {"tasks": [{"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {
                "to": ["a", "b", "c"], "items": [{"name": "x", "id": 1}, {"name": "y", "id": 2}]}}]}""";

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition,
            List.of(new DeleteParameters("slack_1", List.of("to[0]", "to[1]", "items[0]", "items[1].id"))));

        assertThat(parameters(workflowEditResult, "slack_1"))
            .hasToString("{\"to\":[\"c\"],\"items\":[{\"name\":\"y\"}]}");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "chanel", "items[3]", "text.value", "a.missing.deeper"
    })
    void testRefusesToDeleteAParameterThatIsNotSet(String path) {
        assertRefused(
            "operations[0]: '" + path + "' of 'slack_1' is not set", new DeleteParameters("slack_1", List.of(path)));
    }

    @ParameterizedTest
    @CsvSource({
        "condition_1, caseTrue", "loop_1, iteratee", "parallel_1, tasks[0]", "forkJoin_1, branches[0]",
        "onError_1, main-branch", "graph_1, nodes", "branch_1, cases", "branch_1, cases[0]",
        "branch_1, cases[0].tasks", "branch_1, cases[0].tasks[0].name", "branch_1, default"
    })
    void testRefusesTaskSlots(String node, String path) {
        String message = "operations[0]: '" + path + "' of '" + node +
            "' holds nested tasks; add or replace one with PUT_TASK, remove one with REMOVE_NODE";

        assertRefused(message, new SetParameters(node, Map.of(path, "x")));
        assertRefused(message, new DeleteParameters(node, List.of(path)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "condition_1 | tasks | its nested tasks are in caseTrue, caseFalse",
        "graph_1 | iteratee[0].name | its nested tasks are in nodes",
        "branch_1 | caseTrue | its nested tasks are in cases, default"
    })
    void testRefusesATaskSlotOfAnotherDispatcher(String node, String path, String slots) {
        String slotName = path.replaceAll("\\[.*", "");

        assertRefused(
            "operations[0]: '" + node + "' has no parameter '" + slotName + "'; " + slots,
            new SetParameters(node, Map.of(path, "x")));
    }

    @Test
    void testSetsOrdinaryParametersOfADispatcher() {
        WorkflowEditResult workflowEditResult = apply(
            new SetParameters("branch_1", Map.of("cases[0].key", "new")),
            new SetParameters("graph_1", Map.of("transitions", List.of(Map.of("from", "wait_4")))),
            new SetParameters("slack_1", Map.of("default", "y")));

        assertThat(parameters(workflowEditResult, "branch_1").get("cases")
            .get(0)
            .get("key")
            .asString()).isEqualTo("new");
        assertThat(parameters(workflowEditResult, "graph_1").get("transitions"))
            .hasToString("[{\"from\":\"wait_4\"}]");
        assertThat(parameters(workflowEditResult, "slack_1").get("default")
            .asString()).isEqualTo("y");
    }

    @Test
    void testAppliesOperationsInOrderAndNamesTheFailingOne() {
        assertRefused(
            "operations[1]: node 'slak_1' not found; did you mean 'slack_1'?",
            new SetParameters("slack_1", Map.of("text", "Hi")), new SetParameters("slak_1", Map.of("text", "Hi")));
    }

    @Test
    void testRefusesANullValue() {
        assertRefused(
            "operations[0]: 'text' has no value; delete it instead",
            new SetParameters("slack_1", Collections.singletonMap("text", null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "a..b", "a.", "items[", "items[x]", "items[0]x", "[0]", "items[99999999999]", ".a",
        "items['']", "items['a]", "items['a'\"]"
    })
    void testRefusesAMalformedPath(String path) {
        assertRefused(
            "operations[0]: '" + path + "' is not a parameter path", new SetParameters("slack_1", Map.of(path, "x")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "label: Leads\ntasks:\n  - name: slack_1\n", "", "[]"
    })
    void testRefusesADefinitionThatIsNotJson(String definition) {
        assertThatThrownBy(
            () -> workflowEditFacade.applyOperations(
                definition, List.of(new SetParameters("slack_1", Map.of("text", "Hi")))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("operations need a JSON workflow; send the whole definition instead");
    }

    @Test
    void testWarnsAboutADependentParameterThatHasAValue() {
        stubActionProperties();

        assertThat(warnings(new SetParameters("slack_1", Map.of("channel", "B"))))
            .contains("slack_1: " + THREAD_WARNING);
    }

    @Test
    void testFollowsDependentsOfDependents() {
        stubActionProperties();

        assertThat(warnings(new SetParameters("slack_1", Map.of("channel", "B")))).containsExactly(
            "slack_1: " + THREAD_WARNING, "slack_1: 'channel' changed; check 'fields', which depends on it");
    }

    @Test
    void testDoesNotWarnAboutADependentTheCallAlsoChanges() {
        stubActionProperties();

        assertThat(
            warnings(
                new SetParameters("slack_1", Map.of("channel", "B")),
                new SetParameters("slack_1", Map.of("thread", "1", "fields.x", 2)))).isEmpty();
        assertThat(
            warnings(
                new DeleteParameters("slack_1", List.of("thread", "fields")),
                new SetParameters("slack_1", Map.of("channel", "B")))).isEmpty();
    }

    @Test
    void testDoesNotWarnAboutADependentWithoutAValue() {
        stubActionProperties();

        assertThat(warnings(new SetParameters("slack_2", Map.of("channel", "B")))).isEmpty();
    }

    @Test
    void testDoesNotWarnWhenTheValueStaysTheSame() {
        stubActionProperties();

        assertThat(warnings(new SetParameters("slack_1", Map.of("channel", "A")))).isEmpty();
    }

    @Test
    void testWarnsWhenADeletedParameterHasDependents() {
        stubActionProperties();

        assertThat(warnings(new DeleteParameters("slack_1", List.of("channel"))))
            .contains("slack_1: " + THREAD_WARNING);
    }

    @Test
    void testAppliesTheOperationWhenTheDefinitionIsMissing() {
        when(actionDefinitionService.getActionDefinition("slack", 1, "sendChannelMessage"))
            .thenThrow(new IllegalStateException("missing"));

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            DEPENDENTS_DEFINITION, List.of(new SetParameters("slack_2", Map.of("channel", "B"))));

        assertThat(parameters(workflowEditResult, "slack_2")).hasToString("{\"channel\":\"B\"}");
        assertThat(workflowEditResult.warnings()).containsExactly(
            "slack_2: its definition could not be read, so parameter names and dependent parameters were not checked");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "trigger_1", "loop_1", "slackTool_1"
    })
    void testReadsThePropertiesOfEveryNodeKind(String nodeName) {
        List<Property> properties = properties();

        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);
        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(properties).when(triggerDefinition)
            .getProperties();
        doReturn(properties).when(taskDispatcherDefinition)
            .getProperties();
        doReturn(properties).when(clusterElementDefinition)
            .getProperties();

        when(triggerDefinitionService.getTriggerDefinition("slack", 1, "newMessage")).thenReturn(triggerDefinition);
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(taskDispatcherDefinition);
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        assertThat(warnings(new SetParameters(nodeName, Map.of("channel", "B"))))
            .containsExactly(nodeName + ": " + THREAD_WARNING);
    }

    @Test
    void testRefusesAParameterTheActionDoesNotHave() {
        stubActionProperties();

        assertThatThrownBy(
            () -> workflowEditFacade.applyOperations(
                DEPENDENTS_DEFINITION,
                List.of(
                    new SetParameters("slack_1", Map.of("channel", "B")),
                    new SetParameters("slack_1", Map.of("chanel", "B")))))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessage(
                            "operations[1]: 'slack_1' has no parameter 'chanel'; it has channel, thread, fields");
    }

    @Test
    void testRefusesAParameterTheTriggerDoesNotHave() {
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);
        List<Property> properties = properties();

        doReturn(properties).when(triggerDefinition)
            .getProperties();

        when(triggerDefinitionService.getTriggerDefinition("slack", 1, "newMessage")).thenReturn(triggerDefinition);

        assertThatThrownBy(
            () -> workflowEditFacade.applyOperations(
                DEPENDENTS_DEFINITION, List.of(new SetParameters("trigger_1", Map.of("chanel", "B")))))
                    .hasMessageContaining("'trigger_1' has no parameter 'chanel'");
    }

    @Test
    void testSetsAnUnknownParameterTheNodeAlreadyHas() {
        stubActionProperties();

        String definition = DEPENDENTS_DEFINITION.replace("\"fields\": {\"x\": 1}", "\"legacy\": 1");

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition, List.of(new SetParameters("slack_1", Map.of("legacy", 2))));

        assertThat(
            parameters(workflowEditResult, "slack_1").get("legacy")
                .asInt()).isEqualTo(2);
    }

    @Test
    void testWarnsAboutAParameterTheClusterElementDoesNotDeclare() {
        stubClusterElementProperties();

        assertThat(warnings(new SetParameters("slackTool_1", Map.of("chanel", "B")))).containsExactly(
            "slackTool_1: 'chanel' is not a declared parameter; it has channel, thread, fields. Delete 'chanel' if " +
                "it is a mistake");
    }

    @Test
    void testSetsTheToolParametersOfAClusterElement() {
        stubClusterElementProperties();

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            DEPENDENTS_DEFINITION, List.of(new SetParameters("slackTool_1", Map.of("toolName", "post"))));

        assertThat(workflowEditResult.changed()).containsExactly("slackTool_1");
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    @Test
    void testRefusesAParameterOfAnActionWithoutParameters() {
        stubActionProperties(List.of());

        assertThatThrownBy(() -> warnings(new SetParameters("slack_2", Map.of("limit", 5))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("operations[0]: 'slack_2' has no parameter 'limit'; it takes no parameters");
    }

    @Test
    void testWarnsAboutAParameterOfAClusterElementWithoutParameters() {
        stubClusterElementProperties(List.of());

        assertThat(warnings(new SetParameters("slackTool_1", Map.of("limit", 5)))).containsExactly(
            "slackTool_1: 'limit' is not a declared parameter; it takes no parameters. Delete 'limit' if it is a " +
                "mistake");
    }

    @Test
    void testWarnsAboutANestedParameterTheClusterElementDoesNotDeclare() {
        stubClusterElementProperties(nestedProperties());

        assertThat(
            warnings(
                new SetParameters(
                    "slackTool_1",
                    Map.of("data.asignee", "x", "data.stage", "y", "rows", List.of(Map.of("tabel", 1))))))
                        .containsExactlyInAnyOrder(
                            "slackTool_1: 'data.asignee' is not a declared parameter; 'data' has pipeline, stage. " +
                                "Delete 'data.asignee' if it is a mistake",
                            "slackTool_1: 'rows[0].tabel' is not a declared parameter; 'rows[0]' has table, record. " +
                                "Delete 'rows[0].tabel' if it is a mistake");
    }

    @Test
    void testWarnsAboutANestedDependentParameter() {
        stubActionProperties(nestedProperties());

        String warning = "slack_1: 'data.pipeline' changed; check 'data.stage', which depends on it";

        assertThat(nestedWarnings(new SetParameters("slack_1", Map.of("data.pipeline", "B")))).containsExactly(warning);
        assertThat(nestedWarnings(new DeleteParameters("slack_1", List.of("data.pipeline")))).containsExactly(warning);
        assertThat(
            nestedWarnings(new SetParameters("slack_1", Map.of("data", Map.of("pipeline", "B", "stage", "2")))))
                .isEmpty();
        assertThat(nestedWarnings(new DeleteParameters("slack_1", List.of("data.stage")))).isEmpty();
    }

    @Test
    void testWarnsAboutANestedParameterTheActionDoesNotDeclare() {
        stubActionProperties(nestedProperties());

        assertThat(nestedWarnings(new SetParameters("slack_1", Map.of("data.other", "x")))).containsExactly(
            "slack_1: 'data.other' is not a declared parameter; 'data' has pipeline, stage. Delete 'data.other' if " +
                "it is a mistake");
        assertThat(nestedWarnings(new SetParameters("slack_1", Map.of("rows[0].tabel", "x")))).containsExactly(
            "slack_1: 'rows[0].tabel' is not a declared parameter; 'rows[0]' has table, record. Delete " +
                "'rows[0].tabel' if it is a mistake");
    }

    @Test
    void testWarnsAboutANestedParameterTheTriggerDoesNotDeclare() {
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);
        List<Property> properties = nestedProperties();

        doReturn(properties).when(triggerDefinition)
            .getProperties();

        when(triggerDefinitionService.getTriggerDefinition("slack", 1, "newMessage")).thenReturn(triggerDefinition);

        assertThat(warnings(new SetParameters("trigger_1", Map.of("data.other", "x")))).containsExactly(
            "trigger_1: 'data.other' is not a declared parameter; 'data' has pipeline, stage. Delete 'data.other' if " +
                "it is a mistake");
    }

    @Test
    void testWarnsAboutADependentParameterOfTheSameArrayItem() {
        stubActionProperties(nestedProperties());

        assertThat(nestedWarnings(new SetParameters("slack_1", Map.of("rows[1].table", "C")))).containsExactly(
            "slack_1: 'rows[1].table' changed; check 'rows[1].record', which depends on it");
        assertThat(nestedWarnings(new DeleteParameters("slack_1", List.of("rows[0]")))).isEmpty();
    }

    @Test
    void testDoesNotReportADispatcherWhoseNestedTaskChanged() {
        String definition = """
            {"tasks": [{"name": "loop_1", "type": "loop/v1", "parameters": {"items": [1], "iteratee": [
                {"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {"text": "a"}}]}}]}""";

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition,
            List.of(
                new SetParameters("loop_1", Map.of("items", List.of(1))),
                new SetParameters("slack_1", Map.of("text", "b"))));

        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "branch-case", "branch-default", "cluster-element-list", "cluster-element-single", "condition", "each",
        "fork-join", "graph", "loop", "map", "on-error", "parallel", "top-level"
    })
    void testRemovesANodeLikeTheEditor(String fixture) throws IOException {
        JsonNode fixtureJsonNode = JsonUtils.readTree(
            new ClassPathResource("workflow-edit/remove-" + fixture + ".json")
                .getContentAsString(StandardCharsets.UTF_8));

        JsonNode beforeJsonNode = fixtureJsonNode.get("before");

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            beforeJsonNode.toString(), List.of(
                new RemoveNode(
                    fixtureJsonNode.get("node")
                        .asString())));

        assertThat(JsonUtils.readTree(workflowEditResult.definition())).isEqualTo(fixtureJsonNode.get("after"));
        assertThat(workflowEditResult.modified()).isTrue();
        assertThat(workflowEditResult.removed()).containsExactly("x_1");
    }

    @Test
    void testRemovesATaskNestedTwoLevels() {
        String slack = "{\"name\": \"slack_1\", \"type\": \"slack/v1/send\"}";
        String definition = """
            {"tasks": [{"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                {"name": "condition_1", "type": "condition/v1", "parameters": {"caseTrue": [SLACK]}}]}}]}""";

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition.replace("SLACK", slack), List.of(new RemoveNode("slack_1")));

        assertThat(JsonUtils.readTree(workflowEditResult.definition()))
            .isEqualTo(JsonUtils.readTree(definition.replace("SLACK", "")));
        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    @Test
    void testRemovesADispatcherWithEverythingInIt() {
        WorkflowEditResult workflowEditResult = apply(new RemoveNode("loop_1"));

        assertThat(workflowEditResult.removed()).containsExactly("loop_1", "aiAgent_1", "model_1");
        assertThat(workflowEditResult.definition()).doesNotContain("loop_1", "aiAgent_1", "model_1");
    }

    @Test
    void testRemovesTheTransitionsOfAGraphNode() {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            graph(
                "\"startNode\": \"a\", \"transitions\": [{\"from\": \"a\", \"to\": \"b\"}, " +
                    "{\"from\": \"b\", \"to\": \"c\"}, {\"from\": \"a\", \"to\": \"=trigger_1.next\"}, " +
                    "{\"from\": \"a\", \"to\": \"c\"}]"),
            List.of(new RemoveNode("b")));

        assertThat(parameters(workflowEditResult, "graph_1").get("transitions")).hasToString(
            "[{\"from\":\"a\",\"to\":\"=trigger_1.next\"},{\"from\":\"a\",\"to\":\"c\"}]");
        assertThat(workflowEditResult.changed()).containsExactly("graph_1");
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    @Test
    void testRemovesTheRoutesOfAnAgentOfASpringAgent() {
        String definition = """
            {"tasks": [{"name": "springAgent_1", "type": "springAgent/v1/run", "clusterElements": {"agents": [
                {"name": "route", "type": "springAgent/v1/conditional",
                 "parameters": {"branches": [{"condition": "=true", "to": "a"}, {"to": "b"}]},
                 "clusterElements": {"agents": [
                    {"name": "a", "type": "springAgent/v1/agent"}, {"name": "b", "type": "springAgent/v1/agent"}]}},
                {"name": "review", "type": "springAgent/v1/graph",
                 "parameters": {"startNode": "c", "transitions": [{"from": "c", "to": "d"}, {"from": "d", "to": "e"}]},
                 "clusterElements": {"agents": [
                    {"name": "c", "type": "springAgent/v1/agent"}, {"name": "d", "type": "springAgent/v1/agent"},
                    {"name": "e", "type": "springAgent/v1/agent"}]}}]}}]}
            """;

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition, List.of(new RemoveNode("a"), new RemoveNode("c")));

        assertThat(parameters(workflowEditResult, "route")).hasToString("{\"branches\":[{\"to\":\"b\"}]}");
        assertThat(parameters(workflowEditResult, "review")).hasToString(
            "{\"transitions\":[{\"from\":\"d\",\"to\":\"e\"}]}");
        assertThat(workflowEditResult.removed()).containsExactlyInAnyOrder("a", "c");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"startNode\": \"a\"", "\"startNode\": \" \"", "\"other\": 1"
    })
    void testRemovesTheStartNodeOfAGraph(String parameters) {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            graph(parameters), List.of(new RemoveNode("a")));

        assertThat(workflowEditResult.definition()).doesNotContain("\"a\"");
        assertThat(workflowEditResult.warnings())
            .containsExactly("graph_1: 'a' was its start node; it now starts at 'b'");
    }

    @Test
    void testDoesNotWarnAboutTheStartNodeTheCallSets() {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            graph("\"startNode\": \"a\""),
            List.of(new RemoveNode("a"), new SetParameters("graph_1", Map.of("startNode", "c"))));

        assertThat(parameters(workflowEditResult, "graph_1").get("startNode")
            .asString()).isEqualTo("c");
        assertThat(workflowEditResult.warnings()).noneMatch(warning -> warning.contains("start node"));
    }

    @Test
    void testDropsAnEmptiedForkJoinBranch() {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            forkJoin("[[%s], [%s], [], [%s]]"), List.of(new RemoveNode("b")));

        assertThat(parameters(workflowEditResult, "forkJoin_1").get("branches")).isEqualTo(
            JsonUtils.readTree("[[%s], [], [%s]]".formatted(task("a"), task("c"))));
        assertThat(workflowEditResult.warnings())
            .containsExactly("forkJoin_1: branch 1 became empty and was dropped");
    }

    @Test
    void testKeepsBranchIndexesDuringTheCall() {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            forkJoin("[[%s], [%s], [%s]]"), List.of(new RemoveNode("a"), new RemoveNode("b")));

        assertThat(parameters(workflowEditResult, "forkJoin_1").get("branches"))
            .isEqualTo(JsonUtils.readTree("[[%s]]".formatted(task("c"))));
        assertThat(workflowEditResult.warnings()).containsExactly(
            "forkJoin_1: branch 0 became empty and was dropped", "forkJoin_1: branch 1 became empty and was dropped");
    }

    @ParameterizedTest
    @CsvSource({
        "${slack_1.id}, true", "Id: ${slack_1}, true", "=slack_1.id, true", "=concat(slack_1.id), true",
        "${slack_10.id}, false", "=other.slack_1, false", "slack_1, false"
    })
    void testWarnsAboutAnOutputOfARemovedNode(String value, boolean warns) {
        String definition = """
            {"outputs": [{"name": "result", "value": "%s"}], "tasks": [%s]}""".formatted(value, task("slack_1"));

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            definition, List.of(new RemoveNode("slack_1")));

        assertThat(workflowEditResult.warnings()).isEqualTo(
            warns ? List.of("outputs: 'result' uses 'slack_1', which was removed") : List.of());
    }

    @Test
    void testRefusesToRemoveATrigger() {
        assertRefused(
            "operations[0]: 'trigger_1' is a trigger; send the whole definition to change it",
            new RemoveNode("trigger_1"));
    }

    @Test
    void testRefusesAnOperationOnARemovedNode() {
        assertThatThrownBy(
            () -> apply(new RemoveNode("slack_1"), new SetParameters("slack_1", Map.of("text", "x"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("operations[1]: node 'slack_1' not found");
        assertThatThrownBy(() -> apply(new RemoveNode("condition_1"), new RemoveNode("gmail_1")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("operations[1]: node 'gmail_1' not found");
    }

    @Test
    void testForgetsTheEditsOfARemovedNode() {
        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            DEPENDENTS_DEFINITION,
            List.of(new SetParameters("slack_1", Map.of("channel", "B")), new RemoveNode("slack_1")));

        assertThat(workflowEditResult.modified()).isTrue();
        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.removed()).containsExactly("slack_1");
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    static List<Arguments> addTaskFixtures() throws IOException {
        JsonNode fixturesJsonNode = JsonUtils.readTree(
            new ClassPathResource("workflow-edit/add-tasks.json").getContentAsString(StandardCharsets.UTF_8));

        return fixturesJsonNode.valueStream()
            .map(fixtureJsonNode -> Arguments.of(
                fixtureJsonNode.get("name")
                    .asString(),
                fixtureJsonNode))
            .toList();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("addTaskFixtures")
    void testAddsATaskLikeTheEditor(String name, JsonNode fixtureJsonNode) {
        stubGraphDefinitions();

        JsonNode positionJsonNode = fixtureJsonNode.get("position");

        WorkflowEditResult workflowEditResult = workflowEditFacade.applyOperations(
            fixtureJsonNode.get("before")
                .toString(),
            List.of(
                new PutTask(
                    JsonUtils.readMap(
                        fixtureJsonNode.get("task")
                            .toString()),
                    positionJsonNode == null
                        ? null : JsonUtils.read(positionJsonNode.toString(), TaskPosition.class))));

        JsonNode afterJsonNode = fixtureJsonNode.get("after");

        if (name.equals("graph-start")) {
            assertThat(workflowEditResult.warnings()).containsExactly(
                "g_1: no transition leads to 'x_1'; set 'transitions'");
        }

        assertThat(JsonUtils.readTree(workflowEditResult.definition())).isEqualTo(afterJsonNode);
        assertThat(workflowEditResult.created()).containsExactly("x_1");
        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testReplacesATaskInItsPlace() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(task("a"), task("slack_1"), task("c")),
            put("{'name': 'slack_1', 'type': 'logger/v1/info', 'parameters': {'text': 'New'}}"));

        assertThat(tasksOf(workflowEditResult)).hasToString(
            json(
                "[{'name':'a','type':'logger/v1/info'}," +
                    "{'name':'slack_1','type':'logger/v1/info','parameters':{'text':'New'}}," +
                    "{'name':'c','type':'logger/v1/info'}]"));
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
        assertThat(workflowEditResult.created()).isEmpty();
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testKeepsWhatTheReplacementLeavesOut() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(
                "{'label': 'Chat', 'description': 'd', 'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', " +
                    "'metadata': {'ui': {'nodePosition': {'x': 1}}}, 'connections': {'c': 1}, " +
                    "'parameters': {'old': 1}, 'clusterElements': {'model': {'name': 'model_1', 'type': 'm/v1/model'}}}"),
            put("{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', 'label': null, 'parameters': {'userPrompt': 'Hi'}}"));

        assertThat(tasksOf(workflowEditResult)).isEqualTo(
            JsonUtils.readTree(
                json(
                    "[{'label': 'Chat', 'description': 'd', 'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', " +
                        "'metadata': {'ui': {'nodePosition': {'x': 1}}}, 'connections': {'c': 1}, " +
                        "'parameters': {'userPrompt': 'Hi'}, " +
                        "'clusterElements': {'model': {'name': 'model_1', 'type': 'm/v1/model'}}}]")));
        assertThat(workflowEditResult.changed()).containsExactly("aiAgent_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "loop_1", "condition_1", "parallel_1", "forkJoin_1", "onError_1", "graph_1", "branch_1"
    })
    void testKeepsTheTaskSlotsTheReplacementLeavesOut(String name) {
        JsonNode taskJsonNode = findTask(JsonUtils.readTree(DEFINITION), name);

        ObjectNode expectedParameters = (ObjectNode) taskJsonNode.get("parameters")
            .deepCopy();

        WorkflowEditResult workflowEditResult = apply(
            put("{'name': '%s', 'type': '%s', 'parameters': {'note': 1}}".formatted(
                name, taskJsonNode.get("type")
                    .asString())));

        assertThat(parameters(workflowEditResult, name)).isEqualTo(expectedParameters.put("note", 1));
        assertThat(workflowEditResult.changed()).containsExactly(name);
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testKeepsTheTaskOfAnEachTheReplacementLeavesOut() {
        WorkflowEditResult workflowEditResult = edit(
            tasks("{'name': 'each_1', 'type': 'each/v1', 'parameters': {'items': 1, 'iteratee': " + task("a") + "}}"),
            put("{'name': 'each_1', 'type': 'each/v1', 'parameters': {'items': 2}}"));

        assertThat(parameters(workflowEditResult, "each_1")).isEqualTo(
            JsonUtils.readTree("{\"items\": 2, \"iteratee\": " + task("a") + "}"));
    }

    @Test
    void testReplacesASlotTheTaskNames() {
        WorkflowEditResult workflowEditResult = apply(
            put("{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': []}}"));

        assertThat(workflowEditResult.removed()).containsExactly("gmail_1");
        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.modified()).isTrue();
    }

    @Test
    void testRefusesATypeChangeThatDropsNodes() {
        assertRefused(
            "operations[0]: changing the type of 'condition_1' would drop 'gmail_1'; remove them first",
            put("{'name': 'condition_1', 'type': 'slack/v1/send'}"));
        assertRefused(
            "operations[0]: changing the type of 'aiAgent_1' would drop 'model_1'; remove them first",
            put("{'name': 'aiAgent_1', 'type': 'slack/v1/send'}"));
    }

    @Test
    void testChangesTheTypeWhenTheNestedTaskGoesAlong() {
        WorkflowEditResult workflowEditResult = apply(
            put(
                "{'name': 'condition_1', 'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'gmail_1', " +
                    "'type': 'gmail/v1/sendEmail'}]}}"));

        assertThat(workflowEditResult.changed()).containsExactlyInAnyOrder("condition_1", "gmail_1");
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testDropsTypeSpecificFieldsWhenTheTypeChanges() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(
                "{'label': 'L', 'description': 'd', 'name': 'a_1', 'type': 'slack/v1/send', 'connections': {'c': 1}, " +
                    "'maxRetries': 2, 'parameters': {'old': 1}, 'metadata': {'ui': {'nodePosition': {'x': 1}, " +
                    "'dynamicPropertyTypes': {'old': 'STRING'}}}}"),
            put("{'name': 'a_1', 'type': 'gmail/v1/send', 'parameters': {'new': 1}}"));

        assertThat(tasksOf(workflowEditResult)).isEqualTo(
            JsonUtils.readTree(
                json(
                    "[{'label': 'L', 'description': 'd', 'name': 'a_1', 'type': 'gmail/v1/send', " +
                        "'parameters': {'new': 1}, 'metadata': {'ui': {'nodePosition': {'x': 1}}}}]")));
    }

    @Test
    void testKeepsClusterElementsWhenOnlyTheActionChanges() {
        WorkflowEditResult workflowEditResult = apply(put("{'name': 'aiAgent_1', 'type': 'aiAgent/v1/streamChat'}"));

        assertThat(workflowEditResult.changed()).containsExactly("aiAgent_1");
        assertThat(workflowEditResult.removed()).isEmpty();
        assertThat(parameters(workflowEditResult, "model_1")).hasToString("{\"model\":\"old\"}");
    }

    @Test
    void testKeepsTheRoutingOfAGraph() {
        stubGraphDefinitions();

        String definition = graph("\"startNode\": \"b\", \"transitions\": [{\"from\": \"a\", \"to\": \"b\"}, " +
            "{\"from\": \"a\", \"to\": \"c\"}]");

        JsonNode parametersJsonNode = parameters(
            edit(definition, put("{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {'maxTransitions': 5}}")),
            "graph_1");

        assertThat(parametersJsonNode.get("transitions")).hasSize(2);
        assertThat(parametersJsonNode.get("nodes")).hasSize(3);
        assertThat(parametersJsonNode.get("startNode")
            .asString()).isEqualTo("b");

        assertThat(
            parameters(
                edit(definition, put("{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {'transitions': []}}")),
                "graph_1").get("transitions")).isEmpty();

        WorkflowEditResult workflowEditResult = edit(
            definition,
            put(
                "{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {'nodes': [" + task("a") + ", " + task("c") +
                    "]}}"));

        assertThat(parameters(workflowEditResult, "graph_1").get("transitions"))
            .hasToString("[{\"from\":\"a\",\"to\":\"c\"}]");
        assertThat(parameters(workflowEditResult, "graph_1").has("startNode")).isFalse();
        assertThat(workflowEditResult.removed()).containsExactly("b");
        assertThat(workflowEditResult.warnings())
            .containsExactly("graph_1: 'b' was its start node; it now starts at 'a'");
    }

    @Test
    void testDropsTheTransitionsOfEveryNodeAReplacedGraphLoses() {
        String definition = graph(
            "\"transitions\": [{\"from\": \"a\", \"to\": \"b\"}, {\"from\": \"a\", \"to\": \"c\"}]");

        WorkflowEditResult workflowEditResult = edit(
            definition,
            put("{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {'nodes': [" + task("a") + "]}}"));

        assertThat(parameters(workflowEditResult, "graph_1").get("transitions")).isEmpty();
        assertThat(workflowEditResult.removed()).containsExactly("b", "c");
    }

    @Test
    void testLeavesTheTransitionsAReplacedGraphBrings() {
        WorkflowEditResult workflowEditResult = edit(
            graph("\"other\": 1"),
            put(
                "{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {'nodes': [" + task("a") +
                    "], 'transitions': [{'from': 'a', 'to': 'b'}]}}"));

        assertThat(parameters(workflowEditResult, "graph_1").get("transitions")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "logger/v1/info", "condition/v1", "graph/v1"
    })
    void testReplacesATaskWithoutParameters(String type) {
        String definition = tasks("{'name': 'a_1', 'type': '" + type + "', 'parameters': null}");
        String task = "{'name': 'a_1', 'type': '" + type + "', 'label': 'New'}";

        assertThat(edit(definition, put(task)).changed()).containsExactly("a_1");
    }

    @Test
    void testRefusesToAddToASlotThatHoldsNoList() {
        String definition = tasks(
            "{'name': 'branch_1', 'type': 'branch/v1', 'parameters': {'cases': {}, 'default': '=x'}}");

        assertThatThrownBy(() -> edit(definition, put(X, caseOf("branch_1", "cases", "a"))))
            .hasMessage("operations[0]: 'cases' of 'branch_1' is not a list");
        assertThatThrownBy(() -> edit(definition, put(X, parent("branch_1", "default", null))))
            .hasMessage("operations[0]: 'default' of 'branch_1' is not a list");
    }

    @Test
    void testRefusesAPositionForAnExistingTask() {
        assertRefused(
            "operations[0]: 'slack_1' already exists; a replaced task keeps its place, so leave out position",
            put("{'name': 'slack_1', 'type': 'slack/v1/send'}", after("bare_1")));
    }

    @Test
    void testRefusesAnUnknownParameterOfThePutTask() {
        stubActionProperties();

        assertRefused(
            "operations[0]: 'slack_9' has no parameter 'txt'; it has " + slackParameterNames(),
            put("{'name': 'slack_9', 'type': 'slack/v1/sendChannelMessage', 'parameters': {'txt': 'x'}}"));

        WorkflowEditResult workflowEditResult = apply(
            put("{'name': 'slack_1', 'type': 'slack/v1/sendChannelMessage', 'parameters': {'count': 1}}"));

        assertThat(parameters(workflowEditResult, "slack_1")).hasToString("{\"count\":1}");
    }

    @Test
    void testChecksTheParametersOfATaskNestedInThePutTask() {
        stubActionProperties();

        assertRefused(
            "operations[0]: 'slack_9' has no parameter 'txt'; it has " + slackParameterNames(),
            put(
                "{'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'slack_9', " +
                    "'type': 'slack/v1/sendChannelMessage', 'parameters': {'txt': 'x'}}]}}"));
    }

    @Test
    void testChecksParametersAgainstTheNewType() {
        stubActionProperties();

        assertThatThrownBy(
            () -> edit(
                tasks("{'name': 'a_1', 'type': 'http/v1/get', 'parameters': {'uri': 'x'}}"),
                put("{'name': 'a_1', 'type': 'slack/v1/sendChannelMessage'}"),
                new SetParameters("a_1", Map.of("uri", "y"))))
                    .hasMessageStartingWith("operations[1]: 'a_1' has no parameter 'uri'; it has ");
    }

    @Test
    void testDoesNotWarnAboutTheDependentsAPutTaskGives() {
        stubActionProperties(List.of(property("channel"), property("thread", "channel")));

        assertThat(
            edit(
                DEPENDENTS_DEFINITION,
                put(
                    "{'name': 'slack_1', 'type': 'slack/v1/sendChannelMessage', " +
                        "'parameters': {'channel': 'B', 'thread': '2'}}")).warnings()).isEmpty();
        assertThat(
            edit(
                DEPENDENTS_DEFINITION,
                put(
                    "{'name': 'slack_1', 'type': 'slack/v1/sendChannelMessage', " +
                        "'parameters': {'channel': 'B', 'thread': '1'}}")).warnings())
                            .containsExactly("slack_1: " + THREAD_WARNING);
    }

    @Test
    void testRefusesANameOfATriggerOrClusterElement() {
        assertRefused(
            "operations[0]: 'model_1' is a cluster element, not a task; use PUT_CLUSTER_ELEMENT",
            put("{'name': 'model_1', 'type': 'a/v1/b'}"));
        assertRefused(
            "operations[0]: 'trigger_1' is a trigger, not a task", put("{'name': 'trigger_1', 'type': 'a/v1/b'}"));
    }

    @Test
    void testRefusesABadTask() {
        assertRefused("operations[0]: task needs type", put("{'name': 'a_1'}"));
        assertRefused(
            "operations[0]: 'b_1' needs type",
            put("{'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'b_1'}]}}"));
        assertRefused(
            "operations[0]: a node nested in 'a_1' needs type",
            put("{'name': 'a_1', 'type': 'aiAgent/v1/chat', 'clusterElements': {'model': {'label': 'x'}}}"));
        assertRefused(
            "operations[0]: parameters of the task must be an object", put("{'type': 'a/v1/b', 'parameters': 'x'}"));
        assertRefused(
            "operations[0]: 'caseTrue' of 'condition_9' takes a list of tasks",
            put("{'name': 'condition_9', 'type': 'condition/v1', 'parameters': {'caseTrue': {'type': 'a/v1/b'}}}"));
        assertRefused(
            "operations[0]: 'iteratee' of the task takes one task",
            put("{'type': 'each/v1', 'parameters': {'iteratee': []}}"));
        assertRefused(
            "operations[0]: 'branches' of the task takes a list of task lists",
            put("{'type': 'fork-join/v1', 'parameters': {'branches': [{'type': 'a/v1/b'}]}}"));
        assertRefused(
            "operations[0]: 'cases' of the task takes a list of cases with key and tasks",
            put("{'type': 'branch/v1', 'parameters': {'cases': {'a': []}}}"));
        assertRefused(
            "operations[0]: 'condition_9' has no parameter 'tasks'; its nested tasks are in caseTrue, caseFalse",
            put("{'name': 'condition_9', 'type': 'condition/v1', 'parameters': {'tasks': []}}"));
    }

    @Test
    void testAppliesLaterOperationsToTheReplacedTask() {
        WorkflowEditResult workflowEditResult = apply(
            new SetParameters("bare_1", Map.of("uri", "1")),
            put("{'name': 'bare_1', 'type': 'http/v1/get', 'parameters': {'uri': '2'}}"),
            new SetParameters("bare_1", Map.of("uri", "3")));

        assertThat(parameters(workflowEditResult, "bare_1")).hasToString("{\"uri\":\"3\"}");
        assertThat(workflowEditResult.changed()).containsExactly("bare_1");
    }

    @Test
    void testAppliesLaterOperationsToANestedTaskOfAReplacedParent() {
        WorkflowEditResult workflowEditResult = apply(
            new SetParameters("gmail_1", Map.of("to", "1")),
            put(
                "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [{'name': 'gmail_1', " +
                    "'type': 'gmail/v1/sendEmail', 'parameters': {'to': '2'}}]}}"),
            new SetParameters("gmail_1", Map.of("to", "3")));

        assertThat(parameters(workflowEditResult, "gmail_1")).hasToString("{\"to\":\"3\"}");
    }

    @Test
    void testASecondPutReplacesTheFirst() {
        WorkflowEditResult workflowEditResult = apply(
            put("{'name': 'new_1', 'type': 'http/v1/get', 'parameters': {'uri': '1'}}"),
            put("{'name': 'new_1', 'type': 'http/v1/get', 'parameters': {'uri': '2'}}"));

        assertThat(parameters(workflowEditResult, "new_1")).hasToString("{\"uri\":\"2\"}");
        assertThat(workflowEditResult.created()).containsExactly("new_1");
        assertThat(workflowEditResult.changed()).isEmpty();
    }

    @Test
    void testAddsATaskAfterAndBeforeANode() {
        assertThat(names(tasksOf(edit(tasks(task("a"), task("b")), put(X, after("a")))))).containsExactly(
            "a", "x_1", "b");
        assertThat(names(tasksOf(edit(tasks(task("a"), task("b")), put(X, before("a")))))).containsExactly(
            "x_1", "a", "b");
        assertThat(names(tasksOf(apply(put(X, after("trigger_1"))))).getFirst()).isEqualTo("x_1");

        String definition = tasks(
            "{'name': 'loop_1', 'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'condition_1', " +
                "'type': 'condition/v1', 'parameters': {'caseFalse': [" + task("a") + "]}}]}}");

        assertThat(names(parameters(edit(definition, put(X, after("a"))), "condition_1").get("caseFalse")))
            .containsExactly("a", "x_1");
        assertThat(names(tasksOf(edit("{\"label\": \"Empty\"}", put(X))))).containsExactly("x_1");
    }

    @Test
    void testGeneratesNames() {
        String definition = "{\"inputs\": [{\"name\": \"gmail_4\"}], \"tasks\": [%s, %s]}".formatted(
            task("slack_2"), task("gmail_1"));

        assertThat(
            edit(
                definition, put("{'type': 'slack/v1/send'}"), put("{'type': 'gmail/v1/send'}"),
                put("{'type': 'fork-join/v1'}"), new RemoveNode("slack_2"), put("{'type': 'slack/v1/send'}"))
                    .created()).containsExactly("slack_3", "gmail_5", "forkJoin_1", "slack_4");
    }

    @Test
    void testNamesEveryNamelessNodeInTheTask() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(task("slack_1")),
            put(
                "{'type': 'loop/v1', 'parameters': {'iteratee': [{'type': 'slack/v1/send'}, " +
                    "{'name': 'slack_7', 'type': 'slack/v1/send'}, {'type': 'aiAgent/v1/chat', 'clusterElements': " +
                    "{'model': {'type': 'openAi/v1/model'}, 'tools': [{'type': 'slack/v1/send'}]}}]}}"));

        assertThat(workflowEditResult.created()).containsExactly(
            "loop_1", "slack_8", "slack_7", "aiAgent_1", "openAi_1", "slack_9");
    }

    @Test
    void testRefusesANameInUse() {
        assertRefused(
            "operations[0]: the name 'gmail_1' is already used",
            put("{'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'gmail_1', 'type': 'a/v1/b'}]}}"));
        assertRefused(
            "operations[0]: the name 'b_1' is already used",
            put(
                "{'type': 'loop/v1', 'parameters': {'iteratee': [{'name': 'b_1', 'type': 'a/v1/b'}, " +
                    "{'name': 'b_1', 'type': 'a/v1/b'}]}}"));
        assertThatThrownBy(() -> edit("{\"inputs\": [{\"name\": \"x_1\"}]}", put(X)))
            .hasMessage("operations[0]: the name 'x_1' is already used");
    }

    @Test
    void testMovesATaskByRemovingAndPuttingIt() {
        String definition = tasks(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [" + X + ", " + task("a") +
                "], 'caseFalse': []}}");

        WorkflowEditResult workflowEditResult = edit(
            definition, new RemoveNode("x_1"), put(X, parent("condition_1", "caseFalse", null)));

        assertThat(workflowEditResult.changed()).containsExactly("x_1");
        assertThat(workflowEditResult.created()).isEmpty();
        assertThat(workflowEditResult.removed()).isEmpty();
        assertThat(workflowEditResult.modified()).isTrue();

        workflowEditResult = edit(definition, new RemoveNode("x_1"), put(X, after("a")));

        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.modified()).isTrue();
    }

    @Test
    void testUsesTheTitleAsLabel() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);

        when(componentDefinition.getTitle()).thenReturn("Slack");
        when(componentDefinitionService.getComponentDefinition("slack", 1)).thenReturn(componentDefinition);
        when(taskDispatcherDefinition.getTitle()).thenReturn("Loop");
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("loop", 1))
            .thenReturn(taskDispatcherDefinition);

        WorkflowEditResult workflowEditResult = edit(
            tasks(),
            put(
                "{'type': 'loop/v1', 'parameters': {'iteratee': [{'type': 'slack/v1/send'}, " +
                    "{'type': 'slack/v1/send', 'label': 'Mine'}, {'type': 'other/v1/send'}]}}"));

        JsonNode loopJsonNode = tasksOf(workflowEditResult).get(0);

        assertThat(loopJsonNode.get("label")
            .asString()).isEqualTo("Loop");
        assertThat(loopJsonNode.at("/parameters/iteratee/0/label")
            .asString()).isEqualTo("Slack");
        assertThat(loopJsonNode.at("/parameters/iteratee/1/label")
            .asString()).isEqualTo("Mine");
        assertThat(loopJsonNode.at("/parameters/iteratee/2")
            .has("label")).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "condition|{\"caseTrue\":[],\"caseFalse\":[]}", "branch|{\"cases\":[],\"default\":[]}",
        "loop|{\"iteratee\":[]}", "map|{\"iteratee\":[]}", "each|{}", "parallel|{\"tasks\":[]}",
        "fork-join|{\"branches\":[]}", "on-error|{\"main-branch\":[],\"on-error-branch\":[]}",
        "graph|{\"nodes\":[]}"
    })
    void testAddsTheEmptySlotsOfADispatcher(String type, String parameters) {
        WorkflowEditResult workflowEditResult = edit(tasks(), put("{'name': 'd_1', 'type': '" + type + "/v1'}"));

        assertThat(tasksOf(workflowEditResult).get(0)
            .path("parameters")).isEqualTo(
                type.equals("each") ? MissingNode.getInstance() : JsonUtils.readTree(parameters));
    }

    @Test
    void testLaterOperationsUseTheAddedTask() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(), put("{'name': 'condition_2', 'type': 'condition/v1'}"),
            put("{'name': 'http_1', 'type': 'http/v1/get'}", parent("condition_2", "caseTrue", null)),
            new SetParameters("http_1", Map.of("uri", "x")));

        assertThat(parameters(workflowEditResult, "http_1")).hasToString("{\"uri\":\"x\"}");
        assertThat(workflowEditResult.created()).containsExactly("condition_2", "http_1");
    }

    @Test
    void testAddsABranchCase() {
        String definition = tasks(
            "{'name': 'branch_1', 'type': 'branch/v1', 'parameters': {'cases': [{'key': 1, 'tasks': []}, {'key': 'b'}]}}");

        assertThat(
            parameters(
                edit(
                    definition, put(X, caseOf("branch_1", "cases", "1")),
                    put("{'name': 'y_1', 'type': 'a/v1/b'}", caseOf("branch_1", "cases", "b")),
                    put("{'name': 'z_1', 'type': 'a/v1/b'}", caseOf("branch_1", "cases", "c"))),
                "branch_1").get("cases")).isEqualTo(
                    JsonUtils.readTree(
                        json(
                            "[{'key': 1, 'tasks': [" + X + "]}, {'key': 'b', 'tasks': [{'name': 'y_1', " +
                                "'type': 'a/v1/b'}]}, {'key': 'c', 'tasks': [{'name': 'z_1', 'type': 'a/v1/b'}]}]")));
        assertThatThrownBy(() -> edit(definition, put(X, caseOf("branch_1", "cases", "default"))))
            .hasMessage("operations[0]: use slot 'default' of 'branch_1' for its default tasks");
    }

    @Test
    void testStartsAForkJoinBranch() {
        String definition = forkJoin("[[%s], [%s], [%s]]");

        assertThat(
            parameters(edit(definition, put(X, branchOf("forkJoin_1", 3))), "forkJoin_1").get("branches")).hasSize(4);
        assertThatThrownBy(() -> edit(definition, put(X, branchOf("forkJoin_1", 4))))
            .hasMessage("operations[0]: branchIndex 4 is past the end; 'forkJoin_1' has 3 branch(es)");
    }

    @Test
    void testKeepsForkJoinBranchesUntilTheEnd() {
        WorkflowEditResult workflowEditResult = edit(
            forkJoin("[[%s], [%s], [%s]]"), new RemoveNode("a"), put(X, branchOf("forkJoin_1", 2)));

        assertThat(parameters(workflowEditResult, "forkJoin_1").get("branches")).isEqualTo(
            JsonUtils.readTree("[[%s], [%s, %s]]".formatted(task("b"), task("c"), json(X))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "loop", "map"
    })
    void testAddsToAnIterateeWrittenAsOneTask(String type) {
        String definition = tasks(
            "{'name': 'l_1', 'type': '" + type + "/v1', 'parameters': {'iteratee': " + task("a") + "}}");

        assertThat(names(parameters(edit(definition, put(X, parent("l_1", "iteratee", null))), "l_1").get("iteratee")))
            .containsExactly("a", "x_1");
        assertThat(names(parameters(edit(definition, put(X, before("a"))), "l_1").get("iteratee")))
            .containsExactly("x_1", "a");
    }

    @Test
    void testGeneratesNoNameThatALaterTaskOfTheCallBrings() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(task("logger_1")), put("{'type': 'logger/v1/info', 'parameters': {'text': 'A'}}"),
            put("{'name': 'logger_2', 'type': 'logger/v1/info', 'parameters': {'text': 'B'}}"));

        assertThat(workflowEditResult.created()).containsExactly("logger_3", "logger_2");
        assertThat(parameters(workflowEditResult, "logger_3")).hasToString("{\"text\":\"A\"}");
    }

    @Test
    void testFillsAnIterateeTheEditorEmptied() {
        String each = tasks("{'name': 'each_1', 'type': 'each/v1', 'parameters': {'iteratee': {}}}");
        String loop = tasks("{'name': 'loop_1', 'type': 'loop/v1', 'parameters': {'iteratee': {}}}");

        assertThat(parameters(edit(each, put(task("a"), parent("each_1", null, null))), "each_1").get("iteratee"))
            .isEqualTo(JsonUtils.readTree(task("a")));
        assertThat(parameters(edit(loop, put(task("a"), parent("loop_1", null, null))), "loop_1").get("iteratee"))
            .isEqualTo(JsonUtils.readTree("[" + task("a") + "]"));
    }

    @Test
    void testKeepsWhatANestedTaskOfTheReplacementLeavesOut() {
        String definition = tasks(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [{'label': 'Mine', " +
                "'name': 'loop_1', 'type': 'loop/v1', 'metadata': {'m': 1}, 'parameters': {'items': 1, " +
                "'iteratee': [" + task("a") + "]}}, {'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', " +
                "'clusterElements': {'model': {'name': 'model_1', 'type': 'm/v1/model'}}}], 'caseFalse': []}}");

        WorkflowEditResult workflowEditResult = edit(
            definition,
            put(
                "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [{'name': 'loop_1', " +
                    "'type': 'loop/v1', 'parameters': {'items': 2}}, {'name': 'aiAgent_1', " +
                    "'type': 'aiAgent/v1/chat'}]}}"));

        assertThat(tasksOf(workflowEditResult)).isEqualTo(
            JsonUtils.readTree(definition.replace("\"items\": 1", "\"items\": 2"))
                .get("tasks"));
        assertThat(workflowEditResult.changed()).containsExactly("loop_1");
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testRefusesATypeChangeOfANestedTaskThatDropsNodes() {
        String definition = tasks(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [{'name': 'loop_1', " +
                "'type': 'loop/v1', 'parameters': {'iteratee': [" + task("a") + "]}}]}}");
        PutTask putTask = put(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [" + task("loop_1") + "]}}");

        assertThatThrownBy(() -> edit(definition, putTask))
            .hasMessage("operations[0]: changing the type of 'loop_1' would drop 'a'; remove them first");
    }

    @Test
    void testRefusesANestedTaskThatIsAlsoInASlotTheReplacementKeeps() {
        String definition = tasks(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [], 'caseFalse': [" +
                task("a") + "]}}");
        PutTask putTask = put(
            "{'name': 'condition_1', 'type': 'condition/v1', 'parameters': {'caseTrue': [" + task("a") + "]}}");

        assertThatThrownBy(() -> edit(definition, putTask)).hasMessage("operations[0]: the name 'a' is already used");
    }

    @Test
    void testKeepsTheStartNodeOfAReplacedGraph() {
        String nodes = "'nodes': [" + X + ", " + task("a") + ", " + task("b") + ", " + task("c") + "]";
        String definition = graph("\"transitions\": [{\"from\": \"a\", \"to\": \"b\"}]");

        assertThat(
            parameters(
                edit(definition, put("{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {" + nodes + "}}")),
                "graph_1").get("startNode")
                    .asString()).isEqualTo("a");

        WorkflowEditResult workflowEditResult = edit(
            definition,
            put(
                "{'name': 'graph_1', 'type': 'graph/v1', 'parameters': {" + nodes +
                    ", 'transitions': [{'from': 'x_1', 'to': 'a'}]}}"));

        assertThat(parameters(workflowEditResult, "graph_1").has("startNode")).isFalse();
        assertThat(workflowEditResult.warnings())
            .contains("graph_1: 'a' was its start node; it now starts at 'x_1'");
    }

    @Test
    void testKeepsTheClusterElementSlotsTheReplacementLeavesOut() {
        WorkflowEditResult workflowEditResult = edit(
            tasks(
                "{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', 'clusterElements': {'model': {'name': 'model_1', " +
                    "'type': 'm/v1/model'}, 'tools': [{'name': 'old_1', 'type': 't/v1/tool'}]}}"),
            put(
                "{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', 'clusterElements': {'model': null, " +
                    "'tools': [{'name': 'new_1', 'type': 't/v1/tool'}]}}"));

        assertThat(workflowEditResult.created()).containsExactly("new_1");
        assertThat(workflowEditResult.removed()).containsExactly("old_1");
        assertThat(findTask(JsonUtils.readTree(workflowEditResult.definition()), "model_1")).isNotNull();
    }

    private void stubGraphDefinitions() {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        TaskDispatcherDefinition taskDispatcherDefinition = mock(TaskDispatcherDefinition.class);

        doReturn(List.of(property("text"))).when(actionDefinition)
            .getProperties();
        doReturn(List.of()).when(taskDispatcherDefinition)
            .getProperties();

        when(actionDefinitionService.getActionDefinition("logger", 1, "info")).thenReturn(actionDefinition);
        when(taskDispatcherDefinitionService.getTaskDispatcherDefinition("graph", 1))
            .thenReturn(taskDispatcherDefinition);
    }

    @Test
    void testRefusesASecondTaskInEach() {
        String definition = tasks(
            "{'name': 'each_1', 'type': 'each/v1', 'parameters': {'iteratee': " + task("slack_1") + "}}");
        String message = "operations[0]: 'each_1' holds one task, 'slack_1'; replace or remove it";

        assertThatThrownBy(() -> edit(definition, put(X, parent("each_1", "iteratee", null)))).hasMessage(message);
        assertThatThrownBy(() -> edit(definition, put(X, after("slack_1")))).hasMessage(message);
        assertThatThrownBy(() -> edit(definition, put(X, before("slack_1")))).hasMessage(message);
        assertThat(
            edit(definition, new RemoveNode("slack_1"), put(X, parent("each_1", null, null))).created())
                .containsExactly("x_1");
    }

    @Test
    void testKeepsTheStartNodeOfAGraph() {
        assertThat(
            parameters(edit(graph("\"other\": 1"), put(X, parent("graph_1", "nodes", 0))), "graph_1").get("startNode")
                .asString()).isEqualTo("a");
        assertThat(
            parameters(
                edit(graph("\"startNode\": \"c\""), put(X, before("a"))), "graph_1").get("startNode")
                    .asString()).isEqualTo("c");
        assertThat(
            parameters(edit(graph("\"other\": 1"), put(X, after("a"))), "graph_1").has("startNode")).isFalse();

        WorkflowEditResult workflowEditResult = edit(
            graph("\"other\": 1"), new RemoveNode("a"), put(task("a"), before("b")));

        assertThat(parameters(workflowEditResult, "graph_1").has("startNode")).isFalse();
        assertThat(workflowEditResult.modified()).isFalse();
        assertThat(workflowEditResult.warnings()).isEmpty();
    }

    @Test
    void testWarnsAboutAnUnreachableGraphNode() {
        stubGraphDefinitions();

        String warning = "graph_1: no transition leads to 'x_1'; set 'transitions'";
        PutTask putTask = put(X, parent("graph_1", "nodes", null));

        assertThat(edit(graph("\"other\": 1"), putTask).warnings()).containsExactly(warning);
        assertThat(
            edit(
                graph("\"other\": 1"), putTask,
                new SetParameters("graph_1", Map.of("transitions", List.of(Map.of("from", "a", "to", "x_1")))))
                    .warnings()).noneMatch(warning::equals);
        assertThat(
            edit(graph("\"transitions\": [{\"from\": \"a\", \"to\": \"=trigger_1.next\"}]"), putTask).warnings())
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("badPositions")
    void testRefusesABadPosition(String message, TaskPosition taskPosition) {
        assertRefused("operations[0]: " + message, put(X, taskPosition));
    }

    static List<Arguments> badPositions() {
        return List.of(
            Arguments.of(
                "position takes only one of after, before and parent",
                new TaskPosition("slack_1", "bare_1", null, null, null, null, null)),
            Arguments.of(
                "position takes only one of after, before and parent",
                new TaskPosition("slack_1", null, "loop_1", "iteratee", null, null, null)),
            Arguments.of(
                "slot, index, caseKey and branchIndex of position need parent",
                new TaskPosition(null, null, null, null, 0, null, null)),
            Arguments.of(
                "slot, index, caseKey and branchIndex of position need parent",
                new TaskPosition("slack_1", null, null, null, 0, null, null)),
            Arguments.of("position needs slot; 'condition_1' has caseTrue, caseFalse",
                parent("condition_1", null, null)),
            Arguments.of(
                "'condition_1' has no slot 'tasks'; it has caseTrue, caseFalse", parent("condition_1", "tasks", null)),
            Arguments.of("'slack_1' holds no nested tasks", parent("slack_1", "tasks", null)),
            Arguments.of("'trigger_1' holds no nested tasks", parent("trigger_1", "tasks", null)),
            Arguments.of("'model_1' holds no nested tasks", parent("model_1", "tasks", null)),
            Arguments.of("index 2 is past the end; the list has 1 task(s)", parent("loop_1", "iteratee", 2)),
            Arguments.of("index 2 is past the end; the list has 1 task(s)", parent("loop_1", null, 2)),
            Arguments.of("index cannot be negative", parent("loop_1", "iteratee", -1)),
            Arguments.of("slot 'iteratee' takes no caseKey", caseOf("loop_1", "iteratee", "a")),
            Arguments.of(
                "slot 'iteratee' takes no branchIndex",
                new TaskPosition(null, null, "loop_1", "iteratee", null, null, 0)),
            Arguments.of("slot 'cases' needs caseKey", parent("branch_1", "cases", null)),
            Arguments.of("slot 'branches' needs branchIndex", parent("forkJoin_1", "branches", null)),
            Arguments.of("'model_1' is a cluster element, not a task", after("model_1")),
            Arguments.of("nothing can run before the trigger 'trigger_1'; use after", before("trigger_1")),
            Arguments.of("node 'nothing_at_all' not found", after("nothing_at_all")),
            Arguments.of("node 'nothing_at_all' not found", parent("nothing_at_all", "tasks", null)));
    }

    private WorkflowEditResult edit(String definition, WorkflowOperation... workflowOperations) {
        return workflowEditFacade.applyOperations(definition, List.of(workflowOperations));
    }

    private static String json(String json) {
        return json.replace('\'', '"');
    }

    private static String tasks(String... tasks) {
        return json("{'tasks': [" + String.join(", ", tasks) + "]}");
    }

    private static JsonNode tasksOf(WorkflowEditResult workflowEditResult) {
        return JsonUtils.readTree(workflowEditResult.definition())
            .get("tasks");
    }

    private static JsonNode findTask(JsonNode definitionJsonNode, String name) {
        return WorkflowNodes.locate(definitionJsonNode, name)
            .jsonNode();
    }

    private static List<String> names(JsonNode tasksJsonNode) {
        return tasksJsonNode.valueStream()
            .map(
                taskJsonNode -> taskJsonNode.get("name")
                    .asString())
            .toList();
    }

    private static PutTask put(String task) {
        return put(task, null);
    }

    private static PutTask put(String task, @Nullable TaskPosition taskPosition) {
        return new PutTask(JsonUtils.readMap(json(task)), taskPosition);
    }

    private static TaskPosition after(String name) {
        return new TaskPosition(name, null, null, null, null, null, null);
    }

    private static TaskPosition before(String name) {
        return new TaskPosition(null, name, null, null, null, null, null);
    }

    private static TaskPosition parent(String name, @Nullable String slot, @Nullable Integer index) {
        return new TaskPosition(null, null, name, slot, index, null, null);
    }

    private static TaskPosition caseOf(String name, String slot, String caseKey) {
        return new TaskPosition(null, null, name, slot, null, caseKey, null);
    }

    private static TaskPosition branchOf(String name, int branchIndex) {
        return new TaskPosition(null, null, name, "branches", null, null, branchIndex);
    }

    private static String task(String name) {
        return "{\"name\": \"%s\", \"type\": \"logger/v1/info\"}".formatted(name);
    }

    @Test
    void testAddsAnElementToAListSlot() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION, putElement("aiAgent_1", "tools", "{'name': 'gmail_1', 'type': 'gmail/v1/sendEmail'}"));

        assertThat(names(slot(workflowEditResult, "aiAgent_1", "tools"))).containsExactly("slack_1", "gate_1",
            "gmail_1");
        assertThat(workflowEditResult.created()).containsExactly("gmail_1");
        assertThat(workflowEditResult.changed()).isEmpty();
        assertThat(workflowEditResult.removed()).isEmpty();
        assertThat(workflowEditResult.modified()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", ", 'clusterElements': null", ", 'clusterElements': {}", ", 'clusterElements': {'tools': null}",
        ", 'clusterElements': {'tools': []}"
    })
    void testCreatesTheSlotsThatAreMissing(String clusterElements) {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            tasks("{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat'" + clusterElements + "}"),
            putElement("aiAgent_1", "tools", "{'name': 'slack_1', 'type': 'slack/v1/sendMessage'}"),
            putElement("aiAgent_1", "model", "{'name': 'model_1', 'type': 'openAi/v1/model'}"));

        assertThat(slot(workflowEditResult, "aiAgent_1", "tools")
            .isArray()).isTrue();
        assertThat(names(slot(workflowEditResult, "aiAgent_1", "tools"))).containsExactly("slack_1");
        assertThat(slot(workflowEditResult, "aiAgent_1", "model")
            .path("name")
            .asString()).isEqualTo("model_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "null", "{}", "[]"
    })
    void testFillsAnEmptySingleSlot(String empty) {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            tasks("{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', 'clusterElements': {'model': " + empty + "}}"),
            putElement("aiAgent_1", "model", "{'name': 'model_1', 'type': 'openAi/v1/model'}"));

        assertThat(slot(workflowEditResult, "aiAgent_1", "model")
            .path("name")
            .asString()).isEqualTo("model_1");
    }

    @Test
    void testKeepsAnElementThatSitsInAListSlotWithoutAList() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            tasks(
                "{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', 'clusterElements': {'tools': {'name': 'a_1', " +
                    "'type': 'a/v1/b'}}}"),
            putElement("aiAgent_1", "tools", "{'name': 'slack_1', 'type': 'slack/v1/sendMessage'}"));

        assertThat(names(slot(workflowEditResult, "aiAgent_1", "tools"))).containsExactly("a_1", "slack_1");
    }

    @Test
    void testAddsAnElementToANestedRoot() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION, putElement("gate_1", "tools", "{'name': 'gmail_1', 'type': 'gmail/v1/sendEmail'}"));

        assertThat(names(slot(workflowEditResult, "gate_1", "tools"))).containsExactly("jira_1", "gmail_1");
        assertThat(workflowEditResult.created()).containsExactly("gmail_1");
    }

    @Test
    void testReplacesAnElementInItsPlace() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION,
            putElement(
                "aiAgent_1", "tools",
                "{'name': 'slack_1', 'type': 'slack/v1/sendMessage', 'parameters': {'channel': 'B'}}"));

        assertThat(names(slot(workflowEditResult, "aiAgent_1", "tools"))).containsExactly("slack_1", "gate_1");
        assertThat(slot(workflowEditResult, "aiAgent_1", "tools")
            .get(0)).isEqualTo(
                JsonUtils.readTree(
                    json(
                        "{'label': 'Team chat', 'name': 'slack_1', 'type': 'slack/v1/sendMessage', " +
                            "'metadata': {'ui': {'nodePosition': {'x': 1}}}, 'parameters': {'channel': 'B'}}")));
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
        assertThat(workflowEditResult.created()).isEmpty();
    }

    @Test
    void testKeepsTheElementsAReplacedElementHolds() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION,
            putElement(
                "aiAgent_1", "tools",
                "{'name': 'gate_1', 'type': 'aiAgentUtils/v1/approvalToolGate', 'parameters': {'note': 1}}"));

        assertThat(names(slot(workflowEditResult, "gate_1", "tools"))).containsExactly("jira_1");
        assertThat(workflowEditResult.changed()).containsExactly("gate_1");
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testSwapsTheModelUnderTheSameName() {
        stubClusterRoots();
        stubComponentTitle("openAi", "OpenAI");
        stubComponentTitle("anthropic", "Anthropic");

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION,
            putElement(
                "aiAgent_1", "model",
                "{'name': 'model_1', 'type': 'anthropic/v1/model', 'parameters': {'model': 'new'}}"));

        assertThat(slot(workflowEditResult, "aiAgent_1", "model")).isEqualTo(
            JsonUtils.readTree(
                json(
                    "{'label': 'Anthropic', 'name': 'model_1', 'type': 'anthropic/v1/model', " +
                        "'parameters': {'model': 'new'}}")));
        assertThat(workflowEditResult.changed()).containsExactly("model_1");
    }

    @Test
    void testKeepsALabelTheUserGaveWhenTheTypeChanges() {
        stubClusterRoots();
        stubComponentTitle("slack", "Slack");
        stubComponentTitle("gmail", "Gmail");

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION, putElement("aiAgent_1", "tools", "{'name': 'slack_1', 'type': 'gmail/v1/sendEmail'}"));

        assertThat(slot(workflowEditResult, "aiAgent_1", "tools")
            .get(0)
            .get("label")
            .asString()).isEqualTo("Team chat");
    }

    @Test
    void testDropsADefaultLabelWhenTheTypeOfATaskChanges() {
        stubComponentTitle("slack", "Slack");
        stubComponentTitle("gmail", "Gmail");

        WorkflowEditResult workflowEditResult = edit(
            tasks("{'label': 'Slack', 'name': 'a_1', 'type': 'slack/v1/send'}"),
            put("{'name': 'a_1', 'type': 'gmail/v1/send'}"));

        assertThat(tasksOf(workflowEditResult).get(0)
            .get("label")
            .asString()).isEqualTo("Gmail");
    }

    @Test
    void testRefusesASecondElementInASingleSlot() {
        stubClusterRoots();

        String message = "operations[0]: 'model' of 'aiAgent_1' already holds 'model_1'; put it under that name to " +
            "replace it";

        assertEditRefused(message, putElement("aiAgent_1", "model", "{'name': 'model_2', 'type': 'openAi/v1/model'}"));
        assertEditRefused(message, putElement("aiAgent_1", "model", "{'type': 'openAi/v1/model'}"));
    }

    @Test
    void testRefusesToReplaceAnElementWithoutAName() {
        stubClusterRoots();

        assertThatThrownBy(
            () -> edit(
                tasks(
                    "{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat', " +
                        "'clusterElements': {'model': {'type': 'openAi/v1/model'}}}"),
                putElement("aiAgent_1", "model", "{'type': 'openAi/v1/model'}")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(
                        "operations[0]: 'model' of 'aiAgent_1' holds an element without a name, which only the " +
                            "complete definition can replace");
    }

    @Test
    void testRefusesATypeOfTheSameComponentWithoutTheFilledSlot() {
        stubClusterRoots();

        assertEditRefused(
            "operations[0]: changing the type of 'gate_1' would drop 'jira_1'; remove them first",
            putElement("aiAgent_1", "tools", "{'name': 'gate_1', 'type': 'aiAgentUtils/v1/todoWriteTool'}"));
    }

    @Test
    void testKeepsTheSlotsATaskTypeOfTheSameComponentHas() {
        stubClusterRoots();

        String store = "{'name': 'store_1', 'type': 'pgVector/v1/load', 'clusterElements': {" +
            "'embedding': {'name': 'embedding_1', 'type': 'openAi/v1/embedding'}%s}}";

        WorkflowEditResult workflowEditResult = edit(
            tasks(store.formatted(", 'documentReader': null")),
            put("{'name': 'store_1', 'type': 'pgVector/v1/search'}"));

        assertThat(slot(workflowEditResult, "store_1", "embedding")
            .path("name")
            .asString()).isEqualTo("embedding_1");

        assertThatThrownBy(
            () -> edit(
                tasks(store.formatted(", 'documentReader': {'name': 'reader_1', 'type': 'pdf/v1/reader'}")),
                put("{'name': 'store_1', 'type': 'pgVector/v1/search'}")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(
                        "operations[0]: changing the type of 'store_1' would drop 'reader_1'; remove them first");
    }

    @Test
    void testRefusesAnUnknownSlot() {
        stubClusterRoots();

        assertEditRefused(
            "operations[0]: 'aiAgent_1' has no cluster element type 'tool'; it has model, tools",
            putElement("aiAgent_1", "tool", "{'type': 'slack/v1/sendMessage'}"));
        assertEditRefused(
            "operations[0]: 'gate_1' has no cluster element type 'model'; it has approvalChannels, tools",
            putElement("gate_1", "model", "{'type': 'openAi/v1/model'}"));
    }

    @ParameterizedTest
    @CsvSource({
        "search,embedding", "load,'documentReader, embedding'", "other,'documentReader, embedding'"
    })
    void testOffersTheSlotsOfTheAction(String action, String slots) {
        stubClusterRoots();

        assertThatThrownBy(
            () -> edit(
                tasks("{'name': 'store_1', 'type': 'pgVector/v1/%s'}".formatted(action)),
                putElement("store_1", "x", "{'type': 'a/v1/b'}")))
                    .hasMessage(
                        "operations[0]: 'store_1' has no cluster element type 'x'; it has " + slots);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "slack_1", "slack_2", "loop_1", "trigger_1"
    })
    void testRefusesANodeWithoutClusterElements(String nodeName) {
        stubClusterRoots();
        stubComponentTitle("slack", "Slack");

        assertEditRefused(
            "operations[0]: '" + nodeName + "' takes no cluster elements",
            putElement(nodeName, "tools", "{'type': 'gmail/v1/sendEmail'}"));
    }

    @Test
    void testRefusesANodeWhoseDefinitionCannotBeRead() {
        assertEditRefused(
            "operations[0]: the definition of 'aiAgent_1' could not be read, so its cluster element types are unknown",
            putElement("aiAgent_1", "tools", "{'type': 'gmail/v1/sendEmail'}"));
    }

    @Test
    void testRefusesToMoveAnElement() {
        stubClusterRoots();

        assertEditRefused(
            "operations[0]: 'slack_1' is in 'tools' of 'aiAgent_1'; to move it, remove it first",
            putElement("gate_1", "tools", "{'name': 'slack_1', 'type': 'slack/v1/sendMessage'}"));
        assertEditRefused(
            "operations[0]: 'model_1' is in 'model' of 'aiAgent_1'; to move it, remove it first",
            putElement("aiAgent_1", "tools", "{'name': 'model_1', 'type': 'openAi/v1/model'}"));
    }

    @Test
    void testRefusesANameOfATaskOrTrigger() {
        stubClusterRoots();

        assertEditRefused(
            "operations[0]: 'slack_2' is a task, not a cluster element; use PUT_TASK",
            putElement("aiAgent_1", "tools", "{'name': 'slack_2', 'type': 'slack/v1/sendMessage'}"));
        assertEditRefused(
            "operations[0]: 'trigger_1' is a trigger, not a cluster element",
            putElement("aiAgent_1", "tools", "{'name': 'trigger_1', 'type': 'slack/v1/sendMessage'}"));
    }

    @Test
    void testRefusesABadElement() {
        stubClusterRoots();

        assertEditRefused(
            "operations[0]: element needs type", putElement("aiAgent_1", "tools", "{'name': 'slack_9'}"));
        assertEditRefused(
            "operations[0]: parameters of the element must be an object",
            putElement("aiAgent_1", "tools", "{'type': 'slack/v1/sendMessage', 'parameters': 'x'}"));
        assertEditRefused(
            "operations[0]: a node nested in the element needs type",
            putElement(
                "aiAgent_1", "tools",
                "{'type': 'aiAgentUtils/v1/approvalToolGate', 'clusterElements': {'tools': [{'label': 'x'}]}}"));
        assertEditRefused(
            "operations[0]: the name 'slack_2' is already used",
            putElement(
                "aiAgent_1", "tools",
                "{'type': 'aiAgentUtils/v1/approvalToolGate', 'clusterElements': {'tools': [{'name': 'slack_2', " +
                    "'type': 'slack/v1/sendMessage'}]}}"));
        assertEditRefused(
            "operations[0]: node 'aiAgent_2' not found; did you mean 'aiAgent_1'?",
            putElement("aiAgent_2", "tools", "{'type': 'slack/v1/sendMessage'}"));
    }

    @Test
    void testNamesAndLabelsTheElement() {
        stubClusterRoots();
        stubComponentTitle("slack", "Slack");

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION,
            putElement(
                "aiAgent_1", "tools",
                "{'type': 'aiAgentUtils/v1/approvalToolGate', 'clusterElements': {'tools': [{'type': " +
                    "'slack/v1/sendMessage'}]}}"),
            putElement("aiAgent_1", "tools", "{'type': 'slack/v1/sendMessage'}"));

        assertThat(workflowEditResult.created()).containsExactly("aiAgentUtils_1", "slack_3", "slack_4");
        assertThat(slot(workflowEditResult, "aiAgent_1", "tools")
            .get(3)).isEqualTo(
                JsonUtils.readTree(json("{'type': 'slack/v1/sendMessage', 'name': 'slack_4', 'label': 'Slack'}")));
    }

    @Test
    void testDoesNotGenerateANameALaterElementBrings() {
        stubClusterRoots();

        assertThat(
            edit(
                AGENT_DEFINITION, putElement("aiAgent_1", "tools", "{'type': 'slack/v1/sendMessage'}"),
                putElement("aiAgent_1", "tools", "{'name': 'slack_3', 'type': 'slack/v1/sendMessage'}")).created())
                    .containsExactly("slack_4", "slack_3");
    }

    @Test
    void testWrapsAToolInAGateInOneCall() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION, new RemoveNode("slack_1"),
            putElement("aiAgent_1", "tools", "{'name': 'gate_2', 'type': 'aiAgentUtils/v1/approvalToolGate'}"),
            putElement(
                "gate_2", "tools",
                "{'name': 'slack_1', 'type': 'slack/v1/sendMessage', 'parameters': {'channel': 'A'}}"));

        assertThat(names(slot(workflowEditResult, "aiAgent_1", "tools"))).containsExactly("gate_1", "gate_2");
        assertThat(names(slot(workflowEditResult, "gate_2", "tools"))).containsExactly("slack_1");
        assertThat(workflowEditResult.created()).containsExactly("gate_2");
        assertThat(workflowEditResult.changed()).containsExactly("slack_1");
        assertThat(workflowEditResult.removed()).isEmpty();
    }

    @Test
    void testAppliesLaterOperationsToThePutElement() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            AGENT_DEFINITION, new SetParameters("slack_1", Map.of("channel", "1")),
            putElement(
                "aiAgent_1", "tools",
                "{'name': 'slack_1', 'type': 'slack/v1/sendMessage', 'parameters': {'channel': '2'}}"),
            new SetParameters("slack_1", Map.of("channel", "3")));

        assertThat(parameters(workflowEditResult, "slack_1")).hasToString("{\"channel\":\"3\"}");
    }

    @Test
    void testAddsElementsToAnAgentPutInTheSameCall() {
        stubClusterRoots();

        WorkflowEditResult workflowEditResult = edit(
            tasks(task("a")), put("{'name': 'aiAgent_1', 'type': 'aiAgent/v1/chat'}"),
            putElement("aiAgent_1", "model", "{'type': 'openAi/v1/model'}"));

        assertThat(workflowEditResult.created()).containsExactly("aiAgent_1", "openAi_1");
    }

    @Test
    void testChecksTheParametersOfThePutElement() {
        stubClusterRoots();
        stubClusterElementProperties();

        assertThat(
            edit(
                AGENT_DEFINITION,
                putElement("aiAgent_1", "tools", "{'type': 'slack/v1/sendMessage', 'parameters': {'chanel': 'A'}}"))
                    .warnings()).singleElement()
                        .asString()
                        .startsWith("slack_3: ")
                        .contains("chanel");
        assertThat(
            edit(
                AGENT_DEFINITION,
                putElement(
                    "aiAgent_1", "tools",
                    "{'name': 'slack_1', 'type': 'slack/v1/sendMessage', 'parameters': {'channel': 'B', " +
                        "'toolName': 'x'}}")).warnings()).isEmpty();
    }

    private void stubClusterRoots() {
        ClusterElementType modelType = new ClusterElementType("MODEL", "model", "Model", true);
        ClusterElementType toolsType = new ClusterElementType("TOOLS", "tools", "Tools", true, false);
        ClusterElementType channelsType = new ClusterElementType(
            "APPROVAL_CHANNELS", "approvalChannels", "Channels", true, false);
        ClusterElementType readerType = new ClusterElementType("DOCUMENT_READER", "documentReader", "Reader");
        ClusterElementType embeddingType = new ClusterElementType("EMBEDDING", "embedding", "Embedding");

        stubClusterRoot("aiAgent", List.of(modelType, toolsType), Map.of(), Map.of("jailbreak", List.of("model")));
        stubClusterRoot(
            "aiAgentUtils", List.of(modelType, channelsType, toolsType), Map.of(),
            Map.of("approvalToolGate", List.of("APPROVAL_CHANNELS", "tools"), "todoWriteTool", List.of()));
        stubClusterRoot(
            "pgVector", List.of(readerType, embeddingType),
            Map.of("search", List.of("EMBEDDING"), "load", List.of("DOCUMENT_READER", "EMBEDDING")), Map.of());
    }

    private void stubClusterRoot(
        String componentName, List<ClusterElementType> clusterElementTypes,
        Map<String, List<String>> actionClusterElementTypes,
        Map<String, List<String>> clusterElementClusterElementTypes) {

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElementTypes()).thenReturn(clusterElementTypes);
        when(componentDefinition.getActionClusterElementTypes()).thenReturn(actionClusterElementTypes);
        when(componentDefinition.getClusterElementClusterElementTypes()).thenReturn(clusterElementClusterElementTypes);
        when(componentDefinitionService.getComponentDefinition(componentName, 1)).thenReturn(componentDefinition);
    }

    private void stubComponentTitle(String componentName, String title) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getTitle()).thenReturn(title);
        when(componentDefinition.getClusterElementTypes()).thenReturn(List.of());
        when(componentDefinitionService.getComponentDefinition(componentName, 1)).thenReturn(componentDefinition);
    }

    private static PutClusterElement putElement(String node, String clusterElementType, String element) {
        return new PutClusterElement(node, clusterElementType, JsonUtils.readMap(json(element)));
    }

    private static JsonNode slot(WorkflowEditResult workflowEditResult, String nodeName, String clusterElementType) {
        return WorkflowNodes.find(workflowEditResult.definition(), List.of(nodeName))
            .get(nodeName)
            .path("clusterElements")
            .path(clusterElementType);
    }

    private void assertEditRefused(String message, WorkflowOperation workflowOperation) {
        assertThatThrownBy(() -> edit(AGENT_DEFINITION, workflowOperation))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(message);
    }

    private static String forkJoin(String branches) {
        return """
            {"tasks": [{"name": "forkJoin_1", "type": "fork-join/v1", "parameters": {"branches": %s}}]}"""
            .formatted(branches.formatted(task("a"), task("b"), task("c")));
    }

    private static String graph(String parameters) {
        return """
            {"tasks": [{"name": "graph_1", "type": "graph/v1", "parameters": {"nodes": [%s, %s, %s], %s}}]}"""
            .formatted(task("a"), task("b"), task("c"), parameters);
    }

    private List<String> nestedWarnings(WorkflowOperation workflowOperation) {
        String definition = """
            {"tasks": [{"name": "slack_1", "type": "slack/v1/sendChannelMessage", "parameters": {
                "data": {"pipeline": "A", "stage": "1"},
                "rows": [{"table": "A", "record": "1"}, {"table": "B", "record": "2"}]}}]}""";

        return workflowEditFacade.applyOperations(definition, List.of(workflowOperation))
            .warnings();
    }

    private static List<Property> nestedProperties() {
        ObjectProperty dataProperty = mock(ObjectProperty.class);
        ArrayProperty rowsProperty = mock(ArrayProperty.class);
        ObjectProperty rowProperty = mock(ObjectProperty.class);

        List<Property> dataProperties = List.of(property("pipeline"), property("stage", "data.pipeline"));
        List<Property> rowProperties = List.of(property("table"), property("record", "rows[index].table"));

        when(dataProperty.getName()).thenReturn("data");
        doReturn(dataProperties).when(dataProperty)
            .getProperties();
        when(rowsProperty.getName()).thenReturn("rows");
        doReturn(List.of(rowProperty)).when(rowsProperty)
            .getItems();
        doReturn(rowProperties).when(rowProperty)
            .getProperties();

        return List.of(dataProperty, rowsProperty);
    }

    private static StringProperty property(String name, String... dependsOn) {
        StringProperty stringProperty = mock(StringProperty.class);
        OptionsDataSource optionsDataSource = mock(OptionsDataSource.class);

        when(stringProperty.getName()).thenReturn(name);
        when(stringProperty.getOptionsDataSource()).thenReturn(optionsDataSource);
        when(optionsDataSource.getOptionsLookupDependsOn()).thenReturn(List.of(dependsOn));

        return stringProperty;
    }

    private List<String> warnings(WorkflowOperation... workflowOperations) {
        return workflowEditFacade.applyOperations(DEPENDENTS_DEFINITION, List.of(workflowOperations))
            .warnings();
    }

    private void stubActionProperties() {
        stubActionProperties(properties());
    }

    private void stubActionProperties(List<Property> properties) {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        doReturn(properties).when(actionDefinition)
            .getProperties();

        when(actionDefinitionService.getActionDefinition("slack", 1, "sendChannelMessage"))
            .thenReturn(actionDefinition);
    }

    private static String slackParameterNames() {
        return properties().stream()
            .map(Property::getName)
            .collect(Collectors.joining(", "));
    }

    private void stubClusterElementProperties() {
        stubClusterElementProperties(properties());
    }

    private void stubClusterElementProperties(List<Property> properties) {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(properties).when(clusterElementDefinition)
            .getProperties();

        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
    }

    private static List<Property> properties() {
        StringProperty channelProperty = mock(StringProperty.class);
        StringProperty threadProperty = mock(StringProperty.class);
        DynamicPropertiesProperty fieldsProperty = mock(DynamicPropertiesProperty.class);
        OptionsDataSource optionsDataSource = mock(OptionsDataSource.class);
        PropertiesDataSource propertiesDataSource = mock(PropertiesDataSource.class);

        when(channelProperty.getName()).thenReturn("channel");
        when(threadProperty.getName()).thenReturn("thread");
        when(threadProperty.getOptionsDataSource()).thenReturn(optionsDataSource);
        when(optionsDataSource.getOptionsLookupDependsOn()).thenReturn(List.of("channel"));
        when(fieldsProperty.getName()).thenReturn("fields");
        when(fieldsProperty.getPropertiesDataSource()).thenReturn(propertiesDataSource);
        when(propertiesDataSource.getPropertiesLookupDependsOn()).thenReturn(List.of("thread"));

        return List.of(channelProperty, threadProperty, fieldsProperty);
    }

    private WorkflowEditResult apply(WorkflowOperation... workflowOperations) {
        return workflowEditFacade.applyOperations(DEFINITION, List.of(workflowOperations));
    }

    private void assertRefused(String message, WorkflowOperation... workflowOperations) {
        assertThatThrownBy(() -> apply(workflowOperations))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(message);
    }

    private static JsonNode parameters(WorkflowEditResult workflowEditResult, String nodeName) {
        return WorkflowNodes.find(workflowEditResult.definition(), List.of(nodeName))
            .get(nodeName)
            .get("parameters");
    }
}
