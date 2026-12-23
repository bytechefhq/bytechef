/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppVersionRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppVersionServiceImpl implements AppVersionService {

    private static final int MAX_GIT_COMMIT_SHA_LENGTH = 64;
    private static final int MAX_GIT_REF_LENGTH = 256;

    private final AppVersionRepository appVersionRepository;

    @SuppressFBWarnings("EI")
    public AppVersionServiceImpl(AppVersionRepository appVersionRepository) {
        this.appVersionRepository = appVersionRepository;
    }

    @Override
    public AppVersion create(AppVersion appVersion) {
        Validate.notNull(appVersion.getAppId(), "appId");
        Validate.isTrue(appVersion.getId() == null, "id must be null");

        Validate.isTrue(
            (appVersion.getSourceFile() == null) == (appVersion.getSourceHash() == null) &&
                (appVersion.getSourceFile() == null) == (appVersion.getRuntimeMajorVersion() == null),
            "The source file, its hash and the runtime version must be all set or all empty");

        checkLength("gitRef", appVersion.getGitRef(), MAX_GIT_REF_LENGTH);
        checkLength("gitCommitSha", appVersion.getGitCommitSha(), MAX_GIT_COMMIT_SHA_LENGTH);

        return appVersionRepository.save(appVersion);
    }

    @Override
    public void delete(Collection<Long> ids) {
        appVersionRepository.deleteAllById(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppVersion> fetchAppVersion(long appId, int projectVersion) {
        return appVersionRepository.findByAppIdAndProjectVersion(appId, projectVersion);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppVersion> fetchLatestAppVersion(long appId) {
        return appVersionRepository.findFirstByAppIdOrderByProjectVersionDesc(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public AppVersion getAppVersion(long id) {
        return appVersionRepository.findById(id)
            .orElseThrow(() -> new ConfigurationException(
                "App version %s not found".formatted(id), AppErrorType.APP_VERSION_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppVersion> getAppVersions(long appId) {
        return appVersionRepository.findAllByAppIdOrderByProjectVersionDesc(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppVersion> getAppVersionsByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        return appVersionRepository.findAllById(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppVersion> getDeployedAppVersions(Collection<Long> appInstanceIds) {
        if (appInstanceIds.isEmpty()) {
            return List.of();
        }

        return appVersionRepository.findAllDeployed(appInstanceIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppVersion> getProjectAppVersions(long projectId, int projectVersion) {
        return appVersionRepository.findAllByProjectIdAndProjectVersion(projectId, projectVersion);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FileEntry> getSourceFiles(long appId) {
        return appVersionRepository.findAllByAppIdAndSourceFileIsNotNull(appId)
            .stream()
            .map(AppVersion::getSourceFile)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAppVersions(long appId) {
        return appVersionRepository.existsByAppId(appId);
    }

    private static void checkLength(String fieldName, @Nullable String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new ConfigurationException(
                "App version %s must be at most %d characters".formatted(fieldName, maxLength),
                AppErrorType.APP_FIELD_TOO_LONG);
        }
    }
}
