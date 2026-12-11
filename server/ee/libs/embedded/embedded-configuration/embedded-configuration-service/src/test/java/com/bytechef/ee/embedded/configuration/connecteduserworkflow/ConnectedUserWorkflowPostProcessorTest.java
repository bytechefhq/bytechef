/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ConnectedUserWorkflowPostProcessorTest {

    private static final String FINAL_STEP_TYPE = "acme/v1/notify";
    private static final String GROUP_REFERENCE = "${connectedUserWorkflowGroup}";

    @Test
    void testAppendsFinalStepWhenMissing() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"zendesk_1","type":"zendesk/v1/getTickets","parameters":{}},
                      {"name":"llm_1","type":"openAi/v1/ask","parameters":{}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(3);

        Map<String, Object> lastTask = tasks.getLast();

        assertThat(lastTask.get("type")).isEqualTo(FINAL_STEP_TYPE);
        assertThat(lastTask.get("name")).isEqualTo("finalStep_1");
        assertThat(lastTask.get("parameters")).isEqualTo(Map.of("group", GROUP_REFERENCE, "result", "${llm_1}"));
    }

    @Test
    void testFinalStepNameSkipsTakenNames() {
        String definition = """
            {"label":"Digest","tasks":[{"name":"finalStep_1","type":"openAi/v1/ask","parameters":{}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        Map<String, Object> lastTask = tasks.getLast();

        assertThat(lastTask.get("name")).isEqualTo("finalStep_2");
    }

    @Test
    void testSetsTheGroupOfFinalStepsNestedInATaskDispatcher() {
        String definition = """
            {"label":"Digest",
             "tasks":[{"name":"loop_1","type":"loop/v1","parameters":{"items":[1,2],"iteratee":[
                 {"name":"condition_1","type":"condition/v1","parameters":{"caseTrue":[
                     {"name":"notify_1","type":"acme/v1/notify","parameters":{"group":"other","result":"x"}}]}}]}}]}
            """;

        Map<String, Object> loopTask = getTasks(process(definition)).getFirst();

        Map<String, Object> loopParameters = getParameters(loopTask);
        Map<String, Object> conditionTask = getMapList(loopParameters.get("iteratee")).getFirst();
        Map<String, Object> conditionParameters = getParameters(conditionTask);
        Map<String, Object> nestedFinalStep = getMapList(conditionParameters.get("caseTrue")).getFirst();

        assertThat(nestedFinalStep.get("parameters")).isEqualTo(Map.of("group", GROUP_REFERENCE, "result", "x"));
        assertThat(loopParameters.get("items")).isEqualTo(List.of(1, 2));
    }

    @Test
    void testAddsGroupInput() {
        String definition = """
            {"label":"Digest","inputs":[{"name":"city","type":"string","required":true},
                                        {"name":"connectedUserWorkflowGroup","type":"integer","required":true}],
             "tasks":[]}
            """;

        List<Map<String, Object>> inputs = getInputs(process(definition));

        assertThat(inputs)
            .extracting(input -> input.get("name"))
            .containsExactly("city", "connectedUserWorkflowGroup");

        Map<String, Object> groupInput = inputs.getLast();

        assertThat(groupInput.get("type")).isEqualTo("string");
        assertThat(groupInput.get("required")).isEqualTo(false);
        assertThat(groupInput.get("internalOnly")).isEqualTo(true);
    }

    @Test
    void testKeepsExistingFinalStepResult() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"llm_1","type":"openAi/v1/ask","parameters":{}},
                      {"name":"notify_1","type":"acme/v1/notify",
                       "parameters":{"group":"group-42","result":"${llm_1.answer}"}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(2);

        Map<String, Object> lastTask = tasks.getLast();

        assertThat(lastTask.get("parameters"))
            .isEqualTo(Map.of("group", GROUP_REFERENCE, "result", "${llm_1.answer}"));
    }

    @Test
    void testOverwritesModelChosenGroup() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"notify_1","type":"acme/v1/notify",
                       "parameters":{"group":"other-group","result":"Started"}},
                      {"name":"llm_1","type":"openAi/v1/ask","parameters":{}},
                      {"name":"notify_2","type":"acme/v1/notify",
                       "parameters":{"group":"${trigger_1.group}","result":"${llm_1}"}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(3);
        assertThat(tasks)
            .filteredOn(task -> FINAL_STEP_TYPE.equals(task.get("type")))
            .hasSize(2)
            .allSatisfy(task -> assertThat(getParameters(task)).containsEntry("group", GROUP_REFERENCE));
    }

    @Test
    void testLeavesOtherStepsUnchanged() {
        String definition = """
            {"label":"Digest","tasks":[{"name":"http_1","type":"httpClient/v1/post",
                                        "parameters":{"group":"kept"}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        Map<String, Object> firstTask = tasks.getFirst();

        assertThat(firstTask.get("parameters")).isEqualTo(Map.of("group", "kept"));
    }

    @Test
    void testEmptyWorkflowGetsFinishedResult() {
        List<Map<String, Object>> tasks = getTasks(process("{\"label\":\"Empty\",\"tasks\":[]}"));

        assertThat(tasks).hasSize(1);

        Map<String, Object> task = tasks.getFirst();

        assertThat(task.get("parameters"))
            .isEqualTo(Map.of("group", GROUP_REFERENCE, "result", "The workflow finished."));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getInputs(String definition) {
        Map<String, ?> definitionMap = JsonUtils.readMap(definition);

        return (List<Map<String, Object>>) definitionMap.get("inputs");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getMapList(Object value) {
        return (List<Map<String, Object>>) value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getParameters(Map<String, Object> task) {
        return (Map<String, Object>) task.get("parameters");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getTasks(String definition) {
        Map<String, ?> definitionMap = JsonUtils.readMap(definition);

        return (List<Map<String, Object>>) definitionMap.get("tasks");
    }

    private static String process(String definition) {
        return ConnectedUserWorkflowPostProcessor.ensureFinalStep(definition, FINAL_STEP_TYPE);
    }
}
