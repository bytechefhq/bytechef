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

package com.bytechef.platform.openquestion.repository;

import com.bytechef.platform.openquestion.domain.OpenQuestion;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface OpenQuestionRepository extends ListCrudRepository<OpenQuestion, Long> {

    @Modifying
    @Query("""
        UPDATE open_question SET answer_message_id = :answerMessageId
        WHERE id = :id AND closed = FALSE AND answer_message_id IS NULL
        """)
    int claim(@Param("id") long id, @Param("answerMessageId") String answerMessageId);

    @Modifying
    @Query("UPDATE open_question SET closed = TRUE, answer_message_id = :answerMessageId WHERE id = :id")
    int close(@Param("id") long id, @Param("answerMessageId") String answerMessageId);

    @Modifying
    @Query("UPDATE open_question SET closed = TRUE, answer_message_id = NULL WHERE id = :id AND closed = FALSE")
    int closeUnanswered(@Param("id") long id);

    @Modifying
    @Query("UPDATE open_question SET closed = TRUE WHERE job_id = :jobId AND closed = FALSE")
    int closeByJobId(@Param("jobId") long jobId);

    @Modifying
    @Query("UPDATE open_question SET closed = TRUE WHERE id = :id AND closed = FALSE")
    int closeKeepingAnswerMessage(@Param("id") long id);

    @Modifying
    @Query("UPDATE open_question SET message_id = :messageId WHERE id = :id")
    int confirmSent(@Param("id") long id, @Param("messageId") String messageId);

    @Modifying
    @Query("DELETE FROM open_question WHERE expires_at < :instant")
    int deleteByExpiresAtBefore(@Param("instant") Instant instant);

    @Query("""
        SELECT * FROM open_question
        WHERE component_name = :componentName
            AND conversation_id = :conversationId
            AND (answer_message_id IS NOT NULL OR (closed = FALSE AND expires_at > :instant))
        ORDER BY created_date, id
        """)
    List<OpenQuestion> findAllByConversation(
        @Param("componentName") String componentName, @Param("conversationId") String conversationId,
        @Param("instant") Instant instant);

    List<OpenQuestion> findAllByJobIdAndClosedFalseOrderByCreatedDateAscIdAsc(long jobId);

    @Modifying
    @Query("""
        UPDATE open_question SET answer_message_id = NULL
        WHERE id = :id AND closed = FALSE AND answer_message_id = :answerMessageId
        """)
    int release(@Param("id") long id, @Param("answerMessageId") String answerMessageId);
}
