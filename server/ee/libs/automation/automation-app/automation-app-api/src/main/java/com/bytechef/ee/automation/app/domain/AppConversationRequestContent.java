/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationRequestContent(
    @Nullable String title, @Nullable String description, boolean needsForm, List<Question> questions,
    @Nullable AnswerWay answerWay) {

    public AppConversationRequestContent {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }

    public enum AnswerWay {

        FIELDS, IN_STREAM
    }

    public record Option(String label, @Nullable String description) {
    }

    public record Question(@Nullable String header, String text, List<Option> options, boolean multiple) {

        public Question {
            options = options == null ? List.of() : List.copyOf(options);
        }
    }
}
