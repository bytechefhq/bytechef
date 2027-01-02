/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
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
public class ByteChefAppPublishFacadeImpl implements ByteChefAppPublishFacade {

    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider;
    private final PermissionService permissionService;
    private final @Nullable String publicUrl;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppPublishFacadeImpl(
        AppFileStorage appFileStorage, AppInstanceService appInstanceService, AppService appService,
        AppVersionService appVersionService, ApplicationProperties applicationProperties,
        ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider, PermissionService permissionService,
        UserService userService) {

        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.dataTableFileFacadeProvider = dataTableFileFacadeProvider;
        this.permissionService = permissionService;
        this.publicUrl = applicationProperties.getPublicUrl();
        this.userService = userService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ByteChefAppPublishSourceDTO getPublishSource(long appId) {
        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);
        AppInstanceByteChefRules.checkSource(app);

        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (acceptedNeeds == null || !app.hasAcceptedContent()) {
            throw new ConflictException(
                "Nothing of app '%s' was accepted yet".formatted(app.getName()), AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }

        ByteChefAppSourceContent acceptedContent = byteChefAppSourceFiles.read(
            appId, Objects.requireNonNull(app.getAcceptedSourceFile()), app.getAcceptedSourceHash(),
            "The accepted source of app '%s', which has to be accepted again,".formatted(app.getName()));

        AppVersion publishedAppVersion = appVersionService.fetchLatestAppVersion(appId)
            .orElse(null);

        String unreadKey = AppPublishReviews.getUnreadKey(app, acceptedNeeds);

        if (publishedAppVersion == null) {
            return new ByteChefAppPublishSourceDTO(
                appId, app.getName(), null, null, false, acceptedContent.toText(), acceptedContent.getSha256(), null,
                acceptedNeeds, unreadKey);
        }

        String publishedSource = fetchSource(publishedAppVersion);

        return new ByteChefAppPublishSourceDTO(
            appId, app.getName(), publishedAppVersion.getProjectVersion(), publishedSource, publishedSource == null,
            acceptedContent.toText(), acceptedContent.getSha256(), publishedAppVersion.getNeeds(), acceptedNeeds,
            unreadKey);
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

        ByteChefAppSourceContent content = readContent(appVersion);

        return ByteChefAppSources.toByteChefAppSourceDTO(
            app, appInstance, content, publicUrl, dataTableFileFacadeProvider, userService);
    }

    private boolean isOpenToCurrentUser(AppInstance appInstance) {
        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            return true;
        }

        return permissionService.hasResourceScope(appInstance.getId(), "AppInstance", "APP_MANAGE");
    }

    private @Nullable String fetchSource(AppVersion appVersion) {
        try {
            ByteChefAppSourceContent content = readContent(appVersion);

            return content.toText();
        } catch (ConfigurationException configurationException) {
            return null;
        }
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

    private ByteChefAppSourceContent readContent(AppVersion appVersion) {
        return byteChefAppSourceFiles.read(
            appVersion.getAppId(), Objects.requireNonNull(appVersion.getSourceFile()), appVersion.getSourceHash(),
            "The source of app version %s".formatted(appVersion.getId()));
    }

    private static ConfigurationException newNotPublishedException(AppInstance appInstance) {
        return new ConfigurationException(
            "App instance %s has no published source".formatted(appInstance.getId()),
            AppErrorType.SOURCE_NOT_PUBLISHED);
    }
}
