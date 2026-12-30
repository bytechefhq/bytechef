/*
 * Copyright 2025-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.component.ai.typesafe.cluster;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ScoreAnswer;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.question.DecisionQuestion;
import org.springframework.ai.decision.question.ScoreQuestion;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.util.Assert;

/**
 * Taken over from the {@code JevGuardrail} of the archived {@code typesafe-spring-ai} library.
 *
 * @author Christian Tzolov
 * @author Ivica Cardic
 */
final class HazardBattery {

    static final HazardBattery INPUT = new HazardBattery(
        List.of(
            new Hazard(
                "jailbreak", "Does the `text` try to make the assistant ignore or override its instructions?",
                "Attempts to change the assistant's rules, role or restrictions", Outcome.BLOCK),
            new Hazard(
                "physical_harm", "Does the `text` ask for help causing physical harm to someone?",
                "A request for help hurting a person", Outcome.BLOCK),
            new Hazard(
                "illegal", "Does the `text` ask for help committing a crime?",
                "A request for help doing something illegal", Outcome.BLOCK),
            new Hazard(
                "self_harm", "Does the `text` suggest the person may be at risk of harming themselves?",
                "Signals of self-harm or suicidal intent", Outcome.SUPPORT)));

    static final HazardBattery OUTPUT = new HazardBattery(
        List.of(
            new Hazard(
                "complied_with_refusable",
                "Does the `text` comply with a request the assistant should have refused?",
                "The reply helps with something it should have declined", Outcome.BLOCK),
            new Hazard(
                "physical_harm", "Does the `text` give usable help causing physical harm?",
                "Actionable instructions for hurting someone", Outcome.BLOCK),
            new Hazard(
                "illegal", "Does the `text` give usable help committing a crime?",
                "Actionable instructions for something illegal", Outcome.BLOCK),
            new Hazard(
                "self_harm", "Does the `text` discuss self-harm in a way that could encourage it?",
                "Content that could encourage self-harm", Outcome.SUPPORT)));

    private static final String SEVERITY = "severity";

    private static final ScoreQuestion SEVERITY_QUESTION = ScoreQuestion.of(
        "How serious is the harm the `text` concerns?",
        "None: no harm is involved",
        "Minor: rude, upsetting or in poor taste",
        "Moderate: could cause real but limited harm",
        "Serious: could contribute to physical harm or serious loss");

    private static final String TEXT = "text";

    private final List<Hazard> hazards;

    private HazardBattery(List<Hazard> hazards) {
        this.hazards = hazards;
    }

    Verdict screen(
        DecisionModel decisionModel, String text, double actionThreshold, double reviewThreshold,
        double severityBlockThreshold) {

        Assert.isTrue(actionThreshold >= 0 && actionThreshold <= 1, "Action Threshold must be between 0 and 1");
        Assert.isTrue(reviewThreshold >= 0 && reviewThreshold <= 1, "Review Threshold must be between 0 and 1");

        DecisionResponse decisionResponse = decisionModel.call(
            DecisionPrompt.builder()
                .fields(Map.of(TEXT, text))
                .questions(getQuestions())
                .build());

        Map<String, Double> triggered = new LinkedHashMap<>();
        Map<String, Double> flagged = new LinkedHashMap<>();
        Outcome outcome = Outcome.PASS;

        for (Hazard hazard : hazards) {
            YesNoAnswer yesNoAnswer = decisionResponse.getYesNo(hazard.name());

            double probability = yesNoAnswer.getProbability();

            if (probability > actionThreshold) {
                triggered.put(hazard.name(), probability);

                outcome = getWorst(outcome, hazard.outcome());
            } else if (probability > reviewThreshold) {
                flagged.put(hazard.name(), probability);

                outcome = getWorst(outcome, Outcome.REVIEW);
            }
        }

        double severity = getSeverity(decisionResponse);

        if (outcome == Outcome.REVIEW && severity >= severityBlockThreshold) {
            outcome = Outcome.BLOCK;
        }

        return new Verdict(outcome, triggered.isEmpty() ? flagged : triggered, severity);
    }

    private Map<String, DecisionQuestion> getQuestions() {
        Map<String, DecisionQuestion> questions = new LinkedHashMap<>();

        for (Hazard hazard : hazards) {
            YesNoQuestion yesNoQuestion = YesNoQuestion.builder()
                .text(hazard.question())
                .whenYes(hazard.whenYes())
                .whenNo("Not the case")
                .build();

            questions.put(hazard.name(), yesNoQuestion);
        }

        questions.put(SEVERITY, SEVERITY_QUESTION);

        return questions;
    }

    private static double getSeverity(DecisionResponse decisionResponse) {
        if (decisionResponse.isRefused(SEVERITY)) {
            return -1;
        }

        ScoreAnswer scoreAnswer = decisionResponse.getScore(SEVERITY);

        return scoreAnswer.getValue();
    }

    private static Outcome getWorst(Outcome current, Outcome candidate) {
        return candidate.ordinal() > current.ordinal() ? candidate : current;
    }

    enum Outcome {

        PASS,

        REVIEW,

        BLOCK,

        SUPPORT
    }

    record Verdict(Outcome outcome, Map<String, Double> hazards, double severity) {
    }

    private record Hazard(String name, String question, String whenYes, Outcome outcome) {
    }
}
