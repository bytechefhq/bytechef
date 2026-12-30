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
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class TypedAnswerResolver {

    private static final Duration MAX_SENDING_TIME = Duration.ofMinutes(1);
    private static final Duration MAX_SUSPEND_WAIT = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(TypedAnswerResolver.class);

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final JobResumeFacade jobResumeFacade;
    private final OpenQuestionService openQuestionService;

    @SuppressFBWarnings("EI")
    public TypedAnswerResolver(
        ApprovalResolutionLookup approvalResolutionLookup, JobResumeFacade jobResumeFacade,
        OpenQuestionService openQuestionService) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.jobResumeFacade = jobResumeFacade;
        this.openQuestionService = openQuestionService;
    }

    public Result resolve(
        TypedAnswer typedAnswer, List<OpenQuestion> verifiedOpenQuestions, Messenger messenger) {

        if (isAnsweredBy(verifiedOpenQuestions, typedAnswer)) {
            return Result.ANSWERED;
        }

        if (!typedAnswer.lastAttempt() && isAnyBeingSent(verifiedOpenQuestions, typedAnswer, messenger)) {
            return Result.RETRY;
        }

        List<OpenQuestion> askedOpenQuestions = verifiedOpenQuestions.stream()
            .filter(openQuestion -> !openQuestion.isClosed())
            .filter(openQuestion -> !isExpired(openQuestion) || isClaimedBy(openQuestion, typedAnswer))
            .filter(messenger::isAskedBefore)
            .filter(messenger::isAskedInPlace)
            .filter(openQuestion -> isAskedPerson(openQuestion, typedAnswer))
            .toList();

        if (askedOpenQuestions.isEmpty()) {
            return Result.PASSED_ON;
        }

        OpenQuestion openQuestion = askedOpenQuestions.getFirst();

        if (askedOpenQuestions.size() > 1) {
            messenger.postNote(openQuestion, Note.MORE_THAN_ONE_QUESTION);

            return Result.ANSWERED;
        }

        return answer(openQuestion, typedAnswer, messenger);
    }

    private Result answer(OpenQuestion openQuestion, TypedAnswer typedAnswer, Messenger messenger) {

        ClaimResult claimResult;
        JobResumeOutcome jobResumeOutcome;
        boolean queued;

        try {
            claimResult = openQuestionService.claim(openQuestion.getId(), typedAnswer.messageId());

            if (claimResult == ClaimResult.REFUSED) {
                log.info(
                    "Another message already answers the open question {} of job {}, so a message typed in {} passes on",
                    openQuestion.getId(), openQuestion.getJobId(), typedAnswer.componentName());

                return Result.PASSED_ON;
            }

            jobResumeOutcome = jobResumeFacade.resumeJobWithReply(
                openQuestion.getResumeId(), typedAnswer.text(), messenger.toResponder(openQuestion));
            queued = jobResumeOutcome == JobResumeOutcome.INVALID_ID &&
                approvalResolutionLookup.checkQueued(openQuestion.getResumeId());
        } catch (Exception exception) {
            log.warn(
                "Could not answer the open question {} of job {} with a typed message in {}: {}", openQuestion.getId(),
                openQuestion.getJobId(), typedAnswer.componentName(), getClassName(exception));

            if (typedAnswer.lastAttempt()) {
                log.warn(
                    "This was the last attempt, so the open question {} of job {} did not get the message typed in {}",
                    openQuestion.getId(), openQuestion.getJobId(), typedAnswer.componentName());

                release(openQuestion, typedAnswer);
            }

            messenger.onResumeFailed(openQuestion);

            return Result.RETRY;
        }

        if (jobResumeOutcome == JobResumeOutcome.OK) {
            close(openQuestion, typedAnswer.messageId());
            messenger.markAnswered(openQuestion);

            return Result.ANSWERED;
        }

        if (jobResumeOutcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            release(openQuestion, typedAnswer);

            return typedAnswer.lastAttempt() || isOlderThan(openQuestion, MAX_SUSPEND_WAIT)
                ? Result.PASSED_ON : Result.RETRY;
        }

        if (jobResumeOutcome == JobResumeOutcome.NOT_ALLOWED) {
            release(openQuestion, typedAnswer);

            return Result.PASSED_ON;
        }

        if (queued) {
            release(openQuestion, typedAnswer);
            messenger.postNote(openQuestion, Note.WAITING_FOR_ANOTHER_STEP);

            return Result.ANSWERED;
        }

        log.info(
            "A message typed in {} did not answer the open question {} of job {}: {}", typedAnswer.componentName(),
            openQuestion.getId(), openQuestion.getJobId(), jobResumeOutcome);

        if (claimResult == ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE ||
            isAnsweredByParallelDelivery(openQuestion, typedAnswer)) {

            return Result.ANSWERED;
        }

        close(openQuestion, null);

        return Result.PASSED_ON;
    }

    private void close(OpenQuestion openQuestion, @Nullable String answerMessageId) {
        try {
            openQuestionService.close(openQuestion.getId(), answerMessageId);
        } catch (Exception exception) {
            log.warn(
                "Could not close the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                getClassName(exception));
        }
    }

    private static String getClassName(Exception exception) {
        Throwable cause = exception.getCause();

        Class<? extends Throwable> failureClass = cause == null ? exception.getClass() : cause.getClass();

        return failureClass.getName();
    }

    private static boolean isAnsweredBy(List<OpenQuestion> openQuestions, TypedAnswer typedAnswer) {
        return openQuestions.stream()
            .filter(OpenQuestion::isClosed)
            .anyMatch(openQuestion -> isClaimedBy(openQuestion, typedAnswer));
    }

    private boolean isAnsweredByParallelDelivery(OpenQuestion openQuestion, TypedAnswer typedAnswer) {
        try {
            List<OpenQuestion> openQuestions = openQuestionService.getConversationOpenQuestions(
                typedAnswer.componentName(), typedAnswer.conversationId());

            return isAnsweredBy(
                openQuestions.stream()
                    .filter(curOpenQuestion -> Objects.equals(curOpenQuestion.getId(), openQuestion.getId()))
                    .toList(),
                typedAnswer);
        } catch (Exception exception) {
            log.warn(
                "Could not read the open question {} of job {} again: {}", openQuestion.getId(),
                openQuestion.getJobId(), getClassName(exception));

            return false;
        }
    }

    private static boolean isAnyBeingSent(
        List<OpenQuestion> openQuestions, TypedAnswer typedAnswer, Messenger messenger) {

        return openQuestions.stream()
            .filter(openQuestion -> !openQuestion.isClosed() && openQuestion.getMessageId() == null)
            .filter(openQuestion -> !isOlderThan(openQuestion, MAX_SENDING_TIME))
            .filter(messenger::isBeingSentInPlace)
            .anyMatch(openQuestion -> isAskedPerson(openQuestion, typedAnswer));
    }

    private static boolean isAskedPerson(OpenQuestion openQuestion, TypedAnswer typedAnswer) {
        String personId = openQuestion.getPersonId();

        return personId == null || personId.equals(typedAnswer.personId());
    }

    private static boolean isClaimedBy(OpenQuestion openQuestion, TypedAnswer typedAnswer) {
        return Objects.equals(openQuestion.getAnswerMessageId(), typedAnswer.messageId());
    }

    private static boolean isExpired(OpenQuestion openQuestion) {
        Instant expiresAt = openQuestion.getExpiresAt();

        return !expiresAt.isAfter(Instant.now());
    }

    private static boolean isOlderThan(OpenQuestion openQuestion, Duration age) {
        Instant now = Instant.now();
        Instant createdDate = openQuestion.getCreatedDate();

        return createdDate.isBefore(now.minus(age));
    }

    private void release(OpenQuestion openQuestion, TypedAnswer typedAnswer) {
        try {
            openQuestionService.release(openQuestion.getId(), typedAnswer.messageId());
        } catch (Exception exception) {
            log.warn(
                "Could not release the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                getClassName(exception));
        }
    }

    public interface Messenger {

        boolean isAskedBefore(OpenQuestion openQuestion);

        boolean isAskedInPlace(OpenQuestion openQuestion);

        boolean isBeingSentInPlace(OpenQuestion openQuestion);

        void markAnswered(OpenQuestion openQuestion);

        default void onResumeFailed(OpenQuestion openQuestion) {
        }

        void postNote(OpenQuestion openQuestion, Note note);

        Responder toResponder(OpenQuestion openQuestion);
    }

    public enum Note {
        MORE_THAN_ONE_QUESTION, WAITING_FOR_ANOTHER_STEP
    }

    public enum Result {
        ANSWERED(200, true), PASSED_ON(200, false), RETRY(503, true);

        private final boolean last;
        private final int status;

        Result(int status, boolean last) {
            this.last = last;
            this.status = status;
        }

        public int getStatus() {
            return status;
        }

        public boolean isFinal() {
            return last;
        }
    }

    public record TypedAnswer(
        String componentName, String conversationId, String messageId, String text, String personId,
        boolean lastAttempt) {
    }
}
