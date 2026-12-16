/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableFacade;
import com.bytechef.ee.automation.app.facade.AppDataTableFacadeImpl;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowFacadeImpl;
import com.bytechef.ee.automation.app.facade.ByteChefAppDeployer;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacadeImpl;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.promotion.config.AppInstancePromotionIntTestConfiguration;
import com.bytechef.ee.automation.app.promotion.config.StubAppDeploymentProvider;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator;
import com.bytechef.ee.automation.app.promotion.plan.ByteChefAppPromotionPreconditions;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppInstancePromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import({
    AppDataTableFacadeImpl.class, AppWorkflowFacadeImpl.class, ByteChefAppPublishFacadeImpl.class,
    PostgreSQLContainerConfiguration.class
})
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class AppInstancePromotionApplierByteChefIntTest {

    private static final String APPROVE_KEY = "approve";
    private static final long ARCHIVE_TABLE_ID = 901L;
    private static final long ASSET_FILE_ID = 7L;
    private static final String CLOSED_INPUT_SCHEMA =
        "{\"type\":\"object\",\"properties\":{\"amount\":{\"type\":\"number\"}},\"additionalProperties\":false}";
    private static final String OTHER_INPUT_SCHEMA =
        "{\"type\":\"object\",\"properties\":{\"total\":{\"type\":\"number\"}},\"additionalProperties\":false}";
    private static final String REQUESTS_KEY = "requests";
    private static final long REQUESTS_TABLE_ID = 900L;
    private static final String SECRET_CONSTANT = "Waiting-for-finance-4711";
    private static final String SOURCE = "export default function App() { return 'Requests'; }";
    private static final String WORKFLOW_UUID = "0b0f3a3e-0000-4000-8000-000000000001";

    @MockitoBean
    private ActionDefinitionService actionDefinitionService;

    @MockitoSpyBean
    private AppApiCollectionService appApiCollectionService;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppBindingReferenceTranslator appBindingReferenceTranslator;

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @MockitoSpyBean
    private AppConnectionService appConnectionService;

    @Autowired
    private AppDataTableFacade appDataTableFacade;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @MockitoBean
    private AppFileStorage appFileStorage;

    @Autowired
    private EnvironmentPromotionContributor appInstancePromotionContributor;

    @Autowired
    private AppInstancePromotionService appInstancePromotionService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private AppWorkflowFacade appWorkflowFacade;

    @Autowired
    private AppWorkflowService appWorkflowService;

    @MockitoBean
    private AssetFileFacade assetFileFacade;

    @Autowired
    private ByteChefAppBindingSets byteChefAppBindingSets;

    @MockitoSpyBean
    private ByteChefAppDeployer byteChefAppDeployer;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @MockitoBean
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @MockitoBean
    private DataTableService dataTableService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private StubAppDeploymentProvider stubAppDeploymentProvider;

    @Autowired
    private UserService userService;

    private final Map<String, DataTableInfo> dataTableInfos = new HashMap<>();
    private final Map<Long, String> inputSchemas = new HashMap<>();

    private volatile long appId;
    private volatile long sourceDeploymentId;
    private volatile long sourceId;
    private volatile long targetDeploymentId;
    private volatile long workspaceId;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();
        stubAppDeploymentProvider.reset();

        User user = new User();

        user.setId(1L);

        when(userService.getCurrentUser()).thenReturn(user);

        AssetFile assetFile = new AssetFile();

        assetFile.setId(ASSET_FILE_ID);
        assetFile.setSizeBytes(SOURCE.length());

        when(appFileStorage.storeSource(any())).thenReturn(new FileEntry("app.jsx", "base64:///app_sources/app.jsx"));
        when(assetFileFacade.downloadContent(ASSET_FILE_ID))
            .thenAnswer(invocation -> new ByteArrayInputStream(SOURCE.getBytes(StandardCharsets.UTF_8)));
        when(assetFileFacade.findByIdInWorkspace(anyLong(), anyLong())).thenReturn(assetFile);

        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong())).thenAnswer(invocation -> {
            long dataTableId = invocation.getArgument(0);
            long environmentId = invocation.getArgument(1);

            return Optional.ofNullable(dataTableInfos.get(dataTableId + "@" + environmentId));
        });
        when(dataTableService.getLinksTo(anyLong(), anyLong())).thenReturn(List.of());

        doAnswer(invocation -> {
            long projectDeploymentId = invocation.getArgument(2);

            return Optional.ofNullable(inputSchemas.get(projectDeploymentId))
                .map(AppInstancePromotionApplierByteChefIntTest::callableWorkflow);
        }).when(appCallableWorkflowResolver)
            .resolve(anyLong(), any(), anyLong(), anyString());

        workspaceId = createWorkspace();

        createDeployments();

        for (Environment environment : List.of(Environment.DEVELOPMENT, Environment.STAGING)) {
            putDataTable(REQUESTS_TABLE_ID, "requests_table", environment, workspaceId, requestsColumns());
            putDataTable(
                ARCHIVE_TABLE_ID, "archive_table", environment, workspaceId,
                List.of(new ColumnSpec("title", ColumnType.STRING)));
        }

        App app = new App();

        app.setName("requests-app");
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(workspaceId);

        App createdApp = appService.create(app);

        appId = createdApp.getId();
        sourceId = createAppInstance(Environment.DEVELOPMENT, AppHostingTarget.BYTECHEF, "Requests", null);

        appService.updateSourceAssetFileId(appId, ASSET_FILE_ID);
        appService.updateAcceptedSourceHash(appId, sha256());

        appDataTableFacade.bind(sourceId, requestsBinding(List.of("title", "amount")));
        appWorkflowFacade.bindWorkflow(sourceId, APPROVE_KEY, sourceDeploymentId, WORKFLOW_UUID);

        publish("1.0");
    }

    @AfterEach
    void afterEach() {
        dataTableInfos.clear();
        inputSchemas.clear();

        jdbcTemplate.execute("TRUNCATE TABLE app, project, project_deployment, workspace CASCADE");
    }

    @Test
    void testPromoteCreatesTargetWithReadyDeployment() {
        EnvironmentPromotionResult environmentPromotionResult = previewAndPromote();

        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(environmentPromotionResult.unresolvedConnectionIds()).isEmpty();

        long targetId = environmentPromotionResult.targetId();

        AppInstance target = appInstanceService.getAppInstance(targetId);

        assertThat(target.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(target.getHostingTarget()).isEqualTo(AppHostingTarget.BYTECHEF);
        assertThat(target.getUserAuthMode()).isEqualTo(AppUserAuthMode.REQUIRED);
        assertThat(target.getStatus()).isEqualTo(AppInstanceStatus.SUSPENDED);
        assertThat(target.getDeploymentConnectionId()).isNull();
        assertThat(getSecretKeyHash(targetId)).isNull();

        AppDeployment appDeployment = getCurrentAppDeployment(targetId);

        assertThat(appDeployment.getStatus()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(appDeployment.getProvider()).isEqualTo(AppDeploymentProviderType.BYTECHEF);
        assertThat(appDeployment.getAppVersionId()).isEqualTo(getVersionId("1.0"));

        assertThat(appDataTableFacade.getBindings(targetId))
            .containsExactly(requestsBinding(List.of("amount", "title")));
        assertThat(appWorkflowService.getBindings(targetId)).singleElement()
            .satisfies(appWorkflow -> {
                assertThat(appWorkflow.getWorkflowKey()).isEqualTo(APPROVE_KEY);
                assertThat(appWorkflow.getProjectDeploymentId()).isEqualTo(targetDeploymentId);
                assertThat(appWorkflow.getWorkflowUuid()).isEqualTo(WORKFLOW_UUID);
            });
        assertThat(appConnectionService.getBindings(targetId)).isEmpty();
        assertThat(appApiCollectionService.getBindings(targetId)).isEmpty();

        AppInstancePromotion appInstancePromotion = getLatestPromotion(targetId);

        assertThat(appInstancePromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(appInstancePromotion.getAppDeploymentId()).isEqualTo(appDeployment.getId());
        assertThat(getChanges(appInstancePromotion, AppInstancePromotionChanges.APPLIED_CHANGES)).hasSize(2);
        assertThat(getChanges(appInstancePromotion, AppInstancePromotionChanges.PENDING_CHANGES)).isEmpty();
        assertThat(String.valueOf(appInstancePromotion.getChanges())).doesNotContain(SECRET_CONSTANT);
        assertThat(appInstancePromotionService.fetchOpenPromotion(targetId)).isEmpty();

        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();

        Map<String, ?> completedAuditData = getAuditData(AppAuditEvent.APP_PROMOTION_COMPLETED);

        assertThat(completedAuditData.get("appInstanceId")).isEqualTo(targetId);
        assertThat(completedAuditData.get("appliedCount")).isEqualTo(2);
        assertThat(completedAuditData.get("appDeploymentId")).isEqualTo(appDeployment.getId());

        Map<String, ?> createdAuditData = getAuditData(AppAuditEvent.APP_INSTANCE_CREATED);

        assertThat(createdAuditData.get("appInstanceId")).isEqualTo(targetId);
    }

    @Test
    void testPromoteFromOneTargetToTheNextEnvironment() {
        putDataTable(REQUESTS_TABLE_ID, "requests_table", Environment.PRODUCTION, workspaceId, requestsColumns());

        ProjectDeployment sourceDeployment = projectDeploymentService.getProjectDeployment(sourceDeploymentId);

        long productionDeploymentId = createProjectDeployment(
            sourceDeployment.getProjectId(), sourceDeployment.getUuid(), Environment.PRODUCTION);

        inputSchemas.put(productionDeploymentId, CLOSED_INPUT_SCHEMA);

        EnvironmentPromotionResult stagingResult = previewAndPromote();

        EnvironmentPromotionPreview environmentPromotionPreview = appInstancePromotionContributor.preview(
            stagingResult.targetId(), Environment.STAGING, Environment.PRODUCTION);

        EnvironmentPromotionResult productionResult = appInstancePromotionContributor.promote(
            stagingResult.targetId(), Environment.STAGING, Environment.PRODUCTION, Map.of(),
            environmentPromotionPreview.destructiveChangesHash());

        AppDeployment appDeployment = getCurrentAppDeployment(productionResult.targetId());

        assertThat(appDeployment.getAppVersionId()).isEqualTo(getVersionId("1.0"));
        assertThat(appDataTableFacade.getBindings(productionResult.targetId()))
            .containsExactly(requestsBinding(List.of("amount", "title")));
    }

    @Test
    void testPromotePreviewShowsBindingDifference() {
        long targetId = promoteTargetId();

        appDataTableFacade.bind(sourceId, requestsBinding(List.of("title")));
        appDataTableFacade.bind(sourceId, archiveBinding());
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);

        publish("2.0");

        EnvironmentPromotionPreview environmentPromotionPreview = preview();

        List<PromotionChange> changes = environmentPromotionPreview.changes();

        assertThat(changes).filteredOn(change -> change.assetType()
            .equals("APP_DATA_TABLE"))
            .extracting(PromotionChange::key, PromotionChange::kind)
            .containsExactlyInAnyOrder(
                tuple("archive", Kind.CREATE),
                tuple(REQUESTS_KEY, Kind.UPDATE));
        assertThat(changes).filteredOn(change -> change.key()
            .equals(REQUESTS_KEY))
            .singleElement()
            .satisfies(change -> {
                assertThat(change.detail()).contains("writableColumns")
                    .doesNotContain(SECRET_CONSTANT);
                assertThat(change.destructive()).isTrue();
            });
        assertThat(changes).filteredOn(change -> change.assetType()
            .equals("APP_WORKFLOW"))
            .extracting(PromotionChange::key, PromotionChange::kind)
            .containsExactly(tuple(APPROVE_KEY, Kind.DELETE));
        assertThat(environmentPromotionPreview.existingTargetId()).isEqualTo(targetId);
    }

    @Test
    void testPromoteToExistingTargetReplacesItsBindings() {
        long targetId = promoteTargetId();

        appDataTableFacade.unbind(sourceId, REQUESTS_KEY);
        appDataTableFacade.bind(sourceId, archiveBinding());
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);

        publish("2.0");

        EnvironmentPromotionResult environmentPromotionResult = previewAndPromote();

        assertThat(environmentPromotionResult.created()).isFalse();
        assertThat(environmentPromotionResult.targetId()).isEqualTo(targetId);
        assertThat(appDataTableFacade.getBindings(targetId)).containsExactly(archiveBinding());
        assertThat(appWorkflowService.getBindings(targetId)).isEmpty();

        AppDeployment appDeployment = getCurrentAppDeployment(targetId);

        assertThat(appDeployment.getAppVersionId()).isEqualTo(getVersionId("2.0"));

        AppInstancePromotion appInstancePromotion = getLatestPromotion(targetId);

        assertThat(appInstancePromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(getChanges(appInstancePromotion, AppInstancePromotionChanges.APPLIED_CHANGES)).hasSize(3);
        assertThat(getChanges(appInstancePromotion, AppInstancePromotionChanges.PENDING_CHANGES)).isEmpty();
    }

    @Test
    void testPromoteReplacesBindingWhoseKeyDiffersOnlyInSeparator() {
        appDataTableFacade.unbind(sourceId, REQUESTS_KEY);
        appDataTableFacade.bind(sourceId, archiveBinding("my-archive"));
        appWorkflowFacade.bindWorkflow(sourceId, "send-mail", sourceDeploymentId, WORKFLOW_UUID);

        publish("2.0");

        long targetId = promoteTargetId();

        appDataTableFacade.unbind(sourceId, "my-archive");
        appDataTableFacade.bind(sourceId, archiveBinding("my_archive"));
        appWorkflowFacade.unbindWorkflow(sourceId, "send-mail");
        appWorkflowFacade.bindWorkflow(sourceId, "send_mail", sourceDeploymentId, WORKFLOW_UUID);

        publish("3.0");
        previewAndPromote();

        assertThat(appDataTableFacade.getBindings(targetId)).containsExactly(archiveBinding("my_archive"));
        assertThat(appWorkflowService.getBindings(targetId)).extracting(AppWorkflow::getWorkflowKey)
            .containsExactlyInAnyOrder(APPROVE_KEY, "send_mail");
    }

    @Test
    void testPromoteSameVersionAgainKeepsTheDeployment() {
        long targetId = promoteTargetId();

        AppDeployment appDeployment = getCurrentAppDeployment(targetId);

        EnvironmentPromotionResult environmentPromotionResult = previewAndPromote();

        AppDeployment currentAppDeployment = getCurrentAppDeployment(targetId);

        assertThat(environmentPromotionResult.created()).isFalse();
        assertThat(currentAppDeployment.getId()).isEqualTo(appDeployment.getId());
        assertThat(countRows("app_deployment", "app_instance_id", targetId)).isEqualTo(1);

        AppInstancePromotion appInstancePromotion = getLatestPromotion(targetId);

        assertThat(appInstancePromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(appInstancePromotion.getAppDeploymentId()).isEqualTo(appDeployment.getId());
        assertThat(getChanges(appInstancePromotion, AppInstancePromotionChanges.APPLIED_CHANGES)).isEmpty();
    }

    @Test
    void testPromoteRefusedWhenTableMissingInTarget() {
        dataTableInfos.remove(REQUESTS_TABLE_ID + "@" + Environment.STAGING.ordinal());

        assertPromotionRefused(
            AppErrorType.APP_DATA_TABLE_NOT_FOUND, "requests_table", "'requests'", "Staging");
    }

    @Test
    void testPromoteRefusesTableOfOtherWorkspaceLikeMissingOne() {
        dataTableInfos.remove(REQUESTS_TABLE_ID + "@" + Environment.STAGING.ordinal());

        ConfigurationException missingException = getRefusal(this::preview);

        putDataTable(REQUESTS_TABLE_ID, "foreign_table", Environment.STAGING, workspaceId + 1, requestsColumns());

        assertPromotionRefused(AppErrorType.APP_DATA_TABLE_NOT_FOUND, missingException.getMessage());
    }

    @Test
    void testPromoteRefusedWhenBoundColumnMissingInTarget() {
        for (String columnName : List.of("title", "requester", "status")) {
            putDataTable(
                REQUESTS_TABLE_ID, "requests_table", Environment.STAGING, workspaceId,
                requestsColumns()
                    .stream()
                    .filter(columnSpec -> !columnName.equals(columnSpec.name()))
                    .toList());

            assertPromotionRefused(
                AppErrorType.APP_DATA_TABLE_BINDING_INVALID, "requests_table", "'" + columnName + "'", "Staging");
        }
    }

    @Test
    void testPromoteRefusedWhenBoundColumnHasAnotherTypeInTarget() {
        for (String columnName : List.of("amount", "requester", "status")) {
            putDataTable(
                REQUESTS_TABLE_ID, "requests_table", Environment.STAGING, workspaceId,
                requestsColumns()
                    .stream()
                    .map(columnSpec -> columnName.equals(columnSpec.name())
                        ? new ColumnSpec(columnName, ColumnType.BOOLEAN) : columnSpec)
                    .toList());

            assertPromotionRefused(
                AppErrorType.APP_DATA_TABLE_BINDING_INVALID, "requests_table", "'" + columnName + "'", "Staging");
        }
    }

    @Test
    void testPromoteRefusedWhenTableHasLinkColumnInTarget() {
        List<ColumnSpec> columnSpecs = new ArrayList<>(requestsColumns());

        columnSpecs.add(
            new ColumnSpec(
                "archive", ColumnType.LINK, new LinkSpec(ARCHIVE_TABLE_ID, LinkDeleteRule.BLOCK, null)));

        putDataTable(REQUESTS_TABLE_ID, "requests_table", Environment.STAGING, workspaceId, columnSpecs);

        assertPromotionRefused(
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID, "requests_table", "'archive'", "Staging");
    }

    @Test
    void testPromoteIgnoresUnboundColumnsOfTheTargetTable() {
        List<ColumnSpec> columnSpecs = new ArrayList<>(requestsColumns());

        columnSpecs.add(new ColumnSpec("note", ColumnType.STRING));

        putDataTable(REQUESTS_TABLE_ID, "requests_table", Environment.STAGING, workspaceId, columnSpecs);

        EnvironmentPromotionResult environmentPromotionResult = previewAndPromote();

        assertThat(environmentPromotionResult.created()).isTrue();
    }

    @Test
    void testPromoteRefusedWhenSourceBindingChangedSincePublish() {
        appDataTableFacade.bind(sourceId, requestsBinding(List.of("title")));

        assertPromotionRefused(
            AppErrorType.APP_BINDINGS_CHANGED, "requests.writableColumns", "Restore the bindings in Development",
            "promote again");
    }

    @Test
    void testPromoteRefusedWhenWorkflowPointsAtAnotherProjectDeploymentSincePublish() {
        ProjectDeployments otherProjectDeployments = createOtherProjectDeployments();

        appWorkflowFacade.bindWorkflow(
            sourceId, APPROVE_KEY, otherProjectDeployments.sourceDeploymentId(), WORKFLOW_UUID);

        assertPromotionRefused(AppErrorType.APP_BINDINGS_CHANGED, ": approve.projectDeployment. ");
    }

    @Test
    void testPromoteRefusedWhenSourceProjectDeploymentIsGone() {
        jdbcTemplate.update("DELETE FROM project_deployment WHERE id = ?", sourceDeploymentId);

        assertPromotionRefused(AppErrorType.APP_BINDINGS_CHANGED, "approve.projectDeployment");
    }

    @Test
    void testPromoteRefusedWhenVersionHasNoBindingSet() {
        appDataTableFacade.unbind(sourceId, REQUESTS_KEY);
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);
        jdbcTemplate.update("UPDATE app_version SET binding_set = NULL WHERE app_id = ?", appId);

        assertPromotionRefused(
            AppErrorType.APP_BINDINGS_CHANGED, "'1.0'", "no recorded bindings", "Development");
    }

    @Test
    void testPromoteRefusedWhenOwnerColumnIsWrittenByAnotherBindingOfTheTable() {
        appDataTableService.bind(
            sourceId,
            new AppDataTableBindingDTO(
                "all-requests", REQUESTS_TABLE_ID, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"),
                Map.of()));

        publish("2.0");

        assertPromotionRefused(
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID, "'all-requests'", "'requests'", "'requester'",
            "requests_table", "Staging");
    }

    @Test
    void testPromoteRefusedWithoutDataTableService() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        ByteChefAppPromotionPreconditions byteChefAppPromotionPreconditions = new ByteChefAppPromotionPreconditions(
            appApiCollectionService, appBindingReferenceTranslator, appConnectionService, appInstanceService,
            appWorkflowService, byteChefAppBindingSets, byteChefAppDeployer,
            beanFactory.getBeanProvider(DataTableService.class));

        AppInstance source = appInstanceService.getAppInstance(sourceId);
        AppVersion appVersion = appVersionService.getAppVersion(getVersionId("1.0"));

        assertRefused(
            () -> byteChefAppPromotionPreconditions.check(source, null, Environment.STAGING, appVersion),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND, "'requests'");
    }

    @Test
    void testSourceBindWaitsForTheRunningPromotion() throws Exception {
        ProjectDeployments otherProjectDeployments = createOtherProjectDeployments();

        String destructiveChangesHash = previewHash();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            AtomicReference<Future<?>> bindFutureReference = new AtomicReference<>();

            Runnable bindRunnable = new DelegatingSecurityContextRunnable(
                () -> appWorkflowFacade.bindWorkflow(
                    sourceId, APPROVE_KEY, otherProjectDeployments.sourceDeploymentId(), WORKFLOW_UUID));

            doAnswer(invocation -> {
                Future<?> bindFuture = executorService.submit(bindRunnable);

                bindFutureReference.set(bindFuture);

                assertThatThrownBy(() -> bindFuture.get(500, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);

                return invocation.callRealMethod();
            }).when(byteChefAppDeployer)
                .deploy(any(), any());

            EnvironmentPromotionResult environmentPromotionResult = promote(destructiveChangesHash);

            Future<?> bindFuture = bindFutureReference.get();

            bindFuture.get(10, TimeUnit.SECONDS);

            assertThat(getWorkflowDeploymentId(environmentPromotionResult.targetId())).isEqualTo(targetDeploymentId);
        }

        assertThat(getWorkflowDeploymentId(sourceId)).isEqualTo(otherProjectDeployments.sourceDeploymentId());

        assertPromotionRefused(AppErrorType.APP_BINDINGS_CHANGED, ": approve.projectDeployment. ");
    }

    @Test
    void testPromoteRefusedWhenSourceWorkflowUnboundSincePublish() {
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);

        assertPromotionRefused(AppErrorType.APP_BINDINGS_CHANGED, APPROVE_KEY);
    }

    @Test
    void testPromoteRefusedWhenWorkflowSchemaDiffersInTarget() {
        inputSchemas.put(targetDeploymentId, OTHER_INPUT_SCHEMA);

        assertPromotionRefused(AppErrorType.APP_BINDINGS_CHANGED, "approve.inputSchema", "Staging");
    }

    @Test
    void testPromoteRefusedWhenWorkflowIsNotCallableInTarget() {
        inputSchemas.remove(targetDeploymentId);

        assertPromotionRefused(AppErrorType.APP_WORKFLOW_UNAVAILABLE, APPROVE_KEY, "Staging");
    }

    @Test
    void testPromoteRefusedWhenProjectDeploymentIsMissingInTarget() {
        jdbcTemplate.update("DELETE FROM project_deployment WHERE id = ?", targetDeploymentId);

        assertPromotionRefused(AppErrorType.APP_WORKFLOW_UNAVAILABLE, APPROVE_KEY, "Staging");
    }

    @Test
    void testPromoteRefusedWhenVersionHasNoSource() {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setName("no-source");

        AppVersion createdAppVersion = appVersionService.create(appVersion);

        createReadyAppDeployment(createdAppVersion.getId());

        assertPromotionRefused(AppErrorType.SOURCE_FILE_NOT_FOUND, createdAppVersion.getId(), "has no source");
    }

    @Test
    void testPromoteRefusedWhenVersionHasNoSourceHash() {
        jdbcTemplate.update("UPDATE app_version SET source_hash = NULL WHERE app_id = ?", appId);

        assertPromotionRefused(AppErrorType.SOURCE_CHANGED, "published hash");
    }

    @Test
    void testPromoteRefusedWhenVersionWasNeverReadyOnTheSource() {
        AppVersion publishedAppVersion = appVersionService.getAppVersion(getVersionId("1.0"));

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setBindingSet(publishedAppVersion.getBindingSet());
        appVersion.setName("never-ready");
        appVersion.setSourceFile(publishedAppVersion.getSourceFile());
        appVersion.setSourceHash(publishedAppVersion.getSourceHash());

        AppVersion createdAppVersion = appVersionService.create(appVersion);

        assertPromotionRefused(AppErrorType.APP_VERSION_NOT_FOUND, createdAppVersion.getId(), "was never deployed");
    }

    @Test
    void testPromoteRefusedWhenTargetHasAnotherHostingTarget() {
        AppInstance source = appInstanceService.getAppInstance(sourceId);

        createAppInstance(Environment.STAGING, AppHostingTarget.VERCEL, "Requests", source.getLineageUuid());

        assertPromotionRefused(AppErrorType.APP_PROMOTION_TARGET_INVALID, "VERCEL");
    }

    @Test
    void testPromoteOfAnotherHostingTargetRefusesTargetRunByByteChef() {
        long selfHostedId = createAppInstance(
            Environment.DEVELOPMENT, AppHostingTarget.SELF_HOSTED, "Self-hosted", null);

        AppInstance selfHosted = appInstanceService.getAppInstance(selfHostedId);

        createAppInstance(
            Environment.STAGING, AppHostingTarget.BYTECHEF, "Self-hosted", selfHosted.getLineageUuid());

        Map<String, String> parameters = Map.of("appVersionId", String.valueOf(getVersionId("1.0")));

        assertRefused(
            () -> appInstancePromotionContributor.preview(
                selfHostedId, Environment.DEVELOPMENT, Environment.STAGING, parameters),
            AppErrorType.APP_PROMOTION_TARGET_INVALID, "BYTECHEF");
        assertRefused(
            () -> appInstancePromotionContributor.promote(
                selfHostedId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), "hash", parameters),
            AppErrorType.APP_PROMOTION_TARGET_INVALID, "BYTECHEF");
    }

    @Test
    void testPromoteRefusedWhenTargetIsTerminated() {
        long targetId = promoteTargetId();

        appInstanceService.updateStatus(targetId, AppInstanceStatus.TERMINATED);

        assertPromotionRefused(AppErrorType.APP_INSTANCE_TERMINATED, String.valueOf(targetId));
    }

    @Test
    void testPromoteRefusedWhenTargetNameIsTaken() {
        createAppInstance(Environment.STAGING, AppHostingTarget.BYTECHEF, "Requests", null);

        assertPromotionRefused(EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT, "Requests");
    }

    @Test
    void testPromoteRefusedWhenSourceHasConnectionBinding() {
        AppConnection appConnection = new AppConnection();

        appConnection.setAppInstanceId(sourceId);
        appConnection.setBindingKey("slack");
        appConnection.setConnectionId(5L);

        doReturn(List.of(appConnection)).when(appConnectionService)
            .getBindings(sourceId);

        assertPromotionRefused(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED, "connection bindings");
    }

    @Test
    void testPromoteRefusedWhenSourceHasApiCollectionBinding() {
        AppApiCollection appApiCollection = new AppApiCollection();

        appApiCollection.setApiCollectionId(5L);
        appApiCollection.setAppInstanceId(sourceId);

        doReturn(List.of(appApiCollection)).when(appApiCollectionService)
            .getBindings(sourceId);

        assertPromotionRefused(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED, "API collection bindings");
    }

    @Test
    void testFailureAfterTheBindingsAreWrittenCreatesNoTarget() {
        String destructiveChangesHash = previewHash();

        doThrow(new IllegalStateException("deployment failed")).when(byteChefAppDeployer)
            .deploy(any(), any());

        assertThatThrownBy(() -> promote(destructiveChangesHash)).isInstanceOf(IllegalStateException.class);

        assertNoTarget();
    }

    @Test
    void testFailureAfterTheBindingsAreWrittenLeavesExistingTargetAsItWas() {
        long targetId = promoteTargetId();

        TargetState targetState = getTargetState(targetId);

        appDataTableFacade.unbind(sourceId, REQUESTS_KEY);
        appDataTableFacade.bind(sourceId, archiveBinding());
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);

        publish("2.0");

        String destructiveChangesHash = previewHash();

        doThrow(new IllegalStateException("deployment failed")).when(byteChefAppDeployer)
            .deploy(any(), any());

        assertThatThrownBy(() -> promote(destructiveChangesHash)).isInstanceOf(IllegalStateException.class);

        assertThat(getTargetState(targetId)).isEqualTo(targetState);
    }

    @Test
    void testPromoteRollsBackWhenTheWrittenBindingsDifferFromTheVersion() {
        String destructiveChangesHash = previewHash();

        changeTargetSchemaOnceBound();

        assertRefused(
            () -> promote(destructiveChangesHash), AppErrorType.APP_BINDINGS_CHANGED,
            "The bindings of the new app instance in Staging differ", "approve.inputSchema", "Development",
            "promote again");

        assertNoTarget();
    }

    @Test
    void testPromoteNamesTheExistingTargetWhenTheWrittenBindingsDifferFromTheVersion() {
        appWorkflowFacade.unbindWorkflow(sourceId, APPROVE_KEY);

        publish("2.0");

        long targetId = promoteTargetId();

        appWorkflowFacade.bindWorkflow(sourceId, APPROVE_KEY, sourceDeploymentId, WORKFLOW_UUID);

        publish("3.0");

        TargetState targetState = getTargetState(targetId);
        String destructiveChangesHash = previewHash();

        changeTargetSchemaOnceBound();

        assertRefused(
            () -> promote(destructiveChangesHash), AppErrorType.APP_BINDINGS_CHANGED,
            "The bindings of app instance %s differ".formatted(targetId), "approve.inputSchema", "promote again");

        assertThat(getTargetState(targetId)).isEqualTo(targetState);
    }

    @Test
    void testPromoteWithStaleHashLeavesNothing() {
        String destructiveChangesHash = previewHash();

        publish("2.0");

        assertRefused(
            () -> promote(destructiveChangesHash), EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNoTarget();
    }

    @Test
    void testRollbackInTheTargetAfterPromotion() {
        long targetId = promoteTargetId();

        publish("2.0");
        previewAndPromote();

        AppDeployment appDeployment = getCurrentAppDeployment(targetId);

        assertThat(appDeployment.getAppVersionId()).isEqualTo(getVersionId("2.0"));

        AppDeploymentDTO rolledBackAppDeployment = appDeploymentFacade.rollback(targetId, getVersionId("1.0"));

        AppDeployment currentAppDeployment = getCurrentAppDeployment(targetId);

        assertThat(currentAppDeployment.getId()).isEqualTo(rolledBackAppDeployment.id());
        assertThat(currentAppDeployment.getAppVersionId()).isEqualTo(getVersionId("1.0"));
    }

    @Test
    void testRollbackInTheTargetRefusedAfterPromotionChangedItsBindings() {
        long targetId = promoteTargetId();

        appDataTableFacade.bind(sourceId, requestsBinding(List.of("title")));

        publish("2.0");
        previewAndPromote();

        assertRefused(
            () -> appDeploymentFacade.rollback(targetId, getVersionId("1.0")), AppErrorType.APP_BINDINGS_CHANGED,
            "requests.writableColumns", "Restore the bindings in Development and promote version '1.0' again");
    }

    @Test
    void testRollbackInTheTargetRefusedAfterPromotionChangedTheProjectDeployment() {
        long targetId = promoteTargetId();

        ProjectDeployments otherProjectDeployments = createOtherProjectDeployments();

        appWorkflowFacade.bindWorkflow(
            sourceId, APPROVE_KEY, otherProjectDeployments.sourceDeploymentId(), WORKFLOW_UUID);

        publish("2.0");
        previewAndPromote();

        assertThat(getWorkflowDeploymentId(targetId)).isEqualTo(otherProjectDeployments.targetDeploymentId());

        TargetState targetState = getTargetState(targetId);

        assertRefused(
            () -> appDeploymentFacade.rollback(targetId, getVersionId("1.0")), AppErrorType.APP_BINDINGS_CHANGED,
            ": approve.projectDeployment. ");

        assertThat(getTargetState(targetId)).isEqualTo(targetState);
    }

    @Test
    void testTargetBindingsChangeOnlyThroughPromotion() {
        long targetId = promoteTargetId();

        TargetState targetState = getTargetState(targetId);

        assertRefused(
            () -> appDataTableFacade.bind(targetId, archiveBinding()), AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appDataTableFacade.bind(targetId, requestsBinding(List.of("title"))),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appDataTableFacade.unbind(targetId, REQUESTS_KEY), AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appWorkflowFacade.bindWorkflow(targetId, "other", targetDeploymentId, WORKFLOW_UUID),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appWorkflowFacade.bindWorkflow(targetId, APPROVE_KEY, targetDeploymentId, WORKFLOW_UUID),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appWorkflowFacade.unbindWorkflow(targetId, APPROVE_KEY),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);

        assertThat(getTargetState(targetId)).isEqualTo(targetState);
    }

    private static AppDataTableBindingDTO archiveBinding() {
        return archiveBinding("archive");
    }

    private static AppDataTableBindingDTO archiveBinding(String key) {
        return new AppDataTableBindingDTO(
            key, ARCHIVE_TABLE_ID, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());
    }

    private void assertNoTarget() {
        assertThat(appInstanceService.getAppInstances(appId)).extracting(AppInstance::getEnvironment)
            .containsExactly(Environment.DEVELOPMENT);
        assertThat(countRows("app_instance_promotion", "source_app_instance_id", sourceId)).isZero();
    }

    private void assertPromotionRefused(ErrorType errorType, String... messageParts) {
        AppDeployment appDeployment = getCurrentAppDeployment(sourceId);

        assertPromotionRefused(errorType, appDeployment.getAppVersionId(), messageParts);
    }

    private void assertPromotionRefused(ErrorType errorType, long appVersionId, String... messageParts) {
        Map<String, String> parameters = Map.of("appVersionId", String.valueOf(appVersionId));
        List<Long> rowCounts = getRowCounts();

        assertRefused(
            () -> appInstancePromotionContributor.preview(
                sourceId, Environment.DEVELOPMENT, Environment.STAGING, parameters),
            errorType, messageParts);
        assertRefused(
            () -> appInstancePromotionContributor.promote(
                sourceId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), "hash", parameters),
            errorType, messageParts);

        assertThat(getRowCounts()).isEqualTo(rowCounts);
    }

    private static void assertRefused(
        ThrowingCallable throwingCallable, ErrorType errorType, String... messageParts) {

        ConfigurationException configurationException = getRefusal(throwingCallable);

        assertThat(configurationException.getEntityClass()).isEqualTo(errorType.getErrorClass());
        assertThat(configurationException.getErrorKey()).isEqualTo(errorType.getErrorKey());
        assertThat(configurationException.getMessage()).doesNotContain(SECRET_CONSTANT);

        for (String messagePart : messageParts) {
            assertThat(configurationException.getMessage()).contains(messagePart);
        }
    }

    private void changeTargetSchemaOnceBound() {
        doAnswer(invocation -> {
            long projectDeploymentId = invocation.getArgument(2);

            boolean written = countRows("app_workflow", "project_deployment_id", targetDeploymentId) > 0;

            return Optional.of(
                callableWorkflow(
                    written && projectDeploymentId == targetDeploymentId ? OTHER_INPUT_SCHEMA : CLOSED_INPUT_SCHEMA));
        }).when(appCallableWorkflowResolver)
            .resolve(anyLong(), any(), anyLong(), anyString());
    }

    private static CallableWorkflow callableWorkflow(String inputSchema) {
        return new CallableWorkflow("workflow-id", "trigger_1", "Approve", null, inputSchema, null, Map.of());
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long countRows(String tableName, String columnName, long value) {
        Long count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM %s WHERE %s = ?".formatted(tableName, columnName), Long.class, value);

        return Objects.requireNonNull(count);
    }

    private long createAppInstance(
        Environment environment, AppHostingTarget hostingTarget, String name, @Nullable UUID lineageUuid) {

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(hostingTarget);

        if (lineageUuid != null) {
            appInstance.setLineageUuid(lineageUuid);
        }

        appInstance.setName(name);
        appInstance.setOwnerUserId(1L);
        appInstance.setWorkspaceId(workspaceId);

        CreatedAppInstance createdAppInstance = appInstanceService.create(appInstance);

        AppInstance createdInstance = createdAppInstance.appInstance();

        return createdInstance.getId();
    }

    private ProjectDeployments createOtherProjectDeployments() {
        ProjectDeployment sourceDeployment = projectDeploymentService.getProjectDeployment(sourceDeploymentId);

        return createProjectDeployments(sourceDeployment.getProjectId());
    }

    private ProjectDeployments createProjectDeployments(long projectId) {
        UUID deploymentUuid = UUID.randomUUID();

        ProjectDeployments projectDeployments = new ProjectDeployments(
            createProjectDeployment(projectId, deploymentUuid, Environment.DEVELOPMENT),
            createProjectDeployment(projectId, deploymentUuid, Environment.STAGING));

        inputSchemas.put(projectDeployments.sourceDeploymentId(), CLOSED_INPUT_SCHEMA);
        inputSchemas.put(projectDeployments.targetDeploymentId(), CLOSED_INPUT_SCHEMA);

        return projectDeployments;
    }

    private void createDeployments() {
        Project project = projectService.create(
            Project.builder()
                .description("test project")
                .name("Approvals")
                .workspaceId(workspaceId)
                .build());

        ProjectDeployments projectDeployments = createProjectDeployments(Objects.requireNonNull(project.getId()));

        sourceDeploymentId = projectDeployments.sourceDeploymentId();
        targetDeploymentId = projectDeployments.targetDeploymentId();
    }

    private long createProjectDeployment(long projectId, UUID deploymentUuid, Environment environment) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setName("Approvals");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);
        projectDeployment.setUuid(deploymentUuid);

        ProjectDeployment createdProjectDeployment = projectDeploymentService.create(projectDeployment);

        return Objects.requireNonNull(createdProjectDeployment.getId());
    }

    private void createReadyAppDeployment(long appVersionId) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(sourceId);
        appDeployment.setAppVersionId(appVersionId);
        appDeployment.setProvider(AppDeploymentProviderType.BYTECHEF);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        appDeploymentService.create(appDeployment);
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getAuditData(AppAuditEvent appAuditEvent) {
        ArgumentCaptor<Map<String, Object>> dataCaptor = ArgumentCaptor.forClass(Map.class);

        verify(appAuditPublisher).publish(eq(appAuditEvent), eq(appId), dataCaptor.capture());

        return dataCaptor.getValue();
    }

    private static List<?> getChanges(AppInstancePromotion appInstancePromotion, String name) {
        Map<String, ?> changes = appInstancePromotion.getChanges();

        return (List<?>) changes.get(name);
    }

    private AppDeployment getCurrentAppDeployment(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        return appDeploymentService.getAppDeployment(
            Objects.requireNonNull(appInstance.getCurrentAppDeploymentId()));
    }

    private AppInstancePromotion getLatestPromotion(long targetId) {
        Optional<AppInstancePromotion> appInstancePromotion =
            appInstancePromotionService.fetchLatestCompletedPromotion(targetId);

        return appInstancePromotion.orElseThrow();
    }

    private static ConfigurationException getRefusal(ThrowingCallable throwingCallable) {
        try {
            throwingCallable.call();
        } catch (ConfigurationException configurationException) {
            return configurationException;
        } catch (Throwable throwable) {
            throw new AssertionError("Expected a ConfigurationException", throwable);
        }

        throw new AssertionError("Expected a ConfigurationException");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<Long> getRowCounts() {
        List<Long> rowCounts = new ArrayList<>();

        for (String tableName : List.of(
            "app_instance", "app_instance_promotion", "app_deployment", "app_data_table", "app_workflow")) {

            rowCounts.add(jdbcTemplate.queryForObject("SELECT count(*) FROM " + tableName, Long.class));
        }

        return rowCounts;
    }

    private @Nullable String getSecretKeyHash(long appInstanceId) {
        return jdbcTemplate.queryForObject(
            "SELECT secret_key_hash FROM app_instance WHERE id = ?", String.class, appInstanceId);
    }

    private TargetState getTargetState(long targetId) {
        AppInstance target = appInstanceService.getAppInstance(targetId);

        List<String> workflows = appWorkflowService.getBindings(targetId)
            .stream()
            .map(appWorkflow -> appWorkflow.getWorkflowKey() + "|" + appWorkflow.getProjectDeploymentId() + "|" +
                appWorkflow.getWorkflowUuid() + "|" + appWorkflow.getVersion())
            .toList();

        List<Integer> dataTableVersions = new ArrayList<>();

        for (AppDataTable appDataTable : appDataTableService.getBindings(targetId)) {
            dataTableVersions.add(appDataTable.getVersion());
        }

        return new TargetState(
            appDataTableFacade.getBindings(targetId), dataTableVersions, workflows,
            target.getCurrentAppDeploymentId(), target.getStatus(),
            countRows("app_deployment", "app_instance_id", targetId),
            countRows("app_instance_promotion", "target_app_instance_id", targetId));
    }

    private long getVersionId(String name) {
        Optional<AppVersion> appVersionOptional = appVersionService.fetchAppVersion(appId, name);

        AppVersion appVersion = appVersionOptional.orElseThrow();

        return appVersion.getId();
    }

    private long getWorkflowDeploymentId(long appInstanceId) {
        Optional<AppWorkflow> appWorkflowOptional = appWorkflowService.fetchBinding(appInstanceId, APPROVE_KEY);

        AppWorkflow appWorkflow = appWorkflowOptional.orElseThrow();

        return appWorkflow.getProjectDeploymentId();
    }

    private EnvironmentPromotionPreview preview() {
        return appInstancePromotionContributor.preview(sourceId, Environment.DEVELOPMENT, Environment.STAGING);
    }

    private EnvironmentPromotionResult previewAndPromote() {
        return promote(previewHash());
    }

    private String previewHash() {
        EnvironmentPromotionPreview environmentPromotionPreview = preview();

        return environmentPromotionPreview.destructiveChangesHash();
    }

    private EnvironmentPromotionResult promote(String destructiveChangesHash) {
        return appInstancePromotionContributor.promote(
            sourceId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), destructiveChangesHash);
    }

    private long promoteTargetId() {
        EnvironmentPromotionResult environmentPromotionResult = previewAndPromote();

        return environmentPromotionResult.targetId();
    }

    private void publish(String versionName) {
        byteChefAppPublishFacade.publish(sourceId, versionName, sha256());
    }

    private void putDataTable(
        long dataTableId, String name, Environment environment, long dataTableWorkspaceId,
        List<ColumnSpec> columnSpecs) {

        dataTableInfos.put(
            dataTableId + "@" + environment.ordinal(),
            new DataTableInfo(dataTableId, name, dataTableWorkspaceId, null, columnSpecs, Instant.now()));
    }

    private static AppDataTableBindingDTO requestsBinding(List<String> writableColumns) {
        return new AppDataTableBindingDTO(
            REQUESTS_KEY, REQUESTS_TABLE_ID, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE),
            "requester", writableColumns,
            Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, SECRET_CONSTANT)));
    }

    private static List<ColumnSpec> requestsColumns() {
        return List.of(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("requester", ColumnType.STRING), new ColumnSpec("status", ColumnType.STRING));
    }

    private static String sha256() {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(messageDigest.digest(SOURCE.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }

    private record ProjectDeployments(long sourceDeploymentId, long targetDeploymentId) {
    }

    private record TargetState(
        List<AppDataTableBindingDTO> dataTables, List<Integer> dataTableVersions, List<String> workflows,
        @Nullable Long currentAppDeploymentId, AppInstanceStatus status, long deploymentCount, long promotionCount) {
    }
}
