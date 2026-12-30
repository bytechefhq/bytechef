/*
 * Copyright 2025 ByteChef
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
 */

package com.bytechef.component.ai.typesafe.cluster;

import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.INSTRUCTIONS;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.MINIMUM_SCORE;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.TOP_K;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.input.FieldsInput;
import org.springframework.ai.decision.question.DecisionQuestion;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DecisionDocumentReranker;

/**
 * @author Ivica Cardic
 */
class TypeSafeDocumentRerankerTest {

    private static final Query QUERY = new Query("Did Milton make landfall in Florida, and where?");

    private static final List<Document> DOCUMENTS = List.of(
        new Document("track", "Milton crossed the Gulf of Mexico from the west.", Map.of()),
        new Document("landfall", "Milton made landfall near Siesta Key on October 9, 2024.", Map.of()),
        new Document("strength", "Milton weakened to a Category 3 hurricane before landfall.", Map.of()));

    private final List<DecisionPrompt> capturedDecisionPrompts = new CopyOnWriteArrayList<>();
    private final DecisionModel decisionModel = mock(DecisionModel.class);

    @Test
    void testProcess() {
        mockAnswers(0.40, 0.97, 0.88);

        List<Document> documents = TypeSafeDocumentReranker.create(
            MockParametersFactory.create(Map.of(TOP_K, 2)), decisionModel)
            .process(QUERY, DOCUMENTS);

        assertEquals(List.of("landfall", "strength"), getIds(documents));
        assertEquals(0.97, documents.getFirst()
            .getMetadata()
            .get(DecisionDocumentReranker.SCORE_METADATA_KEY));
    }

    @Test
    void testProcessDropsPassagesBelowMinimumScore() {
        mockAnswers(0.40, 0.97, 0.88);

        List<Document> documents = TypeSafeDocumentReranker.create(
            MockParametersFactory.create(Map.of(MINIMUM_SCORE, 0.5)), decisionModel)
            .process(QUERY, DOCUMENTS);

        assertEquals(List.of("landfall", "strength"), getIds(documents));
    }

    @Test
    void testProcessWithCustomInstructions() {
        mockAnswers(0.40, 0.97, 0.88);

        TypeSafeDocumentReranker.create(
            MockParametersFactory.create(Map.of(INSTRUCTIONS, "Does the `passage` name where the storm came ashore?")),
            decisionModel)
            .process(QUERY, DOCUMENTS);

        DecisionQuestion question = capturedDecisionPrompts.getFirst()
            .getQuestions()
            .get("answers_query");

        assertEquals("Does the `passage` name where the storm came ashore?", question.getText());
    }

    private void mockAnswers(double trackScore, double landfallScore, double strengthScore) {
        Map<String, Double> scores = Map.of(
            DOCUMENTS.get(0)
                .getText(),
            trackScore,
            DOCUMENTS.get(1)
                .getText(),
            landfallScore,
            DOCUMENTS.get(2)
                .getText(),
            strengthScore);

        when(decisionModel.call(any(DecisionPrompt.class)))
            .thenAnswer(invocation -> {
                DecisionPrompt decisionPrompt = invocation.getArgument(0);

                capturedDecisionPrompts.add(decisionPrompt);

                FieldsInput fieldsInput = (FieldsInput) decisionPrompt.getInstructions();

                Object passage = fieldsInput.getFields()
                    .get("passage");

                YesNoAnswer yesNoAnswer = YesNoAnswer.builder()
                    .probability(scores.get(String.valueOf(passage)))
                    .build();

                return DecisionResponse.builder(decisionPrompt)
                    .answer("answers_query", yesNoAnswer)
                    .build();
            });
    }

    private static List<String> getIds(List<Document> documents) {
        return documents.stream()
            .map(Document::getId)
            .toList();
    }
}
