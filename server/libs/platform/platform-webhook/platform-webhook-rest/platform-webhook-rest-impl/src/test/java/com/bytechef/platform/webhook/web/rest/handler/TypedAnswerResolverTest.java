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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Messenger;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Note;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.TypedAnswer;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class TypedAnswerResolverTest {

    private static final Responder RESPONDER = Responder.telegram("7", "@ann", Set.of(10L));

    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final Messenger messenger = mock(Messenger.class);
    private final InMemoryOpenQuestionService openQuestionService = new InMemoryOpenQuestionService();
    private final TypedAnswerResolver typedAnswerResolver = new TypedAnswerResolver(
        mock(ApprovalResolutionLookup.class), jobResumeFacade, openQuestionService);

    @BeforeEach
    void setUp() {
        when(messenger.isAskedBefore(any())).thenReturn(true);
        when(messenger.isAskedInPlace(any())).thenReturn(true);
        when(messenger.toResponder(any())).thenReturn(RESPONDER);
    }

    @Test
    void testAnAnswerResumesTheRunAndClosesTheQuestion() {
        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply("resume-1", "Graz", RESPONDER)).thenReturn(JobResumeOutcome.OK);

        assertThat(resolve(false)).isEqualTo(Result.ANSWERED);

        OpenQuestion openQuestion = openQuestionService.get(1);

        assertThat(openQuestion.isClosed()).isTrue();
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo("43");

        verify(messenger).markAnswered(any());
    }

    @Test
    void testTheMessengerDecidesWhereAQuestionWasAsked() {
        openQuestionService.add(question(1));

        when(messenger.isAskedInPlace(any())).thenReturn(false);

        assertUntouched();
    }

    @Test
    void testTheMessengerDecidesWhetherAQuestionWasAskedBefore() {
        openQuestionService.add(question(1));

        when(messenger.isAskedBefore(any())).thenReturn(false);

        assertUntouched();
    }

    @Test
    void testTwoQuestionsGetANoteAndNoAnswer() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        assertThat(resolve(false)).isEqualTo(Result.ANSWERED);

        verify(messenger).postNote(any(), eq(Note.MORE_THAN_ONE_QUESTION));
        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAnExceptionBeforeTheLastAttemptKeepsTheClaim() {
        givenFailure();

        assertThat(resolve(false)).isEqualTo(Result.RETRY);
        assertThat(openQuestionService.get(1)
            .getAnswerMessageId()).isEqualTo("43");
    }

    @Test
    void testAnExceptionOnTheLastAttemptReleasesTheClaimAndRetries() {
        givenFailure();

        assertThat(resolve(true)).isEqualTo(Result.RETRY);
        assertThat(openQuestionService.get(1)
            .getAnswerMessageId()).isNull();
    }

    @Test
    void testAWrappedExceptionIsLoggedByItsCause(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new RuntimeException(new IllegalStateException("secret text")));

        resolve(false);

        assertThat(capturedOutput.getAll()).contains("IllegalStateException")
            .doesNotContain("secret text");
        verify(messenger).onResumeFailed(any());
    }

    private void assertUntouched() {
        assertThat(resolve(false)).isEqualTo(Result.PASSED_ON);
        assertThat(openQuestionService.get(1)
            .getAnswerMessageId()).isNull();

        verify(messenger, never()).postNote(any(), any());
        verifyNoInteractions(jobResumeFacade);
    }

    private void givenFailure() {
        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));
    }

    private static OpenQuestion question(long id) {
        Instant now = Instant.now();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("telegram");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId("7");
        openQuestion.setExpiresAt(now.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(5);
        openQuestion.setMessageId("42");
        openQuestion.setPersonId("7");
        openQuestion.setResumeId("resume-" + id);

        ReflectionTestUtils.setField(openQuestion, "createdDate", now);

        return openQuestion;
    }

    private Result resolve(boolean lastAttempt) {
        List<OpenQuestion> openQuestions = openQuestionService.getConversationOpenQuestions("telegram", "7");

        return typedAnswerResolver.resolve(
            new TypedAnswer("telegram", "7", "43", "Graz", "7", lastAttempt), openQuestions, messenger);
    }
}
