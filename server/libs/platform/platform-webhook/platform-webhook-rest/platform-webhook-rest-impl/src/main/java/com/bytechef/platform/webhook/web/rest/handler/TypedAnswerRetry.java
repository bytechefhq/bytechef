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

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
class TypedAnswerRetry {

    private static final Logger log = LoggerFactory.getLogger(TypedAnswerRetry.class);

    private final Duration maxResendAge;
    private final String messengerName;
    private final OpenQuestionService openQuestionService;
    private final Duration pauseTime;
    private final Duration waitTime;

    TypedAnswerRetry(
        String messengerName, OpenQuestionService openQuestionService, Duration maxResendAge, Duration waitTime,
        Duration pauseTime) {

        this.maxResendAge = maxResendAge;
        this.messengerName = messengerName;
        this.openQuestionService = openQuestionService;
        this.pauseTime = pauseTime;
        this.waitTime = waitTime;
    }

    Result resolve(String messageId, Instant messageDate, Attempt attempt) {
        Instant startedAt = Instant.now();

        Instant waitUntil = startedAt.plus(waitTime);

        AtomicReference<OpenQuestion> failedOpenQuestionReference = new AtomicReference<>();

        Result result = attempt.resolve(false, failedOpenQuestionReference::set);

        if (result == null) {
            return Result.PASSED_ON;
        }

        while (result == Result.RETRY && waitUntil.isAfter(Instant.now())) {
            if (!pause()) {
                if (maxResendAge.isZero()) {
                    releaseWhenInterrupted(failedOpenQuestionReference.get(), messageId);
                }

                return Result.RETRY;
            }

            result = Objects.requireNonNullElse(
                attempt.resolve(false, failedOpenQuestionReference::set), Result.RETRY);
        }

        if (result != Result.RETRY || !isTooOldToResend(messageDate)) {
            return result;
        }

        result = attempt.resolve(true, failedOpenQuestionReference::set);

        if (result != null) {
            return result == Result.RETRY ? Result.ANSWERED : result;
        }

        OpenQuestion failedOpenQuestion = failedOpenQuestionReference.get();

        if (failedOpenQuestion == null) {
            return Result.PASSED_ON;
        }

        releaseAfterLastAttempt(failedOpenQuestion, messageId);

        return Result.ANSWERED;
    }

    private boolean isTooOldToResend(Instant messageDate) {
        Instant now = Instant.now();

        return messageDate.isBefore(now.minus(maxResendAge));
    }

    private boolean pause() {
        try {
            Thread.sleep(pauseTime);

            return true;
        } catch (InterruptedException interruptedException) {
            Thread thread = Thread.currentThread();

            thread.interrupt();

            return false;
        }
    }

    private void release(OpenQuestion openQuestion, String messageId) {
        try {
            openQuestionService.release(openQuestion.getId(), messageId);
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Could not release the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                exceptionClass.getName());
        }
    }

    private void releaseAfterLastAttempt(OpenQuestion openQuestion, String messageId) {
        log.warn(
            "This was the last attempt, so the open question {} of job {} did not get the message typed in {}",
            openQuestion.getId(), openQuestion.getJobId(), messengerName);

        release(openQuestion, messageId);
    }

    private void releaseWhenInterrupted(@Nullable OpenQuestion openQuestion, String messageId) {
        if (openQuestion == null) {
            return;
        }

        boolean interrupted = Thread.interrupted();

        try {
            releaseAfterLastAttempt(openQuestion, messageId);
        } finally {
            if (interrupted) {
                Thread thread = Thread.currentThread();

                thread.interrupt();
            }
        }
    }

    @FunctionalInterface
    interface Attempt {

        @Nullable
        Result resolve(boolean lastAttempt, Consumer<OpenQuestion> failedResumeConsumer);
    }
}
