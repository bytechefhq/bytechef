/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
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
@Table("app_version")
public class AppVersion {

    @Column("app_id")
    private AggregateReference<App, Long> appId;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("git_commit_sha")
    private @Nullable String gitCommitSha;

    @Column("git_ref")
    private @Nullable String gitRef;

    @Id
    private Long id;

    @Column
    private String needs;

    @Column("project_version")
    private int projectVersion;

    @Column("runtime_major_version")
    private @Nullable Integer runtimeMajorVersion;

    @Column("source_file")
    private @Nullable FileEntry sourceFile;

    @Column("source_hash")
    private @Nullable String sourceHash;

    @Version
    private int version;

    public AppVersion() {
    }

    public Long getAppId() {
        return appId.getId();
    }

    public void setAppId(Long appId) {
        this.appId = AggregateReference.to(appId);
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public @Nullable String getGitCommitSha() {
        return gitCommitSha;
    }

    public void setGitCommitSha(@Nullable String gitCommitSha) {
        this.gitCommitSha = gitCommitSha;
    }

    public @Nullable String getGitRef() {
        return gitRef;
    }

    public void setGitRef(@Nullable String gitRef) {
        this.gitRef = gitRef;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AppNeeds getNeeds() {
        return JsonUtils.read(needs, AppNeeds.class);
    }

    public void setNeeds(AppNeeds needs) {
        this.needs = JsonUtils.write(needs);
    }

    public int getProjectVersion() {
        return projectVersion;
    }

    public void setProjectVersion(int projectVersion) {
        this.projectVersion = projectVersion;
    }

    public @Nullable Integer getRuntimeMajorVersion() {
        return runtimeMajorVersion;
    }

    public void setRuntimeMajorVersion(@Nullable Integer runtimeMajorVersion) {
        this.runtimeMajorVersion = runtimeMajorVersion;
    }

    public @Nullable FileEntry getSourceFile() {
        return sourceFile;
    }

    public void setSourceFile(@Nullable FileEntry sourceFile) {
        this.sourceFile = sourceFile;
    }

    public @Nullable String getSourceHash() {
        return sourceHash;
    }

    public void setSourceHash(@Nullable String sourceHash) {
        this.sourceHash = sourceHash;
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

        if (!(object instanceof AppVersion that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AppVersion{id=" + id + ", appId=" + (appId == null ? null : appId.getId()) + ", projectVersion="
            + projectVersion + ", gitCommitSha='" + gitCommitSha + "'}";
    }
}
