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
import static org.assertj.core.api.Assertions.within;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.openquestion.config.OpenQuestionIntTestConfiguration;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.repository.OpenQuestionRepository;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = OpenQuestionIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
public class OpenQuestionServiceIntTest {

    private static final String COMPONENT_NAME = "slack";
    private static final String CONVERSATION_ID = "C1";
    private static final long JOB_ID = 1L;

    @Autowired
    private OpenQuestionRepository openQuestionRepository;

    @Autowired
    private OpenQuestionService openQuestionService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @AfterEach
    public void afterEach() {
        openQuestionRepository.deleteAll();
    }

    @Test
    public void testCreateStoresEveryField() {
        Instant expiresAt = getFutureInstant();
        String resumeId = "resume".repeat(100);

        OpenQuestion openQuestion = buildOpenQuestion(CONVERSATION_ID, JOB_ID, expiresAt);

        openQuestion.setPersonId("U1");
        openQuestion.setResumeId(resumeId);
        openQuestion.setThreadId("thread1");

        OpenQuestion createdOpenQuestion = openQuestionService.create(openQuestion);

        OpenQuestion storedOpenQuestion = getOpenQuestion(createdOpenQuestion.getId());

        assertThat(storedOpenQuestion.getComponentName()).isEqualTo(COMPONENT_NAME);
        assertThat(storedOpenQuestion.getConnectionId()).isEqualTo(2L);
        assertThat(storedOpenQuestion.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(storedOpenQuestion.getThreadId()).isEqualTo("thread1");
        assertThat(storedOpenQuestion.getMessageId()).isEqualTo("question1");
        assertThat(storedOpenQuestion.getPersonId()).isEqualTo("U1");
        assertThat(storedOpenQuestion.getResumeId()).isEqualTo(resumeId);
        assertThat(storedOpenQuestion.getJobId()).isEqualTo(JOB_ID);
        assertThat(storedOpenQuestion.getCreatedDate()).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
        assertThat(storedOpenQuestion.getExpiresAt()).isEqualTo(expiresAt);
        assertThat(storedOpenQuestion.getAnswerMessageId()).isNull();
        assertThat(storedOpenQuestion.isClosed()).isFalse();
    }

    @Test
    public void testGetConversationOpenQuestionsReturnsOnlyThisConversation() {
        OpenQuestion firstOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion secondOpenQuestion = createOpenQuestion(CONVERSATION_ID, 2L);

        createOpenQuestion("C2", JOB_ID);

        OpenQuestion otherComponentOpenQuestion = buildOpenQuestion(CONVERSATION_ID, JOB_ID, getFutureInstant());

        otherComponentOpenQuestion.setComponentName("discord");

        openQuestionService.create(otherComponentOpenQuestion);

        assertThat(getConversationOpenQuestionIds())
            .containsExactly(firstOpenQuestion.getId(), secondOpenQuestion.getId());
    }

    @Test
    public void testExpiredQuestionIsReturnedOnlyWithAnAnswerMessage() {
        createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());

        OpenQuestion answeredOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());
        OpenQuestion claimedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());
        OpenQuestion unansweredOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());

        openQuestionService.close(answeredOpenQuestion.getId(), "answer1");
        openQuestionService.claim(claimedOpenQuestion.getId(), "answer2");
        openQuestionService.close(unansweredOpenQuestion.getId(), null);

        assertThat(getConversationOpenQuestionIds())
            .containsExactly(answeredOpenQuestion.getId(), claimedOpenQuestion.getId());
    }

    @Test
    public void testClosedQuestionIsReturnedOnlyWithAnAnswerMessage() {
        OpenQuestion answeredOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion unansweredOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.close(answeredOpenQuestion.getId(), "answer1");
        openQuestionService.close(unansweredOpenQuestion.getId(), null);

        assertThat(getConversationOpenQuestionIds()).containsExactly(answeredOpenQuestion.getId());
    }

    @Test
    public void testGetJobOpenQuestionsReturnsExpiredButNotClosedQuestions() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion expiredOpenQuestion = createOpenQuestion("C2", JOB_ID, getPastInstant());
        OpenQuestion closedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        createOpenQuestion(CONVERSATION_ID, 2L);

        openQuestionService.close(closedOpenQuestion.getId(), "answer1");

        assertThat(openQuestionService.getJobOpenQuestions(JOB_ID))
            .extracting(OpenQuestion::getId)
            .containsExactly(openQuestion.getId(), expiredOpenQuestion.getId());
    }

    @Test
    public void testClaimSucceedsOnceForDifferentMessages() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion otherOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer1")).isEqualTo(ClaimResult.CLAIMED);
        assertThat(openQuestionService.claim(openQuestion.getId(), "answer2")).isEqualTo(ClaimResult.REFUSED);

        assertOpenQuestion(openQuestion, "answer1", false);
        assertOpenQuestion(otherOpenQuestion, null, false);
    }

    @Test
    public void testClaimOfTheSameMessageIsRecognized() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(openQuestion.getId(), "answer1");

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer1"))
            .isEqualTo(ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE);

        openQuestionService.close(openQuestion.getId(), "answer1");

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer1"))
            .isEqualTo(ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE);
    }

    @Test
    public void testClaimOfAClosedQuestionIsRefused() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.close(openQuestion.getId(), null);

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer1")).isEqualTo(ClaimResult.REFUSED);

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testClaimOfAMissingQuestionIsRefused() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionRepository.deleteAll();

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer1")).isEqualTo(ClaimResult.REFUSED);
    }

    @Test
    public void testClaimSeesAReleaseCommittedDuringItsTransaction() throws Exception {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(openQuestion.getId(), "answer1");

        OpenQuestionRepository releasingOpenQuestionRepository = mock(
            OpenQuestionRepository.class, delegatesTo(openQuestionRepository));

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            doAnswer(invocation -> {
                int updatedRowCount = openQuestionRepository.claim(
                    invocation.getArgument(0), invocation.getArgument(1));

                Future<?> releaseFuture = executorService.submit(
                    () -> openQuestionService.release(openQuestion.getId(), "answer1"));

                releaseFuture.get(30, TimeUnit.SECONDS);

                return updatedRowCount;
            }).doAnswer(delegatesTo(openQuestionRepository))
                .when(releasingOpenQuestionRepository)
                .claim(anyLong(), anyString());

            OpenQuestionService releasingOpenQuestionService = new OpenQuestionServiceImpl(
                releasingOpenQuestionRepository);

            TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

            ClaimResult claimResult = transactionTemplate.execute(
                transactionStatus -> releasingOpenQuestionService.claim(openQuestion.getId(), "answer1"));

            assertThat(claimResult).isEqualTo(ClaimResult.CLAIMED);
        }

        assertOpenQuestion(openQuestion, "answer1", false);
    }

    @Test
    public void testParallelClaimsOfDifferentMessagesGiveOneClaim() throws Exception {
        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            for (int attempt = 0; attempt < 20; attempt++) {
                OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

                List<ClaimResult> claimResults = claimInParallel(
                    executorService, openQuestion, List.of("answer1", "answer2"));

                assertThat(claimResults).containsExactlyInAnyOrder(ClaimResult.CLAIMED, ClaimResult.REFUSED);

                assertOpenQuestion(
                    openQuestion, claimResults.getFirst() == ClaimResult.CLAIMED ? "answer1" : "answer2", false);
            }
        }
    }

    @Test
    public void testParallelClaimsOfTheSameMessageGiveOneClaim() throws Exception {
        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            for (int attempt = 0; attempt < 20; attempt++) {
                OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

                List<ClaimResult> claimResults = claimInParallel(
                    executorService, openQuestion, List.of("answer1", "answer1"));

                assertThat(claimResults).containsExactlyInAnyOrder(
                    ClaimResult.CLAIMED, ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE);

                assertOpenQuestion(openQuestion, "answer1", false);
            }
        }
    }

    @Test
    public void testCloseWritesTheAnswerMessage() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion otherOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.close(openQuestion.getId(), "answer1");

        assertOpenQuestion(openQuestion, "answer1", true);
        assertOpenQuestion(otherOpenQuestion, null, false);
    }

    @Test
    public void testCloseWithoutAnAnswerMessageClearsIt() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(openQuestion.getId(), "answer1");

        openQuestionService.close(openQuestion.getId(), null);

        assertOpenQuestion(openQuestion, null, true);
    }

    @Test
    public void testCloseKeepingAnswerMessage() {
        OpenQuestion claimedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion unclaimedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion otherOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(claimedOpenQuestion.getId(), "answer1");

        openQuestionService.closeKeepingAnswerMessage(claimedOpenQuestion.getId());
        openQuestionService.closeKeepingAnswerMessage(unclaimedOpenQuestion.getId());

        assertOpenQuestion(claimedOpenQuestion, "answer1", true);
        assertOpenQuestion(unclaimedOpenQuestion, null, true);
        assertOpenQuestion(otherOpenQuestion, null, false);
    }

    @Test
    public void testReleaseMakesTheQuestionClaimableAgain() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(openQuestion.getId(), "answer1");

        openQuestionService.release(openQuestion.getId(), "answer1");

        assertOpenQuestion(openQuestion, null, false);

        assertThat(openQuestionService.claim(openQuestion.getId(), "answer2")).isEqualTo(ClaimResult.CLAIMED);
    }

    @Test
    public void testReleaseLeavesAnotherClaimAlone() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.claim(openQuestion.getId(), "answer1");

        openQuestionService.release(openQuestion.getId(), "answer2");

        assertOpenQuestion(openQuestion, "answer1", false);
    }

    @Test
    public void testReleaseLeavesAClosedQuestionAlone() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.close(openQuestion.getId(), "answer1");

        openQuestionService.release(openQuestion.getId(), "answer1");

        assertOpenQuestion(openQuestion, "answer1", true);
    }

    @Test
    public void testCloseJobOpenQuestions() {
        OpenQuestion claimedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion unclaimedOpenQuestion = createOpenQuestion("C2", JOB_ID);
        OpenQuestion otherJobOpenQuestion = createOpenQuestion(CONVERSATION_ID, 2L);

        openQuestionService.claim(claimedOpenQuestion.getId(), "answer1");

        openQuestionService.closeJobOpenQuestions(JOB_ID);

        assertOpenQuestion(claimedOpenQuestion, "answer1", true);
        assertOpenQuestion(unclaimedOpenQuestion, null, true);
        assertOpenQuestion(otherJobOpenQuestion, null, false);
    }

    @Test
    public void testConfirmSentWritesTheMessage() {
        OpenQuestion openQuestion = buildOpenQuestion(CONVERSATION_ID, JOB_ID, getFutureInstant());

        openQuestion.setMessageId(null);

        OpenQuestion sendingOpenQuestion = openQuestionService.create(openQuestion);
        OpenQuestion otherOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        OpenQuestion storedOpenQuestion = getOpenQuestion(sendingOpenQuestion.getId());

        assertThat(storedOpenQuestion.getMessageId()).isNull();

        assertThat(getConversationOpenQuestionIds())
            .containsExactlyInAnyOrder(sendingOpenQuestion.getId(), otherOpenQuestion.getId());

        openQuestionService.confirmSent(sendingOpenQuestion.getId(), "question2");

        storedOpenQuestion = getOpenQuestion(sendingOpenQuestion.getId());

        assertThat(storedOpenQuestion.getConversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(storedOpenQuestion.getMessageId()).isEqualTo("question2");
        assertThat(storedOpenQuestion.getResumeId()).isEqualTo("resume1");
        assertThat(getOpenQuestion(otherOpenQuestion.getId()).getMessageId()).isEqualTo("question1");
    }

    @Test
    public void testCloseWithoutAnAnswerKeepsARecordedAnswer() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.close(openQuestion.getId(), "answer1");
        openQuestionService.close(openQuestion.getId(), null);

        OpenQuestion storedOpenQuestion = getOpenQuestion(openQuestion.getId());

        assertThat(storedOpenQuestion.isClosed()).isTrue();
        assertThat(storedOpenQuestion.getAnswerMessageId()).isEqualTo("answer1");
    }

    @Test
    public void testDelete() {
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
        OpenQuestion otherOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.delete(openQuestion.getId());

        assertThat(getConversationOpenQuestionIds()).containsExactly(otherOpenQuestion.getId());
    }

    @Test
    public void testDeleteExpiredBefore() {
        Instant instant = getPastInstant();

        createOpenQuestion(CONVERSATION_ID, JOB_ID, instant.minusSeconds(1));

        OpenQuestion laterExpiredOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID, instant.plusSeconds(1));
        OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);

        openQuestionService.deleteExpiredBefore(instant);

        assertThat(openQuestionRepository.findAll())
            .extracting(OpenQuestion::getId)
            .containsExactlyInAnyOrder(laterExpiredOpenQuestion.getId(), openQuestion.getId());
    }

    private void assertOpenQuestion(OpenQuestion openQuestion, @Nullable String answerMessageId, boolean closed) {
        OpenQuestion storedOpenQuestion = getOpenQuestion(openQuestion.getId());

        assertThat(storedOpenQuestion.getAnswerMessageId()).isEqualTo(answerMessageId);
        assertThat(storedOpenQuestion.isClosed()).isEqualTo(closed);
    }

    private static OpenQuestion buildOpenQuestion(String conversationId, long jobId, Instant expiresAt) {
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName(COMPONENT_NAME);
        openQuestion.setConnectionId(2L);
        openQuestion.setConversationId(conversationId);
        openQuestion.setExpiresAt(expiresAt);
        openQuestion.setJobId(jobId);
        openQuestion.setMessageId("question1");
        openQuestion.setResumeId("resume1");

        return openQuestion;
    }

    private List<ClaimResult> claimInParallel(
        ExecutorService executorService, OpenQuestion openQuestion, List<String> answerMessageIds) throws Exception {

        CyclicBarrier cyclicBarrier = new CyclicBarrier(answerMessageIds.size());
        List<Future<ClaimResult>> claimResultFutures = new ArrayList<>();

        for (String answerMessageId : answerMessageIds) {
            claimResultFutures.add(
                executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    return openQuestionService.claim(openQuestion.getId(), answerMessageId);
                }));
        }

        List<ClaimResult> claimResults = new ArrayList<>();

        for (Future<ClaimResult> claimResultFuture : claimResultFutures) {
            claimResults.add(claimResultFuture.get(30, TimeUnit.SECONDS));
        }

        return claimResults;
    }

    private OpenQuestion createOpenQuestion(String conversationId, long jobId) {
        return createOpenQuestion(conversationId, jobId, getFutureInstant());
    }

    private OpenQuestion createOpenQuestion(String conversationId, long jobId, Instant expiresAt) {
        return openQuestionService.create(buildOpenQuestion(conversationId, jobId, expiresAt));
    }

    private List<Long> getConversationOpenQuestionIds() {
        return openQuestionService.getConversationOpenQuestions(COMPONENT_NAME, CONVERSATION_ID)
            .stream()
            .map(OpenQuestion::getId)
            .toList();
    }

    private static Instant getFutureInstant() {
        Instant instant = Instant.now()
            .plus(1, ChronoUnit.HOURS);

        return instant.truncatedTo(ChronoUnit.MILLIS);
    }

    private OpenQuestion getOpenQuestion(long id) {
        return openQuestionRepository.findById(id)
            .orElseThrow();
    }

    private static Instant getPastInstant() {
        Instant instant = Instant.now()
            .minus(1, ChronoUnit.HOURS);

        return instant.truncatedTo(ChronoUnit.MILLIS);
    }
}
