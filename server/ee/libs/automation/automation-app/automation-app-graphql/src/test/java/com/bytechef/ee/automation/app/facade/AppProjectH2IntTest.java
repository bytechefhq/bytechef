/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.repository.AppDeploymentRepository;
import com.bytechef.ee.automation.app.repository.AppInstanceRepository;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.repository.AppVersionRepository;
import com.bytechef.ee.automation.app.repository.AppWorkflowRunRepository;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(H2DataSourceConfiguration.class)
class AppProjectH2IntTest extends AbstractAppProjectIntTest {

    @Autowired
    private AppDeploymentRepository appDeploymentRepository;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppVersionRepository appVersionRepository;

    @Autowired
    private AppWorkflowRunRepository appWorkflowRunRepository;

    @AfterEach
    @Override
    void afterEachTest() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");

        jdbcTemplate.batchUpdate(
            "TRUNCATE TABLE app",
            "TRUNCATE TABLE app_deployment",
            "TRUNCATE TABLE app_instance",
            "TRUNCATE TABLE app_version",
            "TRUNCATE TABLE asset_file",
            "TRUNCATE TABLE project",
            "TRUNCATE TABLE project_deployment",
            "TRUNCATE TABLE project_version",
            "TRUNCATE TABLE project_workflow",
            "TRUNCATE TABLE workspace");

        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    @Test
    void testProjectWithAnApp() {
        long appId = createAcceptedStandaloneApp("Portal");

        appDraftFacade.setCommit(appId, "main", FIRST_COMMIT);

        publishProject();

        appFacade.updateApp(appId, "Orders", null, null, null);
        appDraftFacade.updateNeeds(appId, connectionNeeds("deleteMessage"));

        publishProject();

        projectFacade.restoreProjectVersion(projectId, 1);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.needs()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(appDraft.accepted()).isTrue();

        projectFacade.deleteProjectVersion(projectId, 1);

        assertThat(appVersionService.fetchAppVersion(appId, 1)).isEmpty();
        assertThat(getAppVersion(appId, 2)
            .getNeeds()).isEqualTo(connectionNeeds("deleteMessage"));

        appFacade.deleteApp(appId);

        assertThat(appService.getProjectApps(projectId)).isEmpty();

        projectFacade.deleteProject(projectId);

        assertThat(appService.fetchApp(appId)).isEmpty();
        assertThat(projectService.fetchProject("Billing", workspaceId)).isEmpty();
    }

    @Test
    void testProjectWithoutAnApp() {
        publishProject();
        publishProject();

        projectFacade.restoreProjectVersion(projectId, 1);
        projectFacade.deleteProjectVersion(projectId, 1);
        projectFacade.deleteProject(projectId);

        assertThat(projectService.fetchProject("Billing", workspaceId)).isEmpty();
    }

    @Test
    void testADeployedProjectThatHasOnlyAppsIsListed() {
        long appId = createAcceptedStandaloneApp("Portal");
        long otherProjectId = createProject("Not deployed");

        publishProject();
        insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        assertThat(projectService.getProjects(false, null, true, null, null, workspaceId)).extracting(Project::getId)
            .containsExactly(projectId);
        assertThat(projectService.getProjects(false, null, false, null, null, workspaceId)).extracting(Project::getId)
            .containsExactly(otherProjectId);
    }

    @Test
    void testADeployedProjectWithAnAppAndOnlyApiEndpointsIsListed() {
        long appId = createAcceptedStandaloneApp("Portal");
        long otherProjectId = createProject("Only endpoints");

        for (long workflowProjectId : List.of(projectId, otherProjectId)) {
            projectWorkflowFacade.addWorkflow(
                workflowProjectId,
                """
                    {"label": "Endpoint", "tasks": [], "triggers": [
                        {"name": "trigger_1", "type": "apiPlatform/v1/newApiRequest"}]}""");
        }

        publishProject();
        insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.VERCEL);

        assertThat(projectService.getProjects(false, null, true, null, null, workspaceId)).extracting(Project::getId)
            .containsExactly(projectId);
        assertThat(projectService.getProjects(false, null, null, null, null, null)).extracting(Project::getId)
            .containsExactly(projectId);
    }

    @Test
    void testAppRepositoryQueries() {
        long appId = createAcceptedStandaloneApp("Portal");
        String uuid = getUuid(appId);

        jdbcTemplate.update("UPDATE app SET source_asset_file_id = 61 WHERE id = ?", appId);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appRepository.lockProject(projectId);
            appRepository.lockSourceAssetFile(61);

            assertThat(appRepository.lockApp(appId)).contains(appId);
        });

        assertThat(appRepository.findAll()).extracting(App::getId)
            .containsExactly(appId);
        assertThat(appRepository.findAllById(List.of(appId))).hasSize(1);
        assertThat(appRepository.findAllByProjectId(projectId)).hasSize(1);
        assertThat(appRepository.findAllInDraftByProjectId(projectId)).hasSize(1);
        assertThat(appRepository.findAllInDraftByWorkspaceId(workspaceId)).hasSize(1);
        assertThat(appRepository.findByProjectIdAndUuid(projectId, uuid)).isPresent();
        assertThat(appRepository.findInDraftByProjectIdAndName(projectId, "Portal")).isPresent();
        assertThat(appRepository.existsBySourceAssetFileId(61)).isTrue();

        appRepository.clearSourceAssetFile(61);

        assertThat(appRepository.existsBySourceAssetFileId(61)).isFalse();
    }

    @Test
    void testFindProjectIdsOfAWorkspace() {
        createAcceptedStandaloneApp("Portal");

        long firstProjectId = projectId;
        long firstWorkspaceId = workspaceId;

        workspaceId = createWorkspace();
        projectId = createProject("Support");

        createAcceptedStandaloneApp("Desk");

        assertThat(appRepository.findProjectIds(firstWorkspaceId)).containsExactly(firstProjectId);
        assertThat(appRepository.findProjectIds(workspaceId)).containsExactly(projectId);
        assertThat(appRepository.findProjectIds(null)).containsExactlyInAnyOrder(firstProjectId, projectId);
    }

    @Test
    void testInstanceVersionAndDeploymentQueries() {
        long appId = createAcceptedStandaloneApp("Portal");

        publishProject();

        long appInstanceId = insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.VERCEL);
        long appVersionId = getAppVersion(appId, 1).getId();

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersionId);
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        appDeploymentService.create(appDeployment);

        Instant now = Instant.now();

        assertThat(appVersionRepository.findAllByProjectIdAndProjectVersion(projectId, 1)).hasSize(1);
        assertThat(
            appDeploymentRepository.findUsedAppVersionIds(
                List.of(appVersionId), Set.of(AppDeploymentStatus.READY.ordinal()))).containsExactly(appVersionId);
        assertThat(appInstanceRepository.findAllByAppIdInOrderById(List.of(appId))).extracting(AppInstance::getId)
            .hasSize(2)
            .isSorted()
            .contains(appInstanceId);
        assertThat(appInstanceRepository.touchSecretKeyLastUsedDate(appInstanceId, now, now)).isEqualTo(1);
        assertThat(appInstanceRepository.touchSecretKeyLastUsedDate(appInstanceId, now, now.minusSeconds(60))).isZero();
        assertThat(appWorkflowRunRepository.deleteByCreatedDateBefore(now)).isZero();
    }
}
