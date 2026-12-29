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

package com.bytechef.platform.openquestion.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("open_question")
public class OpenQuestion {

    @Column("answer_message_id")
    private @Nullable String answerMessageId;

    @Column("closed")
    private boolean closed;

    @Column("component_name")
    private String componentName;

    @Column("connection_id")
    private long connectionId;

    @Column("conversation_id")
    private String conversationId;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("expires_at")
    private Instant expiresAt;

    @Id
    private Long id;

    @Column("job_id")
    private long jobId;

    @Column("message_id")
    private @Nullable String messageId;

    @Column("person_id")
    private @Nullable String personId;

    @Column("resume_id")
    private String resumeId;

    @Column("thread_id")
    private @Nullable String threadId;

    public OpenQuestion() {
    }

    public @Nullable String getAnswerMessageId() {
        return answerMessageId;
    }

    public String getComponentName() {
        return componentName;
    }

    public long getConnectionId() {
        return connectionId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Long getId() {
        return id;
    }

    public long getJobId() {
        return jobId;
    }

    public @Nullable String getMessageId() {
        return messageId;
    }

    public @Nullable String getPersonId() {
        return personId;
    }

    public String getResumeId() {
        return resumeId;
    }

    public @Nullable String getThreadId() {
        return threadId;
    }

    public boolean isClosed() {
        return closed;
    }

    public void setComponentName(String componentName) {
        this.componentName = componentName;
    }

    public void setConnectionId(long connectionId) {
        this.connectionId = connectionId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setJobId(long jobId) {
        this.jobId = jobId;
    }

    public void setMessageId(@Nullable String messageId) {
        this.messageId = messageId;
    }

    public void setPersonId(@Nullable String personId) {
        this.personId = personId;
    }

    public void setResumeId(String resumeId) {
        this.resumeId = resumeId;
    }

    public void setThreadId(@Nullable String threadId) {
        this.threadId = threadId;
    }
}
