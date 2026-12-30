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

package com.bytechef.platform.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class JobRepliesTest {

    private static final Instant REQUESTED_AT = Instant.parse("2026-12-29T10:00:00Z");
    private static final String STREAMING_TYPE = "aiAgent/v1/streamChat";
    private static final String WEBHOOK_RESPONSE_TYPE = "chat/v1/responseToRequest";

    private final Map<String, Object> outputs = new HashMap<>();
    private final Function<FileEntry, Object> outputReader = fileEntry -> outputs.get(fileEntry.getName());

    @Test
    void testTheLastWebhookResponseIsTheMessage() {
        TaskExecution lastTaskExecution = webhookResponse(1, 20, Map.of("body", "last"));
        TaskExecution firstTaskExecution = webhookResponse(2, 10, Map.of("body", "first"));

        assertThat(
            JobReplies.fetchWebhookResponseMessage(List.of(lastTaskExecution, firstTaskExecution), outputReader))
                .contains("last");

        TaskExecution messageTaskExecution = webhookResponse(3, 30, Map.of("body", Map.of("message", "Hello")));

        assertThat(
            JobReplies.fetchWebhookResponseMessage(List.of(lastTaskExecution, messageTaskExecution), outputReader))
                .contains("Hello");
    }

    @Test
    void testTheAnswerOfARequestIsTheReplyAfterIt() {
        TaskExecution progressTaskExecution = webhookResponse(1, -10, Map.of("body", "Working on it"));
        TaskExecution replyTaskExecution = webhookResponse(2, 10, Map.of("body", "Done"));
        TaskExecution streamedTaskExecution = streamed(3, 20, "Streamed");

        assertThat(fetchAnswer(progressTaskExecution, replyTaskExecution, streamedTaskExecution)).isEqualTo("Done");
        assertThat(fetchAnswer(progressTaskExecution, streamedTaskExecution)).isEqualTo("Streamed");
        assertThat(fetchAnswer(progressTaskExecution, streamed(4, -5, "Earlier"))).isEqualTo("Working on it");
        assertThat(fetchAnswer(streamed(4, -5, "Earlier"))).isNull();
    }

    @Test
    void testAReplyWithoutTextIsNotTheAnswerOfARequest() {
        TaskExecution statusTaskExecution = webhookResponse(1, 10, Map.of("body", Map.of("status", 200)));

        assertThat(fetchAnswer(statusTaskExecution, streamed(2, 5, "Streamed"))).isEqualTo("Streamed");
    }

    @Test
    void testARunWithoutAWebhookResponseHasNoMessage() {
        TaskExecution unmarkedTaskExecution = taskExecution(
            1, WEBHOOK_RESPONSE_TYPE, REQUESTED_AT, Map.of("body", "unmarked"));
        TaskExecution taskExecutionWithoutOutput = webhookResponse(2, 10, null);
        TaskExecution taskExecutionWithoutMessage = webhookResponse(3, 10, Map.of("body", Map.of("status", 200)));
        TaskExecution blankTaskExecution = webhookResponse(4, 10, Map.of("body", " "));

        assertThat(JobReplies.fetchWebhookResponseMessage(List.of(unmarkedTaskExecution), outputReader)).isEmpty();
        assertThat(JobReplies.fetchWebhookResponseMessage(List.of(taskExecutionWithoutOutput), outputReader))
            .isEmpty();
        assertThat(JobReplies.fetchWebhookResponseMessage(List.of(taskExecutionWithoutMessage), outputReader))
            .isEmpty();
        assertThat(JobReplies.fetchWebhookResponseMessage(List.of(blankTaskExecution), outputReader)).isEmpty();
    }

    @Test
    void testTheLastStreamedTextIsTheAnswer() {
        TaskExecution lastTaskExecution = streamed(1, 20, "last");
        TaskExecution firstTaskExecution = streamed(2, 10, "first");

        assertThat(fetchStreamedText(lastTaskExecution, firstTaskExecution)).isEqualTo("last");
        assertThat(fetchStreamedText(streamed(3, 10, " "))).isNull();
    }

    @Test
    void testATextStreamedBeforeTheRequestIsNotTheAnswer() {
        assertThat(fetchStreamedText(streamed(1, -10, "earlier"))).isNull();
    }

    @Test
    void testATextOfAnUnfinishedTaskIsNotTheAnswer() {
        TaskExecution taskExecution = streamed(1, 10, "partial");

        taskExecution.setStatus(TaskExecution.Status.FAILED);

        assertThat(fetchStreamedText(taskExecution)).isNull();
    }

    @Test
    void testAGuardedAnswerIsItsResponse() {
        assertThat(
            fetchStreamedText(streamed(1, 10, Map.of("response", "Hi", "guardrail", Map.of("piiDetected", true)))))
                .isEqualTo("Hi");
    }

    @Test
    void testAnObjectIsWrittenAsJson() {
        Map<String, Object> answer = Map.of("answer", 42);

        String guardedText = fetchStreamedText(
            streamed(1, 10, Map.of("response", answer, "guardrail", Map.of("piiDetected", true))));

        assertThat(JsonUtils.readMap(guardedText)).isEqualTo(answer);

        Map<String, Object> output = Map.of("response", "Hi", "score", 1);

        String text = fetchStreamedText(streamed(2, 10, output));

        assertThat(JsonUtils.readMap(text)).isEqualTo(output);
    }

    @Test
    void testATaskThatDoesNotStreamIsNotTheAnswer() {
        TaskExecution taskExecution = taskExecution(1, "aiAgent/v1/chat", REQUESTED_AT.plusSeconds(10), "answer");

        assertThat(fetchStreamedText(taskExecution)).isNull();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "dataStream/v1/stream", "dataStreamProcessor/v1/fieldMapper", "myStreams/v1/chat", "aiAgent/v1/upstream",
            "streamChat"
        })
    void testATaskThatOnlyMentionsAStreamIsNotTheAnswer(String type) {
        TaskExecution taskExecution = taskExecution(1, type, REQUESTED_AT.plusSeconds(10), "answer");

        assertThat(fetchStreamedText(taskExecution)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "aiAgent/v1/streamChat", "aiAgent/v2/streamChat", "openAi/v1/streamAsk"
    })
    void testATaskThatStreamsAModelsTextIsTheAnswer(String type) {
        TaskExecution taskExecution = taskExecution(1, type, REQUESTED_AT.plusSeconds(10), "answer");

        assertThat(fetchStreamedText(taskExecution)).isEqualTo("answer");
    }

    private @Nullable String fetchAnswer(TaskExecution... taskExecutions) {
        return JobReplies.fetchAnswer(List.of(taskExecutions), REQUESTED_AT, outputReader)
            .orElse(null);
    }

    private @Nullable String fetchStreamedText(TaskExecution... taskExecutions) {
        return JobReplies.fetchStreamedText(List.of(taskExecutions), REQUESTED_AT, outputReader)
            .orElse(null);
    }

    private TaskExecution streamed(long id, long secondsAfterRequest, Object output) {
        return taskExecution(id, STREAMING_TYPE, REQUESTED_AT.plusSeconds(secondsAfterRequest), output);
    }

    private TaskExecution taskExecution(long id, String type, Instant endDate, @Nullable Object output) {
        TaskExecution taskExecution = TaskExecution.builder()
            .id(id)
            .workflowTask(new WorkflowTask(Map.of("name", "task" + id, "type", type)))
            .build();

        taskExecution.setEndDate(endDate);
        taskExecution.setStatus(TaskExecution.Status.COMPLETED);

        if (output != null) {
            String fileName = "output" + id;

            outputs.put(fileName, output);

            taskExecution.setOutput(new FileEntry(fileName, "file:///" + fileName));
        }

        return taskExecution;
    }

    private TaskExecution webhookResponse(long id, long secondsAfterRequest, @Nullable Object output) {
        TaskExecution taskExecution = taskExecution(
            id, WEBHOOK_RESPONSE_TYPE, REQUESTED_AT.plusSeconds(secondsAfterRequest), output);

        taskExecution.putMetadata(MetadataConstants.WEBHOOK_RESPONSE, true);

        return taskExecution;
    }
}
