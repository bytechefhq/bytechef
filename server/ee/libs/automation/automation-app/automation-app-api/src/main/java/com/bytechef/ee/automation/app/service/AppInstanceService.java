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
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppInstanceService {

    /**
     * The re-keyed instance together with its new plaintext secret key, which is shown once and never stored.
     */
    @SuppressFBWarnings("EI")
    record RotatedKey(AppInstance appInstance, String secretKey) {

        @Override
        public String toString() {
            return "RotatedKey[appInstance=" + appInstance + ", secretKey=[REDACTED]]";
        }
    }

    AppInstance create(AppInstance appInstance);

    void delete(long id);

    Optional<AppInstance> fetchAppInstance(long id);

    Optional<AppInstance> fetchAppInstance(long appId, long projectDeploymentId);

    Optional<AppInstance> fetchAppInstanceBySecretKey(@Nullable String secretKey);

    Optional<AppInstance> fetchAppInstanceByUuid(String uuid);

    Optional<AppInstance> fetchPreview(long appId);

    AppInstance getAppInstance(long id);

    List<AppInstance> getAppInstances(long appId);

    List<AppInstance> getAppInstancesByAppIds(Collection<Long> appIds);

    List<AppInstance> getAppInstancesByIds(Collection<Long> ids);

    List<AppInstance> getAppInstancesByDeploymentConnectionId(long deploymentConnectionId);

    List<AppInstance> getProjectAppInstances(long projectId);

    List<AppInstance> getProjectDeploymentAppInstances(long projectDeploymentId);

    List<AppInstance> getWorkspaceAppInstances(long workspaceId, Environment environment);

    void lockAppInstance(long id);

    RotatedKey rotateSecretKey(long id);

    void touchSecretKeyLastUsedDate(long id);

    AppInstance update(long id, @Nullable AppHostingTarget hostingTarget, @Nullable String url);

    AppInstance updateEnabled(long id, boolean enabled);

    AppInstance updateCurrentAppDeployment(long id, long appDeploymentId);

    AppInstance updateConfiguration(long id, Map<String, ?> configuration);

    AppInstance updateDeploymentSettings(
        long id, @Nullable Long deploymentConnectionId, Map<String, ?> deploymentSettings);

    AppInstance updateVisibility(long id, ResourceVisibility visibility);

    AppInstance updateUserAuth(long id, AppUserAuthMode userAuthMode, @Nullable String registeredClientId);

    AppInstance updateWorkflowProjectDeploymentId(long id, @Nullable Long workflowProjectDeploymentId);
}
