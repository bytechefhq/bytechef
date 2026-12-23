/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacadeImpl;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.AppPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataTablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableWebhookRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableServiceImpl;
import com.bytechef.platform.data.table.configuration.service.DataTableTagService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookServiceImpl;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacadeImpl;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableRowServiceImpl;
import com.bytechef.platform.data.table.execution.service.DataTableStorageService;
import com.bytechef.platform.data.table.execution.service.DataTableStorageServiceImpl;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import({
    ByteChefAppBuilderFacadeIntTest.DataTableConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ByteChefAppBuilderFacadeIntTest extends AbstractAppProjectIntTest {

    private static final String APP_NAME = "Equipment \"requests\"";
    private static final String CLOSED_OUTPUT_SCHEMA = """
        {"type": "object", "properties": {"requestId": {"type": "string"}}}""";
    private static final long DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    private static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);
    private static final Set<AppDataTableOperation> READ_AND_CREATE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.CREATE);

    @MockitoSpyBean
    private AppBuilderPlanService appBuilderPlanService;

    @Autowired
    private AppNeedFillings appNeedFillings;

    @Autowired
    private AppPreviewFacade appPreviewFacade;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionDefinitionService connectionDefinitionService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoSpyBean
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @AfterEach
    void dropDataTables() {
        List<Long> dataTableIds = new ArrayList<>(
            jdbcTemplate.queryForList("SELECT id FROM data_table ORDER BY id DESC", Long.class));

        for (long dataTableId : dataTableIds) {
            for (Environment environment : Environment.values()) {
                dataTableService.dropTable(dataTableId, environment.ordinal());
            }
        }
    }

    @Test
    void testCreateAppFromPlan() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        Project project = projectService.getProject(state.projectId());

        assertThat(project.getName()).isEqualTo(APP_NAME);
        assertThat(project.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(state.projectId()).isNotEqualTo(projectId);

        assertThat(appService.getProjectApps(state.projectId())).extracting(App::getId)
            .containsExactly(state.appId());

        App app = appService.getApp(state.appId());

        assertThat(app.getKind()).isEqualTo(AppKind.BYTECHEF);
        assertThat(app.getName()).isEqualTo(APP_NAME);
        assertThat(app.getDescription()).isEqualTo("Ask for equipment");
        assertThat(app.getSourceAssetFileId()).isNull();
        assertThat(app.isSourceUnread()).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset_file", Long.class)).isZero();

        TableNeed tableNeed = new TableNeed(
            "equipment_requests",
            Map.of(
                "item", ColumnType.STRING, "reason", ColumnType.STRING, "status", ColumnType.STRING, "requester",
                ColumnType.STRING, "createdat", ColumnType.DATE_TIME),
            READ_AND_CREATE, "requester", List.of("item", "reason"), newServerSetValues());

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(app.getAcceptedNeeds()).isEqualTo(
            new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()));

        DataTable dataTable = getDataTable("equipment_requests");

        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());

        assertThat(confirmedNeeds.tables()).isEqualTo(
            Map.of("requests", List.of(new Confirmed<>(tableNeed, dataTable.getId()))));
        assertThat(appNeedFillings.getMissingNeeds(getPreview(state.appId()), app.getAcceptedNeeds())).isEmpty();

        assertThat(state.previewInstanceId()).isEqualTo(getPreview(state.appId()).getId());
        assertThat(state.name()).isEqualTo(APP_NAME);
        assertThat(state.plan()).isEqualTo(
            newPlan(state.projectId(), List.of(newCreatedRequestsTable(dataTable.getId(), READ_AND_CREATE)),
                List.of()));
        assertThat(state.pendingWorkflowKeys()).isEmpty();
        assertThat(state.tables()).containsExactly(
            new NeededTable(
                "requests", "equipment_requests", tableNeed.columns(), READ_AND_CREATE, "requester",
                List.of("item", "reason"), List.of("status", "createdat")));
        assertThat(state.workflows()).isEmpty();
        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.draftAccepted()).isFalse();
        assertThat(state.acceptedSourceSha256()).isNull();
        assertThat(state.sourceUnread()).isFalse();
        assertThat(state.workflowsDeployed()).isNull();
        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(state);

        AppBuilderPlan appBuilderPlan = getAppBuilderPlan(state.appId());

        assertThat(appBuilderPlan.isProjectCreated()).isTrue();
        assertThat(appBuilderPlan.getKnownWorkflowUuids()).isEmpty();
    }

    @Test
    void testCreateAppInExistingProject() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of()));

        assertThat(state.projectId()).isEqualTo(projectId);
        assertThat(getCount("project")).isEqualTo(1);

        AppBuilderPlan appBuilderPlan = getAppBuilderPlan(state.appId());

        assertThat(appBuilderPlan.isProjectCreated()).isFalse();
        assertThat(appBuilderPlan.getKnownWorkflowUuids()).containsExactly(projectWorkflow.getUuidAsString());
    }

    @Test
    void testNewWorkflowIsPending() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of(newWorkflow("approve-request"))));

        assertThat(state.pendingWorkflowKeys()).containsExactly("approve-request");
        assertThat(state.workflows()).isEmpty();

        App app = appService.getApp(state.appId());

        assertThat(app.getNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(byteChefAppBuilderFacade.getApps(workspaceId)).containsExactly(
            new ByteChefAppSummaryDTO(state.appId(), state.projectId(), APP_NAME, List.of("approve-request")));
    }

    @Test
    void testCreateAppNeedsExistingWorkflows() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        DeployedWorkflow deployedWorkflow = deployWorkflow(createProject("Warehouse"), CLOSED_SCHEMA);

        ByteChefAppPlanDTO plan = newPlan(
            projectId, List.of(),
            List.of(
                new PlannedWorkflow("approve", "Approves", projectWorkflow.getUuidAsString(), null),
                deployedWorkflow.toPlannedWorkflow("notify")));

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.projectName()).isEqualTo("Billing");
        assertThat(review.workflowNames()).isEqualTo(Map.of("approve", "Approve", "notify", "Notify the warehouse"));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        App app = appService.getApp(state.appId());

        assertThat(app.getAcceptedNeeds()
            .workflows()).isEqualTo(
                Map.of(
                    "approve",
                    new WorkflowNeed(getProjectUuid(projectId), projectWorkflow.getUuidAsString(), null, null),
                    "notify",
                    new WorkflowNeed(
                        getProjectUuid(deployedWorkflow.projectId()), deployedWorkflow.workflowUuid(), null, null)));

        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());

        assertThat(confirmedNeeds.workflows()
            .get("notify")).extracting(Confirmed::fillingId)
                .containsExactly(deployedWorkflow.projectDeploymentId());
        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.pendingWorkflowKeys()).isEmpty();
        assertThat(state.workflows()).containsExactlyInAnyOrder(
            new NeededWorkflow("approve", "Approve", CLOSED_SCHEMA, null),
            new NeededWorkflow("notify", "Notify the warehouse", CLOSED_SCHEMA, CLOSED_OUTPUT_SCHEMA));
    }

    @Test
    void testCreateAppNeedsExistingTable() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("salary", ColumnType.NUMBER));

        ByteChefAppPlanDTO plan = newPlan(newExistingTable(dataTableId, List.of("item"), READ));

        assertThat(byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan)
            .tableNames()).isEqualTo(Map.of("requests", "requests"));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        assertThat(state.tables()).containsExactly(
            new NeededTable(
                "requests", "requests", Map.of("item", ColumnType.STRING), READ, null, List.of(), List.of()));
        assertThat(getCount("data_table")).isEqualTo(1);
    }

    @Test
    void testCreateAppLeavesNothingBehindOnFailure() {
        PlannedTable secondTable = new PlannedTable(
            "notes", null, "equipment_notes", List.of(new PlannedColumn("text", ColumnType.STRING)), null,
            Set.of(AppDataTableOperation.CREATE), null, List.of("missing"), null);

        Map<String, Long> counts = getCounts();

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class,
            () -> byteChefAppBuilderFacade.createApp(
                workspaceId, newPlan(null, List.of(newRequestsTable(), secondTable), List.of(newWorkflow("approve")))));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException).hasMessageContaining("'notes'")
            .hasMessageContaining("'missing'");
        assertThat(getCounts()).isEqualTo(counts);
    }

    @Test
    void testCreateAppRollsEveryStepBackWhenTheLastOneFails() {
        Map<String, Long> counts = getCounts();
        Map<String, Long> countsBeforeFailure = new HashMap<>();

        doAnswer(invocation -> {
            countsBeforeFailure.putAll(getCounts());

            throw new IllegalStateException("The last step failed");
        })
            .when(appBuilderPlanService)
            .save(any());

        assertThatThrownBy(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, newPlan(newRequestsTable())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The last step failed");

        assertThat(countsBeforeFailure).isEqualTo(
            Map.of(
                "app", 1L, "app_builder_plan", 0L, "app_data_table", 1L, "app_instance", 1L, "data_table", 1L,
                "physical data table", 1L, "project", 2L));
        assertThat(getCounts()).isEqualTo(counts);
    }

    @Test
    void testCreateAppRefusesExistingName() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of()));

        assertPlanInvalid(newPlan(projectId, List.of(), List.of()), APP_NAME, "app " + state.appId());

        long existingProjectId = createProject(APP_NAME.toUpperCase());

        assertPlanInvalid(newPlan(), APP_NAME.toUpperCase(), "projectId " + existingProjectId);

        hideProject(existingProjectId);

        runAsUser("colleague", () -> assertThat(getProblem(newPlan())).contains("another name")
            .doesNotContain(String.valueOf(existingProjectId)));
    }

    @Test
    void testReviewPlanReportsProblems() {
        long targetDataTableId = createDataTable("targets", new ColumnSpec("name", ColumnType.STRING));
        long linkedDataTableId = createDataTable(
            "linked",
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.CLEAR, null)));
        long dataTableId = createDataTable("requests", new ColumnSpec("item", ColumnType.STRING));
        DeployedWorkflow openWorkflow = deployWorkflow(createProject("Warehouse"), OPEN_SCHEMA);
        ProjectWorkflow openProjectWorkflow = addCallableWorkflow(projectId, "Open", OPEN_SCHEMA);
        long foreignProjectId = createProjectOfAnotherWorkspace();

        List<PlannedColumn> newColumns = List.of(
            new PlannedColumn("item", ColumnType.STRING), new PlannedColumn("requester", ColumnType.STRING));

        Map<String, Long> counts = getCounts();

        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", null, "equipment_requests", newColumns, null, READ_AND_CREATE, "requester",
                    List.of("item", "requester"), null)),
            "'requests'", "owner column 'requester' cannot be writable");
        assertProblem(
            newPlan(newTable("requests", "equipment_requests", List.of(new PlannedColumn("Item", ColumnType.STRING)))),
            "'Item'", "[a-z_][a-z0-9_]*");
        assertProblem(newPlan(newExistingTable(linkedDataTableId, List.of("target"), READ)), "link column 'target'");
        assertProblem(newPlan(newExistingTable(987654L, List.of("item"), READ)), "987654", "not found");
        assertProblem(newPlan(newExistingTable(dataTableId, List.of(), READ)), "'requests'", "columns", "item");
        assertProblem(newPlan(newExistingTable(dataTableId, List.of("price"), READ)), "'requests'", "'price'");
        assertProblem(
            newPlan(
                projectId, List.of(),
                List.of(new PlannedWorkflow("open", "Opens", openProjectWorkflow.getUuidAsString(), null))),
            "'open'", "undeclared properties");
        assertProblem(
            newPlan(null, List.of(), List.of(openWorkflow.toPlannedWorkflow("notify"))), "'notify'",
            "undeclared properties");
        assertProblem(
            newPlan(foreignProjectId, List.of(), List.of(newWorkflow("approve"))),
            "Project " + foreignProjectId + " not found");
        assertProblem(newPlan("Equipment\u0007", null), "name", "control character");
        assertProblem(newPlan(APP_NAME, "Ask for\u0000"), "description", "control character");
        assertProblem(newPlan(null, Collections.nCopies(11, newRequestsTable()), List.of()), "10 data tables");

        assertThat(getCounts()).isEqualTo(counts);
    }

    @Test
    void testReviewPlanReportsLimits() {
        List<PlannedColumn> tooManyColumns = new ArrayList<>();

        for (int index = 0; index < 51; index++) {
            tooManyColumns.add(new PlannedColumn("column_" + index, ColumnType.STRING));
        }

        assertProblem(newPlan("a".repeat(257), null), "256");
        assertProblem(newPlan(newTable("requests", "requests", tooManyColumns)), "'requests'", "50 columns");
        assertProblem(
            newPlan(null, List.of(), Collections.nCopies(21, newWorkflow("approve"))), "20 workflows");
        assertProblem(newPlan(Collections.nCopies(21, "Requests")), "20 screens");
        assertProblem(newPlan(List.of("a".repeat(201))), "Screen 1", "200");
        assertProblem(
            newPlan(null, List.of(), List.of(new PlannedWorkflow("approve", "a".repeat(501), null, null))),
            "'approve'", "500");

        assertThat(
            byteChefAppBuilderFacade.reviewNewPlan(
                workspaceId,
                new ByteChefAppPlanDTO(
                    "a".repeat(256), null, null, Collections.nCopies(20, "a".repeat(200)),
                    List.of(newTable("requests", "requests", tooManyColumns.subList(0, 50))),
                    List.of(new PlannedWorkflow("approve", "a".repeat(500), null, null))))
                .problems()).isEmpty();
    }

    @Test
    void testReviewPlanReportsMalformedPlan() {
        PlannedColumn column = new PlannedColumn("name", ColumnType.STRING);

        long takenDataTableId = createDataTable("taken", new ColumnSpec("name", ColumnType.STRING));

        dataTableService.createTable(
            workspaceId, "production_only", "", List.of(new ColumnSpec("name", ColumnType.STRING)),
            Environment.PRODUCTION.ordinal());

        assertProblem(newPlan(" ", null), "name");
        assertProblem(newPlan(null, Arrays.asList((PlannedTable) null), List.of()), "Data table 1");
        assertProblem(newPlan(null, List.of(), Arrays.asList((PlannedWorkflow) null)), "Workflow 1");
        assertProblem(newPlan(newTable("Requests", "requests", List.of(column))), "key must match");
        assertProblem(newPlan(newTable(null, "requests", List.of(column))), "key must match");
        assertProblem(
            newPlan(
                null,
                List.of(
                    newTable("my-requests", "first", List.of(column)),
                    newTable("my_requests", "second", List.of(column))),
                List.of()),
            "my_requests", "my-requests");
        assertProblem(
            newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("approve"))), "'approve'",
            "more than once");
        assertProblem(
            newPlan(
                null,
                List.of(newTable("first", "requests", List.of(column)),
                    newTable("second", "requests", List.of(column))),
                List.of()),
            "'second'", "'requests'");
        assertProblem(newPlan(newTable("requests", "dt_requests", List.of(column))), "dt_requests");
        assertProblem(
            newPlan(newTable("requests", "Taken", List.of(column))), "already exists",
            "dataTableId " + takenDataTableId);

        assertThat(getProblem(newPlan(newTable("requests", "production_only", List.of(column)))))
            .contains("already exists", "another name")
            .doesNotContain("dataTableId");

        assertProblem(newPlan(newTable("requests", null, List.of(column))), "dataTableId", "newTableName");
        assertProblem(newPlan(newTable("requests", "requests", List.of())), "at least one column");
        assertProblem(
            newPlan(new PlannedTable("requests", null, "requests", List.of(column), null, null, null, null, null)),
            "operation");
        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", null, "requests", List.of(column), List.of("name"), READ, null, null, null)),
            "columns");
        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", takenDataTableId, null, List.of(column), List.of("name"), READ, null, null, null)),
            "newColumns");
        assertProblem(newPlan(newTable("requests", "requests", List.of(column, column))), "'name'", "more than once");

        for (String columnName : Arrays.asList("id", "first name", "", null, "a".repeat(64))) {
            assertProblem(
                newPlan(
                    newTable("requests", "requests", List.of(new PlannedColumn(columnName, ColumnType.STRING)))),
                "olumn");
        }

        for (ColumnType columnType : Arrays.asList(ColumnType.LINK, null)) {
            assertProblem(
                newPlan(newTable("requests", "requests", List.of(new PlannedColumn("name", columnType)))), "'name'");
        }

        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", null, "requests", List.of(column), null, READ, null, null,
                    Map.of("name", new AppServerSetValue(null, "x")))),
            "'name'", "type");
        assertProblem(
            newPlan(null, List.of(), List.of(new PlannedWorkflow("approve", "Approves", null, 7L))),
            "projectDeploymentId", "workflowUuid");
        assertProblem(
            newPlan(null, List.of(), List.of(new PlannedWorkflow("approve", null, null, null))), "purpose");
    }

    @Test
    void testReviewPlanRefusesEmptyNames() {
        long dataTableId = createDataTable("existing", new ColumnSpec("item", ColumnType.STRING));
        List<PlannedColumn> newColumns = List.of(new PlannedColumn("item", ColumnType.STRING));
        Map<String, AppServerSetValue> serverSetValues = Map.of(
            "", new AppServerSetValue(AppServerSetValueType.CONSTANT, "x"));

        for (String ownerColumn : List.of("", " ")) {
            assertProblem(
                newPlan(
                    new PlannedTable("requests", null, "requests", newColumns, null, READ, ownerColumn, null, null)),
                "Owner column '" + ownerColumn + "'");
            assertProblem(
                newPlan(
                    new PlannedTable(
                        "requests", dataTableId, null, null, List.of("item"), READ, ownerColumn, null, null)),
                "Owner column '" + ownerColumn + "'");
        }

        assertProblem(
            newPlan(
                new PlannedTable("requests", null, "requests", newColumns, null, READ, null, List.of(""), null)),
            "Writable column ''");
        assertProblem(
            newPlan(
                new PlannedTable("requests", null, "requests", newColumns, null, READ, null, null, serverSetValues)),
            "Server-set column ''");
        assertProblem(newPlan(newExistingTable(dataTableId, List.of(""), READ)), "no column ''");
        assertProblem(newPlan(newTable("", "requests", newColumns)), "Data table 1", "key must match");
        assertProblem(newPlan(newTable("requests", "", newColumns)), "name must not be empty");
        assertProblem(newPlan("", null), "needs a name");
        assertProblem(newPlan(List.of("")), "Screen 1");
        assertProblem(newPlan(null, List.of(), List.of(newWorkflow(""))), "Workflow 1", "key must match");
        assertProblem(
            newPlan(projectId, List.of(), List.of(new PlannedWorkflow("approve", "Approves", "", null))),
            "'approve'");
        assertProblem(
            newPlan(null, List.of(), List.of(new PlannedWorkflow("approve", "Approves", "", null))), "'approve'");
    }

    @Test
    void testReviewPlanRefusesUnusableWorkflows() {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        DeployedWorkflow ownWorkflow = deployWorkflow(projectId, CLOSED_SCHEMA);
        long warehouseProjectId = createProject("Warehouse");
        DeployedWorkflow otherWorkflow = deployWorkflow(warehouseProjectId, CLOSED_SCHEMA);

        assertProblem(
            newPlan(
                null, List.of(),
                List.of(new PlannedWorkflow("approve", "Approves", projectWorkflow.getUuidAsString(), null))),
            "'approve'", "new project");
        assertProblem(
            newPlan(
                projectId, List.of(), List.of(new PlannedWorkflow("notify", "x", otherWorkflow.workflowUuid(), null))),
            "'notify'", "not in the draft");
        assertProblem(
            newPlan(projectId, List.of(), List.of(ownWorkflow.toPlannedWorkflow("notify"))), "'notify'",
            "without projectDeploymentId");
        assertProblem(
            newPlan(
                null, List.of(), List.of(new PlannedWorkflow("notify", "x", otherWorkflow.workflowUuid(), 987654L))),
            "'notify'", "987654");
        assertProblem(
            newPlan(
                null, List.of(),
                List.of(new PlannedWorkflow("notify", "x", "no-uuid", otherWorkflow.projectDeploymentId()))),
            "'notify'", "no-uuid");

        hideProject(warehouseProjectId);

        runAsUser(
            "colleague",
            () -> assertProblem(
                newPlan(null, List.of(), List.of(otherWorkflow.toPlannedWorkflow("notify"))), "'notify'",
                "cannot run the workflow"));
    }

    @Test
    void testReviewPlanRefusesNewWorkflowsInACodeProject() {
        when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(projectId))
            .thenReturn(Optional.of(new CodeWorkflowInfo("java")));

        assertProblem(newPlan(projectId, List.of(), List.of(newWorkflow("approve"))), "Billing", "code");

        assertThat(
            byteChefAppBuilderFacade.reviewNewPlan(workspaceId, newPlan(projectId, List.of(), List.of()))
                .problems()).isEmpty();
    }

    @Test
    void testReviewPlanRefusesConflictingNeedsOfOneTable() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING));
        List<String> columns = List.of("item", "requester");

        PlannedTable ownRequests = new PlannedTable(
            "own-requests", dataTableId, null, null, columns, READ, "requester", null, null);
        PlannedTable allRequests = new PlannedTable(
            "all-requests", dataTableId, null, null, columns, Set.of(AppDataTableOperation.UPDATE), null,
            List.of("requester"), null);

        assertProblem(
            newPlan(null, List.of(ownRequests, allRequests), List.of()), "'all-requests'", "owner column");
        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", dataTableId, null, null, List.of("item"), READ, "requester", null, null)),
            "'requester'", "columns");
    }

    @Test
    void testReviewPlanListsWorkflowsTriggeredByTable() {
        long dataTableId = createDataTable("requests", new ColumnSpec("item", ColumnType.STRING));
        long warehouseProjectId = createProject("Warehouse");
        DeployedWorkflow deployedWorkflow = deployWorkflow(warehouseProjectId, CLOSED_SCHEMA);

        for (DataTableWebhookType dataTableWebhookType : DataTableWebhookType.values()) {
            addWebhook(dataTableId, deployedWorkflow.projectDeploymentId(), deployedWorkflow, dataTableWebhookType);
        }

        addWebhook(dataTableId, -1, deployedWorkflow, DataTableWebhookType.RECORD_CREATED);

        assertThat(getTriggeredWorkflowNames(dataTableId, READ)).isEmpty();
        assertThat(getTriggeredWorkflowNames(dataTableId, Set.of(AppDataTableOperation.CREATE)))
            .isEqualTo(Map.of("requests", List.of("Notify the warehouse")));

        hideProject(warehouseProjectId);

        runAsUser(
            "colleague",
            () -> assertThat(getTriggeredWorkflowNames(dataTableId, Set.of(AppDataTableOperation.CREATE)))
                .isEqualTo(Map.of("requests", List.of("a workflow you cannot see"))));
    }

    @Test
    void testReviewChangedPlan() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of()));

        long otherAppId = createApp("Other", AppKind.BYTECHEF);

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewChangedPlan(
            workspaceId, state.appId(), newPlan(null, List.of(newRequestsTable()), List.of()));

        assertThat(review.problems()).isEmpty();
        assertThat(review.projectName()).isEqualTo("Billing");

        assertThat(
            byteChefAppBuilderFacade.reviewChangedPlan(
                workspaceId, state.appId(), newPlan(createProject("Warehouse"), List.of(), List.of()))
                .problems()).singleElement()
                    .asString()
                    .contains("project " + projectId);
        assertThat(
            byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), newPlan("Other", null))
                .problems()).singleElement()
                    .asString()
                    .contains("'Other'", "app " + otherAppId);

        long standaloneAppId = createStandaloneApp("Portal");

        assertErrorType(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, standaloneAppId, newPlan()),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(createWorkspace(), state.appId(), newPlan()),
            AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppBuilderFacade.getState(standaloneAppId), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        appFacade.deleteApp(otherAppId);

        assertErrorType(() -> byteChefAppBuilderFacade.getState(otherAppId), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testStateFollowsTheDraftOfAnAppMadeByHand() {
        long appId = createByteChefApp("By hand");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.plan()).isEqualTo(
            new ByteChefAppPlanDTO("By hand", "By hand description", projectId, null, null, null));
        assertThat(state.pendingWorkflowKeys()).isEmpty();
        assertThat(state.draftAccepted()).isFalse();

        acceptDraft(appId);

        ByteChefAppBuilderStateDTO acceptedState = byteChefAppBuilderFacade.getState(appId);

        assertThat(acceptedState.draftAccepted()).isTrue();
        assertThat(acceptedState.acceptedSourceSha256()).isEqualTo(
            appService.getApp(appId)
                .getAcceptedSourceHash());

        editDraft(appId, "changed");

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .draftAccepted()).isFalse();
    }

    @Test
    void testStoredPlanIgnoresUnknownFields() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        jdbcTemplate.update("UPDATE app_builder_plan SET plan = REPLACE(plan, '\"key\":', '\"later\":1,\"key\":')");
        jdbcTemplate.update(
            "UPDATE app_builder_plan SET plan = REGEXP_REPLACE(plan, '^\\{', '{\"connections\":[{}],')");

        assertThat(byteChefAppBuilderFacade.getState(state.appId())
            .plan()).isEqualTo(state.plan());
    }

    @Test
    void testCreateAppRequiresAppManageInDevelopment() {
        DeployedWorkflow deployedWorkflow = deployWorkflow(createProject("Warehouse"), CLOSED_SCHEMA);

        ByteChefAppPlanDTO plan = newPlan(
            null, List.of(newRequestsTable()),
            List.of(newWorkflow("approve"), deployedWorkflow.toPlannedWorkflow("notify")));

        PermissionScopeRegistry permissionScopeRegistry = new PermissionScopeRegistry(
            List.of(
                new AppPermissionScopeProvider(), new DataTablePermissionScopeProvider(),
                new ProjectPermissionScopeProvider()));

        Set<String> editorScopes = permissionScopeRegistry.getScopeNames(WorkspaceRole.EDITOR);

        assertThat(editorScopes).contains("DATA_TABLE_CREATE", "PROJECT_CREATE");

        when(permissionService.hasWorkspaceScope(anyLong(), anyString()))
            .thenAnswer(invocation -> editorScopes.contains(invocation.<String>getArgument(1)));
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any()))
            .thenAnswer(invocation -> editorScopes.contains(invocation.<String>getArgument(1)));

        Map<String, Long> counts = getCounts();

        assertWorkspaceMethodsDenied(plan);

        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), eq("APP_MANAGE"), eq(Environment.DEVELOPMENT)))
            .thenReturn(false);

        assertWorkspaceMethodsDenied(plan);

        assertThat(getCounts()).isEqualTo(counts);

        when(permissionService.hasWorkspaceScope(anyLong(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any())).thenReturn(true);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        when(
            permissionService.hasResourceScopeInEnvironment(
                any(), eq("App"), eq("APP_MANAGE"), eq(Environment.DEVELOPMENT))).thenReturn(false);

        assertThatThrownBy(() -> byteChefAppBuilderFacade.getState(state.appId()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), plan))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @WithMockUser(username = "colleague", authorities = AuthorityConstants.USER)
    void testPrivateProjectOfSomeoneElseIsRefused() {
        hideProject(projectId);

        ByteChefAppPlanDTO plan = newPlan(projectId, List.of(newRequestsTable()), List.of(newWorkflow("approve")));

        assertErrorType(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, plan), AppErrorType.APP_PROJECT_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, newPlan(987654L, List.of(), List.of())),
            AppErrorType.APP_PROJECT_NOT_FOUND);
        assertProblem(plan, "Project " + projectId + " not found");
    }

    @Test
    void testGetAppsLeavesOutHiddenProjects() {
        long hiddenAppId = createApp("Hidden", AppKind.BYTECHEF);

        createStandaloneApp("Portal");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newPlan());

        assertThat(byteChefAppBuilderFacade.getApps(workspaceId)).extracting(ByteChefAppSummaryDTO::appId)
            .containsExactlyInAnyOrder(state.appId(), hiddenAppId);

        hideProject(projectId);

        runAsUser("colleague", () -> {
            assertThat(byteChefAppBuilderFacade.getApps(workspaceId)).extracting(ByteChefAppSummaryDTO::appId)
                .containsExactly(state.appId());
            assertErrorType(() -> byteChefAppBuilderFacade.getState(hiddenAppId), AppErrorType.APP_NOT_FOUND);
        });
    }

    @Test
    void testReviewPlanReportsMissingDataTableCreate() {
        when(permissionService.hasWorkspaceScope(workspaceId, "DATA_TABLE_CREATE")).thenReturn(false);

        assertProblem(newPlan(newRequestsTable()), "data table", "DATA_TABLE_CREATE");
        assertThat(
            byteChefAppBuilderFacade.reviewNewPlan(workspaceId, newPlan())
                .problems()).isEmpty();
    }

    @Test
    void testReviewPlanReportsMissingProjectCreate() {
        when(permissionService.hasWorkspaceScope(workspaceId, "PROJECT_CREATE")).thenReturn(false);

        assertProblem(newPlan(newRequestsTable()), "project", "PROJECT_CREATE");
        assertThat(
            byteChefAppBuilderFacade.reviewNewPlan(workspaceId, newPlan(projectId, List.of(), List.of()))
                .problems()).isEmpty();
    }

    @Test
    void testDeployWorkflowsPublishesDeploysAndNeeds() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()));

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(
            Map.of("approve", projectWorkflow.getUuidAsString()));

        ProjectDeployment projectDeployment = getOnlyProjectDeployment(state.projectId());

        assertThat(projectDeployment.isEnabled()).isTrue();
        assertThat(projectDeployment.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(isWorkflowEnabled(projectDeployment.getId())).isTrue();
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId()).isEqualTo(projectDeployment.getId());
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
        assertThat(appVersionService.fetchAppVersion(state.appId(), projectDeployment.getProjectVersion())).isEmpty();

        ByteChefAppBuilderStateDTO deployedState = deployment.state();

        assertThat(deployedState.pendingWorkflowKeys()).isEmpty();
        assertThat(deployedState.missingNeeds()).isEmpty();
        assertThat(deployedState.workflowsDeployed()).isTrue();
        assertThat(deployedState.workflows()).containsExactly(
            new NeededWorkflow("approve", "Approve", CLOSED_SCHEMA, null));
        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(deployedState);
    }

    @Test
    void testDeployWorkflowsRefusesKnownWorkflow() {
        ProjectWorkflow knownWorkflow = addCallableWorkflow(projectId, "Known", CLOSED_SCHEMA);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of(newWorkflow("approve"))));

        String knownWorkflowUuid = knownWorkflow.getUuidAsString();

        for (String workflowUuid : List.of(knownWorkflowUuid, knownWorkflowUuid.toUpperCase())) {
            assertDeployRefused(
                state.appId(), Map.of("approve", workflowUuid), "'approve'", knownWorkflowUuid, "existing");
        }
    }

    @Test
    void testDeployWorkflowsRefusesMissingKeyAndOpenSchema() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        String approveUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();
        String nestedOpenSchema = """
            {"type": "object", "properties": {"request": {"type": "object"}}, "additionalProperties": false}""";
        String openUuid = addCallableWorkflow(state.projectId(), "Reject", nestedOpenSchema).getUuidAsString();

        assertDeployRefused(state.appId(), Map.of("approve", approveUuid), "'reject'");
        assertDeployRefused(
            state.appId(), Map.of("approve", approveUuid, "reject", openUuid), "'reject'",
            "'#/properties/request'");
        assertDeployRefused(
            state.appId(), Map.of("approve", approveUuid, "reject", approveUuid), "'reject'", "'approve'");
        assertDeployRefused(
            state.appId(), Map.of("approve", approveUuid, "reject", approveUuid, "other", openUuid), "'other'");
        assertDeployRefused(state.appId(), Map.of("approve", approveUuid, "reject", "no-uuid"), "no-uuid");
    }

    @Test
    void testUnplannedWorkflowNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        addCallableWorkflow(state.projectId(), "Left behind", CLOSED_SCHEMA);

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.PUBLISH_NEEDS_APPROVAL, "'Left behind'", "publishProjectWithApps");
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(Map.of("approve", workflowUuid));
    }

    @Test
    void testOtherContentOfTheProjectNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        appFacade.createApp(state.projectId(), "Neighbour", null, AppKind.STANDALONE, null, false);

        ProjectWorkflow agentWorkflow = addCallableWorkflow(state.projectId(), "Helper", CLOSED_SCHEMA);

        jdbcTemplate.update(
            "UPDATE project_workflow SET type = ? WHERE id = ?", ProjectWorkflowType.AI_AGENT.ordinal(),
            agentWorkflow.getId());

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.PUBLISH_NEEDS_APPROVAL, "app 'Neighbour'", "agent 'Helper'");
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    @Test
    void testAcceptedScreensNeedApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        acceptScreens(state.appId());

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.PUBLISH_NEEDS_APPROVAL, "screens");
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    @Test
    void testWorkflowWithConnectionNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        Map<String, String> workflowUuids = Map.of("approve", projectWorkflow.getUuidAsString());

        ConnectionDefinition connectionDefinition = mock(ConnectionDefinition.class);
        ConnectionDTO connection = ConnectionDTO.builder()
            .active(true)
            .componentName("slack")
            .id(7L)
            .name("Team chat")
            .build();

        when(connectionDefinition.getVersion()).thenReturn(1);
        when(connectionDefinitionService.getConnectionDefinition("slack", 1)).thenReturn(connectionDefinition);
        when(workspaceConnectionFacade.getConnections(eq(workspaceId), eq("slack"), any(), any(), any()))
            .thenReturn(List.of(connection));

        for (boolean required : List.of(true, false)) {
            when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
                .thenReturn(List.of(ComponentConnection.of("slack_1", "slack", 1, required)));

            assertOutcome(
                byteChefAppBuilderFacade.deployWorkflows(state.appId(), workflowUuids),
                Outcome.DEPLOYMENT_NEEDS_APPROVAL, "'Approve'", "slack", "slack_1", "createProjectDeployment");
            assertThat(getCount("project_deployment")).isZero();
            assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
            assertThat(getAppBuilderPlan(state.appId()).isWorkflowsDeployed()).isFalse();
        }

        long projectDeploymentId = deployVersion(state.projectId(), 1);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), workflowUuids);

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
    }

    @Test
    void testWorkflowWithRequiredInputNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        Map<String, Object> definition = new HashMap<>(
            JsonUtils.readMap(callableDefinition("Approve", CLOSED_SCHEMA)));

        definition.put(
            "inputs",
            List.of(
                Map.of("name", "approver", "type", "string", "required", true),
                Map.of("name", "note", "type", "string", "required", false)));

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            state.projectId(), JsonUtils.write(definition));

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()));

        assertOutcome(deployment, Outcome.DEPLOYMENT_NEEDS_APPROVAL, "'Approve'", "'approver'");
        assertThat(deployment.message()).doesNotContain("'note'");
        assertThat(getCount("project_deployment")).isZero();
    }

    @Test
    void testChangedWorkflowNeedsApprovalAfterPublishWithoutDeployment() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
            .thenReturn(List.of(ComponentConnection.of("slack_1", "slack", 1, true)));

        assertThat(
            byteChefAppBuilderFacade
                .deployWorkflows(state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()))
                .outcome()).isEqualTo(Outcome.DEPLOYMENT_NEEDS_APPROVAL);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString())).thenReturn(List.of());

        changeWorkflow(state.projectId(), projectWorkflow.getUuidAsString(), "Approve everything");

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.PUBLISH_NEEDS_APPROVAL,
            "already published");
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
        assertThat(getCount("project_deployment")).isZero();
    }

    @Test
    void testWorkflowChangedToOpenSchemaIsRefused() {
        assertChangedWorkflowRefused(
            callableDefinition("Approve", OPEN_SCHEMA), "'approve'", "accepts undeclared properties");
    }

    @Test
    void testWorkflowChangedToScheduleIsRefused() {
        assertChangedWorkflowRefused(
            newDefinition(newScheduleTrigger("trigger_1", false)), "'approve'", "no Call-workflow trigger");
    }

    @Test
    void testDeployWorkflowsRefreshesSavedSchemas() {
        long appId = createByteChefApp("By hand");
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();
        Map<String, Object> savedInputSchema = Map.of("type", "object", "additionalProperties", false);

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "approve", new WorkflowNeed(getProjectUuid(projectId), workflowUuid, savedInputSchema, null)),
                Map.of(), Map.of(), Map.of()));

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(appId, Map.of())
                .outcome()).isEqualTo(Outcome.PUBLISH_NEEDS_APPROVAL);

        App app = appService.getApp(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        assertThat(acceptedNeeds.workflows()
            .get("approve")
            .inputSchema()).isEqualTo(JsonUtils.readMap(CLOSED_SCHEMA));
        assertThat(app.areNeedsAccepted()).isTrue();
    }

    @Test
    void testExtraTriggerNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = projectWorkflowFacade
            .addWorkflow(
                state.projectId(), newDefinition(newCallTrigger(), newScheduleTrigger("everyMinute", false)))
            .getUuidAsString();

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.DEPLOYMENT_NEEDS_APPROVAL, "'Approve'", "'everyMinute'", "createProjectDeployment");
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
        assertThat(getCount("project_deployment")).isZero();
        assertThat(getAppBuilderPlan(state.appId()).isWorkflowsDeployed()).isFalse();
        verify(triggerLifecycleFacade, never())
            .executeTriggerEnable(any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    void testDisabledExtraTriggerNeedsNoApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = projectWorkflowFacade
            .addWorkflow(
                state.projectId(), newDefinition(newCallTrigger(), newScheduleTrigger("everyMinute", true)))
            .getUuidAsString();

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid))
                .outcome()).isEqualTo(Outcome.DEPLOYED);
    }

    @Test
    void testRemovedAppOfThePublishedVersionNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        long neighbourAppId = appFacade
            .createApp(state.projectId(), "Neighbour", null, AppKind.STANDALONE, null, false)
            .id();

        appDraftFacade.updateNeeds(neighbourAppId, connectionNeeds("sendMessage"));

        projectFacade.publishProject(state.projectId(), null, false);

        appFacade.deleteApp(neighbourAppId);

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.PUBLISH_NEEDS_APPROVAL, "published version", "app 'Neighbour'");
        assertThat(getCount("project_deployment")).isZero();
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);

        projectFacade.publishProjectWithDraftWorkflows(state.projectId(), null, false);

        Long projectDeploymentId = projectDeploymentFacade
            .deployProject(state.projectId(), null, List.of(workflowUuid), List.of(), Map.of())
            .projectDeploymentId();

        assertThat(projectDeploymentId).isNotNull();

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of())
                .outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(2);
    }

    @Test
    void testDeploymentOwnedByAFeatureIsSkipped() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of(newWorkflow("approve"))));
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        long projectDeploymentId = deployProject(projectId);

        doReturn(
            Map.of(
                projectDeploymentId,
                new ProjectDeploymentOwnerReference(ProjectDeploymentOwner.API_COLLECTION, "Orders")))
                    .when(projectOwnershipService)
                    .getProjectDeploymentOwnerReferences(any());

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.DEPLOYMENT_NEEDS_APPROVAL, "createProjectDeployment");
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId()).isNull();
    }

    @Test
    void testFailedDeploymentLeavesNothingBehind() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        doThrow(new IllegalStateException("The trigger failed"))
            .when(triggerLifecycleFacade)
            .executeTriggerEnable(any(), any(), any(), any(), any(), any(), anyLong());

        assertThatThrownBy(
            () -> byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)))
                .hasMessage("The trigger failed");

        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(state);
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
        assertThat(getCount("project_deployment")).isZero();
    }

    @Test
    void testDeployWorkflowsAfterApprovedDeployment() {
        ByteChefAppBuilderStateDTO createdProjectState = createAppWithNewWorkflow();

        assertDeployedAfterApproval(createdProjectState);

        ByteChefAppBuilderStateDTO existingProjectState = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of(newWorkflow("approve"))));

        String workflowUuid = assertDeployedAfterApproval(existingProjectState);

        changeWorkflow(projectId, workflowUuid, "Approve again");

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(existingProjectState.appId(), Map.of())
                .outcome()).isEqualTo(Outcome.PUBLISH_NEEDS_APPROVAL);

        long secondProjectDeploymentId = deployProject(projectId);

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(existingProjectState.appId(), Map.of())
                .outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(getPreview(existingProjectState.appId()).getWorkflowProjectDeploymentId())
            .isEqualTo(secondProjectDeploymentId);
        assertThat(getPublishedVersionCount(projectId)).isEqualTo(2);
    }

    @Test
    void testDisabledDeploymentIsNotUsed() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of(newWorkflow("approve"))));
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        long projectDeploymentId = deployProject(projectId);

        jdbcTemplate.update("UPDATE project_deployment SET enabled = FALSE WHERE id = ?", projectDeploymentId);

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call toggleProjectDeployment with projectDeploymentId %s and enabled true".formatted(
                projectDeploymentId));

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE WHERE id = ?", projectDeploymentId);
        jdbcTemplate.update(
            "UPDATE project_deployment_workflow SET enabled = FALSE WHERE project_deployment_id = ?",
            projectDeploymentId);

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "Call updateProjectDeploymentWorkflow with projectDeploymentId %s, workflowId ".formatted(
                projectDeploymentId));
    }

    @Test
    void testUpdatePlanReplacesARebuiltWorkflowInOneStep() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow deletedWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", deletedWorkflow.getUuidAsString()));

        List<ProjectWorkflow> draftWorkflows = projectWorkflowService.getProjectWorkflows(state.projectId(), 2);

        ProjectWorkflow draftWorkflow = draftWorkflows.getFirst();

        projectWorkflowFacade.deleteWorkflow(draftWorkflow.getWorkflowId());

        String rebuiltUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        assertDeployRefused(state.appId(), Map.of(), "'approve'");
        assertDeployRefused(state.appId(), Map.of("approve", rebuiltUuid), "'approve'");

        byteChefAppBuilderFacade.updatePlan(
            state.appId(),
            newPlan(
                null, List.of(),
                List.of(new PlannedWorkflow("approve", "Approves a request", rebuiltUuid, null))));

        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(Map.of("approve", rebuiltUuid));
        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.PUBLISH_NEEDS_APPROVAL,
            "rollbackProjectDeployment");

        projectFacade.publishProject(state.projectId(), null, false);

        ProjectDeployment projectDeployment = getOnlyProjectDeployment(state.projectId());

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.DEPLOYMENT_NEEDS_APPROVAL,
            "rollbackProjectDeployment with projectDeploymentId %s and projectVersion 2".formatted(
                projectDeployment.getId()));
    }

    @Test
    void testDeployWorkflowsInExistingProjectOnlyAddsNeeds() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(projectId, List.of(), List.of(newWorkflow("approve"))));
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", workflowUuid));

        assertOutcome(deployment, Outcome.PUBLISH_NEEDS_APPROVAL, "publishProjectWithApps");
        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(Map.of("approve", workflowUuid));
        assertThat(deployment.state()
            .pendingWorkflowKeys()).isEmpty();
        assertThat(getPublishedVersionCount(projectId)).isZero();
        assertThat(getCount("project_deployment")).isZero();
    }

    @Test
    void testSecondDeploymentNeedsApproval() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid))
                .outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of())
                .outcome()).isEqualTo(Outcome.DEPLOYED);

        changeWorkflow(state.projectId(), workflowUuid, "Approve everything");

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.PUBLISH_NEEDS_APPROVAL,
            "the one deployment that the plan covers is already done", "publishProjectWithApps");
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
    }

    @Test
    void testDeployWorkflowsWithoutWorkflowsDeploysNothing() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newPlan());

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.DEPLOYED, "no workflow");
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    @Test
    void testUpdatePlanChangesNeedsAndChoices() {
        long equipmentId = createDataTable(
            "equipment", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("price", ColumnType.NUMBER));
        long notesId = createDataTable("notes", new ColumnSpec("text", ColumnType.STRING));

        PlannedTable equipment = newExistingTable("equipment", equipmentId, List.of("item"));
        PlannedTable notes = newExistingTable("notes", notesId, List.of("text"));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId,
            newPlan(null, List.of(newRequestsTable(), equipment, notes), List.of(newWorkflow("approve"))));

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        long chosenEquipmentId = createDataTable("spare_equipment", new ColumnSpec("item", ColumnType.STRING));

        jdbcTemplate.update("UPDATE app_data_table SET data_table_id = ? WHERE key = 'equipment'", chosenEquipmentId);

        Long workflowProjectDeploymentId = getPreview(state.appId()).getWorkflowProjectDeploymentId();
        long requestsId = getDataTable("equipment_requests").getId();

        Set<AppDataTableOperation> operations = Set.of(
            AppDataTableOperation.READ, AppDataTableOperation.CREATE, AppDataTableOperation.UPDATE);

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(),
            new ByteChefAppPlanDTO(
                "Equipment", null, null, List.of("My requests", "Offices"),
                List.of(
                    newCreatedRequestsTable(requestsId, operations),
                    newExistingTable("equipment", chosenEquipmentId, List.of("item")),
                    newTable("offices", "offices", List.of(new PlannedColumn("city", ColumnType.STRING)))),
                List.of(newWorkflow("approve"))));

        long officesId = getDataTable("offices").getId();

        assertThat(changedState.tables()).extracting(NeededTable::key)
            .containsExactlyInAnyOrder("requests", "equipment", "offices");
        assertThat(changedState.tables()).filteredOn(neededTable -> "requests".equals(neededTable.key()))
            .extracting(NeededTable::operations)
            .containsExactly(operations);
        assertThat(changedState.workflows()).extracting(NeededWorkflow::key)
            .containsExactly("approve");
        assertThat(changedState.pendingWorkflowKeys()).isEmpty();
        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(changedState.name()).isEqualTo("Equipment");
        assertThat(appService.getApp(state.appId())
            .getDescription()).isNull();
        assertThat(getTableChoices(state.appId())).isEqualTo(
            Map.of("requests", requestsId, "equipment", chosenEquipmentId, "offices", officesId));
        assertThat(workflowProjectDeploymentId).isNotNull();
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId())
            .isEqualTo(workflowProjectDeploymentId);
        assertThat(dataTableService.fetchDataTable(workspaceId, "notes")).isPresent();

        ByteChefAppPlanDTO changedPlan = Objects.requireNonNull(changedState.plan());

        assertThat(changedPlan.tables()).contains(
            new PlannedTable("offices", officesId, null, null, List.of("city"), READ, null, null, null));
    }

    @Test
    void testUpdatePlanChangesTheChoiceOfAChangedKey() {
        long firstId = createDataTable("first", new ColumnSpec("item", ColumnType.STRING));
        long secondId = createDataTable("second", new ColumnSpec("item", ColumnType.STRING));
        DeployedWorkflow deployedWorkflow = deployWorkflow(createProject("Warehouse"), CLOSED_SCHEMA);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId,
            newPlan(
                null, List.of(newExistingTable(firstId, List.of("item"), READ)),
                List.of(deployedWorkflow.toPlannedWorkflow("notify"))));

        long secondProjectDeploymentId = deployProject(deployedWorkflow.projectId());

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(),
            newPlan(
                null, List.of(newExistingTable(secondId, List.of("item"), READ)),
                List.of(
                    new PlannedWorkflow(
                        "notify", "Tells the warehouse", deployedWorkflow.workflowUuid(),
                        secondProjectDeploymentId))));

        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getTableChoices(state.appId())).isEqualTo(Map.of("requests", secondId));
        assertThat(appNeedFillings.getConfirmedNeeds(state.previewInstanceId())
            .workflows()
            .get("notify")).extracting(Confirmed::fillingId)
                .containsExactly(secondProjectDeploymentId);
    }

    @Test
    void testUnchangedPlanOfAStudioAppChangesNothing() {
        StudioApp studioApp = createStudioApp();

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(studioApp.appId())
            .plan();

        assertThat(plan.name()).isEqualTo("By hand");
        assertThat(plan.description()).isEqualTo("By hand description");
        assertThat(plan.projectId()).isEqualTo(projectId);
        assertThat(plan.tables()).containsExactly(studioApp.table());
        assertThat(plan.workflows()).containsExactlyInAnyOrder(
            new PlannedWorkflow("approve", null, studioApp.workflowUuid(), null),
            new PlannedWorkflow(
                "notify", null, studioApp.deployedWorkflow()
                    .workflowUuid(),
                studioApp.deployedWorkflow()
                    .projectDeploymentId()));

        assertUnchangedPlanChangesNothing(studioApp.appId());

        assertThat(byteChefAppBuilderFacade.getState(studioApp.appId())
            .workflowsDeployed()).isNull();
    }

    @Test
    void testUnchangedPlanOfAStudioAppPassesTheLimitsOfANewPlan() {
        long dataTableId = createDataTable("requests", new ColumnSpec("item", ColumnType.STRING));
        long appId = createByteChefApp("By hand");
        Map<String, TableNeed> tableNeeds = new LinkedHashMap<>();
        Map<String, Long> dataTableIds = new HashMap<>();

        for (int index = 0; index < 11; index++) {
            tableNeeds.put(
                "requests-" + index,
                new TableNeed(
                    "requests", index == 0 ? Map.of() : Map.of("item", ColumnType.STRING),
                    index == 0 ? Set.of(AppDataTableOperation.DELETE) : READ, null, List.of(), Map.of()));
            dataTableIds.put("requests-" + index, dataTableId);
        }

        fillNeeds(
            appId, new AppNeeds(Map.of(), tableNeeds, Map.of(), Map.of()),
            new AppNeedChoices(dataTableIds, Map.of(), Map.of(), Map.of()));

        appFacade.updateApp(appId, null, "First line\nSecond line", null, null);

        assertUnchangedPlanChangesNothing(appId);
    }

    @Test
    void testUnchangedPlanOfAColleagueChangesNothing() {
        StudioApp studioApp = createStudioApp();
        DeployedWorkflow deployedWorkflow = studioApp.deployedWorkflow();

        hideProject(deployedWorkflow.projectId());

        runAsUser("colleague", () -> assertUnchangedPlanChangesNothing(studioApp.appId()));
    }

    @Test
    void testUnchangedPlanWithPendingWorkflowsChangesNothing() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId,
            newPlan(null, List.of(newRequestsTable()), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        assertThat(state.plan()
            .workflows()).containsExactly(newWorkflow("approve"), newWorkflow("reject"));
        assertThat(state.workflowsDeployed()).isFalse();

        assertUnchangedPlanChangesNothing(state.appId());

        String approveUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();
        String rejectUuid = addCallableWorkflow(state.projectId(), "Reject", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", approveUuid, "reject", rejectUuid));

        ByteChefAppBuilderStateDTO deployedState = deployment.state();

        assertThat(deployedState.plan()
            .workflows()).extracting(PlannedWorkflow::workflowUuid)
                .containsExactly(approveUuid, rejectUuid);
        assertThat(deployedState.workflowsDeployed()).isTrue();

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testUnchangedPlanKeepsWhatAPersonChangedInStudio() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId,
            newPlan(null, List.of(newRequestsTable()), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        String approveUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();
        String rejectUuid = addCallableWorkflow(state.projectId(), "Reject", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", approveUuid, "reject", rejectUuid));

        long dataTableId = getDataTable("equipment_requests").getId();

        long chosenDataTableId = createDataTable(
            "archived_requests", new ColumnSpec("item", ColumnType.STRING),
            new ColumnSpec("requester", ColumnType.STRING));

        TableNeed changedTableNeed = new TableNeed(
            "equipment_requests", Map.of("item", ColumnType.STRING, "requester", ColumnType.STRING), READ, "requester",
            List.of(), Map.of());

        fillNeeds(
            state.appId(),
            new AppNeeds(
                Map.of("approve", new WorkflowNeed(getProjectUuid(state.projectId()), approveUuid, null, null)),
                Map.of("requests", changedTableNeed), Map.of(), Map.of()),
            new AppNeedChoices(Map.of("requests", chosenDataTableId), Map.of(), Map.of(), Map.of()));

        appFacade.updateApp(state.appId(), "Renamed", "Changed by a person", null, null);

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(state.appId());

        ByteChefAppPlanDTO plan = changedState.plan();

        assertThat(chosenDataTableId).isNotEqualTo(dataTableId);
        assertThat(plan.name()).isEqualTo("Renamed");
        assertThat(plan.description()).isEqualTo("Changed by a person");
        assertThat(plan.screens()).containsExactly("My requests");
        assertThat(plan.tables()).containsExactly(
            new PlannedTable(
                "requests", chosenDataTableId, null, null, List.of("item", "requester"), READ, "requester", null,
                null));
        assertThat(plan.workflows()).containsExactly(
            new PlannedWorkflow("approve", "Approves a request and tells the requester", approveUuid, null));
        assertThat(changedState.pendingWorkflowKeys()).isEmpty();

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testChangedColumnKeepsTheRestrictionsThatArePlannedAgain() {
        StudioApp studioApp = createStudioApp();
        PlannedTable table = studioApp.table();

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(studioApp.appId())
            .plan();

        PlannedTable restrictedTable = new PlannedTable(
            table.key(), table.dataTableId(), null, null, List.of("createdat", "item", "price", "requester", "status"),
            table.operations(), table.ownerColumn(), table.writableColumns(), table.serverSetValues());

        ByteChefAppPlanDTO restrictedPlan = withTables(plan, List.of(restrictedTable));

        assertThat(getRemovals(studioApp.appId(), restrictedPlan)).isEmpty();

        byteChefAppBuilderFacade.updatePlan(studioApp.appId(), restrictedPlan);

        TableNeed tableNeed = getAcceptedTableNeed(studioApp.appId());

        assertThat(tableNeed.columns()).containsEntry("price", ColumnType.NUMBER)
            .hasSize(5);
        assertThat(tableNeed.ownerColumn()).isEqualTo("requester");
        assertThat(tableNeed.writableColumns()).containsExactly("item");
        assertThat(tableNeed.serverSetValues()).isEqualTo(newServerSetValues());
        assertThat(appService.getApp(studioApp.appId())
            .getDescription()).isEqualTo("By hand description");
        assertThat(getAcceptedWorkflowUuids(studioApp.appId())).containsOnlyKeys("approve", "notify");
    }

    @Test
    void testReviewListsWhatAChangedPlanTakesAway() {
        StudioApp studioApp = createStudioApp();
        PlannedTable table = studioApp.table();

        PlannedTable openTable = new PlannedTable(
            table.key(), table.dataTableId(), null, null, table.columns(),
            Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE, AppDataTableOperation.DELETE), null,
            List.of("item", "status"),
            Map.of("createdat", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-01-01T00:00:00")));

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "By hand", null, null, null, List.of(openTable), List.of(newWorkflow("approve")));

        assertThat(getRemovals(studioApp.appId(), plan)).containsExactlyInAnyOrder(
            "The app loses its description",
            "Data table 'requests': people are no longer limited to their own rows (owner column 'requester')",
            "Data table 'requests': the app can now also delete rows",
            "Data table 'requests': the app can now also write 'status'",
            "Data table 'requests': the server no longer sets 'status'",
            "Data table 'requests': the server sets another value in 'createdat'",
            "The app no longer uses the workflow 'Approve' as 'approve'",
            "The app no longer uses the workflow 'Notify the warehouse' as 'notify'");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.updatePlan(studioApp.appId(), plan);

        assertThat(state.pendingWorkflowKeys()).containsExactly("approve");
        assertThat(state.workflows()).isEmpty();
        assertThat(state.workflowsDeployed()).isFalse();
        assertThat(state.plan()
            .description()).isNull();
        assertThat(getRemovals(studioApp.appId(), newPlan("By hand", null))).containsExactlyInAnyOrder(
            "The app no longer uses the data table 'requests' as 'requests'",
            "The planned workflow 'approve' is no longer built");

        byteChefAppBuilderFacade.updatePlan(studioApp.appId(), newPlan("By hand", null));

        assertThat(appService.getApp(studioApp.appId())
            .getAcceptedNeeds()).isEqualTo(AppNeeds.empty());
    }

    @Test
    void testReviewListsARestrictionThatASecondKeyGoesAround() {
        StudioApp studioApp = createStudioApp();
        PlannedTable table = studioApp.table();

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(studioApp.appId())
            .plan();

        PlannedTable secondTable = new PlannedTable(
            "all-requests", table.dataTableId(), null, null, List.of("item"), READ, null, null, null);

        assertThat(getRemovals(studioApp.appId(), withTables(plan, List.of(table, secondTable)))).containsExactly(
            "Data table 'all-requests': people are no longer limited to their own rows (owner column 'requester')");
    }

    @Test
    void testPlanCannotUseAKeyThatItDoesNotShow() {
        createDataTable("requests", new ColumnSpec("item", ColumnType.STRING));

        long otherDataTableId = createDataTable("others", new ColumnSpec("item", ColumnType.STRING));
        DeployedWorkflow deployedWorkflow = deployWorkflow(createProject("Warehouse"), CLOSED_SCHEMA);
        long appId = createByteChefApp("By hand");

        AppNeeds needs = new AppNeeds(
            Map.of(
                "notify",
                new WorkflowNeed(
                    getProjectUuid(deployedWorkflow.projectId()), deployedWorkflow.workflowUuid(), null, null)),
            Map.of("my-requests", new TableNeed("requests", Map.of("item", ColumnType.STRING), READ, null, List.of(),
                Map.of())),
            Map.of(), Map.of());

        appDraftFacade.updateNeeds(appId, needs);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.plan()
            .tables()).isEmpty();
        assertThat(state.plan()
            .workflows()).isEmpty();
        assertThat(state.missingNeeds()).hasSize(2);

        assertUnchangedPlanChangesNothing(appId);

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "By hand", "By hand description", null, null,
            List.of(newExistingTable("my_requests", otherDataTableId, List.of("item"))),
            List.of(newWorkflow("notify")));

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, plan);

        assertThat(review.problems()).hasSize(2)
            .anySatisfy(problem -> assertThat(problem).contains("Data table 'my_requests'", "another key"))
            .anySatisfy(problem -> assertThat(problem).contains("Workflow 'notify'", "another key"));

        byteChefAppBuilderFacade.updatePlan(
            appId,
            new ByteChefAppPlanDTO(
                "By hand", "By hand description", null, null,
                List.of(newExistingTable("others", otherDataTableId, List.of("item"))), null));

        AppNeeds acceptedNeeds = appService.getApp(appId)
            .getAcceptedNeeds();

        assertThat(acceptedNeeds.tables()).containsOnlyKeys("my-requests", "others");
        assertThat(acceptedNeeds.workflows()).isEqualTo(needs.workflows());
    }

    @Test
    void testRemovedWorkflowIsNotPendingAgain() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        appDraftFacade.updateNeeds(state.appId(), AppNeeds.empty());

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(state.appId());

        assertThat(changedState.pendingWorkflowKeys()).isEmpty();
        assertThat(changedState.plan()
            .workflows()).isEmpty();
        assertThat(byteChefAppBuilderFacade.getApps(workspaceId)).extracting(
            ByteChefAppSummaryDTO::pendingWorkflowKeys)
            .containsExactly(List.of());

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testStoredPlanCanBeReviewedAndChangedAgain() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(newRequestsTable()), List.of(newWorkflow("approve"))));

        ByteChefAppPlanDTO plan = Objects.requireNonNull(state.plan());

        assertThat(byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), plan)
            .problems()).isEmpty();
        assertThat(byteChefAppBuilderFacade.updatePlan(state.appId(), plan)).isEqualTo(state);

        ByteChefAppPlanDTO changedPlan = new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), List.of("My requests", "All requests"), plan.tables(),
            plan.workflows());

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(state.appId(), changedPlan);

        assertThat(changedState.plan()).isEqualTo(changedPlan);
        assertThat(changedState.missingNeeds()).isEmpty();
    }

    @Test
    void testSavedPlanIsAudited() {
        clearInvocations(appAuditPublisher);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(newRequestsTable()), List.of(newWorkflow("approve"))));

        verifyPlanAudited(state, List.of("approve"));

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        clearInvocations(appAuditPublisher);

        byteChefAppBuilderFacade.updatePlan(
            state.appId(), newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        verifyPlanAudited(state, List.of("reject"));
    }

    @Test
    void testRefusedPlanIsNotAudited() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        clearInvocations(appAuditPublisher);

        ByteChefAppPlanDTO refusedPlan = newPlan(
            null, List.of(newExistingTable(987654L, List.of("item"), READ)), List.of());

        assertErrorType(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, refusedPlan), AppErrorType.APP_PLAN_INVALID);
        assertErrorType(
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), refusedPlan), AppErrorType.APP_PLAN_INVALID);

        doThrow(new IllegalStateException("The plan cannot be stored"))
            .when(appBuilderPlanService)
            .save(any());

        assertThatThrownBy(() -> byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan()))
            .hasMessage("The plan cannot be stored");

        verify(appAuditPublisher, never()).publishAfterCommit(eq(AppAuditEvent.APP_PLAN_SAVED), anyLong(), any());
    }

    @Test
    void testPlanThatIsRolledBackIsNotAudited() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        assertThat(getAuditEvents(AppAuditEvent.APP_PLAN_SAVED)).hasSize(1);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(transactionStatus -> {
            byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan());

            throw new IllegalStateException("The caller fails");
        })).hasMessage("The caller fails");

        assertThat(getAuditEvents(AppAuditEvent.APP_PLAN_SAVED)).hasSize(1);
    }

    @Test
    void testUpdatePlanMakesExistingWorkflowsKnownToANewOne() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String approveUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", approveUuid));

        String leftBehindUuid = addCallableWorkflow(state.projectId(), "Left behind", CLOSED_SCHEMA)
            .getUuidAsString();

        byteChefAppBuilderFacade.updatePlan(
            state.appId(),
            new ByteChefAppPlanDTO(
                APP_NAME, "Ask for equipment", null, List.of("Other"), null, List.of(newWorkflow("approve"))));

        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids()).isEmpty();

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        assertThat(changedState.pendingWorkflowKeys()).containsExactly("reject");
        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(Map.of("approve", approveUuid));
        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids()).containsExactly(leftBehindUuid);

        assertDeployRefused(state.appId(), Map.of("reject", leftBehindUuid), "'reject'", leftBehindUuid);

        byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan(null, List.of(), List.of(newWorkflow("reject"))));

        ByteChefAppBuilderStateDTO readdedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        assertThat(readdedState.pendingWorkflowKeys()).containsExactly("approve", "reject");
        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids())
            .containsExactlyInAnyOrder(leftBehindUuid, approveUuid);
    }

    @Test
    void testUpdatePlanOfAnAppMadeByHand() {
        long appId = createByteChefApp("By hand");
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        acceptDraft(appId);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.updatePlan(
            appId, new ByteChefAppPlanDTO("By hand", null, null, null, null, List.of(newWorkflow("approve"))));

        assertThat(state.pendingWorkflowKeys()).containsExactly("approve");

        AppBuilderPlan appBuilderPlan = getAppBuilderPlan(appId);

        assertThat(appBuilderPlan.isProjectCreated()).isFalse();
        assertThat(appBuilderPlan.getKnownWorkflowUuids()).containsExactly(workflowUuid);
    }

    @Test
    void testUpdatePlanKeepsOldPlanOnFailure() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        Map<String, Long> counts = getCounts();

        PlannedTable offices = newTable("offices", "offices", List.of(new PlannedColumn("city", ColumnType.STRING)));

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class,
            () -> byteChefAppBuilderFacade.updatePlan(
                state.appId(),
                newPlan(null, List.of(offices, newExistingTable(987654L, List.of("item"), READ)), List.of())));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException).hasMessageContaining("987654");

        assertErrorType(
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan(projectId, List.of(), List.of())),
            AppErrorType.APP_PLAN_INVALID);

        doThrow(new IllegalStateException("The last step failed"))
            .when(appBuilderPlanService)
            .save(any());

        assertThatThrownBy(() -> byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan(offices)))
            .hasMessage("The last step failed");

        assertThat(getCounts()).isEqualTo(counts);
        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(state);
    }

    @Test
    void testUpdatePlanRefusesUnacceptedNeeds() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        AppNeeds importedNeeds = new AppNeeds(
            Map.of(
                "imported", new WorkflowNeed(getProjectUuid(state.projectId()), workflowUuid, null, null)),
            Map.of(), Map.of(), Map.of());

        saveUnacceptedNeeds(state.appId(), importedNeeds);

        assertErrorType(
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), newPlan(newRequestsTable())),
            AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertErrorType(
            () -> byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        App app = appService.getApp(state.appId());

        assertThat(app.getNeeds()).isEqualTo(importedNeeds);
        assertThat(app.getAcceptedNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    private void acceptScreens(long appId) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            workspaceId, Environment.DEVELOPMENT.ordinal(), "screens.jsx", "text/jsx", toInputStream(SOURCE));

        byteChefAppSourceFacade.setDraft(appId, assetFile.getId());

        acceptDraft(appId);
    }

    private void addWebhook(
        long dataTableId, long projectDeploymentId, DeployedWorkflow deployedWorkflow,
        DataTableWebhookType dataTableWebhookType) {

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeploymentId, deployedWorkflow.workflowUuid(), "trigger_1");

        dataTableWebhookService.addWebhook(
            dataTableId, workflowExecutionId.toString(), "http://localhost/webhooks/" + workflowExecutionId,
            dataTableWebhookType, DEVELOPMENT);
    }

    private void assertChangedWorkflowRefused(String changedDefinition, String... messageParts) {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();
        ProjectWorkflow unplannedWorkflow = addCallableWorkflow(state.projectId(), "Left behind", CLOSED_SCHEMA);

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid))
                .outcome()).isEqualTo(Outcome.PUBLISH_NEEDS_APPROVAL);

        projectWorkflowFacade.deleteWorkflow(unplannedWorkflow.getWorkflowId());

        updateWorkflow(state.projectId(), workflowUuid, changedDefinition);

        assertDeployRefused(state.appId(), Map.of(), messageParts);
        assertThat(getCount("project_deployment")).isZero();
    }

    private String assertDeployedAfterApproval(ByteChefAppBuilderStateDTO state) {
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        long projectDeploymentId = deployProject(state.projectId());

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()));

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(deployment.state()
            .missingNeeds()).isEmpty();
        assertThat(getPreview(state.appId()).getWorkflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
        assertThat(getAppBuilderPlan(state.appId()).isWorkflowsDeployed()).isFalse();

        return projectWorkflow.getUuidAsString();
    }

    private void assertDeployRefused(long appId, Map<String, String> workflowUuids, String... messageParts) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> byteChefAppBuilderFacade.deployWorkflows(appId, workflowUuids));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException.getMessage()).contains(messageParts);
        assertThat(byteChefAppBuilderFacade.getState(appId)).isEqualTo(state);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(
            getAppBuilderPlan(appId).isWorkflowsDeployed() ? 1 : 0);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
    }

    private static void assertOutcome(
        ByteChefAppWorkflowDeploymentDTO deployment, Outcome outcome, String... messageParts) {

        assertThat(deployment.outcome()).isEqualTo(outcome);
        assertThat(deployment.message()).contains(messageParts);
    }

    private void assertPlanInvalid(ByteChefAppPlanDTO plan, String... messageParts) {
        Map<String, Long> counts = getCounts();

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> byteChefAppBuilderFacade.createApp(workspaceId, plan));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException.getMessage()).contains(messageParts);
        assertThat(getCounts()).isEqualTo(counts);
    }

    private void assertProblem(ByteChefAppPlanDTO plan, String... problemParts) {
        assertThat(getProblem(plan)).contains(problemParts);
    }

    private void assertUnchangedPlanChangesNothing(long appId) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);
        App app = appService.getApp(appId);
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());
        AppInstance preview = getPreview(appId);
        long dataTableCount = getCount("data_table");

        ByteChefAppPlanDTO plan = JsonUtils.read(JsonUtils.write(state.plan()), ByteChefAppPlanDTO.class);

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.removals()).isEmpty();
        assertThat(byteChefAppBuilderFacade.updatePlan(appId, plan)).isEqualTo(state);
        assertThat(byteChefAppBuilderFacade.getState(appId)).isEqualTo(state);

        App unchangedApp = appService.getApp(appId);

        assertThat(AppNeedRules.hashWithSchemas(unchangedApp.getAcceptedNeeds()))
            .isEqualTo(AppNeedRules.hashWithSchemas(app.getAcceptedNeeds()));
        assertThat(unchangedApp.getAcceptedNeeds()).isEqualTo(app.getAcceptedNeeds());
        assertThat(unchangedApp.areNeedsAccepted()).isTrue();
        assertThat(unchangedApp.getName()).isEqualTo(app.getName());
        assertThat(unchangedApp.getDescription()).isEqualTo(app.getDescription());
        assertThat(unchangedApp.getAcceptedSourceHash()).isEqualTo(app.getAcceptedSourceHash());
        assertThat(appNeedFillings.getConfirmedNeeds(state.previewInstanceId())).isEqualTo(confirmedNeeds);
        assertThat(getPreview(appId).getWorkflowProjectDeploymentId())
            .isEqualTo(preview.getWorkflowProjectDeploymentId());
        assertThat(getCount("data_table")).isEqualTo(dataTableCount);
    }

    private void assertWorkspaceMethodsDenied(ByteChefAppPlanDTO plan) {
        List<ThrowingCallable> calls = List.of(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, plan),
            () -> byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan),
            () -> byteChefAppBuilderFacade.getApps(workspaceId));

        for (ThrowingCallable call : calls) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }
    }

    private void changeWorkflow(long workflowProjectId, String workflowUuid, String label) {
        updateWorkflow(workflowProjectId, workflowUuid, callableDefinition(label, CLOSED_SCHEMA));
    }

    private ByteChefAppBuilderStateDTO createAppWithNewWorkflow() {
        return byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of(newWorkflow("approve"))));
    }

    private StudioApp createStudioApp() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("price", ColumnType.NUMBER),
            new ColumnSpec("status", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING),
            new ColumnSpec("createdat", ColumnType.DATE_TIME));
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();
        DeployedWorkflow deployedWorkflow = deployWorkflow(createProject("Warehouse"), CLOSED_SCHEMA);
        long appId = createByteChefApp("By hand");
        Map<String, ?> inputSchema = JsonUtils.readMap(CLOSED_SCHEMA);

        TableNeed tableNeed = new TableNeed(
            "requests",
            Map.of(
                "createdat", ColumnType.DATE_TIME, "item", ColumnType.STRING, "requester", ColumnType.STRING, "status",
                ColumnType.STRING),
            READ_AND_CREATE, "requester", List.of("item"), newServerSetValues());

        AppNeeds needs = new AppNeeds(
            Map.of(
                "approve", new WorkflowNeed(getProjectUuid(projectId), workflowUuid, inputSchema, null), "notify",
                new WorkflowNeed(
                    getProjectUuid(deployedWorkflow.projectId()), deployedWorkflow.workflowUuid(), inputSchema, null)),
            Map.of("requests", tableNeed), Map.of(), Map.of());

        fillNeeds(
            appId, needs,
            new AppNeedChoices(
                Map.of("requests", dataTableId), Map.of(), Map.of("notify", deployedWorkflow.projectDeploymentId()),
                Map.of()));
        acceptDraft(appId);

        PlannedTable table = new PlannedTable(
            "requests", dataTableId, null, null, List.of("createdat", "item", "requester", "status"), READ_AND_CREATE,
            "requester", List.of("item"), newServerSetValues());

        return new StudioApp(appId, table, workflowUuid, deployedWorkflow);
    }

    private long createDataTable(String name, ColumnSpec... columnSpecs) {
        return dataTableService.createTable(workspaceId, name, "", List.of(columnSpecs), DEVELOPMENT);
    }

    private long createProjectOfAnotherWorkspace() {
        long currentWorkspaceId = workspaceId;

        workspaceId = createWorkspace();

        try {
            return createProject("Foreign");
        } finally {
            workspaceId = currentWorkspaceId;
        }
    }

    private long deployProject(long deployedProjectId) {
        return deployVersion(deployedProjectId, projectFacade.publishProject(deployedProjectId, null, false) - 1);
    }

    private long deployVersion(long deployedProjectId, int projectVersion) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            deployedProjectId, projectVersion, Environment.DEVELOPMENT, "Development", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE WHERE id = ?", projectDeploymentId);
        jdbcTemplate.update(
            "UPDATE project_deployment_workflow SET enabled = TRUE WHERE project_deployment_id = ?",
            projectDeploymentId);

        return projectDeploymentId;
    }

    private DeployedWorkflow deployWorkflow(long workflowProjectId, String inputSchema) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            workflowProjectId, respondingDefinition(inputSchema));

        long projectDeploymentId = deployProject(workflowProjectId);

        return new DeployedWorkflow(workflowProjectId, projectDeploymentId, projectWorkflow.getUuidAsString());
    }

    private void fillNeeds(long appId, AppNeeds needs, AppNeedChoices choices) {
        appDraftFacade.updateNeeds(appId, needs);
        appPreviewFacade.getPreview(appId);

        AppInstance preview = getPreview(appId);

        appPreviewFacade.setChoices(appId, choices, preview.getWorkflowProjectDeploymentId());
    }

    private TableNeed getAcceptedTableNeed(long appId) {
        App app = appService.getApp(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        Map<String, TableNeed> tableNeeds = acceptedNeeds.tables();

        return Objects.requireNonNull(tableNeeds.get("requests"));
    }

    private Map<String, String> getAcceptedWorkflowUuids(long appId) {
        App app = appService.getApp(appId);
        Map<String, String> workflowUuids = new HashMap<>();

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        acceptedNeeds.workflows()
            .forEach((key, workflowNeed) -> workflowUuids.put(key, workflowNeed.workflowUuid()));

        return workflowUuids;
    }

    private AppBuilderPlan getAppBuilderPlan(long appId) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(appId);

        return appBuilderPlan.orElseThrow();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long getCount(String tableName) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);

        return count == null ? 0 : count;
    }

    private Map<String, Long> getCounts() {
        Map<String, Long> counts = new HashMap<>();

        for (String tableName : List.of(
            "app", "app_builder_plan", "app_data_table", "app_instance", "data_table", "project")) {

            counts.put(tableName, getCount(tableName));
        }

        counts.put(
            "physical data table", getCount("information_schema.tables WHERE table_name LIKE 'dt\\_%'"));

        return counts;
    }

    private DataTable getDataTable(String name) {
        Optional<DataTable> dataTable = dataTableService.fetchDataTable(workspaceId, name);

        return dataTable.orElseThrow();
    }

    private ProjectDeployment getOnlyProjectDeployment(long deployedProjectId) {
        List<ProjectDeployment> projectDeployments = projectDeploymentService.getProjectDeployments(
            deployedProjectId);

        assertThat(projectDeployments).hasSize(1);

        return projectDeployments.getFirst();
    }

    private AppInstance getPreview(long appId) {
        Optional<AppInstance> preview = appInstanceService.fetchPreview(appId);

        return preview.orElseThrow();
    }

    private String getProblem(ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        List<String> problems = review.problems();

        assertThat(problems).hasSize(1);

        return problems.getFirst();
    }

    private long getPublishedVersionCount(long publishedProjectId) {
        Project project = projectService.getProject(publishedProjectId);

        return project.getProjectVersions()
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .count();
    }

    private List<String> getRemovals(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, plan);

        assertThat(review.problems()).isEmpty();

        return review.removals();
    }

    private Map<String, Long> getTableChoices(long appId) {
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(getPreview(appId).getId());
        Map<String, Long> tableChoices = new HashMap<>();

        confirmedNeeds.tables()
            .forEach((key, confirmed) -> {
                assertThat(confirmed).hasSize(1);

                tableChoices.put(
                    key,
                    confirmed.getFirst()
                        .fillingId());
            });

        return tableChoices;
    }

    private Map<String, List<String>> getTriggeredWorkflowNames(
        long dataTableId, Set<AppDataTableOperation> operations) {

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(
            workspaceId, newPlan(newExistingTable(dataTableId, List.of("item"), operations)));

        assertThat(review.problems()).isEmpty();

        return review.triggeredWorkflowNames();
    }

    private void hideProject(long hiddenProjectId) {
        jdbcTemplate.update(
            "UPDATE project SET visibility = ?, created_by = 'owner' WHERE id = ?",
            ResourceVisibility.PRIVATE.ordinal(), hiddenProjectId);
    }

    private void updateWorkflow(long workflowProjectId, String workflowUuid, String definition) {
        Project project = projectService.getProject(workflowProjectId);

        String workflowId = projectWorkflowService
            .fetchProjectWorkflow(workflowProjectId, project.getLastProjectVersion(), workflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .orElseThrow();

        Workflow workflow = workflowService.getWorkflow(workflowId);

        projectWorkflowFacade.updateWorkflow(workflowId, definition, workflow.getVersion());
    }

    private boolean isWorkflowEnabled(long projectDeploymentId) {
        return jdbcTemplate.queryForList(
            "SELECT enabled FROM project_deployment_workflow WHERE project_deployment_id = ?", Boolean.class,
            projectDeploymentId)
            .equals(List.of(true));
    }

    private static Map<String, Object> newCallTrigger() {
        return Map.of(
            "name", "trigger_1", "type", "workflow/v1/newWorkflowCall", "parameters",
            Map.of("inputSchema", CLOSED_SCHEMA));
    }

    @SafeVarargs
    private static String newDefinition(Map<String, Object>... triggers) {
        return JsonUtils.write(Map.of("label", "Approve", "tasks", List.of(), "triggers", List.of(triggers)));
    }

    private static Map<String, Object> newScheduleTrigger(String name, boolean disabled) {
        return Map.of("name", name, "type", "schedule/v1/interval", "disabled", disabled);
    }

    private static PlannedTable newCreatedRequestsTable(long dataTableId, Set<AppDataTableOperation> operations) {
        return new PlannedTable(
            "requests", dataTableId, null, null, List.of("item", "reason", "status", "requester", "createdat"),
            operations, "requester", List.of("item", "reason"), newServerSetValues());
    }

    private static PlannedTable newExistingTable(String key, long dataTableId, List<String> columns) {
        return new PlannedTable(key, dataTableId, null, null, columns, READ, null, null, null);
    }

    private static PlannedTable newExistingTable(
        long dataTableId, List<String> columns, Set<AppDataTableOperation> operations) {

        return new PlannedTable("requests", dataTableId, null, null, columns, operations, null, null, null);
    }

    private static ByteChefAppPlanDTO newPlan() {
        return newPlan(null, List.of(), List.of());
    }

    private static ByteChefAppPlanDTO newPlan(PlannedTable table) {
        return newPlan(null, List.of(table), List.of());
    }

    private static ByteChefAppPlanDTO newPlan(List<String> screens) {
        return new ByteChefAppPlanDTO(APP_NAME, null, null, screens, null, null);
    }

    private static ByteChefAppPlanDTO newPlan(String name, @Nullable String description) {
        return new ByteChefAppPlanDTO(name, description, null, null, null, null);
    }

    private static ByteChefAppPlanDTO newPlan(
        @Nullable Long projectId, List<PlannedTable> tables, List<PlannedWorkflow> workflows) {

        return new ByteChefAppPlanDTO(
            APP_NAME, "Ask for equipment", projectId, List.of("My requests"), tables, workflows);
    }

    private static PlannedTable newRequestsTable() {
        return new PlannedTable(
            "requests", null, "equipment_requests",
            List.of(
                new PlannedColumn("item", ColumnType.STRING), new PlannedColumn("reason", ColumnType.STRING),
                new PlannedColumn("status", ColumnType.STRING), new PlannedColumn("requester", ColumnType.STRING),
                new PlannedColumn("createdat", ColumnType.DATE_TIME)),
            null, READ_AND_CREATE, "requester", List.of("item", "reason"), newServerSetValues());
    }

    private static Map<String, AppServerSetValue> newServerSetValues() {
        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();

        serverSetValues.put("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"));
        serverSetValues.put("createdat", new AppServerSetValue(AppServerSetValueType.NOW, null));

        return serverSetValues;
    }

    private static PlannedTable newTable(
        @Nullable String key, @Nullable String newTableName, List<PlannedColumn> newColumns) {

        return new PlannedTable(key, null, newTableName, newColumns, null, READ, null, null, null);
    }

    private static PlannedWorkflow newWorkflow(String key) {
        return new PlannedWorkflow(key, "Approves a request and tells the requester", null, null);
    }

    private static String respondingDefinition(String inputSchema) {
        return JsonUtils.write(
            Map.of(
                "label", "Notify the warehouse", "tasks",
                List.of(
                    Map.of(
                        "name", "workflow_1", "type", "workflow/v1/responseToWorkflowCall", "parameters",
                        Map.of("outputSchema", CLOSED_OUTPUT_SCHEMA))),
                "triggers",
                List.of(
                    Map.of(
                        "name", "trigger_1", "type", "workflow/v1/newWorkflowCall", "parameters",
                        Map.of("inputSchema", inputSchema)))));
    }

    private static void runAsUser(String login, Runnable runnable) {
        SecurityContext previousSecurityContext = SecurityContextHolder.getContext();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                login, "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.USER))));

        SecurityContextHolder.setContext(securityContext);

        try {
            runnable.run();
        } finally {
            SecurityContextHolder.setContext(previousSecurityContext);
        }
    }

    private void verifyPlanAudited(ByteChefAppBuilderStateDTO state, List<String> pendingWorkflowKeys) {
        String plan = Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT plan FROM app_builder_plan WHERE app_id = ?", String.class, state.appId()));

        verify(appAuditPublisher, times(1)).publishAfterCommit(eq(AppAuditEvent.APP_PLAN_SAVED), anyLong(), any());
        verify(appAuditPublisher).publishAfterCommit(
            AppAuditEvent.APP_PLAN_SAVED, state.appId(),
            Map.of(
                "pendingWorkflowKeys", pendingWorkflowKeys, "projectId", state.projectId(), "sha256",
                AppHashes.toSha256(plan.getBytes(StandardCharsets.UTF_8))));
    }

    private static ByteChefAppPlanDTO withTables(ByteChefAppPlanDTO plan, List<PlannedTable> tables) {
        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), tables, plan.workflows());
    }

    private record StudioApp(
        long appId, PlannedTable table, String workflowUuid, DeployedWorkflow deployedWorkflow) {
    }

    private record DeployedWorkflow(long projectId, long projectDeploymentId, String workflowUuid) {

        PlannedWorkflow toPlannedWorkflow(String key) {
            return new PlannedWorkflow(key, "Tells the warehouse", workflowUuid, projectDeploymentId);
        }
    }

    @Configuration
    static class DataTableConfiguration {

        @Bean
        DataTableRowService dataTableRowService(
            ApplicationEventPublisher applicationEventPublisher,
            DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
            JdbcTemplate jdbcTemplate) {

            return new DataTableRowServiceImpl(
                applicationEventPublisher, dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
        }

        @Bean
        DataTableService dataTableService(
            DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
            JdbcTemplate jdbcTemplate) {

            return new DataTableServiceImpl(dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
        }

        @Bean
        DataTableStorageService dataTableStorageService(
            ApplicationProperties applicationProperties, JdbcTemplate jdbcTemplate) {

            return new DataTableStorageServiceImpl(applicationProperties, jdbcTemplate);
        }

        @Bean
        DataTableWebhookService dataTableWebhookService(
            DataTableRepository dataTableRepository, DataTableWebhookRepository dataTableWebhookRepository) {

            return new DataTableWebhookServiceImpl(dataTableRepository, dataTableWebhookRepository);
        }

        @Bean
        @Primary
        WorkspaceDataTableFacade storedWorkspaceDataTableFacade(
            DataTableRowService dataTableRowService, DataTableService dataTableService,
            DataTableStorageService dataTableStorageService, DataTableWebhookService dataTableWebhookService,
            TagService tagService) {

            return new WorkspaceDataTableFacadeImpl(
                new DataTableRowFacadeImpl(dataTableRowService, dataTableStorageService), dataTableRowService,
                dataTableService, dataTableStorageService, mock(DataTableTagService.class), dataTableWebhookService,
                tagService);
        }
    }
}
