/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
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
public class AppPreviewFacadeImpl implements AppPreviewFacade {

    private static final String APP_INSTANCE_ID = "appInstanceId";

    private final AppAuditPublisher appAuditPublisher;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppPreviews appPreviews;
    private final AppService appService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectOwnershipService projectOwnershipService;

    @SuppressFBWarnings("EI")
    public AppPreviewFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppInstanceClients appInstanceClients,
        AppInstanceService appInstanceService, AppNeedFillings appNeedFillings, AppPreviews appPreviews,
        AppService appService, ProjectDeploymentService projectDeploymentService,
        ProjectOwnershipService projectOwnershipService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appPreviews = appPreviews;
        this.appService = appService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectOwnershipService = projectOwnershipService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppPreviewDTO getPreview(long appId) {
        App app = lockAppInDraft(appId);

        return toAppPreviewDTO(app, appPreviews.getPreview(app));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppSecretKeyDTO rotateKey(long appId) {
        App app = lockAppInDraft(appId);

        if (app.getStatus() != AppStatus.DRAFT && app.getStatus() != AppStatus.ACTIVE) {
            throw new ConfigurationException("App %s is suspended".formatted(appId), AppErrorType.APP_DISABLED);
        }

        AppInstance preview = appPreviews.getPreview(app);

        AppInstanceByteChefRules.checkNotByteChef(preview, "a secret key");

        AppInstanceService.RotatedKey rotatedKey = appInstanceService.rotateSecretKey(preview.getId());

        AppInstance appInstance = registerClient(app, rotatedKey.appInstance());

        appAuditPublisher.publish(
            AppAuditEvent.APP_SECRET_KEY_ROTATED, appId, Map.of(APP_INSTANCE_ID, appInstance.getId()));

        return new AppSecretKeyDTO(AppInstanceDTO.of(app, appInstance), rotatedKey.secretKey());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppPreviewDTO setChoices(
        long appId, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId) {

        return savePreviewChoices(appId, new AppPreviewChoices(choices, workflowProjectDeploymentId, false, null));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppPreviewDTO setChoices(long appId, AppPreviewChoices previewChoices) {
        return savePreviewChoices(appId, previewChoices);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#appId) and hasResourceScopeInEnvironment(#appId, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppPreviewDTO updateUserAuth(long appId, AppUserAuthMode userAuthMode) {
        App app = lockAppInDraft(appId);

        AppInstance preview = appPreviews.getPreview(app);

        AppInstanceByteChefRules.checkUserAuthMode(preview, userAuthMode);

        AppUserAuthMode previousUserAuthMode = preview.getUserAuthMode();

        if (previousUserAuthMode == userAuthMode) {
            return toAppPreviewDTO(app, preview);
        }

        appInstanceClients.checkAvailable(userAuthMode);

        String registeredClientId = preview.getRegisteredClientId();

        if (userAuthMode == AppUserAuthMode.NONE && registeredClientId != null) {
            appInstanceClients.deleteClient(registeredClientId);

            registeredClientId = null;
        }

        AppInstance updatedPreview = registerClient(
            app, appInstanceService.updateUserAuth(preview.getId(), userAuthMode, registeredClientId));

        appAuditPublisher.publish(
            AppAuditEvent.APP_USER_AUTH_CHANGED, appId,
            Map.of(
                APP_INSTANCE_ID, updatedPreview.getId(), "userAuthMode", userAuthMode.name(), "previousUserAuthMode",
                previousUserAuthMode.name()));

        return toAppPreviewDTO(app, updatedPreview);
    }

    private static void checkNeedsUnchanged(
        App app, AppNeeds acceptedNeeds, @Nullable String acceptedNeedsSha256) {

        if (acceptedNeedsSha256 != null &&
            !AppHashes.isEqual(AppNeedRules.hash(acceptedNeeds), acceptedNeedsSha256)) {

            throw new ConfigurationException(
                "The needs of app %s changed since they were shown, so no choice was saved".formatted(app.getId()),
                AppErrorType.APP_NEEDS_CHANGED);
        }
    }

    private void checkWorkflowProjectDeployment(App app, long workflowProjectDeploymentId) {
        Optional<ProjectDeployment> projectDeployment = projectDeploymentService
            .fetchProjectDeployment(workflowProjectDeploymentId)
            .filter(curProjectDeployment -> Objects.equals(curProjectDeployment.getProjectId(), app.getProjectId()))
            .filter(curProjectDeployment -> curProjectDeployment.getEnvironment() == Environment.DEVELOPMENT);

        if (projectDeployment.isEmpty() || isFeatureOwned(workflowProjectDeploymentId)) {
            throw new ConfigurationException(
                "Project deployment %s is not a Development deployment of the app's project".formatted(
                    workflowProjectDeploymentId),
                AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
        }
    }

    private static AppNeeds getAcceptedNeeds(App app) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        return acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds;
    }

    private boolean isFeatureOwned(long projectDeploymentId) {
        for (ProjectDeploymentOwner projectDeploymentOwner : ProjectDeploymentOwner.values()) {
            Set<Long> ownedProjectDeploymentIds = projectOwnershipService.getOwnedProjectDeploymentIds(
                List.of(projectDeploymentId), projectDeploymentOwner);

            if (!ownedProjectDeploymentIds.isEmpty()) {
                return true;
            }
        }

        return false;
    }

    private App lockAppInDraft(long appId) {
        appService.lockApp(appId);

        App app = appService.getApp(appId);

        AppDraftChecks.checkInDraft(app);

        return app;
    }

    private AppInstance registerClient(App app, AppInstance preview) {
        if (preview.getUserAuthMode() == AppUserAuthMode.NONE || preview.getRegisteredClientId() != null ||
            AppInstanceAccessChecks.isByteChef(preview) || !appInstanceClients.isAvailable()) {

            return preview;
        }

        String clientId = appInstanceClients.registerClient(preview, app.getName());

        return appInstanceService.updateUserAuth(preview.getId(), preview.getUserAuthMode(), clientId);
    }

    private AppPreviewDTO savePreviewChoices(long appId, AppPreviewChoices previewChoices) {
        App app = lockAppInDraft(appId);

        AppNeeds acceptedNeeds = getAcceptedNeeds(app);

        checkNeedsUnchanged(app, acceptedNeeds, previewChoices.acceptedNeedsSha256());

        AppInstance preview = appPreviews.getPreview(app);

        appInstanceService.lockAppInstance(preview.getId());

        Long workflowProjectDeploymentId = previewChoices.workflowProjectDeploymentKept()
            ? preview.getWorkflowProjectDeploymentId() : previewChoices.workflowProjectDeploymentId();

        if (workflowProjectDeploymentId != null && !previewChoices.workflowProjectDeploymentKept()) {
            checkWorkflowProjectDeployment(app, workflowProjectDeploymentId);
        }

        appNeedFillings.fill(app, preview, acceptedNeeds, previewChoices.needChoices(), false);

        AppInstance updatedPreview = appInstanceService.updateWorkflowProjectDeploymentId(
            preview.getId(), workflowProjectDeploymentId);

        appAuditPublisher.publish(
            AppAuditEvent.APP_PREVIEW_CHOICES_SET, appId, Map.of(APP_INSTANCE_ID, updatedPreview.getId()));

        return toAppPreviewDTO(app, updatedPreview);
    }

    private AppPreviewDTO toAppPreviewDTO(App app, AppInstance preview) {
        AppNeeds acceptedNeeds = getAcceptedNeeds(app);

        return new AppPreviewDTO(
            AppInstanceDTO.of(app, preview), preview.getWorkflowProjectDeploymentId(),
            appNeedFillings.getConfirmedNeedsDTO(preview, List.of(acceptedNeeds)),
            appNeedFillings.getMissingNeeds(preview, acceptedNeeds));
    }
}
