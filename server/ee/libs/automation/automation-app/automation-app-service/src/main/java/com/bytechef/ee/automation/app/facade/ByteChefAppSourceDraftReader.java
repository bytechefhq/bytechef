/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppSourceDraftReader {

    private final ObjectProvider<AssetFileFacade> assetFileFacadeProvider;

    ByteChefAppSourceDraftReader(ObjectProvider<AssetFileFacade> assetFileFacadeProvider) {
        this.assetFileFacadeProvider = assetFileFacadeProvider;
    }

    static ConfigurationException newFileNotFoundException(long assetFileId) {
        return new ConfigurationException(
            "Asset file %s not found".formatted(assetFileId), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    static ConfigurationException newNotAcceptedException(String message) {
        return new ConfigurationException(message, AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    AssetFile getAssetFile(App app, long assetFileId) {
        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return assetFileFacade.findByIdInWorkspace(assetFileId, app.getWorkspaceId());
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            throw newFileNotFoundException(assetFileId);
        }
    }

    AssetFileFacade getAssetFileFacade() {
        AssetFileFacade assetFileFacade = assetFileFacadeProvider.getIfAvailable();

        if (assetFileFacade == null) {
            throw new ConfigurationException(
                "The source of an app needs the files of the workspace, which are switched off",
                AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        return assetFileFacade;
    }

    AssetFileFacade getAssetFileFacade(long assetFileId) {
        AssetFileFacade assetFileFacade = assetFileFacadeProvider.getIfAvailable();

        if (assetFileFacade == null) {
            throw newFileNotFoundException(assetFileId);
        }

        return assetFileFacade;
    }

    ByteChefAppSourceContent readAcceptedContent(App app) {
        Long assetFileId = app.getSourceAssetFileId();
        String acceptedSha256 = app.getAcceptedSourceHash();

        if (assetFileId == null) {
            throw newNotAcceptedException("App %s has no source draft".formatted(app.getId()));
        }

        if (acceptedSha256 == null) {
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

        return content;
    }

    ByteChefAppSourceContent readContent(AssetFile assetFile, long assetFileId) {
        ByteChefAppSourceContent.checkSize(assetFile.getSizeBytes());

        AssetFileFacade assetFileFacade = getAssetFileFacade(assetFileId);

        try {
            return ByteChefAppSourceContent.read(assetFileFacade.downloadContent(assetFileId));
        } catch (AssetFileNotFoundException assetFileNotFoundException) {
            throw newFileNotFoundException(assetFileId);
        }
    }

    private static ConfigurationException newChangedSinceAcceptedException(App app) {
        return newNotAcceptedException(
            "The source draft of app %s changed since it was accepted".formatted(app.getId()));
    }
}
