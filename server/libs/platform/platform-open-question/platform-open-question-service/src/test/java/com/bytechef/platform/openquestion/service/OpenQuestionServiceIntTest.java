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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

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
    public void testExpiredQuestionIsNotReturned() {
        createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());

        OpenQuestion claimedOpenQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID, getPastInstant());

        openQuestionService.close(claimedOpenQuestion.getId(), "answer1");

        assertThat(getConversationOpenQuestionIds()).isEmpty();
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
    public void testParallelClaimsOfDifferentMessagesGiveOneClaim() throws Exception {
        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            for (int attempt = 0; attempt < 20; attempt++) {
                OpenQuestion openQuestion = createOpenQuestion(CONVERSATION_ID, JOB_ID);
                CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
                List<Future<ClaimResult>> claimResultFutures = new ArrayList<>();

                for (String answerMessageId : List.of("answer1", "answer2")) {
                    claimResultFutures.add(
                        executorService.submit(() -> {
                            cyclicBarrier.await(10, TimeUnit.SECONDS);

                            return openQuestionService.claim(openQuestion.getId(), answerMessageId);
                        }));
                }

                Future<ClaimResult> firstClaimResultFuture = claimResultFutures.getFirst();
                Future<ClaimResult> secondClaimResultFuture = claimResultFutures.getLast();

                ClaimResult firstClaimResult = firstClaimResultFuture.get(30, TimeUnit.SECONDS);
                ClaimResult secondClaimResult = secondClaimResultFuture.get(30, TimeUnit.SECONDS);

                assertThat(List.of(firstClaimResult, secondClaimResult))
                    .containsExactlyInAnyOrder(ClaimResult.CLAIMED, ClaimResult.REFUSED);

                assertOpenQuestion(
                    openQuestion, firstClaimResult == ClaimResult.CLAIMED ? "answer1" : "answer2", false);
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

    private void assertOpenQuestion(OpenQuestion openQuestion, String answerMessageId, boolean closed) {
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
