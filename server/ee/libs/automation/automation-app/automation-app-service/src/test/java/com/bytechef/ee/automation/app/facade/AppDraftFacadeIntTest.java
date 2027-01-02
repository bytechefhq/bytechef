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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.file.storage.AssetFileFileStorage;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsUpdateDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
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
        AppIntTestConfiguration.class, AppDraftFacadeIntTest.AssetFileConfiguration.class
    },
    properties = "bytechef.asset-file.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class AppDraftFacadeIntTest {

    private static final String AGENT_UUID = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0004";
    private static final String CLOSED_SCHEMA = """
        {"type": "object", "properties": {"item": {"type": "string"}}, "additionalProperties": false}""";
    private static final Map<String, ColumnType> COLUMNS = Map.of(
        "item", ColumnType.STRING, "requester", ColumnType.STRING, "status", ColumnType.STRING);
    private static final String FIRST_COMMIT = "a".repeat(40);
    private static final String OPEN_SCHEMA = """
        {"type": "object", "properties": {"item": {"type": "string"}}}""";
    private static final UUID OTHER_PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0002");
    private static final long OTHER_PROJECT_ID = 2L;
    private static final long PROJECT_ID = 1L;
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
    private static final String SECOND_COMMIT = "b".repeat(64);
    private static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    private static final long USER_ID = 1L;
    private static final String WORKFLOW_UUID = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0003";
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @MockitoSpyBean
    private AppFileStorage appFileStorage;

    @Autowired
    private ApplicationProperties applicationProperties;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AssetFileFacade assetFileFacade;

    @MockitoSpyBean
    private AssetFileFileStorage assetFileFileStorage;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private ResourceVisibilityResolver resourceVisibilityResolver;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceFacade workspaceFacade;

    private long appId;
    private long standaloneAppId;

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

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenReturn(List.of(workspace));

        stubProject(PROJECT_ID, PROJECT_UUID, WORKSPACE_ID);
        stubProject(OTHER_PROJECT_ID, OTHER_PROJECT_UUID, WORKSPACE_ID);

        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of("APP_MANAGE"));

        stubVisibleProjectIds(Set.of(PROJECT_ID, OTHER_PROJECT_ID));
        stubWorkflow("newWorkflowCall", CLOSED_SCHEMA);
        stubAgent("Order helper");
        stubAgentView(true);

        appId = createApp("requests-app", AppKind.BYTECHEF);
        standaloneAppId = createApp("customer-portal", AppKind.STANDALONE);
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM workspace");

        Mockito.reset(
            appAuditPublisher, appFileStorage, assetFileFileStorage, permissionService, projectService,
            projectWorkflowService,
            resourceVisibilityResolver, userService, workflowService, workspaceFacade);
    }

    @Test
    void testNewAppHasNoNeedsAndIsNotAccepted() {
        AppDraftDTO appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
        assertThat(appDraft.needsSha256()).isEqualTo(AppNeedRules.hash(AppNeeds.empty()));
        assertThat(appDraft.acceptedNeeds()).isNull();
        assertThat(appDraft.accepted()).isFalse();
        assertThat(appDraft.acceptedDate()).isNull();
    }

    @Test
    void testAcceptWithoutNeeds() {
        AppDraftDTO appDraft =
            appDraftFacade.accept(standaloneAppId, null, null, AppNeedRules.hashWithSchemas(AppNeeds.empty()));

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.acceptedNeeds()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testCommitBelongsToTheNeedsItWasSetWith() {
        appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("sendMessage"));

        assertThat(appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT))
            .isEqualTo(new AppCommitDTO("main", FIRST_COMMIT, true));

        AppDraftDTO appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);

        AppNeeds widerNeeds = connectionNeeds("sendMessage", "deleteMessage");

        appDraftFacade.updateNeeds(standaloneAppId, widerNeeds, NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(appDraftFacade.setCommit(standaloneAppId, "release", SECOND_COMMIT))
            .isEqualTo(new AppCommitDTO("release", SECOND_COMMIT, false));

        appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.accepted()).isFalse();
        assertThat(appDraft.gitRef()).isEqualTo("release");
        assertThat(appDraft.gitCommitSha()).isEqualTo(SECOND_COMMIT);
        assertThat(appDraft.acceptedGitRef()).isEqualTo("main");
        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(appDraft.acceptedNeeds()).isEqualTo(connectionNeeds("sendMessage"));

        appDraft = appDraftFacade.accept(standaloneAppId, null, null, appDraft.needsWithSchemasSha256());

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.acceptedNeeds()).isEqualTo(widerNeeds);
        assertThat(appDraft.acceptedGitRef()).isEqualTo("release");
        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(SECOND_COMMIT);
    }

    @Test
    void testACommitWithoutARefKeepsTheRefOfTheDraft() {
        appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("sendMessage"));

        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        assertThat(appDraftFacade.setCommit(standaloneAppId, null, SECOND_COMMIT))
            .isEqualTo(new AppCommitDTO("main", SECOND_COMMIT, true));
        assertThat(appDraftFacade.setCommit(standaloneAppId, " ", FIRST_COMMIT))
            .isEqualTo(new AppCommitDTO(null, FIRST_COMMIT, true));
    }

    @Test
    void testCommitWaitsForTheFirstAcceptance() {
        appDraftFacade.setCommit(standaloneAppId, null, FIRST_COMMIT);

        AppDraftDTO appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.gitCommitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(appDraft.acceptedGitCommitSha()).isNull();

        appDraft = appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("sendMessage"));

        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(FIRST_COMMIT);
    }

    @Test
    void testChangedSchemaStaysWithTheAcceptedCommit() {
        WorkflowNeed workflowNeed = new WorkflowNeed(OTHER_PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object"), null);
        WorkflowNeed changedWorkflowNeed = new WorkflowNeed(
            OTHER_PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object", "title", "Request"), null);

        appDraftFacade.updateNeeds(standaloneAppId, workflowNeeds(workflowNeed));
        appDraftFacade.setCommit(standaloneAppId, "main", FIRST_COMMIT);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            standaloneAppId, workflowNeeds(changedWorkflowNeed), NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(appDraft.accepted()).isTrue();

        appDraftFacade.setCommit(standaloneAppId, "main", SECOND_COMMIT);
        appDraft = appDraftFacade.updateNeeds(
            standaloneAppId,
            new AppNeeds(
                Map.of("approve", changedWorkflowNeed, "reject", changedWorkflowNeed), Map.of(), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(appDraft.accepted()).isFalse();
        assertThat(appDraft.acceptedNeeds()).isEqualTo(workflowNeeds(changedWorkflowNeed));
        assertThat(appDraft.acceptedGitCommitSha()).isEqualTo(SECOND_COMMIT);
    }

    @Test
    void testStorageErrorInTheAnswerKeepsTheSavedNeeds() {
        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));

        jdbcTemplate.update("UPDATE asset_file SET file = replace(file, 'base64://', 'missing://')");

        AppNeeds needs = tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of()));

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, needs);

        assertThat(appDraft.needs()).isEqualTo(needs);
        assertThat(appDraft.sourceSha256()).isNull();

        App app = appService.getApp(appId);

        assertThat(app.getNeeds()).isEqualTo(needs);
        assertThat(app.getAcceptedNeeds()).isEqualTo(needs);
    }

    @Test
    void testDraftFileIsReadWithoutASecondConnection() throws SQLException {
        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));

        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);

        List<Integer> activeConnectionCounts = new ArrayList<>();

        doAnswer(invocation -> {
            HikariPoolMXBean hikariPoolMXBean = hikariDataSource.getHikariPoolMXBean();

            activeConnectionCounts.add(hikariPoolMXBean.getActiveConnections());

            return invocation.callRealMethod();
        }).when(assetFileFileStorage)
            .getInputStream(any());

        AppNeeds needs = tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of()));

        appDraftFacade.getDraft(appId);
        appDraftFacade.updateNeeds(appId, needs);
        appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(activeConnectionCounts).containsExactly(1, 1, 1);
    }

    @Test
    void testNeedsAreSavedInTheTransactionOfTheCaller() {
        AppNeeds needs = connectionNeeds("sendMessage");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        AppDraftDTO appDraft = transactionTemplate.execute(transactionStatus -> {
            appService.lockApp(standaloneAppId);

            AppDraftDTO savedAppDraft = appDraftFacade.updateNeeds(standaloneAppId, needs);

            transactionStatus.setRollbackOnly();

            return savedAppDraft;
        });

        assertThat(appDraft.needs()).isEqualTo(needs);

        App app = appService.getApp(standaloneAppId);

        assertThat(app.getNeeds()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testSavingNeedsInStudioAcceptsThem() {
        AppDraftDTO standaloneAppDraft =
            appDraftFacade.updateNeeds(standaloneAppId, connectionNeeds("sendMessage"));

        assertThat(standaloneAppDraft.accepted()).isTrue();
        assertThat(standaloneAppDraft.acceptedNeeds()).isEqualTo(connectionNeeds("sendMessage"));
        assertThat(standaloneAppDraft.acceptedDate()).isNotNull();

        byteChefAppSourceFacade.setDraft(appId, createFile(SOURCE));

        AppNeeds tableNeeds = tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of()));

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, tableNeeds);

        assertThat(appDraft.needsAccepted()).isTrue();
        assertThat(appDraft.sourceAccepted()).isFalse();
        assertThat(appDraft.accepted()).isFalse();
        assertThat(appDraft.acceptedSourceSha256()).isNull();
        assertThat(appDraftFacade.getDraft(appId)).isEqualTo(appDraft);
    }

    @Test
    void testChangingOnlyTheNeedsKeepsAnAcceptedAppAccepted() {
        acceptSource(SOURCE);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            appId, tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of())));

        assertThat(appDraft.accepted()).isTrue();
    }

    @Test
    void testNeedsSavedWithoutAcceptingWaitForSomeone() {
        acceptSource(SOURCE);

        AppNeeds needs = tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of()));

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(appDraft.needs()).isEqualTo(needs);
        assertThat(appDraft.acceptedNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(appDraft.needsAccepted()).isFalse();
        assertThat(appDraft.sourceAccepted()).isTrue();
        assertThat(appDraft.accepted()).isFalse();

        appDraft = appDraftFacade.updateNeeds(appId, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(appDraft.accepted()).isTrue();
    }

    @Test
    void testAcceptRefusesWhatChangedSinceItWasShown() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        AppDraftDTO shownAppDraft = appDraftFacade.getDraft(appId);

        String shownSourceSha256 = Objects.requireNonNull(shownAppDraft.sourceSha256());

        appDraftFacade.updateNeeds(
            appId, tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of())),
            NeedsAcceptance.LEAVE_UNACCEPTED);

        assertErrorType(
            () -> appDraftFacade.accept(appId, shownSourceSha256, null, shownAppDraft.needsWithSchemasSha256()),
            AppErrorType.SOURCE_CHANGED);

        AppDraftDTO changedAppDraft = appDraftFacade.getDraft(appId);

        updateFile(assetFileId, "changed after the review");

        assertErrorType(
            () -> appDraftFacade.accept(appId, shownSourceSha256, null, changedAppDraft.needsWithSchemasSha256()),
            AppErrorType.SOURCE_CHANGED);
        assertErrorType(
            () -> appDraftFacade.accept(appId, null, null, changedAppDraft.needsWithSchemasSha256()),
            AppErrorType.SOURCE_CHANGED);
        assertErrorType(
            () -> appDraftFacade.accept(
                standaloneAppId, null, null, AppNeedRules.hashWithSchemas(connectionNeeds("sendMessage"))),
            AppErrorType.SOURCE_CHANGED);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.acceptedNeeds()).isNull();
        assertThat(appDraft.acceptedSourceSha256()).isNull();

        verify(appFileStorage, never()).storeSource(any());
        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DRAFT_ACCEPTED), anyLong(), any());
    }

    @Test
    void testAcceptCoversTheSourceAndTheNeeds() {
        long assetFileId = createFile(SOURCE);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        AppNeeds needs = tableNeeds(newTableNeed(COLUMNS, null, List.of("item"), Map.of()));

        appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);

        AppDraftDTO appDraft = appDraftFacade.accept(appId, sha256(SOURCE), null, AppNeedRules.hashWithSchemas(needs));

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.acceptedNeeds()).isEqualTo(needs);
        assertThat(appDraft.acceptedSourceSha256()).isEqualTo(sha256(SOURCE));
        assertThat(appDraft.acceptedDate()).isNotNull();

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DRAFT_ACCEPTED, appId,
            Map.of("assetFileId", assetFileId, "needsSha256", AppNeedRules.hash(needs), "sha256", sha256(SOURCE)));
    }

    @Test
    void testAcceptOfAStandaloneAppRefusesASource() {
        assertErrorType(
            () -> appDraftFacade.accept(standaloneAppId, sha256(SOURCE), null,
                AppNeedRules.hashWithSchemas(AppNeeds.empty())),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDraftFacade.accept(
                standaloneAppId, null, sha256(SOURCE), AppNeedRules.hashWithSchemas(AppNeeds.empty())),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        AppDraftDTO appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.accepted()).isFalse();
    }

    @Test
    void testAcceptWithoutASourceDraftRefused() {
        assertErrorType(
            () -> appDraftFacade.accept(appId, sha256(SOURCE), null, AppNeedRules.hashWithSchemas(AppNeeds.empty())),
            AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testAcceptedSourceSurvivesDeletingTheDraftFile() {
        long assetFileId = acceptSource(SOURCE);

        assetFileFacade.delete(assetFileId);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.sourceSha256()).isNull();
        assertThat(appDraft.accepted()).isFalse();
        assertThat(appDraft.acceptedSourceSha256()).isEqualTo(sha256(SOURCE));
        assertThat(readAcceptedSource()).isEqualTo(SOURCE);
    }

    @Test
    void testAcceptingAgainDeletesTheReplacedCopyAfterTheCommit() {
        long assetFileId = acceptSource(SOURCE);

        FileEntry replacedSourceFile = getAcceptedSourceFile();

        updateFile(assetFileId, "second");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appDraftFacade.accept(appId, sha256("second"), sha256(SOURCE),
                AppNeedRules.hashWithSchemas(AppNeeds.empty()));

            verify(appFileStorage, never()).deleteSource(any());
        });

        verify(appFileStorage).deleteSource(replacedSourceFile);

        assertThat(readAcceptedSource()).isEqualTo("second");
    }

    @Test
    void testRolledBackAcceptanceKeepsTheOldCopyAndDeletesTheNewOne() {
        long assetFileId = acceptSource(SOURCE);

        updateFile(assetFileId, "second");

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appDraftFacade.accept(appId, sha256("second"), sha256(SOURCE),
                AppNeedRules.hashWithSchemas(AppNeeds.empty()));

            transactionStatus.setRollbackOnly();
        });

        FileEntry acceptedSourceFile = getAcceptedSourceFile();

        verify(appFileStorage, never()).deleteSource(acceptedSourceFile);
        verify(appFileStorage).deleteSource(any());

        assertThat(readAcceptedSource()).isEqualTo(SOURCE);
    }

    @Test
    void testNeedRefusesWhatBindingsRefuseToday() {
        assertTableNeedRefused(
            newTableNeed(
                Map.of("item", ColumnType.STRING, "customer", ColumnType.LINK), null, List.of("item"), Map.of()));
        assertTableNeedRefused(newTableNeed(COLUMNS, "requester", List.of("item", "requester"), Map.of()));
        assertTableNeedRefused(newTableNeed(Map.of("Item", ColumnType.STRING), null, List.of("Item"), Map.of()));
        assertTableNeedRefused(newTableNeed(Map.of("id", ColumnType.NUMBER), null, List.of(), Map.of()));
        assertTableNeedRefused(newTableNeed(COLUMNS, null, List.of("price"), Map.of()));
        assertTableNeedRefused(
            newTableNeed(
                COLUMNS, null, List.of(),
                Map.of("status", new AppServerSetValue(AppServerSetValueType.NOW, null))));
        assertTableNeedRefused(new TableNeed("stock", COLUMNS, Set.of(), null, List.of(), Map.of()));

        TableNeed writingNeed = newTableNeed(COLUMNS, null, List.of("requester"), Map.of());
        TableNeed ownedNeed = newTableNeed(COLUMNS, "requester", List.of("item"), Map.of());

        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                appId, new AppNeeds(Map.of(), Map.of("all", writingNeed, "own", ownedNeed), Map.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);

        stubWorkflow("newWorkflowCall", OPEN_SCHEMA);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, workflowNeeds(PROJECT_UUID)),
            AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                appId, workflowNeeds(new WorkflowNeed(
                    OTHER_PROJECT_UUID, WORKFLOW_UUID, JsonUtils.readMap(OPEN_SCHEMA, Object.class), null))),
            AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage")),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                appId,
                new AppNeeds(
                    Map.of(), Map.of(), Map.of(),
                    Map.of("billing", new ApiCollectionNeed("billing", List.of("GET /invoices"))))),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testAStandaloneAppNeedsATableAConnectionAndAWorkflow() {
        stubWorkflow("newWorkflowCall", OPEN_SCHEMA);

        AppNeeds workflowNeeds = workflowNeeds(PROJECT_UUID);
        AppNeeds connectionNeeds = connectionNeeds("sendMessage");
        TableNeed tableNeed = new TableNeed(
            "Stock", COLUMNS, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("item"),
            Map.of());

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            standaloneAppId,
            new AppNeeds(
                workflowNeeds.workflows(), Map.of("stock", tableNeed), connectionNeeds.connections(), Map.of()));

        AppNeeds expectedNeeds = new AppNeeds(
            workflowNeeds.workflows(), Map.of("stock", newTableNeed(COLUMNS, null, List.of("item"), Map.of())),
            connectionNeeds.connections(), Map.of());

        App app = appService.getApp(standaloneAppId);

        assertThat(appDraft.accepted()).isTrue();
        assertThat(appDraft.needs()).isEqualTo(expectedNeeds);
        assertThat(app.getAcceptedNeeds()).isEqualTo(expectedNeeds);
    }

    @Test
    void testATableNeedOfAStandaloneAppIsCheckedLikeOneOfAByteChefApp() {
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                standaloneAppId, tableNeeds(newTableNeed(COLUMNS, null, List.of("price"), Map.of()))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                standaloneAppId,
                tableNeeds(newTableNeed(COLUMNS, "requester", List.of("item", "requester"), Map.of()))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);

        AppDraftDTO appDraft = appDraftFacade.getDraft(standaloneAppId);

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testAFileColumnOfALinkedTableIsRefusedForBothKindsOfApps() {
        TableNeed tableNeed = new TableNeed(
            "stock", Map.of("customer", ColumnType.LINK), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of(),
            Map.of(
                "customer",
                new LinkNeed("customers", Map.of("name", ColumnType.STRING, "photo", ColumnType.FILE), "name")));

        for (long refusedAppId : List.of(appId, standaloneAppId)) {
            assertErrorType(
                () -> appDraftFacade.updateNeeds(refusedAppId, tableNeeds(tableNeed)),
                AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
        }
    }

    @Test
    void testOpenSchemaIsFineForAStandaloneApp() {
        stubWorkflow("newWorkflowCall", OPEN_SCHEMA);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(standaloneAppId, workflowNeeds(PROJECT_UUID));

        assertThat(appDraft.accepted()).isTrue();
    }

    @Test
    void testWorkflowOfTheProjectMustBeInItsDraftAndCallable() {
        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, workflowNeeds(PROJECT_UUID));

        assertThat(appDraft.needs()).isEqualTo(workflowNeeds(PROJECT_UUID));

        stubWorkflow("manual", CLOSED_SCHEMA);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, workflowNeeds(PROJECT_UUID)),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);

        when(projectWorkflowService.fetchProjectWorkflow(anyLong(), anyInt(), anyString()))
            .thenReturn(Optional.empty());

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, workflowNeeds(PROJECT_UUID)),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                appId, workflowNeeds(new WorkflowNeed(PROJECT_UUID, "approve", null, null))),
            AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
    }

    @Test
    void testStoredWorkflowThatLeftTheDraftIsKeptOnlyWhenAskedFor() {
        NeedsAcceptance keepRemoved = NeedsAcceptance.ACCEPT_KEEPING_REMOVED_WORKFLOWS;
        AppNeeds needs = workflowNeeds(PROJECT_UUID);

        appDraftFacade.updateNeeds(appId, needs);

        stubWorkflow("manual", CLOSED_SCHEMA);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, needs, keepRemoved), AppErrorType.APP_WORKFLOW_NOT_BINDABLE);

        when(projectWorkflowService.fetchProjectWorkflow(anyLong(), anyInt(), anyString()))
            .thenReturn(Optional.empty());

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, needs, keepRemoved);

        assertThat(appDraft.needs()).isEqualTo(needs);
        assertThat(appDraft.needsAccepted()).isTrue();

        appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, needs, keepRemoved), AppErrorType.APP_WORKFLOW_NOT_BINDABLE);
    }

    @Test
    void testWorkflowOfAnotherProjectIsRecordedOnly() {
        when(projectWorkflowService.fetchProjectWorkflow(anyLong(), anyInt(), anyString()))
            .thenReturn(Optional.empty());

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, workflowNeeds(OTHER_PROJECT_UUID));

        assertThat(appDraft.needs()).isEqualTo(workflowNeeds(OTHER_PROJECT_UUID));
    }

    @Test
    void testProjectTheCallerCannotReachAnswersLikeAnUnknownOne() {
        UUID unknownProjectUuid = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0009");

        when(projectService.getProject(unknownProjectUuid)).thenThrow(new IllegalArgumentException("Not found"));

        String unknownMessage = getProjectNotFoundMessage(unknownProjectUuid);

        stubVisibleProjectIds(Set.of(PROJECT_ID));

        assertThat(getProjectNotFoundMessage(OTHER_PROJECT_UUID)).isEqualTo(unknownMessage);

        stubVisibleProjectIds(Set.of(PROJECT_ID, OTHER_PROJECT_ID));
        stubProject(OTHER_PROJECT_ID, OTHER_PROJECT_UUID, 2L);

        assertThat(getProjectNotFoundMessage(OTHER_PROJECT_UUID)).isEqualTo(unknownMessage);
    }

    @Test
    void testNeedOfAProjectTheCallerCannotSeeMayStayOrGoButNotChange() {
        WorkflowNeed hiddenNeed = new WorkflowNeed(OTHER_PROJECT_UUID, WORKFLOW_UUID, Map.of("type", "object"), null);
        WorkflowNeed ownNeed = new WorkflowNeed(PROJECT_UUID, WORKFLOW_UUID, null, null);

        appDraftFacade.updateNeeds(standaloneAppId, workflowNeeds(hiddenNeed));

        stubVisibleProjectIds(Set.of(PROJECT_ID));

        AppNeeds extendedNeeds = new AppNeeds(
            Map.of("approve", hiddenNeed, "own", ownNeed), Map.of(), Map.of(), Map.of());

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(standaloneAppId, extendedNeeds);

        assertThat(appDraft.needs()).isEqualTo(extendedNeeds);

        List<Map<String, WorkflowNeed>> changedNeeds = List.of(
            Map.of("approve", new WorkflowNeed(OTHER_PROJECT_UUID, WORKFLOW_UUID, null, null)),
            Map.of("approve", new WorkflowNeed(
                OTHER_PROJECT_UUID, String.valueOf(UUID.randomUUID()), Map.of("type", "object"), null)),
            Map.of("approve", hiddenNeed, "reject", hiddenNeed));

        for (Map<String, WorkflowNeed> workflows : changedNeeds) {
            assertErrorType(
                () -> appDraftFacade.updateNeeds(
                    standaloneAppId, new AppNeeds(workflows, Map.of(), Map.of(), Map.of())),
                AppErrorType.APP_PROJECT_NOT_FOUND);
        }

        appDraft = appDraftFacade.updateNeeds(standaloneAppId, workflowNeeds(ownNeed));

        assertThat(appDraft.needs()).isEqualTo(workflowNeeds(ownNeed));

        assertErrorType(
            () -> appDraftFacade.updateNeeds(standaloneAppId, extendedNeeds), AppErrorType.APP_PROJECT_NOT_FOUND);
    }

    @ParameterizedTest
    @EnumSource
    void testUpdateNeedsWithAnAgentOfTheProject(AppKind appKind) {
        long agentAppId = appKind == AppKind.BYTECHEF ? appId : standaloneAppId;

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            agentAppId, agentNeeds(new AgentNeed(PROJECT_UUID, AGENT_UUID.toUpperCase(Locale.ROOT), "x")));

        assertThat(appDraft.needs()).isEqualTo(agentNeeds(PROJECT_UUID));
        assertThat(appDraft.needsAccepted()).isTrue();
    }

    @Test
    void testUpdateNeedsWithAnAgentOfAnotherProject() {
        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, agentNeeds(OTHER_PROJECT_UUID));

        assertThat(appDraft.needs()).isEqualTo(agentNeeds(OTHER_PROJECT_UUID));
    }

    @Test
    void testInputSchemaOfAnAgentDoesNotMatter() {
        WorkflowNeed workflowNeed = new WorkflowNeed(PROJECT_UUID, AGENT_UUID, null, null);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, workflowNeeds(workflowNeed)),
            AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID));

        assertThat(appDraft.needs()).isEqualTo(agentNeeds(PROJECT_UUID));
    }

    @Test
    void testNewAgentNeedsAgentView() {
        stubAgentView(false);

        for (UUID projectUuid : List.of(PROJECT_UUID, OTHER_PROJECT_UUID)) {
            assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, agentNeeds(projectUuid))).hasMessage(
                "Agent 'helper' (Order helper) cannot be used by an app: you do not have the right to see the agents of "
                    +
                    "its project (AGENT_VIEW)");
            assertErrorType(
                () -> appDraftFacade.updateNeeds(appId, agentNeeds(projectUuid)), AppErrorType.APP_AGENT_NOT_BINDABLE);
        }

        stubVisibleProjectIds(Set.of(PROJECT_ID));

        assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, agentNeeds(OTHER_PROJECT_UUID)))
            .hasMessage("Project %s not found".formatted(OTHER_PROJECT_UUID));
        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, agentNeeds(OTHER_PROJECT_UUID)),
            AppErrorType.APP_PROJECT_NOT_FOUND);

        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testStoredAgentIsKeptWithoutAgentView() {
        AgentNeed otherAgentNeed = new AgentNeed(OTHER_PROJECT_UUID, AGENT_UUID, "Order helper");
        AgentNeed ownAgentNeed = new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper");
        Map<String, AgentNeed> agentNeeds = Map.of("helper", ownAgentNeed, "other", otherAgentNeed);

        appDraftFacade.updateNeeds(appId, new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), agentNeeds));

        stubAgentView(false);
        stubAgent("New title");
        stubVisibleProjectIds(Set.of(PROJECT_ID));

        TableNeed tableNeed = newTableNeed(COLUMNS, null, List.of("item"), Map.of());

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(), Map.of("stock", tableNeed), Map.of(), Map.of(),
                Map.of("helper", new AgentNeed(PROJECT_UUID, AGENT_UUID, null), "other", otherAgentNeed)));

        AppNeeds needs = appDraft.needs();

        assertThat(needs.agents()).isEqualTo(agentNeeds);
        assertThat(needs.tables()).containsOnlyKeys("stock");
    }

    @Test
    void testStoredAgentUnderAnotherKeyNeedsAgentView() {
        appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID));

        stubAgentView(false);

        AgentNeed agentNeed = new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper");

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, agentNeeds("assistant", agentNeed)),
            AppErrorType.APP_AGENT_NOT_BINDABLE);
    }

    @Test
    void testNormalWorkflowUnderAgentsIsRefused() {
        assertAgentRefused(PROJECT_UUID, WORKFLOW_UUID);

        when(projectWorkflowService.getProjectWorkflows(Long.valueOf(OTHER_PROJECT_ID), WORKFLOW_UUID))
            .thenReturn(List.of(new ProjectWorkflow(OTHER_PROJECT_ID, 1, "workflow-1")));

        assertAgentRefused(OTHER_PROJECT_UUID, WORKFLOW_UUID);
    }

    @Test
    void testAgentOfAnotherWorkspaceIsRefused() {
        stubProject(OTHER_PROJECT_ID, OTHER_PROJECT_UUID, 2L);

        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, agentNeeds(OTHER_PROJECT_UUID)),
            AppErrorType.APP_PROJECT_NOT_FOUND);
    }

    @Test
    void testUnknownAgentIsRefused() {
        String unknownWorkflowUuid = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0009";

        assertAgentRefused(PROJECT_UUID, unknownWorkflowUuid);
        assertAgentRefused(OTHER_PROJECT_UUID, unknownWorkflowUuid);
        assertAgentRefused(PROJECT_UUID, "helper");
    }

    @Test
    void testAgentKeysThatCollideAreRefused() {
        AgentNeed agentNeed = new AgentNeed(PROJECT_UUID, AGENT_UUID, null);

        assertThatThrownBy(
            () -> appDraftFacade.updateNeeds(
                appId,
                new AppNeeds(
                    Map.of(), Map.of(), Map.of(), Map.of(),
                    Map.of("order-helper", agentNeed, "order_helper", agentNeed))))
                        .hasMessageStartingWith("Agent keys 'order")
                        .hasMessageContaining("collide");
        assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, agentNeeds("Order Helper", agentNeed)))
            .hasMessageStartingWith("Agent key must match");
    }

    @Test
    void testDeletedAgentIsRefusedWhenSavedByHand() {
        appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID));

        removeAgent();

        assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID))).hasMessage(
            "Agent 'helper' (Order helper) cannot be used by an app: there is no such agent in the project");
        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID)), AppErrorType.APP_AGENT_NOT_BINDABLE);

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(appId, AppNeeds.empty());

        assertThat(appDraft.needs()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testKeepAgents() {
        AgentNeed otherAgentNeed = new AgentNeed(OTHER_PROJECT_UUID, AGENT_UUID, "Order helper");
        AgentNeed ownAgentNeed = new AgentNeed(PROJECT_UUID, AGENT_UUID, "Order helper");
        Map<String, AgentNeed> agentNeeds = Map.of("other", otherAgentNeed, "helper", ownAgentNeed);
        TableNeed tableNeed = newTableNeed(COLUMNS, null, List.of("item"), Map.of());

        AppNeeds needsWithoutAgents = new AppNeeds(
            Map.of(), Map.of("stock", tableNeed), Map.of(), Map.of(), Map.of());

        appDraftFacade.updateNeeds(appId, new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), agentNeeds));

        stubAgentView(false);
        stubVisibleProjectIds(Set.of(PROJECT_ID));
        removeAgent();

        AppNeedsUpdateDTO appNeedsUpdate = appDraftFacade.updateNeeds(
            appId, needsWithoutAgents, NeedsAcceptance.LEAVE_UNACCEPTED, true);

        AppDraftDTO appDraft = appNeedsUpdate.draft();

        AppNeeds needs = appDraft.needs();

        assertThat(needs.agents()).isEqualTo(agentNeeds);
        assertThat(needs.tables()).containsOnlyKeys("stock");
        assertThat(appNeedsUpdate.keptAgents()).containsExactly("helper", "other");

        AppNeedsUpdateDTO removingUpdate = appDraftFacade.updateNeeds(
            appId, needsWithoutAgents, NeedsAcceptance.LEAVE_UNACCEPTED, false);

        AppDraftDTO draftWithoutAgents = removingUpdate.draft();

        AppNeeds remainingNeeds = draftWithoutAgents.needs();

        assertThat(remainingNeeds.agents()).isEmpty();
        assertThat(removingUpdate.keptAgents()).isEmpty();
    }

    @Test
    void testDeletedAgentStaysOnAPlanChange() {
        appDraftFacade.updateNeeds(appId, agentNeeds(PROJECT_UUID));

        removeAgent();

        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            appId, agentNeeds(PROJECT_UUID), NeedsAcceptance.ACCEPT_KEEPING_REMOVED_WORKFLOWS);

        assertThat(appDraft.needs()).isEqualTo(agentNeeds(PROJECT_UUID));
        assertThat(appDraft.needsAccepted()).isTrue();
    }

    @Test
    void testUnsupportedProxyMethodRefused() {
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                standaloneAppId,
                new AppNeeds(
                    Map.of(), Map.of(),
                    Map.of("chat", new ConnectionNeed("slack", 1, List.of(), List.of(), true, List.of("TRACE"))),
                    Map.of())),
            AppErrorType.APP_NEEDS_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Chat", "", "1chat"
    })
    void testInvalidKeyRefused(String key) {
        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                standaloneAppId,
                new AppNeeds(
                    Map.of(), Map.of(),
                    Map.of(key, new ConnectionNeed("slack", 1, List.of(), List.of(), false, List.of())), Map.of())),
            AppErrorType.APP_BINDING_KEY_INVALID);
    }

    @Test
    void testKeysThatCollideRefused() {
        ConnectionNeed connectionNeed = new ConnectionNeed("slack", 1, List.of(), List.of(), false, List.of());

        assertErrorType(
            () -> appDraftFacade.updateNeeds(
                standaloneAppId,
                new AppNeeds(
                    Map.of(), Map.of(), Map.of("sales-chat", connectionNeed, "sales_chat", connectionNeed),
                    Map.of())),
            AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
    }

    @Test
    void testProxyMethodsAreStoredAsBindingsStoreThem() {
        AppDraftDTO appDraft = appDraftFacade.updateNeeds(
            standaloneAppId,
            new AppNeeds(
                Map.of(), Map.of(),
                Map.of(
                    "chat", new ConnectionNeed("slack", 1, List.of(), List.of(), true, List.of("get", "GET")),
                    "mail", new ConnectionNeed("gmail", 1, List.of(), List.of(), false, List.of("GET"))),
                Map.of()));

        AppNeeds needs = appDraft.needs();
        Map<String, ConnectionNeed> connectionNeeds = needs.connections();

        assertThat(connectionNeeds.get("chat")).extracting(ConnectionNeed::proxyAllowedMethods)
            .isEqualTo(List.of("GET"));
        assertThat(connectionNeeds.get("mail")).extracting(ConnectionNeed::proxyAllowedMethods)
            .isEqualTo(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "main", "abc1234", "gggggggggggggggggggggggggggggggggggggggg"
    })
    void testCommitMustBeAFullHash(String gitCommitSha) {
        assertErrorType(
            () -> appDraftFacade.setCommit(standaloneAppId, "main", gitCommitSha), AppErrorType.APP_COMMIT_INVALID);
    }

    @Test
    void testCommitOfAnAppRunByByteChefRefused() {
        assertErrorType(
            () -> appDraftFacade.setCommit(appId, "main", FIRST_COMMIT), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
    }

    @ParameterizedTest
    @EnumSource(AppKind.class)
    void testDraftOfARemovedAppIsNotFound(AppKind appKind) {
        long removedAppId = appKind == AppKind.BYTECHEF ? appId : standaloneAppId;

        appService.removeFromDraft(removedAppId);

        String needsSha256 = AppNeedRules.hash(AppNeeds.empty());

        assertErrorType(() -> appDraftFacade.getDraft(removedAppId), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(removedAppId, AppNeeds.empty()), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appDraftFacade.accept(removedAppId, null, null, needsSha256), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> appDraftFacade.setCommit(removedAppId, null, FIRST_COMMIT), AppErrorType.APP_NOT_FOUND);
    }

    private long acceptSource(String source) {
        long assetFileId = createFile(source);

        byteChefAppSourceFacade.setDraft(appId, assetFileId);
        appDraftFacade.accept(appId, sha256(source), getAcceptedSourceHash(),
            AppNeedRules.hashWithSchemas(AppNeeds.empty()));

        return assetFileId;
    }

    private static AppNeeds agentNeeds(UUID projectUuid) {
        return agentNeeds(new AgentNeed(projectUuid, AGENT_UUID, "Order helper"));
    }

    private static AppNeeds agentNeeds(AgentNeed agentNeed) {
        return agentNeeds("helper", agentNeed);
    }

    private static AppNeeds agentNeeds(String key, AgentNeed agentNeed) {
        return new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(key, agentNeed));
    }

    private void assertAgentRefused(UUID projectUuid, String workflowUuid) {
        AppNeeds needs = agentNeeds(new AgentNeed(projectUuid, workflowUuid, null));

        assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, needs)).hasMessage(
            "Agent 'helper' cannot be used by an app: there is no such agent in the project");
        assertErrorType(() -> appDraftFacade.updateNeeds(appId, needs), AppErrorType.APP_AGENT_NOT_BINDABLE);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(AppErrorType.nameOf(configurationException.getErrorKey()))
                .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    private void assertTableNeedRefused(TableNeed tableNeed) {
        assertErrorType(
            () -> appDraftFacade.updateNeeds(appId, tableNeeds(tableNeed)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    private static AppNeeds connectionNeeds(String... actionNames) {
        return new AppNeeds(
            Map.of(), Map.of(),
            Map.of("chat", new ConnectionNeed("slack", 1, List.of(actionNames), List.of(), false, List.of())),
            Map.of());
    }

    private long createApp(String name, AppKind appKind) {
        App app = new App();

        app.setKind(appKind);
        app.setName(name);
        app.setOwnerUserId(USER_ID);
        app.setProjectId(PROJECT_ID);

        App createdApp = appService.create(app);

        return Objects.requireNonNull(createdApp.getId());
    }

    private long createFile(String source) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            WORKSPACE_ID, Environment.DEVELOPMENT.ordinal(), "app.jsx", "text/jsx",
            new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));

        return Objects.requireNonNull(assetFile.getId());
    }

    private @Nullable String getAcceptedSourceHash() {
        App app = appService.getApp(appId);

        return app.getAcceptedSourceHash();
    }

    private FileEntry getAcceptedSourceFile() {
        App app = appService.getApp(appId);

        return Objects.requireNonNull(app.getAcceptedSourceFile());
    }

    private String getProjectNotFoundMessage(UUID projectUuid) {
        try {
            appDraftFacade.updateNeeds(appId, workflowNeeds(projectUuid));
        } catch (ConfigurationException configurationException) {
            assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_PROJECT_NOT_FOUND.getErrorKey());

            String message = Objects.requireNonNull(configurationException.getMessage());

            return message.replace(String.valueOf(projectUuid), "uuid");
        }

        throw new AssertionError("Expected a ConfigurationException");
    }

    private static TableNeed newTableNeed(
        Map<String, ColumnType> columns, @Nullable String ownerColumn, List<String> writableColumns,
        Map<String, AppServerSetValue> serverSetValues) {

        return new TableNeed(
            "stock", columns, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), ownerColumn,
            writableColumns, serverSetValues);
    }

    private String readAcceptedSource() {
        return new String(appFileStorage.readSource(getAcceptedSourceFile()), StandardCharsets.UTF_8);
    }

    private void removeAgent() {
        when(projectWorkflowService.fetchProjectWorkflow(eq(PROJECT_ID), anyInt(), eq(AGENT_UUID)))
            .thenReturn(Optional.empty());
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

    private void stubAgent(String title) {
        when(projectWorkflowService.fetchProjectWorkflow(eq(PROJECT_ID), anyInt(), eq(AGENT_UUID)))
            .thenReturn(Optional.of(new ProjectWorkflow(PROJECT_ID, 1, "agent-1", ProjectWorkflowType.AI_AGENT)));
        when(projectWorkflowService.getProjectWorkflows(Long.valueOf(OTHER_PROJECT_ID), AGENT_UUID))
            .thenReturn(List.of(new ProjectWorkflow(OTHER_PROJECT_ID, 1, "agent-1", ProjectWorkflowType.AI_AGENT)));
        when(workflowService.fetchWorkflow("agent-1")).thenReturn(
            Optional.of(
                new Workflow(
                    "agent-1",
                    JsonUtils.write(
                        Map.of(
                            "label", title, "tasks", List.of(), "triggers",
                            List.of(
                                Map.of(
                                    "name", "trigger_1", "type", "workflow/v1/newWorkflowCall", "parameters",
                                    Map.of("inputSchema", OPEN_SCHEMA))))),
                    Workflow.Format.JSON)));
    }

    private void stubAgentView(boolean allowed) {
        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(allowed);
    }

    private void stubProject(long projectId, UUID projectUuid, long workspaceId) {
        Project project = new Project();

        project.setId(projectId);
        project.setUuid(projectUuid);
        project.setWorkspaceId(workspaceId);

        when(projectService.fetchProject(projectId)).thenReturn(Optional.of(project));
        when(projectService.getProject(projectId)).thenReturn(project);
        when(projectService.getProject(projectUuid)).thenReturn(project);
    }

    private void stubVisibleProjectIds(Set<Long> projectIds) {
        when(resourceVisibilityResolver.filterVisibleIds(anyString(), anyLong(), any())).thenReturn(projectIds);
    }

    private void stubWorkflow(String triggerOperation, String inputSchema) {
        when(projectWorkflowService.fetchProjectWorkflow(eq(PROJECT_ID), anyInt(), eq(WORKFLOW_UUID)))
            .thenReturn(Optional.of(new ProjectWorkflow(PROJECT_ID, 1, "workflow-1")));
        when(workflowService.fetchWorkflow("workflow-1")).thenReturn(
            Optional.of(
                new Workflow(
                    "workflow-1",
                    JsonUtils.write(
                        Map.of(
                            "triggers",
                            List.of(
                                Map.of(
                                    "name", "trigger_1", "type", "workflow/v1/" + triggerOperation, "parameters",
                                    Map.of("inputSchema", inputSchema))),
                            "tasks", List.of())),
                    Workflow.Format.JSON)));
    }

    private static AppNeeds tableNeeds(TableNeed tableNeed) {
        return new AppNeeds(Map.of(), Map.of("stock", tableNeed), Map.of(), Map.of());
    }

    private void updateFile(long assetFileId, String source) {
        assetFileFacade.updateContent(
            assetFileId, "text/jsx", new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));
    }

    private static AppNeeds workflowNeeds(UUID projectUuid) {
        return workflowNeeds(new WorkflowNeed(projectUuid, WORKFLOW_UUID, null, null));
    }

    private static AppNeeds workflowNeeds(WorkflowNeed workflowNeed) {
        return new AppNeeds(Map.of("approve", workflowNeed), Map.of(), Map.of(), Map.of());
    }

    @ComponentScan(basePackages = "com.bytechef.automation.assetfile")
    static class AssetFileConfiguration {
    }
}
