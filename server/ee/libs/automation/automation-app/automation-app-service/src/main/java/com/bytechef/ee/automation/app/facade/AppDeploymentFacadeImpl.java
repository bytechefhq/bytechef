/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizerImpl;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRef;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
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
public class AppDeploymentFacadeImpl implements AppDeploymentFacade {

    private static final int MAX_CANCEL_ATTEMPTS = 3;

    private static final Logger log = LoggerFactory.getLogger(AppDeploymentFacadeImpl.class);

    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstanceService appInstanceService;
    private final AppInstanceViewability appInstanceViewability;
    private final AppMovedLinks appMovedLinks;
    private final AppProjectAccess appProjectAccess;
    private final AppReleaseQueue appReleaseQueue;
    private final AppService appService;
    private final AppVersionService appVersionService;

    @SuppressFBWarnings("EI")
    public AppDeploymentFacadeImpl(
        AppDeploymentService appDeploymentService,
        AppDeploymentSynchronizer appDeploymentSynchronizer, AppInstanceService appInstanceService,
        AppInstanceViewability appInstanceViewability, AppMovedLinks appMovedLinks, AppProjectAccess appProjectAccess,
        AppReleaseQueue appReleaseQueue, AppService appService, AppVersionService appVersionService) {

        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstanceService = appInstanceService;
        this.appInstanceViewability = appInstanceViewability;
        this.appMovedLinks = appMovedLinks;
        this.appProjectAccess = appProjectAccess;
        this.appReleaseQueue = appReleaseQueue;
        this.appService = appService;
        this.appVersionService = appVersionService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_DEPLOY')")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AppDeploymentDTO cancel(long appInstanceId, long appDeploymentId) {
        for (int attempt = 0; attempt < MAX_CANCEL_ATTEMPTS; attempt++) {
            AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

            if (appDeployment.getAppInstanceId() != appInstanceId) {
                throw new ConfigurationException(
                    "App deployment %s not found".formatted(appDeploymentId), AppErrorType.APP_DEPLOYMENT_NOT_FOUND);
            }

            AppDeploymentStatus status = appDeployment.getStatus();

            if (status.isTerminal()) {
                throw new ConfigurationException(
                    "App deployment %s is %s and cannot be canceled".formatted(appDeploymentId, status),
                    AppErrorType.APP_DEPLOYMENT_TERMINAL);
            }

            String providerDeploymentId = appDeployment.getProviderDeploymentId();

            if (providerDeploymentId != null) {
                cancelAtProvider(appInstanceId, appDeployment, providerDeploymentId);
            }

            Optional<AppDeployment> canceledAppDeployment;

            try {
                canceledAppDeployment = appDeploymentSynchronizer.cancel(appDeploymentId, providerDeploymentId);
            } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
                log.debug("App deployment {} changed while it was being canceled", appDeploymentId);

                continue;
            }

            if (canceledAppDeployment.isPresent()) {
                AppDeployment canceled = canceledAppDeployment.get();

                appReleaseQueue.scheduleStart(appInstanceId);

                AppVersion appVersion = appVersionService.getAppVersion(canceled.getAppVersionId());

                return AppDeploymentDTO.of(canceled, AppVersionDTO.of(appVersion), false);
            }
        }

        throw new ConfigurationException(
            "App deployment %s kept changing while it was being canceled".formatted(appDeploymentId),
            AppErrorType.APP_DEPLOYMENT_IN_PROGRESS);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public AppDeploymentDTO getDeployment(long appInstanceId, long appDeploymentId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        if (appDeployment.getAppInstanceId() != appInstanceId) {
            throw new ConfigurationException(
                "App deployment %s not found".formatted(appDeploymentId), AppErrorType.APP_DEPLOYMENT_NOT_FOUND);
        }

        AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());

