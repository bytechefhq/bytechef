/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.markpollack.judge.completion.CompletionEvidence;
import io.github.markpollack.judge.judgment.Judgment;
import io.github.markpollack.judge.judgment.JudgmentStatus;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author ByteChef
 */
class JsonSchemaJudgeTest {

    @Test
    void testValidJsonWithAllRequiredFields() {
        Map<String, Object> schema = Map.of("required", List.of("name", "age"));

        JsonSchemaJudge judge = new JsonSchemaJudge(() -> buildEvidence("{\"name\": \"John\", \"age\": 30}"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testValidJsonMissingRequiredField() {
        Map<String, Object> schema = Map.of("required", List.of("name", "age", "email"));

        JsonSchemaJudge judge = new JsonSchemaJudge(() -> buildEvidence("{\"name\": \"John\", \"age\": 30}"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());

        assertTrue(judgment.reasoning()
            .contains("email"));
    }

    @Test
    void testInvalidJson() {
        Map<String, Object> schema = Map.of("required", List.of("name"));

        JsonSchemaJudge judge = new JsonSchemaJudge(() -> buildEvidence("not valid json"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());

        assertTrue(judgment.reasoning()
            .contains("not valid JSON"));
    }

    @Test
    void testNoRequiredFields() {
        Map<String, Object> schema = Map.of("type", "object");

        JsonSchemaJudge judge = new JsonSchemaJudge(() -> buildEvidence("{\"anything\": \"goes\"}"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testValidJsonWithExtraFields() {
        Map<String, Object> schema = Map.of("required", List.of("name"));

        JsonSchemaJudge judge =
            new JsonSchemaJudge(() -> buildEvidence("{\"name\": \"John\", \"age\": 30, \"extra\": true}"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testEmptyJsonObject() {
        Map<String, Object> schema = Map.of("required", List.of("name"));

        JsonSchemaJudge judge = new JsonSchemaJudge(() -> buildEvidence("{}"), schema);

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());
    }

    private CompletionEvidence buildEvidence(String agentOutput) {
        return CompletionEvidence.builder()
            .request("test")
            .response(agentOutput)
            .build();
    }

}
