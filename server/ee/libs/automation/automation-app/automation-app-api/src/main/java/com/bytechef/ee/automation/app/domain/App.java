/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * An AI-built application that reaches third-party systems through ByteChef. The environment, the secret key and the
 * bindings belong to its instances.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app")
public class App {

    @Column("accepted_date")
    private @Nullable Instant acceptedDate;

    @Column("accepted_git_commit_sha")
    private @Nullable String acceptedGitCommitSha;

    @Column("accepted_git_ref")
    private @Nullable String acceptedGitRef;

    @Column("accepted_needs")
    private @Nullable String acceptedNeeds;

    @Column("accepted_source_file")
    private @Nullable FileEntry acceptedSourceFile;

    @Column("accepted_source_hash")
    private @Nullable String acceptedSourceHash;

    @Column("accepted_source_needs_hash")
    private @Nullable String acceptedSourceNeedsHash;

    @Column("accepted_source_revision")
    private @Nullable String acceptedSourceRevision;

    @Column("category_id")
    private @Nullable Long categoryId;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column
    private @Nullable String description;

    @Column("git_commit_sha")
    private @Nullable String gitCommitSha;

    @Column("git_ref")
    private @Nullable String gitRef;

    @Column
    private @Nullable FileEntry icon;

    @Id
    private Long id;

    @Column
    private int kind;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column
    private String name;

    @Column
    private @Nullable String needs;

    @Column("owner_user_id")
    private Long ownerUserId;

    @Column("portal_discoverable")
    private boolean portalDiscoverable;

    @Column("project_id")
    private Long projectId;

    @Column("removed_id")
    private long removedId;

    @Column("source_asset_file_id")
    private @Nullable Long sourceAssetFileId;

    @Column("source_unread")
    private boolean sourceUnread;

    @Column
    private int status;

    @MappedCollection(idColumn = "app_id")
    private Set<AppTag> appTags = new HashSet<>();

    @Column
    private String uuid;

    @Version
    private int version;

    @Column("workspace_id")
    @ReadOnlyProperty
    private Long workspaceId;

    public App() {
    }

    public void acceptNeeds() {
        acceptedDate = Instant.now();
        acceptedGitCommitSha = gitCommitSha;
        acceptedGitRef = gitRef;
        acceptedNeeds = JsonUtils.write(getNeeds());
    }

    public void acceptSource(FileEntry sourceFile, String sourceHash, String sourceRevision) {
        acceptedDate = Instant.now();
        acceptedSourceFile = sourceFile;
        acceptedSourceHash = sourceHash;
        acceptedSourceNeedsHash = AppNeedRules.hash(getNeeds());
        acceptedSourceRevision = sourceRevision;
    }

    public boolean areNeedsAccepted() {
        AppNeeds currentAcceptedNeeds = getAcceptedNeeds();

        if (currentAcceptedNeeds == null) {
            return false;
        }

        return AppHashes.isEqual(
            AppNeedRules.hashWithSchemas(currentAcceptedNeeds), AppNeedRules.hashWithSchemas(getNeeds()));
    }

    public boolean areNeedsAcceptedAfterSource() {
        AppNeeds currentAcceptedNeeds = getAcceptedNeeds();

        if (currentAcceptedNeeds == null || acceptedSourceHash == null) {
            return false;
        }

        return !AppHashes.isEqual(AppNeedRules.hash(currentAcceptedNeeds), acceptedSourceNeedsHash);
    }

    public void clearAcceptance() {
        acceptedDate = null;
        acceptedGitCommitSha = null;
        acceptedGitRef = null;
        acceptedNeeds = null;
        acceptedSourceFile = null;
        acceptedSourceHash = null;
        acceptedSourceNeedsHash = null;
        acceptedSourceRevision = null;
    }

    public AppStatus getStatus() {
        return AppStatus.values()[status];
    }

    public void setStatus(AppStatus status) {
        this.status = status.ordinal();
    }

    public @Nullable Instant getAcceptedDate() {
        return acceptedDate;
    }

    public @Nullable String getAcceptedGitCommitSha() {
        return acceptedGitCommitSha;
    }

    public @Nullable String getAcceptedGitRef() {
        return acceptedGitRef;
    }

    public @Nullable AppNeeds getAcceptedNeeds() {
        return acceptedNeeds == null ? null : JsonUtils.read(acceptedNeeds, AppNeeds.class);
    }

    public @Nullable FileEntry getAcceptedSourceFile() {
        return acceptedSourceFile;
    }

