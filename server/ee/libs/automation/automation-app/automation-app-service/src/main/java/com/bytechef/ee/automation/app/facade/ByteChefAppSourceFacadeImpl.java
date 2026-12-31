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
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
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

    private static final String DEFAULT_SOURCE_FILE_NAME = "App";
    private static final int MAX_SOURCE_FILE_NAME_LENGTH = 100;
    private static final String SOURCE_FILE_EXTENSION = ".tsx";
    private static final Pattern UNSAFE_FILE_NAME_CHARACTERS = Pattern.compile("[^\\p{L}\\p{M}\\p{N} ._()-]");

    private final AppAuditPublisher appAuditPublisher;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final ByteChefAppSourceAcceptor byteChefAppSourceAcceptor;
    private final ByteChefAppSourceDraftReader byteChefAppSourceDraftReader;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider;
    private final @Nullable String publicUrl;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppSourceFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppFileStorage appFileStorage, AppInstanceService appInstanceService,
        AppService appService, ApplicationProperties applicationProperties,
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider,
        ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider, UserService userService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.byteChefAppSourceDraftReader = new ByteChefAppSourceDraftReader(assetFileFacadeProvider);
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.byteChefAppSourceAcceptor = new ByteChefAppSourceAcceptor(appService, byteChefAppSourceFiles);
        this.dataTableFileFacadeProvider = dataTableFileFacadeProvider;
        this.publicUrl = applicationProperties.getPublicUrl();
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
        AppInstance appInstance = getPreviewInstance(appInstanceId);

        App app = appService.getApp(appInstance.getAppId());

        AppDraftChecks.checkInDraft(app);

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readAcceptedContent(app);

        return ByteChefAppSources.toByteChefAppSourceDTO(
            app, appInstance, content, publicUrl, dataTableFileFacadeProvider, userService);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    @Transactional(readOnly = true)
    public ByteChefAppSourceStateDTO getSourceState(long appInstanceId) {
        AppInstance appInstance = getPreviewInstance(appInstanceId);

        App app = appService.getApp(appInstance.getAppId());

        AppDraftChecks.checkInDraft(app);

        return new ByteChefAppSourceStateDTO(app.getAcceptedSourceHash());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public String saveSource(long appId, String source, @Nullable String expectedSha256) {
        ByteChefAppSourceContent content = ByteChefAppSourceContent.of(source);

        content.checkValid();

        App app = appService.getApp(appId);

        AssetFile draftAssetFile = fetchAcceptedDraft(app, expectedSha256);

        checkNeedsAccepted(app);

        AssetFileFacade assetFileFacade = byteChefAppSourceDraftReader.getAssetFileFacade();
        AssetFile assetFile;

        if (draftAssetFile == null) {
            assetFile = assetFileFacade.createFromAi(
                app.getWorkspaceId(), Environment.DEVELOPMENT.ordinal(), getSourceFileName(app.getName()),
                ByteChefAppDraftFiles.SOURCE_CONTENT_TYPE, source);
        } else {
            assetFile = replaceDraft(
                app, draftAssetFile,
                () -> assetFileFacade.updateContent(
                    draftAssetFile.getId(), ByteChefAppDraftFiles.SOURCE_CONTENT_TYPE,
                    new ByteArrayInputStream(content.getBytes())));
        }

        App lockedApp = lockUnchangedApp(app, assetFile);

        checkNeedsAccepted(lockedApp);
        acceptWrittenSource(lockedApp, assetFile, content, AppAuditEvent.APP_SOURCE_SAVED);

        return content.getSha256();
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

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public String undo(long appId, String expectedSha256) {
        App app = appService.getApp(appId);

        AssetFile draftAssetFile = fetchAcceptedDraft(app, expectedSha256);

        String previousSha256 = appService.fetchPreviousAcceptedSourceHash(appId)
            .orElseThrow(
                () -> new ConfigurationException(
                    "App %s has no earlier accepted source to go back to".formatted(appId),
                    AppErrorType.SOURCE_FILE_NOT_FOUND));

        if (draftAssetFile == null) {
            throw newVersionNotStoredException(app);
        }

        AssetFileFacade assetFileFacade = byteChefAppSourceDraftReader.getAssetFileFacade();

        StoredVersion storedVersion = getStoredVersion(app, draftAssetFile, previousSha256, assetFileFacade);

        AssetFile assetFile = replaceDraft(
            app, draftAssetFile,
            () -> assetFileFacade.restoreVersion(draftAssetFile.getId(), storedVersion.id()));

        App lockedApp = lockUnchangedApp(app, assetFile);

        acceptWrittenSource(lockedApp, assetFile, storedVersion.content(), AppAuditEvent.APP_SOURCE_UNDONE);

        return previousSha256;
    }

    private void acceptWrittenSource(
        App app, AssetFile assetFile, ByteChefAppSourceContent content, AppAuditEvent appAuditEvent) {

        long appId = app.getId();
        long assetFileId = assetFile.getId();

        if (!Objects.equals(app.getSourceAssetFileId(), assetFileId)) {
            appService.updateSourceAssetFileId(appId, assetFileId);
        }

        byteChefAppSourceAcceptor.accept(app, assetFile, content, SourceAcceptance.UNREVIEWED);

        appAuditPublisher.publishAfterCommit(
            appAuditEvent, appId, Map.of("assetFileId", assetFileId, "sha256", content.getSha256()));
    }

    private static void checkNeedsAccepted(App app) {
        if (!app.areNeedsAccepted()) {
            throw new ConfigurationException(
                "The needs of app %s are not accepted".formatted(app.getId()), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }
    }

    private @Nullable AssetFile fetchAcceptedDraft(App app, @Nullable String expectedSha256) {
        AppDraftChecks.checkInDraft(app);
        AppInstanceByteChefRules.checkSource(app);

        Long assetFileId = app.getSourceAssetFileId();
        AssetFile assetFile = null;

        if (assetFileId != null) {
            assetFile = byteChefAppSourceDraftReader.getAssetFile(app, assetFileId);

            byteChefAppSourceDraftReader.readAcceptedContent(app);
        }

        if (!Objects.equals(app.getAcceptedSourceHash(), expectedSha256)) {
            throw newSourceChangedException(app);
        }

        return assetFile;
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

    private AppInstance getPreviewInstance(long appInstanceId) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        if (!appInstance.isPreview()) {
            throw ByteChefAppSourceDraftReader
                .newNotAcceptedException("The source draft of an app runs only in its preview");
        }

        return appInstance;
    }

    private static String getSourceFileName(String appName) {
        Matcher matcher = UNSAFE_FILE_NAME_CHARACTERS.matcher(appName);

        String fileName = StringUtils.strip(
            StringUtils.left(matcher.replaceAll("_"), MAX_SOURCE_FILE_NAME_LENGTH), " .");

        return StringUtils.defaultIfEmpty(fileName, DEFAULT_SOURCE_FILE_NAME) + SOURCE_FILE_EXTENSION;
    }

    private static StoredVersion getStoredVersion(
        App app, AssetFile assetFile, String sha256, AssetFileFacade assetFileFacade) {

        long assetFileId = assetFile.getId();

        for (AssetFileVersion assetFileVersion : assetFileFacade.getVersions(assetFileId)) {
            if (ByteChefAppSourceContent.isTooLarge(assetFileVersion.getSizeBytes())) {
                continue;
            }

            ByteChefAppSourceContent content = ByteChefAppSourceContent.read(
                assetFileFacade.downloadVersionContent(assetFileId, assetFileVersion.getId()));

            if (content.hasSha256(sha256)) {
                return new StoredVersion(assetFileVersion.getId(), content);
            }
        }

        throw newVersionNotStoredException(app);
    }

    private boolean isDeleted(App app, AssetFile assetFile) {
        AssetFileFacade assetFileFacade = byteChefAppSourceDraftReader.getAssetFileFacade();

        try {
            assetFileFacade.findByIdInWorkspace(assetFile.getId(), app.getWorkspaceId());

            return false;
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            return true;
        }
    }

    private App lockUnchangedApp(App app, AssetFile assetFile) {
        long appId = app.getId();

        appService.lockSourceAssetFile(assetFile.getId());
        appService.lockApp(appId);

        App lockedApp = appService.getApp(appId);

        AppDraftChecks.checkInDraft(lockedApp);

        if (!Objects.equals(lockedApp.getSourceAssetFileId(), app.getSourceAssetFileId()) ||
            !Objects.equals(lockedApp.getAcceptedSourceHash(), app.getAcceptedSourceHash())) {

            throw newSourceChangedException(app);
        }

        return lockedApp;
    }

    private static ConfigurationException newDraftDeletedException(App app) {
        return new ConfigurationException(
            "The source file of app %s was deleted, so nothing was saved. A person has to choose a source file first"
                .formatted(app.getId()),
            AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    private static ConfigurationException newSourceChangedException(App app) {
        return new ConfigurationException(
            "The source of app %s changed since it was read".formatted(app.getId()), AppErrorType.SOURCE_CHANGED);
    }

    private static ConfigurationException newVersionNotStoredException(App app) {
        return new ConfigurationException(
            "The older version of the source of app %s is no longer stored".formatted(app.getId()),
            AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    private AssetFile replaceDraft(App app, AssetFile assetFile, Supplier<AssetFile> assetFileSupplier) {
        int version = assetFile.getVersion();
        AssetFile replacedAssetFile;

        try {
            replacedAssetFile = assetFileSupplier.get();
        } catch (AssetFileNotFoundException exception) {
            throw newDraftDeletedException(app);
        } catch (OptimisticLockingFailureException exception) {
            throw isDeleted(app, assetFile) ? newDraftDeletedException(app) : newSourceChangedException(app);
        }

        if (replacedAssetFile.getVersion() != version + 1) {
            throw newSourceChangedException(app);
        }

        return replacedAssetFile;
    }

    private record StoredVersion(long id, ByteChefAppSourceContent content) {
    }
}
