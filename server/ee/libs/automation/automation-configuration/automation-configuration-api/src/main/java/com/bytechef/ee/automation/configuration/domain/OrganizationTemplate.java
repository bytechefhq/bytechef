/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.domain;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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
@Table("organization_template")
public class OrganizationTemplate {

    @Id
    private Long id;

    @Column
    private UUID uuid;

    @Column
    private TemplateType type;

    @Column
    private String name;

    @Column
    private String description;

    @Column
    private @Nullable String categories;

    @Column("source_project_id")
    private @Nullable Long sourceProjectId;

    @Column("source_workflow_uuid")
    private @Nullable UUID sourceWorkflowUuid;

    @Column("source_project_version")
    private int sourceProjectVersion;

    @Column("snapshot_date")
    private Instant snapshotDate;

    @Column("component_names")
    private @Nullable String componentNames;

    @Column("workflow_count")
    private int workflowCount;

    @Column
    private FileEntry template;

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

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        OrganizationTemplate organizationTemplate = (OrganizationTemplate) o;

        return Objects.equals(id, organizationTemplate.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public Long getId() {
        return id;
    }

    public UUID getUuid() {
        return uuid;
    }

    public TemplateType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public List<String> getCategories() {
        return toList(categories);
    }

    public @Nullable Long getSourceProjectId() {
        return sourceProjectId;
    }

    public @Nullable UUID getSourceWorkflowUuid() {
        return sourceWorkflowUuid;
    }

    public int getSourceProjectVersion() {
        return sourceProjectVersion;
    }

    public Instant getSnapshotDate() {
        return snapshotDate;
    }

    public List<String> getComponentNames() {
        return toList(componentNames);
    }

    public int getWorkflowCount() {
        return workflowCount;
    }

    public FileEntry getTemplate() {
        return template;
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

    public void setUuid(UUID uuid) {
        this.uuid = uuid;
    }

    public void setType(TemplateType type) {
        this.type = type;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setCategories(@Nullable List<String> categories) {
        this.categories = toJson(categories);
    }

    public void setSourceProjectId(@Nullable Long sourceProjectId) {
        this.sourceProjectId = sourceProjectId;
    }

    public void setSourceWorkflowUuid(@Nullable UUID sourceWorkflowUuid) {
        this.sourceWorkflowUuid = sourceWorkflowUuid;
    }

    public void setSourceProjectVersion(int sourceProjectVersion) {
        this.sourceProjectVersion = sourceProjectVersion;
    }

    public void setSnapshotDate(Instant snapshotDate) {
        this.snapshotDate = snapshotDate;
    }

    public void setComponentNames(@Nullable List<String> componentNames) {
        this.componentNames = toJson(componentNames);
    }

    public void setWorkflowCount(int workflowCount) {
        this.workflowCount = workflowCount;
    }

    public void setTemplate(FileEntry template) {
        this.template = template;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    private static @Nullable String toJson(@Nullable List<String> values) {
        return values == null ? null : JsonUtils.write(values);
    }

    private static List<String> toList(@Nullable String json) {
        return json == null ? List.of() : JsonUtils.readList(json, String.class);
    }

    @Override
    public String toString() {
        return "OrganizationTemplate{" +
            "id=" + id +
            ", uuid=" + uuid +
            ", type=" + type +
            ", name='" + name + '\'' +
            ", description='" + description + '\'' +
            ", categories=" + categories +
            ", sourceProjectId=" + sourceProjectId +
            ", sourceWorkflowUuid=" + sourceWorkflowUuid +
            ", sourceProjectVersion=" + sourceProjectVersion +
            ", snapshotDate=" + snapshotDate +
            ", componentNames=" + componentNames +
            ", workflowCount=" + workflowCount +
            ", template=" + template +
            ", createdBy='" + createdBy + '\'' +
            ", createdDate=" + createdDate +
            ", lastModifiedBy='" + lastModifiedBy + '\'' +
            ", lastModifiedDate=" + lastModifiedDate +
            ", version=" + version +
            '}';
    }

    public static final class Builder {

        private Long id;
        private UUID uuid;
        private TemplateType type;
        private String name;
        private String description;
        private @Nullable List<String> categories;
        private @Nullable Long sourceProjectId;
        private @Nullable UUID sourceWorkflowUuid;
        private int sourceProjectVersion;
        private Instant snapshotDate;
        private @Nullable List<String> componentNames;
        private int workflowCount;
        private FileEntry template;
        private int version;

        private Builder() {
        }

        public Builder id(Long id) {
            this.id = id;

            return this;
        }

        public Builder uuid(UUID uuid) {
            this.uuid = uuid;

            return this;
        }

        public Builder type(TemplateType type) {
            this.type = type;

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

        public Builder categories(@Nullable List<String> categories) {
            this.categories = categories == null ? null : List.copyOf(categories);

            return this;
        }

        public Builder sourceProjectId(@Nullable Long sourceProjectId) {
            this.sourceProjectId = sourceProjectId;

            return this;
        }

        public Builder sourceWorkflowUuid(@Nullable UUID sourceWorkflowUuid) {
            this.sourceWorkflowUuid = sourceWorkflowUuid;

            return this;
        }

        public Builder sourceProjectVersion(int sourceProjectVersion) {
            this.sourceProjectVersion = sourceProjectVersion;

            return this;
        }

        public Builder snapshotDate(Instant snapshotDate) {
            this.snapshotDate = snapshotDate;

            return this;
        }

        public Builder componentNames(@Nullable List<String> componentNames) {
            this.componentNames = componentNames == null ? null : List.copyOf(componentNames);

            return this;
        }

        public Builder workflowCount(int workflowCount) {
            this.workflowCount = workflowCount;

            return this;
        }

        public Builder template(FileEntry template) {
            this.template = template;

            return this;
        }

        public Builder version(int version) {
            this.version = version;

            return this;
        }

        public OrganizationTemplate build() {
            OrganizationTemplate organizationTemplate = new OrganizationTemplate();

            organizationTemplate.setId(id);
            organizationTemplate.setUuid(uuid);
            organizationTemplate.setType(type);
            organizationTemplate.setName(name);
            organizationTemplate.setDescription(description);
            organizationTemplate.setCategories(categories);
            organizationTemplate.setSourceProjectId(sourceProjectId);
            organizationTemplate.setSourceWorkflowUuid(sourceWorkflowUuid);
            organizationTemplate.setSourceProjectVersion(sourceProjectVersion);
            organizationTemplate.setSnapshotDate(snapshotDate);
            organizationTemplate.setComponentNames(componentNames);
            organizationTemplate.setWorkflowCount(workflowCount);
            organizationTemplate.setTemplate(template);
            organizationTemplate.setVersion(version);

            return organizationTemplate;
        }
    }
}