    public @Nullable String getAcceptedSourceHash() {
        return acceptedSourceHash;
    }

    public @Nullable String getAcceptedSourceRevision() {
        return acceptedSourceRevision;
    }

    public void setAcceptedSourceRevision(@Nullable String acceptedSourceRevision) {
        this.acceptedSourceRevision = acceptedSourceRevision;
    }

    public @Nullable Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(@Nullable Long categoryId) {
        this.categoryId = categoryId;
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

    public @Nullable String getDescription() {
        return description;
    }

    public void setDescription(@Nullable String description) {
        this.description = description;
    }

    public @Nullable String getGitCommitSha() {
        return gitCommitSha;
    }

    public @Nullable String getGitRef() {
        return gitRef;
    }

    public void setGitCommit(@Nullable String gitRef, @Nullable String gitCommitSha) {
        this.gitCommitSha = gitCommitSha;
        this.gitRef = gitRef;

        if (areNeedsAccepted()) {
            acceptedGitCommitSha = gitCommitSha;
            acceptedGitRef = gitRef;
        }
    }

    public @Nullable FileEntry getIcon() {
        return icon;
    }

    public void setIcon(@Nullable FileEntry icon) {
        this.icon = icon;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public boolean hasAcceptedContent() {
        return acceptedNeeds != null &&
            (getKind() == AppKind.STANDALONE || (acceptedSourceFile != null && acceptedSourceHash != null));
    }

    public boolean isInDraft() {
        return removedId == 0;
    }

    public AppKind getKind() {
        return AppKind.values()[kind];
    }

    public void setKind(AppKind kind) {
        this.kind = kind.ordinal();
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public void setLastModifiedDate(Instant lastModifiedDate) {
        this.lastModifiedDate = lastModifiedDate;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AppNeeds getNeeds() {
        return needs == null ? AppNeeds.empty() : JsonUtils.read(needs, AppNeeds.class);
    }

    public void proposeNeeds(AppNeeds needs) {
        this.needs = JsonUtils.write(needs);
    }

    public void setNeeds(AppNeeds needs) {
        this.needs = JsonUtils.write(needs);

        AppNeeds currentAcceptedNeeds = getAcceptedNeeds();

        if (currentAcceptedNeeds != null &&
            AppHashes.isEqual(AppNeedRules.hash(currentAcceptedNeeds), AppNeedRules.hash(getNeeds()))) {

            acceptedGitCommitSha = gitCommitSha;
            acceptedGitRef = gitRef;
            acceptedNeeds = this.needs;
        }
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public boolean isPortalDiscoverable() {
        return portalDiscoverable;
    }

    public void setPortalDiscoverable(boolean portalDiscoverable) {
        this.portalDiscoverable = portalDiscoverable;
    }

    public Long getProjectId() {
        return projectId;
    }

    public void setProjectId(Long projectId) {
        this.projectId = projectId;
    }

    public void restore(
        AppVersion appVersion, @Nullable FileEntry sourceFile, @Nullable Long sourceAssetFileId,
        @Nullable String sourceRevision) {

        clearAcceptance();

        this.gitCommitSha = appVersion.getGitCommitSha();
        this.gitRef = appVersion.getGitRef();
        this.needs = JsonUtils.write(appVersion.getNeeds());

        acceptNeeds();

        String sourceHash = appVersion.getSourceHash();

        if (sourceFile != null && sourceHash != null && sourceRevision != null) {
            this.sourceAssetFileId = sourceAssetFileId;

            acceptSource(sourceFile, sourceHash, sourceRevision);
        }
    }

    public void setRemovedId(long removedId) {
        this.removedId = removedId;
    }

    public @Nullable Long getSourceAssetFileId() {
        return sourceAssetFileId;
    }

    public void setSourceAssetFileId(@Nullable Long sourceAssetFileId) {
        this.sourceAssetFileId = sourceAssetFileId;
    }

    public List<Long> getTagIds() {
        return appTags.stream()
            .map(AppTag::getTagId)
            .sorted()
            .toList();
    }

    public void setTagIds(List<Long> tagIds) {
        Set<AppTag> newAppTags = new HashSet<>();

        for (Long tagId : tagIds) {
            newAppTags.add(new AppTag(tagId));
        }

        this.appTags = newAppTags;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isSourceUnread() {
        return sourceUnread;
    }

    public void setSourceUnread(boolean sourceUnread) {
        this.sourceUnread = sourceUnread;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof App that)) {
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
        return "App{id=" + id + ", name='" + name + "', projectId=" + projectId + ", status=" + status + '}';
    }
}
