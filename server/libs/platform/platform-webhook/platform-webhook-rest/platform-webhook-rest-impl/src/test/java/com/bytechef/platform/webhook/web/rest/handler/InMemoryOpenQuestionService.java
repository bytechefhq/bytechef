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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
class InMemoryOpenQuestionService implements OpenQuestionService {

    private final List<OpenQuestion> openQuestions = new ArrayList<>();

    synchronized void add(OpenQuestion openQuestion) {
        openQuestions.add(openQuestion);
    }

    synchronized OpenQuestion get(long id) {
        return openQuestions.stream()
            .filter(openQuestion -> openQuestion.getId() == id)
            .findFirst()
            .orElseThrow();
    }

    @Override
    public OpenQuestion create(OpenQuestion openQuestion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public synchronized List<OpenQuestion> getConversationOpenQuestions(
        String componentName, String conversationId) {

        return openQuestions.stream()
            .filter(openQuestion -> componentName.equals(openQuestion.getComponentName()))
            .filter(openQuestion -> conversationId.equals(openQuestion.getConversationId()))
            .filter(InMemoryOpenQuestionService::isFound)
            .map(InMemoryOpenQuestionService::copy)
            .toList();
    }

    @Override
    public List<OpenQuestion> getJobOpenQuestions(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public synchronized ClaimResult claim(long id, String answerMessageId) {
        OpenQuestion openQuestion = get(id);

        if (answerMessageId.equals(openQuestion.getAnswerMessageId())) {
            return ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE;
        }

        if (openQuestion.isClosed() || openQuestion.getAnswerMessageId() != null) {
            return ClaimResult.REFUSED;
        }

        ReflectionTestUtils.setField(openQuestion, "answerMessageId", answerMessageId);

        return ClaimResult.CLAIMED;
    }

    @Override
    public synchronized void release(long id, String answerMessageId) {
        OpenQuestion openQuestion = get(id);

        if (!openQuestion.isClosed() && Objects.equals(openQuestion.getAnswerMessageId(), answerMessageId)) {
            ReflectionTestUtils.setField(openQuestion, "answerMessageId", null);
        }
    }

    @Override
    public synchronized void close(long id, @Nullable String answerMessageId) {
        OpenQuestion openQuestion = get(id);

        if (answerMessageId != null || !openQuestion.isClosed()) {
            ReflectionTestUtils.setField(openQuestion, "answerMessageId", answerMessageId);
            ReflectionTestUtils.setField(openQuestion, "closed", true);
        }
    }

    @Override
    public void closeKeepingAnswerMessage(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public synchronized void confirmSent(long id, String messageId) {
        OpenQuestion openQuestion = get(id);

        openQuestion.setMessageId(messageId);
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void closeJobOpenQuestions(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteExpiredBefore(Instant instant) {
        throw new UnsupportedOperationException();
    }

    private static OpenQuestion copy(OpenQuestion openQuestion) {
        return JsonUtils.read(JsonUtils.write(openQuestion), OpenQuestion.class);
    }

    private static boolean isFound(OpenQuestion openQuestion) {
        Instant expiresAt = openQuestion.getExpiresAt();

        return openQuestion.getAnswerMessageId() != null ||
            !openQuestion.isClosed() && expiresAt.isAfter(Instant.now());
    }
}
