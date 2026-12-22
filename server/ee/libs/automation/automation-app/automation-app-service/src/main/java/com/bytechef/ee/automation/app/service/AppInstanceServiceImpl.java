/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppInstanceRepository;
import com.bytechef.ee.automation.app.util.AppSecretKeys;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
public class AppInstanceServiceImpl implements AppInstanceService {

    private static final Logger log = LoggerFactory.getLogger(AppInstanceServiceImpl.class);

    private static final Duration LAST_USED_THROTTLE = Duration.ofMinutes(1);
    private static final int MAX_URL_LENGTH = 2048;

    private final AppInstanceRepository appInstanceRepository;

    @SuppressFBWarnings("EI")
    public AppInstanceServiceImpl(AppInstanceRepository appInstanceRepository) {
        this.appInstanceRepository = appInstanceRepository;
    }

    @Override
    public AppInstance create(AppInstance appInstance) {
        Validate.notNull(appInstance.getOwnerUserId(), "ownerUserId");

        checkLength("url", appInstance.getUrl(), MAX_URL_LENGTH);
        checkUrl(appInstance.getUrl());

        if (appInstance.isPreview() && appInstanceRepository.findPreviewByAppId(appInstance.getAppId())
            .isPresent()) {

            throw new IllegalStateException("App %s already has a preview".formatted(appInstance.getAppId()));
        }

        appInstance.setUuid(String.valueOf(UUID.randomUUID()));
        appInstance.setSecretKeyHash(null);
        appInstance.setSecretKeyHint(null);

        AppInstance savedAppInstance = appInstanceRepository.save(appInstance);

        return getAppInstance(savedAppInstance.getId());
    }

