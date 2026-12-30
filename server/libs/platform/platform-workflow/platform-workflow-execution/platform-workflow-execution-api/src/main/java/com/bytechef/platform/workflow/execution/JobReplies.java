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

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class JobReplies {

    private static final String RESPONSE = "response";
    private static final Set<String> GUARDED_OUTPUT_KEYS = Set.of("guardrail", RESPONSE);
    private static final Pattern STREAMED_TEXT_TYPE_PATTERN = Pattern.compile("[^/]+/v\\d+/(streamAsk|streamChat)");

    private JobReplies() {
    }

    public static Optional<String> fetchAnswer(
        List<TaskExecution> taskExecutions, Instant requestedAt, Function<FileEntry, ?> outputReader) {

        List<TaskExecution> laterTaskExecutions = taskExecutions.stream()
            .filter(taskExecution -> isEndedAfter(taskExecution, requestedAt))
            .toList();

        return fetchWebhookResponseMessage(laterTaskExecutions, outputReader)
            .or(() -> fetchStreamedText(taskExecutions, requestedAt, outputReader))
            .or(() -> fetchWebhookResponseMessage(taskExecutions, outputReader));
    }

    public static Optional<String> fetchWebhookResponseMessage(
        List<TaskExecution> taskExecutions, Function<FileEntry, ?> outputReader) {

        return fetchLastOutput(taskExecutions, JobReplies::isWebhookResponse, outputReader)
            .map(JobReplies::extractMessage)
            .filter(message -> !message.isBlank());
    }

    public static Optional<String> fetchStreamedText(
        List<TaskExecution> taskExecutions, Instant endedAfter, Function<FileEntry, ?> outputReader) {

        return fetchLastOutput(
            taskExecutions, taskExecution -> isStreamedAfter(taskExecution, endedAfter), outputReader)
                .map(JobReplies::toText)
                .filter(text -> !text.isBlank());
    }

    private static @Nullable String extractMessage(Object output) {
        if (!(output instanceof Map<?, ?> outputMap)) {
            return null;
        }

        Object body = outputMap.get("body");

        if (body instanceof String bodyText) {
            return bodyText;
        }

        if (body instanceof Map<?, ?> bodyMap && bodyMap.get("message") instanceof String messageText) {
            return messageText;
        }

        return null;
    }

    private static Optional<Object> fetchLastOutput(
        List<TaskExecution> taskExecutions, Predicate<TaskExecution> predicate, Function<FileEntry, ?> outputReader) {

        return taskExecutions.stream()
            .filter(predicate)
            .filter(taskExecution -> taskExecution.getOutput() != null)
            .max(
                Comparator
                    .comparing(TaskExecution::getEndDate, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(TaskExecution::getId, Comparator.nullsFirst(Comparator.naturalOrder())))
            .map(TaskExecution::getOutput)
            .map(outputReader);
    }

    private static boolean isEndedAfter(TaskExecution taskExecution, Instant endedAfter) {
        Instant endDate = taskExecution.getEndDate();

        return endDate != null && endDate.isAfter(endedAfter);
    }

    private static boolean isStreamedAfter(TaskExecution taskExecution, Instant endedAfter) {
        String type = taskExecution.getType();

        if (type == null || taskExecution.getStatus() != TaskExecution.Status.COMPLETED) {
            return false;
        }

        Matcher matcher = STREAMED_TEXT_TYPE_PATTERN.matcher(type);

        return matcher.matches() && isEndedAfter(taskExecution, endedAfter);
    }

    private static boolean isWebhookResponse(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        return metadata.containsKey(MetadataConstants.WEBHOOK_RESPONSE);
    }

    private static @Nullable String toText(Object output) {
        Object response = output;

        if (output instanceof Map<?, ?> outputMap && GUARDED_OUTPUT_KEYS.equals(outputMap.keySet())) {
            response = outputMap.get(RESPONSE);
        }

        if (response == null) {
            return null;
        }

        return response instanceof String text ? text : JsonUtils.write(response);
    }
}
