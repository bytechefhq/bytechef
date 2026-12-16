/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.assetfile.facade.AssetFilePublicLinkGuard;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppSourcePublicLinkGuard implements AssetFilePublicLinkGuard {

    private final AppService appService;

    @SuppressFBWarnings("EI")
    public ByteChefAppSourcePublicLinkGuard(AppService appService) {
        this.appService = appService;
    }

    @Override
    public void checkPublicLinkAllowed(long assetFileId) {
        appService.lockSourceAssetFile(assetFileId);

        if (appService.isSourceAssetFile(assetFileId)) {
            throw new ConfigurationException(
                "Asset file %s is the source draft of an app and cannot have a public link".formatted(assetFileId),
                AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED);
        }
    }
}
