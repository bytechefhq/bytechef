/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppChatRequestDecision(@Nullable Boolean approved, @Nullable List<Answer> answers) {

    public AppChatRequestDecision {
        answers = answers == null ? null : List.copyOf(answers);
    }

    public record Answer(List<Integer> optionIndexes, @Nullable String other) {

        public Answer {
            optionIndexes = optionIndexes == null ? List.of() : List.copyOf(optionIndexes);
        }
    }
}
