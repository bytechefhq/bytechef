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

package com.bytechef.platform.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TestRunInteractionsTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-12-24T10:15:30Z");

    private static final List<Map<String, String>> CHANNELS = List.of(
        Map.of("clusterElementName", "slack", "componentName", "slack", "label", "Slack"));

    @Test
    void testApprovalRequestSurvivesTheJsonRoundTrip() {
        Map<String, Object> interaction = TestRunInteractions.approvalRequest(
            "Approve tool call", "The agent wants to call", EXPIRES_AT, CHANNELS, "SLACK_SEND_MESSAGE",
            "{\"text\": \"hi\"}", List.of());

        assertThat(interaction).containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "type", "approval_request", "toolName", "SLACK_SEND_MESSAGE", "toolInput", "{\"text\": \"hi\"}",
                "formTitle", "Approve tool call", "formDescription", "The agent wants to call", "expiresAt",
                "2026-12-24T10:15:30Z", "channels", CHANNELS, "inputs", List.of()));
        assertThat(JsonUtils.readMap(JsonUtils.write(interaction))).isEqualTo(interaction);
    }

    @Test
    void testApprovalRequestWithoutAToolLeavesTheToolKeysOut() {
        List<Map<String, String>> inputs = List.of(Map.of("fieldName", "reason"));

        Map<String, Object> interaction = TestRunInteractions.approvalRequest(
            "Approve", "Please approve", EXPIRES_AT, List.of(), null, null, inputs);

        assertThat(interaction)
            .containsOnlyKeys("type", "formTitle", "formDescription", "expiresAt", "channels", "inputs")
            .containsEntry("inputs", inputs);
    }

    @Test
    void testApprovalRequestWithoutATitleAndADescriptionLeavesThemOut() {
        Map<String, Object> interaction = TestRunInteractions.approvalRequest(
            null, null, EXPIRES_AT, List.of(), null, null, List.of());

        assertThat(interaction).containsOnlyKeys("type", "expiresAt", "channels", "inputs");
    }

    @Test
    void testFormIsMarkedAsAForm() {
        List<Map<String, String>> inputs = List.of(Map.of("fieldName", "reason"));

        Map<String, Object> interaction = TestRunInteractions.form(
            "Delivery", "Why is it late?", EXPIRES_AT, CHANNELS, inputs);

        assertThat(interaction).containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "type", "approval_request", "requestKind", "FORM", "formTitle", "Delivery", "formDescription",
                "Why is it late?", "expiresAt", "2026-12-24T10:15:30Z", "channels", CHANNELS, "inputs", inputs));
    }

    @Test
    void testQuestion() {
        List<Map<String, Object>> questions = List.of(Map.of("header", "Color", "question", "Which color?"));

        assertThat(TestRunInteractions.question(questions)).containsExactlyInAnyOrderEntriesOf(
            Map.of("type", "ask_user_question", "questions", questions));
    }
}
