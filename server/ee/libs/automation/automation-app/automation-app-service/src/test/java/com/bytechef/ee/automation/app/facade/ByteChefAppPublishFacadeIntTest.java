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
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
    properties = "bytechef.asset-file.enabled=true")
@ExtendWith(OutputCaptureExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
class ByteChefAppPublishFacadeIntTest {

    private static final long DATA_TABLE_ID = 1050L;
    private static final String INPUT_SCHEMA = """
        {"type": "object", "properties": {"item": {"type": "string", "maxLength": 200, "default": null}},
         "required": ["item"], "additionalProperties": false}""";
    private static final String OUTPUT_SCHEMA = """
        {"type": "object", "properties": {"requestId": {"type": "string"}}}""";
    private static final long PROJECT_DEPLOYMENT_ID = 7L;
    private static final UUID PROJECT_DEPLOYMENT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
    private static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    private static final String TENANT_ID = "public";
    private static final long USER_ID = 1L;
    private static final String WORKFLOW_UUID = "7b0f0a52-5d0e-4d7e-9a55-0a6c1a3a0001";
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @MockitoSpyBean
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppFacade appFacade;

    @MockitoSpyBean
    private AppFileStorage appFileStorage;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private AppWorkflowService appWorkflowService;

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
    private UserService userService;

    @Autowired
    private WorkspaceFacade workspaceFacade;

    private volatile long appId;
    private volatile long appInstanceId;
    private volatile long assetFileId;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxFileSizeBytes(-1);
        assetFile.setMaxVersionsPerFile(10);
        assetFile.setPerWorkspaceTotalBytes(-1);

        jdbcTemplate.update("DELETE FROM workspace");
        jdbcTemplate.update("INSERT INTO workspace (id, name) VALUES (?, ?)", WORKSPACE_ID, "first");

        User user = new User();

        user.setId(USER_ID);

        Workspace workspace = new Workspace();

        workspace.setId(WORKSPACE_ID);

        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), any())).thenReturn(true);
        when(permissionService.hasResourceScope(anyLong(), eq("AppInstance"), eq("APP_MANAGE"))).thenReturn(true);
        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenReturn(List.of(workspace));

        appId = createApp("requests-app");
        appInstanceId = createAppInstance(appId, Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);
        assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        byteChefAppSourceFacade.accept(appId, sha256(SOURCE));

        for (long projectDeploymentId : List.of(PROJECT_DEPLOYMENT_ID, PROJECT_DEPLOYMENT_ID + 1)) {
            stubProjectDeployment(projectDeploymentId, PROJECT_DEPLOYMENT_UUID);
        }

        stubCallableWorkflow(INPUT_SCHEMA);
        bindRequests(appInstanceId, List.of("item", "reason"));
        bindCreateRequest(appInstanceId, PROJECT_DEPLOYMENT_ID);

        Mockito.clearInvocations(appAuditPublisher);
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(
            appAuditPublisher, appCallableWorkflowResolver, appDeploymentService, appFileStorage, permissionService,
            projectDeploymentService, userService, workspaceFacade);

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");
    }

    @Test
    void testPublishCopiesSourceAndBindingSet() {
        AppDeploymentDTO appDeployment = publish("1.0");

        assertThat(appDeployment.appInstanceId()).isEqualTo(appInstanceId);
        assertThat(appDeployment.current()).isTrue();
        assertThat(appDeployment.provider()).isEqualTo(AppDeploymentProviderType.BYTECHEF);
        assertThat(appDeployment.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(appDeployment.id());

        AppVersion appVersion = getAppVersion(appDeployment);

        assertThat(appVersion.getName()).isEqualTo("1.0");
        assertThat(appVersion.getRuntimeMajorVersion()).isEqualTo(1);
        assertThat(appVersion.getSourceHash()).isEqualTo(sha256(SOURCE));
        assertThat(appFileStorage.readSource(getSourceFile(appVersion)))
            .isEqualTo(SOURCE.getBytes(StandardCharsets.UTF_8));

        Map<String, Object> bindingSet = Objects.requireNonNull(appVersion.getBindingSet());

        assertThat(bindingSet).containsOnlyKeys("dataTables", "workflows");
        assertThat(getEntry(bindingSet, "dataTables", "requests"))
            .containsOnlyKeys("dataTableId", "operations", "ownerColumn", "serverSetValues", "writableColumns")
            .containsEntry("operations", List.of("READ", "CREATE"))
            .containsEntry("ownerColumn", "requester")
            .containsEntry(
                "serverSetValues",
                Map.of("status", Map.of("type", "CONSTANT", "value", "Waiting"), "submitted", Map.of("type", "NOW")))
            .containsEntry("writableColumns", List.of("item", "reason"));
        assertThat(getEntry(bindingSet, "workflows", "create-request"))
            .containsOnlyKeys("inputSchema", "outputSchema", "projectDeployment", "workflowUuid")
            .containsEntry("projectDeployment", PROJECT_DEPLOYMENT_UUID.toString())
            .containsEntry("workflowUuid", WORKFLOW_UUID);
    }

    @Test
    void testPublishIsAuditedWithTheVersionAndTheHash() {
        AppDeploymentDTO appDeployment = publish("1.0");

        AppVersionDTO appVersion = appDeployment.appVersion();

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DEPLOYMENT_COMPLETED, appId,
            Map.of(
                "appInstanceId", appInstanceId, "appDeploymentId", appDeployment.id(), "appVersionId", appVersion.id(),
                "versionName", "1.0", "provider", "BYTECHEF", "sha256", sha256(SOURCE)));
    }

    @Test
    void testPublishRefusesUnacceptedSource() {
        updateFile("changed");

        assertErrorType(() -> publish("1.0"), AppErrorType.SOURCE_NOT_ACCEPTED);
        assertErrorType(
            () -> byteChefAppPublishFacade.publish(appInstanceId, "1.0", sha256("changed")),
            AppErrorType.SOURCE_NOT_ACCEPTED);

        updateFile("a".repeat(262145));

        assertErrorType(() -> publish("1.0"), AppErrorType.SOURCE_NOT_ACCEPTED);

        assertNothingPublished();
    }

    @Test
    void testPublishRefusesDraftThatWasNeverAccepted() {
        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));

        assertErrorType(() -> publish("1.0"), AppErrorType.SOURCE_NOT_ACCEPTED);
        assertNothingPublished();
    }

    @Test
    void testPublishRefusesAppWithoutDraft() {
        assetFileFacade.delete(assetFileId);

        assertErrorType(() -> publish("1.0"), AppErrorType.SOURCE_NOT_ACCEPTED);
        assertNothingPublished();
    }

    @Test
    void testPublishRefusesStaleAcceptedHash() {
        updateFile("changed");

        byteChefAppSourceFacade.accept(appId, sha256("changed"));

        assertErrorType(() -> publish("1.0"), AppErrorType.SOURCE_CHANGED);
        assertNothingPublished();
    }

    @Test
    void testPublishWaitsForAnAcceptance() throws Exception {
        updateFile("changed");

        AtomicReference<Throwable> failure = new AtomicReference<>();

        runWhileLocked(
            () -> byteChefAppSourceFacade.accept(appId, sha256("changed")),
            () -> {
                try {
                    publish("1.0");
                } catch (ConfigurationException configurationException) {
                    failure.set(configurationException);
                }
            });

        assertThat(failure.get()).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.SOURCE_CHANGED.getErrorKey()));
        assertNothingPublished();
    }

    @Test
    void testPublishWaitsForABindingChange() throws Exception {
        runWhileLocked(
            () -> {
                appInstanceService.lockAppInstance(appInstanceId);

                bindRequests(appInstanceId, List.of("item"));
            },
            () -> publish("1.0"));

        AppVersion appVersion = getAppVersion("1.0");

        assertThat(getEntry(Objects.requireNonNull(appVersion.getBindingSet()), "dataTables", "requests"))
            .containsEntry("writableColumns", List.of("item"));
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, mode = EnumSource.Mode.EXCLUDE, names = "DEVELOPMENT")
    void testPublishOutsideDevelopmentRefused(Environment environment) {
        long otherAppInstanceId = createAppInstance(appId, environment, AppHostingTarget.BYTECHEF);

        assertErrorType(
            () -> byteChefAppPublishFacade.publish(otherAppInstanceId, "1.0", sha256(SOURCE)),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertNothingPublished();
    }

    @Test
    void testPublishToAnotherHostingTargetRefused() {
        long selfHostedAppId = createApp("self-hosted-app");
        long selfHostedAppInstanceId = createAppInstance(
            selfHostedAppId, Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED);

        assertErrorType(
            () -> byteChefAppPublishFacade.publish(selfHostedAppInstanceId, "1.0", sha256(SOURCE)),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertNothingPublished();
    }

    @Test
    void testPublishToATerminatedInstanceRefused() {
        appInstanceService.updateStatus(appInstanceId, AppInstanceStatus.TERMINATED);

        assertErrorType(() -> publish("1.0"), AppErrorType.APP_INSTANCE_TERMINATED);
        assertNothingPublished();
    }

    @Test
    void testPublishRefusesAWorkflowThatCannotBeCalled() {
        doReturn(Optional.empty()).when(appCallableWorkflowResolver)
            .resolve(anyLong(), any(), anyLong(), any());

        ConfigurationException configurationException = getConfigurationException(() -> publish("1.0"));

        assertThat(configurationException.getErrorKey())
            .isEqualTo(AppErrorType.APP_WORKFLOW_UNAVAILABLE.getErrorKey());
        assertThat(configurationException.getMessage()).contains("create-request");
        assertNothingPublished();
    }

    @Test
    void testPublishRefusesBlankVersionName() {
        assertThatThrownBy(() -> publish(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publish("1\n0")).isInstanceOf(IllegalArgumentException.class);

        assertNothingPublished();
    }

    @Test
    void testPublishUnderAnExistingNameRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");

        updateFile("second");

        byteChefAppSourceFacade.accept(appId, sha256("second"));

        assertErrorType(
            () -> byteChefAppPublishFacade.publish(appInstanceId, " 1.0 ", sha256("second")),
            AppErrorType.APP_VERSION_NAME_ALREADY_EXISTS);

        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(appDeployment.id());
        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
        verify(appFileStorage).deleteSource(eqSourceFile("second"));
    }

    @Test
    void testTwoPublishesUnderTheSameNameStoreOneVersion() throws Exception {
        List<Object> results = runTogether(() -> publish("1.0"), () -> publish("1.0"));

        assertThat(results).filteredOn(AppDeploymentDTO.class::isInstance)
            .hasSize(1);
        assertThat(results).filteredOn(ConfigurationException.class::isInstance)
            .singleElement()
            .satisfies(result -> assertThat(((ConfigurationException) result).getErrorKey())
                .isEqualTo(AppErrorType.APP_VERSION_NAME_ALREADY_EXISTS.getErrorKey()));
        assertThat(appVersionService.getAppVersions(appId, 10)).hasSize(1);
        assertThat(appDeploymentService.getAppDeployments(appInstanceId, 10)).hasSize(1);
        verify(appFileStorage, times(1)).deleteSource(any());
    }

    @Test
    void testTwoPublishesLeaveOneCurrentDeployment() throws Exception {
        List<Object> results = runTogether(() -> publish("1.0"), () -> publish("1.1"));

        assertThat(results).hasOnlyElementsOfType(AppDeploymentDTO.class);
        assertOneCurrentDeployment(2);
    }

    @Test
    void testPublishAndRollbackLeaveOneCurrentDeployment() throws Exception {
        AppDeploymentDTO firstAppDeployment = publish("1.0");

        publish("1.1");

        long firstAppVersionId = getAppVersionId(firstAppDeployment);

        List<Object> results = runTogether(
            () -> publish("1.2"), () -> appDeploymentFacade.rollback(appInstanceId, firstAppVersionId));

        assertThat(results).hasOnlyElementsOfType(AppDeploymentDTO.class);
        assertOneCurrentDeployment(4);
    }

    @Test
    void testFailedPublishDeletesTheStoredFile() {
        doThrow(new IllegalStateException("no deployment")).when(appDeploymentService)
            .create(any());

        assertThatThrownBy(() -> publish("1.0")).isInstanceOf(IllegalStateException.class);

        verify(appFileStorage).deleteSource(eqSourceFile(SOURCE));
        assertThat(appVersionService.getAppVersions(appId, 10)).isEmpty();
    }

    @Test
    void testFailedPublishWhoseFileCannotBeDeletedLogsIt(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("no deployment")).when(appDeploymentService)
            .create(any());
        doThrow(new FileStorageException("secret-location")).when(appFileStorage)
            .deleteSource(any());

        assertThatThrownBy(() -> publish("1.0")).hasMessage("no deployment");

        assertThat(capturedOutput.getOut())
            .contains("A source file of app %s could not be deleted".formatted(appId))
            .doesNotContain("secret-location");
    }

    @Test
    void testPublishKeepsTheStoredFile() {
        publish("1.0");
        publish("1.1");

        verify(appFileStorage, times(2)).storeSource(any());
        verify(appFileStorage, never()).deleteSource(any());
    }

    @Test
    void testPublishedSourceSurvivesDraftEdit() {
        User owner = new User();

        owner.setFirstName("Marko");
        owner.setLastName("Horvat");

        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(owner));

        publish("1.0");

        updateFile("changed");

        assertThat(getPublishedSource(appInstanceId)).isEqualTo(
            new ByteChefAppSourceDTO(SOURCE, sha256(SOURCE), "requests-app", Environment.DEVELOPMENT, "Marko Horvat"));

        byteChefAppSourceFacade.accept(appId, sha256("changed"));

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);

        assetFileFacade.delete(assetFileId);

        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testPublishedSourceOfASuspendedInstanceOrAppRefused() {
        publish("1.0");

        appInstanceService.updateStatus(appInstanceId, AppInstanceStatus.SUSPENDED);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.APP_DISABLED);

        appInstanceService.updateStatus(appInstanceId, AppInstanceStatus.ACTIVE);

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
        AppVersion appVersion = createAppVersion(appId, "external");

        createReadyAppDeployment(appInstanceId, appVersion);

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @ParameterizedTest
    @EnumSource(value = AppDeploymentStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "READY")
    void testPublishedSourceOfADeploymentThatIsNotReadyRefused(AppDeploymentStatus status) {
        AppDeploymentDTO appDeployment = publish("1.0");

        jdbcTemplate.update("UPDATE app_deployment SET status = ? WHERE id = ?", status.ordinal(), appDeployment.id());

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @Test
    void testPublishedSourceWhoseFileIsMissingRefused(CapturedOutput capturedOutput) {
        publish("1.0");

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
        publish("1.0");

        doReturn("tampered".getBytes(StandardCharsets.UTF_8)).when(appFileStorage)
            .readSource(any());

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_CHANGED);
    }

    @Test
    void testPublishedSourceWithoutAStoredHashRefused() {
        publish("1.0");

        clearSourceHashes();

        assertErrorType(() -> getPublishedSource(appInstanceId), AppErrorType.SOURCE_CHANGED);
    }

    @Test
    void testPublishedSourceOfADevelopmentInstanceNeedsAppManage() {
        AppDeploymentDTO appDeployment = publish("1.0");

        long productionAppInstanceId = createAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        bindRequests(productionAppInstanceId, List.of("item", "reason"));
        bindCreateRequest(productionAppInstanceId, PROJECT_DEPLOYMENT_ID + 1);
        createReadyAppDeployment(productionAppInstanceId, getAppVersion(appDeployment));

        when(permissionService.hasResourceScope(anyLong(), eq("AppInstance"), eq("APP_MANAGE"))).thenReturn(false);

        assertThatThrownBy(() -> getPublishedSource(appInstanceId))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Access denied");
        assertThat(getPublishedSource(productionAppInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testPublishedSourceOfAnUnknownInstanceOrAnotherHostingTargetDenied() {
        long selfHostedAppId = createApp("self-hosted-app");
        long selfHostedAppInstanceId = createAppInstance(
            selfHostedAppId, Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED);

        for (long deniedAppInstanceId : List.of(selfHostedAppInstanceId, 987654321L)) {
            assertThatThrownBy(() -> getPublishedSource(deniedAppInstanceId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Access denied");
        }
    }

    @ParameterizedTest
    @EnumSource(Environment.class)
    void testRollbackSucceedsWhenSame(Environment environment) {
        AppDeploymentDTO firstAppDeployment = publish("1.0");

        updateFile("second");

        byteChefAppSourceFacade.accept(appId, sha256("second"));

        AppDeploymentDTO secondAppDeployment = byteChefAppPublishFacade.publish(
            appInstanceId, "1.1", sha256("second"));

        long targetAppInstanceId = appInstanceId;

        if (environment != Environment.DEVELOPMENT) {
            targetAppInstanceId = createAppInstance(appId, environment, AppHostingTarget.BYTECHEF);

            bindRequests(targetAppInstanceId, List.of("reason", "item"));
            bindCreateRequest(targetAppInstanceId, PROJECT_DEPLOYMENT_ID + 1);
            createReadyAppDeployment(targetAppInstanceId, getAppVersion(firstAppDeployment));
            createReadyAppDeployment(targetAppInstanceId, getAppVersion(secondAppDeployment));
        }

        assertThat(getPublishedSource(targetAppInstanceId).source()).isEqualTo("second");

        Mockito.clearInvocations(appAuditPublisher);

        long firstAppVersionId = getAppVersionId(firstAppDeployment);

        AppDeploymentDTO rolledBackAppDeployment = appDeploymentFacade.rollback(
            targetAppInstanceId, firstAppVersionId);

        assertThat(rolledBackAppDeployment.current()).isTrue();
        assertThat(rolledBackAppDeployment.provider()).isEqualTo(AppDeploymentProviderType.BYTECHEF);
        assertThat(rolledBackAppDeployment.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(getCurrentAppDeploymentId(targetAppInstanceId)).isEqualTo(rolledBackAppDeployment.id());
        assertThat(getPublishedSource(targetAppInstanceId).source()).isEqualTo(SOURCE);

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DEPLOYMENT_COMPLETED, appId,
            Map.of(
                "appInstanceId", targetAppInstanceId, "appDeploymentId", rolledBackAppDeployment.id(), "appVersionId",
                firstAppVersionId, "versionName", "1.0", "provider", "BYTECHEF", "sha256", sha256(SOURCE),
                "rollback", true));
    }

    @Test
    void testRollbackRefusedWhenBindingsChanged() {
        AppDeploymentDTO firstAppDeployment = publish("1.0");
        AppDeploymentDTO secondAppDeployment = publish("1.1");

        bindRequests(appInstanceId, List.of("item", "salary"));

        ConfigurationException configurationException = getRollbackException(firstAppDeployment);

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(configurationException.getMessage())
            .contains("requests.writableColumns")
            .doesNotContain("salary", "reason");
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(secondAppDeployment.id());
    }

    @Test
    void testRollbackRefusedWhenAWorkflowPointsAtAnotherProjectDeployment() {
        AppDeploymentDTO firstAppDeployment = publish("1.0");

        stubProjectDeployment(PROJECT_DEPLOYMENT_ID + 2, UUID.randomUUID());
        bindCreateRequest(appInstanceId, PROJECT_DEPLOYMENT_ID + 2);

        AppDeploymentDTO secondAppDeployment = publish("1.1");

        ConfigurationException configurationException = getRollbackException(firstAppDeployment);

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(configurationException.getMessage())
            .contains(": create-request.projectDeployment. ", "Restore the bindings", "publish a new version");
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(secondAppDeployment.id());
    }

    @Test
    void testPublishRefusedWhenTheProjectDeploymentIsGone() {
        when(projectDeploymentService.fetchProjectDeployment(PROJECT_DEPLOYMENT_ID)).thenReturn(Optional.empty());

        assertErrorType(() -> publish("1.0"), AppErrorType.APP_WORKFLOW_UNAVAILABLE);
    }

    @Test
    void testRollbackToAVersionWithoutABindingSetRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");

        appDataTableService.unbind(appInstanceId, "requests");
        appWorkflowService.unbind(appInstanceId, "create-request");
        jdbcTemplate.update("UPDATE app_version SET binding_set = NULL WHERE app_id = ?", appId);

        ConfigurationException configurationException = getRollbackException(appDeployment);

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(configurationException.getMessage()).contains("'1.0'", "no recorded bindings", "Development");
    }

    @Test
    void testRollbackRefusedWhenABindingWasAddedOrRemoved() {
        AppDeploymentDTO appDeployment = publish("1.0");

        appDataTableService.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "salaries", DATA_TABLE_ID + 1, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of()));
        appWorkflowService.unbind(appInstanceId, "create-request");

        ConfigurationException configurationException = getRollbackException(appDeployment);

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(configurationException.getMessage()).contains("create-request, salaries");
    }

    @Test
    void testRollbackRefusedWhenAWorkflowChangedOrCannotBeCalled() {
        AppDeploymentDTO appDeployment = publish("1.0");

        stubCallableWorkflow("{\"type\": \"object\", \"additionalProperties\": false}");

        ConfigurationException changedException = getRollbackException(appDeployment);

        assertThat(changedException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(changedException.getMessage()).contains("create-request.inputSchema");

        doReturn(Optional.empty()).when(appCallableWorkflowResolver)
            .resolve(anyLong(), any(), anyLong(), any());

        ConfigurationException unavailableException = getRollbackException(appDeployment);

        assertThat(unavailableException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(unavailableException.getMessage())
            .contains("create-request.inputSchema, create-request.outputSchema");
    }

    @Test
    void testRollbackToAVersionThatNeverRanOnTheInstanceRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");
        long productionAppInstanceId = createAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        bindRequests(productionAppInstanceId, List.of("item", "reason"));
        bindCreateRequest(productionAppInstanceId, PROJECT_DEPLOYMENT_ID + 1);

        assertErrorType(
            () -> appDeploymentFacade.rollback(productionAppInstanceId, getAppVersionId(appDeployment)),
            AppErrorType.APP_VERSION_NOT_FOUND);
        assertThat(getCurrentAppDeploymentId(productionAppInstanceId)).isNull();
    }

    @Test
    void testRollbackToAVersionOfAnotherAppRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");
        long otherAppId = createApp("other-app");
        long otherAppInstanceId = createAppInstance(
            otherAppId, Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);

        assertErrorType(
            () -> appDeploymentFacade.rollback(otherAppInstanceId, getAppVersionId(appDeployment)),
            AppErrorType.APP_VERSION_NOT_FOUND);
    }

    @Test
    void testRollbackToAVersionWithoutSourceRefused() {
        publish("1.0");

        AppVersion appVersion = createAppVersion(appId, "external");

        createReadyAppDeployment(appInstanceId, appVersion);

        assertErrorType(
            () -> appDeploymentFacade.rollback(appInstanceId, Objects.requireNonNull(appVersion.getId())),
            AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testRollbackToAVersionWithoutAStoredHashRefused() {
        AppDeploymentDTO firstAppDeployment = publish("1.0");
        AppDeploymentDTO secondAppDeployment = publish("1.1");

        clearSourceHashes();

        assertErrorType(
            () -> appDeploymentFacade.rollback(appInstanceId, getAppVersionId(firstAppDeployment)),
            AppErrorType.SOURCE_CHANGED);
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(secondAppDeployment.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "true", "null", "[1]", "not json"
    })
    void testOutputSchemaThatIsNotAnObjectIsPublishedAndComparedAsText(String outputSchema) {
        stubCallableWorkflow(INPUT_SCHEMA, outputSchema);

        AppDeploymentDTO firstAppDeployment = publish("1.0");

        AppVersion appVersion = getAppVersion(firstAppDeployment);

        assertThat(getEntry(Objects.requireNonNull(appVersion.getBindingSet()), "workflows", "create-request"))
            .containsEntry("outputSchema", outputSchema);

        publish("1.1");

        AppDeploymentDTO rolledBackAppDeployment = appDeploymentFacade.rollback(
            appInstanceId, getAppVersionId(firstAppDeployment));

        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(rolledBackAppDeployment.id());

        for (String changedOutputSchema : List.of("false", OUTPUT_SCHEMA)) {
            stubCallableWorkflow(INPUT_SCHEMA, changedOutputSchema);

            ConfigurationException configurationException = getRollbackException(firstAppDeployment);

            assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
            assertThat(configurationException.getMessage()).contains(": create-request.outputSchema. ");
        }
    }

    @Test
    void testInputSchemaThatIsNotAnObjectCannotBePublishedOrRolledBackTo() {
        AppDeploymentDTO appDeployment = publish("1.0");

        stubCallableWorkflow("true");

        assertErrorType(() -> publish("1.1"), AppErrorType.APP_WORKFLOW_UNAVAILABLE);

        ConfigurationException configurationException = getRollbackException(appDeployment);

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_BINDINGS_CHANGED.getErrorKey());
        assertThat(configurationException.getMessage()).contains(": create-request.inputSchema. ");
    }

    @Test
    void testRollbackOfATerminatedInstanceRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");

        appInstanceService.updateStatus(appInstanceId, AppInstanceStatus.TERMINATED);

        assertErrorType(
            () -> appDeploymentFacade.rollback(appInstanceId, getAppVersionId(appDeployment)),
            AppErrorType.APP_INSTANCE_TERMINATED);
    }

    @Test
    void testRollbackWaitsForABindingChange() throws Exception {
        AppDeploymentDTO appDeployment = publish("1.0");
        AtomicReference<Throwable> failure = new AtomicReference<>();

        runWhileLocked(
            () -> {
                appInstanceService.lockAppInstance(appInstanceId);

                bindRequests(appInstanceId, List.of("item"));
            },
            () -> failure.set(getRollbackException(appDeployment)));

        assertThat(failure.get()).hasMessageContaining("requests.writableColumns");
    }

    @Test
    void testDeployAndRecordAndCreateVersionAreRefused() {
        AppDeploymentDTO appDeployment = publish("1.0");
        long appVersionId = getAppVersionId(appDeployment);

        publish("1.1");

        Long currentAppDeploymentId = getCurrentAppDeploymentId(appInstanceId);

        assertErrorType(
            () -> appDeploymentFacade.deploy(appInstanceId, appVersionId), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDeploymentFacade.recordDeployment(appInstanceId, "1.0", null, null),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDeploymentFacade.recordDeployment(appInstanceId, "2.0", null, null),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDeploymentFacade.createVersion(appId, "2.0", null, null, null),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        assertThat(getCurrentAppDeploymentId(appInstanceId)).isEqualTo(currentAppDeploymentId);
        assertThat(appVersionService.getAppVersions(appId, 10)).hasSize(2);
    }

    @Test
    void testVersionCreatedForAnotherHostingTargetCannotRunOnAByteChefInstance() {
        createAppInstance(appId, Environment.PRODUCTION, AppHostingTarget.SELF_HOSTED);

        AppVersionDTO appVersion = appDeploymentFacade.createVersion(appId, "2.0", "main", null, null);

        assertErrorType(
            () -> appDeploymentFacade.deploy(appInstanceId, appVersion.id()),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDeploymentFacade.rollback(appInstanceId, appVersion.id()), AppErrorType.SOURCE_FILE_NOT_FOUND);
        assertErrorType(() -> publish("2.0"), AppErrorType.APP_VERSION_NAME_ALREADY_EXISTS);
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isNull();
    }

    @Test
    void testDeleteAppDeletesSourceFiles() {
        publish("1.0");

        updateFile("second");

        byteChefAppSourceFacade.accept(appId, sha256("second"));
        byteChefAppPublishFacade.publish(appInstanceId, "1.1", sha256("second"));

        List<Boolean> appExisted = new ArrayList<>();

        doAnswer(invocation -> {
            appExisted.add(appRepository.existsById(appId));

            return null;
        }).when(appFileStorage)
            .deleteSource(any());

        appFacade.deleteApp(appId);

        verify(appFileStorage).deleteSource(eqSourceFile(SOURCE));
        verify(appFileStorage).deleteSource(eqSourceFile("second"));
        assertThat(appExisted).containsExactly(false, false);
    }

    @Test
    void testDeleteAppThatIsRolledBackKeepsSourceFiles() {
        publish("1.0");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appFacade.deleteApp(appId);

            transactionStatus.setRollbackOnly();
        });

        verify(appFileStorage, never()).deleteSource(any());
        assertThat(getPublishedSource(appInstanceId).source()).isEqualTo(SOURCE);
    }

    @Test
    void testDeleteAppWhoseSourceFileCannotBeDeletedStillDeletesTheApp(CapturedOutput capturedOutput) {
        publish("1.0");
        publish("1.1");

        doThrow(new FileStorageException("secret-location")).when(appFileStorage)
            .deleteSource(any());

        appFacade.deleteApp(appId);

        verify(appFileStorage, times(2)).deleteSource(any());
        assertThat(appRepository.existsById(appId)).isFalse();
        assertThat(capturedOutput.getOut())
            .contains("A source file of app %s could not be deleted".formatted(appId))
            .doesNotContain("secret-location");
    }

    @Test
    void testSecondConcurrentDeleteAnswersLikeAMissingApp() throws Exception {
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
            case ACCEPT -> () -> byteChefAppSourceFacade.accept(appId, sha256(SOURCE));
            case DELETE -> () -> appFacade.deleteApp(appId);
            case PUBLISH -> () -> publish("1.0");
            case SET_DRAFT -> () -> byteChefAppSourceFacade.setDraft(appId, otherAssetFileId);
        };

        runWhileLocked(() -> appService.lockApp(appId), runnable);
    }

    @Test
    void testDeleteAppWaitsForAPublish() throws Exception {
        runWhileLocked(() -> publish("1.0"), () -> appFacade.deleteApp(appId));

        verify(appFileStorage).deleteSource(eqSourceFile(SOURCE));
        assertThat(appRepository.existsById(appId)).isFalse();
    }

    private static FileEntry eqSourceFile(String source) {
        Base64FileStorageService fileStorageService = new Base64FileStorageService();

        FileEntry fileEntry = fileStorageService.storeFileContent(
            "app_sources", "app.jsx", source.getBytes(StandardCharsets.UTF_8));

        return eq(fileEntry);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        ConfigurationException configurationException = getConfigurationException(throwingCallable);

        assertThat(AppErrorType.nameOf(configurationException.getErrorKey()))
            .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey()));
    }

    private void assertNothingPublished() {
        assertThat(appVersionService.getAppVersions(appId, 10)).isEmpty();
        assertThat(appDeploymentService.getAppDeployments(appInstanceId, 10)).isEmpty();
        assertThat(getCurrentAppDeploymentId(appInstanceId)).isNull();
        verify(appFileStorage, never()).storeSource(any());
        verify(appAuditPublisher, never()).publish(
            eq(AppAuditEvent.APP_DEPLOYMENT_COMPLETED), anyLong(), any());
    }

    private void assertOneCurrentDeployment(int deploymentCount) {
        List<AppDeploymentDTO> appDeployments = appDeploymentFacade.getDeployments(appInstanceId, 10);

        assertThat(appDeployments).hasSize(deploymentCount)
            .extracting(AppDeploymentDTO::status)
            .containsOnly(AppDeploymentStatus.READY);
        assertThat(appDeployments).filteredOn(AppDeploymentDTO::current)
            .hasSize(1);
        assertThat(appDeployments.getFirst()).returns(true, AppDeploymentDTO::current);
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            assertThat(countDownLatch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private void bindCreateRequest(long targetAppInstanceId, long projectDeploymentId) {
        AppInstance appInstance = appInstanceService.getAppInstance(targetAppInstanceId);

        appWorkflowService.bind(appInstance, "create-request", projectDeploymentId, WORKFLOW_UUID);
    }

    private void bindRequests(long targetAppInstanceId, List<String> writableColumns) {
        appDataTableService.bind(
            targetAppInstanceId,
            new AppDataTableBindingDTO(
                "requests", DATA_TABLE_ID, Set.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ),
                "requester", writableColumns,
                Map.of(
                    "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"),
                    "submitted", new AppServerSetValue(AppServerSetValueType.NOW, null))));
    }

    private void clearSourceHashes() {
        jdbcTemplate.update("UPDATE app_version SET source_hash = NULL WHERE app_id = ?", appId);
    }

    private long createApp(String name) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(USER_ID);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(WORKSPACE_ID);

        App createdApp = appService.create(app);

        return Objects.requireNonNull(createdApp.getId());
    }

    private long createAppInstance(long targetAppId, Environment environment, AppHostingTarget hostingTarget) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(targetAppId);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setName(environment.name());
        appInstance.setOwnerUserId(USER_ID);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        CreatedAppInstance createdAppInstance = TenantContext.callWithTenantId(
            TENANT_ID, () -> appInstanceService.create(appInstance));

        AppInstance createdInstance = createdAppInstance.appInstance();

        return Objects.requireNonNull(createdInstance.getId());
    }

    private AppVersion createAppVersion(long targetAppId, String name) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(targetAppId);
        appVersion.setName(name);

        return appVersionService.create(appVersion);
    }

    private long createFile(String source) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            WORKSPACE_ID, Environment.DEVELOPMENT.ordinal(), "app.jsx", "text/jsx",
            new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));

        return Objects.requireNonNull(assetFile.getId());
    }

    private void createReadyAppDeployment(long targetAppInstanceId, AppVersion appVersion) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(targetAppInstanceId);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.BYTECHEF);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        appInstanceService.updateCurrentAppDeployment(targetAppInstanceId, createdAppDeployment.getId());
    }

    private AppVersion getAppVersion(AppDeploymentDTO appDeployment) {
        return appVersionService.getAppVersion(getAppVersionId(appDeployment));
    }

    private AppVersion getAppVersion(String name) {
        Optional<AppVersion> appVersion = appVersionService.fetchAppVersion(appId, name);

        return appVersion.orElseThrow();
    }

    private static long getAppVersionId(AppDeploymentDTO appDeployment) {
        AppVersionDTO appVersion = appDeployment.appVersion();

        return appVersion.id();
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

    private @Nullable Long getCurrentAppDeploymentId(long targetAppInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(targetAppInstanceId);

        return appInstance.getCurrentAppDeploymentId();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getEntry(Map<String, Object> bindingSet, String kind, String key) {
        Map<String, Object> entries = (Map<String, Object>) bindingSet.get(kind);

        return (Map<String, Object>) entries.get(key);
    }

    private ByteChefAppSourceDTO getPublishedSource(long targetAppInstanceId) {
        return byteChefAppPublishFacade.getPublishedSource(targetAppInstanceId);
    }

    private ConfigurationException getRollbackException(AppDeploymentDTO appDeployment) {
        return getConfigurationException(
            () -> appDeploymentFacade.rollback(appInstanceId, getAppVersionId(appDeployment)));
    }

    private static FileEntry getSourceFile(AppVersion appVersion) {
        return Objects.requireNonNull(appVersion.getSourceFile());
    }

    private AppDeploymentDTO publish(String versionName) {
        return byteChefAppPublishFacade.publish(appInstanceId, versionName, sha256(SOURCE));
    }

    private static List<Object> runTogether(Callable<?> first, Callable<?> second) throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
        List<Object> results = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> futures = new ArrayList<>();

            for (Callable<?> callable : List.of(first, second)) {
                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    return callable.call();
                }));
            }

            for (Future<Object> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException executionException) {
                    results.add(executionException.getCause());
                }
            }
        }

        return results;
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

    private static String sha256(String source) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(source.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private void stubProjectDeployment(long projectDeploymentId, UUID projectDeploymentUuid) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setUuid(projectDeploymentUuid);

        when(projectDeploymentService.fetchProjectDeployment(projectDeploymentId))
            .thenReturn(Optional.of(projectDeployment));
    }

    private void stubCallableWorkflow(String inputSchema) {
        stubCallableWorkflow(inputSchema, OUTPUT_SCHEMA);
    }

    private void stubCallableWorkflow(String inputSchema, String outputSchema) {
        doReturn(
            Optional.of(
                new CallableWorkflow(
                    "workflow-1", "trigger_1", "Create request", null, inputSchema, outputSchema, Map.of())))
                        .when(appCallableWorkflowResolver)
                        .resolve(eq(WORKSPACE_ID), any(), anyLong(), eq(WORKFLOW_UUID));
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
}
