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

package com.bytechef.automation.task.domain;

import com.bytechef.platform.configuration.domain.Environment;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table
public final class ApprovalTask {

    public enum Status {

        // Persisted as INT ordinal - append new values at the end only.
        OPEN, IN_PROGRESS, COMPLETED, EXPIRED;

        public boolean isTerminal() {
            return this == COMPLETED || this == EXPIRED;
        }
    }

    public enum Priority {
        HIGH, MEDIUM, LOW
    }

    private static final String DEFAULT_REQUEST_NAME = "ApprovalTask";
    private static final String ELLIPSIS = "\u2026";
    private static final int MAX_NAME_LENGTH = 255;

    @Id
    private Long id;

    @Column
    private String name;

    @Column
    private String description;

    @Column("job_id")
    private Long jobId;

    @Column("job_resume_id")
    private String jobResumeId;

    @Column
    private int environment;

    @Column
    private int status;

    @Column
    private int priority;

    @Column("assignee_id")
    private Long assigneeId;

    @Column("due_date")
    private Instant dueDate;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @CreatedDate
    @Column("created_date")
    private Instant createdDate;

    @LastModifiedBy
    @Column("last_modified_by")
    private String lastModifiedBy;

    @LastModifiedDate
    @Column("last_modified_date")
    private Instant lastModifiedDate;

    @Version
    private int version;

    public ApprovalTask() {
    }

