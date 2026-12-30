/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.domain;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * The run that an App Event request created for one subscribed trigger. The row and its run are created in one
 * transaction. The row is deleted together with its request, and it stays when the run is deleted.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_event_dispatch")
public class AppEventDispatch {

    @Column("app_event_request_id")
    private long appEventRequestId;

    @Column("created_date")
    @CreatedDate
    private @Nullable Instant createdDate;

    @Id
    private @Nullable Long id;

    // The job may have been deleted
    @Column("job_id")
    private long jobId;

    // The integration instance id or the project deployment id
    @Column("job_principal_id")
    private long jobPrincipalId;

    @Column("start_requested_date")
    private @Nullable Instant startRequestedDate;

    @Column("trigger_name")
    private @Nullable String triggerName;

    @Column
    private int type;

    @Column("workflow_uuid")
    private @Nullable String workflowUuid;

    private AppEventDispatch() {
    }

    public AppEventDispatch(
        long appEventRequestId, WorkflowExecutionId workflowExecutionId, long jobId, Instant startRequestedDate) {

        PlatformType platformType = workflowExecutionId.getType();

        this.appEventRequestId = appEventRequestId;
        this.jobId = jobId;
        this.jobPrincipalId = workflowExecutionId.getJobPrincipalId();
        this.startRequestedDate = startRequestedDate;
        this.triggerName = workflowExecutionId.getTriggerName();
        this.type = platformType.ordinal();
        this.workflowUuid = workflowExecutionId.getWorkflowUuid();
    }

    @Override
    public boolean equals(@Nullable Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppEventDispatch appEventDispatch)) {
            return false;
        }

        return id != null && Objects.equals(id, appEventDispatch.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public long getAppEventRequestId() {
        return appEventRequestId;
    }

    public @Nullable Instant getCreatedDate() {
        return createdDate;
    }

    public @Nullable Long getId() {
        return id;
    }

    public long getJobId() {
        return jobId;
    }

    public long getJobPrincipalId() {
        return jobPrincipalId;
    }

    public Instant getStartRequestedDate() {
        return Objects.requireNonNull(startRequestedDate);
    }

    public String getTriggerName() {
        return Objects.requireNonNull(triggerName);
    }

    public PlatformType getType() {
        return PlatformType.values()[type];
    }

    public String getWorkflowUuid() {
        return Objects.requireNonNull(workflowUuid);
    }

    @Override
    public String toString() {
        return "AppEventDispatch{" +
            "id=" + id +
            ", appEventRequestId=" + appEventRequestId +
            ", type=" + type +
            ", jobPrincipalId=" + jobPrincipalId +
            ", workflowUuid='" + workflowUuid + '\'' +
            ", triggerName='" + triggerName + '\'' +
            ", jobId=" + jobId +
            ", createdDate=" + createdDate +
            ", startRequestedDate=" + startRequestedDate +
            '}';
    }
}
