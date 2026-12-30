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

package com.bytechef.platform.webhook.web.rest.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class TypedAnswerRetryTest {

    private static final Duration LONG_WAIT = Duration.ofSeconds(30);

    private final OpenQuestionService openQuestionService = mock(OpenQuestionService.class);

    @Test
    void testAFinalResultIsNotTriedAgain() {
        Attempts attempts = new Attempts(false, Result.ANSWERED);

        assertThat(resolve(LONG_WAIT, 0, attempts)).isEqualTo(Result.ANSWERED);

        attempts.assertLastAttempts(false);
    }

    @Test
    void testAFailedFirstLookupPassesOn() {
        Attempts attempts = new Attempts(false, (Result) null);

        assertThat(resolve(LONG_WAIT, 0, attempts)).isEqualTo(Result.PASSED_ON);

        attempts.assertLastAttempts(false);
    }

    @Test
    void testARetryIsTriedAgainInTheSameCall() {
        Attempts attempts = new Attempts(false, Result.RETRY, Result.RETRY, Result.ANSWERED);

        assertThat(resolve(LONG_WAIT, 0, attempts)).isEqualTo(Result.ANSWERED);

        attempts.assertLastAttempts(false, false, false);
    }

    @Test
    void testAFailedLookupAfterARetryIsTriedAgain() {
        Attempts attempts = new Attempts(false, Result.RETRY, null, Result.PASSED_ON);

        assertThat(resolve(LONG_WAIT, 0, attempts)).isEqualTo(Result.PASSED_ON);

        attempts.assertLastAttempts(false, false, false);
    }

    @Test
    void testAYoungMessageIsSentAgain() {
        Attempts attempts = new Attempts(false, Result.RETRY);

        assertThat(resolve(Duration.ZERO, 50, attempts)).isEqualTo(Result.RETRY);

        attempts.assertLastAttempts(false);
    }

    @Test
    void testTheLastAttemptOfAnOldMessageDecides() {
        Attempts attempts = new Attempts(false, Result.RETRY, Result.PASSED_ON);

        assertThat(resolve(Duration.ZERO, 70, attempts)).isEqualTo(Result.PASSED_ON);

        attempts.assertLastAttempts(false, true);
    }

    @Test
    void testAFailedResumeOnTheLastAttemptEndsTheResending() {
        Attempts attempts = new Attempts(true, Result.RETRY, Result.RETRY);

        assertThat(resolve(Duration.ZERO, 70, attempts)).isEqualTo(Result.ANSWERED);

        attempts.assertLastAttempts(false, true);
    }

    @Test
    void testAFailedLookupOnTheLastAttemptPassesOnWhenNoResumeFailed() {
        assertThat(resolve(Duration.ZERO, 70, new Attempts(false, Result.RETRY, null))).isEqualTo(Result.PASSED_ON);

        verify(openQuestionService, never()).release(anyLong(), any());
    }

    @Test
    void testAFailedLookupOnTheLastAttemptAfterAFailedResumeReleasesTheClaim(CapturedOutput capturedOutput) {
        assertThat(resolve(Duration.ZERO, 70, new Attempts(true, Result.RETRY, null))).isEqualTo(Result.ANSWERED);

        verify(openQuestionService).release(5, "message-1");

        assertThat(capturedOutput).contains(
            "the open question 5 of job 6 did not get the message typed in Pigeon");
    }

    private Result resolve(Duration waitTime, long ageInSeconds, Attempts attempts) {
        TypedAnswerRetry typedAnswerRetry = new TypedAnswerRetry(
            "Pigeon", openQuestionService, Duration.ofSeconds(60), waitTime, Duration.ofMillis(1));

        Instant now = Instant.now();

        return typedAnswerRetry.resolve("message-1", now.minusSeconds(ageInSeconds), attempts);
    }

    private static final class Attempts implements TypedAnswerRetry.Attempt {

        private final List<Boolean> lastAttempts = new ArrayList<>();
        private final boolean resumeFails;
        private final List<@Nullable Result> results;

        private Attempts(boolean resumeFails, @Nullable Result... results) {
            this.resumeFails = resumeFails;
            this.results = Arrays.asList(results);
        }

        @Override
        public @Nullable Result resolve(boolean lastAttempt, Consumer<OpenQuestion> failedResumeConsumer) {
            Result result = results.get(lastAttempts.size());

            lastAttempts.add(lastAttempt);

            if (resumeFails && result == Result.RETRY) {
                OpenQuestion openQuestion = new OpenQuestion();

                ReflectionTestUtils.setField(openQuestion, "id", 5L);

                openQuestion.setJobId(6L);

                failedResumeConsumer.accept(openQuestion);
            }

            return result;
        }

        private void assertLastAttempts(Boolean... expectedLastAttempts) {
            assertThat(lastAttempts).containsExactly(expectedLastAttempts);
        }
    }
}
