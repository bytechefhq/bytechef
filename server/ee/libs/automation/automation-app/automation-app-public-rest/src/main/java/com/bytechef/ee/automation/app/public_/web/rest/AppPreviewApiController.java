/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.facade.AppPreviewFacade;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.public_.web.rest.management.AppPreviewApi;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppInstanceSecretKeyModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppInstanceUserAuthUpdateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPreviewChoicesUpdateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPreviewModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppUserAuthModeModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.EnvironmentModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppPreviewApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppPreviewApiController extends AbstractAppApiController implements AppPreviewApi {

    private final AppPreviewFacade appPreviewFacade;
    private final EnvironmentService environmentService;

    @SuppressFBWarnings("EI2")
    public AppPreviewApiController(AppPreviewFacade appPreviewFacade, EnvironmentService environmentService) {
        this.appPreviewFacade = appPreviewFacade;
        this.environmentService = environmentService;
    }

    @Override
    public ResponseEntity<AppPreviewModel> getAppPreview(Long id, @Nullable EnvironmentModel xEnvironment) {
        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        return ResponseEntity.ok(AppNeedsModels.toModel(appPreviewFacade.getPreview(id)));
    }

    @Override
    public ResponseEntity<AppInstanceSecretKeyModel> rotateAppPreviewSecretKey(
        Long id, @Nullable EnvironmentModel xEnvironment) {

        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        return ResponseEntity.ok(AppManagementModels.toModel(appPreviewFacade.rotateKey(id)));
    }

    @Override
    public ResponseEntity<AppPreviewModel> setAppPreviewChoices(
        Long id, AppPreviewChoicesUpdateModel appPreviewChoicesUpdateModel, @Nullable EnvironmentModel xEnvironment) {

        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        return ResponseEntity.ok(
            AppNeedsModels.toModel(
                appPreviewFacade.setChoices(
                    id,
                    new AppPreviewChoices(
                        AppNeedsModels.toChoices(appPreviewChoicesUpdateModel.getChoices()),
                        appPreviewChoicesUpdateModel.getWorkflowProjectDeploymentId(), false,
                        appPreviewChoicesUpdateModel.getAcceptedNeedsSha256()))));
    }

    @Override
    public ResponseEntity<AppPreviewModel> updateAppPreviewUserAuth(
        Long id, AppInstanceUserAuthUpdateModel appInstanceUserAuthUpdateModel,
        @Nullable EnvironmentModel xEnvironment) {

        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        AppUserAuthModeModel userAuthMode = appInstanceUserAuthUpdateModel.getUserAuthMode();

        return ResponseEntity.ok(
            AppNeedsModels.toModel(
                appPreviewFacade.updateUserAuth(id, AppUserAuthMode.valueOf(userAuthMode.name()))));
    }
}
