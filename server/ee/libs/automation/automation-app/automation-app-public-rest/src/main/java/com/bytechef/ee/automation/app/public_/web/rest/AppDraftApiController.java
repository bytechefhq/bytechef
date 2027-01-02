/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.public_.web.rest.management.AppDraftApi;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppCommitInputModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppCommitModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDraftModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsUpdateModel;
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
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppDraftApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppDraftApiController extends AbstractAppApiController implements AppDraftApi {

    private final AppDraftFacade appDraftFacade;
    private final EnvironmentService environmentService;

    @SuppressFBWarnings("EI2")
    public AppDraftApiController(AppDraftFacade appDraftFacade, EnvironmentService environmentService) {
        this.appDraftFacade = appDraftFacade;
        this.environmentService = environmentService;
    }

    @Override
    public ResponseEntity<AppDraftModel> getAppDraft(Long id, @Nullable EnvironmentModel xEnvironment) {
        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        return ResponseEntity.ok(AppNeedsModels.toModel(appDraftFacade.getDraft(id)));
    }

    @Override
    public ResponseEntity<AppCommitModel> setAppCommit(
        Long id, AppCommitInputModel appCommitInputModel, @Nullable EnvironmentModel xEnvironment) {

        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        return ResponseEntity.ok(
            AppNeedsModels.toModel(
                appDraftFacade.setCommit(
                    id, appCommitInputModel.getGitRef(), appCommitInputModel.getGitCommitSha())));
    }

    @Override
    public ResponseEntity<AppDraftModel> updateAppNeeds(
        Long id, AppNeedsUpdateModel appNeedsUpdateModel, @Nullable EnvironmentModel xEnvironment) {

        AppEnvironmentScope.requireDevelopment(environmentService, xEnvironment);

        NeedsAcceptance needsAcceptance = Boolean.TRUE.equals(appNeedsUpdateModel.getAccept())
            ? NeedsAcceptance.ACCEPT : NeedsAcceptance.LEAVE_UNACCEPTED;

        AppNeedsModel appNeedsModel = appNeedsUpdateModel.getNeeds();

        return ResponseEntity.ok(
            AppNeedsModels.toModel(
                appDraftFacade.updateNeeds(
                    id, AppNeedsModels.toNeeds(appNeedsModel), needsAcceptance,
                    AppNeedsModels.isWithoutAgents(appNeedsModel))));
    }
}
