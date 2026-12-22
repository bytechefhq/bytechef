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
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.DynamicPropertiesProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.OptionsDataSource;
import com.bytechef.platform.component.domain.PropertiesDataSource;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.DeleteParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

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

    private static final String THREAD_WARNING = "'channel' changed; check 'thread', which depends on it";

    private final ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService = mock(
        TaskDispatcherDefinitionService.class);
    private final TriggerDefinitionService triggerDefinitionService = mock(TriggerDefinitionService.class);

    private final WorkflowEditFacade workflowEditFacade = new WorkflowEditFacadeImpl(
        actionDefinitionService, clusterElementDefinitionService, JsonMapper.builder()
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
            "' holds nested tasks; send the whole definition to change them";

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

    private static String task(String name) {
        return "{\"name\": \"%s\", \"type\": \"logger/v1/info\"}".formatted(name);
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
