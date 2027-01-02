/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.public_.web.rest.management.AppReleaseApi;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDeploymentModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDeploymentProviderModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDeploymentStatusModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppReleaseRecordInputModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppVersionModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.EnvironmentModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.public_.web.rest.AppReleaseApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppReleaseApiController extends AbstractAppApiController implements AppReleaseApi {

    private final AppDeploymentFacade appDeploymentFacade;
    private final AppInstanceFacade appInstanceFacade;
    private final EnvironmentService environmentService;

    @SuppressFBWarnings("EI2")
    public AppReleaseApiController(
        AppDeploymentFacade appDeploymentFacade, AppInstanceFacade appInstanceFacade,
        EnvironmentService environmentService) {

        this.appDeploymentFacade = appDeploymentFacade;
        this.appInstanceFacade = appInstanceFacade;
        this.environmentService = environmentService;
    }

    @Override
    public ResponseEntity<List<AppDeploymentModel>> getAppInstanceReleases(
        Long id, @Nullable EnvironmentModel xEnvironment, @Nullable Integer limit) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(
            appDeploymentFacade.getDeployments(id, resolveLimit(limit))
                .stream()
                .map(AppReleaseApiController::toModel)
                .toList());
    }

    @Override
    public ResponseEntity<AppDeploymentModel> recordAppInstanceRelease(
        Long id, AppReleaseRecordInputModel appReleaseRecordInputModel, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        AppDeploymentDTO appDeployment = appDeploymentFacade.recordDeployment(
            id, appReleaseRecordInputModel.getGitCommitSha(), appReleaseRecordInputModel.getUrl());

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(toModel(appDeployment));
    }

    @Override
    public ResponseEntity<AppDeploymentModel> getAppInstanceRelease(
        Long id, Long releaseId, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(toModel(appDeploymentFacade.getDeployment(id, releaseId)));
    }

    @Override
    public ResponseEntity<AppDeploymentModel> cancelAppInstanceRelease(
        Long id, Long releaseId, @Nullable EnvironmentModel xEnvironment) {

        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(toModel(appDeploymentFacade.cancel(id, releaseId)));
    }

    @Override
    public ResponseEntity<AppDeploymentModel>
        retryAppInstanceRelease(Long id, @Nullable EnvironmentModel xEnvironment) {
        requireInEnvironment(id, xEnvironment);

        return ResponseEntity.ok(toModel(appDeploymentFacade.retry(id)));
    }

    private void requireInEnvironment(long appInstanceId, @Nullable EnvironmentModel xEnvironment) {
        Environment environment = AppEnvironmentScope.getEnvironment(environmentService, xEnvironment);

        AppEnvironmentScope.requireInEnvironment(appInstanceFacade, appInstanceId, environment);
    }

    private static int resolveLimit(@Nullable Integer limit) {
        return limit == null ? AppDeploymentFacade.DEFAULT_LIST_LIMIT : limit;
    }

    private static AppVersionModel toModel(AppVersionDTO appVersion) {
        return new AppVersionModel()
            .id(appVersion.id())
            .appId(appVersion.appId())
            .projectVersion(appVersion.projectVersion())
            .gitRef(appVersion.gitRef())
            .gitCommitSha(appVersion.gitCommitSha())
            .createdBy(appVersion.createdBy())
            .createdDate(AppManagementModels.toOffsetDateTime(appVersion.createdDate()));
    }

    private static AppDeploymentModel toModel(AppDeploymentDTO appDeployment) {
        AppDeploymentProviderType provider = appDeployment.provider();
        AppDeploymentStatus status = appDeployment.status();

        return new AppDeploymentModel()
            .id(appDeployment.id())
            .appInstanceId(appDeployment.appInstanceId())
            .appVersion(toModel(appDeployment.appVersion()))
            .provider(AppDeploymentProviderModel.valueOf(provider.name()))
            .providerDeploymentId(appDeployment.providerDeploymentId())
            .url(appDeployment.url())
            .status(AppDeploymentStatusModel.valueOf(status.name()))
            .errorMessage(appDeployment.errorMessage())
            .current(appDeployment.current())
            .createdBy(appDeployment.createdBy())
            .createdDate(AppManagementModels.toOffsetDateTime(appDeployment.createdDate()))
            .finishedDate(AppManagementModels.toOffsetDateTime(appDeployment.finishedDate()))
            .gitCommitSha(appDeployment.gitCommitSha());
    }
}
