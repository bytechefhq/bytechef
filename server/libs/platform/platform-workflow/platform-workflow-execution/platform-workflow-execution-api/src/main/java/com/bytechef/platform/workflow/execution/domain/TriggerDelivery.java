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

package com.bytechef.platform.workflow.execution.domain;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("trigger_delivery")
public class TriggerDelivery {

    @Column("created_date")
    @CreatedDate
    private @Nullable Instant createdDate;

    @Column("delivery_id")
    private @Nullable String deliveryId;

    @Id
    private @Nullable Long id;

    @Column("start_requested_date")
    private @Nullable Instant startRequestedDate;

    @Column("trigger_execution_id")
    private long triggerExecutionId;

    @Column("workflow_execution_id")
    private @Nullable WorkflowExecutionId workflowExecutionId;

    private TriggerDelivery() {
    }

    public TriggerDelivery(
        WorkflowExecutionId workflowExecutionId, String deliveryId, long triggerExecutionId,
        Instant startRequestedDate) {

        this.deliveryId = deliveryId;
        this.startRequestedDate = startRequestedDate;
        this.triggerExecutionId = triggerExecutionId;
        this.workflowExecutionId = workflowExecutionId;
    }

    @Override
    public boolean equals(@Nullable Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof TriggerDelivery triggerDelivery)) {
            return false;
        }

        return id != null && Objects.equals(id, triggerDelivery.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public @Nullable Instant getCreatedDate() {
        return createdDate;
    }

    public String getDeliveryId() {
        return Objects.requireNonNull(deliveryId);
    }

    public @Nullable Long getId() {
        return id;
    }

    public Instant getStartRequestedDate() {
        return Objects.requireNonNull(startRequestedDate);
    }

    public long getTriggerExecutionId() {
        return triggerExecutionId;
    }

    public WorkflowExecutionId getWorkflowExecutionId() {
        return Objects.requireNonNull(workflowExecutionId);
    }

    @Override
    public String toString() {
        return "TriggerDelivery{" +
            "id=" + id +
            ", workflowExecutionId=" + workflowExecutionId +
            ", triggerExecutionId=" + triggerExecutionId +
            ", createdDate=" + createdDate +
            ", startRequestedDate=" + startRequestedDate +
            '}';
    }
}
