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

package com.bytechef.platform.openquestion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.repository.OpenQuestionRepository;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
public class OpenQuestionServiceTest {

    private static final String ANSWER_MESSAGE_ID = "answer1";
    private static final long OPEN_QUESTION_ID = 1L;

    private final OpenQuestionRepository openQuestionRepository = mock(OpenQuestionRepository.class);
    private final OpenQuestionService openQuestionService = new OpenQuestionServiceImpl(openQuestionRepository);

    @Test
    public void testClaimIsTriedAgainAfterAParallelRelease() {
        when(openQuestionRepository.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).thenReturn(0, 1);
        when(openQuestionRepository.findById(OPEN_QUESTION_ID)).thenReturn(Optional.of(new OpenQuestion()));

        assertThat(openQuestionService.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).isEqualTo(ClaimResult.CLAIMED);

        verify(openQuestionRepository, times(2)).claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID);
    }

    @Test
    public void testClaimIsRefusedAfterThreeAttempts() {
        when(openQuestionRepository.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).thenReturn(0);
        when(openQuestionRepository.findById(OPEN_QUESTION_ID)).thenReturn(Optional.of(new OpenQuestion()));

        assertThat(openQuestionService.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).isEqualTo(ClaimResult.REFUSED);

        verify(openQuestionRepository, times(3)).claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID);
    }

    @Test
    public void testClaimOfAClosedQuestionIsNotTriedAgain() {
        OpenQuestion openQuestion = mock(OpenQuestion.class);

        when(openQuestion.isClosed()).thenReturn(true);
        when(openQuestionRepository.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).thenReturn(0);
        when(openQuestionRepository.findById(OPEN_QUESTION_ID)).thenReturn(Optional.of(openQuestion));

        assertThat(openQuestionService.claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID)).isEqualTo(ClaimResult.REFUSED);

        verify(openQuestionRepository, times(1)).claim(OPEN_QUESTION_ID, ANSWER_MESSAGE_ID);
    }
}
