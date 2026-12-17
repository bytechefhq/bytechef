/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppBindableConnectionDTO;
import com.bytechef.ee.automation.app.dto.AppBindingDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppInstancePromotionDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The gated management surface for app instances: their fields, status, secret key and connection bindings. Every
 * method carries its own {@code @PreAuthorize} on the implementation, except {@link #requireAppInstanceInEnvironment}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppInstanceFacade {

    /**
     * Creates an instance of the app in the given workspace and environment, owned by the caller, and returns it with
     * its plaintext secret key. A {@code null} sign-in mode means {@link AppUserAuthMode#REQUIRED} when the
     * authorization server is on and {@link AppUserAuthMode#NONE} when it is not; any mode but
     * {@link AppUserAuthMode#NONE} needs the authorization server.
     */
    AppSecretKeyDTO createAppInstance(
        long appId, long workspaceId, Environment environment, String name, AppHostingTarget hostingTarget,
        ResourceVisibility visibility, @Nullable AppUserAuthMode userAuthMode);

    void deleteAppInstance(long id);

    /**
     * Fails the instance's open promotion and reverts the widenings it applied; a widening that was edited since stays
     * and is listed as skipped. Does nothing when the instance has no open promotion or the promotion module is not
     * installed. Needs {@code APP_MANAGE}.
     */
    void dropPendingPromotion(long appInstanceId);

    /**
     * Hides a failed promotion from {@link #getPendingPromotion}. Needs {@code APP_MANAGE}.
     *
     * @throws com.bytechef.exception.ConfigurationException with {@code APP_PROMOTION_TARGET_INVALID} when the
     *                                                       promotion does not exist or belongs to another instance,
     *                                                       and with {@code APP_OPERATION_NOT_ALLOWED} when it is not
     *                                                       failed
     */
    void dismissPromotion(long appInstanceId, long promotionId);

    AppInstanceDTO getAppInstance(long id);

    /**
     * The instances the workspace hosts in the environment of apps owned by other workspaces, limited to those the
     * caller may see.
     */
    List<AppInstanceDTO> getHostedAppInstances(long workspaceId, Environment environment);

    /**
     * The other instances of the instance's lineage, its promotion counterparts in other environments, limited to those
     * the caller may see.
     */
    List<AppInstanceDTO> getLinkedAppInstances(long appInstanceId);

    /**
     * The instances a promotion from the source could be linked to: the app's instances in the environment and in the
     * source instance's workspace that are not terminated, whose lineage no other instance shares, limited to those the
     * caller may see.
     */
    List<AppInstanceDTO> getPromotionTargets(long sourceAppInstanceId, Environment targetEnvironment);

    /**
     * Makes the target the promotion counterpart of the source by moving it into the source's lineage. Needs
     * {@code APP_MANAGE} on both.
     *
     * @throws com.bytechef.exception.ConfigurationException with {@code APP_PROMOTION_TARGET_INVALID} when the target
     *                                                       is of another app, in the source's environment, in another
     *                                                       workspace, terminated or already linked to another
     *                                                       instance, or the source already has a counterpart in the
     *                                                       target's environment
     */
    AppInstanceDTO linkPromotionTarget(long sourceAppInstanceId, long targetAppInstanceId);

    /**
     * The instance's newest promotion that completed. Needs {@code APP_VIEW}.
     */
    Optional<AppInstancePromotionDTO> getLatestCompletedPromotion(long appInstanceId);

    /**
     * The instance's latest promotion that is open, or failed and not dismissed. Needs {@code APP_VIEW}.
     */
    Optional<AppInstancePromotionDTO> getPendingPromotion(long appInstanceId);

    /**
     * Throws {@code APP_INSTANCE_NOT_FOUND} when the instance does not exist, lives in another environment or is one
     * the caller may not view ({@code APP_VIEW} on the instance). It carries no {@code @PreAuthorize} so that these
     * three cases answer alike instead of one of them answering access denied; callers pass the id only to guarded
     * calls, which still refuse a caller who may view the instance but not manage it.
     */
    void requireAppInstanceInEnvironment(long id, Environment environment);

    /**
     * Updates an instance. Every argument except {@code id} is optional: {@code null} keeps the stored value. An empty
     * url clears it. Visibility is set through {@code AppSharingFacade}.
     */
    AppInstanceDTO updateAppInstance(
        long id, @Nullable String name, @Nullable AppHostingTarget hostingTarget, @Nullable String url);

    /**
     * Updates an instance's fields and, when {@code configuration} is not {@code null}, replaces its configuration, in
     * one transaction: a refused field leaves the configuration as it was. The configuration must be a JSON object of
     * at most 64 KB when serialized, and is checked before anything is written.
     */
    AppInstanceDTO updateAppInstance(
        long id, @Nullable String name, @Nullable AppHostingTarget hostingTarget, @Nullable String url,
        @Nullable Object configuration);

    /**
     * Replaces the instance's configuration. It must be a JSON object of at most 64 KB when serialized.
     */
    AppInstanceDTO updateAppInstanceConfiguration(long id, Object configuration);

    /**
     * Changes the status. {@link AppInstanceStatus#TERMINATED} is final: it removes the instance's bindings and keeps
     * its row.
     */
    AppInstanceDTO updateAppInstanceStatus(long id, AppInstanceStatus status);

    /**
     * Sets the connection and the settings the instance's deployment provider uses. The connection must be one
     * {@link #bindConnection} would accept, and the provider must accept the settings. A {@code null} connection with
     * {@code null} or empty settings clears both; a {@code null} connection with settings is refused.
     */
    AppInstanceDTO updateAppInstanceDeploymentSettings(
        long id, @Nullable Long deploymentConnectionId, @Nullable Map<String, ?> deploymentSettings);

    /**
     * Sets the sign-in mode. A mode that signs users in registers the instance's OAuth2 client once the instance has a
     * url; {@link AppUserAuthMode#NONE} deletes the client and revokes its tokens.
     */
    AppInstanceDTO updateAppInstanceUserAuth(long id, AppUserAuthMode userAuthMode);

    AppSecretKeyDTO rotateSecretKey(long id);

    /**
     * Gives the instance a fresh lineage of its own, ending its link to its promotion counterparts.
     */
    AppInstanceDTO unlinkPromotionTarget(long targetAppInstanceId);

    List<AppBindingDTO> getBindings(long id);

    /**
     * The connections {@link #bindConnection} would accept for the instance, optionally of one component.
     * {@code usable} marks those with valid credentials the caller may use.
     */
    List<AppBindableConnectionDTO> getBindableConnections(long id, @Nullable String componentName);

    AppBindingDTO bindConnection(
        long id, String bindingKey, long connectionId, List<String> actionNames, List<String> toolNames,
        boolean proxyEnabled, List<String> proxyAllowedMethods);

    void unbindConnection(long id, String bindingKey);
}
