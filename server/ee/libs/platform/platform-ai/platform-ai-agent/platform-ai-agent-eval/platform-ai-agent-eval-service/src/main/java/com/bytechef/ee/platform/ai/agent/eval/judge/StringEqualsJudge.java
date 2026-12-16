/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.judge;

import io.github.markpollack.judge.DeterministicJudge;
import io.github.markpollack.judge.completion.CompletionEvidence;
import io.github.markpollack.judge.judgment.Judgment;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A deterministic judge that checks whether the agent output exactly matches a specified expected value.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
final class StringEqualsJudge extends DeterministicJudge<CompletionEvidence> {

    private final boolean caseSensitive;
    private final String expectedValue;

    StringEqualsJudge(Supplier<CompletionEvidence> evidence, String expectedValue, boolean caseSensitive) {
        super(evidence, "StringEquals", "Checks exact match against: " + expectedValue);

        this.expectedValue = Objects.requireNonNull(expectedValue, "expectedValue");
        this.caseSensitive = caseSensitive;
    }

    @Override
    protected Judgment evaluate(CompletionEvidence evidence) {
        String output = Objects.requireNonNullElse(evidence.response(), "");

        boolean matches;

        if (caseSensitive) {
            matches = output.equals(expectedValue);
        } else {
            matches = output.equalsIgnoreCase(expectedValue);
        }

        if (matches) {
            return Judgment.pass("Output exactly matches the expected value: '" + expectedValue + "'");
        }

        return Judgment.fail(
            "Output '" + output + "' does not exactly match the expected value: '" + expectedValue + "'");
    }
}
