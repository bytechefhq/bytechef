/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Transactional
@ConditionalOnEEVersion
public class AppProjectPublisher {

    private static final int RUNTIME_MAJOR_VERSION = 1;

    private final AppAuditPublisher appAuditPublisher;
    private final AppProjectAccess appProjectAccess;
    private final AppPublishReviews appPublishReviews;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AppProjectPublisher(
        AppAuditPublisher appAuditPublisher, AppFileStorage appFileStorage, AppProjectAccess appProjectAccess,
        AppService appService, AppVersionService appVersionService,
        ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider,
        CallableWorkflowChecker callableWorkflowChecker, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.appPublishReviews = new AppPublishReviews(
            new ByteChefAppDraftFiles(assetFileServiceProvider, assetFileSystemFacadeProvider), callableWorkflowChecker,
            projectWorkflowService);
        this.appAuditPublisher = appAuditPublisher;
        this.appProjectAccess = appProjectAccess;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.projectService = projectService;
    }

    public void publish(long projectId, ProjectPublishOptions options) {
        List<App> apps = lockProjectApps(projectId);

        if (apps.isEmpty()) {
            return;
        }

        Project project = projectService.getProject(projectId);

        List<AppPublishReviewDTO> projectAppPublishReviews = appPublishReviews.review(project, apps);

        checkUnreadSources(project, projectAppPublishReviews, options);
        checkPublishable(projectAppPublishReviews, options);
        acknowledgeSources(projectId, projectAppPublishReviews);

        for (App app : apps) {
            if (app.hasAcceptedContent()) {
                createVersion(app, project.getLastProjectVersion());
            }
        }
    }

    private void acknowledgeSources(long projectId, List<AppPublishReviewDTO> appPublishReviews) {
        for (AppPublishReviewDTO appPublishReview : appPublishReviews) {
            if (appPublishReview.state() != State.SOURCE_UNREAD) {
                continue;
            }

            long appId = appPublishReview.appId();
            String sourceSha256 = Objects.requireNonNull(appPublishReview.sourceSha256());

            appService.acknowledgeSource(appId, sourceSha256);

            appAuditPublisher.publishAfterCommit(
                AppAuditEvent.APP_SOURCE_ACKNOWLEDGED, appId, Map.of("projectId", projectId, "sha256", sourceSha256));
        }
    }

    private static void checkPublishable(
        List<AppPublishReviewDTO> appPublishReviews, ProjectPublishOptions options) {

        Set<String> acknowledgedContentKeys = options.acknowledgedContentKeys();

        List<AppPublishReviewDTO> refusedReviews = appPublishReviews.stream()
            .filter(appPublishReview -> appPublishReview.state() != State.SOURCE_UNREAD)
            .filter(appPublishReview -> appPublishReview.contentKey() != null)
            .filter(appPublishReview -> !acknowledgedContentKeys.contains(appPublishReview.contentKey()))
            .toList();

        String changedAppNames = refusedReviews.stream()
            .filter(appPublishReview -> appPublishReview.state() == State.CHANGED)
            .map(AppProjectPublisher::toQuotedName)
            .collect(Collectors.joining(", "));

        if (!changedAppNames.isEmpty()) {
            throw new ConflictException(
                ("Apps changed since they were accepted: %s. Accept the changes first, or publish with the last " +
                    "accepted version of each app").formatted(changedAppNames),
                AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }

        if (!refusedReviews.isEmpty()) {
            String problems = refusedReviews.stream()
                .map(appPublishReview -> "App '%s': %s".formatted(
                    appPublishReview.name(), appPublishReview.details()))
                .collect(Collectors.joining("; "));

            boolean onlyAgentsMissing = refusedReviews.stream()
                .allMatch(appPublishReview -> appPublishReview.state() == State.AGENT_MISSING);

            throw new ConflictException(
                problems,
                onlyAgentsMissing ? AppErrorType.APP_AGENT_UNAVAILABLE : AppErrorType.APP_WORKFLOW_UNAVAILABLE);
        }
    }

    private void checkUnreadSources(
        Project project, List<AppPublishReviewDTO> appPublishReviews, ProjectPublishOptions options) {

        Set<String> acknowledgedUnreadKeys = options.acknowledgedUnreadKeys();
        List<String> refusedAppNames = new ArrayList<>();
        List<String> unmanagedAppNames = new ArrayList<>();

        for (AppPublishReviewDTO appPublishReview : appPublishReviews) {
            if (appPublishReview.state() != State.SOURCE_UNREAD) {
                continue;
            }

            boolean manageable = appProjectAccess.isAppManageableInDevelopment(appPublishReview.appId());

            if (manageable && acknowledgedUnreadKeys.contains(appPublishReview.contentKey())) {
                continue;
            }

            refusedAppNames.add(toQuotedName(appPublishReview));

            if (!manageable) {
                unmanagedAppNames.add(toQuotedName(appPublishReview));
            }
        }

        if (refusedAppNames.isEmpty()) {
            return;
        }

        if (!appProjectAccess.isProjectAccessible(project)) {
            refusedAppNames = List.of(AppProjectAccess.INACCESSIBLE_APP);
            unmanagedAppNames = List.of(AppProjectAccess.INACCESSIBLE_APP);
        }

        throw new ConflictException(
            "Nobody has read the accepted source of these apps yet: %s. %s".formatted(
                String.join(", ", refusedAppNames), AppPublishReviews.getUnreadHint(unmanagedAppNames)),
            AppErrorType.APP_SOURCE_UNREAD);
    }

    private void createVersion(App app, int projectVersion) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(app.getId());
        appVersion.setGitCommitSha(app.getAcceptedGitCommitSha());
        appVersion.setGitRef(app.getAcceptedGitRef());
        appVersion.setNeeds(Objects.requireNonNull(app.getAcceptedNeeds()));
        appVersion.setProjectVersion(projectVersion);

        if (app.getKind() == AppKind.BYTECHEF) {
            ByteChefAppSourceContent content = byteChefAppSourceFiles.read(
                app.getId(), Objects.requireNonNull(app.getAcceptedSourceFile()), app.getAcceptedSourceHash(),
                "The accepted source of app '%s', which has to be accepted again,".formatted(app.getName()));

            appVersion.setRuntimeMajorVersion(RUNTIME_MAJOR_VERSION);
            appVersion.setSourceFile(byteChefAppSourceFiles.store(app.getId(), content));
            appVersion.setSourceHash(content.getSha256());
        }

        appVersionService.create(appVersion);
    }

    private static String toQuotedName(AppPublishReviewDTO appPublishReview) {
        return "'" + appPublishReview.name() + "'";
    }

    private List<App> lockProjectApps(long projectId) {
        List<App> projectApps = appService.getProjectApps(projectId);

        if (projectApps.isEmpty()) {
            return List.of();
        }

        appService.lockProject(projectId);

        List<Long> appIds = appService.getProjectApps(projectId)
            .stream()
            .map(App::getId)
            .toList();

        appService.lockApps(appIds);

        return appService.getProjectApps(projectId);
    }

}
