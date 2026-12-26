/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.repository.AppDeploymentRepository;
import com.bytechef.ee.automation.app.repository.AppFavoriteRepository;
import com.bytechef.ee.automation.app.repository.AppInstanceRepository;
import com.bytechef.ee.automation.app.repository.AppInstanceUsageRepository;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.repository.AppVersionRepository;
import com.bytechef.ee.automation.app.repository.AppWorkflowRunRepository;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppService.SourceAcceptance;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(H2DataSourceConfiguration.class)
class AppProjectFacadesH2IntTest {

    private static final long ASSET_FILE_ID = 61L;
    private static final long OTHER_ASSET_FILE_ID = 62L;
    private static final long OTHER_PROJECT_ID = 2L;
    private static final long PORTAL_USER_ID = 1000L;
    private static final long PROJECT_ID = 1L;
    private static final String TENANT_ID = "public";
    private static final long USER_ID = 1L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private AppDeploymentRepository appDeploymentRepository;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppFavoriteRepository appFavoriteRepository;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppInstanceUsageRepository appInstanceUsageRepository;

    @Autowired
    private AppProjectContents appProjectContents;

    @Autowired
    private AppProjectPublisher appProjectPublisher;

    @Autowired
    private AppRemover appRemover;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionRepository appVersionRepository;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private AppWorkflowRunRepository appWorkflowRunRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    private Project project;

