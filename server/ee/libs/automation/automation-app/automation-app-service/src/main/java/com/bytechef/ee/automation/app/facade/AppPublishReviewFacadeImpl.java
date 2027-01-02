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
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
public class AppPublishReviewFacadeImpl implements AppPublishReviewFacade {

    private final AppPublishReviews appPublishReviews;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AppPublishReviewFacadeImpl(
        AppService appService, AppVersionService appVersionService,
        ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider,
        CallableWorkflowChecker callableWorkflowChecker, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.appPublishReviews = new AppPublishReviews(
            new ByteChefAppDraftFiles(assetFileServiceProvider, assetFileSystemFacadeProvider), callableWorkflowChecker,
            projectWorkflowService);
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.projectService = projectService;
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'WORKFLOW_EDIT')")
    public int countAppsLeavingDraft(long projectId, int projectVersion) {
        Set<Long> versionAppIds = appVersionService.getProjectAppVersions(projectId, projectVersion)
            .stream()
            .map(AppVersion::getAppId)
            .collect(Collectors.toSet());

        long count = appService.getProjectApps(projectId)
            .stream()
            .filter(app -> !versionAppIds.contains(app.getId()))
            .count();

        return Math.toIntExact(count);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkProjectAccess(#projectId) and " +
        "hasPermission(#projectId, 'Project', 'PROJECT_PUBLISH')")
    public List<AppPublishReviewDTO> review(long projectId) {
        Project project = projectService.getProject(projectId);

        return appPublishReviews.review(project, appService.getProjectApps(projectId));
    }
}
