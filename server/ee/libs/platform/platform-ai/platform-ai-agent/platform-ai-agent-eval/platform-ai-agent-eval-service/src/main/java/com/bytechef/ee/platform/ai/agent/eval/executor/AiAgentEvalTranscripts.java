/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import com.bytechef.platform.workflow.test.facade.AiAgentToolCall;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AiAgentEvalTranscripts {

    private static final int MAX_TOOL_CALL_TEXT_LENGTH = 4000;

    private AiAgentEvalTranscripts() {
    }

    static String toSingleTurnJson(
        @Nullable String userMessage, String agentResponse, List<AiAgentToolCall> toolCalls,
        @Nullable String expectedOutput) {

        StringBuilder transcriptBuilder = new StringBuilder("{\"messages\":[");

        appendMessage(transcriptBuilder, "user", Objects.requireNonNullElse(userMessage, ""), null, List.of());

        transcriptBuilder.append(",");

        appendMessage(transcriptBuilder, "assistant", agentResponse, null, toolCalls);

        return finish(transcriptBuilder, expectedOutput);
    }

    static String toMultiTurnJson(List<Turn> turns, @Nullable String expectedOutput) {
        StringBuilder transcriptBuilder = new StringBuilder("{\"messages\":[");

        for (int turnIndex = 0; turnIndex < turns.size(); turnIndex++) {
            Turn turn = turns.get(turnIndex);

            if (turnIndex > 0) {
                transcriptBuilder.append(",");
            }

            appendMessage(transcriptBuilder, turn.role(), turn.content(), turnIndex + 1, turn.toolCalls());
        }

        return finish(transcriptBuilder, expectedOutput);
    }

    static String escapeJsonString(String value) {
        StringBuilder escapedBuilder = new StringBuilder("\"");

        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);

            switch (character) {
                case '"' -> escapedBuilder.append("\\\"");
                case '\\' -> escapedBuilder.append("\\\\");
                case '\n' -> escapedBuilder.append("\\n");
                case '\r' -> escapedBuilder.append("\\r");
                case '\t' -> escapedBuilder.append("\\t");
                default -> {
                    if (character < 0x20) {
                        escapedBuilder.append(String.format("\\u%04x", (int) character));
                    } else {
                        escapedBuilder.append(character);
                    }
                }
            }
        }

        escapedBuilder.append("\"");

        return escapedBuilder.toString();
    }

    private static void appendMessage(
        StringBuilder transcriptBuilder, String role, String content, @Nullable Integer turnNumber,
        List<AiAgentToolCall> toolCalls) {

        transcriptBuilder.append("{\"role\":");
        transcriptBuilder.append(escapeJsonString(role));
        transcriptBuilder.append(",\"content\":");
        transcriptBuilder.append(escapeJsonString(content));

        if (turnNumber != null) {
            transcriptBuilder.append(",\"turnNumber\":");
            transcriptBuilder.append(turnNumber);
        }

        if (!toolCalls.isEmpty()) {
            transcriptBuilder.append(",\"toolCalls\":[");

            for (int toolCallIndex = 0; toolCallIndex < toolCalls.size(); toolCallIndex++) {
                if (toolCallIndex > 0) {
                    transcriptBuilder.append(",");
                }

                AiAgentToolCall toolCall = toolCalls.get(toolCallIndex);

                transcriptBuilder.append("{\"toolName\":");
                transcriptBuilder.append(escapeJsonString(toolCall.name()));

                appendOptionalText(transcriptBuilder, "input", toolCall.input());
                appendOptionalText(transcriptBuilder, "output", toolCall.output());

                transcriptBuilder.append("}");
            }

            transcriptBuilder.append("]");
        }

        transcriptBuilder.append("}");
    }

    private static void appendOptionalText(StringBuilder transcriptBuilder, String key, @Nullable String value) {
        if (value == null) {
            return;
        }

        transcriptBuilder.append(",\"");
        transcriptBuilder.append(key);
        transcriptBuilder.append("\":");

        if (value.length() > MAX_TOOL_CALL_TEXT_LENGTH) {
            transcriptBuilder
                .append(escapeJsonString(value.substring(0, MAX_TOOL_CALL_TEXT_LENGTH) + "... [truncated]"));
        } else {
            transcriptBuilder.append(escapeJsonString(value));
        }
    }

    private static String finish(StringBuilder transcriptBuilder, @Nullable String expectedOutput) {
        transcriptBuilder.append("]");

        if (expectedOutput != null) {
            transcriptBuilder.append(",\"expectedOutput\":");
            transcriptBuilder.append(escapeJsonString(expectedOutput));
        }

        transcriptBuilder.append("}");

        return transcriptBuilder.toString();
    }

    record Turn(String role, String content, List<AiAgentToolCall> toolCalls) {

        Turn {
            toolCalls = List.copyOf(toolCalls);
        }
    }
}
