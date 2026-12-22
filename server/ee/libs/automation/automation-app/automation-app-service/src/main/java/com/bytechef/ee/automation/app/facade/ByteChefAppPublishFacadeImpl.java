/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ByteChefAppPublishFacadeImpl implements ByteChefAppPublishFacade {

    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final PermissionService permissionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppPublishFacadeImpl(
        AppFileStorage appFileStorage, AppInstanceService appInstanceService, AppService appService,
        AppVersionService appVersionService, PermissionService permissionService, UserService userService) {

        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.permissionService = permissionService;
        this.userService = userService;
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_USE')")
    @Transactional(readOnly = true)
    public ByteChefAppSourceDTO getPublishedSource(long appInstanceId) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appInstanceId)
            .filter(currentAppInstance -> currentAppInstance.getHostingTarget() == AppHostingTarget.BYTECHEF)
            .filter(this::isOpenToCurrentUser)
            .orElseThrow(() -> new AccessDeniedException("Access denied"));

        App app = appService.getApp(appInstance.getAppId());

        if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance)) {
            throw new ConfigurationException(
                "App instance %s is not active".formatted(appInstanceId), AppErrorType.APP_DISABLED);
        }

        AppVersion appVersion = getPublishedAppVersion(appInstance);

        ByteChefAppSourceContent content = byteChefAppSourceFiles.read(
            app.getId(), Objects.requireNonNull(appVersion.getSourceFile()), appVersion.getSourceHash(),
            "The source of app version %s".formatted(appVersion.getId()));

        return ByteChefAppSources.toByteChefAppSourceDTO(app, appInstance, content, userService);
    }

    private boolean isOpenToCurrentUser(AppInstance appInstance) {
        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            return true;
        }

        return permissionService.hasResourceScope(appInstance.getId(), "AppInstance", "APP_MANAGE");
    }

    private AppVersion getPublishedAppVersion(AppInstance appInstance) {
        Integer projectVersion = appInstance.getProjectVersion();

        if (appInstance.isPreview() || projectVersion == null) {
            throw newNotPublishedException(appInstance);
        }

        return appVersionService.fetchAppVersion(appInstance.getAppId(), projectVersion)
            .filter(appVersion -> appVersion.getSourceFile() != null)
            .orElseThrow(() -> newNotPublishedException(appInstance));
    }

    private static ConfigurationException newNotPublishedException(AppInstance appInstance) {
        return new ConfigurationException(
            "App instance %s has no published source".formatted(appInstance.getId()),
            AppErrorType.SOURCE_NOT_PUBLISHED);
    }
}
