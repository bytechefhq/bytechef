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
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.awaitility.Awaitility;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.listener.AuditApplicationEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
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
    properties = {
        "bytechef.asset-file.enabled=true", "bytechef.public-url=https://bytechef.example.com"
    })
@ExtendWith(OutputCaptureExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@RecordApplicationEvents
class ByteChefAppSourceFacadeIntTest {

    @Autowired
    private AppVersionService appVersionService;

    private static final int DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    private static final int MAX_SOURCE_BYTES = 262144;
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    private static final AppNeeds TABLE_NEEDS = new AppNeeds(
        Map.of(),
        Map.of(
            "stock",
            new TableNeed(
                "stock", Map.of("item", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
                Map.of())),
        Map.of(), Map.of());
    private static final String TENANT_ID = "public";
    private static final long USER_ID = 1L;
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private ApplicationEvents applicationEvents;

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
    private AssetFileToolChangeGuard assetFileToolChangeGuard;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private JdbcAggregateOperations jdbcAggregateOperations;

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

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxFileSizeBytes(-1);
        assetFile.setMaxVersionsPerFile(10);
        assetFile.setPerWorkspaceTotalBytes(-1);

        setMaxFileSizeBytes(AppIntTestConfiguration.MAX_DATA_TABLE_FILE_SIZE_BYTES);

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
        appInstanceId = createPreview(appId);
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");

        Mockito.reset(appAuditPublisher, permissionService, projectService, userService, workspaceFacade);
    }

    @Test
    void testAcceptThenRunnable() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);

        accept(sha256(SOURCE));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(runnableDraft).isEqualTo(
            new ByteChefAppSourceDTO(
                SOURCE, sha256(SOURCE), "requests-app", Environment.DEVELOPMENT, null,
                "https://bytechef.example.com", AppIntTestConfiguration.MAX_DATA_TABLE_FILE_SIZE_BYTES, false));
    }

    @Test
    void testRunnableDraftGivesZeroWhenFilesAreOff() {
        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));
        accept(sha256(SOURCE));

        setMaxFileSizeBytes(0);

        ByteChefAppSourceDTO byteChefAppSourceDTO = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(byteChefAppSourceDTO.maxFileSizeBytes()).isZero();
    }

    @Test
    void testRunnableDraftTellsWhetherTheAppHasAnIcon() {
        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));
        accept(sha256(SOURCE));

        appFacade.updateAppIcon(appId, new ByteArrayInputStream(PNG));

        ByteChefAppSourceDTO sourceWithIcon = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(sourceWithIcon.hasIcon()).isTrue();

        appFacade.deleteAppIcon(appId);

        ByteChefAppSourceDTO sourceWithoutIcon = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        assertThat(sourceWithoutIcon.hasIcon()).isFalse();
    }

    @Test
    void testDraftAndAcceptanceAreAuditedWithTheHash() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        accept(sha256(SOURCE));

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_SOURCE_DRAFT_SET, appId, Map.of("assetFileId", assetFileId, "sha256", sha256(SOURCE)));
        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DRAFT_ACCEPTED, appId,
            Map.of(
                "assetFileId", assetFileId, "needsSha256", AppNeedRules.hash(AppNeeds.empty()), "sha256",
                sha256(SOURCE)));
    }

    @Test
    void testEditInFilesMakesDraftNotRunnable() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "changed");

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);

        accept(sha256("changed"));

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
            () -> accept(draftDiff.currentSha256()), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
        verify(appAuditPublisher, never()).publish(
            Mockito.eq(AppAuditEvent.APP_DRAFT_ACCEPTED), anyLong(), any());
    }

    @Test
    void testAcceptRefusesTheHashOfAnEarlierAcceptance() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "changed");

        assertErrorType(
            () -> accept(sha256(SOURCE)), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @Test
    void testAcceptWithoutDraftRefused() {
        assertErrorType(
            () -> accept(sha256(SOURCE)), AppErrorType.SOURCE_FILE_NOT_FOUND);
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
            () -> accept(sha256(invalidBytes)), AppErrorType.SOURCE_INVALID);

        byte[] largeBytes = new byte[MAX_SOURCE_BYTES + 1];

        Arrays.fill(largeBytes, (byte) 'a');

        updateFile(assetFileId, largeBytes);

        assertErrorType(
            () -> accept(sha256(largeBytes)), AppErrorType.SOURCE_TOO_LARGE);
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
    void testSettingADifferentFileKeepsTheAcceptedSource() {
        setAcceptedDraft(SOURCE);

        long otherAssetFileId = createFile("other");

        byteChefAppSourceFacade.setDraft(appId, otherAssetFileId);

        assertThat(getSourceAssetFileId()).isEqualTo(otherAssetFileId);
        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                otherAssetFileId, "other", sha256("other"), false, sha256(SOURCE), SOURCE, true));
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
    void testDraftDiffShowsTheAcceptedText() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");
        updateFile(assetFileId, "third");

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "third", sha256("third"), false, sha256(SOURCE), SOURCE, true));
    }

    @Test
    void testDraftDiffDoesNotNeedTheAcceptedVersionOfTheFile() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxVersionsPerFile(1);

        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");
        updateFile(assetFileId, "third");

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "third", sha256("third"), false, sha256(SOURCE), SOURCE, true));
    }

    @Test
    void testDraftDiffWhenTheAcceptedSourceCannotBeRead(CapturedOutput capturedOutput) {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");

        jdbcTemplate.update(
            "UPDATE app SET accepted_source_file = "
                + "replace(accepted_source_file, 'base64://', 'missing://stored-content/') WHERE id = ?",
            appId);

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "second", sha256("second"), false, sha256(SOURCE), null, false));
        assertThat(capturedOutput.getAll())
            .contains("A stored source of app %s cannot be read".formatted(appId))
            .doesNotContain("stored-content");
    }

    @Test
    void testDraftDiffDoesNotShowAnAcceptedSourceThatDoesNotMatchItsHash() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "second");

        Base64FileStorageService fileStorageService = new Base64FileStorageService();

        FileEntry otherFile = fileStorageService.storeFileContent("app_sources", "app.jsx", "other");

        jdbcTemplate.update(
            "UPDATE app SET accepted_source_file = ? WHERE id = ?", JsonUtils.write(otherFile), appId);

        assertThat(getDraftDiff()).isEqualTo(
            new ByteChefAppSourceDiffDTO(
                assetFileId, "second", sha256("second"), false, sha256(SOURCE), null, false));
    }

    @Test
    void testDraftDiffRefusesTooLargeAndInvalidContent() {
        long assetFileId = setAcceptedDraft(SOURCE);

        updateFile(assetFileId, "a".repeat(MAX_SOURCE_BYTES + 1));

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(appId), AppErrorType.SOURCE_TOO_LARGE);

        updateFile(assetFileId, new byte[] {
            'a', (byte) 0xC3
        });

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(appId), AppErrorType.SOURCE_INVALID);
    }

    @Test
    void testByteOrderMarkKeepsTheSameBytesAndHash() {
        byte[] bytes = {
            (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a'
        };

        long assetFileId = createFile(WORKSPACE_ID, DEVELOPMENT, bytes);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        accept(sha256(bytes));

        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        String source = runnableDraft.source();

        assertThat(source.getBytes(StandardCharsets.UTF_8)).isEqualTo(bytes);
        assertThat(runnableDraft.sha256()).isEqualTo(sha256(bytes));
    }

    @Test
    void testAcceptOfAFileDeletedBeforeItsContentIsRead() {
        long assetFileId = setAcceptedDraft(SOURCE);

        deleteFileBeforeItsContentIsRead(assetFileId);

        assertErrorType(
            () -> accept(sha256(SOURCE)), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testDraftDiffOfAFileDeletedBeforeItsContentIsRead() {
        long assetFileId = setAcceptedDraft(SOURCE);

        deleteFileBeforeItsContentIsRead(assetFileId);

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(appId), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testRunnableDraftOfAFileDeletedBeforeItsContentIsRead() {
        long assetFileId = setAcceptedDraft(SOURCE);

        deleteFileBeforeItsContentIsRead(assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testSetDraftOfAFileDeletedBeforeItsContentIsRead() {
        long assetFileId = createFile(SOURCE);

        deleteFileBeforeItsContentIsRead(assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testDraftWaitsForAPublicLinkBeingEnabled() throws Exception {
        long assetFileId = createFile(SOURCE);
        CountDownLatch commitLatch = new CountDownLatch(1);
        CountDownLatch publicLinkLatch = new CountDownLatch(1);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<?> publicLinkFuture = executorService.submit(
                () -> transactionTemplate.executeWithoutResult(transactionStatus -> {
                    assetFileFacade.enablePublicLink(assetFileId);

                    publicLinkLatch.countDown();

                    await(commitLatch);
                }));

            await(publicLinkLatch);

            Future<?> draftFuture = executorService.submit(
                () -> byteChefAppSourceFacade.setDraft(appId, assetFileId));

            awaitWaitingLock();

            assertThat(draftFuture).isNotDone();

            commitLatch.countDown();

            publicLinkFuture.get(10, TimeUnit.SECONDS);

            assertErrorType(
                () -> {
                    try {
                        draftFuture.get(10, TimeUnit.SECONDS);
                    } catch (ExecutionException executionException) {
                        throw executionException.getCause();
                    }
                }, AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED);
        } finally {
            commitLatch.countDown();
        }

        assertThat(getSourceAssetFileId()).isNull();
    }

    @Test
    void testAssetFileToolsAreRefusedForTheSourceOfAnAppOnly() {
        long assetFileId = createFile(SOURCE);
        long otherAssetFileId = createFile("other");

        assertThat(assetFileToolChangeGuard.fetchRefusal(assetFileId)).isEmpty();

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        when(permissionService.isAuthorizationSkipped()).thenReturn(true);
        when(projectService.fetchProject(WORKSPACE_ID)).thenReturn(Optional.of(new Project()));

        assertThat(assetFileToolChangeGuard.fetchRefusal(assetFileId)).hasValue(
            ("Asset file %s is the source of app %s, and this tool never changes it. Call buildByteChefAppUi, or " +
                "saveAppSource over MCP, with appId %s instead. Without these tools, ask the person to change the " +
                "app in AI Hub or to edit the file themselves.").formatted(assetFileId, appId, appId));
        assertThat(assetFileToolChangeGuard.fetchRefusal(otherAssetFileId)).isEmpty();

        assetFileFacade.updateContent(
            assetFileId, "text/jsx", new ByteArrayInputStream("edited".getBytes(StandardCharsets.UTF_8)));

        assertThat(readFile(assetFileId)).isEqualTo("edited");
    }

    @Test
    void testAssetFileToolsAreAllowedForAnAppRemovedFromTheDraft() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        appService.removeFromDraft(appId);

        assertThat(assetFileToolChangeGuard.fetchRefusal(assetFileId)).isEmpty();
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

            awaitWaitingLock();

            assertThat(publicLinkFuture).isNotDone();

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
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
        assertThat(byteChefAppSourceFacade.getDraftDiff(appId)).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(appInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testDraftDeletedByAWorkflowClearsSourceAssetFileId() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assetFileSystemFacade.deleteInWorkspace(assetFileId, WORKSPACE_ID, DEVELOPMENT);

        assertThat(getSourceAssetFileId()).isNull();
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @Test
    void testDeletingAnotherFileKeepsTheDraft() {
        long assetFileId = setAcceptedDraft(SOURCE);

        assetFileFacade.delete(createFile("other"));

        assertThat(getSourceAssetFileId()).isEqualTo(assetFileId);
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256(SOURCE));
    }

    @ParameterizedTest
    @EnumSource(Environment.class)
    void testRunnableDraftOfADeploymentRefused(Environment environment) {
        setAcceptedDraft(SOURCE);

        long otherAppInstanceId = insertAppInstance(appId, environment, AppHostingTarget.BYTECHEF);

        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(otherAppInstanceId), AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testSourceOfAnAppThatRunsElsewhereRefused() {
        long assetFileId = createFile(WORKSPACE_ID, DEVELOPMENT, SOURCE.getBytes(StandardCharsets.UTF_8));
        long standaloneAppId = createApp("standalone-app", WORKSPACE_ID);

        jdbcTemplate.update("UPDATE app SET kind = ? WHERE id = ?", AppKind.STANDALONE.ordinal(), standaloneAppId);

        assertErrorType(
            () -> byteChefAppSourceFacade.setDraft(standaloneAppId, assetFileId),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        App standaloneApp = appService.getApp(standaloneAppId);

        assertThat(standaloneApp.getSourceAssetFileId()).isNull();
        assertThat(byteChefAppSourceFacade.getDraftDiff(standaloneAppId)).isNull();
    }

    @Test
    void testSourceOfARemovedAppIsNotFound() {
        setAcceptedDraft(SOURCE);

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        appService.removeFromDraft(appId);

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(appId), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> byteChefAppSourceFacade.setDraft(appId, assetFileId), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testRunnableDraftOfAnUnknownInstanceOrAnotherHostingTargetDenied() {
        setAcceptedDraft(SOURCE);

        long selfHostedAppId = createApp("self-hosted-app", WORKSPACE_ID);
        long selfHostedAppInstanceId =
            insertAppInstance(selfHostedAppId, Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED);

        for (long deniedAppInstanceId : List.of(selfHostedAppInstanceId, 987654321L)) {
            assertThatThrownBy(() -> byteChefAppSourceFacade.getRunnableDraft(deniedAppInstanceId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Access denied");
        }
    }

    @Test
    void testFirstSaveCreatesDraftAndAcceptsIt() {
        acceptNeeds();

        String sha256 = byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

        AssetFile assetFile = assetFileFacade.findById(getSourceAssetFileId());

        assertThat(sha256).isEqualTo(sha256(SOURCE));
        assertThat(assetFile.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(assetFile.getName()).isEqualTo("requests-app.tsx");
        assertThat(assetFile.getSource()).isEqualTo(AssetFileSource.AI_GENERATED);
        assertThat(getRunnableSource()).isEqualTo(SOURCE);
        assertThat(isSourceUnread()).isTrue();

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.sourceUnread()).isTrue();
    }

    @Test
    void testFirstSaveNamesTheFileAfterTheApp() {
        assertThat(saveFirstSource("Requests: IT / Office")).isEqualTo("Requests_ IT _ Office.tsx");
        assertThat(saveFirstSource("Zahtjevi \u017eup.")).isEqualTo("Zahtjevi \u017eup.tsx");
        assertThat(saveFirstSource(" ...")).isEqualTo("App.tsx");
        assertThat(saveFirstSource("n".repeat(250))).isEqualTo("n".repeat(100) + ".tsx");
        assertThat(saveFirstSource("Requests? IT * Office")).isEqualTo("Requests_ IT _ Office-2.tsx");
    }

    @Test
    void testALaterSaveKeepsTheNameOfTheFile() {
        acceptNeeds();

        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));

        accept(sha256(SOURCE));

        byteChefAppSourceFacade.saveSource(appId, SOURCE + SOURCE, sha256(SOURCE));

        AssetFile assetFile = assetFileFacade.findById(getSourceAssetFileId());

        assertThat(assetFile.getName()).isEqualTo("app.jsx");
    }

    @Test
    void testSaveSourceStoresVersionAndAcceptsIt() {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        assertThat(save("B")).isEqualTo(sha256("B"));

        assertThat(getSourceAssetFileId()).isEqualTo(assetFileId);
        assertThat(assetFileFacade.getVersions(assetFileId)).hasSize(1);
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("B"));
        assertThat(getRunnableSource()).isEqualTo("B");
        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testSaveSourceRefusesUnacceptedDraft() {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        updateFile(assetFileId, "edited");

        for (String expectedSha256 : List.of(sha256("A"), sha256("edited"))) {
            assertErrorType(
                () -> byteChefAppSourceFacade.saveSource(appId, "B", expectedSha256),
                AppErrorType.SOURCE_NOT_ACCEPTED);
            assertErrorType(
                () -> byteChefAppSourceFacade.undo(appId, expectedSha256), AppErrorType.SOURCE_NOT_ACCEPTED);
        }

        assertThat(readFile(assetFileId)).isEqualTo("edited");
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
    }

    @Test
    void testSaveSourceRefusesADraftNobodyAccepted() {
        acceptNeeds();

        long assetFileId = createFile("written by a person");

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        assertErrorType(
            () -> byteChefAppSourceFacade.saveSource(appId, "B", null), AppErrorType.SOURCE_NOT_ACCEPTED);

        assertThat(readFile(assetFileId)).isEqualTo("written by a person");
    }

    @Test
    void testSaveSourceRefusesUnacceptedNeeds() {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        appDraftFacade.updateNeeds(appId, TABLE_NEEDS, NeedsAcceptance.LEAVE_UNACCEPTED);

        assertErrorType(() -> save("B"), AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        assertThat(readFile(assetFileId)).isEqualTo("A");
    }

    @Test
    void testSaveSourceRefusesStaleHash() {
        acceptNeeds();

        assertErrorType(
            () -> byteChefAppSourceFacade.saveSource(appId, "A", sha256("A")), AppErrorType.SOURCE_CHANGED);

        save("A");
        save("B");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        assertErrorType(
            () -> byteChefAppSourceFacade.saveSource(appId, "C", sha256("A")), AppErrorType.SOURCE_CHANGED);
        assertErrorType(() -> byteChefAppSourceFacade.saveSource(appId, "C", null), AppErrorType.SOURCE_CHANGED);
        assertErrorType(() -> byteChefAppSourceFacade.undo(appId, sha256("A")), AppErrorType.SOURCE_CHANGED);

        assertThat(readFile(assetFileId)).isEqualTo("B");
    }

    @Test
    void testSaveSourceOverLimitRefused() {
        acceptNeeds();

        assertErrorType(() -> save("č".repeat(MAX_SOURCE_BYTES / 2) + "a"), AppErrorType.SOURCE_TOO_LARGE);
        assertThat(getSourceAssetFileId()).isNull();

        String source = "č".repeat(MAX_SOURCE_BYTES / 2);

        assertThat(save(source)).isEqualTo(sha256(source));
    }

    @Test
    void testSaveSourceOfAnAppThatRunsElsewhereOrIsRemovedRefused() {
        acceptNeeds();
        save("A");
        save("B");

        jdbcTemplate.update("UPDATE app SET kind = ? WHERE id = ?", AppKind.STANDALONE.ordinal(), appId);

        assertErrorType(() -> save("C"), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(this::undo, AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        appService.removeFromDraft(appId);

        assertErrorType(() -> save("C"), AppErrorType.APP_NOT_FOUND);
        assertErrorType(this::undo, AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testSaveSourceAfterDraftFileWasDeleted() {
        acceptNeeds();
        save("A");

        long deletedAssetFileId = Objects.requireNonNull(getSourceAssetFileId());

        assetFileFacade.delete(deletedAssetFileId);

        assertErrorType(() -> byteChefAppSourceFacade.saveSource(appId, "B", null), AppErrorType.SOURCE_CHANGED);

        save("B");

        assertThat(getSourceAssetFileId()).isNotNull()
            .isNotEqualTo(deletedAssetFileId);
        assertThat(getRunnableSource()).isEqualTo("B");
    }

    @Test
    void testSaveSourceKeepsAFilesEditThatCommitsFirst() throws Exception {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        assertErrorType(
            () -> runWhileUncommitted(() -> updateFile(assetFileId, "edited"), () -> save("B")),
            AppErrorType.SOURCE_CHANGED);

        assertThat(readFile(assetFileId)).isEqualTo("edited");
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
    }

    @Test
    void testSaveSourceKeepsAFilesEditThatCommitsAfterTheDraftIsRead() {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        editFileBeforeItIsWritten(assetFileId, "edited");

        assertErrorType(() -> save("B"), AppErrorType.SOURCE_CHANGED);

        assertThat(readFile(assetFileId)).isEqualTo("edited");
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
    }

    @Test
    void testSecondOfTwoFirstSavesIsRefused() throws Exception {
        acceptNeeds();

        assertErrorType(
            () -> runWhileUncommitted(
                () -> save("A"), () -> byteChefAppSourceFacade.saveSource(appId, "B", null)),
            AppErrorType.SOURCE_CHANGED);

        assertThat(getRunnableSource()).isEqualTo("A");
        assertThat(assetFileFacade.findAllByWorkspaceIdAndEnvironment(WORKSPACE_ID, DEVELOPMENT, List.of()))
            .hasSize(1);
    }

    @Test
    void testDeletingTheDraftFileAndAWaitingSaveBothEnd() throws Exception {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        assertErrorType(
            () -> runWhileUncommitted(() -> assetFileFacade.delete(assetFileId), () -> save("B")),
            AppErrorType.SOURCE_FILE_NOT_FOUND);

        assertThat(getSourceAssetFileId()).isNull();
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
    }

    @Test
    void testSaveAndUndoAreAuditedWithTheHash() {
        acceptNeeds();
        save("A");
        save("B");
        undo();

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        verify(appAuditPublisher).publishAfterCommit(
            AppAuditEvent.APP_SOURCE_SAVED, appId, Map.of("assetFileId", assetFileId, "sha256", sha256("A")));
        verify(appAuditPublisher).publishAfterCommit(
            AppAuditEvent.APP_SOURCE_SAVED, appId, Map.of("assetFileId", assetFileId, "sha256", sha256("B")));
        verify(appAuditPublisher).publishAfterCommit(
            AppAuditEvent.APP_SOURCE_UNDONE, appId, Map.of("assetFileId", assetFileId, "sha256", sha256("A")));
    }

    @Test
    void testSaveThatIsRolledBackIsNotAudited() {
        acceptNeeds();
        save("A");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(transactionStatus -> {
            save("B");

            throw new IllegalStateException("The caller fails");
        })).hasMessage("The caller fails");

        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
        assertThat(
            applicationEvents.stream(AuditApplicationEvent.class)
                .map(AuditApplicationEvent::getAuditEvent)
                .filter(auditEvent -> Objects.equals(auditEvent.getType(), AppAuditEvent.APP_SOURCE_SAVED.name()))
                .map(auditEvent -> auditEvent.getData()
                    .get("sha256"))).containsExactly(sha256("A"));
    }

    @Test
    void testAcceptKeepsUnread() {
        acceptNeeds();
        save("first line\nsecond line");

        updateFile(Objects.requireNonNull(getSourceAssetFileId()), "changed line\nsecond line");
        accept(sha256("changed line\nsecond line"));

        assertThat(isSourceUnread()).isTrue();

        appDraftFacade.updateNeeds(appId, TABLE_NEEDS, NeedsAcceptance.LEAVE_UNACCEPTED);

        AppDraftDTO appDraft = appDraftFacade.accept(
            appId, sha256("changed line\nsecond line"), sha256("changed line\nsecond line"),
            AppNeedRules.hashWithSchemas(TABLE_NEEDS));

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.sourceUnread()).isTrue();
        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testAcceptRefusesATextComparedWithAnotherAcceptedSource() {
        long assetFileId = setAcceptedDraft("A");

        save("X");
        updateFile(assetFileId, "Y");

        ByteChefAppSourceDiffDTO shownDiff = getDraftDiff();

        assertThat(shownDiff.acceptedSha256()).isEqualTo(sha256("X"));

        updateFile(assetFileId, "X");
        save("A");

        assertThat(isSourceUnread()).isFalse();

        updateFile(assetFileId, "Y");

        assertErrorType(
            () -> accept(shownDiff.currentSha256(), shownDiff.acceptedSha256()), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
        assertThat(
            jdbcTemplate.queryForList(
                "SELECT sha256 FROM app_accepted_source WHERE app_id = ? AND source_read = TRUE", String.class, appId))
                    .containsExactly(sha256("A"));

        updateFile(assetFileId, "A");
        save("Y");

        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testAcceptWithoutTheAcceptedSourceRefusedOnceSomethingIsAccepted() {
        long assetFileId = setAcceptedDraft("A");

        updateFile(assetFileId, "B");

        assertErrorType(() -> accept(sha256("B"), null), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("A"));
    }

    @Test
    void testFirstAcceptRefusesAnAcceptedSourceThatDoesNotExist() {
        byteChefAppSourceFacade.setDraft(appId, createFile("A"));

        assertErrorType(() -> accept(sha256("A"), sha256("B")), AppErrorType.SOURCE_CHANGED);

        assertThat(getAcceptedSourceHash()).isNull();
    }

    @Test
    void testAcceptOfAppWithoutAssistantTextStaysRead() {
        long assetFileId = setAcceptedDraft("A");

        assertThat(isSourceUnread()).isFalse();

        updateFile(assetFileId, "B");
        accept(sha256("B"));

        assertThat(isSourceUnread()).isFalse();
    }

    @Test
    void testSettingADraftKeepsUnread() {
        acceptNeeds();
        save("A");

        byteChefAppSourceFacade.setDraft(appId, createFile("A"));

        assertThat(getRunnableSource()).isEqualTo("A");
        assertThat(isSourceUnread()).isTrue();

        byteChefAppSourceFacade.setDraft(appId, createFile("B"));
        accept(sha256("B"));

        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testOnlyTheLatestPublishedSourceIsRead() {
        acceptNeeds();
        createAppVersion(1, "A");
        createAppVersion(2, "B");

        save("A");

        assertThat(isSourceUnread()).isTrue();

        save("B");

        assertThat(isSourceUnread()).isFalse();
    }

    @Test
    void testSavingAReadTextAgainStaysRead() {
        acceptNeeds();
        save("A");

        appService.acknowledgeSource(appId, sha256("A"));

        save("B");

        assertThat(isSourceUnread()).isTrue();

        save("A");

        assertThat(isSourceUnread()).isFalse();
    }

    @Test
    void testUndoWalksBack() {
        acceptNeeds();
        save("A");
        save("B");
        save("C");

        assertThat(undo()).isEqualTo(sha256("B"));
        assertThat(getRunnableSource()).isEqualTo("B");
        assertThat(undo()).isEqualTo(sha256("A"));
        assertThat(getRunnableSource()).isEqualTo("A");
        assertThat(isSourceUnread()).isTrue();
        assertThatThrownBy(this::undo).hasMessageContaining("no earlier accepted source");
        assertThat(getRunnableSource()).isEqualTo("A");
    }

    @Test
    void testUndoAfterNewSaveSkipsUndoneSource() {
        acceptNeeds();
        save("A");
        save("B");
        undo();
        save("C");

        assertThat(undo()).isEqualTo(sha256("A"));
        assertThat(getRunnableSource()).isEqualTo("A");
    }

    @Test
    void testUndoAfterSavingAnUndoneSourceAgain() {
        acceptNeeds();
        save("A");
        save("B");
        undo();
        save("B");

        assertThat(undo()).isEqualTo(sha256("A"));
        assertThatThrownBy(this::undo).hasMessageContaining("no earlier accepted source");
    }

    @Test
    void testUndoNeverGoesInCircles() {
        acceptNeeds();
        save("A");
        save("B");
        save("A");

        assertThatThrownBy(this::undo).hasMessageContaining("no earlier accepted source");
        assertThat(getRunnableSource()).isEqualTo("A");
    }

    @Test
    void testUndoNeverAcceptsForeignText() {
        acceptNeeds();
        save("A");

        long assetFileId = Objects.requireNonNull(getSourceAssetFileId());

        updateFile(assetFileId, "edited");
        updateFile(assetFileId, "A");
        save("B");
        updateFile(assetFileId, "edited again");
        updateFile(assetFileId, "B");

        assertThat(undo()).isEqualTo(sha256("A"));
        assertThat(getRunnableSource()).isEqualTo("A");
    }

    @Test
    void testUndoRefusedWhenVersionIsGone() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxVersionsPerFile(1);

        acceptNeeds();
        save("A");
        save("B");
        save("C");
        undo();

        assertThatThrownBy(this::undo).hasMessageContaining("no longer stored");
        assertThat(getRunnableSource()).isEqualTo("B");

        assetFileFacade.delete(getSourceAssetFileId());

        assertThatThrownBy(this::undo).hasMessageContaining("no longer stored");
        assertThat(getAcceptedSourceHash()).isEqualTo(sha256("B"));
    }

    @Test
    void testUndoKeepsNeeds() {
        acceptNeeds();
        save("A");
        appDraftFacade.updateNeeds(appId, TABLE_NEEDS);
        save("B");
        undo();

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.needs()).isEqualTo(TABLE_NEEDS);
        assertThat(appDraft.acceptedNeeds()).isEqualTo(TABLE_NEEDS);

        save("C");
        appDraftFacade.updateNeeds(appId, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED);
        undo();

        appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
        assertThat(appDraft.acceptedNeeds()).isEqualTo(TABLE_NEEDS);
        assertThat(appDraft.sourceAccepted()).isTrue();
    }

    @Test
    void testUndoToTextNobodyReadIsUnread() {
        acceptNeeds();
        save("A");
        save("B");

        appService.acknowledgeSource(appId, sha256("B"));

        assertThat(isSourceUnread()).isFalse();

        undo();

        assertThat(isSourceUnread()).isTrue();
    }

    @Test
    void testUndoToTextAPersonAcceptedIsRead() {
        setAcceptedDraft("A");
        save("B");

        assertThat(isSourceUnread()).isTrue();

        undo();

        assertThat(isSourceUnread()).isFalse();
    }

    @Test
    void testUndoToTextAcceptedBeforeTheHistoryExisted() {
        setAcceptedDraft("A");

        jdbcTemplate.update("DELETE FROM app_accepted_source WHERE app_id = ?", appId);

        save("B");

        assertThat(undo()).isEqualTo(sha256("A"));
        assertThat(isSourceUnread()).isFalse();
        assertThatThrownBy(this::undo).hasMessageContaining("no earlier accepted source");
    }

    @Test
    void testAcknowledgeSourceTakesTheAcceptedTextOnly() {
        acceptNeeds();

        assertErrorType(() -> appService.acknowledgeSource(appId, sha256("A")), AppErrorType.SOURCE_CHANGED);

        save("A");
        save("B");

        assertErrorType(() -> appService.acknowledgeSource(appId, sha256("A")), AppErrorType.SOURCE_CHANGED);
        assertThat(isSourceUnread()).isTrue();

        App app = appService.acknowledgeSource(appId, sha256("B"));

        assertThat(app.isSourceUnread()).isFalse();
        assertThat(isSourceUnread()).isFalse();
        assertThat(
            jdbcTemplate.queryForList(
                "SELECT sha256 FROM app_accepted_source WHERE app_id = ? AND source_read = TRUE", String.class, appId))
                    .containsExactly(sha256("B"));
    }

    private void acceptNeeds() {
        appDraftFacade.updateNeeds(appId, AppNeeds.empty());
    }

    private void accept(String sourceSha256) {
        accept(sourceSha256, getAcceptedSourceHash());
    }

    private void accept(String sourceSha256, @Nullable String acceptedSourceSha256) {
        appDraftFacade.accept(
            appId, sourceSha256, acceptedSourceSha256, AppNeedRules.hashWithSchemas(AppNeeds.empty()));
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
        app.setProjectId(workspaceId);

        App createdApp = appService.create(app);

        return Objects.requireNonNull(createdApp.getId());
    }

    private void createAppVersion(int projectVersion, String source) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setProjectVersion(projectVersion);
        appVersion.setRuntimeMajorVersion(1);
        appVersion.setSourceFile(new FileEntry("app.jsx", "base64:///app_sources/app.jsx"));
        appVersion.setSourceHash(sha256(source));

        appVersionService.create(appVersion);
    }

    private long insertAppInstance(long appId, Environment environment, AppHostingTarget hostingTarget) {
        AppTestFixture appTestFixture = new AppTestFixture(
            appInstanceService, appService, appVersionService, jdbcTemplate);

        AppInstance createdInstance = appTestFixture.insertAppInstance(appId, environment, hostingTarget);

        return Objects.requireNonNull(createdInstance.getId());
    }

    private long createPreview(long appId) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);
        appInstance.setOwnerUserId(USER_ID);
        appInstance.setUserAuthMode(AppUserAuthMode.NONE);
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        AppInstance createdInstance = appInstanceService.create(appInstance);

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

    private void deleteFileBeforeItsContentIsRead(long assetFileId) {
        AtomicInteger membershipChecks = new AtomicInteger();
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenAnswer(invocation -> {
            if (membershipChecks.incrementAndGet() == 2) {
                transactionTemplate.executeWithoutResult(
                    transactionStatus -> jdbcTemplate.update("DELETE FROM asset_file WHERE id = ?", assetFileId));
            }

            return List.of(newWorkspace(WORKSPACE_ID));
        });
    }

    private void editFileBeforeItIsWritten(long assetFileId, String source) {
        AtomicInteger membershipChecks = new AtomicInteger();
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenAnswer(invocation -> {
            if (membershipChecks.incrementAndGet() == 4) {
                transactionTemplate.executeWithoutResult(transactionStatus -> updateFile(assetFileId, source));
            }

            return List.of(newWorkspace(WORKSPACE_ID));
        });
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

    private String getRunnableSource() {
        ByteChefAppSourceDTO runnableDraft = byteChefAppSourceFacade.getRunnableDraft(appInstanceId);

        return runnableDraft.source();
    }

    private @Nullable Long getSourceAssetFileId() {
        App app = appService.getApp(appId);

        return app.getSourceAssetFileId();
    }

    private boolean isSourceUnread() {
        App app = appService.getApp(appId);

        return app.isSourceUnread();
    }

    private static Workspace newWorkspace(long id) {
        Workspace workspace = new Workspace();

        workspace.setId(id);

        return workspace;
    }

    private String readFile(long assetFileId) {
        try (InputStream inputStream = assetFileFacade.downloadContent(assetFileId)) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private String saveFirstSource(String appName) {
        appId = createApp(appName, WORKSPACE_ID);
        appInstanceId = createPreview(appId);

        acceptNeeds();

        byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

        AssetFile assetFile = assetFileFacade.findById(getSourceAssetFileId());

        return assetFile.getName();
    }

    private void awaitWaitingLock() {
        Awaitility.await()
            .atMost(10, TimeUnit.SECONDS)
            .until(this::isLockWaitedFor);
    }

    private boolean isLockWaitedFor() {
        Integer count = jdbcTemplate.queryForObject(
            """
                SELECT count(*) FROM pg_locks waiting WHERE NOT waiting.granted AND (
                    (waiting.locktype = 'advisory'
                        AND waiting.classid::bigint = hashtext('app_source_asset_file')::bigint & 4294967295)
                    OR EXISTS (
                        SELECT 1 FROM pg_locks held WHERE held.pid = waiting.pid
                            AND held.relation IN ('app'::regclass, 'asset_file'::regclass)))
                """,
            Integer.class);

        return Objects.requireNonNull(count) > 0;
    }

    private void runWhileUncommitted(Runnable runnable, Runnable waitingRunnable) throws Throwable {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> waitingFuture = transactionTemplate.execute(transactionStatus -> {
                runnable.run();

                Future<?> future = executorService.submit(waitingRunnable);

                awaitWaitingLock();

                assertThat(future).isNotDone();

                return future;
            });

            Objects.requireNonNull(waitingFuture)
                .get(10, TimeUnit.SECONDS);
        } catch (ExecutionException executionException) {
            throw executionException.getCause();
        }
    }

    private String save(String source) {
        return byteChefAppSourceFacade.saveSource(appId, source, getAcceptedSourceHash());
    }

    private long setAcceptedDraft(String source) {
        long assetFileId = createFile(source);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        accept(sha256(source));

        return assetFileId;
    }

    private void setMaxFileSizeBytes(long maxFileSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        file.setMaxSizeBytes(maxFileSizeBytes);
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

    private String undo() {
        return byteChefAppSourceFacade.undo(appId, Objects.requireNonNull(getAcceptedSourceHash()));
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
