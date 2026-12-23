/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.workflow.test.facade.AiAgentReply;
import com.bytechef.platform.workflow.test.facade.AiAgentToolCall;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AiAgentEvalTranscripts {

    private static final int MAX_TEXT_LENGTH = 4000;

    private AiAgentEvalTranscripts() {
    }

    static String toSingleTurnJson(
        @Nullable String userMessage, String agentResponse, List<AiAgentToolCall> toolCalls,
        List<AiAgentReply> agentReplies, @Nullable String expectedOutput) {

        List<Map<String, Object>> messages = List.of(
            toMessage("user", Objects.requireNonNullElse(userMessage, ""), null, List.of(), List.of()),
            toMessage("assistant", agentResponse, null, toolCalls, agentReplies));

        return toJson(messages, expectedOutput);
    }

    static String toMultiTurnJson(List<Turn> turns, @Nullable String expectedOutput) {
        List<Map<String, Object>> messages = new ArrayList<>();

        for (Turn turn : turns) {
            messages.add(
                toMessage(
                    turn.role(), turn.content(), messages.size() + 1, turn.toolCalls(), turn.agentReplies()));
        }

        return toJson(messages, expectedOutput);
    }

    private static void putText(Map<String, Object> map, String key, @Nullable String value) {
        if (value == null) {
            return;
        }

        if (value.length() > MAX_TEXT_LENGTH) {
            map.put(key, value.substring(0, MAX_TEXT_LENGTH) + "... [truncated]");
        } else {
            map.put(key, value);
        }
    }

    private static String toJson(List<Map<String, Object>> messages, @Nullable String expectedOutput) {
        Map<String, Object> transcript = new LinkedHashMap<>();

        transcript.put("messages", messages);

        if (expectedOutput != null) {
            transcript.put("expectedOutput", expectedOutput);
        }

        return JsonUtils.write(transcript);
    }

    private static Map<String, Object> toMessage(
        String role, String content, @Nullable Integer turnNumber, List<AiAgentToolCall> toolCalls,
        List<AiAgentReply> agentReplies) {

        Map<String, Object> message = new LinkedHashMap<>();

        message.put("role", role);
        message.put("content", content);

        if (turnNumber != null) {
            message.put("turnNumber", turnNumber);
        }

        if (!agentReplies.isEmpty()) {
            List<Map<String, Object>> agentReplyMaps = new ArrayList<>();

            for (AiAgentReply agentReply : agentReplies) {
                Map<String, Object> agentReplyMap = new LinkedHashMap<>();

                agentReplyMap.put("agentName", agentReply.agentName());

                putText(agentReplyMap, "reply", agentReply.reply());

                agentReplyMaps.add(agentReplyMap);
            }

            message.put("agentReplies", agentReplyMaps);
        }

        if (!toolCalls.isEmpty()) {
            List<Map<String, Object>> toolCallMaps = new ArrayList<>();

            for (AiAgentToolCall toolCall : toolCalls) {
                toolCallMaps.add(toToolCallMap(toolCall));
            }

            message.put("toolCalls", toolCallMaps);
        }

        return message;
    }

    private static Map<String, Object> toToolCallMap(AiAgentToolCall toolCall) {
        Map<String, Object> toolCallMap = new LinkedHashMap<>();

        toolCallMap.put("toolName", toolCall.name());

        if (toolCall.agentName() != null) {
            toolCallMap.put("agentName", toolCall.agentName());
        }

        putText(toolCallMap, "input", toolCall.input());
        putText(toolCallMap, "output", toolCall.output());

        return toolCallMap;
    }

    record Turn(String role, String content, List<AiAgentToolCall> toolCalls, List<AiAgentReply> agentReplies) {

        Turn {
            agentReplies = List.copyOf(agentReplies);
            toolCalls = List.copyOf(toolCalls);
        }
    }
}
