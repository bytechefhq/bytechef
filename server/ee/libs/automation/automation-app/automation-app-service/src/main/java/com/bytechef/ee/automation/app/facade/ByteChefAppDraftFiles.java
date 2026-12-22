/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppDraftFiles {

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppDraftFiles.class);

    private static final String SOURCE_CONTENT_TYPE = "text/plain";
    private static final String SOURCE_FILE_EXTENSION = ".tsx";

    private final ObjectProvider<AssetFileService> assetFileServiceProvider;
    private final ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider;

    ByteChefAppDraftFiles(
        ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider) {

        this.assetFileServiceProvider = assetFileServiceProvider;
        this.assetFileSystemFacadeProvider = assetFileSystemFacadeProvider;
    }

    static String getRevision(AssetFile assetFile) {
        FileEntry file = assetFile.getFile();

        String url = file.getUrl();

        return AppHashes.toSha256(url.getBytes(StandardCharsets.UTF_8));
    }

    static boolean isAccepted(App app, AssetFile assetFile) {
        return AppHashes.isEqual(app.getAcceptedSourceRevision(), getRevision(assetFile));
    }

    boolean isAccepted(App app) {
        return fetchAssetFile(app).filter(assetFile -> isAccepted(app, assetFile))
            .isPresent();
    }

    @Nullable
    ByteChefAppSourceContent read(App app) {
        Optional<AssetFile> assetFile = fetchAssetFile(app);

        if (assetFile.isEmpty()) {
            return null;
        }

        AssetFile draftAssetFile = assetFile.get();

        ByteChefAppSourceContent.checkSize(draftAssetFile.getSizeBytes());

        AssetFileSystemFacade assetFileSystemFacade = getAssetFileSystemFacade();

        ByteChefAppSourceContent content;

        try {
            content = ByteChefAppSourceContent.read(
                assetFileSystemFacade.downloadContentInWorkspace(
                    draftAssetFile.getId(), app.getWorkspaceId(), (int) draftAssetFile.getEnvironmentId()));
        } catch (AssetFileNotFoundException | FileStorageException | UncheckedIOException exception) {
            Class<?> exceptionClass = exception.getClass();

            log.warn("The source draft of app {} cannot be read ({})", app.getId(), exceptionClass.getName());

            throw new ConfigurationException(
                "The source draft of app '%s' cannot be read".formatted(app.getName()),
                AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        content.checkValid();

        return content;
    }

    StoredDraft store(@Nullable App app, long workspaceId, String name, ByteChefAppSourceContent content) {
        Optional<AssetFile> assetFile = app == null ? Optional.empty() : fetchAssetFile(app);

        if (assetFile.isPresent() && isAcceptedContent(app, assetFile.get(), content)) {
            return StoredDraft.of(assetFile.get(), content, false);
        }

        AssetFileSystemFacade assetFileSystemFacade = getAssetFileSystemFacade();
        ByteArrayInputStream inputStream = new ByteArrayInputStream(content.getBytes());

        if (assetFile.isPresent()) {
            AssetFile draftAssetFile = assetFile.get();

            AssetFile updatedAssetFile = assetFileSystemFacade.updateContentInWorkspace(
                draftAssetFile.getId(), workspaceId, (int) draftAssetFile.getEnvironmentId(), SOURCE_CONTENT_TYPE,
                inputStream);

            return StoredDraft.of(updatedAssetFile, content, true);
        }

        AssetFile createdAssetFile = assetFileSystemFacade.createFromUpload(
            workspaceId, Environment.DEVELOPMENT.ordinal(), name + SOURCE_FILE_EXTENSION, SOURCE_CONTENT_TYPE,
            inputStream);

        return StoredDraft.of(createdAssetFile, content, true);
    }

    private static boolean isAcceptedContent(
        @Nullable App app, AssetFile assetFile, ByteChefAppSourceContent content) {

        if (app == null) {
            return false;
        }

        String acceptedSourceHash = app.getAcceptedSourceHash();

        return acceptedSourceHash != null && content.hasSha256(acceptedSourceHash) && isAccepted(app, assetFile);
    }

    private Optional<AssetFile> fetchAssetFile(App app) {
        Long assetFileId = app.getSourceAssetFileId();
        AssetFileService assetFileService = assetFileServiceProvider.getIfAvailable();

        if (assetFileId == null || assetFileService == null) {
            return Optional.empty();
        }

        return assetFileService.fetchById(assetFileId);
    }

    private AssetFileSystemFacade getAssetFileSystemFacade() {
        AssetFileSystemFacade assetFileSystemFacade = assetFileSystemFacadeProvider.getIfAvailable();

        if (assetFileSystemFacade == null) {
            throw new ConfigurationException(
                "The source of an app needs the files of the workspace, which are switched off",
                AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        return assetFileSystemFacade;
    }

    record StoredDraft(long assetFileId, String revision, ByteChefAppSourceContent content, boolean changed) {

        private static StoredDraft of(AssetFile assetFile, ByteChefAppSourceContent content, boolean changed) {
            return new StoredDraft(assetFile.getId(), getRevision(assetFile), content, changed);
        }
    }
}
