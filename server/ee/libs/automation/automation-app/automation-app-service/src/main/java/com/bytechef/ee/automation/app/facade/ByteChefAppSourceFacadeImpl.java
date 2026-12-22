/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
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

    private final AppAuditPublisher appAuditPublisher;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final ByteChefAppSourceDraftReader byteChefAppSourceDraftReader;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppSourceFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppFileStorage appFileStorage, AppInstanceService appInstanceService,
        AppService appService, ObjectProvider<AssetFileFacade> assetFileFacadeProvider, UserService userService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.byteChefAppSourceDraftReader = new ByteChefAppSourceDraftReader(assetFileFacadeProvider);
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.userService = userService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public @Nullable ByteChefAppSourceDiffDTO getDraftDiff(long appId) {
        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);

        Long assetFileId = app.getSourceAssetFileId();

        if (assetFileId == null) {
            return null;
        }

        AssetFile assetFile = byteChefAppSourceDraftReader.getAssetFile(app, assetFileId);

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readContent(assetFile, assetFileId);

        String currentSource = content.toText();
        String acceptedSha256 = app.getAcceptedSourceHash();

        boolean sameText = acceptedSha256 != null && content.hasSha256(acceptedSha256);
        boolean accepted = sameText && ByteChefAppDraftFiles.isAccepted(app, assetFile);

        String acceptedSource = sameText ? currentSource : fetchAcceptedSource(app);

        return new ByteChefAppSourceDiffDTO(
            assetFileId, currentSource, content.getSha256(), accepted, acceptedSha256, acceptedSource,
            acceptedSource != null);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    @Transactional(readOnly = true)
    public ByteChefAppSourceDTO getRunnableDraft(long appInstanceId) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        if (!appInstance.isPreview()) {
            throw ByteChefAppSourceDraftReader
                .newNotAcceptedException("The source draft of an app runs only in its preview");
        }

        App app = appService.getApp(appInstance.getAppId());

        AppDraftChecks.checkInDraft(app);

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readAcceptedContent(app);

        return ByteChefAppSources.toByteChefAppSourceDTO(app, appInstance, content, userService);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public void setDraft(long appId, long assetFileId) {
        appService.lockSourceAssetFile(assetFileId);
        appService.lockApp(appId);

        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);
        AppInstanceByteChefRules.checkSource(app);

        AssetFile assetFile = byteChefAppSourceDraftReader.getAssetFile(app, assetFileId);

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

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readContent(assetFile, assetFileId);

        content.checkValid();

        String acceptedSha256 = app.getAcceptedSourceHash();

        if (acceptedSha256 != null && content.hasSha256(acceptedSha256) &&
            !ByteChefAppDraftFiles.isAccepted(app, assetFile)) {

            appService.updateAcceptedSourceRevision(appId, ByteChefAppDraftFiles.getRevision(assetFile));
        }

        if (Objects.equals(app.getSourceAssetFileId(), assetFileId)) {
            return;
        }

        appService.updateSourceAssetFileId(appId, assetFileId);

        appAuditPublisher.publish(
            AppAuditEvent.APP_SOURCE_DRAFT_SET, appId,
            Map.of("assetFileId", assetFileId, "sha256", content.getSha256()));
    }

    private @Nullable String fetchAcceptedSource(App app) {
        FileEntry acceptedSourceFile = app.getAcceptedSourceFile();

        if (acceptedSourceFile == null) {
            return null;
        }

        try {
            ByteChefAppSourceContent content = byteChefAppSourceFiles.read(
                app.getId(), acceptedSourceFile, app.getAcceptedSourceHash(),
                "The accepted source of app %s".formatted(app.getId()));

            return content.toText();
        } catch (ConfigurationException configurationException) {
            return null;
        }
    }
}
