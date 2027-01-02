/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppSourceAcceptor {

    private final AppService appService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;

    ByteChefAppSourceAcceptor(AppService appService, ByteChefAppSourceFiles byteChefAppSourceFiles) {
        this.appService = appService;
        this.byteChefAppSourceFiles = byteChefAppSourceFiles;
    }

    void accept(
        App app, AssetFile assetFile, ByteChefAppSourceContent content, SourceAcceptance sourceAcceptance) {

        long appId = app.getId();
        FileEntry replacedSourceFile = app.getAcceptedSourceFile();

        appService.acceptSource(
            appId, byteChefAppSourceFiles.store(appId, content), content.getSha256(),
            ByteChefAppDraftFiles.getRevision(assetFile), sourceAcceptance);

        if (replacedSourceFile != null) {
            byteChefAppSourceFiles.deleteAfterCommit(appId, List.of(replacedSourceFile));
        }
    }
}
