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
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface OpenQuestionService {

    OpenQuestion create(OpenQuestion openQuestion);

    List<OpenQuestion> getConversationOpenQuestions(String componentName, String conversationId);

    List<OpenQuestion> getJobOpenQuestions(long jobId);

    ClaimResult claim(long id, String answerMessageId);

    void release(long id, String answerMessageId);

    void close(long id, @Nullable String answerMessageId);

    void closeKeepingAnswerMessage(long id);

    void closeJobOpenQuestions(long jobId);

    void confirmSent(long id, String messageId);

    void delete(long id);

    void deleteExpiredBefore(Instant instant);

    enum ClaimResult {
        CLAIMED, ALREADY_CLAIMED_BY_THIS_MESSAGE, REFUSED
    }
}
