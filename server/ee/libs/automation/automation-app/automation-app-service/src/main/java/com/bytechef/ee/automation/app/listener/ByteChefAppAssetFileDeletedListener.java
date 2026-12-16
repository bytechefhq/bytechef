/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.data.relational.core.mapping.event.AbstractRelationalEventListener;
import org.springframework.data.relational.core.mapping.event.BeforeDeleteEvent;
import org.springframework.data.relational.core.mapping.event.Identifier;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppAssetFileDeletedListener extends AbstractRelationalEventListener<AssetFile> {

    private final AppService appService;

    @SuppressFBWarnings("EI")
    public ByteChefAppAssetFileDeletedListener(AppService appService) {
        this.appService = appService;
    }

    @Override
    protected void onBeforeDelete(BeforeDeleteEvent<AssetFile> event) {
        Identifier identifier = event.getId();

        long assetFileId = (Long) identifier.getValue();

        appService.lockSourceAssetFile(assetFileId);
        appService.clearSourceAssetFile(assetFileId);
    }
}
