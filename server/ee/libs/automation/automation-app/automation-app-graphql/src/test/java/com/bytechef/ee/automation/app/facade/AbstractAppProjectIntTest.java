/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.service.ProjectGitConfigurationService;
import com.bytechef.ee.automation.configuration.service.ProjectGitService;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.platform.configuration.facade.GitConfigurationFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.AuditEvent;
import org.springframework.boot.actuate.audit.listener.AuditApplicationEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@PromotionIntTestSharedMocks
@SpringBootTest(
    classes = AppProjectIntTestConfiguration.class,
    properties = {
        "bytechef.asset-file.enabled=true", "bytechef.file-storage.provider=jdbc",
        "bytechef.webhook-url=/webhooks/{id}", "spring.liquibase.contexts=mono"
    })
@RecordApplicationEvents
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
abstract class AbstractAppProjectIntTest {

    static final String CLOSED_SCHEMA = """
        {"type": "object", "properties": {"item": {"type": "string"}}, "additionalProperties": false}""";
    static final String FIRST_COMMIT = "a".repeat(40);
    static final int OTHER_PROJECT_VERSION = 999;
    static final String OTHER_SOURCE = "export default function App() { return 'other'; }\n";
    static final String OPEN_SCHEMA = """
        {"type": "object", "properties": {"item": {"type": "string"}}}""";
    static final String SECOND_COMMIT = "b".repeat(40);
    static final String SOURCE = "export default function App() { return 'Zdravo, čovječe'; }\n";
    static final long USER_ID = 1L;

    @Autowired
    AppAuditPublisher appAuditPublisher;

    @Autowired
    AppDraftFacade appDraftFacade;

    @Autowired
    AppFacade appFacade;

    @MockitoSpyBean
    AppFileStorage appFileStorage;

    @Autowired
    AppInstanceService appInstanceService;

    @Autowired
    ApplicationEvents applicationEvents;

    @Autowired
    ApplicationProperties applicationProperties;

    @MockitoSpyBean
    AppService appService;

    @Autowired
    AppVersionService appVersionService;

    @Autowired
    AssetFileFacade assetFileFacade;

    @Autowired
    ByteChefAppSourceFacade byteChefAppSourceFacade;

    @MockitoBean
    GitConfigurationFacade gitConfigurationFacade;

    @Autowired
    AppPublishReviewFacade appPublishReviewFacade;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    PermissionService permissionService;

    @MockitoBean
    ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Autowired
    PlatformTransactionManager platformTransactionManager;

    @Autowired
    ProjectFacade projectFacade;

    @MockitoBean
    ProjectGitConfigurationService projectGitConfigurationService;

    @MockitoBean
    ProjectGitService projectGitService;

    @Autowired
    ProjectDeploymentService projectDeploymentService;

    @Autowired
    ProjectService projectService;

    @Autowired
    ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    ProjectWorkflowService projectWorkflowService;

    @Autowired
    UserService userService;

    @Autowired
    WorkspaceFacade workspaceFacade;

    @Autowired
    WorkflowService workflowService;

    @MockitoBean
    WorkspaceService workspaceService;

    volatile long projectId;
    volatile long workspaceId;

    List<AuditEvent> getAuditEvents(AppAuditEvent appAuditEvent) {
        return applicationEvents.stream(AuditApplicationEvent.class)
            .map(AuditApplicationEvent::getAuditEvent)
            .filter(auditEvent -> Objects.equals(auditEvent.getType(), appAuditEvent.name()))
            .toList();
    }

