/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ByteChefAppSourceFacadeImpl implements ByteChefAppSourceFacade {

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppSourceFacadeImpl.class);

    private static final int MAX_COMPARED_VERSIONS = 50;

    private final AppAuditPublisher appAuditPublisher;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final ObjectProvider<AssetFileFacade> assetFileFacadeProvider;

    @SuppressFBWarnings("EI")
    public ByteChefAppSourceFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppInstanceService appInstanceService, AppService appService,
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider) {

        this.appAuditPublisher = appAuditPublisher;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.assetFileFacadeProvider = assetFileFacadeProvider;
    }

    @Override
    @PreAuthorize("hasPermission(#appId, 'App', 'APP_MANAGE')")
    public void accept(long appId, String sha256) {
        appService.lockApp(appId);

        App app = appService.getApp(appId);

        Long assetFileId = app.getSourceAssetFileId();

        if (assetFileId == null) {
            throw new ConfigurationException(
                "App %s has no source draft".formatted(appId), AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        ByteChefAppSourceContent content = readContent(app, assetFileId);

        content.checkValid();

        if (!content.hasSha256(sha256)) {
            throw new ConfigurationException(
                "The source draft of app %s changed since it was reviewed".formatted(appId),
                AppErrorType.SOURCE_CHANGED);
        }

        appService.updateAcceptedSourceHash(appId, content.getSha256());

        publish(AppAuditEvent.APP_SOURCE_ACCEPTED, appId, assetFileId, content);
    }

    @Override
    @PreAuthorize("hasPermission(#appId, 'App', 'APP_MANAGE')")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public @Nullable ByteChefAppSourceDiffDTO getDraftDiff(long appId) {
        App app = appService.getApp(appId);

        Long assetFileId = app.getSourceAssetFileId();

        if (assetFileId == null) {
            return null;
        }

        ByteChefAppSourceContent content = readContent(app, assetFileId);

        String currentSource = content.toText();
        String acceptedSha256 = app.getAcceptedSourceHash();

        boolean accepted = acceptedSha256 != null && content.hasSha256(acceptedSha256);

        String acceptedSource = null;

        if (accepted) {
            acceptedSource = currentSource;
        } else if (acceptedSha256 != null) {
            acceptedSource = fetchAcceptedVersionSource(assetFileId, acceptedSha256);
        }

        return new ByteChefAppSourceDiffDTO(
            assetFileId, currentSource, content.getSha256(), accepted, acceptedSha256, acceptedSource,
            acceptedSource != null);
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')")
    @Transactional(readOnly = true)
    public ByteChefAppSourceDTO getRunnableDraft(long appInstanceId) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            throw newNotAcceptedException("The source draft of an app runs only in the Development environment");
        }

        App app = appService.getApp(appInstance.getAppId());

        Long assetFileId = app.getSourceAssetFileId();
        String acceptedSha256 = app.getAcceptedSourceHash();

        if (assetFileId == null || acceptedSha256 == null) {
            throw newNotAcceptedException("App %s has no accepted source".formatted(app.getId()));
        }

        AssetFile assetFile = getAssetFile(app, assetFileId);

        if (ByteChefAppSourceContent.isTooLarge(assetFile.getSizeBytes())) {
            throw newChangedSinceAcceptedException(app);
        }

        ByteChefAppSourceContent content = readContent(assetFile, assetFileId);

        if (!content.hasSha256(acceptedSha256)) {
            throw newChangedSinceAcceptedException(app);
        }

        return new ByteChefAppSourceDTO(content.toText(), content.getSha256());
    }

    @Override
    @PreAuthorize("hasPermission(#appId, 'App', 'APP_MANAGE')")
    public void setDraft(long appId, long assetFileId) {
        appService.lockSourceAssetFile(assetFileId);
        appService.lockApp(appId);

        App app = appService.getApp(appId);
        AssetFile assetFile = getAssetFile(app, assetFileId);

        if (assetFile.getEnvironment() != Environment.DEVELOPMENT) {
            throw new ConfigurationException(
                "The source draft of an app must be a file of the Development environment",
                AppErrorType.SOURCE_INVALID);
        }

        if (assetFile.getPublicLinkToken() != null) {
            throw new ConfigurationException(
                "Asset file %s has a public link and cannot be the source draft of an app".formatted(assetFileId),
                AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED);
        }

        ByteChefAppSourceContent content = readContent(assetFile, assetFileId);

        content.checkValid();

        if (Objects.equals(app.getSourceAssetFileId(), assetFileId)) {
            return;
        }

        appService.updateSourceAssetFileId(appId, assetFileId);

        publish(AppAuditEvent.APP_SOURCE_DRAFT_SET, appId, assetFileId, content);
    }

    private @Nullable String fetchAcceptedVersionSource(long assetFileId, String acceptedSha256) {
        List<AssetFileVersion> comparedVersions = getVersions(assetFileId)
            .stream()
            .filter(version -> !ByteChefAppSourceContent.isTooLarge(version.getSizeBytes()))
            .limit(MAX_COMPARED_VERSIONS)
            .toList();

        for (AssetFileVersion comparedVersion : comparedVersions) {
            ByteChefAppSourceContent content = fetchVersionContent(assetFileId, comparedVersion.getId());

            if (content != null && content.hasSha256(acceptedSha256)) {
                return content.toText();
            }
        }

        return null;
    }

    private @Nullable ByteChefAppSourceContent fetchVersionContent(long assetFileId, long versionId) {
        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return ByteChefAppSourceContent.read(assetFileFacade.downloadVersionContent(assetFileId, versionId));
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            return null;
        } catch (FileStorageException | UncheckedIOException exception) {
            Class<?> exceptionClass = exception.getClass();

            log.warn(
                "Version {} of asset file {} cannot be read: {}", versionId, assetFileId, exceptionClass.getName());

            return null;
        }
    }

    private AssetFile getAssetFile(App app, long assetFileId) {
        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return assetFileFacade.findByIdInWorkspace(assetFileId, app.getWorkspaceId());
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            throw newFileNotFoundException(assetFileId);
        }
    }

    private AssetFileFacade getAssetFileFacade(long assetFileId) {
        AssetFileFacade assetFileFacade = assetFileFacadeProvider.getIfAvailable();

        if (assetFileFacade == null) {
            throw newFileNotFoundException(assetFileId);
        }

        return assetFileFacade;
    }

    private List<AssetFileVersion> getVersions(long assetFileId) {
        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return assetFileFacade.getVersions(assetFileId);
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            throw newFileNotFoundException(assetFileId);
        }
    }

    private static ConfigurationException newChangedSinceAcceptedException(App app) {
        return newNotAcceptedException(
            "The source draft of app %s changed since it was accepted".formatted(app.getId()));
    }

    private static ConfigurationException newFileNotFoundException(long assetFileId) {
        return new ConfigurationException(
            "Asset file %s not found".formatted(assetFileId), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    private static ConfigurationException newNotAcceptedException(String message) {
        return new ConfigurationException(message, AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    private void publish(
        AppAuditEvent appAuditEvent, long appId, long assetFileId, ByteChefAppSourceContent content) {

        appAuditPublisher.publish(
            appAuditEvent, appId, Map.of("assetFileId", assetFileId, "sha256", content.getSha256()));
    }

    private ByteChefAppSourceContent readContent(App app, long assetFileId) {
        return readContent(getAssetFile(app, assetFileId), assetFileId);
    }

    private ByteChefAppSourceContent readContent(AssetFile assetFile, long assetFileId) {
        ByteChefAppSourceContent.checkSize(assetFile.getSizeBytes());

        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return ByteChefAppSourceContent.read(assetFileFacade.downloadContent(assetFileId));
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            throw newFileNotFoundException(assetFileId);
        }
    }
}
