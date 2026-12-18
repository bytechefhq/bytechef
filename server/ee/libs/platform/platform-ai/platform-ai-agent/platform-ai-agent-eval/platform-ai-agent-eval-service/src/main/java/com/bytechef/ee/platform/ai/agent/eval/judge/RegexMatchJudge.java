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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * A deterministic judge that checks whether the agent output matches (or does not match) a regular expression pattern.
 *
 * @version ee
 */
public class RegexMatchJudge extends DeterministicJudge<CompletionEvidence> {

    private final String mode;
    private final String pattern;

    public RegexMatchJudge(Supplier<CompletionEvidence> evidence, String pattern, String mode) {
        super(evidence, "RegexMatch", "Checks if agent output matches or does not match a regular expression pattern");

        this.pattern = pattern;
        this.mode = mode;
    }

    @Override
    protected Judgment evaluate(CompletionEvidence evidence) {
        String output = Objects.requireNonNullElse(evidence.response(), "");

        Pattern compiledPattern;

        try {
            compiledPattern = Pattern.compile(pattern);
        } catch (PatternSyntaxException patternSyntaxException) {
            return Judgment.error("Invalid regex pattern: " + pattern);
        }

        Matcher matcher = compiledPattern.matcher(output);
        boolean matches = matcher.find();

        if ("MUST_MATCH".equals(mode)) {
            if (matches) {
                return Judgment.pass("Output matches the required pattern: '" + pattern + "'");
            }

            return Judgment.fail("Output does not match the required pattern: '" + pattern + "'");
        } else {
            if (matches) {
                return Judgment.fail("Output matches the prohibited pattern: '" + pattern + "'");
            }

            return Judgment.pass("Output does not match the prohibited pattern: '" + pattern + "'");
        }
    }

}
