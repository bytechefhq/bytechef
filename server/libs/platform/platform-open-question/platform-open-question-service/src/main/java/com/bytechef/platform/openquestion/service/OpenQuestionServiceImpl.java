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

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.repository.OpenQuestionRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class OpenQuestionServiceImpl implements OpenQuestionService {

    private final OpenQuestionRepository openQuestionRepository;

    @SuppressFBWarnings("EI")
    public OpenQuestionServiceImpl(OpenQuestionRepository openQuestionRepository) {
        this.openQuestionRepository = openQuestionRepository;
    }

    @Override
    public OpenQuestion create(OpenQuestion openQuestion) {
        return openQuestionRepository.save(openQuestion);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpenQuestion> getConversationOpenQuestions(String componentName, String conversationId) {
        return openQuestionRepository.findAllByConversation(componentName, conversationId, Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpenQuestion> getJobOpenQuestions(long jobId) {
        return openQuestionRepository.findAllByJobIdAndClosedFalseOrderByCreatedDateAscIdAsc(jobId);
    }

    @Override
    public ClaimResult claim(long id, String answerMessageId) {
        if (openQuestionRepository.claim(id, answerMessageId) > 0) {
            return ClaimResult.CLAIMED;
        }

        return openQuestionRepository.findById(id)
            .map(OpenQuestion::getAnswerMessageId)
            .filter(answerMessageId::equals)
            .map(claimedAnswerMessageId -> ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE)
            .orElse(ClaimResult.REFUSED);
    }

    @Override
    public void release(long id, String answerMessageId) {
        openQuestionRepository.release(id, answerMessageId);
    }

    @Override
    public void close(long id, @Nullable String answerMessageId) {
        openQuestionRepository.close(id, answerMessageId);
    }

    @Override
    public void closeJobOpenQuestions(long jobId) {
        openQuestionRepository.closeByJobId(jobId);
    }

    @Override
    public void deleteExpiredBefore(Instant instant) {
        openQuestionRepository.deleteByExpiresAtBefore(instant);
    }
}
