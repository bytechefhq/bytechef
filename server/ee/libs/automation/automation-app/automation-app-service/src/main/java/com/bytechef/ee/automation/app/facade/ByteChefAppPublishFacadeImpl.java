/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppPublishFacadeImpl.class);

    private static final int RUNTIME_MAJOR_VERSION = 1;

    private final AppDeploymentService appDeploymentService;
    private final AppFileStorage appFileStorage;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppBindingSets byteChefAppBindingSets;
    private final ByteChefAppDeployer byteChefAppDeployer;
    private final ByteChefAppSourceDraftReader byteChefAppSourceDraftReader;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final PermissionService permissionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public ByteChefAppPublishFacadeImpl(
        AppDeploymentService appDeploymentService, AppFileStorage appFileStorage,
        AppInstanceService appInstanceService, AppService appService, AppVersionService appVersionService,
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider, ByteChefAppBindingSets byteChefAppBindingSets,
        ByteChefAppDeployer byteChefAppDeployer, PermissionService permissionService, UserService userService) {

        this.appDeploymentService = appDeploymentService;
        this.appFileStorage = appFileStorage;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppBindingSets = byteChefAppBindingSets;
        this.byteChefAppDeployer = byteChefAppDeployer;
        this.byteChefAppSourceDraftReader = new ByteChefAppSourceDraftReader(assetFileFacadeProvider);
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

        if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance.getStatus())) {
            throw new ConfigurationException(
                "App instance %s is not active".formatted(appInstanceId), AppErrorType.APP_DISABLED);
        }

        AppVersion appVersion = getPublishedAppVersion(appInstance);

        ByteChefAppSourceContent content = readContent(appVersion);

        String sourceHash = appVersion.getSourceHash();

        if (sourceHash == null || !content.hasSha256(sourceHash)) {
            throw new ConfigurationException(
                "The stored source of app version %s does not match its published hash".formatted(appVersion.getId()),
                AppErrorType.SOURCE_CHANGED);
        }

        return ByteChefAppSources.toByteChefAppSourceDTO(app, appInstance, content, userService);
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')")
    public AppDeploymentDTO publish(long appInstanceId, String versionName, String acceptedSha256) {
        String normalizedVersionName = AppVersionNames.normalize(versionName);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceByteChefRules.checkByteChef(appInstance, "published source");

        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            throw new ConfigurationException(
                "The source of an app is published only in the Development environment",
                AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        }

        long appId = appInstance.getAppId();

        appService.lockApp(appId);
        appInstanceService.lockAppInstance(appInstanceId);

        App app = appService.getApp(appId);

        appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceStatusChecks.checkNotTerminated(appInstance);

        ByteChefAppSourceContent content = byteChefAppSourceDraftReader.readAcceptedContent(app);

        if (!content.hasSha256(acceptedSha256)) {
            throw new ConfigurationException(
                "The accepted source of app %s changed since it was reviewed".formatted(appId),
                AppErrorType.SOURCE_CHANGED);
        }

        Map<String, Object> bindingSet = getBindingSet(appInstance);

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setBindingSet(bindingSet);
        appVersion.setName(normalizedVersionName);
        appVersion.setRuntimeMajorVersion(RUNTIME_MAJOR_VERSION);
        appVersion.setSourceFile(byteChefAppSourceFiles.store(appId, content));
        appVersion.setSourceHash(content.getSha256());

        return byteChefAppDeployer.deploy(appInstance, appVersionService.create(appVersion));
    }

    private boolean isOpenToCurrentUser(AppInstance appInstance) {
        if (appInstance.getEnvironment() != Environment.DEVELOPMENT) {
            return true;
        }

        return permissionService.hasResourceScope(appInstance.getId(), "AppInstance", "APP_MANAGE");
    }

    private Map<String, Object> getBindingSet(AppInstance appInstance) {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        List<String> unavailableWorkflowKeys = ByteChefAppBindingSets.getUnavailableWorkflowKeys(bindingSet);

        if (!unavailableWorkflowKeys.isEmpty()) {
            throw new ConfigurationException(
                "App instance %s is bound to workflows that cannot be called: %s".formatted(
                    appInstance.getId(), String.join(", ", unavailableWorkflowKeys)),
                AppErrorType.APP_WORKFLOW_UNAVAILABLE);
        }

        return bindingSet;
    }

    private AppVersion getPublishedAppVersion(AppInstance appInstance) {
        Long currentAppDeploymentId = appInstance.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            throw newNotPublishedException(appInstance);
        }

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        if (!Objects.equals(appDeployment.getAppInstanceId(), appInstance.getId()) ||
            appDeployment.getStatus() != AppDeploymentStatus.READY) {

            throw newNotPublishedException(appInstance);
        }

        AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());

        if (appVersion.getSourceFile() == null) {
            throw newNotPublishedException(appInstance);
        }

        return appVersion;
    }

    private static ConfigurationException newNotPublishedException(AppInstance appInstance) {
        return new ConfigurationException(
            "App instance %s has no published source".formatted(appInstance.getId()),
            AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    private ByteChefAppSourceContent readContent(AppVersion appVersion) {
        FileEntry sourceFile = Objects.requireNonNull(appVersion.getSourceFile());

        try {
            return ByteChefAppSourceContent.read(new ByteArrayInputStream(appFileStorage.readSource(sourceFile)));
        } catch (FileStorageException | UncheckedIOException exception) {
            Class<?> exceptionClass = exception.getClass();

            log.warn(
                "The source of app version {} cannot be read ({})", appVersion.getId(), exceptionClass.getName());

            throw new ConfigurationException(
                "The source of app version %s is missing".formatted(appVersion.getId()),
                AppErrorType.SOURCE_FILE_NOT_FOUND);
        }
    }
}
