/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.usage.domain;

import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("connected_user_ai_usage")
public class ConnectedUserAiUsage {

    @Column("ai_usage_id")
    private long aiUsageId;

    @Column("connected_user_id")
    private long connectedUserId;

    @Id
    private @Nullable Long id;

    @Column("integration_id")
    private @Nullable Long integrationId;

    @Column("integration_instance_id")
    private @Nullable Long integrationInstanceId;

    public ConnectedUserAiUsage(
        long aiUsageId, long connectedUserId, @Nullable Long integrationId, @Nullable Long integrationInstanceId) {

        this.aiUsageId = aiUsageId;
        this.connectedUserId = connectedUserId;
        this.integrationId = integrationId;
        this.integrationInstanceId = integrationInstanceId;
    }

    public long getAiUsageId() {
        return aiUsageId;
    }

    public long getConnectedUserId() {
        return connectedUserId;
    }

    public @Nullable Long getId() {
        return id;
    }

    public @Nullable Long getIntegrationId() {
        return integrationId;
    }

    public @Nullable Long getIntegrationInstanceId() {
        return integrationInstanceId;
    }

    @Override
    public String toString() {
        return "ConnectedUserAiUsage{" +
            "id=" + id +
            ", aiUsageId=" + aiUsageId +
            ", connectedUserId=" + connectedUserId +
            ", integrationId=" + integrationId +
            ", integrationInstanceId=" + integrationInstanceId +
            '}';
    }
}
