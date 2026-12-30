/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO.PlannedAgentReview;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class ByteChefAppPlanReviewerTest {

    private static final String AGENT_UUID = "6f1c2f0e-51f5-4c0e-9a65-0f6d5b1c7a11";
    private static final long DATA_TABLE_ID = 5L;
    private static final long OTHER_DATA_TABLE_ID = 7L;
    private static final long PROJECT_ID = 6L;
    private static final Set<AppDataTableOperation> READ_AND_CREATE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.CREATE);
    private static final long WORKSPACE_ID = 1L;

    @Mock
    private AppAgentAbilitiesReader appAgentAbilitiesReader;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private AppService appService;

    private ByteChefAppPlanReviewer byteChefAppPlanReviewer;

    @Mock
    private DataTableService dataTableService;

    @Mock
    private ObjectProvider<DataTableService> dataTableServiceProvider;

    @Mock
    private ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;

    @Mock
    private PlatformTransactionManager platformTransactionManager;

    @Mock
    private ProjectOwnershipService projectOwnershipService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @BeforeEach
    void beforeEach() {
        ByteChefAppPlanAgents byteChefAppPlanAgents = new ByteChefAppPlanAgents(
            appAgentAbilitiesReader, mock(AppAgentResolver.class), mock(AppNeedFillings.class),
            appProjectAccess, mock(CallableWorkflowChecker.class), platformTransactionManager,
            mock(ProjectDeploymentService.class), projectService, projectWorkflowService, mock(WorkflowService.class));

        byteChefAppPlanReviewer = new ByteChefAppPlanReviewer(
            mock(AppCallableWorkflowResolver.class), mock(AppNeedFillings.class), appProjectAccess,
            appService, byteChefAppPlanAgents, mock(CallableWorkflowChecker.class), dataTableServiceProvider,
            dataTableWebhookServiceProvider, permissionService, projectCodeWorkflowInfoSupplierProvider,
            mock(ProjectDeploymentService.class), projectOwnershipService, projectService,
            mock(ProjectWorkflowService.class), mock(WorkflowService.class));
    }

    @Test
    void testReviewReportsThatDataTablesAreTurnedOff() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(), newPlan());

        assertThat(review.problems())
            .containsExactly("Data table 'requests': data tables are turned off on this server");
    }

    @Test
    void testReviewListsNoTriggeredWorkflowsWithoutWebhooks() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, "equipment", WORKSPACE_ID, null,
                        List.of(new ColumnSpec("item", ColumnType.STRING)), Instant.EPOCH)));

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(), newPlan());

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).isEmpty();
        assertThat(review.tableNames()).isEqualTo(Map.of("requests", "equipment"));
        assertThat(review.triggeredWorkflowNames()).isEmpty();
    }

    @Test
    void testReviewAsksForAnotherNameWhenTheProjectHasAnAppOfThatName() {
        App app = new App();

        app.setId(7L);
        app.setName("Requests");

        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName("Office");
        project.setWorkspaceId(WORKSPACE_ID);

        when(appProjectAccess.isProjectAccessible(project)).thenReturn(true);
        when(appService.getProjectApps(PROJECT_ID)).thenReturn(List.of(app));
        when(projectOwnershipService.getOwnedProjectIds(List.of(PROJECT_ID), EnumSet.allOf(ProjectOwner.class)))
            .thenReturn(Set.of());
        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(),
            new ByteChefAppPlanDTO("Requests", null, PROJECT_ID, List.of(), List.of(), List.of()));

        assertThat(review.problems()).containsExactly(
            "The project 'Office' already has an app named 'Requests', app 7. For a new app choose another name. " +
                "Change app 7 only if the person asked to change that app.");
    }

    @Test
    void testReviewRefusesAProjectOwnedByAFeature() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName("Automation of a customer");
        project.setWorkspaceId(WORKSPACE_ID);

        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));
        when(appProjectAccess.isProjectAccessible(project)).thenReturn(true);
        when(projectOwnershipService.getOwnedProjectIds(List.of(PROJECT_ID), EnumSet.allOf(ProjectOwner.class)))
            .thenReturn(Set.of(PROJECT_ID));

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(),
            new ByteChefAppPlanDTO("Requests", null, PROJECT_ID, List.of(), List.of(), List.of()));

        assertThat(review.problems()).containsExactly("Project 6 cannot have apps");
    }

    @Test
    void testReviewRefusesAnAgentWithoutItsWorkflow() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(),
            newPlan(Arrays.asList(new PlannedAgent("helper", null, null), new PlannedAgent("sales", " ", 9L), null)));

        assertThat(review.problems()).containsExactly(
            "Agent 'helper': an agent cannot be built here. Choose one that exists and give its workflowUuid",
            "Agent 'sales': an agent cannot be built here. Choose one that exists and give its workflowUuid",
            "Agent 3 is empty");
        assertThat(review.agents()).isEmpty();
    }

    @Test
    void testReviewRefusesTooManyAgents() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);

        List<PlannedAgent> agents = IntStream.range(0, 21)
            .mapToObj(index -> new PlannedAgent("helper" + index, "uuid", 9L))
            .toList();

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(), newPlan(agents));

        assertThat(review.problems()).containsExactly("The plan can have at most 20 agents");
    }

    @ParameterizedTest
    @EnumSource(value = State.class, names = "AVAILABLE", mode = EnumSource.Mode.EXCLUDE)
    void testReviewRefusesANewAgentWhoseToolsWereNotRead(State state) {
        Project project = whenProjectHasAnAgent();

        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any()))
            .thenReturn(new AppAgentAbilitiesDTO(state, null, "Order helper", false, false, false, true, List.of()));

        ByteChefAppPlanDTO plan = newPlan(List.of(new PlannedAgent("helper", AGENT_UUID, null)));

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, newApp(), ByteChefAppCurrentPlan.empty(), plan);

        assertThat(review.problems()).containsExactly(
            "Agent 'helper': what the agent can do could not be read. Try again.");
        assertThat(review.agents()).hasSize(1);

        ByteChefAppPlanReviewDTO unchangedReview = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, newApp(), newCurrentPlan(project, plan), plan);

        assertThat(unchangedReview.problems()).isEmpty();
        assertThat(unchangedReview.agents()).hasSize(1);
    }

    @Test
    void testReviewForTheBuildReadsOnlyTheToolsOfNewAgents() {
        Project project = whenProjectHasAnAgent();

        when(appAgentAbilitiesReader.read(anyLong(), anyString(), any(), any()))
            .thenReturn(AppAgentAbilitiesDTO.unreadable("Order helper"));

        ByteChefAppPlanDTO plan = newPlan(List.of(new PlannedAgent("helper", AGENT_UUID, null)));

        ByteChefAppPlanReviewDTO unchangedReview = byteChefAppPlanReviewer.reviewForBuild(
            WORKSPACE_ID, newApp(), newCurrentPlan(project, plan), plan);

        assertThat(unchangedReview.problems()).isEmpty();
        verify(appAgentAbilitiesReader, never()).read(anyLong(), anyString(), any(), any());

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.reviewForBuild(
            WORKSPACE_ID, newApp(), ByteChefAppCurrentPlan.empty(), plan);

        assertThat(review.problems()).hasSize(1);
        verify(appAgentAbilitiesReader).read(anyLong(), anyString(), any(), any());
    }

    @Test
    void testReviewHidesTheToolsOfAStoredAgentTheCallerMayNotSee() {
        Project project = new Project();
        UUID projectUuid = UUID.randomUUID();

        project.setId(PROJECT_ID);
        project.setName("Office");
        project.setUuid(projectUuid);
        project.setWorkspaceId(WORKSPACE_ID);

        App app = new App();

        app.setId(7L);
        app.setName("Requests");
        app.setProjectId(PROJECT_ID);
        app.setWorkspaceId(WORKSPACE_ID);

        when(appProjectAccess.isProjectAccessible(project)).thenReturn(true);
        when(platformTransactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));

        String workflowUuid = String.valueOf(UUID.randomUUID());
        AgentNeed agentNeed = new AgentNeed(projectUuid, workflowUuid, "Order helper");
        ByteChefAppPlanDTO plan = newPlan(List.of(new PlannedAgent("helper", workflowUuid, null)));

        ByteChefAppCurrentPlan currentPlan = new ByteChefAppCurrentPlan(
            plan, new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("helper", agentNeed)), Map.of(),
            Map.of(), Map.of(), Set.of(), Set.of(), Map.of());

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(WORKSPACE_ID, app, currentPlan, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).isEmpty();
        assertThat(review.agents()).containsExactly(
            new PlannedAgentReview("helper", "Office", AppAgentAbilitiesDTO.hidden("Order helper")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testReviewNamesTheFileColumnsOfANewTable(boolean writable) {
        whenTablesCanBeCreated();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(),
            newCreatedTable(
                List.of(
                    new PlannedColumn("scan", ColumnType.FILE), new PlannedColumn("item", ColumnType.STRING),
                    new PlannedColumn("photo", ColumnType.FILE)),
                writable ? List.of("item", "PHOTO") : List.of("item")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("scan", "photo")));
    }

    @Test
    void testReviewRefusesAColumnOfANewTableWithoutAType() {
        whenTablesCanBeCreated();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(),
            newCreatedTable(Collections.singletonList(new PlannedColumn("photo", null)), List.of()));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': Column 'photo' needs a type that an app can use, one of " +
                "[STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, LINK, FILE]");
        assertThat(review.fileColumnNames()).isEmpty();
    }

    @Test
    void testReviewRefusesAFileColumnOfANewTableAsOwnerOrServerSetColumn() {
        whenTablesCanBeCreated();

        List<PlannedColumn> newColumns = List.of(
            new PlannedColumn("item", ColumnType.STRING), new PlannedColumn("photo", ColumnType.FILE));
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE);

        ByteChefAppPlanReviewDTO ownerReview = review(
            ByteChefAppCurrentPlan.empty(),
            new PlannedTable(
                "requests", null, "requests", newColumns, null, operations, "photo", List.of("item"), null));
        ByteChefAppPlanReviewDTO serverSetReview = review(
            ByteChefAppCurrentPlan.empty(),
            new PlannedTable(
                "requests", null, "requests", newColumns, null, operations, null, List.of("item"),
                Map.of("photo", new AppServerSetValue(AppServerSetValueType.CONSTANT, "x"))));

        assertThat(ownerReview.problems()).singleElement()
            .asString()
            .contains("'photo' of type FILE cannot hold a user id");
        assertThat(serverSetReview.problems()).singleElement()
            .asString()
            .contains("'photo' of type FILE cannot hold the server-set value");
    }

    @ParameterizedTest
    @CsvSource({
        "photo, item", "PHOTO, item", "photo, photo", "Photo, PHOTO"
    })
    void testReviewNamesTheFileColumnsOfAnExistingTable(String column, String writableColumn) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", column), List.of(writableColumn)));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo")));
    }

    @Test
    void testReviewNamesFileColumnsInTheOrderOfTheTable() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("scan", "photo", "item"), List.of("item")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo", "scan")));
    }

    @Test
    void testReviewNamesNoFileColumnThatThePlanLeavesOut() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item"), List.of("item")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEmpty();
    }

    @Test
    void testReviewNamesNoFileColumnsOfAHiddenTable() {
        whenDataTablesHaveFileColumns();

        TableNeed hiddenTableNeed = new TableNeed(
            "archive", Map.of("photo", ColumnType.FILE), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());

        ByteChefAppCurrentPlan currentPlan = new ByteChefAppCurrentPlan(
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(), List.of()),
            new AppNeeds(Map.of(), Map.of("archive", hiddenTableNeed), Map.of(), Map.of()),
            Map.of("archive", hiddenTableNeed), Map.of(), Map.of(), Set.of(), Set.of(), Map.of());

        ByteChefAppPlanReviewDTO review = review(
            currentPlan, newPhotoTable("requests", DATA_TABLE_ID, List.of("item"), List.of("item")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEmpty();
    }

    @Test
    void testReviewNamesNoColumnsOfATableOfAnotherWorkspace() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, Environment.DEVELOPMENT.ordinal())).thenReturn(
            Optional.of(
                new DataTableInfo(
                    DATA_TABLE_ID, "salaries", WORKSPACE_ID + 1, null,
                    List.of(new ColumnSpec("contract", ColumnType.FILE), new ColumnSpec("wage", ColumnType.NUMBER)),
                    Instant.EPOCH)));

        for (List<String> columns : List.of(List.<String>of(), List.of("contract"), List.of("phone"))) {
            ByteChefAppPlanReviewDTO review = review(
                ByteChefAppCurrentPlan.empty(), newPhotoTable("requests", DATA_TABLE_ID, columns, columns));

            assertThat(review.problems()).containsExactly(
                "Data table 'requests': Data table 5 was not found in the workspace and environment of the app " +
                    "instance");
            assertThat(review.fileColumnNames()).isEmpty();
            assertThat(review.tableNames()).isEmpty();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "photo", "PHOTO"
    })
    void testChangesNameNoFileColumnTheAppHas(String column) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item", "photo")),
            newPhotoTable(
                "requests", DATA_TABLE_ID, List.of("item", column, "note"), List.of("item", column, "note")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).containsExactly(
            "Data table 'requests': the app can now also read 'note' of all people",
            "Data table 'requests': the app can now also write 'note'");
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo")));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "null, ' of all people', ' in the rows of all people'",
        "note, ', each person only in their own rows', ', each person only in their own rows'"
    })
    void testChangesNameAFileColumnThatIsNewToTheApp(
        @Nullable String ownerColumn, String readRowsText, String writeRowsText) {

        whenDataTablesHaveFileColumns();

        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.READ, AppDataTableOperation.UPDATE);

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(
                ColumnType.FILE, List.of("item"), operations, ownerColumn, List.of("item", "photo", "note")),
            newPhotoTable(
                List.of("item", "photo", "scan", "note"), operations, ownerColumn, List.of("item", "Scan")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).containsExactly(
            "Data table 'requests': the app can now also open the files in 'scan'" + readRowsText,
            "Data table 'requests': people can now also add files to 'Scan'" + writeRowsText);
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo", "scan")));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "null, CREATE, ''", "null, UPDATE, ' in the rows of all people'",
        "note, UPDATE, ', each person only in their own rows'"
    })
    void testChangesNameAFileColumnThatBecomesWritable(
        @Nullable String ownerColumn, AppDataTableOperation operation, String rowsText) {

        whenDataTablesHaveFileColumns();

        List<String> columns = List.of("item", "photo", "note");
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.READ, operation);

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item"), operations, ownerColumn, columns),
            newPhotoTable(columns, operations, ownerColumn, List.of("item", "photo")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).containsExactly(
            "Data table 'requests': people can now also add files to 'photo'" + rowsText);
    }

    @Test
    void testChangesNameTheFileColumnsThatNewOperationsOpen() {
        whenDataTablesHaveFileColumns();

        List<String> columns = List.of("item", "photo");
        List<String> writableColumns = List.of("photo");

        ByteChefAppPlanReviewDTO readReview = review(
            newCurrentPlan(
                ColumnType.FILE, writableColumns, Set.of(AppDataTableOperation.CREATE), null, columns),
            newPhotoTable(columns, READ_AND_CREATE, null, writableColumns));
        ByteChefAppPlanReviewDTO createReview = review(
            newCurrentPlan(ColumnType.FILE, writableColumns, Set.of(AppDataTableOperation.READ), null, columns),
            newPhotoTable(columns, READ_AND_CREATE, null, writableColumns));

        assertThat(readReview.changes()).containsExactly(
            "Data table 'requests': the app can now also read the rows of all people",
            "Data table 'requests': the app can now also open the files in 'photo' of all people");
        assertThat(createReview.changes()).containsExactly(
            "Data table 'requests': the app can now also add rows",
            "Data table 'requests': people can now also add files to 'photo'");
    }

    @Test
    void testChangesNameAColumnThatBecameAFileColumn() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.STRING, List.of("item", "photo")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo"), List.of("item", "photo")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).containsExactly(
            "Data table 'requests': the column 'photo' is now of type File instead of Text",
            "Data table 'requests': the app can now also open the files in 'photo' of all people",
            "Data table 'requests': people can now also add files to 'photo'");
        assertThat(review.fileColumnNames()).isEqualTo(Map.of("requests", List.of("photo")));
    }

    @ParameterizedTest
    @CsvSource({
        "requests, 7", "others, 5"
    })
    void testReviewNamesTheFileColumnsOfAnotherTableOrKey(String key, long dataTableId) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item", "photo")),
            newPhotoTable(key, dataTableId, List.of("item", "photo", "scan"), List.of("item", "scan")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.fileColumnNames()).isEqualTo(Map.of(key, List.of("photo", "scan")));
    }

    @Test
    void testReviewRefusesAWritableFileColumnThatIsNotRead() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item"), List.of("photo")));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': the column 'photo' must also be listed in columns");
        assertThat(review.fileColumnNames()).isEmpty();
    }

    @Test
    void testReviewRefusesAFileColumnTheAppHasAsOwnerOrServerSetColumn() {
        whenDataTablesHaveFileColumns();

        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(ColumnType.FILE, List.of("item"));
        List<String> columns = List.of("item", "photo");
        Set<AppDataTableOperation> operations = Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE);

        PlannedTable ownerTable = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, columns, operations, "photo", List.of("item"), null);
        PlannedTable serverSetTable = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, columns, operations, null, List.of("item"),
            Map.of("photo", new AppServerSetValue(AppServerSetValueType.NOW, null)));

        ByteChefAppPlanReviewDTO ownerReview = review(currentPlan, ownerTable);
        ByteChefAppPlanReviewDTO serverSetReview = review(currentPlan, serverSetTable);

        assertThat(ownerReview.problems()).singleElement()
            .asString()
            .contains("'photo' of type FILE cannot hold a user id");
        assertThat(serverSetReview.problems()).singleElement()
            .asString()
            .contains("'photo' of type FILE cannot hold the server-set value");
    }

    @Test
    void testReviewOffersFileColumns() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(), newPhotoTable("requests", DATA_TABLE_ID, List.of(), List.of()));
        ByteChefAppPlanReviewDTO reviewOfAnUnknownColumn = review(
            ByteChefAppCurrentPlan.empty(),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "phone"), List.of()));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': list in columns what the app may read of the table 'equipment'. It has the " +
                "columns item, photo, scan, note");
        assertThat(reviewOfAnUnknownColumn.problems()).containsExactly(
            "Data table 'requests': the table 'equipment' has no column 'phone' in Development. It has the columns " +
                "item, photo, scan, note");
    }

    @Test
    void testReviewSaysThatATableHasNoColumns() {
        whenDataTablesHaveColumns();

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(), newPhotoTable("requests", DATA_TABLE_ID, List.of(), List.of()));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': list in columns what the app may read of the table 'equipment'. It has no " +
                "columns that the app can use");
    }

    @Test
    void testReviewRefusesAFileColumnOfALinkedTable() {
        whenDataTablesHaveFileColumns();
        when(dataTableService.fetchDataTableInfo(OTHER_DATA_TABLE_ID, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        OTHER_DATA_TABLE_ID, "loans", WORKSPACE_ID, null,
                        List.of(
                            new ColumnSpec("reason", ColumnType.STRING),
                            new ColumnSpec(
                                "device", ColumnType.LINK, new LinkSpec(DATA_TABLE_ID, LinkDeleteRule.BLOCK, null))),
                        Instant.EPOCH)));

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(), newLoansTable(List.of("item", "photo")));

        assertThat(review.problems()).containsExactly(
            "Data table 'loans': The link column 'device' lists 'photo', which is a file column. An app cannot show " +
                "files of a linked table");

        ByteChefAppPlanReviewDTO reviewOfAnUnknownColumn = review(
            ByteChefAppCurrentPlan.empty(), newLoansTable(List.of("item", "phone")));

        assertThat(reviewOfAnUnknownColumn.problems()).containsExactly(
            "Data table 'loans': the column 'device' links to the table 'equipment', which has no column 'phone' in " +
                "Development. It has the columns item, note");
    }

    private static PlannedTable newCreatedTable(List<PlannedColumn> newColumns, List<String> writableColumns) {
        return new PlannedTable(
            "requests", null, "requests", newColumns, null, READ_AND_CREATE, null, writableColumns, null);
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(ColumnType photoColumnType, List<String> writableColumns) {
        return newCurrentPlan(photoColumnType, writableColumns, READ_AND_CREATE, null, List.of("item", "photo"));
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(
        ColumnType photoColumnType, List<String> writableColumns, Set<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> columns) {

        PlannedTable table = newPhotoTable(columns, operations, ownerColumn, writableColumns);

        Map<String, ColumnType> columnTypes = new LinkedHashMap<>();

        for (String column : columns) {
            columnTypes.put(column, column.equals("photo") ? photoColumnType : ColumnType.STRING);
        }

        TableNeed tableNeed = new TableNeed(
            "equipment", columnTypes, operations, ownerColumn, writableColumns, Map.of());

        return new ByteChefAppCurrentPlan(
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of()),
            new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()), Map.of(), Map.of(), Map.of(),
            Set.of(),
            Set.of(), Map.of());
    }

    private static PlannedTable newLoansTable(List<String> linkedColumns) {
        return new PlannedTable(
            "loans", OTHER_DATA_TABLE_ID, null, null, List.of("reason", "device"), Set.of(AppDataTableOperation.READ),
            null, null, null, Map.of("device", new PlannedLink(DATA_TABLE_ID, linkedColumns, "item")));
    }

    private static PlannedTable newPhotoTable(
        String key, long dataTableId, List<String> columns, List<String> writableColumns) {

        return new PlannedTable(
            key, dataTableId, null, null, columns, READ_AND_CREATE, null, writableColumns, null);
    }

    private static PlannedTable newPhotoTable(
        List<String> columns, Set<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> writableColumns) {

        return new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, columns, operations, ownerColumn, writableColumns, null);
    }

    private static App newApp() {
        App app = new App();

        app.setId(7L);
        app.setName("Requests");
        app.setProjectId(PROJECT_ID);
        app.setWorkspaceId(WORKSPACE_ID);

        return app;
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(Project project, ByteChefAppPlanDTO plan) {
        AgentNeed agentNeed = new AgentNeed(UUID.fromString(project.getUuid()), AGENT_UUID, "Order helper");

        return new ByteChefAppCurrentPlan(
            plan, new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("helper", agentNeed)), Map.of(),
            Map.of(), Map.of(), Set.of(), Set.of(), Map.of());
    }

    private static ByteChefAppPlanDTO newPlan(List<PlannedAgent> agents) {
        return new ByteChefAppPlanDTO("Requests", null, null, null, null, null, agents);
    }

    private static ByteChefAppPlanDTO newPlan() {
        PlannedTable table = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, List.of("item"), Set.of(AppDataTableOperation.CREATE), null,
            List.of("item"), null);

        return new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of());
    }

    private ByteChefAppPlanReviewDTO review(ByteChefAppCurrentPlan currentPlan, PlannedTable table) {
        return byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, currentPlan,
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of()));
    }

    private Project whenProjectHasAnAgent() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName("Office");
        project.setUuid(UUID.randomUUID());
        project.setWorkspaceId(WORKSPACE_ID);

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            PROJECT_ID, project.getLastProjectVersion(), "workflow", UUID.fromString(AGENT_UUID),
            ProjectWorkflowType.AI_AGENT);

        when(appProjectAccess.isAgentVisible(project)).thenReturn(true);
        when(appProjectAccess.isProjectAccessible(project)).thenReturn(true);
        when(platformTransactionManager.getTransaction(any()))
            .thenAnswer(invocation -> new SimpleTransactionStatus());
        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectService.getProject(any(UUID.class))).thenReturn(project);
        when(projectWorkflowService.fetchProjectWorkflow(anyLong(), anyInt(), anyString()))
            .thenReturn(Optional.of(projectWorkflow));

        return project;
    }

    private void whenDataTablesHaveFileColumns() {
        whenDataTablesHaveColumns(
            new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE),
            new ColumnSpec("scan", ColumnType.FILE), new ColumnSpec("note", ColumnType.STRING));
    }

    private void whenDataTablesHaveColumns(ColumnSpec... columnSpecs) {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(anyLong(), anyLong())).thenAnswer(
            invocation -> Optional.of(
                new DataTableInfo(
                    invocation.<Long>getArgument(0), "equipment", WORKSPACE_ID, null,
                    List.of(columnSpecs), Instant.EPOCH)));
    }

    private void whenTablesCanBeCreated() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "DATA_TABLE_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTable(WORKSPACE_ID, "requests")).thenReturn(Optional.empty());
    }
}
