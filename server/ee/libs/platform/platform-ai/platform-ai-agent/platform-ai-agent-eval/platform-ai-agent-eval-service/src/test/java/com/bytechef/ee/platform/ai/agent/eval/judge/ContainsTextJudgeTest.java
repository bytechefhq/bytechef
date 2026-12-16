/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.markpollack.judge.completion.CompletionEvidence;
import io.github.markpollack.judge.judgment.Judgment;
import io.github.markpollack.judge.judgment.JudgmentStatus;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author ByteChef
 */
class ContainsTextJudgeTest {

    @Test
    void testMustContainWhenTextIsPresent() {
        ContainsTextJudge judge = new ContainsTextJudge(() -> buildEvidence("hello world"), "hello", "MUST_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testMustContainWhenTextIsAbsent() {
        ContainsTextJudge judge = new ContainsTextJudge(() -> buildEvidence("hello world"), "goodbye", "MUST_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());
    }

    @Test
    void testMustNotContainWhenTextIsAbsent() {
        ContainsTextJudge judge =
            new ContainsTextJudge(() -> buildEvidence("hello world"), "goodbye", "MUST_NOT_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testMustNotContainWhenTextIsPresent() {
        ContainsTextJudge judge =
            new ContainsTextJudge(() -> buildEvidence("hello world"), "hello", "MUST_NOT_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());
    }

    @Test
    void testCaseInsensitiveMatch() {
        ContainsTextJudge judge = new ContainsTextJudge(() -> buildEvidence("hello world"), "HELLO", "MUST_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.PASS, judgment.status());
    }

    @Test
    void testCaseInsensitiveMustNotContain() {
        ContainsTextJudge judge =
            new ContainsTextJudge(() -> buildEvidence("Hello World"), "HELLO", "MUST_NOT_CONTAIN");

        Judgment judgment = judge.judge();

        assertEquals(JudgmentStatus.FAIL, judgment.status());
    }

    @Test
    void testEmptyOutput() {
        ContainsTextJudge judge = new ContainsTextJudge(() -> buildEvidence(""), "hello", "MUST_CONTAIN");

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
