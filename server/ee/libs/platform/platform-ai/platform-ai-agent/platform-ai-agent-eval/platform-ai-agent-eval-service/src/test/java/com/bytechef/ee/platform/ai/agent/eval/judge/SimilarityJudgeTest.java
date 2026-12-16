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
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author ByteChef
 */
class SimilarityJudgeTest {

    @Test
    void testEditDistanceIdenticalText() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("hello world"), "hello world", 0.8, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());

        assertEquals(1.0, judgment.score(), 0.001);
    }

    @Test
    void testEditDistanceSimilarText() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("hello worl"), "hello world", 0.5, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());

        assertTrue(judgment.score() > 0.5);
    }

    @Test
    void testEditDistanceDifferentTextBelowThreshold() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("completely different text"), "hello world", 0.9, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());
    }

    @Test
    void testCosineSimilarityIdenticalText() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("the quick brown fox"), "the quick brown fox", 0.8, "COSINE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());

        assertEquals(1.0, judgment.score(), 0.001);
    }

    @Test
    void testCosineSimilarityOverlappingWords() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("the quick red dog"), "the quick brown fox", 0.3, "COSINE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());

        assertTrue(judgment.score() > 0.3);
    }

    @Test
    void testCosineSimilarityCompletelyDifferent() {
        SimilarityJudge judge =
            new SimilarityJudge(() -> buildEvidence("completely different text"), "hello world", 0.5, "COSINE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());

        assertEquals(0.0, judgment.score(), 0.001);
    }

    @Test
    void testNullExpectedOutputWithMetadataFallback() {
        CompletionEvidence evidence = CompletionEvidence.builder()
            .request("test")
            .response("hello world")
            .metadata(Map.of("expectedOutput", "hello world"))
            .build();

        SimilarityJudge judge = new SimilarityJudge(() -> evidence, null, 0.8, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testNullExpectedOutputWithoutMetadataReturnsError() {
        SimilarityJudge judge = new SimilarityJudge(() -> buildEvidence("hello world"), null, 0.8, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.ERROR, judgment.status());
    }

    @Test
    void testEditDistanceEmptyStrings() {
        SimilarityJudge judge = new SimilarityJudge(() -> buildEvidence(""), "", 0.5, "EDIT_DISTANCE");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());

        assertEquals(1.0, judgment.score(), 0.001);
    }

    private CompletionEvidence buildEvidence(String agentOutput) {
        return CompletionEvidence.builder()
            .request("test")
            .response(agentOutput)
            .build();
    }

}
