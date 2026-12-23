/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.executor.AiAgentEvalTranscripts.Turn;
import com.bytechef.ee.platform.ai.agent.eval.judge.AiAgentJudgeFactory;
import com.bytechef.platform.workflow.test.facade.AiAgentReply;
import com.bytechef.platform.workflow.test.facade.AiAgentToolCall;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.github.markpollack.judge.Judge;
import io.github.markpollack.judge.completion.CompletionEvidence;
import io.github.markpollack.judge.judgment.Judgment;
import io.github.markpollack.judge.judgment.JudgmentStatus;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalTranscriptsTest {

    private static final List<AiAgentToolCall> TOOL_CALLS = List.of(
        new AiAgentToolCall("lookupOrder", null, null), new AiAgentToolCall("search", null, null),
        new AiAgentToolCall("lookupOrder", null, null));

    private final AiAgentJudgeFactory aiAgentJudgeFactory = new AiAgentJudgeFactory();

    @Test
    void testToSingleTurnJsonPutsTheToolCallsOnTheAssistantMessage() {
        String transcript = AiAgentEvalTranscripts.toSingleTurnJson(
            "Where is my order?", "It ships today.",
            List.of(new AiAgentToolCall("lookupOrder", "{\"id\":7}", "shipped")), List.of(), "Ships today");

        assertThat(transcript).isEqualTo(
            "{\"messages\":[{\"role\":\"user\",\"content\":\"Where is my order?\"}," +
                "{\"role\":\"assistant\",\"content\":\"It ships today.\",\"toolCalls\":[{\"toolName\":\"lookupOrder\","
                +
                "\"input\":\"{\\\"id\\\":7}\",\"output\":\"shipped\"}]}],"
                +
                "\"expectedOutput\":\"Ships today\"}");
    }

    @Test
    void testToSingleTurnJsonLeavesOutToolCallsWhenThereAreNone() {
        String transcript = AiAgentEvalTranscripts.toSingleTurnJson(null, "Hi", List.of(), List.of(), null);

        assertThat(transcript).isEqualTo(
            "{\"messages\":[{\"role\":\"user\",\"content\":\"\"},{\"role\":\"assistant\",\"content\":\"Hi\"}]}");
    }

    @Test
    void testToSingleTurnJsonNamesTheAgentsOfAContainer() {
        String transcript = AiAgentEvalTranscripts.toSingleTurnJson(
            "Where is my order?", "It ships today.",
            List.of(new AiAgentToolCall("orders", "lookupOrder", null, "shipped")),
            List.of(new AiAgentReply("triage", "orders"), new AiAgentReply("orders", "It ships today.")), null);

        assertThat(transcript).isEqualTo(
            "{\"messages\":[{\"role\":\"user\",\"content\":\"Where is my order?\"}," +
                "{\"role\":\"assistant\",\"content\":\"It ships today.\"," +
                "\"agentReplies\":[{\"agentName\":\"triage\",\"reply\":\"orders\"}," +
                "{\"agentName\":\"orders\",\"reply\":\"It ships today.\"}]," +
                "\"toolCalls\":[{\"toolName\":\"lookupOrder\",\"agentName\":\"orders\",\"output\":\"shipped\"}]}]}");
    }

    @Test
    void testToMultiTurnJsonNumbersTheTurns() {
        String transcript = AiAgentEvalTranscripts.toMultiTurnJson(
            List.of(
                new Turn("user", "Hi", List.of(), List.of()),
                new Turn("assistant", "Hello", List.of(new AiAgentToolCall("search", null, null)), List.of()),
                new Turn("user", "Thanks", List.of(), List.of())),
            null);

        assertThat(transcript).isEqualTo(
            "{\"messages\":[{\"role\":\"user\",\"content\":\"Hi\",\"turnNumber\":1}," +
                "{\"role\":\"assistant\",\"content\":\"Hello\",\"turnNumber\":2,\"toolCalls\":[{\"toolName\":\"search\"}]},"
                +
                "{\"role\":\"user\",\"content\":\"Thanks\",\"turnNumber\":3}]}");
    }

    @Test
    void testToSingleTurnJsonTruncatesLongToolOutput() {
        String transcript = AiAgentEvalTranscripts.toSingleTurnJson(
            "Hi", "Hello", List.of(new AiAgentToolCall("search", null, "x".repeat(5000))), List.of(), null);

        assertThat(transcript).contains("x".repeat(4000) + "... [truncated]")
            .doesNotContain("x".repeat(4001));
    }

    @ParameterizedTest
    @CsvSource({
        "lookupOrder, ANYWHERE, AT_LEAST, 2, PASS",
        "lookupOrder, ANYWHERE, AT_LEAST, 3, FAIL",
        "lookupOrder, ANYWHERE, EXACTLY, 2, PASS",
        "search, ANYWHERE, EXACTLY, 2, FAIL",
        "search, ANYWHERE, AT_MOST, 1, PASS",
        "lookupOrder, ANYWHERE, AT_MOST, 1, FAIL",
        "createTicket, ANYWHERE, AT_LEAST, 1, FAIL",
        "lookupOrder, FIRST, AT_LEAST, 1, PASS",
        "search, FIRST, AT_LEAST, 1, FAIL",
        "lookupOrder, LAST, AT_LEAST, 1, PASS",
        "search, LAST, AT_LEAST, 1, FAIL"
    })
    void testToolUsageJudgeReadsTheRecordedToolCalls(
        String toolName, String position, String comparison, int count, JudgmentStatus expectedStatus) {

        String transcript = AiAgentEvalTranscripts.toMultiTurnJson(
            List.of(
                new Turn("user", "Where is my order?", List.of(), List.of()),
                new Turn("assistant", "Looking it up", TOOL_CALLS.subList(0, 2), List.of()),
                new Turn("user", "And now?", List.of(), List.of()),
                new Turn("assistant", "It ships today", TOOL_CALLS.subList(2, 3), List.of())),
            null);

        Judge judge = aiAgentJudgeFactory.createJudge(
            "toolUsage", AiAgentJudgeType.TOOL_USAGE,
            Map.of("comparison", comparison, "count", count, "position", position, "toolName", toolName), null,
            () -> toEvidence(transcript));

        Judgment judgment = judge.judge();

        assertThat(judgment.status()).isEqualTo(expectedStatus);
    }

    private static CompletionEvidence toEvidence(String transcript) {
        return CompletionEvidence.builder()
            .request("Where is my order?")
            .response("It ships today")
            .metadata("transcript", transcript)
            .build();
    }
}