    @BeforeEach
    void beforeEach() {
        User user = new User();

        user.setId(USER_ID);

        project = new Project();

        project.setId(PROJECT_ID);
        project.setUuid(UUID.randomUUID());
        project.setWorkspaceId(WORKSPACE_ID);

        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), any())).thenReturn(true);
        when(projectService.getProject(PROJECT_ID)).thenReturn(project);
        when(userService.getCurrentUser()).thenReturn(user);
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(permissionService, projectService, userService);

        appRepository.deleteAll();
    }

    @Test
    void testPublishRestoreAndDeleteOfAProjectWithAnApp() {
        long appId = createApp();

        appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage"));

        publish();

        assertThat(appVersionService.getDeployedAppVersions(List.of(appId))).isEmpty();

        appFacade.updateApp(appId, "Orders", null, null, null);
        appDraftFacade.updateNeeds(appId, connectionNeeds("deleteMessage"));

        publish();

        appProjectContents.restore(PROJECT_ID, 1);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.needs()).isEqualTo(connectionNeeds("sendMessage"));

        appRemover.deleteProjectVersion(PROJECT_ID, 1);

        assertThat(appVersionService.fetchAppVersion(appId, 1)).isEmpty();

        appFacade.deleteApp(appId);

        assertThat(appService.getProjectApps(PROJECT_ID)).isEmpty();

        appFacade.deleteProjectApps(PROJECT_ID);

        assertThat(appService.fetchApp(appId)).isEmpty();
    }

    @Test
    void testPublishRestoreAndDeleteOfAProjectWithoutAnApp() {
        publish();

        appProjectContents.restore(PROJECT_ID, 1);
        appRemover.deleteProjectVersion(PROJECT_ID, 1);
        appFacade.deleteProjectApps(PROJECT_ID);

        assertThat(appRepository.findAll()).isEmpty();
    }

    @Test
    void testImportAndExport() {
        long appId = createApp();

        Map<String, byte[]> files = appProjectContents.export(PROJECT_ID, 1);

        appFacade.deleteApp(appId);
        appProjectContents.importFiles(PROJECT_ID, files);
        appProjectContents.importFiles(PROJECT_ID, files);

        assertThat(appService.getProjectApps(PROJECT_ID)).extracting(App::getName)
            .containsExactly("Portal");
    }

    @Test
    void testExportOfAPublishedAppNeedsItsDraftWhenFilesAreSwitchedOff() {
        AppDTO app = appFacade.createApp(PROJECT_ID, "Requests", null, AppKind.BYTECHEF, null, false);

        long appId = app.id();

        jdbcTemplate.update("UPDATE app SET source_asset_file_id = ? WHERE id = ?", ASSET_FILE_ID, appId);

        assertThat(appProjectContents.export(PROJECT_ID, 2)).isEmpty();

        project.publish(null);

        assertThat(appProjectContents.export(PROJECT_ID, 2)).containsOnlyKeys("apps/Requests/app.json");

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setProjectVersion(1);

        appVersionService.create(appVersion);

        assertThatThrownBy(() -> appProjectContents.export(PROJECT_ID, 2)).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> {
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey());
                assertThat(configurationException).hasMessageContaining("'Requests'");
            });
    }

    @Test
    void testSecondLockOfAProjectIsNotGranted() {
        assertSecondLockIsNotGranted(
            () -> appService.lockProject(PROJECT_ID), () -> appService.lockProject(OTHER_PROJECT_ID));
    }

    @Test
    void testSecondLockOfASourceAssetFileIsNotGranted() {
        for (long assetFileId : List.of(ASSET_FILE_ID, OTHER_ASSET_FILE_ID)) {
            jdbcTemplate.update(
                """
                    INSERT INTO asset_file (
                        id, name, mime_type, size_bytes, file, source, environment, workspace_id, created_date,
                        created_by, last_modified_date, last_modified_by, version)
                    VALUES (
                        ?, ?, 'text/plain', 0, '{}', 0, 0, 1, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)
                    """,
                assetFileId, "file-" + assetFileId);
        }

        try {
            assertSecondLockIsNotGranted(
                () -> appService.lockSourceAssetFile(ASSET_FILE_ID),
                () -> appService.lockSourceAssetFile(OTHER_ASSET_FILE_ID));
        } finally {
            jdbcTemplate.update("DELETE FROM asset_file");
        }
    }

    @Test
    void testAppQueries() {
        long appId = createApp();

        App app = appService.getApp(appId);

        jdbcTemplate.update("UPDATE app SET source_asset_file_id = ? WHERE id = ?", ASSET_FILE_ID, appId);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appService.lockProject(PROJECT_ID);
            appService.lockSourceAssetFile(ASSET_FILE_ID);
            appService.lockApps(List.of(appId));
        });

        assertThat(appRepository.findAll()).hasSize(1);
        assertThat(appRepository.findAllById(List.of(appId))).hasSize(1);
        assertThat(appRepository.findAllByProjectId(PROJECT_ID)).hasSize(1);
        assertThat(appRepository.findAllInDraftByProjectId(PROJECT_ID)).hasSize(1);
        assertThat(appRepository.findAllInDraftByWorkspaceId(WORKSPACE_ID)).hasSize(1);
        assertThat(appRepository.findByProjectIdAndUuid(PROJECT_ID, app.getUuid())).isPresent();
        assertThat(appRepository.findInDraftByProjectIdAndName(PROJECT_ID, "Portal")).isPresent();
        assertThat(appRepository.existsBySourceAssetFileId(ASSET_FILE_ID)).isTrue();

        appRepository.clearSourceAssetFile(ASSET_FILE_ID);

        assertThat(appRepository.existsBySourceAssetFileId(ASSET_FILE_ID)).isFalse();
    }

    @Test
    void testAcceptedSourceQueries() {
        long appId = createApp();
        FileEntry sourceFile = new FileEntry("app.tsx", "base64:///app_sources/app.tsx");
        String firstHash = "a".repeat(64);
        String secondHash = "b".repeat(64);

        appService.acceptSource(appId, sourceFile, firstHash, "revision", SourceAcceptance.UNREVIEWED);

        App app = appService.acceptSource(appId, sourceFile, secondHash, "revision", SourceAcceptance.UNREVIEWED);

        assertThat(app.isSourceUnread()).isTrue();
        assertThat(appService.fetchPreviousAcceptedSourceHash(appId)).contains(firstHash);

        app = appService.acknowledgeSource(appId, secondHash);

        assertThat(app.isSourceUnread()).isFalse();

        app = appService.acceptSource(appId, sourceFile, firstHash, "revision", SourceAcceptance.UNREVIEWED);

        assertThat(app.isSourceUnread()).isTrue();
        assertThat(appService.fetchPreviousAcceptedSourceHash(appId)).isEmpty();
    }

    @Test
    void testInstanceVersionAndDeploymentQueries() {
        long appId = createApp();

        appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage"));

        publish();

        long appInstanceId = insertAppInstance(appId);

        AppVersion appVersion = appVersionService.getProjectAppVersions(PROJECT_ID, 1)
            .getFirst();

        long appVersionId = appVersion.getId();

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersionId);
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.QUEUED);

        appDeploymentService.create(appDeployment);

        Instant now = Instant.now();

        assertThat(appVersionRepository.findAllByProjectIdAndProjectVersion(PROJECT_ID, 1)).hasSize(1);
        assertThat(
            appDeploymentRepository.findUsedAppVersionIds(
                List.of(appVersionId), Set.of(AppDeploymentStatus.QUEUED.ordinal()))).containsExactly(appVersionId);
        List<AppInstance> appInstances = new ArrayList<>();

        appInstances.addAll(appInstanceRepository.findAllById(List.of(appInstanceId)));
        appInstances.addAll(appInstanceRepository.findAllByAppIdOrderById(appId));
        appInstances.addAll(appInstanceRepository.findAllByAppIdInOrderById(List.of(appId)));
        appInstances.addAll(appInstanceRepository.findAllByProjectIdOrderById(PROJECT_ID));
        appInstances.addAll(appInstanceRepository.findAllByProjectDeploymentIdOrderById(
            Objects.requireNonNull(appInstanceService.getAppInstance(appInstanceId)
                .getProjectDeploymentId())));
        appInstances.addAll(
            appInstanceRepository.findAllByWorkspaceIdAndEnvironmentOrderById(
                WORKSPACE_ID, Environment.DEVELOPMENT.ordinal()));
        appInstances.addAll(
            appInstanceRepository.findAllByWorkspaceIdAndEnvironmentOrderById(
                WORKSPACE_ID, Environment.PRODUCTION.ordinal()));
        appInstances.add(appInstanceRepository.findPreviewByAppId(appId)
            .orElseThrow());

        assertThat(appInstances).hasSize(11);
        assertThat(appInstances).allSatisfy(appInstance -> {
            assertThat(appInstance.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            assertThat(appInstance.getProjectUuid()).isNotNull();
            assertThat(appInstance.isInVersion()).isTrue();
            assertThat(appInstance.getEnvironment()).isEqualTo(
                appInstance.isPreview() ? Environment.DEVELOPMENT : Environment.PRODUCTION);
        });
        assertThat(appInstanceRepository.touchSecretKeyLastUsedDate(appInstanceId, now, now)).isEqualTo(1);
        assertThat(appInstanceRepository.touchSecretKeyLastUsedDate(appInstanceId, now, now.minusSeconds(60))).isZero();

        assertThat(appWorkflowRunRepository.deleteByCreatedDateBefore(now)).isZero();
    }

    @Test
    void testLatestDeploymentsQuery() {
        long appId = createApp();

        appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage"));

        publish();

        long appInstanceId = insertAppInstance(appId);
        long secondAppInstanceId = insertAppInstance(appId);
        long appInstanceWithoutDeploymentsId = insertAppInstance(appId);

        AppVersion appVersion = appVersionService.getProjectAppVersions(PROJECT_ID, 1)
            .getFirst();

        long appVersionId = appVersion.getId();

        List<Long> firstIds = new ArrayList<>();

        for (int index = 0; index < 3; index++) {
            firstIds.add(createReadyDeployment(appInstanceId, appVersionId));
        }

        long secondId = createReadyDeployment(secondAppInstanceId, appVersionId);

        assertThat(
            appDeploymentRepository.findLatestByAppInstanceIds(
                List.of(appInstanceId, secondAppInstanceId, appInstanceWithoutDeploymentsId), 2))
                    .extracting(AppDeployment::getId)
                    .containsExactly(secondId, firstIds.get(2), firstIds.get(1));
        assertThat(appDeploymentRepository.findLatestByAppInstanceIds(List.of(appInstanceWithoutDeploymentsId), 2))
            .isEmpty();
    }

    @Test
    void testAWaitingReleaseIsStartedOnceByTwoSweeps() {
        long appId = createApp();

        appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage"));

        publish();

        long appInstanceId = insertAppInstance(appId);

        AppVersion appVersion = appVersionService.getProjectAppVersions(PROJECT_ID, 1)
            .getFirst();

        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.QUEUED);

        long appDeploymentId = appDeploymentService.create(appDeployment)
            .getId();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                assertThat(appDeploymentService.claimQueued(appInstanceId)).get()
                    .extracting(AppDeployment::getId)
                    .isEqualTo(appDeploymentId);

                Future<?> future = executorService.submit(
                    () -> transactionTemplate.executeWithoutResult(
                        status -> appDeploymentService.claimQueued(appInstanceId)));

                assertThat(future).failsWithin(10, TimeUnit.SECONDS)
                    .withThrowableOfType(ExecutionException.class)
                    .withCauseInstanceOf(QueryTimeoutException.class);
            });

            Future<Optional<AppDeployment>> future = executorService.submit(
                () -> transactionTemplate.execute(status -> appDeploymentService.claimQueued(appInstanceId)));

            assertThat(future).succeedsWithin(10, TimeUnit.SECONDS)
                .isEqualTo(Optional.empty());
        }

        assertThat(appDeploymentService.getAppDeployment(appDeploymentId)
            .getStatus()).isEqualTo(AppDeploymentStatus.BUILDING);
    }

    @Test
    void testPortalQueries() {
        jdbcTemplate.update(
            """
                INSERT INTO "user" (
                    id, login, password_hash, activated, created_by, created_date, last_modified_date, uuid)
                VALUES (?, 'portal', 'hash', true, 'system', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
                """,
            PORTAL_USER_ID, UUID.randomUUID());

        long appId = createApp();
        long appInstanceId = insertAppInstance(appId);
        Instant now = Instant.now();

        appFavoriteRepository.insertIfAbsent(PORTAL_USER_ID, appId, now);
        appFavoriteRepository.insertIfAbsent(PORTAL_USER_ID, appId, now);

        assertThat(appFavoriteRepository.findAllByUserIdAndAppIdIn(PORTAL_USER_ID, List.of(appId))).hasSize(1);

        appFavoriteRepository.delete(PORTAL_USER_ID, appId);
        appFavoriteRepository.deleteAllByUserIdAndAppIdIn(PORTAL_USER_ID, List.of(appId));

        assertThat(appFavoriteRepository.findAllByUserIdAndAppIdIn(PORTAL_USER_ID, List.of(appId))).isEmpty();

        appInstanceUsageRepository.touchLastUsedDate(PORTAL_USER_ID, appInstanceId, now, now);
        appInstanceUsageRepository.recordLaunch(PORTAL_USER_ID, appInstanceId, now);

        assertThat(appInstanceUsageRepository.findAllByUserIdAndAppInstanceIdIn(PORTAL_USER_ID, List.of(appInstanceId)))
            .singleElement()
            .satisfies(appInstanceUsage -> assertThat(appInstanceUsage.useCount()).isEqualTo(1));

        appInstanceUsageRepository.deleteAllByUserIdAndAppInstanceIdIn(PORTAL_USER_ID, List.of(appInstanceId));
    }

    private void assertSecondLockIsNotGranted(Runnable lockingRunnable, Runnable otherLockingRunnable) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                lockingRunnable.run();

                Future<?> otherFuture = executorService.submit(
                    () -> transactionTemplate.executeWithoutResult(status -> otherLockingRunnable.run()));

                assertThat(otherFuture).succeedsWithin(10, TimeUnit.SECONDS);

                Future<?> future = executorService.submit(
                    () -> transactionTemplate.executeWithoutResult(status -> lockingRunnable.run()));

                assertThat(future).failsWithin(10, TimeUnit.SECONDS)
                    .withThrowableOfType(ExecutionException.class)
                    .withCauseInstanceOf(QueryTimeoutException.class);
            });

            Future<?> future = executorService.submit(
                () -> transactionTemplate.executeWithoutResult(status -> lockingRunnable.run()));

            assertThat(future).succeedsWithin(10, TimeUnit.SECONDS);
        }
    }

    private static AppNeeds connectionNeeds(String actionName) {
        return new AppNeeds(
            Map.of(), Map.of(),
            Map.of("chat", new ConnectionNeed("slack", 1, List.of(actionName), List.of(), false, List.of())),
            Map.of());
    }

    private long createApp() {
        AppDTO app = appFacade.createApp(PROJECT_ID, "Portal", null, AppKind.STANDALONE, null, false);

        return app.id();
    }

    private long createReadyDeployment(long appInstanceId, long appVersionId) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersionId);
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        return appDeploymentService.create(appDeployment)
            .getId();
    }

    private long insertAppInstance(long appId) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setHostingTarget(AppHostingTarget.VERCEL);
        appInstance.setOwnerUserId(USER_ID);
        appInstance.setProjectDeploymentId(
            AppTestFixture.insertProjectDeployment(jdbcTemplate, PROJECT_ID, Environment.PRODUCTION, "Production"));

        AppInstance createdAppInstance = appInstanceService.create(appInstance);

        return createdAppInstance.getId();
    }

    private void publish() {
        appProjectPublisher.publish(PROJECT_ID, ProjectPublishOptions.DEFAULT);

        project.publish(null);
    }
}