    @BeforeEach
    void beforeEachTest() {
        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assetFile.setMaxFileSizeBytes(-1);
        assetFile.setMaxVersionsPerFile(10);
        assetFile.setPerWorkspaceTotalBytes(-1);

        workspaceId = createWorkspace();

        User user = new User();

        user.setId(USER_ID);

        Workspace workspace = new Workspace();

        workspace.setId(workspaceId);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(userService.getCurrentUser()).thenReturn(user);
        when(workspaceFacade.getUserWorkspaces(USER_ID)).thenReturn(List.of(workspace));
        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(Set.of("APP_VIEW"));
        lenient().when(permissionService.hasResourceScope(any(), anyString(), anyString()))
            .thenReturn(true);
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkflowScope(anyString(), anyString())).thenReturn(true);
        when(permissionService.hasWorkflowScope(anyString(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScopeForProject(anyLong(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), anyString())).thenReturn(true);

        projectId = createProject("Billing");
    }

    @AfterEach
    void afterEachTest() {
        jdbcTemplate.execute("TRUNCATE TABLE app, asset_file, project, workflow, workspace CASCADE");
    }

    void acceptDraft(long appId) {
        AppDraftDTO appDraft = appDraftFacade.getDraft(appId);

        appDraftFacade.accept(
            appId, appDraft.sourceSha256(), appDraft.acceptedSourceSha256(), appDraft.needsWithSchemasSha256());
    }

    int getLastProjectVersion(long versionedProjectId) {
        Project project = projectService.getProject(versionedProjectId);

        return project.getLastProjectVersion();
    }

    void renameAgent(long agentProjectId, String workflowUuid, String title) {
        Project project = projectService.getProject(agentProjectId);

        ProjectWorkflow projectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(
                agentProjectId, project.getLastProjectVersion(), workflowUuid)
            .orElseThrow();

        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        workflowService.update(
            projectWorkflow.getWorkflowId(), callableDefinition(title, OPEN_SCHEMA), workflow.getVersion());
    }

    ProjectWorkflow addAgent(long agentProjectId, String title) {
        Workflow workflow = workflowService.create(
            callableDefinition(title, OPEN_SCHEMA), Workflow.Format.JSON, Workflow.SourceType.JDBC);
        Project project = projectService.getProject(agentProjectId);

        return projectWorkflowService.addWorkflow(
            agentProjectId, project.getLastProjectVersion(), Objects.requireNonNull(workflow.getId()),
            ProjectWorkflowType.AI_AGENT);
    }

    ProjectWorkflow addCallableWorkflow(long workflowProjectId, String label, String inputSchema) {
        return projectWorkflowFacade.addWorkflow(workflowProjectId, callableDefinition(label, inputSchema));
    }

    static String callableDefinition(String label, String inputSchema) {
        return JsonUtils.write(
            Map.of(
                "label", label, "tasks", List.of(),
                "triggers",
                List.of(
                    Map.of(
                        "name", "trigger_1", "type", "workflow/v1/newWorkflowCall", "parameters",
                        Map.of("inputSchema", inputSchema)))));
    }

    static AppNeeds connectionNeeds(String... actionNames) {
        return new AppNeeds(
            Map.of(), Map.of(),
            Map.of("chat", new ConnectionNeed("slack", 1, List.of(actionNames), List.of(), false, List.of())),
            Map.of());
    }

    long createAcceptedByteChefApp(String name) {
        long appId = createByteChefApp(name);

        acceptDraft(appId);

        return appId;
    }

    long createAcceptedStandaloneApp(String name) {
        long appId = createStandaloneApp(name);

        appDraftFacade.updateNeeds(appId, connectionNeeds("sendMessage"));

        return appId;
    }

    long createApp(String name, AppKind appKind) {
        AppDTO app = appFacade.createApp(projectId, name, name + " description", appKind, null, false);

        return app.id();
    }

    long insertAppInstance(long appId, Environment environment, AppHostingTarget hostingTarget) {
        App app = appService.getApp(appId);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setName("Instance");
        projectDeployment.setProjectId(app.getProjectId());
        projectDeployment.setProjectVersion(OTHER_PROJECT_VERSION);

        ProjectDeployment createdProjectDeployment = projectDeploymentService.create(projectDeployment);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setOwnerUserId(USER_ID);
        appInstance.setProjectDeploymentId(createdProjectDeployment.getId());

        AppInstance createdAppInstance = appInstanceService.create(appInstance);

        return createdAppInstance.getId();
    }

    long createByteChefApp(String name) {
        long appId = createApp(name, AppKind.BYTECHEF);

        AssetFile assetFile = assetFileFacade.createFromUpload(
            workspaceId, Environment.DEVELOPMENT.ordinal(), name + ".jsx", "text/jsx", toInputStream(SOURCE));

        byteChefAppSourceFacade.setDraft(appId, assetFile.getId());

        return appId;
    }

    long createProject(String name) {
        Project project = new Project();

        project.setName(name);
        project.setWorkspaceId(workspaceId);

        Project createdProject = projectService.create(project);

        return Objects.requireNonNull(createdProject.getId());
    }

    long createStandaloneApp(String name) {
        return createApp(name, AppKind.STANDALONE);
    }

    void editDraft(long appId, String source) {
        App app = appService.getApp(appId);

        assetFileFacade.updateContent(app.getSourceAssetFileId(), "text/jsx", toInputStream(source));
    }

    String getAcceptedSourceHash(long appId) {
        App app = appService.getApp(appId);

        return Objects.requireNonNull(app.getAcceptedSourceHash());
    }

    AppVersion getAppVersion(long appId, int projectVersion) {
        Optional<AppVersion> appVersion = appVersionService.fetchAppVersion(appId, projectVersion);

        return appVersion.orElseThrow();
    }

    UUID getProjectUuid(long uuidProjectId) {
        Project project = projectService.getProject(uuidProjectId);

        return UUID.fromString(Objects.requireNonNull(project.getUuid()));
    }

    String getContentKey(long appId, State state) {
        return appPublishReviewFacade.review(projectId)
            .stream()
            .filter(appPublishReview -> appPublishReview.appId() == appId && appPublishReview.state() == state)
            .map(AppPublishReviewDTO::contentKey)
            .findFirst()
            .orElse("app:%s:none".formatted(getUuid(appId)));
    }

    String outdatedKey(long appId) {
        return getContentKey(appId, State.CHANGED);
    }

    String getUuid(long appId) {
        App app = appService.getApp(appId);

        return app.getUuid();
    }

    int publishProject() {
        return projectFacade.publishProject(projectId, null, false) - 1;
    }

    boolean isSourceUnread(long appId) {
        App app = appService.getApp(appId);

        return app.isSourceUnread();
    }

    String readSource(AppVersion appVersion) {
        return new String(
            appFileStorage.readSource(Objects.requireNonNull(appVersion.getSourceFile())), StandardCharsets.UTF_8);
    }

    void runWhileWaiting(Runnable lockingRunnable, Runnable waitingRunnable, Runnable whileWaitingRunnable)
        throws Exception {

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> waitingFuture = transactionTemplate.execute(transactionStatus -> {
                lockingRunnable.run();

                Future<?> future = executorService.submit(new DelegatingSecurityContextRunnable(waitingRunnable));

                Awaitility.await()
                    .atMost(Duration.ofSeconds(10))
                    .until(this::isLockWaitedFor);

                whileWaitingRunnable.run();

                return future;
            });

            Objects.requireNonNull(waitingFuture)
                .get(30, TimeUnit.SECONDS);
        }
    }

