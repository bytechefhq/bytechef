/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConflictException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Transactional
@ConditionalOnEEVersion
public class AppRemover {

    private static final Logger log = LoggerFactory.getLogger(AppRemover.class);

    private static final String APP_INSTANCE = "AppInstance";

    private final AppAuditPublisher appAuditPublisher;
    private final AppDeploymentService appDeploymentService;
    private final AppFileStorage appFileStorage;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final ResourceGrantService resourceGrantService;

    @SuppressFBWarnings("EI")
    public AppRemover(
        AppAuditPublisher appAuditPublisher, AppDeploymentService appDeploymentService, AppFileStorage appFileStorage,
        AppInstanceClients appInstanceClients, AppInstanceService appInstanceService, AppService appService,
        AppVersionService appVersionService, ResourceGrantService resourceGrantService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appDeploymentService = appDeploymentService;
        this.appFileStorage = appFileStorage;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.resourceGrantService = resourceGrantService;
    }

    public void deleteProjectVersion(long projectId, int projectVersion) {
        appService.lockProject(projectId);

        List<Long> appIds = appVersionService.getProjectAppVersions(projectId, projectVersion)
            .stream()
            .map(AppVersion::getAppId)
            .toList();

        appService.lockApps(appIds);

        List<AppVersion> appVersions = appVersionService.getProjectAppVersions(projectId, projectVersion);

        checkNotUsed(appVersions, projectVersion);

        appVersionService.delete(
            appVersions.stream()
                .map(AppVersion::getId)
                .toList());

        for (AppVersion appVersion : appVersions) {
            long appId = appVersion.getAppId();

            FileEntry sourceFile = appVersion.getSourceFile();

            if (sourceFile != null) {
                byteChefAppSourceFiles.deleteAfterCommit(appId, List.of(sourceFile));
            }

            deleteIfRemovedAndUnused(appId);
        }
    }

    void deleteAppInstance(AppInstance appInstance) {
        String registeredClientId = appInstance.getRegisteredClientId();

        if (registeredClientId != null) {
            appInstanceClients.deleteClient(registeredClientId);
        }

        long appInstanceId = appInstance.getId();

        appInstanceService.delete(appInstanceId);

        resourceGrantService.deleteGrants(APP_INSTANCE, appInstanceId);

        appAuditPublisher.publish(
            AppAuditEvent.APP_INSTANCE_DELETED, appInstance.getAppId(), Map.of("appInstanceId", appInstanceId));
    }

    void deleteIfRemovedAndUnused(long appId) {
        Optional<App> app = appService.fetchApp(appId);

        if (app.isPresent() && !app.get()
            .isInDraft() && isUnused(appId)) {

            delete(app.get(), appInstanceService.getAppInstances(appId));
        }
    }

    void delete(App app, List<AppInstance> appInstances) {
        long appId = app.getId();

        List<FileEntry> sourceFiles = new ArrayList<>(appVersionService.getSourceFiles(appId));
        FileEntry acceptedSourceFile = app.getAcceptedSourceFile();

        if (acceptedSourceFile != null) {
            sourceFiles.add(acceptedSourceFile);
        }

        for (AppInstance appInstance : appInstances) {
            String registeredClientId = appInstance.getRegisteredClientId();

            if (registeredClientId != null) {
                appInstanceClients.deleteClient(registeredClientId);
            }
        }

        appService.delete(appId);

        for (AppInstance appInstance : appInstances) {
            resourceGrantService.deleteGrants(APP_INSTANCE, appInstance.getId());
        }

        FileEntry icon = app.getIcon();

        if (icon != null) {
            deleteIconFileAfterCommit(icon);
        }

        byteChefAppSourceFiles.deleteAfterCommit(appId, sourceFiles);

        appAuditPublisher.publish(AppAuditEvent.APP_DELETED, appId);
    }

    void deleteIconFileAfterCommit(FileEntry icon) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            deleteIconFile(icon);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                deleteIconFile(icon);
            }
        });
    }

    void removeFromDraft(App app) {
        long appId = app.getId();

        appService.removeFromDraft(appId);

        appAuditPublisher.publish(AppAuditEvent.APP_REMOVED, appId, Map.of("projectId", app.getProjectId()));
    }

    void removeFromDraftOrDeleteUnused(App app) {
        if (isUnused(app.getId())) {
            delete(app, appInstanceService.getAppInstances(app.getId()));
        } else {
            removeFromDraft(app);
        }
    }

    private void checkNotUsed(List<AppVersion> appVersions, int projectVersion) {
        Set<Long> usedAppVersionIds = appDeploymentService.getUsedAppVersionIds(
            appVersions.stream()
                .map(AppVersion::getId)
                .toList());

        for (AppVersion appVersion : appVersions) {
            if (usedAppVersionIds.contains(appVersion.getId())) {
                App app = appService.getApp(appVersion.getAppId());

                throw new ConflictException(
                    "Project version %d cannot be deleted: app '%s' is online with it or is being released".formatted(
                        projectVersion, app.getName()),
                    AppErrorType.APP_VERSION_IN_USE);
            }
        }
    }

    private void deleteIconFile(FileEntry icon) {
        try {
            appFileStorage.deleteIcon(icon);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to delete the app icon file {}", icon.getUrl(), runtimeException);
        }
    }

    boolean isUnused(long appId) {
        if (appVersionService.hasAppVersions(appId)) {
            return false;
        }

        List<AppInstance> appInstances = appInstanceService.getAppInstances(appId);

        return appInstances.stream()
            .allMatch(AppInstance::isPreview);
    }
}
