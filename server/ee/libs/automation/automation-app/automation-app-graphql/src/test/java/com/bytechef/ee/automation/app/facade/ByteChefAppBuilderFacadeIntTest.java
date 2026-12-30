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
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerReference;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO.PlannedAgentName;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlanLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.AppPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataTablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableWebhookType;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import({
    AbstractByteChefAppIntTest.DataTableConfiguration.class, PostgreSQLContainerConfiguration.class
})
class ByteChefAppBuilderFacadeIntTest extends AbstractByteChefAppIntTest {

    @Autowired
    private AppAgentAbilitiesReader appAgentAbilitiesReader;

    @Autowired
    private AppTableExecutionFacade appTableExecutionFacade;

    @Autowired
    private DataTableService dataTableService;

    @Autowired
    private DataTableWebhookService dataTableWebhookService;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectionDefinitionService connectionDefinitionService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @BeforeEach
    void stubAgentAbilities() {
        reset(appAgentAbilitiesReader);

        when(appAgentAbilitiesReader.fetchPublishedWorkflowId(any(), anyString())).thenReturn(Optional.of("published"));
        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any()))
            .thenAnswer(invocation -> newAbilities(invocation.getArgument(2)));
    }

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

    @AfterEach
    void resetMaxFileSize() {
        setMaxFileSizeBytes(0);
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
                List.of("item", "reason"), List.of("status", "createdat"), Map.of()));
        assertThat(state.workflows()).isEmpty();
        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.draftAccepted()).isFalse();
        assertThat(state.needsAccepted()).isTrue();
        assertThat(state.acceptedSourceSha256()).isNull();
        assertThat(state.sourceUnread()).isFalse();
        assertThat(state.sourceUndoable()).isFalse();
        assertThat(state.workflowsDeployed()).isNull();
        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(state);

        AppBuilderPlan appBuilderPlan = getAppBuilderPlan(state.appId());

        assertThat(appBuilderPlan.isProjectCreated()).isTrue();
        assertThat(state.planPublishOpen()).isFalse();
        assertThat(state.planDeploymentOpen()).isFalse();
        assertThat(appBuilderPlan.getKnownWorkflowUuids()).isEmpty();
    }

    @Test
    void testCreateAppWithAFileColumn() {
        PlannedTable table = new PlannedTable(
            "requests", null, "requests",
            List.of(new PlannedColumn("item", ColumnType.STRING), new PlannedColumn("photo", ColumnType.FILE)), null,
            READ_AND_CREATE, null, List.of("item", "photo"), null);

        ByteChefAppPlanDTO plan = newPlan(table);

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo")));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        DataTable dataTable = getDataTable("requests");

        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(dataTable.getId(), DEVELOPMENT)
            .orElseThrow();

        assertThat(dataTableInfo.columns()).extracting(ColumnSpec::name, ColumnSpec::type)
            .containsExactly(tuple("item", ColumnType.STRING), tuple("photo", ColumnType.FILE));

        App app = appService.getApp(state.appId());

        AppNeeds needs = app.getNeeds();

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "photo", ColumnType.FILE), READ_AND_CREATE, null,
            List.of("item", "photo"), Map.of());

        assertThat(needs.tables()).isEqualTo(Map.of("requests", tableNeed));
        assertThat(getAcceptedTableNeed(state.appId())).isEqualTo(tableNeed);
        assertThat(state.missingNeeds()).isEmpty();

        setMaxFileSizeBytes(1024);

        byte[] content = "some text".getBytes(StandardCharsets.UTF_8);

        Map<String, Object> row = callAsVisitor(getPreview(state.appId()), () -> {
            AppFileUploadDTO appFileUpload = appTableExecutionFacade.uploadFile(
                "requests", null, "photo", "photo.txt", OptionalLong.of(content.length),
                new ByteArrayInputStream(content));

            return appTableExecutionFacade.insert(
                "requests", null, Map.of("item", "Laptop", "photo", Map.of("uploadId", appFileUpload.uploadId())));
        });

        assertThat(row.get("photo")).asInstanceOf(InstanceOfAssertFactories.map(String.class, Object.class))
            .containsEntry("name", "photo.txt")
            .containsEntry("size", (long) content.length)
            .containsEntry("type", "text/plain");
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
        assertThat(state.planPublishOpen()).isFalse();
        assertThat(state.planDeploymentOpen()).isFalse();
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
                "requests", "requests", Map.of("item", ColumnType.STRING), READ, null, List.of(), List.of(), Map.of()));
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
    void testAnExistingTableWithAnUnlistedLinkColumnCanBePlanned() {
        long targetDataTableId = createDataTable("targets", new ColumnSpec("name", ColumnType.STRING));
        long linkedDataTableId = createDataTable(
            "linked", new ColumnSpec("item", ColumnType.STRING),
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetDataTableId, LinkDeleteRule.CLEAR, null)));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newExistingTable(linkedDataTableId, List.of("item"), READ)));

        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.tables()).singleElement()
            .satisfies(table -> assertThat(table.columns()).containsOnlyKeys("item"));

        assertProblem(
            newPlan(
                projectId,
                List.of(
                    new PlannedTable(
                        "requests", linkedDataTableId, null, null, List.of("item", "Target"), READ, null, null, null,
                        Map.of("target", new PlannedLink(targetDataTableId, null, null)))),
                List.of()),
            "Data table 'requests': the column 'target' links to the table 'targets'. List in links which of its " +
                "columns the app may show. It has the columns name");
    }

    @Test
    void testCreateAppCreatesALinkedTableFirst() {
        ByteChefAppPlanDTO plan = newPlan(null, List.of(newLinkedOrders(), newLinkedCustomers()), List.of());

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.links()).containsExactly(
            new PlanLink("orders", "customer", "customers", List.of("name", "city"), "name", true, false));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        DataTable customers = getDataTable("customers");
        DataTable orders = getDataTable("orders");

        assertThat(customers.getId()).isLessThan(orders.getId());

        DataTableInfo ordersInfo = dataTableService.fetchDataTableInfo(orders.getId(), DEVELOPMENT)
            .orElseThrow();

        assertThat(ordersInfo.columns()).contains(
            new ColumnSpec(
                "customer", ColumnType.LINK, new LinkSpec(customers.getId(), LinkDeleteRule.BLOCK, "name")));

        LinkNeed link = new LinkNeed(
            "customers", Map.of("name", ColumnType.STRING, "city", ColumnType.STRING), "name");

        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.tables()).extracting(NeededTable::links)
            .containsExactlyInAnyOrder(Map.of("customer", link), Map.of());
        assertThat(state.plan()
            .tables()).extracting(PlannedTable::links)
                .containsExactly(
                    Map.of("customer", new PlannedLink(customers.getId(), List.of("name", "city"), "name")), Map.of());

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    void testCreateAppRemovesTheLinkedTableWhenTheLinkingOneFails() {
        long lastDataTableId = createDataTable("last", new ColumnSpec("name", ColumnType.STRING));

        String takenName = DataTablePhysicalNameUtils.getPhysicalName(DEVELOPMENT, lastDataTableId + 2);

        jdbcTemplate.execute("CREATE TABLE " + takenName + " (id INT)");

        try {
            Map<String, Long> counts = getCounts();

            assertThatThrownBy(
                () -> byteChefAppBuilderFacade.createApp(
                    workspaceId, newPlan(null, List.of(newLinkedOrders(), newLinkedCustomers()), List.of())))
                        .hasMessageContaining("'orders' already exists");

            assertThat(getCounts()).isEqualTo(counts);
            assertThat(dataTableService.fetchDataTable(workspaceId, "customers")).isEmpty();
        } finally {
            jdbcTemplate.execute("DROP TABLE " + takenName);
        }
    }

    @Test
    void testReviewSaysThatALinkMovedAndThePlanWithItsTargetChoosesItsRowAgain() {
        long clientsId = createDataTable(
            "clients", new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("city", ColumnType.STRING));

        ByteChefAppBuilderStateDTO state = createAppWithLinks();

        DataTable orders = getDataTable("orders");

        dataTableService.changeLinkColumn(
            orders.getId(), "customer", new LinkSpec(clientsId, LinkDeleteRule.BLOCK, "name"), DEVELOPMENT);

        ByteChefAppBuilderStateDTO movedState = byteChefAppBuilderFacade.getState(state.appId());

        assertThat(movedState.plan()).isEqualTo(state.plan());
        assertThat(reviewChangedPlan(state.appId(), state.plan()).problems()).containsExactly(
            "Data table 'orders': the column 'customer' links to another table than the plan says. It links to " +
                "'clients' now, so give the link dataTableId %s and columns of that table".formatted(clientsId));

        List<PlannedTable> tables = state.plan()
            .tables();

        ByteChefAppPlanDTO plan = withTables(
            state.plan(), List.of(withCustomerLink(tables.getFirst(), clientsId), tables.get(1)));

        assertThat(getChanges(state.appId(), plan)).containsExactly(
            "Data table 'orders': the column 'customer' now links to the table 'clients' instead of 'customers'. The " +
                "app can show 'name', 'city' of 'clients'",
            "Data table 'orders': everyone who can use the app can now look through all rows of 'clients' (name, city)");

        ByteChefAppBuilderStateDTO changedState = updatePlan(state.appId(), plan);

        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getTableChoices(state.appId())).containsEntry("orders", orders.getId());
        assertThat(appNeedFillings.getConfirmedNeeds(state.previewInstanceId())
            .tables()
            .get("orders")).extracting(Confirmed::linkedDataTableIds)
                .containsExactly(Map.of("customer", clientsId));

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @ParameterizedTest
    @EnumSource
    void testUpdatePlanRefusesALinkThatMovedAfterItWasReviewed(ReviewedLink reviewedLink) {
        LinkedTables linkedTables = createLinkedTables();

        PlannedTable customers = newExistingTable(
            "customers", linkedTables.customersId(), List.of("name", "city"));
        PlannedTable orders = newExistingOrders(linkedTables);

        PlannedTable currentTable = switch (reviewedLink) {
            case EXISTING_KEY -> orders;
            case NEW_COLUMN -> newExistingTable("orders", linkedTables.ordersId(), List.of("item"));
            case NEW_KEY -> customers;
        };

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(currentTable), List.of()));

        ByteChefAppPlanDTO plan = withTables(state.plan(), List.of(orders, customers));

        assertThat(byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), plan, state.planSha256())
            .problems()).isEmpty();

        Map<String, Long> counts = getCounts();

        changeCustomerLink(linkedTables.ordersId(), linkedTables.clientsId());

        ByteChefAppBuilderStateDTO movedState = byteChefAppBuilderFacade.getState(state.appId());

        assertLinkMoved(() -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan, state.planSha256()));

        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(movedState);
        assertThat(getCounts()).isEqualTo(counts);
        assertThat(byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), plan, state.planSha256())
            .problems()).singleElement()
                .asString()
                .contains("'clients'", "dataTableId " + linkedTables.clientsId());

        changeCustomerLink(linkedTables.ordersId(), linkedTables.customersId());

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), plan, state.planSha256());

        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getLinkedDataTableIds(changedState)).isEqualTo(Map.of("customer", linkedTables.customersId()));
        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testCreateAppRefusesALinkThatMovedAfterItWasReviewed() {
        LinkedTables linkedTables = createLinkedTables();

        ByteChefAppPlanDTO plan = newPlan(newExistingOrders(linkedTables));

        assertThat(byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan)
            .problems()).isEmpty();

        Map<String, Long> counts = getCounts();

        changeCustomerLink(linkedTables.ordersId(), linkedTables.clientsId());

        assertLinkMoved(() -> byteChefAppBuilderFacade.createApp(workspaceId, plan));

        assertThat(getCounts()).isEqualTo(counts);
        assertThat(getProblem(plan)).contains("'clients'", "dataTableId " + linkedTables.clientsId());

        changeCustomerLink(linkedTables.ordersId(), linkedTables.customersId());

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        assertThat(state.missingNeeds()).isEmpty();
        assertThat(getLinkedDataTableIds(state)).isEqualTo(Map.of("customer", linkedTables.customersId()));
    }

    @Test
    void testLinkThatMovesWhileThePlanIsStoredIsRefused() {
        LinkedTables linkedTables = createLinkedTables();

        ByteChefAppPlanDTO plan = newPlan(newExistingOrders(linkedTables));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        ByteChefAppPlanDTO otherPlan = new ByteChefAppPlanDTO(
            "Other", null, null, plan.screens(), plan.tables(), plan.workflows());

        Map<String, Long> counts = getCounts();

        doAnswer(invocation -> {
            changeCustomerLink(linkedTables.ordersId(), linkedTables.clientsId());

            return invocation.callRealMethod();
        })
            .when(appBuilderPlanService)
            .save(any());

        assertLinkMoved(() -> byteChefAppBuilderFacade.createApp(workspaceId, otherPlan));
        assertLinkMoved(
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), state.plan(), state.planSha256()));

        assertThat(getCounts()).isEqualTo(counts);
        assertThat(byteChefAppBuilderFacade.getState(state.appId())).isEqualTo(state);
    }

    @Test
    void testPlanWithoutTheTargetOfALinkIsInvalid() {
        LinkedTables linkedTables = createLinkedTables();

        ByteChefAppPlanDTO plan = newPlan(withCustomerLink(newExistingOrders(linkedTables), null));

        assertThat(getProblem(plan)).contains("dataTableId " + linkedTables.customersId(), "'customers'");
        assertErrorType(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, plan), AppErrorType.APP_PLAN_INVALID);
    }

    @Test
    void testMovedLinkThatThePlanDoesNotUseIsNotRefused() {
        LinkedTables linkedTables = createLinkedTables();

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newExistingTable("orders", linkedTables.ordersId(), List.of("item"))));

        changeCustomerLink(linkedTables.ordersId(), linkedTables.clientsId());

        assertThat(byteChefAppBuilderFacade.updatePlan(state.appId(), state.plan(), state.planSha256()))
            .isEqualTo(state);
    }

    @Test
    void testUpdatePlanCreatesLinkedTablesThatDidNotExistAtTheReview() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of()));

        ByteChefAppPlanDTO plan = withTables(state.plan(), List.of(newLinkedOrders(), newLinkedCustomers()));

        assertThat(getChanges(state.appId(), plan)).isEmpty();

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), plan, state.planSha256());

        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getLinkedDataTableIds(changedState)).isEqualTo(
            Map.of("customer", getDataTable("customers").getId()));
        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testUpdatePlanChoosesTheRowOfALinkThatMovedToATableOfTheSameName() {
        LinkedTables linkedTables = createLinkedTables();

        PlannedTable orders = newExistingOrders(linkedTables);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newPlan(orders));

        dataTableService.renameTable(linkedTables.customersId(), "former_customers");
        dataTableService.renameTable(linkedTables.clientsId(), "customers");
        changeCustomerLink(linkedTables.ordersId(), linkedTables.clientsId());

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), withTables(state.plan(), List.of(withCustomerLink(orders, linkedTables.clientsId()))),
            state.planSha256());

        assertThat(changedState.tables()).isEqualTo(state.tables());
        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getLinkedDataTableIds(changedState)).isEqualTo(Map.of("customer", linkedTables.clientsId()));
    }

    @Test
    void testUpdatePlanAddsATableWithTheOldNameOfALinkedTable() {
        LinkedTables linkedTables = createLinkedTables();

        PlannedTable orders = newExistingOrders(linkedTables);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newPlan(orders));

        dataTableService.renameTable(linkedTables.customersId(), "buyers");

        PlannedTable customers = new PlannedTable(
            "mine", null, "customers", List.of(new PlannedColumn("owner", ColumnType.STRING)), null, READ, "owner",
            null, null);

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.updatePlan(
            state.appId(), withTables(state.plan(), List.of(orders, customers)), state.planSha256());

        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getLinkedDataTableIds(changedState)).isEqualTo(Map.of("customer", linkedTables.customersId()));
        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testUpdatePlanAddsAColumnOfALinkedTable() {
        ByteChefAppBuilderStateDTO state = createAppWithLinks();

        List<PlannedTable> tables = state.plan()
            .tables();

        PlannedTable orders = tables.getFirst();

        PlannedTable changedOrders = new PlannedTable(
            orders.key(), orders.dataTableId(), null, null, orders.columns(), orders.operations(), null,
            orders.writableColumns(), null,
            Map.of("customer", new PlannedLink(getDataTable("customers").getId(), List.of("name"), "name")));

        ByteChefAppBuilderStateDTO changedState = updatePlan(
            state.appId(), withTables(state.plan(), List.of(changedOrders, tables.get(1))));

        assertThat(changedState.planSha256()).isNotEqualTo(state.planSha256());
        assertThat(changedState.missingNeeds()).isEmpty();
        assertThat(getChanges(state.appId(), state.plan())).containsExactly(
            "Data table 'orders': the app can now also show 'city' of 'customers'",
            "Data table 'orders': everyone who can use the app can now look through all rows of 'customers' (name, city)");
        assertThat(updatePlan(state.appId(), state.plan()).planSha256()).isEqualTo(state.planSha256());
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
        assertProblem(
            newPlan(
                new PlannedTable(
                    "requests", linkedDataTableId, null, null, List.of("target"), READ, null, null, null,
                    Map.of("target", new PlannedLink(targetDataTableId, null, null)))),
            "'target' links to", "'targets'");
        assertProblem(
            newPlan(
                newExistingTable(
                    targetDataTableId, List.of("name"),
                    Set.of(AppDataTableOperation.READ, AppDataTableOperation.DELETE))),
            "cannot delete rows of the table 'targets'", "Leave DELETE out of operations");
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

        ByteChefAppPlanReviewDTO review =
            reviewChangedPlan(state.appId(), newPlan(null, List.of(newRequestsTable()), List.of()));

        assertThat(review.problems()).isEmpty();
        assertThat(review.projectName()).isEqualTo("Billing");

        assertThat(
            reviewChangedPlan(state.appId(), newPlan(createProject("Warehouse"), List.of(), List.of()))
                .problems()).singleElement()
                    .asString()
                    .contains("project " + projectId);
        assertThat(
            reviewChangedPlan(state.appId(), newPlan("Other", null))
                .problems()).singleElement()
                    .asString()
                    .contains("'Other'", "app " + otherAppId);

        long standaloneAppId = createStandaloneApp("Portal");

        assertErrorType(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(
                workspaceId, standaloneAppId, newPlan(), state.planSha256()),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
        assertErrorType(
            () -> byteChefAppBuilderFacade.getChangedPlanNames(createWorkspace(), state.appId(), newPlan()),
            AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(
                createWorkspace(), state.appId(), newPlan(), state.planSha256()),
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
        assertThatThrownBy(() -> byteChefAppBuilderFacade.getChangedPlanNames(workspaceId, state.appId(), plan))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> byteChefAppBuilderFacade.reviewChangedPlan(
                workspaceId, state.appId(), plan, state.planSha256()))

                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan, state.planSha256()))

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
        assertThat(state.planDeploymentOpen()).isTrue();
        assertThat(deployedState.planDeploymentOpen()).isFalse();
    }

    @Test
    void testAppIsBuiltPublishedAndDeployedAgainAfterItsPlanChanged() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(componentDefinition));

        when(triggerDefinitionService.getTriggerDefinition(anyString(), anyInt(), anyString()))
            .thenReturn(triggerDefinition);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(newRequestsTable()), List.of(newWorkflow("approve"))));

        long appId = state.appId();
        long createdProjectId = state.projectId();
        String approveUuid = addCallableWorkflow(createdProjectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(appId, Map.of("approve", approveUuid))
                .outcome()).isEqualTo(Outcome.DEPLOYED);

        long projectDeploymentId = getOnlyProjectDeployment(createdProjectId).getId();

        byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

        assertThatThrownBy(() -> publishWithApps(createdProjectId, List.of()))
            .isInstanceOf(ConfigurationException.class);
        assertThat(getPublishedVersionCount(createdProjectId)).isEqualTo(1);

        publishAndMoveDevelopment(createdProjectId, projectDeploymentId, 2);

        assertThat(readSource(getAppVersion(appId, 2))).isEqualTo(SOURCE);
        assertThat(isSourceUnread(appId)).isFalse();
        assertWorkflowsDeployed(appId, true);

        ByteChefAppBuilderStateDTO publishedState = byteChefAppBuilderFacade.getState(appId);

        ByteChefAppPlanDTO publishedPlan = publishedState.plan();

        List<PlannedWorkflow> plannedWorkflows = new ArrayList<>(publishedPlan.workflows());

        plannedWorkflows.add(newWorkflow("notify"));

        ByteChefAppBuilderStateDTO changedState = updatePlan(
            appId,
            new ByteChefAppPlanDTO(
                publishedPlan.name(), publishedPlan.description(), createdProjectId, publishedPlan.screens(),
                publishedPlan.tables(), plannedWorkflows));

        assertThat(changedState.pendingWorkflowKeys()).containsExactly("notify");
        assertThat(changedState.planDeploymentOpen()).isFalse();

        String notifyUuid = addCallableWorkflow(createdProjectId, "Notify", CLOSED_SCHEMA).getUuidAsString();

        assertOutcome(
            byteChefAppBuilderFacade.deployWorkflows(appId, Map.of("notify", notifyUuid)),
            Outcome.PUBLISH_NEEDS_APPROVAL, "publishProjectWithApps",
            "rollbackProjectDeployment with projectDeploymentId " + projectDeploymentId);

        byteChefAppSourceFacade.saveSource(appId, OTHER_SOURCE, publishedState.acceptedSourceSha256());

        publishAndMoveDevelopment(createdProjectId, projectDeploymentId, 3);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(appId, Map.of());

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertThat(deployment.state()
            .missingNeeds()).isEmpty();
        assertThat(deployment.state()
            .workflowsDeployed()).isTrue();
        assertThat(getAcceptedWorkflowUuids(appId)).isEqualTo(Map.of("approve", approveUuid, "notify", notifyUuid));
        assertThat(getPreview(appId).getWorkflowProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(getOnlyProjectDeployment(createdProjectId).getProjectVersion()).isEqualTo(3);
        assertThat(readSource(getAppVersion(appId, 2))).isEqualTo(SOURCE);
        assertThat(readSource(getAppVersion(appId, 3))).isEqualTo(OTHER_SOURCE);
    }

    @Test
    void testEachStepAsksOnlyForTheScopesTheDocumentationNames() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(componentDefinition));

        when(triggerDefinitionService.getTriggerDefinition(anyString(), anyInt(), anyString()))
            .thenReturn(triggerDefinition);

        ByteChefAppBuilderStateDTO state = callWithScopes(
            Set.of("DATA_TABLE_CREATE", "PROJECT_CREATE"),
            () -> {
                ByteChefAppPlanDTO plan = newPlan(
                    null, List.of(newRequestsTable()), List.of(newWorkflow("approve")));

                byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

                return byteChefAppBuilderFacade.createApp(workspaceId, plan);
            });

        long appId = state.appId();
        long createdProjectId = state.projectId();

        callWithScopes(Set.of(), () -> {
            byteChefAppBuilderFacade.getApps(workspaceId);
            appDraftFacade.getDraft(appId);
            appPreviewFacade.getPreview(appId);

            return byteChefAppBuilderFacade.getState(appId);
        });

        callWithScopes(
            Set.of(
                "DEPLOYMENT_CREATE", "DEPLOYMENT_EDIT", "PROJECT_PUBLISH", "WORKFLOW_CREATE", "WORKFLOW_EDIT",
                "WORKFLOW_VIEW"),
            () -> {
                ProjectWorkflow projectWorkflow = addCallableWorkflow(createdProjectId, "Draft", CLOSED_SCHEMA);

                String workflowUuid = projectWorkflow.getUuidAsString();

                projectWorkflowFacade.getProjectWorkflow(projectWorkflow.getWorkflowId());
                updateWorkflow(createdProjectId, workflowUuid, callableDefinition("Approve", CLOSED_SCHEMA));

                ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
                    appId, Map.of("approve", workflowUuid));

                assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);

                return deployment;
            });

        String firstSha256 = callWithScopes(Set.of("ASSET_FILE_CREATE", "ASSET_FILE_VIEW"), () -> {
            String sourceSha256 = byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

            assertThat(byteChefAppSourceFacade.getDraftDiff(appId)).isNotNull();

            return sourceSha256;
        });

        callWithScopes(Set.of("ASSET_FILE_EDIT", "ASSET_FILE_VIEW"), () -> {
            String secondSha256 = byteChefAppSourceFacade.saveSource(appId, OTHER_SOURCE, firstSha256);

            return byteChefAppSourceFacade.undo(appId, secondSha256);
        });

        callWithScopes(Set.of("PROJECT_PUBLISH", "WORKFLOW_EDIT", "WORKFLOW_VIEW"), () -> {
            projectFacade.getProject(createdProjectId);

            List<String> unreadKeys = appPublishReviewFacade.review(createdProjectId)
                .stream()
                .filter(appPublishReview -> appPublishReview.state() == AppPublishReviewDTO.State.SOURCE_UNREAD)
                .map(AppPublishReviewDTO::contentKey)
                .toList();

            assertThat(unreadKeys).hasSize(1);

            publishWithApps(createdProjectId, unreadKeys);

            return unreadKeys;
        });

        long projectDeploymentId = getOnlyProjectDeployment(createdProjectId).getId();

        grantScopes(Set.of("APP_MANAGE", "DEPLOYMENT_CREATE", "DEPLOYMENT_EDIT", "DEPLOYMENT_VIEW", "WORKFLOW_VIEW"));

        assertThatThrownBy(() -> projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2))
            .isInstanceOf(AccessDeniedException.class);

        callWithScopes(
            Set.of("APP_DEPLOY", "DEPLOYMENT_CREATE", "DEPLOYMENT_EDIT", "DEPLOYMENT_VIEW", "WORKFLOW_VIEW"),
            () -> {
                projectFacade.getProject(createdProjectId);

                List<ProjectDeploymentDTO> projectDeployments =
                    projectDeploymentFacade.getWorkspaceProjectDeployments(
                        workspaceId, DEVELOPMENT, createdProjectId, null, false);

                assertThat(projectDeployments).hasSize(1);

                projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2);
                projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

                return projectDeployments;
            });

        callWithScopes(Set.of("APP_VIEW"), () -> appFacade.getApp(appId));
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
    void testPlanStepsAreOpenWhileThePlannedWorkflowIsBuilt() {
        long appId = createAppWithNewWorkflow().appId();

        assertOpenPlanSteps(appId, true, true);

        ProjectWorkflow projectWorkflow = addCallableWorkflow(
            byteChefAppBuilderFacade.getState(appId)
                .projectId(),
            "Approve", CLOSED_SCHEMA);

        assertOpenPlanSteps(appId, true, true);

        assertThat(
            byteChefAppBuilderFacade.deployWorkflows(appId, Map.of("approve", projectWorkflow.getUuidAsString()))
                .outcome()).isEqualTo(Outcome.DEPLOYED);
        assertOpenPlanSteps(appId, false, false);
    }

    @Test
    void testPlanStepsAreClosedByAWorkflowThatWasNotPlanned() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);
        addCallableWorkflow(state.projectId(), "Other", CLOSED_SCHEMA);

        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testPlanStepsAreClosedByAnotherApp() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        appFacade.createApp(state.projectId(), "Neighbour", null, AppKind.STANDALONE, null, false);

        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testPlanStepsAreClosedByAcceptedScreens() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        acceptScreens(state.appId());

        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testPlanStepsStayOpenWhileTheWorkflowToBuildStillHasAManualTrigger() {
        assertPlanStepsStayOpenWithDraft(newDefinition(Map.of("name", "trigger_1", "type", "manual/v1/manual")));
    }

    @Test
    void testPlanStepsStayOpenWhileTheWorkflowToBuildHasARequiredInput() {
        assertPlanStepsStayOpenWithDraft(newDefinitionWithRequiredInput());
    }

    @Test
    void testPlanStepsStayOpenWhileTheWorkflowToBuildHasAConnection() {
        when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
            .thenReturn(List.of(ComponentConnection.of("slack_1", "slack", 1, true)));

        assertPlanStepsStayOpenWithDraft(callableDefinition("Approve", CLOSED_SCHEMA));
    }

    @Test
    void testPlanStepsStayOpenWhenTheLinkedWorkflowHasAConnection() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
            .thenReturn(List.of(ComponentConnection.of("slack_1", "slack", 1, true)));

        assertPlanStepsStayOpenWithLinkedWorkflow(state, projectWorkflow);
    }

    @Test
    void testPlanStepsStayOpenWhenTheLinkedWorkflowHasARequiredInput() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            state.projectId(), newDefinitionWithRequiredInput());

        assertPlanStepsStayOpenWithLinkedWorkflow(state, projectWorkflow);
    }

    @Test
    void testPlanStepsStayOpenWhenTheLinkedWorkflowHasAnotherTrigger() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            state.projectId(), newDefinition(newCallTrigger(), newScheduleTrigger("trigger_2", false)));

        assertPlanStepsStayOpenWithLinkedWorkflow(state, projectWorkflow);
    }

    @Test
    void testPlanIsDeployedAsAnnouncedWhenTheConnectionOfTheLinkedWorkflowIsRemoved() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
            .thenReturn(List.of(ComponentConnection.of("slack_1", "slack", 1, true)));

        linkWithoutPublishing(state, projectWorkflow);

        assertOpenPlanSteps(state.appId(), true, true);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString())).thenReturn(List.of());

        changeWorkflow(state.projectId(), projectWorkflow.getUuidAsString(), "Approve everything");

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of());

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testStateIsReadAndTheStepsStayOpenWhenTheConnectionsAreUnknown() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        linkWithoutPublishing(state, projectWorkflow);

        when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
            .thenThrow(new IllegalArgumentException("The component 'slak' does not exist"));

        assertOpenPlanSteps(state.appId(), true, true);
    }

    @Test
    void testOnlyTheDeploymentOfThePlanIsOpenInAPublishedProject() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        projectFacade.publishProjectWithDraftWorkflows(state.projectId(), null, false);

        assertOpenPlanSteps(state.appId(), false, true);

        ProjectWorkflow projectWorkflow = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA);

        Map<String, String> workflowUuids = Map.of("approve", projectWorkflow.getUuidAsString());

        assertOpenPlanSteps(state.appId(), false, true);

        ByteChefAppWorkflowDeploymentDTO refusedDeployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), workflowUuids);

        assertThat(refusedDeployment.outcome()).isEqualTo(Outcome.PUBLISH_NEEDS_APPROVAL);

        projectFacade.publishProjectWithDraftWorkflows(state.projectId(), null, false);

        assertOpenPlanSteps(state.appId(), false, true);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), workflowUuids);

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);
        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testReviewSaysWhichStepsAreOpenForTheChangedPlan() {
        ByteChefAppPlanDTO changedPlan = newPlan(null, List.of(), List.of(newWorkflow("approve")));
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newPlan());

        assertOpenPlanSteps(state.appId(), false, false);
        assertOpenPlanSteps(reviewChangedPlan(state.appId(), changedPlan), true, true);

        acceptScreens(state.appId());

        assertOpenPlanSteps(reviewChangedPlan(state.appId(), changedPlan), false, false);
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
            assertThat(getAppBuilderPlan(state.appId()).isPlanDeploymentDone()).isFalse();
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

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            state.projectId(), newDefinitionWithRequiredInput());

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
        assertThat(getAppBuilderPlan(state.appId()).isPlanDeploymentDone()).isFalse();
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

        updatePlan(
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
    void testReviewNamesTheBuiltWorkflowsAPlanKeepsWithoutTheirUuid() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        ByteChefAppPlanDTO plan = newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("notify")));

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(state.appId(), plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.builtWorkflowKeys()).containsExactly("approve");
        assertThat(review.workflowNames()).isEqualTo(Map.of("approve", "Approve"));

        deleteWorkflow(state.projectId(), workflowUuid);

        ByteChefAppPlanReviewDTO reviewAfterDelete = reviewChangedPlan(state.appId(), plan);

        assertThat(reviewAfterDelete.problems()).isEmpty();
        assertThat(reviewAfterDelete.builtWorkflowKeys()).containsExactly("approve");
        assertThat(reviewAfterDelete.workflowNames()).isEmpty();

        ByteChefAppPlanReviewDTO reviewWithUuid = reviewChangedPlan(
            state.appId(),
            newPlan(null, List.of(), List.of(new PlannedWorkflow("approve", "Approves", workflowUuid, null))));

        assertThat(reviewWithUuid.builtWorkflowKeys()).isEmpty();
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
            byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of()), Outcome.NOTHING_TO_DEPLOY,
            "no workflow");
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    @Test
    void testAPlannedWorkflowWithoutAKeyIsNamedForAnAppWithoutAStoredPlan() {
        StudioApp studioApp = createStudioApp();

        ByteChefAppPlanDTO plan = newPlan(
            null, List.of(), List.of(new PlannedWorkflow(null, "Checks a request", null, null)));

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(studioApp.appId(), plan);

        assertThat(review.problems()).anySatisfy(problem -> assertThat(problem).contains("key"));

        assertThatThrownBy(() -> updatePlan(studioApp.appId(), plan)).isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("key");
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

        ByteChefAppBuilderStateDTO changedState = updatePlan(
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

        ByteChefAppBuilderStateDTO changedState = updatePlan(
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

    @ParameterizedTest
    @EnumSource
    void testUnchangedPlanChangesNothing(UnchangedApp unchangedApp) {
        assertUnchangedPlanChangesNothing(unchangedApp.create(this));
    }

    @Test
    void testPlanThatStartedFromAnOlderOneIsRefused() {
        ByteChefAppBuilderStateDTO state = createAppWithOpenRequests();

        ByteChefAppPlanDTO plan = withScreens(state.plan(), List.of("All requests"));

        assertThat(state.planSha256()).matches("[0-9a-f]{64}");
        assertThat(
            byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, state.appId(), plan, state.planSha256())
                .problems()).isEmpty();

        restrictRequests(state.appId());

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewChangedPlan(
            workspaceId, state.appId(), plan, state.planSha256());

        assertThat(review.problems()).singleElement()
            .asString()
            .contains("The app was changed since its plan was read", "getByteChefApp");
        assertThat(review.changes()).isEmpty();

        assertPlanChanged(() -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan, state.planSha256()));

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(state.appId());

        assertThat(getAcceptedTableNeed(state.appId()).ownerColumn()).isEqualTo("requester");
        assertThat(changedState.plan()
            .screens()).containsExactly("My requests");
        assertThat(changedState.planSha256()).isNotEqualTo(state.planSha256());

        byteChefAppBuilderFacade.updatePlan(
            state.appId(), withScreens(changedState.plan(), List.of("All requests")), changedState.planSha256());

        assertThat(getAcceptedTableNeed(state.appId()).ownerColumn()).isEqualTo("requester");
    }

    @Test
    void testEveryFieldOfThePlanChangesItsHash() {
        ByteChefAppBuilderStateDTO state = createAppWithOpenRequests();

        Set<String> hashes = new HashSet<>();

        hashes.add(state.planSha256());
        hashes.add(updatePlan(state.appId(), withScreens(state.plan(), List.of("All requests"))).planSha256());

        appFacade.updateApp(state.appId(), "Renamed", null, null, null);

        hashes.add(
            byteChefAppBuilderFacade.getState(state.appId())
                .planSha256());

        appFacade.updateApp(state.appId(), null, "Changed by a person", null, null);

        hashes.add(
            byteChefAppBuilderFacade.getState(state.appId())
                .planSha256());

        restrictRequests(state.appId());

        ByteChefAppBuilderStateDTO restrictedState = byteChefAppBuilderFacade.getState(state.appId());

        hashes.add(restrictedState.planSha256());
        hashes.add(
            updatePlan(
                state.appId(),
                new ByteChefAppPlanDTO(
                    "Renamed", "Changed by a person", null, List.of("All requests"), restrictedState.plan()
                        .tables(),
                    List.of(newWorkflow("approve")))).planSha256());

        assertThat(hashes).hasSize(6);
    }

    @Test
    void testPlanWithoutTheHashOfTheReadPlanIsRefused() {
        ByteChefAppBuilderStateDTO state = createAppWithOpenRequests();

        for (String expectedPlanSha256 : Arrays.asList(null, " ")) {
            assertErrorType(
                () -> byteChefAppBuilderFacade.updatePlan(state.appId(), state.plan(), expectedPlanSha256),
                AppErrorType.APP_PLAN_INVALID);
            assertErrorType(
                () -> byteChefAppBuilderFacade.reviewChangedPlan(
                    workspaceId, state.appId(), state.plan(), expectedPlanSha256),
                AppErrorType.APP_PLAN_INVALID);
        }
    }

    @Test
    void testPlanThatWaitsForAChangeInStudioIsRefused() throws Exception {
        ByteChefAppBuilderStateDTO state = createAppWithOpenRequests();

        ByteChefAppPlanDTO plan = withScreens(state.plan(), List.of("All requests"));

        runWhileWaiting(
            () -> restrictRequests(state.appId()),
            () -> assertPlanChanged(
                () -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan, state.planSha256())),
            () -> {});

        assertThat(getAcceptedTableNeed(state.appId()).ownerColumn()).isEqualTo("requester");
    }

    @Test
    void testChangeInStudioWaitsUntilThePlanIsWritten() throws Exception {
        ByteChefAppBuilderStateDTO state = createAppWithOpenRequests();

        ByteChefAppPlanDTO plan = withScreens(state.plan(), List.of("All requests"));

        runWithAWaitingTransaction(
            pausingAnswer -> doAnswer(pausingAnswer).when(appBuilderPlanService)
                .save(any()),
            () -> byteChefAppBuilderFacade.updatePlan(state.appId(), plan, state.planSha256()),
            () -> restrictRequests(state.appId()));

        assertThat(getAcceptedTableNeed(state.appId()).ownerColumn()).isEqualTo("requester");
        assertThat(byteChefAppBuilderFacade.getState(state.appId())
            .plan()
            .screens()).containsExactly("All requests");
    }

    @Test
    void testDeletedDeploymentIsMissingAndBlocksNoChange() {
        assertUnavailableWorkflowBlocksNoChange(
            studioApp -> projectDeploymentFacade.deleteProjectDeployment(
                studioApp.deployedWorkflow()
                    .projectDeploymentId()),
            "workflow notify");
    }

    @Test
    void testDeploymentThatNoLongerRunsTheWorkflowIsMissingAndBlocksNoChange() {
        assertUnavailableWorkflowBlocksNoChange(
            studioApp -> jdbcTemplate.update(
                "DELETE FROM project_workflow WHERE project_id = ?", studioApp.deployedWorkflow()
                    .projectId()),
            "workflow notify");
    }

    @Test
    void testDeletedWorkflowOfTheProjectIsMissingAndBlocksNoChange() {
        assertUnavailableWorkflowBlocksNoChange(
            studioApp -> deleteWorkflow(projectId, studioApp.workflowUuid()), "workflow approve");
    }

    @Test
    void testSwitchedOffDeploymentIsNotMissing() {
        StudioApp studioApp = createStudioApp();

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(studioApp.appId());

        switchOffDeployment(studioApp);

        ByteChefAppBuilderStateDTO switchedOffState = byteChefAppBuilderFacade.getState(studioApp.appId());

        assertThat(switchedOffState.missingNeeds()).isEmpty();
        assertThat(switchedOffState.plan()).isEqualTo(state.plan());
    }

    @Test
    void testDeletedWorkflowIsRefusedInAChangedEntry() {
        StudioApp studioApp = createStudioApp();

        deleteWorkflow(projectId, studioApp.workflowUuid());

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(
            studioApp.appId(),
            newPlan(null, List.of(), List.of(new PlannedWorkflow("other", null, studioApp.workflowUuid(), null))));

        assertThat(review.problems()).singleElement()
            .asString()
            .contains("'other'", studioApp.workflowUuid());
    }

    @Test
    void testWorkflowsAreNotDeployedWhileTheirDeploymentIsOff() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        assertWorkflowsDeployed(state.appId(), true);

        jdbcTemplate.update("UPDATE project_deployment_workflow SET enabled = FALSE");

        assertWorkflowsDeployed(state.appId(), false);

        jdbcTemplate.update("UPDATE project_deployment_workflow SET enabled = TRUE");
        jdbcTemplate.update("UPDATE project_deployment SET enabled = FALSE");

        assertWorkflowsDeployed(state.appId(), false);

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE");

        assertWorkflowsDeployed(state.appId(), true);
        assertThat(getAppBuilderPlan(state.appId()).isPlanDeploymentDone()).isTrue();
    }

    @Test
    void testWorkflowsAreNotDeployedWhileDevelopmentRunsAnOlderDefinition() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid));

        assertWorkflowsDeployed(state.appId(), true);

        changeWorkflow(state.projectId(), workflowUuid, "Approve everything");

        assertWorkflowsDeployed(state.appId(), false);

        changeWorkflow(state.projectId(), workflowUuid, "Approve");

        assertWorkflowsDeployed(state.appId(), true);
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

        assertThat(getChanges(studioApp.appId(), restrictedPlan)).containsExactly(
            "Data table 'requests': the app can now also read 'price', each person only in their own rows");

        updatePlan(studioApp.appId(), restrictedPlan);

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

        assertThat(getChanges(studioApp.appId(), plan)).containsExactlyInAnyOrder(
            "The app loses its description",
            "Data table 'requests': people are no longer limited to their own rows (owner column 'requester')",
            "Data table 'requests': the app can now also delete the rows of all people",
            "Data table 'requests': the app can now also write 'status'",
            "Data table 'requests': the server no longer sets 'status'",
            "Data table 'requests': the server sets another value in 'createdat'",
            "The app no longer uses the workflow 'Approve' as 'approve'",
            "The app no longer uses the workflow 'Notify the warehouse' as 'notify'");

        ByteChefAppBuilderStateDTO state = updatePlan(studioApp.appId(), plan);

        assertThat(state.pendingWorkflowKeys()).containsExactly("approve");
        assertThat(state.workflows()).isEmpty();
        assertThat(state.workflowsDeployed()).isFalse();
        assertThat(state.plan()
            .description()).isNull();
        assertThat(getChanges(studioApp.appId(), newPlan("By hand", null))).containsExactlyInAnyOrder(
            "The app no longer uses the data table 'requests' as 'requests'",
            "The planned workflow 'approve' is no longer built");

        updatePlan(studioApp.appId(), newPlan("By hand", null));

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

        assertThat(getChanges(studioApp.appId(), withTables(plan, List.of(table, secondTable)))).containsExactly(
            "Data table 'all-requests': people are no longer limited to their own rows (owner column 'requester')",
            "Data table 'all-requests': the server no longer sets 'createdat'",
            "Data table 'all-requests': the server no longer sets 'status'");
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

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(appId, plan);

        assertThat(review.problems()).hasSize(2)
            .anySatisfy(problem -> assertThat(problem).contains("Data table 'my_requests'", "another key"))
            .anySatisfy(problem -> assertThat(problem).contains("Workflow 'notify'", "another key"));

        updatePlan(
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

        assertThat(reviewChangedPlan(state.appId(), plan)
            .problems()).isEmpty();
        assertThat(updatePlan(state.appId(), plan)).isEqualTo(state);

        ByteChefAppPlanDTO changedPlan = new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), List.of("My requests", "All requests"), plan.tables(),
            plan.workflows());

        ByteChefAppBuilderStateDTO changedState = updatePlan(state.appId(), changedPlan);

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

        updatePlan(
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
            () -> updatePlan(state.appId(), refusedPlan), AppErrorType.APP_PLAN_INVALID);

        doThrow(new IllegalStateException("The plan cannot be stored"))
            .when(appBuilderPlanService)
            .save(any());

        assertThatThrownBy(() -> updatePlan(state.appId(), newPlan()))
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
            updatePlan(state.appId(), newPlan());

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

        updatePlan(
            state.appId(),
            new ByteChefAppPlanDTO(
                APP_NAME, "Ask for equipment", null, List.of("Other"), null, List.of(newWorkflow("approve"))));

        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids()).isEmpty();

        ByteChefAppBuilderStateDTO changedState = updatePlan(
            state.appId(), newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        assertThat(changedState.pendingWorkflowKeys()).containsExactly("reject");
        assertThat(getAcceptedWorkflowUuids(state.appId())).isEqualTo(Map.of("approve", approveUuid));
        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids()).containsExactly(leftBehindUuid);

        assertDeployRefused(state.appId(), Map.of("reject", leftBehindUuid), "'reject'", leftBehindUuid);

        updatePlan(state.appId(), newPlan(null, List.of(), List.of(newWorkflow("reject"))));

        ByteChefAppBuilderStateDTO readdedState = updatePlan(
            state.appId(), newPlan(null, List.of(), List.of(newWorkflow("approve"), newWorkflow("reject"))));

        assertThat(readdedState.pendingWorkflowKeys()).containsExactly("approve", "reject");
        assertThat(getAppBuilderPlan(state.appId()).getKnownWorkflowUuids())
            .containsExactlyInAnyOrder(leftBehindUuid, approveUuid);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testUpdatePlanKeepsTheFileColumnOfTheApp(boolean writable) {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("note", ColumnType.STRING),
            new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("scan", ColumnType.FILE));
        long appId = createByteChefApp("By hand");
        List<String> writableColumns = writable ? List.of("item", "photo") : List.of("item");

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "photo", ColumnType.FILE), READ_AND_CREATE, null,
            writableColumns, Map.of());

        fillNeeds(
            appId, new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()),
            new AppNeedChoices(Map.of("requests", dataTableId), Map.of(), Map.of(), Map.of()));
        acceptDraft(appId);

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(appId)
            .plan();

        PlannedTable table = new PlannedTable(
            "requests", dataTableId, null, null, List.of("item", "note", "photo"), READ_AND_CREATE, null,
            writableColumns, null);

        updatePlan(appId, withTables(plan, List.of(table)));

        TableNeed acceptedTableNeed = getAcceptedTableNeed(appId);

        assertThat(acceptedTableNeed.columns()).isEqualTo(
            Map.of("item", ColumnType.STRING, "note", ColumnType.STRING, "photo", ColumnType.FILE));
        assertThat(acceptedTableNeed.writableColumns()).containsExactlyElementsOf(writableColumns);

        PlannedTable tableWithANewFileColumn = new PlannedTable(
            "requests", dataTableId, null, null, List.of("item", "photo", "scan"), READ_AND_CREATE, null,
            writableColumns, null);

        ByteChefAppPlanDTO planWithANewFileColumn = withTables(plan, List.of(tableWithANewFileColumn));

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(appId, planWithANewFileColumn);

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).contains(
            "Data table 'requests': the app can now also open the files in 'scan' of all people");
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo", "scan")));

        updatePlan(appId, planWithANewFileColumn);

        TableNeed changedTableNeed = getAcceptedTableNeed(appId);

        assertThat(changedTableNeed.columns()).isEqualTo(
            Map.of("item", ColumnType.STRING, "photo", ColumnType.FILE, "scan", ColumnType.FILE));
        assertThat(changedTableNeed.writableColumns()).containsExactlyElementsOf(writableColumns);
    }

    @Test
    void testUpdatePlanOfAnAppMadeByHand() {
        long appId = createByteChefApp("By hand");
        String workflowUuid = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA).getUuidAsString();

        acceptDraft(appId);

        ByteChefAppBuilderStateDTO state = updatePlan(
            appId, new ByteChefAppPlanDTO("By hand", null, null, null, null, List.of(newWorkflow("approve"))));

        assertThat(state.pendingWorkflowKeys()).containsExactly("approve");

        AppBuilderPlan appBuilderPlan = getAppBuilderPlan(appId);

        assertThat(appBuilderPlan.isProjectCreated()).isFalse();
        assertThat(appBuilderPlan.getKnownWorkflowUuids()).containsExactly(workflowUuid);
    }

    @Test
    void testChangingATableKeepsTheAgents() {
        StudioApp studioApp = createStudioApp();

        long appId = studioApp.appId();

        App app = appService.getApp(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        String workflowUuid = addAgent(projectId, "Order helper").getUuidAsString();

        Map<String, AgentNeed> agentNeeds = Map.of(
            "helper", new AgentNeed(getProjectUuid(projectId), workflowUuid, "Order helper"));

        appDraftFacade.updateNeeds(
            appId,
            new AppNeeds(
                acceptedNeeds.workflows(), acceptedNeeds.tables(), acceptedNeeds.connections(),
                acceptedNeeds.apiCollections(), agentNeeds));

        ByteChefAppPlanDTO plan = byteChefAppBuilderFacade.getState(appId)
            .plan();

        PlannedTable table = studioApp.table();

        PlannedTable changedTable = new PlannedTable(
            table.key(), table.dataTableId(), null, null, List.of("createdat", "item", "price", "requester", "status"),
            table.operations(), table.ownerColumn(), table.writableColumns(), table.serverSetValues());

        updatePlan(appId, withTables(plan, List.of(changedTable)));

        App changedApp = appService.getApp(appId);

        AppNeeds changedNeeds = Objects.requireNonNull(changedApp.getAcceptedNeeds());

        assertThat(getAcceptedTableNeed(appId).columns()).containsKey("price");
        assertThat(changedNeeds.agents()).isEqualTo(agentNeeds);
        assertThat(changedApp.areNeedsAccepted()).isTrue();
    }

    @Test
    void testSourceIsUndoableAsLongAsAnEarlierOneWasAccepted() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        long appId = state.appId();

        String firstSha256 = byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

        assertSourceNotUndoable(appId, AppErrorType.SOURCE_FILE_NOT_FOUND);

        saveSource(appId, OTHER_SOURCE);

        assertThat(isSourceUndoable(appId)).isTrue();
        assertThat(byteChefAppSourceFacade.undo(appId, getAcceptedSourceHash(appId))).isEqualTo(firstSha256);

        assertSourceNotUndoable(appId, AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testUnacceptedNeedsShowWhileTheSourceStaysAccepted() {
        long appId = createAcceptedByteChefApp("Requests");

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .needsAccepted()).isTrue();

        appDraftFacade.updateNeeds(appId, newItemsNeeds(), NeedsAcceptance.LEAVE_UNACCEPTED);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.needsAccepted()).isFalse();
        assertThat(state.draftAccepted()).isTrue();
    }

    @Test
    void testUnchangedNeedsOfAnAppWithoutASourceAreAcceptedAlone() {
        ByteChefAppBuilderStateDTO createdState = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        long appId = createdState.appId();
        AppNeeds needs = newItemsNeeds();

        appDraftFacade.updateNeeds(appId, needs, NeedsAcceptance.LEAVE_UNACCEPTED);

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .needsAccepted()).isFalse();
        assertErrorType(
            () -> byteChefAppSourceFacade.saveSource(appId, SOURCE, null), AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        appDraftFacade.updateNeeds(appId, needs);

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .needsAccepted()).isTrue();

        byteChefAppSourceFacade.saveSource(appId, SOURCE, null);

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .draftAccepted()).isTrue();
    }

    @Test
    void testUnacceptedDraftIsNotUndoable() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);
        editDraft(appId, SOURCE + "edited");

        assertSourceNotUndoable(appId, AppErrorType.SOURCE_NOT_ACCEPTED);
    }

    @Test
    void testDeletedSourceFileIsNotUndoable() {
        long appId = createAcceptedByteChefApp("Requests");

        saveSource(appId, OTHER_SOURCE);

        App app = appService.getApp(appId);

        assetFileFacade.delete(app.getSourceAssetFileId());

        assertSourceNotUndoable(appId, AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testUpdatePlanKeepsOldPlanOnFailure() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newRequestsTable()));

        Map<String, Long> counts = getCounts();

        PlannedTable offices = newTable("offices", "offices", List.of(new PlannedColumn("city", ColumnType.STRING)));

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class,
            () -> updatePlan(
                state.appId(),
                newPlan(null, List.of(offices, newExistingTable(987654L, List.of("item"), READ)), List.of())));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException).hasMessageContaining("987654");

        assertErrorType(
            () -> updatePlan(state.appId(), newPlan(projectId, List.of(), List.of())),
            AppErrorType.APP_PLAN_INVALID);

        doThrow(new IllegalStateException("The last step failed"))
            .when(appBuilderPlanService)
            .save(any());

        assertThatThrownBy(() -> updatePlan(state.appId(), newPlan(offices)))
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
            () -> updatePlan(state.appId(), newPlan(newRequestsTable())),
            AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        assertErrorType(
            () -> byteChefAppBuilderFacade.deployWorkflows(state.appId(), Map.of("approve", workflowUuid)),
            AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        App app = appService.getApp(state.appId());

        assertThat(app.getNeeds()).isEqualTo(importedNeeds);
        assertThat(app.getAcceptedNeeds()).isEqualTo(AppNeeds.empty());
        assertThat(getPublishedVersionCount(state.projectId())).isZero();
    }

    @Test
    void testCreateAppWithAgents() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        String agentUuid = ownAgent.getUuidAsString();

        ByteChefAppPlanDTO plan = newAgentPlan(
            projectId, new PlannedAgent("helper", agentUuid.toUpperCase(), null),
            deployedAgent.toPlannedAgent("sales"));

        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.agents()).extracting(PlannedAgentReview::key, PlannedAgentReview::abilities)
            .containsExactly(
                tuple("helper", newAbilities(Source.DRAFT)), tuple("sales", newAbilities(Source.DEPLOYED)));
        assertThat(review.agents()).extracting(PlannedAgentReview::projectName)
            .containsExactly(getProjectName(projectId), getProjectName(deployedAgent.projectId()));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        App app = appService.getApp(state.appId());

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        assertThat(app.areNeedsAccepted()).isTrue();
        assertThat(acceptedNeeds.agents()).isEqualTo(
            Map.of(
                "helper", new AgentNeed(getProjectUuid(projectId), agentUuid, "Order helper"), "sales",
                new AgentNeed(
                    getProjectUuid(deployedAgent.projectId()), deployedAgent.workflowUuid(), "Sales helper")));
        assertThat(state.missingNeeds()).isEmpty();
        assertThat(state.plan()
            .agents()).containsExactly(
                new PlannedAgent("helper", agentUuid, null), deployedAgent.toPlannedAgent("sales"));
        assertThat(state.neededAgents()).containsExactly(
            new NeededAgent("helper", newAbilities(Source.DRAFT)),
            new NeededAgent("sales", newAbilities(Source.DEPLOYED)));

        assertUnchangedPlanChangesNothing(state.appId());
    }

    @Test
    void testAgentThatCannotBePlannedIsRefused() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        ProjectWorkflow workflow = addCallableWorkflow(projectId, "Approve", CLOSED_SCHEMA);
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        String agentUuid = ownAgent.getUuidAsString();
        String workflowUuid = workflow.getUuidAsString();

        assertProblem(
            newAgentPlan(null, new PlannedAgent("helper", agentUuid, null)), "Agent 'helper': the agent " + agentUuid,
            "cannot be in the new project", "projectDeploymentId");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", workflowUuid, null)), "Agent 'helper'",
            "there is no such agent in the project");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", deployedAgent.workflowUuid(), null)),
            "there is no such agent in the project");
        assertProblem(
            newAgentPlan(deployedAgent.projectId(), deployedAgent.toPlannedAgent("sales")),
            "belongs to the app's own project. Plan it without projectDeploymentId");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("sales", agentUuid, deployedAgent.projectDeploymentId())),
            "Agent 'sales'", "cannot run the agent 'sales'");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("1", agentUuid, null)), "Agent '1'", "Agent key must match");
        assertProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", agentUuid, null), new PlannedAgent(
                "helper", agentUuid, null)),
            "Agent 'helper': the key is planned more than once");

        for (Long projectDeploymentId : Arrays.asList(null, deployedAgent.projectDeploymentId())) {
            assertProblem(
                newAgentPlan(projectId, new PlannedAgent("helper", "no-uuid", projectDeploymentId)),
                "Agent 'helper': 'no-uuid' is not a workflowUuid");
        }

        hideProject(deployedAgent.projectId());

        runAsUser(
            "colleague",
            () -> assertProblem(
                newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")),
                "of a project whose agents you can see"));
    }

    @Test
    void testNewWorkflowThatIsAnAgentIsRefused() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedWorkflow deployedAgent = deployCallableAgent();

        String agentUuid = ownAgent.getUuidAsString();

        assertProblem(
            newPlan(projectId, List.of(), List.of(new PlannedWorkflow("approve", null, agentUuid, null))),
            "the workflow " + agentUuid + " is an agent. Plan it under agents");
        assertProblem(
            newPlan(projectId, List.of(), List.of(deployedAgent.toPlannedWorkflow("notify"))),
            "the workflow " + deployedAgent.workflowUuid() + " is an agent. Plan it under agents");

        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        String builtAgentUuid = addAgent(state.projectId(), "Approver").getUuidAsString();

        assertDeployRefused(
            state.appId(), Map.of("approve", builtAgentUuid),
            "the workflow " + builtAgentUuid + " is an agent. Plan it under agents");
    }

    @Test
    void testStoredWorkflowThatIsAnAgentStays() {
        DeployedWorkflow deployedAgent = deployCallableAgent();
        long appId = createByteChefApp("By hand");

        fillNeeds(
            appId,
            new AppNeeds(
                Map.of(
                    "notify",
                    new WorkflowNeed(
                        getProjectUuid(deployedAgent.projectId()), deployedAgent.workflowUuid(), null, null)),
                Map.of(), Map.of(), Map.of()),
            new AppNeedChoices(
                Map.of(), Map.of(), Map.of("notify", deployedAgent.projectDeploymentId()), Map.of()));
        acceptDraft(appId);

        assertUnchangedPlanChangesNothing(appId);
    }

    @Test
    void testPlanAddsRemovesAndRedeploysAgents() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        DeployedAgent deployedAgent = deployAgent("Sales helper");
        PlannedAgent plannedAgent = new PlannedAgent("helper", ownAgent.getUuidAsString(), null);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, newAgentPlan(projectId));

        long appId = state.appId();

        ByteChefAppPlanDTO addingPlan = withAgents(
            state.plan(), plannedAgent, deployedAgent.toPlannedAgent("sales"));

        ByteChefAppPlanReviewDTO addingReview = reviewChangedPlan(appId, addingPlan);

        assertThat(addingReview.problems()).isEmpty();
        assertThat(addingReview.changes()).containsExactly(
            "The app can now also use the agent 'Order helper' as 'helper', with everything the agent can do",
            "The app can now also use the agent 'Sales helper' as 'sales', with everything the agent can do");

        updatePlan(appId, addingPlan);

        Long confirmedProjectDeploymentId = jdbcTemplate.queryForObject(
            "SELECT project_deployment_id FROM app_agent WHERE agent_key = 'sales'", Long.class);

        assertThat(confirmedProjectDeploymentId).isEqualTo(deployedAgent.projectDeploymentId());

        long otherProjectDeploymentId = deployVersion(deployedAgent.projectId(), 1);

        ByteChefAppPlanDTO changedPlan = withAgents(
            state.plan(), new PlannedAgent("sales", deployedAgent.workflowUuid(), otherProjectDeploymentId));

        assertThat(reviewChangedPlan(appId, changedPlan).changes()).containsExactly(
            "The app no longer uses the agent 'Order helper' as 'helper'",
            "The app uses the agent 'Sales helper' as 'sales' through another deployment");

        ByteChefAppBuilderStateDTO changedState = updatePlan(appId, changedPlan);

        assertThat(changedState.plan()
            .agents()).isEqualTo(changedPlan.agents());
        assertThat(changedState.missingNeeds()).isEmpty();
    }

    @Test
    void testPlanKeepsAHiddenAgent() {
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")));

        long appId = state.appId();

        jdbcTemplate.update("DELETE FROM app_agent");

        ByteChefAppBuilderStateDTO hiddenState = byteChefAppBuilderFacade.getState(appId);

        ByteChefAppPlanDTO hiddenPlan = hiddenState.plan();

        assertThat(hiddenPlan.agents()).isEmpty();
        assertThat(hiddenState.missingNeeds()).containsExactly("agent sales");
        assertThat(hiddenState.neededAgents()).containsExactly(
            new NeededAgent("sales", newAbilities(Source.PUBLISHED)));

        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(
            appId, withAgents(hiddenPlan, new PlannedAgent("sales", ownAgent.getUuidAsString(), null)));

        assertThat(review.problems()).hasSize(1);
        assertThat(review.problems()
            .getFirst()).contains("already uses the key 'sales'");

        updatePlan(appId, withAgents(hiddenPlan, new PlannedAgent("helper", ownAgent.getUuidAsString(), null)));

        App app = appService.getApp(appId);

        AppNeeds acceptedNeeds = Objects.requireNonNull(app.getAcceptedNeeds());

        assertThat(acceptedNeeds.agents()).containsOnlyKeys("helper", "sales");
    }

    @Test
    void testAgentOfAProjectTheCallerCannotSeeStaysButShowsNoTools() {
        DeployedAgent deployedAgent = deployAgent("Sales helper");

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newAgentPlan(projectId, deployedAgent.toPlannedAgent("sales")));

        long appId = state.appId();

        hideProject(deployedAgent.projectId());

        runAsUser("colleague", () -> {
            ByteChefAppBuilderStateDTO colleagueState = byteChefAppBuilderFacade.getState(appId);

            assertThat(colleagueState.neededAgents()).containsExactly(
                new NeededAgent("sales", AppAgentAbilitiesDTO.hidden("Sales helper")));
            assertThat(reviewChangedPlan(appId, colleagueState.plan()).agents()).containsExactly(
                new PlannedAgentReview("sales", null, AppAgentAbilitiesDTO.hidden("Sales helper")));
            assertUnchangedPlanChangesNothing(appId);
        });
    }

    @Test
    void testAgentCreatedMeanwhileDoesNotFillThePlannedWorkflow() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        assertOpenPlanSteps(state.appId(), true, true);

        addAgent(state.projectId(), "Approver");

        assertOpenPlanSteps(state.appId(), false, false);
    }

    @Test
    void testOwnAgentIsDeployedWithThePlannedWorkflow() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        String agentUuid = addAgent(state.projectId(), "Order helper").getUuidAsString();

        ByteChefAppBuilderStateDTO changedState = updatePlan(
            state.appId(), withAgents(state.plan(), new PlannedAgent("helper", agentUuid, null)));

        assertOpenPlanSteps(state.appId(), true, true);
        assertThat(changedState.missingNeeds()).isEmpty();

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", workflowUuid));

        assertThat(deployment.message()).isNull();
        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);

        Long projectDeploymentId = getPreview(state.appId()).getWorkflowProjectDeploymentId();

        assertThat(projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, agentUuid)).isPresent();
        assertThat(deployment.state()
            .neededAgents()).containsExactly(new NeededAgent("helper", newAbilities(Source.DEPLOYED)));
    }

    @Test
    void testDeletedOwnAgentIsMissingAndStopsTheDeployment() {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();
        ProjectWorkflow ownAgent = addAgent(state.projectId(), "Order helper");

        String agentUuid = ownAgent.getUuidAsString();

        updatePlan(state.appId(), withAgents(state.plan(), new PlannedAgent("helper", agentUuid, null)));

        jdbcTemplate.update("DELETE FROM project_workflow WHERE id = ?", ownAgent.getId());

        String workflowUuid = addCallableWorkflow(state.projectId(), "Approve", CLOSED_SCHEMA).getUuidAsString();

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(state.appId());

        assertThat(changedState.missingNeeds()).containsExactly("agent helper");
        assertThat(changedState.neededAgents()).containsExactly(
            new NeededAgent("helper", AppAgentAbilitiesDTO.unavailable("Order helper")));
        assertDeployRefused(
            state.appId(), Map.of("approve", workflowUuid), "Agent 'helper'", "there is no such agent in the project");
    }

    @Test
    void testReaderThatFailsStopsNeitherTheChangeNorTheState() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        PlannedAgent plannedAgent = new PlannedAgent("helper", ownAgent.getUuidAsString(), null);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            workspaceId, newAgentPlan(projectId, plannedAgent));

        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any())).thenAnswer(
            invocation -> jdbcTemplate.queryForObject("SELECT missing_column FROM project", Long.class));

        long appId = state.appId();

        NeededAgent unreadAgent = new NeededAgent("helper", AppAgentAbilitiesDTO.unreadable("Order helper"));

        assertThat(byteChefAppBuilderFacade.getState(appId)
            .neededAgents()).containsExactly(unreadAgent);

        ByteChefAppPlanDTO changedPlan = withScreens(state.plan(), List.of("Another screen"));

        assertThat(updatePlan(appId, changedPlan).neededAgents()).containsExactly(unreadAgent);

        ByteChefAppBuilderStateDTO changedState = byteChefAppBuilderFacade.getState(appId);

        assertThat(changedState.plan()
            .screens()).containsExactly("Another screen");
    }

    @Test
    void testNewAgentWhoseToolsAreNotReadIsRefused() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");

        ByteChefAppPlanDTO plan = newAgentPlan(
            projectId, new PlannedAgent("helper", ownAgent.getUuidAsString(), null));

        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any()))
            .thenThrow(new IllegalStateException("The registry is down"));

        assertProblem(plan, "Agent 'helper': what the agent can do could not be read. Try again.");
        assertPlanInvalid(plan, "what the agent can do could not be read");
    }

    @Test
    void testOwnAgentCannotBePlannedWithoutTheRightToSeeAgents() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(false);

        String problem = getProblem(
            newAgentPlan(projectId, new PlannedAgent("helper", ownAgent.getUuidAsString(), null)));

        assertThat(problem).contains("Agent 'helper'", "AGENT_VIEW")
            .doesNotContain("Order helper");
    }

    @Test
    void testPlanNamesStayReadableAfterTheChange() {
        long dataTableId = createDataTable("requests", new ColumnSpec("item", ColumnType.STRING));
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        ProjectWorkflow ownWorkflow = addCallableWorkflow(projectId, "Notify", CLOSED_SCHEMA);
        DeployedAgent salesAgent = deployAgent("Sales helper");

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", null, projectId, List.of(), List.of(newExistingTable(dataTableId, List.of("item"), READ)),
            List.of(new PlannedWorkflow("notify", "Tells", ownWorkflow.getUuidAsString(), null)),
            List.of(
                new PlannedAgent("helper", ownAgent.getUuidAsString(), null), salesAgent.toPlannedAgent("sales")));

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(workspaceId, plan);

        updatePlan(state.appId(), withScreens(state.plan(), List.of("Another screen")));

        ByteChefAppPlanNamesDTO planNames = byteChefAppBuilderFacade.getChangedPlanNames(
            workspaceId, state.appId(), plan);

        assertThat(planNames.appName()).isEqualTo("Requests");
        assertThat(planNames.projectId()).isEqualTo(projectId);
        assertThat(planNames.projectName()).isEqualTo(getProjectName(projectId));
        assertThat(planNames.tableNames()).containsExactly(entry("requests", "requests"));
        assertThat(planNames.workflowNames()).containsExactly(entry("notify", "Notify"));
        assertThat(planNames.agents()).containsExactly(
            new PlannedAgentName("helper", "Order helper", getProjectName(projectId)),
            new PlannedAgentName("sales", "Sales helper", getProjectName(salesAgent.projectId())));

        assertThat(byteChefAppBuilderFacade.getNewPlanNames(workspaceId, plan)
            .appName()).isNull();
    }

    @Test
    void testPlanNamesLeaveOutWhatTheCallerMayNotSee() {
        ProjectWorkflow ownAgent = addAgent(projectId, "Order helper");
        ProjectWorkflow ownWorkflow = addCallableWorkflow(projectId, "Notify", CLOSED_SCHEMA);
        DeployedAgent foreignAgent = deployAgentOfAnotherWorkspace("Foreign helper");

        PlannedAgent helper = new PlannedAgent("helper", ownAgent.getUuidAsString(), null);

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", null, projectId, List.of(), List.of(),
            List.of(
                new PlannedWorkflow("notify", "Tells", ownWorkflow.getUuidAsString(), null),
                new PlannedWorkflow("disguised", "Tells", ownAgent.getUuidAsString(), null),
                new PlannedWorkflow("broken", "Tells", "no-uuid", null)),
            List.of(
                helper, foreignAgent.toPlannedAgent("foreign"), new PlannedAgent("broken", "no-uuid", null),
                new PlannedAgent("gone", UUID.randomUUID()
                    .toString(), 987654L)));

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(false);

        ByteChefAppPlanNamesDTO planNames = byteChefAppBuilderFacade.getNewPlanNames(workspaceId, plan);

        assertThat(planNames.workflowNames()).containsExactly(entry("notify", "Notify"));
        assertThat(planNames.agents()).isEmpty();

        when(permissionService.hasWorkspaceScopeForProject(anyLong(), eq("AGENT_VIEW"))).thenReturn(true);

        assertThat(byteChefAppBuilderFacade.getNewPlanNames(workspaceId, plan)
            .agents()).extracting(PlannedAgentName::key)
                .containsExactly("helper");

        assertThat(byteChefAppBuilderFacade.getNewPlanNames(createWorkspace(), plan)).isEqualTo(
            new ByteChefAppPlanNamesDTO(null, null, null, Map.of(), Map.of(), List.of()));
    }

    @Test
    void testAgentDeploymentOfAnotherWorkspaceIsRefused() {
        DeployedAgent foreignAgent = deployAgentOfAnotherWorkspace("Foreign helper");

        String problem = getProblem(newAgentPlan(projectId, foreignAgent.toPlannedAgent("sales")));

        assertThat(problem).contains("Agent 'sales'", "of a project whose agents you can see")
            .doesNotContain("Foreign helper");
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
        assertThat(getAppBuilderPlan(state.appId()).isPlanDeploymentDone()).isFalse();
        assertThat(deployment.state()
            .workflowsDeployed()).isTrue();

        return projectWorkflow.getUuidAsString();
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

    private void assertPlanStepsStayOpenWithDraft(String definition) {
        ByteChefAppBuilderStateDTO state = createAppWithNewWorkflow();

        projectWorkflowFacade.addWorkflow(state.projectId(), definition);

        assertOpenPlanSteps(state.appId(), true, true);
    }

    private void assertPlanStepsStayOpenWithLinkedWorkflow(
        ByteChefAppBuilderStateDTO state, ProjectWorkflow projectWorkflow) {

        linkWithoutPublishing(state, projectWorkflow);

        assertOpenPlanSteps(state.appId(), true, true);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()));

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYMENT_NEEDS_APPROVAL);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(1);
        assertOpenPlanSteps(state.appId(), false, true);

        deployVersion(state.projectId(), 1);

        assertOpenPlanSteps(state.appId(), false, false);
    }

    private void assertPlanInvalid(ByteChefAppPlanDTO plan, String... messageParts) {
        Map<String, Long> counts = getCounts();

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> byteChefAppBuilderFacade.createApp(workspaceId, plan));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException.getMessage()).contains(messageParts);
        assertThat(getCounts()).isEqualTo(counts);
    }

    private void assertPlanChanged(ThrowingCallable throwingCallable) {
        assertErrorType(throwingCallable, AppErrorType.APP_PLAN_CHANGED);
        assertThatThrownBy(throwingCallable)
            .hasMessageContainingAll("The app was changed since its plan was read", "getByteChefApp");
    }

    private static void assertLinkMoved(ThrowingCallable throwingCallable) {
        assertErrorType(throwingCallable, AppErrorType.APP_PLAN_CHANGED);
        assertThatThrownBy(throwingCallable)
            .hasMessageContainingAll("'customer'", "'orders'", "reviewByteChefAppPlan")
            .hasMessageNotContaining("clients");
    }

    private void assertSourceNotUndoable(long appId, AppErrorType appErrorType) {
        assertThat(isSourceUndoable(appId)).isFalse();
        assertErrorType(
            () -> byteChefAppSourceFacade.undo(appId, getAcceptedSourceHash(appId)), appErrorType);
    }

    private void assertUnavailableWorkflowBlocksNoChange(Consumer<StudioApp> change, String missingNeed) {
        StudioApp studioApp = createStudioApp();

        AppNeeds acceptedNeeds = appService.getApp(studioApp.appId())
            .getAcceptedNeeds();

        change.accept(studioApp);

        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(studioApp.appId());

        assertThat(state.missingNeeds()).containsExactly(missingNeed);

        PlannedTable table = studioApp.table();

        PlannedTable smallerTable = new PlannedTable(
            table.key(), table.dataTableId(), null, null, table.columns(), table.operations(), table.ownerColumn(),
            null, table.serverSetValues());

        ByteChefAppPlanDTO plan = withTables(state.plan(), List.of(smallerTable));

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(studioApp.appId(), plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).containsExactly("Data table 'requests': the app can no longer write 'item'");

        ByteChefAppBuilderStateDTO changedState = updatePlan(studioApp.appId(), plan);

        assertThat(changedState.missingNeeds()).containsExactly(missingNeed);
        assertThat(getAcceptedTableNeed(studioApp.appId()).writableColumns()).isEmpty();
        assertThat(appService.getApp(studioApp.appId())
            .getAcceptedNeeds()
            .workflows()).isEqualTo(acceptedNeeds.workflows());

        assertUnchangedPlanChangesNothing(studioApp.appId());
    }

    private void assertWorkflowsDeployed(long appId, boolean workflowsDeployed) {
        assertThat(byteChefAppBuilderFacade.getState(appId)
            .workflowsDeployed()).isEqualTo(workflowsDeployed);
    }

    private void assertWorkspaceMethodsDenied(ByteChefAppPlanDTO plan) {
        List<ThrowingCallable> calls = List.of(
            () -> byteChefAppBuilderFacade.createApp(workspaceId, plan),
            () -> byteChefAppBuilderFacade.getNewPlanNames(workspaceId, plan),
            () -> byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan),
            () -> byteChefAppBuilderFacade.getApps(workspaceId));

        for (ThrowingCallable call : calls) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }
    }

    private void changeWorkflow(long workflowProjectId, String workflowUuid, String label) {
        updateWorkflow(workflowProjectId, workflowUuid, callableDefinition(label, CLOSED_SCHEMA));
    }

    private ByteChefAppBuilderStateDTO createAppWithOpenRequests() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING));

        return byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(newExistingTable(dataTableId, List.of("item", "requester"), READ)));
    }

    private void changeCustomerLink(long ordersId, long targetDataTableId) {
        dataTableService.changeLinkColumn(
            ordersId, "customer", new LinkSpec(targetDataTableId, LinkDeleteRule.BLOCK, "name"), DEVELOPMENT);
    }

    private LinkedTables createLinkedTables() {
        long customersId = createDataTable(
            "customers", new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("city", ColumnType.STRING));
        long clientsId = createDataTable(
            "clients", new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("city", ColumnType.STRING));
        long ordersId = createDataTable(
            "orders", new ColumnSpec("item", ColumnType.STRING),
            new ColumnSpec("customer", ColumnType.LINK, new LinkSpec(customersId, LinkDeleteRule.BLOCK, "name")));

        return new LinkedTables(customersId, clientsId, ordersId);
    }

    private ByteChefAppBuilderStateDTO createAppWithLinks() {
        return byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(newLinkedOrders(), newLinkedCustomers()), List.of()));
    }

    private long createAppWithARenamedLinkedTable() {
        ByteChefAppBuilderStateDTO state = createAppWithLinks();

        DataTable customers = getDataTable("customers");

        dataTableService.renameTable(customers.getId(), "buyers");

        return state.appId();
    }

    private long createAppWithOneTableUnderTwoKeys() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING));
        long appId = createByteChefApp("By hand");
        Map<String, ColumnType> columns = Map.of("item", ColumnType.STRING, "requester", ColumnType.STRING);

        TableNeed mine = new TableNeed(
            "requests", columns, Set.of(AppDataTableOperation.READ, AppDataTableOperation.DELETE), "requester",
            List.of(), Map.of());
        TableNeed overview = new TableNeed("requests", columns, READ, null, List.of(), Map.of());

        fillNeeds(
            appId, new AppNeeds(Map.of(), Map.of("mine", mine, "overview", overview), Map.of(), Map.of()),
            new AppNeedChoices(
                Map.of("mine", dataTableId, "overview", dataTableId), Map.of(), Map.of(), Map.of()));

        return appId;
    }

    private long createAppWithTheCallerId() {
        long dataTableId = createDataTable(
            "requests", new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("requester", ColumnType.STRING));
        long appId = createByteChefApp("By hand");

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "requester", ColumnType.STRING), READ_AND_CREATE, null,
            List.of("item"), Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)));

        fillNeeds(
            appId, new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()),
            new AppNeedChoices(Map.of("requests", dataTableId), Map.of(), Map.of(), Map.of()));

        return appId;
    }

    private long createChangedStudioApp(Consumer<StudioApp> change) {
        StudioApp studioApp = createStudioApp();

        change.accept(studioApp);

        return studioApp.appId();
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

    private void deleteWorkflow(long workflowProjectId, String workflowUuid) {
        Project project = projectService.getProject(workflowProjectId);

        String workflowId = projectWorkflowService
            .fetchProjectWorkflow(workflowProjectId, project.getLastProjectVersion(), workflowUuid)
            .map(ProjectWorkflow::getWorkflowId)
            .orElseThrow();

        projectWorkflowFacade.deleteWorkflow(workflowId);
    }

    private <T> T callAsVisitor(AppInstance appInstance, Supplier<T> step) {
        SecurityContext previousSecurityContext = SecurityContextHolder.getContext();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        AppPrincipal appPrincipal = new AppPrincipal(
            TenantContext.getCurrentTenantId(), appInstance.getAppId(), Objects.requireNonNull(appInstance.getId()),
            workspaceId, Environment.DEVELOPMENT, new AppUser(USER_ID, "visitor"));

        securityContext.setAuthentication(new TestingAuthenticationToken(appPrincipal, null));

        SecurityContextHolder.setContext(securityContext);

        try {
            return step.get();
        } finally {
            SecurityContextHolder.setContext(previousSecurityContext);
        }
    }

    private <T> T callWithScopes(Set<String> scopes, Supplier<T> step) {
        Set<String> grantedScopes = new HashSet<>(scopes);

        grantedScopes.add("APP_MANAGE");

        grantScopes(grantedScopes);
        clearInvocations(permissionService);

        T result = step.get();

        Set<String> askedScopes = mockingDetails(permissionService).getInvocations()
            .stream()
            .flatMap(invocation -> Arrays.stream(invocation.getArguments()))
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .filter(argument -> argument.matches("[A-Z]+_[A-Z_]+"))
            .filter(scope -> !scope.equals("APP_MANAGE"))
            .collect(Collectors.toSet());

        assertThat(askedScopes).isEqualTo(scopes);

        return result;
    }

    private void grantScopes(Set<String> scopes) {
        when(permissionService.getMyWorkspaceScopes(anyLong())).thenReturn(scopes);
        when(permissionService.hasResourceScope(any(), anyString(), anyString()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(2)));
        when(permissionService.hasResourceScopeInEnvironment(any(), anyString(), anyString(), any()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(2)));
        when(permissionService.hasWorkflowScope(anyString(), anyString()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(1)));
        when(permissionService.hasWorkflowScope(anyString(), anyString(), any()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(1)));
        when(permissionService.hasWorkspaceScope(anyLong(), anyString()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(1)));
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(1)));
        when(permissionService.hasWorkspaceScopeInEveryEnvironment(anyLong(), anyString()))
            .thenAnswer(invocation -> scopes.contains(invocation.<String>getArgument(1)));
    }

    private DeployedWorkflow deployWorkflow(long workflowProjectId, String inputSchema) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            workflowProjectId, respondingDefinition(inputSchema));

        long projectDeploymentId = deployProject(workflowProjectId);

        return new DeployedWorkflow(workflowProjectId, projectDeploymentId, projectWorkflow.getUuidAsString());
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

    private Map<String, Long> getLinkedDataTableIds(ByteChefAppBuilderStateDTO state) {
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());

        List<Confirmed<TableNeed>> confirmedOrders = confirmedNeeds.tables()
            .get("orders");

        assertThat(confirmedOrders).hasSize(1);

        Confirmed<TableNeed> confirmed = confirmedOrders.getFirst();

        return confirmed.linkedDataTableIds();
    }

    private List<String> getChanges(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = reviewChangedPlan(appId, plan);

        assertThat(review.problems()).isEmpty();

        return review.changes();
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

    private void publishAndMoveDevelopment(long publishedProjectId, long projectDeploymentId, int projectVersion) {
        List<String> unreadKeys = appPublishReviewFacade.review(publishedProjectId)
            .stream()
            .filter(appPublishReview -> appPublishReview.state() == AppPublishReviewDTO.State.SOURCE_UNREAD)
            .map(AppPublishReviewDTO::contentKey)
            .toList();

        assertThat(unreadKeys).hasSize(1);

        publishWithApps(publishedProjectId, unreadKeys);

        assertThat(getPublishedVersionCount(publishedProjectId)).isEqualTo(projectVersion);

        List<AddedWorkflow> addedWorkflows = projectDeploymentFacade.changeProjectDeploymentVersion(
            projectDeploymentId, projectVersion);

        for (AddedWorkflow addedWorkflow : addedWorkflows) {
            assertThat(addedWorkflow.missing()).isEmpty();

            projectDeploymentFacade.enableProjectDeploymentWorkflow(
                projectDeploymentId, addedWorkflow.workflowId(), true);
        }
    }

    private void publishWithApps(long publishedProjectId, List<String> unreadKeys) {
        projectFacade.publishProjectWithDraftWorkflows(
            publishedProjectId, null, false, ProjectPublishOptions.of(List.of(), unreadKeys));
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

    private boolean isSourceUndoable(long appId) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return state.sourceUndoable();
    }

    private boolean isWorkflowEnabled(long projectDeploymentId) {
        return jdbcTemplate.queryForList(
            "SELECT enabled FROM project_deployment_workflow WHERE project_deployment_id = ?", Boolean.class,
            projectDeploymentId)
            .equals(List.of(true));
    }

    private void linkWithoutPublishing(ByteChefAppBuilderStateDTO state, ProjectWorkflow projectWorkflow) {
        AppDTO neighbour = appFacade.createApp(
            state.projectId(), "Neighbour", null, AppKind.STANDALONE, null, false);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("approve", projectWorkflow.getUuidAsString()));

        assertThat(deployment.outcome()).isEqualTo(Outcome.PUBLISH_NEEDS_APPROVAL);

        appFacade.deleteApp(neighbour.id());
    }

    private static AppNeeds newItemsNeeds() {
        return new AppNeeds(
            Map.of(),
            Map.of(
                "items", new TableNeed("items", Map.of("item", ColumnType.STRING), READ, null, List.of(), Map.of())),
            Map.of(), Map.of());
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

    private static String newDefinitionWithRequiredInput() {
        Map<String, Object> definition = new HashMap<>(
            JsonUtils.readMap(callableDefinition("Approve", CLOSED_SCHEMA)));

        definition.put(
            "inputs",
            List.of(
                Map.of("name", "approver", "type", "string", "required", true),
                Map.of("name", "note", "type", "string", "required", false)));

        return JsonUtils.write(definition);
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

    private static PlannedTable newExistingOrders(LinkedTables linkedTables) {
        return new PlannedTable(
            "orders", linkedTables.ordersId(), null, null, List.of("item", "customer"), READ, null, null, null,
            Map.of("customer", new PlannedLink(linkedTables.customersId(), List.of("name", "city"), "name")));
    }

    private static PlannedTable newLinkedCustomers() {
        return newTable(
            "customers", "customers",
            List.of(new PlannedColumn("name", ColumnType.STRING), new PlannedColumn("city", ColumnType.STRING)));
    }

    private static PlannedTable newLinkedOrders() {
        return new PlannedTable(
            "orders", null, "orders",
            List.of(
                new PlannedColumn("item", ColumnType.STRING),
                new PlannedColumn("customer", ColumnType.LINK, new PlannedLinkTarget("customers", null))),
            null, READ_AND_CREATE, null, List.of("item", "customer"), null,
            Map.of("customer", new PlannedLink(null, List.of("name", "city"), "name")));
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

    private void needOutputSchemas(StudioApp studioApp) {
        App app = appService.getApp(studioApp.appId());

        AppNeeds needs = Objects.requireNonNull(app.getAcceptedNeeds());

        Map<String, WorkflowNeed> workflowNeeds = new HashMap<>(needs.workflows());

        WorkflowNeed notifyNeed = workflowNeeds.get("notify");

        workflowNeeds.put(
            "notify",
            new WorkflowNeed(
                notifyNeed.projectUuid(), notifyNeed.workflowUuid(), notifyNeed.inputSchema(),
                JsonUtils.readMap(CLOSED_OUTPUT_SCHEMA)));

        appDraftFacade.updateNeeds(
            studioApp.appId(), new AppNeeds(workflowNeeds, needs.tables(), Map.of(), Map.of()));
    }

    private void restrictRequests(long appId) {
        TableNeed tableNeed = new TableNeed(
            "requests", Map.of("item", ColumnType.STRING, "requester", ColumnType.STRING), READ, "requester",
            List.of(), Map.of());

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()));
    }

    private void setMaxFileSizeBytes(long maxFileSizeBytes) {
        ApplicationProperties.DataTable dataTableProperties = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File fileProperties = dataTableProperties.getFile();

        fileProperties.setMaxSizeBytes(maxFileSizeBytes);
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

    private void switchOffDeployment(StudioApp studioApp) {
        jdbcTemplate.update(
            "UPDATE project_deployment SET enabled = FALSE WHERE id = ?", studioApp.deployedWorkflow()
                .projectDeploymentId());
    }

    private static PlannedTable withCustomerLink(PlannedTable orders, @Nullable Long dataTableId) {
        return new PlannedTable(
            orders.key(), orders.dataTableId(), null, null, orders.columns(), orders.operations(),
            orders.ownerColumn(), orders.writableColumns(), orders.serverSetValues(),
            Map.of("customer", new PlannedLink(dataTableId, List.of("name", "city"), "name")));
    }

    private enum ReviewedLink {
        EXISTING_KEY, NEW_COLUMN, NEW_KEY
    }

    private record LinkedTables(long customersId, long clientsId, long ordersId) {
    }

    private enum UnchangedApp {

        STUDIO_APP(intTest -> intTest.createChangedStudioApp(studioApp -> {})),
        OUTPUT_SCHEMA(intTest -> intTest.createChangedStudioApp(intTest::needOutputSchemas)),
        CALLER_ID(ByteChefAppBuilderFacadeIntTest::createAppWithTheCallerId),
        ONE_TABLE_UNDER_TWO_KEYS(ByteChefAppBuilderFacadeIntTest::createAppWithOneTableUnderTwoKeys),
        LINKS(
            intTest -> intTest.createAppWithLinks()
                .appId()),
        RENAMED_LINKED_TABLE(ByteChefAppBuilderFacadeIntTest::createAppWithARenamedLinkedTable),
        UNREAD_SOURCE(
            intTest -> intTest.createChangedStudioApp(
                studioApp -> intTest.saveSource(studioApp.appId(), OTHER_SOURCE))),
        DELETED_DEPLOYMENT(
            intTest -> intTest.createChangedStudioApp(
                studioApp -> intTest.projectDeploymentFacade.deleteProjectDeployment(
                    studioApp.deployedWorkflow()
                        .projectDeploymentId()))),
        SWITCHED_OFF_DEPLOYMENT(intTest -> intTest.createChangedStudioApp(intTest::switchOffDeployment)),
        DELETED_WORKFLOW(
            intTest -> intTest.createChangedStudioApp(
                studioApp -> intTest.deleteWorkflow(intTest.projectId, studioApp.workflowUuid()))),
        NEW_WORKFLOW(
            intTest -> intTest.createAppWithNewWorkflow()
                .appId());

        private final ToLongFunction<ByteChefAppBuilderFacadeIntTest> creator;

        UnchangedApp(ToLongFunction<ByteChefAppBuilderFacadeIntTest> creator) {
            this.creator = creator;
        }

        private long create(ByteChefAppBuilderFacadeIntTest intTest) {
            return creator.applyAsLong(intTest);
        }
    }

    private record StudioApp(
        long appId, PlannedTable table, String workflowUuid, DeployedWorkflow deployedWorkflow) {
    }
}