    @Override
    public void delete(long id) {
        appInstanceRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstance> fetchAppInstance(long id) {
        return appInstanceRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstance> fetchAppInstance(long appId, long projectDeploymentId) {
        return appInstanceRepository.findByAppIdAndProjectDeploymentId(appId, projectDeploymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstance> fetchAppInstanceBySecretKey(@Nullable String secretKey) {
        if (StringUtils.isBlank(secretKey)) {
            return Optional.empty();
        }

        return appInstanceRepository.findBySecretKeyHash(AppSecretKeys.hash(secretKey))
            .filter(appInstance -> appInstance.getSecretKeyHash() != null);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstance> fetchAppInstanceByUuid(String uuid) {
        return appInstanceRepository.findByUuid(uuid);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstance> fetchPreview(long appId) {
        return appInstanceRepository.findPreviewByAppId(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public AppInstance getAppInstance(long id) {
        return appInstanceRepository.findById(id)
            .orElseThrow(() -> new ConfigurationException(
                "App instance %s not found".formatted(id), AppErrorType.APP_INSTANCE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getAppInstances(long appId) {
        return appInstanceRepository.findAllByAppIdOrderById(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getAppInstancesByAppIds(Collection<Long> appIds) {
        if (appIds.isEmpty()) {
            return List.of();
        }

        return appInstanceRepository.findAllByAppIdInOrderById(appIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getAppInstancesByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        return appInstanceRepository.findAllById(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getAppInstancesByDeploymentConnectionId(long deploymentConnectionId) {
        return appInstanceRepository.findAllByDeploymentConnectionIdOrderById(deploymentConnectionId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getProjectAppInstances(long projectId) {
        return appInstanceRepository.findAllByProjectIdOrderById(projectId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getProjectDeploymentAppInstances(long projectDeploymentId) {
        return appInstanceRepository.findAllByProjectDeploymentIdOrderById(projectDeploymentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstance> getWorkspaceAppInstances(long workspaceId, Environment environment) {
        return appInstanceRepository.findAllByWorkspaceIdAndEnvironmentOrderById(workspaceId, environment.ordinal());
    }

    @Override
    public void lockAppInstance(long id) {
        appInstanceRepository.lockAppInstance(id);
    }

    @Override
    public RotatedKey rotateSecretKey(long id) {
        AppInstance appInstance = getAppInstance(id);

        AppSecretKeys.GeneratedKey generatedKey = AppSecretKeys.generate();

        appInstance.setSecretKeyHash(generatedKey.hash());
        appInstance.setSecretKeyHint(generatedKey.hint());
        appInstance.setSecretKeyLastUsedDate(null);

        return new RotatedKey(save(appInstance), generatedKey.key());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void touchSecretKeyLastUsedDate(long id) {
        Instant now = Instant.now();

        try {
            appInstanceRepository.touchSecretKeyLastUsedDate(id, now, now.minus(LAST_USED_THROTTLE));
        } catch (RuntimeException runtimeException) {
            if (log.isWarnEnabled()) {
                log.warn(
                    "Failed to record the secret key last-used date of app instance {}: {}", id,
                    runtimeException.getMessage());
            }
        }
    }

    @Override
    public AppInstance update(long id, @Nullable AppHostingTarget hostingTarget, @Nullable String url) {
        checkLength("url", url, MAX_URL_LENGTH);

        if (url != null && !url.isEmpty()) {
            checkUrl(url);
        }

        AppInstance appInstance = getAppInstance(id);

        if (hostingTarget != null) {
            appInstance.setHostingTarget(hostingTarget);
        }

        if (url != null) {
            appInstance.setUrl(StringUtils.defaultIfEmpty(url, null));
        }

        return save(appInstance);
    }

    @Override
    public AppInstance updateEnabled(long id, boolean enabled) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setEnabled(enabled);

        return save(appInstance);
    }

    @Override
    public AppInstance updateCurrentAppDeployment(long id, long appDeploymentId) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setCurrentAppDeploymentId(appDeploymentId);

        return save(appInstance);
    }

    @Override
    public AppInstance updateConfiguration(long id, Map<String, ?> configuration) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setConfiguration(configuration);

        return save(appInstance);
    }

    @Override
    public AppInstance updateDeploymentSettings(
        long id, @Nullable Long deploymentConnectionId, Map<String, ?> deploymentSettings) {

        AppInstance appInstance = getAppInstance(id);

        appInstance.setDeploymentConnectionId(deploymentConnectionId);
        appInstance.setDeploymentSettings(deploymentSettings);

        return save(appInstance);
    }

    @Override
    public AppInstance updateVisibility(long id, ResourceVisibility visibility) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setVisibility(visibility);

        return save(appInstance);
    }

    @Override
    public AppInstance updateUserAuth(long id, AppUserAuthMode userAuthMode, @Nullable String registeredClientId) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setUserAuthMode(userAuthMode);
        appInstance.setRegisteredClientId(registeredClientId);

        return save(appInstance);
    }

    @Override
    public AppInstance updateWorkflowProjectDeploymentId(long id, @Nullable Long workflowProjectDeploymentId) {
        AppInstance appInstance = getAppInstance(id);

        appInstance.setWorkflowProjectDeploymentId(workflowProjectDeploymentId);

        return save(appInstance);
    }

    private static void checkLength(String fieldName, @Nullable String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new ConfigurationException(
                "App instance %s must be at most %d characters".formatted(fieldName, maxLength),
                AppErrorType.APP_FIELD_TOO_LONG);
        }
    }

    private AppInstance save(AppInstance appInstance) {
        AppInstance savedAppInstance = appInstanceRepository.save(appInstance);

        return getAppInstance(savedAppInstance.getId());
    }

    private static void checkUrl(@Nullable String url) {
        if (url == null) {
            return;
        }

        URI uri;

        try {
            uri = new URI(url);
        } catch (URISyntaxException uriSyntaxException) {
            throw invalidUrl();
        }

        String scheme = uri.getScheme();

        if (scheme == null || uri.isOpaque() || uri.getHost() == null || uri.getRawUserInfo() != null ||
            !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {

            throw invalidUrl();
        }
    }

    private static ConfigurationException invalidUrl() {
        return new ConfigurationException(
            "The app instance url must be an absolute http or https URL without user info",
            AppErrorType.APP_INSTANCE_URL_INVALID);
    }
}
