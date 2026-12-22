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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacadeImpl;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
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
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.AppPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataTablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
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
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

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
        ByteChefAppPlanDTO plan = newPlan(newRequestsTable());

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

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
        assertThat(state.plan()).isEqualTo(plan);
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
        assertThat(state.workflowsDeployed()).isFalse();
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
            state.appId(), newPlan(null, List.of(newRequestsTable()), List.of()));

        assertThat(review.problems()).isEmpty();
        assertThat(review.projectName()).isEqualTo("Billing");

        assertThat(
            byteChefAppBuilderFacade.reviewChangedPlan(
                state.appId(), newPlan(createProject("Warehouse"), List.of(), List.of()))
                .problems()).singleElement()
                    .asString()
                    .contains("project " + projectId);
        assertThat(
            byteChefAppBuilderFacade.reviewChangedPlan(state.appId(), newPlan("Other", null))
                .problems()).singleElement()
                    .asString()
                    .contains("'Other'", "app " + otherAppId);

        long standaloneAppId = createStandaloneApp("Portal");

        assertErrorType(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(standaloneAppId, newPlan()),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> byteChefAppBuilderFacade.getState(standaloneAppId), AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        appFacade.deleteApp(otherAppId);

        assertErrorType(() -> byteChefAppBuilderFacade.getState(otherAppId), AppErrorType.APP_NOT_FOUND);
    }

    @Test
    void testStateFollowsTheDraftOfAnAppMadeByHand() {
        long appId = createByteChefApp("By hand");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.plan()).isNull();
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
        ByteChefAppPlanDTO plan = newPlan(newRequestsTable());

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        jdbcTemplate.update("UPDATE app_builder_plan SET plan = REPLACE(plan, '\"key\":', '\"later\":1,\"key\":')");
        jdbcTemplate.update(
            "UPDATE app_builder_plan SET plan = REGEXP_REPLACE(plan, '^\\{', '{\"connections\":[{}],')");

        assertThat(byteChefAppBuilderFacade.getState(state.appId())
            .plan()).isEqualTo(plan);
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
        assertThatThrownBy(() -> byteChefAppBuilderFacade.reviewChangedPlan(state.appId(), plan))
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

    private void addWebhook(
        long dataTableId, long projectDeploymentId, DeployedWorkflow deployedWorkflow,
        DataTableWebhookType dataTableWebhookType) {

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeploymentId, deployedWorkflow.workflowUuid(), "trigger_1");

        dataTableWebhookService.addWebhook(
            dataTableId, workflowExecutionId.toString(), "http://localhost/webhooks/" + workflowExecutionId,
            dataTableWebhookType, DEVELOPMENT);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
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

    private void assertWorkspaceMethodsDenied(ByteChefAppPlanDTO plan) {
        List<ThrowingCallable> calls = List.of(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, plan),
            () -> byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan),
            () -> byteChefAppBuilderFacade.getApps(workspaceId));

        for (ThrowingCallable call : calls) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }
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

    private DeployedWorkflow deployWorkflow(long workflowProjectId, String inputSchema) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            workflowProjectId, respondingDefinition(inputSchema));

        int projectVersion = projectFacade.publishProject(workflowProjectId, null, false) - 1;

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            workflowProjectId, projectVersion, Environment.DEVELOPMENT, "Development", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE WHERE id = ?", projectDeploymentId);
        jdbcTemplate.update(
            "UPDATE project_deployment_workflow SET enabled = TRUE WHERE project_deployment_id = ?",
            projectDeploymentId);

        return new DeployedWorkflow(workflowProjectId, projectDeploymentId, projectWorkflow.getUuidAsString());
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
