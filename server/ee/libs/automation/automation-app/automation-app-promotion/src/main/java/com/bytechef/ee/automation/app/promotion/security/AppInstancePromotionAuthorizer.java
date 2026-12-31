/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.security;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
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
public class AppInstancePromotionAuthorizer {

    private static final String APP = "App";
    private static final String APP_DEPLOY = "APP_DEPLOY";
    private static final String APP_INSTANCE = "AppInstance";
    private static final String APP_MANAGE = "APP_MANAGE";
    private static final String APP_VIEW = "APP_VIEW";

    private final AppInstanceService appInstanceService;
    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionAuthorizer(AppInstanceService appInstanceService, PermissionService permissionService) {
        this.appInstanceService = appInstanceService;
        this.permissionService = permissionService;
    }

    public boolean canPreview(long sourceId, Environment targetEnvironment) {
        return canPromoteInto(sourceId, targetEnvironment);
    }

    public boolean canPromote(long sourceId, Environment targetEnvironment) {
        return canPromoteInto(sourceId, targetEnvironment);
    }

    private boolean canPromoteInto(long sourceId, Environment targetEnvironment) {
        if (!permissionService.hasResourceScope(sourceId, APP_INSTANCE, APP_VIEW)) {
            return false;
        }

        Optional<AppInstance> sourceOptional = appInstanceService.fetchAppInstance(sourceId);

        if (sourceOptional.isEmpty()) {
            return false;
        }

        AppInstance source = sourceOptional.get();

        Optional<AppInstance> counterpartOptional =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), targetEnvironment);

        if (counterpartOptional.isPresent()) {
            AppInstance counterpart = counterpartOptional.get();

            long counterpartId = counterpart.getId();

            return permissionService.hasResourceScope(counterpartId, APP_INSTANCE, APP_DEPLOY) &&
                permissionService.hasResourceScope(counterpartId, APP_INSTANCE, APP_MANAGE);
        }

        long workspaceId = source.getWorkspaceId();

        return permissionService.hasResourceScope(source.getAppId(), APP, APP_MANAGE) &&
            permissionService.hasWorkspaceScope(workspaceId, APP_MANAGE, targetEnvironment) &&
            permissionService.hasWorkspaceScope(workspaceId, APP_DEPLOY, targetEnvironment);
    }
}
