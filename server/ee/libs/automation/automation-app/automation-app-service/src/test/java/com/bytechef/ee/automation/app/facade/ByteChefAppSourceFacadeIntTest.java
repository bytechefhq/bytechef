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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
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
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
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
        AppIntTestConfiguration.class, ByteChefAppSourceFacadeIntTest.AssetFileConfiguration.class
    },
    properties = "bytechef.asset-file.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class ByteChefAppSourceFacadeIntTest {

    private static final int DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    private static final int MAX_SOURCE_BYTES = 262144;
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    private static final String TENANT_ID = "public";
    private static final long USER_ID = 1L;
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AssetFileFacade assetFileFacade;

    @Autowired
    private AssetFileSystemFacade assetFileSystemFacade;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private JdbcAggregateOperations jdbcAggregateOperations;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceFacade workspaceFacade;

    private long appId;
    private long appInstanceId;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxFileSizeBytes(-1);
        assetFile.setMaxVersionsPerFile(10);
        assetFile.setPerWorkspaceTotalBytes(-1);

        ApplicationProperties.AssetFile.Sharing sharing = assetFile.getSharing();

        sharing.setPublicLinkEnabled(true);

        jdbcTemplate.update("DELETE FROM workspace");
        jdbcTemplate.update("INSERT INTO workspace (id, name) VALUES (?, ?)", WORKSPACE_ID, "first");
        jdbcTemplate.update("INSERT INTO workspace (id, name) VALUES (?, ?)", OTHER_WORKSPACE_ID, "second");

        User user = new User();

        user.setId(USER_ID);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(workspaceFacade.getUserWorkspaces(USER_ID))
            .thenReturn(List.of(newWorkspace(WORKSPACE_ID), newWorkspace(OTHER_WORKSPACE_ID)));

        appId = createApp("requests-app", WORKSPACE_ID);
        appInstanceId = createAppInstance(appId, Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF);
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");

        Mockito.reset(appAuditPublisher, userService, workspaceFacade);
    }

    @Test
    void testAcceptThenRunnable() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);

        byteChefAppSourceFacade.accept(appId, sha256(SOURCE));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(runnableDraft).isEqualTo(new ByteChefAppSourceDTO(SOURCE, sha256(SOURCE)));
    }

    @Test
    void testDraftAndAcceptanceAreAuditedWithTheHash() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        byteChefAppSourceFacade.accept(appId, sha256(SOURCE));

        Map<String, Object> data = Map.of("assetFileId", assetFileId, "sha256", sha256(SOURCE));

        verify(appAuditPublisher).publish(AppAuditEvent.APP_SOURCE_DRAFT_SET, appId, data);
        verify(appAuditPublisher).publish(AppAuditEvent.APP_SOURCE_ACCEPTED, appId, data);
    }

    @Test
    void testEditInFilesMakesDraftNotRunnable() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "changed");

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);

        byteChefAppSourceFacade.accept(appId, sha256("changed"));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(runnableDraft.source()).isEqualTo("changed");
    }

    @Test
    void testEditBeyondTheLimitOrToInvalidTextMakesDraftNotRunnable() {
        long assetFileId = setAcceptedDraft("a".repeat(MAX_SOURCE_BYTES));

        updateFile(assetFileId, "a".repeat(MAX_SOURCE_BYTES + 1));

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);

        updateFile(assetFileId, new byte[] {
            'a', (byte) 0xC3
        });

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testRestoringTheAcceptedContentMakesDraftRunnableAgain() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "changed");
        updateFile(assetFileId, SOURCE);

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(runnableDraft.source()).isEqualTo(SOURCE);
    }

    @Test
    void testAcceptRefusesStaleHash() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        ByteChefAppSourceDiffDTO draftDiff = getDraftDiff();

        updateFile(assetFileId, "changed after the review");

        assertErrorType(
            () -> byteChefAppSourceFacade.accept(appId, draftDiff.currentSha256()), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
        verify(appAuditPublisher, never()).publish(
            Mockito.eq(AppAuditEvent.APP_SOURCE_ACCEPTED), anyLong(), any());
    }

    @Test
    void testAcceptRefusesTheHashOfAnEarlierAcceptance() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "changed");

        assertErrorType(
            () -> byteChefAppSourceFacade.accept(appId, sha256(SOURCE)), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @Test
    void testAcceptWithoutDraftRefused() {
        assertErrorType(
            () -> byteChefAppSourceFacade.accept(appId, sha256(SOURCE)), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testAcceptRefusesInvalidBytesEvenWithTheirHash() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        byte[] invalidBytes = {
            'a', (byte) 0xFF
        };

        updateFile(assetFileId, invalidBytes);

        assertErrorType(
            () -> byteChefAppSourceFacade.accept(appId, sha256(invalidBytes)), AppErrorType.SOURCE_INVALID);

        byte[] largeBytes = new byte[MAX_SOURCE_BYTES + 1];

        Arrays.fill(largeBytes, (byte) 'a');

        updateFile(assetFileId, largeBytes);

        assertErrorType(
            () -> byteChefAppSourceFacade.accept(appId, sha256(largeBytes)), AppErrorType.SOURCE_TOO_LARGE);
        assertThat(getAcceptedSourceHash()).isNull();
    }

    @Test
    void testDraftOver256KbRefused() {
        long assetFileId = createFile("a".repeat(MAX_SOURCE_BYTES + 1));

        assertErrorType(
            () -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.SOURCE_TOO_LARGE);

        assertThat(getSourceAssetFileId()).isNull();
    }

    @Test
    void testDraftOfExactly256KbAccepted() {
        String source = "a".repeat(MAX_SOURCE_BYTES - 2) + "č";

        setAcceptedDraft(source);

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(runnableDraft.source()).isEqualTo(source);
    }

    @Test
    void testDraftWithInvalidUtf8Refused() {
        long assetFileId = createFile(WORKSPACE_ID, DEVELOPMENT, new byte[] {
            'a', (byte) 0xC3, 'b'
        });

        assertErrorType(() -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.SOURCE_INVALID);

        assertThat(getSourceAssetFileId()).isNull();
    }

    @Test
    void testDraftOfAnotherWorkspaceAnswersLikeAMissingFile() {
        long foreignAssetFileId = createFile(OTHER_WORKSPACE_ID, DEVELOPMENT, SOURCE.getBytes(StandardCharsets.UTF_8));
        long missingAssetFileId = 987654321L;

        ConfigurationException foreignException = getConfigurationException(
            () -> byteChefAppSourceFacade.setDraft(appId, foreignAssetFileId));
        ConfigurationException missingException = getConfigurationException(
            () -> byteChefAppSourceFacade.setDraft(appId, missingAssetFileId));

        assertThat(foreignException.getErrorKey()).isEqualTo(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey());
        assertThat(missingException.getErrorKey()).isEqualTo(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey());

        String foreignMessage = foreignException.getMessage();
        String missingMessage = missingException.getMessage();

        assertThat(foreignMessage.replace(String.valueOf(foreignAssetFileId), "id"))
            .isEqualTo(missingMessage.replace(String.valueOf(missingAssetFileId), "id"));
        assertThat(getSourceAssetFileId()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, mode = EnumSource.Mode.EXCLUDE, names = "DEVELOPMENT")
    void testDraftOutsideDevelopmentRefused(Environment environment) {
        long assetFileId =
            createFile(WORKSPACE_ID, environment.ordinal(), SOURCE.getBytes(StandardCharsets.UTF_8));

        assertErrorType(() -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.SOURCE_INVALID);

        assertThat(getSourceAssetFileId()).isNull();
    }

    @Test
    void testDraftWithPublicLinkRefused() {
        long assetFileId = createFile(SOURCE);

        assetFileFacade.enablePublicLink(assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED);
        assertThat(getSourceAssetFileId()).isNull();

        assetFileFacade.disablePublicLink(assetFileId);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertThat(getSourceAssetFileId()).isEqualTo(assetFileId);
    }

    @Test
    void testSettingADifferentFileClearsTheAcceptedHash() {
        setAcceptedDraft(SOURCE);

        long otherAssetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, otherAssetFileId);

        assertThat(getSourceAssetFileId()).isEqualTo(otherAssetFileId);
        assertThat(getAcceptedSourceHash()).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testSettingTheSameFileKeepsTheAcceptedHash() {
        long assetFileId = setAcceptedDraft(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertThat(getSourceAssetFileId()).isEqualTo(assetFileId);
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @Test
    void testDraftDiffWithoutDraftIsNull() {
        assertThat(byteChefAppSourceFacade.getDraftDiff(appId)).isNull();
    }

    @Test
    void testDraftDiffBeforeAcceptance() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(assetFileId, SOURCE, sha256(SOURCE), false, null, null, false));
    }

    @Test
    void testDraftDiffOfAnAcceptedDraft() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(assetFileId, SOURCE, sha256(SOURCE), true, sha256(SOURCE), SOURCE, true));
    }

    @Test
    void testDraftDiffTakesTheAcceptedTextFromTheVersionWithItsHash() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");
        updateFile(assetFileId, "third");

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "third", sha256("third"), false, sha256(SOURCE), SOURCE, true));
    }

    @Test
    void testDraftDiffWithoutTheAcceptedVersion() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxVersionsPerFile(1);

        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");
        updateFile(assetFileId, "third");

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "third", sha256("third"), false, sha256(SOURCE), null, false));
    }

    @Test
    void testPublicLinkRefusedForDraft() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertErrorType(
            () -> assetFileFacade.enablePublicLink(assetFileId), AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED);

        AssetFile assetFile = assetFileFacade.findById(assetFileId);

        assertThat(assetFile.getPublicLinkToken()).isNull();
    }

    @Test
    void testPublicLinkAllowedForOtherFilesAndAfterTheDraftMoves() {
        long assetFileId = createFile(SOURCE);
        long otherAssetFileId = createFile("other");

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertThat(assetFileFacade.enablePublicLink(otherAssetFileId)).isNotBlank();

        byteChefAppSourceFacade.setDraft(appId, createFile("third"));

        assertThat(assetFileFacade.enablePublicLink(assetFileId)).isNotBlank();
    }

    @Test
    void testPublicLinkWaitsForADraftBeingSet() throws Exception {
        long assetFileId = createFile(SOURCE);
        CountDownLatch draftSetLatch = new CountDownLatch(1);
        CountDownLatch commitLatch = new CountDownLatch(1);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<?> draftFuture = executorService.submit(
                () -> transactionTemplate.executeWithoutResult(transactionStatus -> {
                    byteChefAppSourceFacade.setDraft(appId, assetFileId);

                    draftSetLatch.countDown();

                    await(commitLatch);
                }));

            await(draftSetLatch);

            Future<String> publicLinkFuture = executorService.submit(
                () -> assetFileFacade.enablePublicLink(assetFileId));

            assertThatThrownBy(() -> publicLinkFuture.get(500, TimeUnit.MILLISECONDS))
                .isInstanceOf(TimeoutException.class);

            commitLatch.countDown();

            draftFuture.get(10, TimeUnit.SECONDS);

            assertThatThrownBy(() -> publicLinkFuture.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(ConfigurationException.class);
        } finally {
            draftSetLatch.countDown();
            commitLatch.countDown();
        }
    }

    @Test
    void testDeletedDraftClearsSourceAssetFileId() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assetFileFacade.delete(assetFileId);

        assertThat(getSourceAssetFileId()).isNull();
        assertThat(getAcceptedSourceHash()).isNull();
        assertThat(byteChefAppSourceFacade.getDraftDiff(appId)).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testDraftDeletedByAWorkflowClearsSourceAssetFileId() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assetFileSystemFacade.deleteInWorkspace(assetFileId, WORKSPACE_ID, DEVELOPMENT);

        assertThat(getSourceAssetFileId()).isNull();
        assertThat(getAcceptedSourceHash()).isNull();
    }

    @Test
    void testDeletingAnotherFileKeepsTheDraft() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assetFileFacade.delete(createFile("other"));

        assertThat(getSourceAssetFileId()).isEqualTo(assetFileId);
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @Test
    void testDeletedWorkspaceClearsTheDraftsOfItsAppsOnly() {
        setAcceptedDraft(SOURCE);

        long otherAppId = createApp("other-app", OTHER_WORKSPACE_ID);
        long otherAssetFileId = createFile(OTHER_WORKSPACE_ID, DEVELOPMENT, SOURCE.getBytes(StandardCharsets.UTF_8));

        byteChefAppSourceFacade.setDraft(otherAppId, otherAssetFileId);

        jdbcAggregateOperations.deleteById(WORKSPACE_ID, Workspace.class);

        assertThat(getSourceAssetFileId()).isNull();
        assertThat(getAcceptedSourceHash()).isNull();

        App otherApp = appService.getApp(otherAppId);

        assertThat(otherApp.getSourceAssetFileId()).isEqualTo(otherAssetFileId);
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, mode = EnumSource.Mode.EXCLUDE, names = "DEVELOPMENT")
    void testRunnableDraftOutsideDevelopmentRefused(Environment environment) {
        setAcceptedDraft(SOURCE);

        long otherAppInstanceId = createAppInstance(appId, environment, AppHostingTarget.BYTECHEF);

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(otherAppInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testRunnableDraftOfAnUnknownInstanceOrAnotherHostingTargetDenied() {
        setAcceptedDraft(SOURCE);

        long selfHostedAppId = createApp("self-hosted-app", WORKSPACE_ID);
        long selfHostedAppInstanceId =
            createAppInstance(selfHostedAppId, Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED);

        for (long deniedAppInstanceId : List.of(selfHostedAppInstanceId, 987654321L)) {
            assertThatThrownBy(() -> byteChefAppSourceFacade.getRunnableDraft(deniedAppInstanceId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Access denied");
        }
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

    private long createApp(String name, long workspaceId) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(USER_ID);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(workspaceId);

        App createdApp = appService.create(app);

        return Objects.requireNonNull(createdApp.getId());
    }

    private long createAppInstance(long appId, Environment environment, AppHostingTarget hostingTarget) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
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

    private long createFile(String source) {
        return createFile(WORKSPACE_ID, DEVELOPMENT, source.getBytes(StandardCharsets.UTF_8));
    }

    private long createFile(long workspaceId, int environment, byte[] bytes) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            workspaceId, environment, "app.jsx", "text/jsx", new ByteArrayInputStream(bytes));

        return Objects.requireNonNull(assetFile.getId());
    }

    private @Nullable String getAcceptedSourceHash() {
        App app = appService.getApp(appId);

        return app.getAcceptedSourceHash();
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

    private ByteChefAppSourceDiffDTO getDraftDiff() {
        ByteChefAppSourceDiffDTO draftDiff = byteChefAppSourceFacade.getDraftDiff(appId);

        assertThat(draftDiff).isNotNull();

        return draftDiff;
    }

    private @Nullable Long getSourceAssetFileId() {
        App app = appService.getApp(appId);

        return app.getSourceAssetFileId();
    }

    private static Workspace newWorkspace(long id) {
        Workspace workspace = new Workspace();

        workspace.setId(id);

        return workspace;
    }

    private long setAcceptedDraft(String source) {
        long assetFileId = createFile(source);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        byteChefAppSourceFacade.accept(appId, sha256(source));

        return assetFileId;
    }

    private static String sha256(String source) {
        return sha256(source.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(bytes));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private void updateFile(long assetFileId, String source) {
        updateFile(assetFileId, source.getBytes(StandardCharsets.UTF_8));
    }

    private void updateFile(long assetFileId, byte[] bytes) {
        assetFileFacade.updateContent(assetFileId, "text/jsx", new ByteArrayInputStream(bytes));
    }

    @ComponentScan(basePackages = "com.bytechef.automation.assetfile")
    static class AssetFileConfiguration {
    }
}
