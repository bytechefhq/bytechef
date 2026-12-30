/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSettingsException;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppBindableConnectionDTO;
import com.bytechef.ee.automation.app.dto.AppBindingDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppConnectionUsability;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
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
public class AppInstanceFacadeImpl implements AppInstanceFacade {

    private static final String APP_INSTANCE_ID = "appInstanceId";
    private static final String CONNECTION = "Connection";
    private static final int MAX_CONFIGURATION_BYTES = 64 * 1024;

    private final AppAuditPublisher appAuditPublisher;
    private final AppConnectionService appConnectionService;
    private final AppConnectionUsability appConnectionUsability;
    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppProjectAccess appProjectAccess;
    private final AppReleaseQueue appReleaseQueue;
    private final AppRemover appRemover;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionService connectionService;
    private final EnvironmentService environmentService;
    private final PermissionService permissionService;
    private final ResourceVisibilityResolver resourceVisibilityResolver;

    @SuppressFBWarnings("EI")
    public AppInstanceFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppConnectionService appConnectionService,
        AppConnectionUsability appConnectionUsability, AppDeploymentService appDeploymentService,
        AppDeploymentSynchronizer appDeploymentSynchronizer, AppInstanceClients appInstanceClients,
        AppInstanceService appInstanceService, AppNeedFillings appNeedFillings, AppProjectAccess appProjectAccess,
        AppReleaseQueue appReleaseQueue, AppRemover appRemover, AppService appService,
        AppVersionService appVersionService,
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        EnvironmentService environmentService, PermissionService permissionService,
        ResourceVisibilityResolver resourceVisibilityResolver) {

        this.appAuditPublisher = appAuditPublisher;
        this.appConnectionService = appConnectionService;
        this.appConnectionUsability = appConnectionUsability;
        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appProjectAccess = appProjectAccess;
        this.appReleaseQueue = appReleaseQueue;
        this.appRemover = appRemover;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.componentDefinitionService = componentDefinitionService;
        this.connectionService = connectionService;
        this.environmentService = environmentService;
        this.permissionService = permissionService;
        this.resourceVisibilityResolver = resourceVisibilityResolver;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public void deleteAppInstance(long id) {
        AppInstance appInstance = lockAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(appInstance);

        if (appInstance.isInVersion()) {
            throw new ConflictException(
                "The app is in the version of its project deployment and cannot be deleted",
                AppErrorType.APP_VERSION_IN_USE);
        }

        appRemover.deleteAppInstance(appInstance);
        appRemover.deleteIfRemovedAndUnused(appInstance.getAppId());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_DEPLOY')")
    public AppInstanceDTO enableAppInstance(long id, boolean enable) {
        AppInstance appInstance = lockAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(appInstance);

        if (appInstance.isEnabled() == enable) {
            return toAppInstanceDTO(appInstance);
        }

        long appId = appInstance.getAppId();

        AppVersion appVersion = null;

        if (enable) {
            Integer projectVersion = appInstance.getProjectVersion();

            appVersion = appInstance.isInVersion() && projectVersion != null
                ? appVersionService.fetchAppVersion(appId, projectVersion)
                    .orElse(null)
                : null;

            if (appVersion == null) {
                throw new ConfigurationException(
                    "The version of the project deployment does not have app instance %s".formatted(id),
                    AppErrorType.APP_VERSION_NOT_FOUND);
            }

            appNeedFillings.checkConfirmed(appService.getApp(appId), appInstance, appVersion.getNeeds());
        }

        AppInstance updatedAppInstance = appInstanceService.updateEnabled(id, enable);

        if (appVersion != null) {
            appReleaseQueue.queueIfNotOnline(updatedAppInstance, appVersion);
        } else if (!enable) {
            appReleaseQueue.cancelWaitingRelease(id);
        }

        String registeredClientId = updatedAppInstance.getRegisteredClientId();

        if (!enable && registeredClientId != null) {
            appInstanceClients.revokeGrants(registeredClientId);
        }

        appAuditPublisher.publish(
            enable ? AppAuditEvent.APP_INSTANCE_ENABLED : AppAuditEvent.APP_INSTANCE_DISABLED, appId,
            Map.of(APP_INSTANCE_ID, id));

        return toAppInstanceDTO(updatedAppInstance);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public AppInstanceDTO getAppInstance(long id) {
        return toAppInstanceDTO(appInstanceService.getAppInstance(id));
    }

    @Override
    @Transactional(readOnly = true)
    public void requireAppInstanceInEnvironment(long id, Environment environment) {
        Optional<AppInstance> appInstanceOptional = appInstanceService.fetchAppInstance(id);

        if (appInstanceOptional.isEmpty()) {
            throw newAppInstanceNotFoundException(id);
        }

        AppInstance appInstance = appInstanceOptional.get();

        if (appInstance.getEnvironment() != environment) {
            throw newAppInstanceNotFoundException(id);
        }

        if (!appProjectAccess.isAppInstanceAccessible(appInstance) ||
            !permissionService.hasResourceScope(id, "AppInstance", "APP_VIEW")) {

            throw newAppInstanceNotFoundException(id);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void requireAppInstanceInEnvironment(long id, @Nullable String environmentName) {
        requireAppInstanceInEnvironment(id, environmentService.getEnvironment(environmentName));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public AppInstanceDTO updateAppInstance(long id, @Nullable AppHostingTarget hostingTarget, @Nullable String url) {
        return applyUpdate(id, hostingTarget, url, null);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public AppInstanceDTO updateAppInstance(
        long id, @Nullable AppHostingTarget hostingTarget, @Nullable String url, @Nullable Object configuration) {

        return applyUpdate(id, hostingTarget, url, configuration == null ? null : toConfigurationMap(configuration));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public AppInstanceDTO updateAppInstanceConfiguration(long id, Object configuration) {
        Map<String, ?> configurationMap = toConfigurationMap(configuration);

        AppInstance previousAppInstance = appInstanceService.getAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(previousAppInstance);

        Map<String, ?> previousConfiguration = new HashMap<>(previousAppInstance.getConfiguration());

        AppInstance appInstance = appInstanceService.updateConfiguration(id, configurationMap);

        if (!Objects.equals(previousConfiguration, configurationMap)) {
            appAuditPublisher.publish(
                AppAuditEvent.APP_INSTANCE_UPDATED, appInstance.getAppId(),
                Map.of(APP_INSTANCE_ID, id, "changedFields", List.of("configuration")));
        }

        return toAppInstanceDTO(appInstance);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE') and (#deploymentConnectionId == null or (hasPermission(#deploymentConnectionId, " +
        "'Connection', 'CONNECTION_EDIT') && (isResourceOwner(#deploymentConnectionId, 'Connection') || " +
        "isTenantAdmin())))")
    public AppInstanceDTO updateAppInstanceDeploymentSettings(
        long id, @Nullable Long deploymentConnectionId, @Nullable Map<String, ?> deploymentSettings) {

        Map<String, ?> deploymentSettingsMap = toJsonObjectMap(
            deploymentSettings == null ? Map.of() : deploymentSettings, "deployment settings");

        AppInstance previousAppInstance = appInstanceService.getAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(previousAppInstance);
        AppInstanceByteChefRules.checkNotByteChef(previousAppInstance, "a deployment connection");

        if (deploymentConnectionId == null) {
            if (!deploymentSettingsMap.isEmpty()) {
                throw new ConfigurationException(
                    "Deployment settings need a deployment connection", AppErrorType.APP_DEPLOYMENT_SETTINGS_INVALID);
            }
        } else {
            if (!appConnectionService.isBindable(previousAppInstance, deploymentConnectionId)) {
                throw new ConfigurationException(
                    "Connection %s cannot be the deployment connection of app instance %s: it must be an automation connection in the instance's workspace and environment"
                        .formatted(deploymentConnectionId, id),
                    AppErrorType.APP_CONNECTION_NOT_BINDABLE);
            }

            validateDeploymentSettings(previousAppInstance, deploymentConnectionId, deploymentSettingsMap);
        }

        appDeploymentService.checkNoDeploymentInProgress(id);

        Long previousDeploymentConnectionId = previousAppInstance.getDeploymentConnectionId();
        Map<String, ?> previousDeploymentSettings = new HashMap<>(previousAppInstance.getDeploymentSettings());

        AppInstance appInstance = appInstanceService.updateDeploymentSettings(
            id, deploymentConnectionId, deploymentSettingsMap);

        List<String> changedFieldNames = new ArrayList<>();

        if (!Objects.equals(previousDeploymentConnectionId, deploymentConnectionId)) {
            changedFieldNames.add("deploymentConnection");
        }

        if (!Objects.equals(previousDeploymentSettings, deploymentSettingsMap)) {
            changedFieldNames.add("deploymentSettings");
        }

        if (!changedFieldNames.isEmpty()) {
            Map<String, Object> auditData = new HashMap<>();

            auditData.put(APP_INSTANCE_ID, id);
            auditData.put("changedFields", changedFieldNames);

            if (deploymentConnectionId != null) {
                auditData.put("deploymentConnectionId", deploymentConnectionId);
            }

            appAuditPublisher.publish(AppAuditEvent.APP_INSTANCE_UPDATED, appInstance.getAppId(), auditData);
        }

        return toAppInstanceDTO(appInstance);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public AppInstanceDTO updateAppInstanceUserAuth(long id, AppUserAuthMode userAuthMode) {
        AppInstance appInstance = appInstanceService.getAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(appInstance);
        AppInstanceByteChefRules.checkUserAuthMode(appInstance, userAuthMode);

        AppUserAuthMode previousUserAuthMode = appInstance.getUserAuthMode();

        if (previousUserAuthMode == userAuthMode) {
            return toAppInstanceDTO(appInstance);
        }

        appInstanceClients.checkAvailable(userAuthMode);

        String registeredClientId = appInstance.getRegisteredClientId();

        if (userAuthMode == AppUserAuthMode.NONE && registeredClientId != null) {
            appInstanceClients.deleteClient(registeredClientId);

            registeredClientId = null;
        }

        if (userAuthMode != AppUserAuthMode.NONE && registeredClientId == null && appInstance.getUrl() != null) {
            appInstance.setUserAuthMode(userAuthMode);

            registeredClientId = appInstanceClients.registerClient(appInstance, getAppName(appInstance));
        }

        AppInstance updatedAppInstance = appInstanceService.updateUserAuth(id, userAuthMode, registeredClientId);

        appAuditPublisher.publish(
            AppAuditEvent.APP_USER_AUTH_CHANGED, updatedAppInstance.getAppId(),
            Map.of(
                APP_INSTANCE_ID, id, "userAuthMode", userAuthMode.name(), "previousUserAuthMode",
                previousUserAuthMode.name()));

        return toAppInstanceDTO(updatedAppInstance);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    public AppSecretKeyDTO rotateSecretKey(long id) {
        AppInstance currentAppInstance = appInstanceService.getAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(currentAppInstance);
        AppInstanceByteChefRules.checkNotByteChef(currentAppInstance, "a secret key");

        AppInstanceService.RotatedKey rotatedKey = appInstanceService.rotateSecretKey(id);

        AppInstance appInstance = rotatedKey.appInstance();

        appAuditPublisher.publish(
            AppAuditEvent.APP_SECRET_KEY_ROTATED, appInstance.getAppId(), Map.of(APP_INSTANCE_ID, id));

        return new AppSecretKeyDTO(toAppInstanceDTO(appInstance), rotatedKey.secretKey());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppBindingDTO> getBindings(long id) {
        return appConnectionService.getBindings(id)
            .stream()
            .map(this::toBindingDTO)
            .toList();
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#id) and hasPermission(#id, 'AppInstance', " +
        "'APP_MANAGE')")
    @Transactional(readOnly = true)
    public List<AppBindableConnectionDTO> getBindableConnections(long id, @Nullable String componentName) {
        AppInstance appInstance = appInstanceService.getAppInstance(id);

        List<Connection> bindableConnections = appConnectionService.getBindableConnections(appInstance)
            .stream()
            .filter(connection -> componentName == null || Objects.equals(connection.getComponentName(), componentName))
            .toList();

        Set<Long> visibleConnectionIds = resourceVisibilityResolver.filterVisibleIds(
            CONNECTION, appInstance.getWorkspaceId(),
            bindableConnections.stream()
                .map(connection -> new VisibilityRecord(
                    connection.getId(), connection.getVisibility(), connection.getCreatedBy()))
                .toList());

        Map<String, Optional<Integer>> latestComponentVersions = new HashMap<>();

        return bindableConnections.stream()
            .filter(connection -> visibleConnectionIds.contains(connection.getId()))
            .flatMap(connection -> latestComponentVersions
                .computeIfAbsent(connection.getComponentName(), this::fetchLatestVersion)
                .map(componentVersion -> new AppBindableConnectionDTO(
                    connection.getId(), connection.getName(), connection.getComponentName(),
                    connection.getConnectionVersion(), componentVersion,
                    appConnectionUsability.isUsable(connection.getId(), connection.getCredentialStatus())))
                .stream())
            .toList();
    }

    private void validateDeploymentSettings(
        AppInstance appInstance, long deploymentConnectionId, Map<String, ?> deploymentSettings) {
        Optional<AppDeploymentProvider> appDeploymentProvider = appDeploymentSynchronizer.fetchProvider(
            appInstance.getHostingTarget());

        if (appDeploymentProvider.isEmpty()) {
            return;
        }

        AppDeploymentProvider provider = appDeploymentProvider.get();

        String componentName = provider.getDeploymentConnectionComponentName();

        if (!appConnectionService.isConnectionOfComponent(deploymentConnectionId, componentName)) {
            throw new ConfigurationException(
                "The deployment connection must be a connection of the '%s' component".formatted(componentName),
                AppErrorType.APP_DEPLOYMENT_SETTINGS_INVALID);
        }

        try {
            provider.validateDeploymentSettings(deploymentSettings, appInstance.getEnvironment());
        } catch (AppDeploymentSettingsException appDeploymentSettingsException) {
            throw new ConfigurationException(
                appDeploymentSettingsException.getMessage(), AppErrorType.APP_DEPLOYMENT_SETTINGS_INVALID);
        }
    }

    private static ConfigurationException newAppInstanceNotFoundException(long id) {
        return new ConfigurationException(
            "App instance %s not found".formatted(id), AppErrorType.APP_INSTANCE_NOT_FOUND);
    }

    @SuppressWarnings("unchecked")
    private AppInstanceDTO applyUpdate(
        long id, @Nullable AppHostingTarget hostingTarget, @Nullable String url,
        @Nullable Map<String, ?> configurationMap) {

        AppInstance previousAppInstance = appInstanceService.getAppInstance(id);

        AppInstanceStatusChecks.checkNotPreview(previousAppInstance);

        AppInstanceByteChefRules.checkHostingTargetChange(previousAppInstance, hostingTarget);

        boolean hostingTargetChanged = hostingTarget != null &&
            hostingTarget != previousAppInstance.getHostingTarget();

        if (hostingTargetChanged) {
            appDeploymentService.checkNoDeploymentInProgress(id);
        }

        EditableFields previousFields = EditableFields.of(previousAppInstance);
        Map<String, ?> previousConfiguration = new HashMap<>(previousAppInstance.getConfiguration());

        AppInstance appInstance = appInstanceService.update(id, hostingTarget, url);

        List<String> changedFieldNames = new ArrayList<>(
            previousFields.getChangedFieldNames(EditableFields.of(appInstance)));

        appInstance = synchronizeClient(appInstance, changedFieldNames);

        if (hostingTargetChanged) {
            appInstance = clearDeploymentSettings(appInstance, changedFieldNames);
        }

        if (configurationMap != null) {
            appInstance = appInstanceService.updateConfiguration(id, configurationMap);

            if (!Objects.equals(previousConfiguration, configurationMap)) {
                changedFieldNames.add("configuration");
            }
        }

        if (!changedFieldNames.isEmpty()) {
            appAuditPublisher.publish(
                AppAuditEvent.APP_INSTANCE_UPDATED, appInstance.getAppId(),
                toUpdatedAuditData(changedFieldNames, appInstance));
        }

        return toAppInstanceDTO(appInstance);
    }

    private AppInstance clearDeploymentSettings(AppInstance appInstance, List<String> changedFieldNames) {
        Map<String, ?> deploymentSettings = appInstance.getDeploymentSettings();
        boolean connected = appInstance.getDeploymentConnectionId() != null;

        if (!connected && deploymentSettings.isEmpty()) {
            return appInstance;
        }

        if (connected) {
            changedFieldNames.add("deploymentConnection");
        }

        if (!deploymentSettings.isEmpty()) {
            changedFieldNames.add("deploymentSettings");
        }

        return appInstanceService.updateDeploymentSettings(appInstance.getId(), null, Map.of());
    }

    private String getAppName(AppInstance appInstance) {
        App app = appService.getApp(appInstance.getAppId());

        return app.getName();
    }

    private AppInstance synchronizeClient(AppInstance appInstance, List<String> changedFieldNames) {
        AppUserAuthMode userAuthMode = appInstance.getUserAuthMode();

        if (userAuthMode == AppUserAuthMode.NONE || AppInstanceAccessChecks.isByteChef(appInstance)) {

            return appInstance;
        }

        String registeredClientId = appInstance.getRegisteredClientId();

        if (appInstance.getUrl() == null) {
            if (registeredClientId == null) {
                return appInstance;
            }

            appInstanceClients.deleteClient(registeredClientId);

            return appInstanceService.updateUserAuth(appInstance.getId(), userAuthMode, null);
        }

        if (registeredClientId == null) {
            String clientId = appInstanceClients.registerClient(appInstance, getAppName(appInstance));

            return appInstanceService.updateUserAuth(appInstance.getId(), userAuthMode, clientId);
        }

        if (changedFieldNames.contains("url")) {
            appInstanceClients.updateClient(appInstance, getAppName(appInstance));
        }

        return appInstance;
    }

    private static Map<String, ?> toConfigurationMap(@Nullable Object configuration) {
        return toJsonObjectMap(configuration, "configuration");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> toJsonObjectMap(@Nullable Object value, String label) {
        if (!(value instanceof Map<?, ?> map) ||
            !map.keySet()
                .stream()
                .allMatch(String.class::isInstance)) {

            throw new ConfigurationException(
                "App instance %s must be a JSON object".formatted(label),
                AppErrorType.APP_INSTANCE_CONFIGURATION_INVALID);
        }

        Map<String, ?> jsonObjectMap = (Map<String, ?>) map;

        String serializedConfiguration = JsonUtils.write(jsonObjectMap);

        byte[] serializedBytes = serializedConfiguration.getBytes(StandardCharsets.UTF_8);

        if (serializedBytes.length > MAX_CONFIGURATION_BYTES) {
            throw new ConfigurationException(
                "App instance %s must be at most %d bytes".formatted(label, MAX_CONFIGURATION_BYTES),
                AppErrorType.APP_INSTANCE_CONFIGURATION_TOO_LARGE);
        }

        return jsonObjectMap;
    }

    private static Map<String, Object> toUpdatedAuditData(List<String> changedFieldNames, AppInstance appInstance) {
        Map<String, Object> data = new HashMap<>();

        data.put(APP_INSTANCE_ID, appInstance.getId());
        data.put("changedFields", changedFieldNames);

        if (changedFieldNames.contains("hostingTarget")) {
            data.put("hostingTarget", String.valueOf(appInstance.getHostingTarget()));
        }

        return data;
    }

    private Optional<Integer> fetchLatestVersion(String componentName) {
        return componentDefinitionService.fetchComponentDefinition(componentName, null)
            .map(ComponentDefinition::getVersion);
    }

    private AppInstance lockAppInstance(long id) {
        AppInstance appInstance = appInstanceService.getAppInstance(id);

        appService.lockApp(appInstance.getAppId());
        appInstanceService.lockAppInstance(id);

        return appInstanceService.getAppInstance(id);
    }

    private AppInstanceDTO toAppInstanceDTO(AppInstance appInstance) {
        return AppInstanceDTO.of(appService.getApp(appInstance.getAppId()), appInstance);
    }

    private AppBindingDTO toBindingDTO(AppConnection appConnection) {
        Connection connection = connectionService.getConnection(appConnection.getConnectionId());

        return AppBindingDTO.of(appConnection, connection,
            fetchLatestVersion(connection.getComponentName()).orElse(null));
    }

    /**
     * The values an update may change, copied out of the entity because the service mutates the instance it loads.
     */
    private record EditableFields(@Nullable AppHostingTarget hostingTarget, @Nullable String url) {

        static EditableFields of(AppInstance appInstance) {
            return new EditableFields(appInstance.getHostingTarget(), appInstance.getUrl());
        }

        List<String> getChangedFieldNames(EditableFields updatedFields) {
            List<String> changedFieldNames = new ArrayList<>();

            if (hostingTarget != updatedFields.hostingTarget) {
                changedFieldNames.add("hostingTarget");
            }

            if (!Objects.equals(url, updatedFields.url)) {
                changedFieldNames.add("url");
            }

            return changedFieldNames;
        }
    }
}
