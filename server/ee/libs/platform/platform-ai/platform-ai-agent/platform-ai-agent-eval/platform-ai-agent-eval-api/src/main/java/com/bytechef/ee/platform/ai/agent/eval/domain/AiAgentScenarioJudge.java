/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.domain;

import com.bytechef.commons.data.jdbc.wrapper.MapWrapper;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("ai_agent_scenario_judge")
public final class AiAgentScenarioJudge {

    @Id
    private Long id;

    private Long agentEvalScenarioId;

    private String name;

    @Column("type")
    private int type;

    @Column("configuration")
    private MapWrapper configuration;

    @CreatedDate
    private Instant createdDate;

    @CreatedBy
    private String createdBy;

    @LastModifiedDate
    private Instant lastModifiedDate;

    @LastModifiedBy
    private String lastModifiedBy;

    @Version
    private int version;

    public AiAgentScenarioJudge() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAgentEvalScenarioId() {
        return agentEvalScenarioId;
    }

    public void setAgentEvalScenarioId(Long agentEvalScenarioId) {
        this.agentEvalScenarioId = agentEvalScenarioId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AiAgentJudgeType getType() {
        return AiAgentJudgeType.values()[type];
    }

    public void setType(AiAgentJudgeType type) {
        this.type = type.ordinal();
    }

    public Map<String, Object> getConfiguration() {
        if (configuration == null) {
            return Collections.emptyMap();
        }

        return Collections.unmodifiableMap(configuration.getMap());
    }

    public void setConfiguration(Map<String, ?> configuration) {
        this.configuration = new MapWrapper(configuration);
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public void setLastModifiedDate(Instant lastModifiedDate) {
        this.lastModifiedDate = lastModifiedDate;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AiAgentScenarioJudge agentScenarioJudge)) {
            return false;
        }

        return Objects.equals(id, agentScenarioJudge.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "AiAgentScenarioJudge{" +
            "id=" + id +
            ", agentEvalScenarioId=" + agentEvalScenarioId +
            ", name='" + name + '\'' +
            ", type=" + type +
            ", configuration=" + configuration +
            ", createdDate=" + createdDate +
            ", createdBy='" + createdBy + '\'' +
            ", lastModifiedDate=" + lastModifiedDate +
            ", lastModifiedBy='" + lastModifiedBy + '\'' +
            ", version=" + version +
            '}';
    }
}
