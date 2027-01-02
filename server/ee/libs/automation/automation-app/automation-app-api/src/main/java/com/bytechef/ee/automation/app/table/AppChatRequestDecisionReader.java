/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision.Answer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppChatRequestDecisionReader {

    private static final Set<String> ANSWER_FIELDS = Set.of("optionIndexes", "other");
    private static final Set<String> DECISION_FIELDS = Set.of("answers", "approved");

    private AppChatRequestDecisionReader() {
    }

    public static AppChatRequestDecision read(JsonNode bodyJsonNode) {
        AppTableCallReader.requireFields(bodyJsonNode, DECISION_FIELDS);

        return new AppChatRequestDecision(
            readApproved(bodyJsonNode.get("approved")), readAnswers(bodyJsonNode.get("answers")));
    }

    private static Answer readAnswer(JsonNode answerJsonNode) {
        AppTableCallReader.requireObject(answerJsonNode, "answer");
        AppTableCallReader.requireFields(answerJsonNode, ANSWER_FIELDS);

        List<Integer> optionIndexes = new ArrayList<>();

        for (JsonNode optionIndexJsonNode : AppTableCallReader.readElements(
            answerJsonNode.get("optionIndexes"), "optionIndexes")) {

            if (!optionIndexJsonNode.isIntegralNumber() || !optionIndexJsonNode.canConvertToInt()) {
                throw AppTableCallReader.invalid("'optionIndexes' must have whole numbers only");
            }

            optionIndexes.add(optionIndexJsonNode.intValue());
        }

        return new Answer(optionIndexes, AppTableCallReader.readOptionalText(answerJsonNode, "other"));
    }

    private static @Nullable List<Answer> readAnswers(@Nullable JsonNode answersJsonNode) {
        if (answersJsonNode == null || answersJsonNode.isNull()) {
            return null;
        }

        List<Answer> answers = new ArrayList<>();

        for (JsonNode answerJsonNode : AppTableCallReader.readElements(answersJsonNode, "answers")) {
            answers.add(readAnswer(answerJsonNode));
        }

        return answers;
    }

    private static @Nullable Boolean readApproved(@Nullable JsonNode approvedJsonNode) {
        if (approvedJsonNode == null || approvedJsonNode.isNull()) {
            return null;
        }

        if (!approvedJsonNode.isBoolean()) {
            throw AppTableCallReader.invalid("'approved' must be true or false");
        }

        return approvedJsonNode.booleanValue();
    }
}