        return AppDeploymentDTO.of(
            appDeployment, AppVersionDTO.of(appVersion),
            Objects.equals(appDeployment.getId(), appInstance.getCurrentAppDeploymentId()));
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public boolean isDeploymentProviderAvailable(AppHostingTarget hostingTarget) {
        Optional<AppDeploymentProvider> appDeploymentProvider = appDeploymentSynchronizer.fetchProvider(
            hostingTarget);

        return appDeploymentProvider.isPresent();
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AppDeploymentDTO> getCurrentDeployment(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        Long currentAppDeploymentId = appInstance.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            return Optional.empty();
        }

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        if (appDeployment.getAppInstanceId() != appInstanceId) {
            log.warn(
                "App instance {} points at deployment {} of app instance {}; treating it as no current deployment",
                appInstanceId, currentAppDeploymentId, appDeployment.getAppInstanceId());

            return Optional.empty();
        }

        AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());

        return Optional.of(AppDeploymentDTO.of(appDeployment, AppVersionDTO.of(appVersion), true));
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, List<MovedLinkDTO>> getMovedLinks(Collection<Long> appInstanceIds) {
        return appMovedLinks.getMovedLinks(getViewableAppInstances(appInstanceIds));
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, AppDeploymentDTO> getCurrentDeployments(Collection<Long> appInstanceIds) {
        Map<Long, Long> appInstanceIdsByCurrentAppDeploymentId = new HashMap<>();

        for (AppInstance appInstance : getViewableAppInstances(appInstanceIds)) {
            Long currentAppDeploymentId = appInstance.getCurrentAppDeploymentId();

            if (currentAppDeploymentId != null) {
                appInstanceIdsByCurrentAppDeploymentId.put(currentAppDeploymentId, appInstance.getId());
            }
        }

        if (appInstanceIdsByCurrentAppDeploymentId.isEmpty()) {
            return Map.of();
        }

        List<AppDeployment> appDeployments = appDeploymentService
            .getAppDeployments(appInstanceIdsByCurrentAppDeploymentId.keySet())
            .stream()
            .filter(appDeployment -> Objects.equals(
                appInstanceIdsByCurrentAppDeploymentId.get(appDeployment.getId()), appDeployment.getAppInstanceId()))
            .toList();

        Map<Long, AppVersionDTO> appVersions = getAppVersions(appDeployments);

        return appDeployments.stream()
            .collect(
                Collectors.toMap(
                    AppDeployment::getAppInstanceId,
                    appDeployment -> AppDeploymentDTO.of(
                        appDeployment, appVersions.get(appDeployment.getAppVersionId()), true)));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasPermission(#appId, 'App', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppVersionDTO> getAppVersions(long appId) {
        return appVersionService.getAppVersions(appId)
            .stream()
            .map(AppVersionDTO::of)
            .toList();
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppDeploymentDTO> getDeployments(long appInstanceId, int limit) {
        validateLimit(limit);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        List<AppDeployment> appDeployments = appDeploymentService.getAppDeployments(appInstanceId, limit);

        if (appDeployments.isEmpty()) {
            return List.of();
        }

        Map<Long, AppVersionDTO> appVersions = getAppVersions(appDeployments);

        Long currentAppDeploymentId = appInstance.getCurrentAppDeploymentId();

        return appDeployments.stream()
            .map(appDeployment -> AppDeploymentDTO.of(
                appDeployment, appVersions.get(appDeployment.getAppVersionId()),
                Objects.equals(appDeployment.getId(), currentAppDeploymentId)))
            .toList();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, List<AppDeploymentDTO>> getDeployments(Collection<Long> appInstanceIds, int limit) {
        validateLimit(limit);

        Map<Long, Long> currentAppDeploymentIds = new HashMap<>();

        for (AppInstance appInstance : getViewableAppInstances(appInstanceIds)) {
            currentAppDeploymentIds.put(appInstance.getId(), appInstance.getCurrentAppDeploymentId());
        }

        if (currentAppDeploymentIds.isEmpty()) {
            return Map.of();
        }

        List<AppDeployment> appDeployments = appDeploymentService.getLatestAppDeployments(
            currentAppDeploymentIds.keySet(), limit);

        Map<Long, AppVersionDTO> appVersions = getAppVersions(appDeployments);

        Map<Long, List<AppDeploymentDTO>> deployments = new HashMap<>();

        for (long appInstanceId : currentAppDeploymentIds.keySet()) {
            deployments.put(appInstanceId, new ArrayList<>());
        }

        for (AppDeployment appDeployment : appDeployments) {
            List<AppDeploymentDTO> appInstanceDeployments = deployments.get(appDeployment.getAppInstanceId());

            if (appInstanceDeployments != null) {
                appInstanceDeployments.add(
                    AppDeploymentDTO.of(
                        appDeployment, appVersions.get(appDeployment.getAppVersionId()),
                        Objects.equals(
                            appDeployment.getId(), currentAppDeploymentIds.get(appDeployment.getAppInstanceId()))));
            }
        }

        return deployments;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_DEPLOY')")
    public AppDeploymentDTO recordDeployment(long appInstanceId, String gitCommitSha, @Nullable String url) {
        String deploymentUrl = validateUrl(StringUtils.trimToNull(url));
        String normalizedGitCommitSha = AppGitCommits.normalize(gitCommitSha);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceByteChefRules.checkNotByteChef(appInstance, "deployments other than its published source");

        AppInstanceStatusChecks.checkNotPreview(appInstance);

        long appId = appInstance.getAppId();

        appService.lockApp(appId);

        AppVersion appVersion = getDeploymentAppVersion(appInstance);

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setGitCommitSha(normalizedGitCommitSha);
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);
        appDeployment.setUrl(deploymentUrl);

        AppDeployment recordedAppDeployment = appDeploymentService.create(appDeployment);

        appDeploymentSynchronizer.markCurrent(appId, recordedAppDeployment, appVersion);

        return AppDeploymentDTO.of(recordedAppDeployment, AppVersionDTO.of(appVersion), true);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_DEPLOY')")
    public AppDeploymentDTO retry(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceByteChefRules.checkNotByteChef(appInstance, "releases by a hosting provider");

        AppInstanceStatusChecks.checkNotPreview(appInstance);

        appService.lockApp(appInstance.getAppId());

        appInstanceService.lockAppInstance(appInstanceId);

        AppInstance lockedAppInstance = appInstanceService.getAppInstance(appInstanceId);

        if (!AppReleaseQueue.isReleasable(lockedAppInstance)) {
            throw new ConfigurationException(
                "App instance %s has no deployment connection to release it with".formatted(appInstanceId),
                AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE);
        }

        AppVersion appVersion = getDeploymentAppVersion(lockedAppInstance);

        if (!lockedAppInstance.isEnabled()) {
            throw new ConfigurationException(
                "App instance %s is switched off; switch it on to release it".formatted(appInstanceId),
                AppErrorType.APP_DISABLED);
        }

        AppDeployment appDeployment = appReleaseQueue.queue(lockedAppInstance, appVersion);

        return AppDeploymentDTO.of(appDeployment, AppVersionDTO.of(appVersion), false);
    }

    private void cancelAtProvider(long appInstanceId, AppDeployment appDeployment, String providerDeploymentId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        Optional<AppDeploymentProvider> optionalAppDeploymentProvider = appDeploymentSynchronizer.fetchProvider(
            appDeployment.getProvider());

        if (optionalAppDeploymentProvider.isEmpty()) {
            log.warn(
                "App deployment {} is canceled without its provider: no {} deployment provider is installed",
                appDeployment.getId(), appDeployment.getProvider());

            return;
        }

        AppDeploymentProvider appDeploymentProvider = optionalAppDeploymentProvider.get();
        Long deploymentConnectionId = appInstance.getDeploymentConnectionId();

        if (deploymentConnectionId == null ||
            !appDeploymentSynchronizer.isConnectionOfProviderComponent(appDeploymentProvider, deploymentConnectionId)) {

            log.warn(
                "App deployment {} is canceled without its provider: app instance {} has no deployment connection " +
                    "of the provider's component",
                appDeployment.getId(), appInstanceId);

            return;
        }

        try {
            appDeploymentProvider.cancel(
                new ProviderDeploymentRef(
                    deploymentConnectionId, appInstance.getDeploymentSettings(), providerDeploymentId));
        } catch (RuntimeException exception) {
            log.warn(
                "The deployment provider could not cancel app deployment {} ({})", appDeployment.getId(),
                exception.getClass()
                    .getName());

            throw new ConfigurationException(
                "The hosting provider could not cancel app deployment %s".formatted(appDeployment.getId()),
                AppErrorType.APP_DEPLOYMENT_PROVIDER_FAILED);
        }
    }

    private Map<Long, AppVersionDTO> getAppVersions(List<AppDeployment> appDeployments) {
        if (appDeployments.isEmpty()) {
            return Map.of();
        }

        List<Long> appVersionIds = appDeployments.stream()
            .map(AppDeployment::getAppVersionId)
            .distinct()
            .toList();

        return appVersionService.getAppVersionsByIds(appVersionIds)
            .stream()
            .map(AppVersionDTO::of)
            .collect(Collectors.toMap(AppVersionDTO::id, Function.identity()));
    }

    private AppVersion getDeploymentAppVersion(AppInstance appInstance) {
        Integer projectVersion = appInstance.getProjectVersion();

        Optional<AppVersion> appVersion = appInstance.isInVersion() && projectVersion != null
            ? appVersionService.fetchAppVersion(appInstance.getAppId(), projectVersion)
            : Optional.empty();

        return appVersion.orElseThrow(() -> new ConfigurationException(
            "The version of the project deployment does not have app instance %s".formatted(appInstance.getId()),
            AppErrorType.APP_VERSION_NOT_FOUND));
    }

    private List<AppInstance> getViewableAppInstances(Collection<Long> appInstanceIds) {
        Map<Long, List<AppInstance>> appInstancesByWorkspaceId = appInstanceService.getAppInstancesByIds(
            appInstanceIds)
            .stream()
            .collect(Collectors.groupingBy(AppInstance::getWorkspaceId));

        List<AppInstance> viewableAppInstances = new ArrayList<>();

        for (Map.Entry<Long, List<AppInstance>> entry : appInstancesByWorkspaceId.entrySet()) {
            long workspaceId = entry.getKey();
            List<AppInstance> workspaceAppInstances = entry.getValue();

            Set<Long> appIds = workspaceAppInstances.stream()
                .map(AppInstance::getAppId)
                .collect(Collectors.toSet());

            Set<Long> accessibleAppIds = appProjectAccess.filterAccessible(workspaceId, appService.getAppsByIds(appIds))
                .stream()
                .map(App::getId)
                .collect(Collectors.toSet());

            List<AppInstance> accessibleAppInstances = workspaceAppInstances.stream()
                .filter(appInstance -> accessibleAppIds.contains(appInstance.getAppId()))
                .toList();

            Set<Long> viewableAppInstanceIds = appInstanceViewability.getViewableIds(
                workspaceId, accessibleAppInstances);

            accessibleAppInstances.stream()
                .filter(appInstance -> viewableAppInstanceIds.contains(appInstance.getId()))
                .forEach(viewableAppInstances::add);
        }

        return viewableAppInstances;
    }

    private static void validateLimit(int limit) {
        if (limit < 1 || limit > MAX_LIST_LIMIT) {
            throw new ConfigurationException(
                "The limit must be from 1 to %d".formatted(MAX_LIST_LIMIT), AppErrorType.APP_LIST_LIMIT_INVALID);
        }
    }

    private static @Nullable String validateUrl(@Nullable String url) {
        if (url == null) {
            return null;
        }

        if (!AppDeploymentSynchronizerImpl.isHttpUrl(url)) {
            throw invalidUrl();
        }

        return url;
    }

    private static ConfigurationException invalidUrl() {
        return new ConfigurationException(
            "The deployment url must be an absolute http or https URL", AppErrorType.APP_DEPLOYMENT_URL_INVALID);
    }
}