    void runWithAWaitingTransaction(
        Consumer<Answer<?>> pausingAnswerConsumer, Runnable runnable, Runnable waitingRunnable) throws Exception {

        AtomicReference<Future<?>> waitingFuture = new AtomicReference<>();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            pausingAnswerConsumer.accept(invocation -> {
                if (waitingFuture.get() == null) {
                    waitingFuture.set(
                        executorService.submit(new DelegatingSecurityContextRunnable(waitingRunnable)));

                    Awaitility.await()
                        .atMost(Duration.ofSeconds(10))
                        .until(this::isLockWaitedFor);
                }

                return invocation.callRealMethod();
            });

            runnable.run();

            Objects.requireNonNull(waitingFuture.get())
                .get(30, TimeUnit.SECONDS);
        }
    }

    void saveSource(long appId, String source) {
        byteChefAppSourceFacade.saveSource(appId, source, getAcceptedSourceHash(appId));
    }

    void saveUnacceptedNeeds(long appId, AppNeeds needs) {
        appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);
    }

    static ByteArrayInputStream toInputStream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    String unreadKey(long appId) {
        return getContentKey(appId, State.SOURCE_UNREAD);
    }

    AppNeeds workflowNeeds(ProjectWorkflow projectWorkflow) {
        return new AppNeeds(
            Map.of(
                "approve",
                new WorkflowNeed(getProjectUuid(projectId), projectWorkflow.getUuidAsString(), null, null)),
            Map.of(), Map.of(), Map.of());
    }

    long createWorkspace() {
        String name = "test-workspace-" + UUID.randomUUID();

        jdbcTemplate.update(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES (?, 'test', CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 1)",
            name);

        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "SELECT id FROM workspace WHERE name = ?", Long.class, name);

        return Objects.requireNonNull(createdWorkspaceId);
    }

    private boolean isLockWaitedFor() {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class);

        return Objects.requireNonNull(count) > 0;
    }
}
