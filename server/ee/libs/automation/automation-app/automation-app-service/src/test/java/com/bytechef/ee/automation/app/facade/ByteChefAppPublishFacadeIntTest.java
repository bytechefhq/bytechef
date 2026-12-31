/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(
    classes = {
        AppIntTestConfiguration.class, ByteChefAppPublishFacadeIntTest.AssetFileConfiguration.class
    },
    properties = {
        "bytechef.asset-file.enabled=true", "bytechef.public-url=https://bytechef.example.com"
    })
@ExtendWith(OutputCaptureExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
class ByteChefAppPublishFacadeIntTest {

    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    private static final String TENANT_ID = "public";
    private static final long USER_ID = 1L;
    private static final long PROJECT_ID = 1L;
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @MockitoSpyBean
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @MockitoSpyBean
    private AppFileStorage appFileStorage;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppProjectPublisher appProjectPublisher;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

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

    @Autowired
    private WorkspaceFacade workspaceFacade;

    private volatile long appId;
    private volatile long appInstanceId;
    private volatile long assetFileId;
    private volatile Project project;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxFileSizeBytes(-1);
        assetFile.setMaxVersionsPerFile(10);
        assetFile.setPerWorkspaceTotalBytes(-1);

        setMaxFileSizeBytes(AppIntTestConfiguration.MAX_DATA_TABLE_FILE_SIZE_BYTES);

        jdbcTemplate.update("DELETE FROM workspace");
        jdbcTemplate.update("INSERT INTO workspace (id, name) VALUES (?, ?)", WORKSPACE_ID, "first");

        User user = new User();

        user.setActivated(true);
        user.setId(USER_ID);
        user.setLogin("viewer");

        Workspace workspace = new Workspace();

        workspace.setId(WORKSPACE_ID);

        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), any())).thenReturn(true);
        when(permissionService.hasResourceScope(anyLong(), eq("AppInstance"), eq("APP_MANAGE"))).thenReturn(true);
        when(permissionService.hasResourceScopeInEnvironment(anyLong(), eq("App"), eq("APP_MANAGE"), any()))
            .thenReturn(true);
        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenReturn(List.of(workspace));

        appId = createApp("requests-app");
        appInstanceId = insertAppInstance(appId, Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);
        assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        accept(sha256(SOURCE));

        project = new Project();

        project.setId(PROJECT_ID);
        project.setUuid(UUID.randomUUID());
        project.setWorkspaceId(WORKSPACE_ID);

        when(projectService.getProject(PROJECT_ID)).thenReturn(project);

        Mockito.clearInvocations(appAuditPublisher, appFileStorage);
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(
            appAuditPublisher, appDeploymentService, appFileStorage, permissionService, projectService, userService,
            workspaceFacade);

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");
    }

    @Test
    void testPublishedSourceSurvivesDraftEdit() {
        User owner = new User();

        owner.setFirstName("Marko");
        owner.setLastName("Horvat");

        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(owner));

        publish();

        updateFile("changed");

        assertThat(getPublishedSource(appInstanceId)).isEqualTo(
            new ByteChefAppSourceDTO(
                SOURCE, sha256(SOURCE), "requests-app", Environment.DEVELOPMENT, "Marko Horvat",
                "https://bytechef.example.com", AppIntTestConfiguration.MAX_DATA_TABLE_FILE_SIZE_BYTES, false));

        accept(sha256("changed"));

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);

        assetFileFacade.delete(assetFileId);

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testPublishedSourceGivesZeroWhenFilesAreOff() {
        publish();

        setMaxFileSizeBytes(0);

        ByteChefAppSourceDTO byteChefAppSourceDTO = getPublishedSource(appInstanceId);

        assertThat(byteChefAppSourceDTO.maxFileSizeBytes()).isZero();
    }

    @Test
    void testPublishedSourceAndTheIconOfTheInstanceFollowTheIconWithoutAPublish() {
        when(permissionService.hasResourceScope(anyLong(), eq("AppInstance"), eq("APP_USE"))).thenReturn(true);

        publish();

        assertThat(getPublishedSource(appInstanceId).hasIcon()).isFalse();
        assertThat(appFacade.getAppInstanceIcon(appInstanceId)).isEmpty();

        appFacade.updateAppIcon(appId, new ByteArrayInputStream(PNG));

        assertThat(getPublishedSource(appInstanceId).hasIcon()).isTrue();
        assertThat(appFacade.getAppInstanceIcon(appInstanceId)).hasValueSatisfying(
            appIconDTO -> {
                assertThat(appIconDTO.content()).isEqualTo(PNG);
                assertThat(appIconDTO.contentType()).isEqualTo("image/png");
            });

        appInstanceService.updateEnabled(appInstanceId, false);

        assertErrorType(() -> appFacade.getAppInstanceIcon(appInstanceId), AppErrorType.APP_DISABLED);

        appInstanceService.updateEnabled(appInstanceId, true);

        appFacade.deleteAppIcon(appId);

        assertThat(getPublishedSource(appInstanceId).hasIcon()).isFalse();
        assertThat(appFacade.getAppInstanceIcon(appInstanceId)).isEmpty();
    }

    @Test
    void testPublishedSourceOfASuspendedInstanceOrAppRefused() {
        publish();

        appInstanceService.updateEnabled(appInstanceId, false);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.APP_DISABLED);

        appInstanceService.updateEnabled(appInstanceId, true);

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);

        appService.updateStatus(appId, AppStatus.SUSPENDED);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.APP_DISABLED);
    }

    @Test
    void testPublishedSourceBeforeAPublishRefused() {
        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @Test
    void testPublishedSourceOfAVersionWithoutSourceRefused() {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setProjectVersion(1);

        appVersion = appVersionService.create(appVersion);

        createReadyAppDeployment(appInstanceId, appVersion);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @Test
    void testPublishedSourceReadsTheVersionTheDeploymentRuns() {
        AppDeployment appDeployment = publish();

        moveDeployment(appInstanceId, AppTestFixture.INSTANCE_PROJECT_VERSION);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_NOT_PUBLISHED);

        AppVersion appVersion = appVersionService.getAppVersion(appDeployment.getAppVersionId());

        moveDeployment(appInstanceId, appVersion.getProjectVersion());

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testPublishedSourceWhoseFileIsMissingRefused(CapturedOutput capturedOutput) {
        publish();

        doThrow(new FileStorageException("secret-location")).when(appFileStorage)
            .readSource(any());

        ConfigurationException configurationException = getConfigurationException(
            () -> getPublishedSource(appInstanceId));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey());
        assertThat(configurationException.getMessage()).doesNotContain("secret-location");
        assertThat(capturedOutput.getOut()).doesNotContain("secret-location");
    }

    @Test
    void testPublishedSourceThatDoesNotMatchItsHashRefused() {
        publish();

        doReturn("tampered".getBytes(StandardCharsets.UTF_8)).when(appFileStorage)
            .readSource(any());

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_CHANGED);
    }

    @Test
    void testPublishedSourceWithoutAStoredHashRefused() {
        publish();

        clearSourceHashes();

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_CHANGED);
    }

    @Test
    void testPublishedSourceOfADevelopmentInstanceNeedsAppManage() {
        AppDeployment appDeployment = publish();

        long productionAppInstanceId = insertAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        createReadyAppDeployment(
            productionAppInstanceId, appVersionService.getAppVersion(appDeployment.getAppVersionId()));

        when(permissionService.hasResourceScope(anyLong(), eq("AppInstance"), eq("APP_MANAGE"))).thenReturn(false);

        assertThatThrownBy(() -> getPublishedSource(appInstanceId))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Access denied");
        assertThat(getPublishedSource(productionAppInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testPublishedSourceOfAnUnknownInstanceOrAnotherHostingTargetDenied() {
        long selfHostedAppId = createApp("self-hosted-app");
        long selfHostedAppInstanceId = insertAppInstance(
            selfHostedAppId, Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED);

        for (long deniedAppInstanceId : List.of(selfHostedAppInstanceId, 987654321L)) {
            assertThatThrownBy(() -> getPublishedSource(deniedAppInstanceId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Access denied");
        }
    }

    @Test
    void testDeleteProjectAppsDeletesASourceAcceptedWhileItWaited() throws Exception {
        updateFile("second");

        switchOffApps();

        runWhileLocked(() -> accept(sha256("second")), () -> appFacade.deleteProjectApps(PROJECT_ID));

        assertThat(appRepository.existsById(appId)).isFalse();

        verify(appFileStorage).deleteSource(eqSourceFile("second"));
    }

    @Test
    void testDeleteProjectAppsDeletesSourceFiles() {
        publish();

        updateFile("second");

        accept(sha256("second"));
        publish();

        Mockito.clearInvocations(appFileStorage);

        List<Boolean> appExisted = new ArrayList<>();

        doAnswer(invocation -> {
            appExisted.add(appRepository.existsById(appId));

            return null;
        }).when(appFileStorage)
            .deleteSource(any());

        switchOffApps();

        appFacade.deleteProjectApps(PROJECT_ID);

        verify(appFileStorage).deleteSource(eqSourceFile(SOURCE));
        verify(appFileStorage, times(2)).deleteSource(eqSourceFile("second"));
        assertThat(appExisted).containsExactly(false, false, false);
    }

    @Test
    void testDeleteProjectAppsThatIsRolledBackKeepsSourceFiles() {
        publish();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            switchOffApps();

            appFacade.deleteProjectApps(PROJECT_ID);

            transactionStatus.setRollbackOnly();
        });

        verify(appFileStorage, never()).deleteSource(any());
        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testDeleteProjectAppsWhoseSourceFileCannotBeDeletedStillDeletesTheApp(CapturedOutput capturedOutput) {
        publish();
        publish();

        doThrow(new FileStorageException("secret-location")).when(appFileStorage)
            .deleteSource(any());

        switchOffApps();

        appFacade.deleteProjectApps(PROJECT_ID);

        verify(appFileStorage, times(3)).deleteSource(any());
        assertThat(appRepository.existsById(appId)).isFalse();
        assertThat(capturedOutput.getOut())
            .contains("A source file of app %s could not be deleted".formatted(appId))
            .doesNotContain("secret-location");
    }

    @Test
    void testSecondConcurrentDeleteAnswersLikeAMissingApp() throws Exception {
        jdbcTemplate.update("DELETE FROM app_instance WHERE app_id = ? AND project_deployment_id IS NOT NULL", appId);
        jdbcTemplate.update("DELETE FROM app_version WHERE app_id = ?", appId);

        AtomicReference<Throwable> failure = new AtomicReference<>();

        runWhileLocked(
            () -> appFacade.deleteApp(appId),
            () -> failure.set(catchThrowable(() -> appFacade.deleteApp(appId))));

        assertThat(failure.get()).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_NOT_FOUND.getErrorKey()));
        verify(appAuditPublisher, times(1)).publish(AppAuditEvent.APP_DELETED, appId);
    }

    @ParameterizedTest
    @EnumSource(AppOperation.class)
    void testOperationsOnTheSourceExcludeEachOther(AppOperation appOperation) throws Exception {
        long otherAssetFileId = createFile("other");

        Runnable runnable = switch (appOperation) {
            case ACCEPT -> () -> accept(sha256(SOURCE));
            case DELETE -> () -> appFacade.deleteApp(appId);
            case PUBLISH -> () -> publish();
            case SET_DRAFT -> () -> byteChefAppSourceFacade.setDraft(appId, otherAssetFileId);
        };

        runWhileLocked(() -> appService.lockApp(appId), runnable);
    }

    @Test
    void testDeleteAppWaitsForAPublish() throws Exception {
        runWhileLocked(() -> publish(), () -> appFacade.deleteApp(appId));

        App app = appService.getApp(appId);

        assertThat(app.isInDraft()).isFalse();
        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
        verify(appFileStorage, never()).deleteSource(any());
        verify(appAuditPublisher).publish(AppAuditEvent.APP_REMOVED, appId, Map.of("projectId", PROJECT_ID));
    }

    private static FileEntry eqSourceFile(String source) {
        Base64FileStorageService fileStorageService = new Base64FileStorageService();

        FileEntry fileEntry = fileStorageService.storeFileContent(
            "app_sources", "app.jsx", source.getBytes(StandardCharsets.UTF_8));

        return eq(fileEntry);
    }

    private void accept(String sourceSha256) {
        App app = appService.getApp(appId);

        appDraftFacade.accept(
            appId, sourceSha256, app.getAcceptedSourceHash(), AppNeedRules.hashWithSchemas(AppNeeds.empty()));
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        ConfigurationException configurationException = getConfigurationException(throwingCallable);

        assertThat(AppErrorType.nameOf(configurationException.getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            assertThat(countDownLatch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private void clearSourceHashes() {
        jdbcTemplate.update("UPDATE app_version SET source_hash = NULL WHERE app_id = ?", appId);
    }

    private long createApp(String name) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(USER_ID);
        app.setProjectId(PROJECT_ID);

        App createdApp = appService.create(app);

        return Objects.requireNonNull(createdApp.getId());
    }

    private long insertAppInstance(long targetAppId, Environment environment, AppHostingTarget hostingTarget) {
        AppTestFixture appTestFixture = new AppTestFixture(
            appInstanceService, appService, appVersionService, jdbcTemplate);

        AppInstance createdInstance = appTestFixture.insertAppInstance(targetAppId, environment, hostingTarget);

        return Objects.requireNonNull(createdInstance.getId());
    }

    private long createFile(String source) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            WORKSPACE_ID, Environment.DEVELOPMENT.ordinal(), "app.jsx", "text/jsx",
            new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));

        return Objects.requireNonNull(assetFile.getId());
    }

    private AppDeployment createReadyAppDeployment(long targetAppInstanceId, AppVersion appVersion) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(targetAppInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.BYTECHEF);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        appInstanceService.updateCurrentAppDeployment(targetAppInstanceId, createdAppDeployment.getId());

        moveDeployment(targetAppInstanceId, appVersion.getProjectVersion());

        return createdAppDeployment;
    }

    private void moveDeployment(long targetAppInstanceId, int projectVersion) {
        AppInstance appInstance = appInstanceService.getAppInstance(targetAppInstanceId);

        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", projectVersion,
            appInstance.getProjectDeploymentId());
    }

    private static ConfigurationException getConfigurationException(ThrowingCallable throwingCallable) {
        try {
            throwingCallable.call();
        } catch (ConfigurationException configurationException) {
            return configurationException;
        } catch (Throwable throwable) {
            throw new AssertionError("Expected a ConfigurationException", throwable);
        }

        throw new AssertionError("Expected a ConfigurationException");
    }

    private ByteChefAppSourceDTO getPublishedSource(long targetAppInstanceId) {
        return byteChefAppPublishFacade.getPublishedSource(targetAppInstanceId);
    }

    private AppDeployment publish() {
        appProjectPublisher.publish(PROJECT_ID, ProjectPublishOptions.DEFAULT);

        int projectVersion = project.getLastProjectVersion();

        project.publish(null);

        AppVersion appVersion = appVersionService.fetchAppVersion(appId, projectVersion)
            .orElseThrow();

        return createReadyAppDeployment(appInstanceId, appVersion);
    }

    private void runWhileLocked(Runnable lockingRunnable, Runnable waitingRunnable) throws Exception {
        CountDownLatch commitLatch = new CountDownLatch(1);
        CountDownLatch lockedLatch = new CountDownLatch(1);
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            try {
                Future<?> lockingFuture = executorService.submit(
                    () -> transactionTemplate.executeWithoutResult(transactionStatus -> {
                        lockingRunnable.run();

                        lockedLatch.countDown();

                        await(commitLatch);
                    }));

                await(lockedLatch);

                Future<?> waitingFuture = executorService.submit(waitingRunnable);

                assertThatThrownBy(() -> waitingFuture.get(500, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);

                commitLatch.countDown();

                lockingFuture.get(10, TimeUnit.SECONDS);
                waitingFuture.get(10, TimeUnit.SECONDS);
            } finally {
                commitLatch.countDown();
            }
        }
    }

    private void setMaxFileSizeBytes(long maxFileSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        file.setMaxSizeBytes(maxFileSizeBytes);
    }

    private static String sha256(String source) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private void updateFile(String source) {
        assetFileFacade.updateContent(
            assetFileId, "text/jsx", new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));
    }

    private enum AppOperation {
        ACCEPT, DELETE, PUBLISH, SET_DRAFT
    }

    @ComponentScan(basePackages = "com.bytechef.automation.assetfile")
    static class AssetFileConfiguration {
    }

    private void switchOffApps() {
        jdbcTemplate.update("UPDATE app_instance SET enabled = FALSE");
    }
}
