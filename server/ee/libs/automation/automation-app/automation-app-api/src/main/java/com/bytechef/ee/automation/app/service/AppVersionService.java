/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppVersionService {

    AppVersion create(AppVersion appVersion);

    void delete(Collection<Long> ids);

    Optional<AppVersion> fetchAppVersion(long appId, int projectVersion);

    Optional<AppVersion> fetchLatestAppVersion(long appId);

    AppVersion getAppVersion(long id);

    List<AppVersion> getAppVersions(long appId);

    List<AppVersion> getAppVersionsByIds(Collection<Long> ids);

    List<AppVersion> getDeployedAppVersions(Collection<Long> appInstanceIds);

    List<AppVersion> getProjectAppVersions(long projectId, int projectVersion);

    List<FileEntry> getSourceFiles(long appId);

    boolean hasAppVersions(long appId);
}
