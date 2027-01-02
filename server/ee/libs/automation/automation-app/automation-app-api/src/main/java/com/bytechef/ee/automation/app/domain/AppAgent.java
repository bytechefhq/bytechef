/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_agent")
public class AppAgent {

    @Column("agent_key")
    private String agentKey;

    @Column("app_instance_id")
    private AggregateReference<AppInstance, Long> appInstanceId;

    @Id
    private Long id;

    @Column
    private String need = "{}";

    @Column("need_hash")
    private String needHash;

    @Column("project_deployment_id")
    private @Nullable Long projectDeploymentId;

    @Version
    private int version;

    public AppAgent() {
    }

    public String getAgentKey() {
        return agentKey;
    }

    public void setAgentKey(String agentKey) {
        this.agentKey = agentKey;
    }

    public @Nullable Long getProjectDeploymentId() {
        return projectDeploymentId;
    }

    public void setProjectDeploymentId(@Nullable Long projectDeploymentId) {
        this.projectDeploymentId = projectDeploymentId;
    }

    public UUID getProjectUuid() {
        Map<String, ?> needMap = readNeed();

        return UUID.fromString(String.valueOf(needMap.get("projectUuid")));
    }

    public String getWorkflowUuid() {
        Map<String, ?> needMap = readNeed();

        return String.valueOf(needMap.get("workflowUuid"));
    }

    public Long getAppInstanceId() {
        return appInstanceId.getId();
    }

    public void setAppInstanceId(Long appInstanceId) {
        this.appInstanceId = AggregateReference.to(appInstanceId);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNeed() {
        return need;
    }

    public String getNeedHash() {
        return needHash;
    }

    public void setNeed(String need, String needHash) {
        this.need = need;
        this.needHash = needHash;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    private Map<String, ?> readNeed() {
        return JsonUtils.readMap(need);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppAgent that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
