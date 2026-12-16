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
 * A deterministic judge that checks whether the agent output length is within the specified min/max character bounds.
 *
 * @version ee
 */
public class ResponseLengthJudge extends DeterministicJudge<CompletionEvidence> {

    private final Integer maxLength;
    private final Integer minLength;

    public ResponseLengthJudge(Supplier<CompletionEvidence> evidence, Integer maxLength, Integer minLength) {
        super(evidence, "ResponseLength",
            "Checks if agent output length is within the specified min/max character bounds");

        this.maxLength = maxLength;
        this.minLength = minLength;
    }

    @Override
    protected Judgment evaluate(CompletionEvidence evidence) {
        String output = Objects.requireNonNullElse(evidence.response(), "");
        int length = output.length();

        if ((minLength != null) && (length < minLength)) {
            return Judgment.fail(
                "Output length " + length + " is below the minimum required length of " + minLength);
        }

        if ((maxLength != null) && (length > maxLength)) {
            return Judgment.fail(
                "Output length " + length + " exceeds the maximum allowed length of " + maxLength);
        }

        return Judgment.pass("Output length " + length + " is within the acceptable range");
    }

}
