/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppSourceToolChangeGuard implements AssetFileToolChangeGuard {

    private final AppProjectAccess appProjectAccess;
    private final AppService appService;

    @SuppressFBWarnings("EI")
    public ByteChefAppSourceToolChangeGuard(AppProjectAccess appProjectAccess, AppService appService) {
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
    }

    @Override
    public Optional<String> fetchRefusal(long assetFileId) {
        return appService.fetchSourceAppId(assetFileId)
            .map(appId -> getRefusal(assetFileId, appId));
    }

    private String getRefusal(long assetFileId, long appId) {
        if (!appProjectAccess.isAppAccessible(appId)) {
            return "Asset file %s is the source of an app, and this tool never changes it.".formatted(assetFileId);
        }

        return ("Asset file %s is the source of app %s, and this tool never changes it. Call buildByteChefAppUi, or " +
            "saveAppSource over MCP, with appId %s instead. Without these tools, ask the person to change the " +
            "app in AI Hub or to edit the file themselves.").formatted(assetFileId, appId, appId);
    }
}
