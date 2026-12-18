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
 * A deterministic judge that checks whether the agent output contains (or does not contain) a specified text.
 *
 * @version ee
 */
public class ContainsTextJudge extends DeterministicJudge<CompletionEvidence> {

    private final String mode;
    private final String text;

    public ContainsTextJudge(Supplier<CompletionEvidence> evidence, String text, String mode) {
        super(evidence, "ContainsText", "Checks if agent output contains or does not contain the specified text");

        this.text = text;
        this.mode = mode;
    }

    @Override
    protected Judgment evaluate(CompletionEvidence evidence) {
        String output = Objects.requireNonNullElse(evidence.response(), "");
        boolean containsText = output.toLowerCase()
            .contains(text.toLowerCase());

        if ("MUST_CONTAIN".equals(mode)) {
            if (containsText) {
                return Judgment.pass("Output contains the required text: '" + text + "'");
            }

            return Judgment.fail("Output does not contain the required text: '" + text + "'");
        } else {
            if (containsText) {
                return Judgment.fail("Output contains the prohibited text: '" + text + "'");
            }

            return Judgment.pass("Output does not contain the prohibited text: '" + text + "'");
        }
    }

}
