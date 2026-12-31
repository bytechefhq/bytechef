/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppService {

    App acceptNeeds(long id);

    App acceptSource(
        long id, FileEntry sourceFile, String sourceHash, String sourceRevision, SourceAcceptance sourceAcceptance);

    App acknowledgeSource(long id, String sourceHash);

    App clearAcceptance(long id);

    void clearSourceAssetFile(long assetFileId);

    /**
     * Generates the uuid unless the app has one, and starts the app as {@link AppStatus#DRAFT}; the name is unique in
     * the draft of the project.
     */
    App create(App app);

    /**
     * Deletes the app; its instances and their bindings go with it.
     */
    void delete(long id);

    Optional<App> fetchApp(long id);

    Optional<App> fetchApp(long projectId, String uuid);

    Optional<String> fetchPreviousAcceptedSourceHash(long id);

    Optional<Long> fetchSourceAppId(long assetFileId);

    /**
     * @throws com.bytechef.exception.ConfigurationException with {@code APP_NOT_FOUND} when there is no such app
     */
    App getApp(long id);

    List<App> getAllProjectApps(long projectId);

    List<App> getApps(long workspaceId);

    List<App> getAppsByIds(Collection<Long> ids);

    List<App> getProjectApps(long projectId);

    Set<Long> getProjectIds(@Nullable Long workspaceId);

    Set<Long> getProjectIdsWithAcceptedApps(Collection<Long> projectIds);

    boolean isSourceAssetFile(long assetFileId);

    void lockApp(long id);

    void lockApps(Collection<Long> ids);

    void lockProject(long projectId);

    void lockSourceAssetFile(long assetFileId);

    App proposeNeeds(long id, AppNeeds needs);

    App removeFromDraft(long id);

    App restore(
        long id, AppVersion appVersion, @Nullable FileEntry sourceFile, @Nullable Long sourceAssetFileId,
        @Nullable String sourceRevision);

    App returnToDraft(long id, String name);

    /**
     * Updates name and description. A {@code null} field keeps the stored value; an empty description clears it. A
     * given name must not be blank and must be unused in the draft of the app's project.
     */
    App update(long id, @Nullable String name, @Nullable String description);

    App updateAcceptedSourceRevision(long id, String sourceRevision);

    /**
     * Sets the category of the app; {@code null} clears it. The category must exist.
     */
    App updateCategory(long id, @Nullable Long categoryId);

    /**
     * Replaces the tags of the app with the given tag ids; an empty list clears them. The tags must exist.
     */
    App updateTags(long id, List<Long> tagIds);

    /**
     * Sets the stored icon file of the app; {@code null} clears it. The file itself is not touched.
     */
    App updateIcon(long id, @Nullable FileEntry icon);

    App updateGitCommit(long id, @Nullable String gitRef, @Nullable String gitCommitSha);

    App updateNeeds(long id, AppNeeds needs);

    App updatePortalDiscoverable(long id, boolean portalDiscoverable);

    App updateSourceAssetFileId(long id, long sourceAssetFileId);

    App updateStatus(long id, AppStatus status);

    enum SourceAcceptance {
        REVIEWED, UNREVIEWED
    }
}
