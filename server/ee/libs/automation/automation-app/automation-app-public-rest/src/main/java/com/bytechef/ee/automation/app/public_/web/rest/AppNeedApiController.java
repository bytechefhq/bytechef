/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.facade.AppConfirmedNeedsFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.public_.web.rest.management.AppNeedApi;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConfirmedNeedsModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppMissingNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsConfirmationModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.EnvironmentModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppNeedApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppNeedApiController extends AbstractAppApiController implements AppNeedApi {

    private final AppConfirmedNeedsFacade appConfirmedNeedsFacade;
    private final AppInstanceFacade appInstanceFacade;
    private final EnvironmentService environmentService;

    @SuppressFBWarnings("EI2")
    public AppNeedApiController(
        AppConfirmedNeedsFacade appConfirmedNeedsFacade, AppInstanceFacade appInstanceFacade,
        EnvironmentService environmentService) {

        this.appConfirmedNeedsFacade = appConfirmedNeedsFacade;
        this.appInstanceFacade = appInstanceFacade;
        this.environmentService = environmentService;
    }

    @Override
    public ResponseEntity<AppConfirmedNeedsModel> confirmAppNeeds(
        Long id, AppNeedsConfirmationModel appNeedsConfirmationModel, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(
            AppNeedsModels.toModel(
                appConfirmedNeedsFacade.confirm(
                    id, appNeedsConfirmationModel.getProjectVersion(),
                    AppNeedsModels.toChoices(appNeedsConfirmationModel.getChoices()))));
    }

    @Override
    public ResponseEntity<AppConfirmedNeedsModel> getAppConfirmedNeeds(
        Long id, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(AppNeedsModels.toModel(appConfirmedNeedsFacade.getConfirmedNeeds(id)));
    }

    @Override
    public ResponseEntity<List<AppMissingNeedModel>> getAppMissingNeeds(
        Long id, Integer projectVersion, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(
            appConfirmedNeedsFacade.getMissingNeeds(id, projectVersion)
                .stream()
                .map(AppNeedsModels::toModel)
                .toList());
    }

    private void requireInEnvironment(long appInstanceId, @Nullable EnvironmentModel xEnvironment) {
        Environment environment = AppEnvironmentScope.getEnvironment(environmentService, xEnvironment);

        AppEnvironmentScope.requireInEnvironment(appInstanceFacade, appInstanceId, environment);
    }
}