    @PersistenceCreator
    public ApprovalTask(
        Long id, String name, String description, @Nullable Long jobId, String jobResumeId, int environment, int status,
        int priority, Long assigneeId, Instant dueDate, int version) {

        this.id = id;
        this.name = name;
        this.description = description;
        this.jobId = jobId;
        this.jobResumeId = jobResumeId;
        this.environment = environment;
        this.status = status;
        this.priority = priority;
        this.assigneeId = assigneeId;
        this.dueDate = dueDate;
        this.version = version;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static ApprovalTask ofRequest(
        @Nullable String title, @Nullable String description, String jobResumeId, @Nullable String expiresAt) {

        return builder()
            .name(title == null ? DEFAULT_REQUEST_NAME : shortenName(title))
            .description(description)
            .jobResumeId(jobResumeId)
            .status(Status.OPEN)
            .priority(Priority.MEDIUM)
            .dueDate(toDueDate(expiresAt))
            .build();
    }

    public void changeProgressStatus(Status targetStatus) {
        Status currentStatus = getStatus();

        if (targetStatus == currentStatus) {
            return;
        }

        if (currentStatus.isTerminal()) {
            throw new ApprovalTaskStatusException(
                "Cannot change approval task %s to %s; it is already %s".formatted(id, targetStatus, currentStatus));
        }

        if (targetStatus.isTerminal()) {
            throw new ApprovalTaskStatusException(
                "Cannot mark approval task %s as %s; only its resolution can".formatted(id, targetStatus));
        }

        this.status = targetStatus.ordinal();
    }

    public void complete() {
        checkUnresolved(Status.COMPLETED);

        this.status = Status.COMPLETED.ordinal();
    }

    public void expire() {
        checkUnresolved(Status.EXPIRED);

        this.status = Status.EXPIRED.ordinal();
    }

    public boolean isResolved() {
        Status currentStatus = getStatus();

        return currentStatus.isTerminal();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        ApprovalTask approvalTask = (ApprovalTask) o;

        return Objects.equals(id, approvalTask.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public @Nullable Long getJobId() {
        return jobId;
    }

    public String getJobResumeId() {
        return jobResumeId;
    }

    public Environment getEnvironment() {
        return toEnum(Environment.values(), environment, "environment");
    }

    public long getEnvironmentId() {
        return environment;
    }

    public Status getStatus() {
        return toEnum(Status.values(), status, "status");
    }

    public Priority getPriority() {
        return toEnum(Priority.values(), priority, "priority");
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public Instant getDueDate() {
        return dueDate;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public int getVersion() {
        return version;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setJobId(@Nullable Long jobId) {
        this.jobId = jobId;
    }

    public void setJobResumeId(String jobResumeId) {
        this.jobResumeId = jobResumeId;
    }

    public void setEnvironment(Environment environment) {
        if (environment != null) {
            this.environment = environment.ordinal();
        }
    }

    public void setStatus(Status status) {
        this.status = status == null ? Status.OPEN.ordinal() : status.ordinal();
    }

    public void setPriority(Priority priority) {
        this.priority = priority == null ? Priority.MEDIUM.ordinal() : priority.ordinal();
    }

    public void setAssigneeId(Long assigneeId) {
        this.assigneeId = assigneeId;
    }

    public void setDueDate(Instant dueDate) {
        this.dueDate = dueDate;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    private void checkUnresolved(Status targetStatus) {
        if (isResolved()) {
            throw new ApprovalTaskStatusException(
                "Cannot mark approval task %s as %s; it is already %s".formatted(id, targetStatus, getStatus()));
        }
    }

    private static String shortenName(String name) {
        if (name.length() <= MAX_NAME_LENGTH) {
            return name;
        }

        int end = MAX_NAME_LENGTH - ELLIPSIS.length();

        if (Character.isHighSurrogate(name.charAt(end - 1))) {
            end--;
        }

        return name.substring(0, end) + ELLIPSIS;
    }

    private static @Nullable Instant toDueDate(@Nullable String expiresAt) {
        if (expiresAt == null || expiresAt.isBlank()) {
            return null;
        }

        try {
            return Instant.parse(expiresAt);
        } catch (DateTimeParseException dateTimeParseException) {
            return null;
        }
    }

    private static <T extends Enum<T>> T toEnum(T[] values, int ordinal, String propertyName) {
        if (ordinal < 0 || ordinal >= values.length) {
            throw new IllegalStateException(
                "Invalid %s value: %d, expected 0..%d".formatted(propertyName, ordinal, values.length - 1));
        }

        return values[ordinal];
    }

    @Override
    public String toString() {
        return "ApprovalTask{" +
            "id=" + id +
            ", name='" + name + '\'' +
            ", description='" + description + '\'' +
            ", jobId=" + jobId +
            ", jobResumeId='" + jobResumeId + '\'' +
            ", environment=" + environment +
            ", status=" + status +
            ", priority=" + priority +
            ", assigneeId=" + assigneeId +
            ", dueDate=" + dueDate +
            ", createdBy='" + createdBy + '\'' +
            ", createdDate=" + createdDate +
            ", lastModifiedBy='" + lastModifiedBy + '\'' +
            ", lastModifiedDate=" + lastModifiedDate +
            ", version=" + version +
            '}';
    }

    /**
     * Builder for {@link ApprovalTask}.
     */
    public static class Builder {

        private Long id;
        private String name;
        private String description;
        private Long jobId;
        private String jobResumeId;
        private Environment environment;
        private Status status;
        private Priority priority;
        private Long assigneeId;
        private Instant dueDate;
        private int version;

        private Builder() {
        }

        public Builder id(Long id) {
            this.id = id;

            return this;
        }

        public Builder name(String name) {
            this.name = name;

            return this;
        }

        public Builder description(String description) {
            this.description = description;

            return this;
        }

        public Builder jobId(@Nullable Long jobId) {
            this.jobId = jobId;

            return this;
        }

        public Builder jobResumeId(String jobResumeId) {
            this.jobResumeId = jobResumeId;

            return this;
        }

        public Builder environment(Environment environment) {
            this.environment = environment;

            return this;
        }

        public Builder status(Status status) {
            this.status = status;

            return this;
        }

        public Builder priority(Priority priority) {
            this.priority = priority;

            return this;
        }

        public Builder assigneeId(Long assigneeId) {
            this.assigneeId = assigneeId;

            return this;
        }

        public Builder dueDate(Instant dueDate) {
            this.dueDate = dueDate;

            return this;
        }

        public Builder version(int version) {
            this.version = version;

            return this;
        }

        public ApprovalTask build() {
            ApprovalTask approvalTask = new ApprovalTask();

            approvalTask.id = this.id;
            approvalTask.name = this.name;
            approvalTask.description = this.description;
            approvalTask.jobId = jobId;
            approvalTask.jobResumeId = jobResumeId;
            approvalTask.environment = environment == null ? 0 : environment.ordinal();
            approvalTask.status = status == null ? Status.OPEN.ordinal() : status.ordinal();
            approvalTask.priority = priority == null ? Priority.MEDIUM.ordinal() : priority.ordinal();
            approvalTask.assigneeId = assigneeId;
            approvalTask.dueDate = dueDate;
            approvalTask.version = this.version;

            return approvalTask;
        }
    }
}
