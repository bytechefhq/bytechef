/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class ByteChefAppPlanReviewerTest {

    private static final long DATA_TABLE_ID = 5L;
    private static final String FILE_COLUMN_PROBLEM =
        "Data table 'requests': Column 'photo' holds files, which a plan cannot add. Leave it out; a person can add " +
            "it in the app's needs";
    private static final long OTHER_DATA_TABLE_ID = 7L;
    private static final long PROJECT_ID = 6L;
    private static final long WORKSPACE_ID = 1L;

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
    private ProjectOwnershipService projectOwnershipService;

    @Mock
    private ProjectService projectService;

    @BeforeEach
    void beforeEach() {
        byteChefAppPlanReviewer = new ByteChefAppPlanReviewer(
            mock(AppCallableWorkflowResolver.class), mock(AppNeedFillings.class), appProjectAccess,
            appService, mock(CallableWorkflowChecker.class), dataTableServiceProvider,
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
    void testReviewRefusesAFileColumn() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "DATA_TABLE_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);

        PlannedTable table = new PlannedTable(
            "requests", null, "requests", List.of(new PlannedColumn("photo", ColumnType.FILE)), null,
            Set.of(AppDataTableOperation.READ), null, null, null);

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(),
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of()));

        assertThat(review.problems()).anySatisfy(
            problem -> assertThat(problem).contains(
                "Column 'photo' needs a type that an app can use, one of " +
                    "[STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, LINK]"));
    }

    @ParameterizedTest
    @CsvSource({
        "photo, item", "PHOTO, item", "item, photo"
    })
    void testReviewRefusesAnExistingFileColumn(String column, String writableColumn) {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "PROJECT_CREATE")).thenReturn(true);
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, "equipment", WORKSPACE_ID, null,
                        List.of(new ColumnSpec("item", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE)),
                        Instant.EPOCH)));

        PlannedTable table = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, List.of(column), Set.of(AppDataTableOperation.CREATE), null,
            List.of(writableColumn), null);

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(
            WORKSPACE_ID, null, ByteChefAppCurrentPlan.empty(),
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of()));

        assertThat(review.problems()).containsExactly(FILE_COLUMN_PROBLEM);
    }

    @ParameterizedTest
    @CsvSource({
        "photo, false, false", "PHOTO, false, false", "photo, true, true", "photo, true, false"
    })
    void testReviewKeepsAFileColumnTheAppHas(String column, boolean writableBefore, boolean writable) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, writableBefore ? List.of("item", "photo") : List.of("item")),
            newPhotoTable(
                "requests", DATA_TABLE_ID, List.of("item", column, "note"),
                writable ? List.of("item", column) : List.of("item")));

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).anySatisfy(change -> assertThat(change).contains("'note'"));
        assertThat(review.changes()).noneSatisfy(
            change -> assertThat(change).contains("can now also read 'photo'"));
    }

    @ParameterizedTest
    @CsvSource({
        "photo", "PHOTO"
    })
    void testReviewRefusesToMakeAFileColumnWritable(String writableColumn) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo"), List.of("item", writableColumn)));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': Column 'photo' holds files, and a plan cannot make it writable. Keep it in " +
                "columns and take it out of writableColumns; a person can change it in the app's needs");

        ByteChefAppPlanReviewDTO followingReview = review(
            newCurrentPlan(ColumnType.FILE, List.of("item")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo"), List.of("item")));

        assertThat(followingReview.problems()).isEmpty();
    }

    @Test
    void testReviewRefusesANewFileColumnNextToOneTheAppHas() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo", "scan"), List.of("item")));

        assertThat(review.problems()).containsExactly(FILE_COLUMN_PROBLEM.replace("photo", "scan"));
    }

    @ParameterizedTest
    @CsvSource({
        "requests, 7", "others, 5"
    })
    void testReviewRefusesTheFileColumnOfAnotherTableOrKey(String key, long dataTableId) {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.FILE, List.of("item", "photo")),
            newPhotoTable(key, dataTableId, List.of("item", "photo"), List.of("item")));

        assertThat(review.problems()).containsExactly(FILE_COLUMN_PROBLEM.replace("requests", key));
    }

    @Test
    void testReviewRefusesAColumnThatBecameAFileColumn() {
        whenDataTablesHaveFileColumns();

        ByteChefAppPlanReviewDTO review = review(
            newCurrentPlan(ColumnType.STRING, List.of("item")),
            newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo"), List.of("item")));

        assertThat(review.problems()).containsExactly(FILE_COLUMN_PROBLEM);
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
    void testReviewOffersOnlyTheFileColumnsTheAppHas() {
        whenDataTablesHaveFileColumns();

        PlannedTable tableWithoutColumns = newPhotoTable("requests", DATA_TABLE_ID, List.of(), List.of());
        PlannedTable tableWithAnUnknownColumn = newPhotoTable(
            "requests", DATA_TABLE_ID, List.of("item", "phone"), List.of());

        ByteChefAppCurrentPlan currentPlan = newCurrentPlan(ColumnType.FILE, List.of("item"));

        String missingColumnsProblem =
            "Data table 'requests': list in columns what the app may read of the table 'equipment'. ";
        String unknownColumnProblem = "Data table 'requests': the table 'equipment' has no column 'phone'. ";

        assertThat(review(ByteChefAppCurrentPlan.empty(), tableWithoutColumns).problems())
            .containsExactly(missingColumnsProblem + "It has the columns item, note");
        assertThat(review(ByteChefAppCurrentPlan.empty(), tableWithAnUnknownColumn).problems())
            .containsExactly(unknownColumnProblem + "It has the columns item, note");
        assertThat(review(currentPlan, tableWithoutColumns).problems())
            .containsExactly(missingColumnsProblem + "It has the columns item, photo, note");
        assertThat(review(currentPlan, tableWithAnUnknownColumn).problems())
            .containsExactly(unknownColumnProblem + "It has the columns item, photo, note");
    }

    @Test
    void testReviewSaysThatATableHasOnlyFileColumns() {
        whenDataTablesHaveColumns(new ColumnSpec("photo", ColumnType.FILE), new ColumnSpec("scan", ColumnType.FILE));

        ByteChefAppPlanReviewDTO review = review(
            ByteChefAppCurrentPlan.empty(), newPhotoTable("requests", DATA_TABLE_ID, List.of(), List.of()));
        ByteChefAppPlanReviewDTO reviewOfAnUnknownColumn = review(
            ByteChefAppCurrentPlan.empty(), newPhotoTable("requests", DATA_TABLE_ID, List.of("phone"), List.of()));

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': list in columns what the app may read of the table 'equipment'. It has no columns "
                +
                "that the app can use");
        assertThat(reviewOfAnUnknownColumn.problems()).containsExactly(
            "Data table 'requests': the table 'equipment' has no column 'phone'. It has no columns that the app can use");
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
            "Data table 'loans': the column 'device' links to the table 'equipment', which has no column 'phone'. It " +
                "has the columns item, note");
    }

    private static ByteChefAppCurrentPlan newCurrentPlan(ColumnType photoColumnType, List<String> writableColumns) {
        PlannedTable table = newPhotoTable("requests", DATA_TABLE_ID, List.of("item", "photo"), writableColumns);

        TableNeed tableNeed = new TableNeed(
            "equipment", Map.of("item", ColumnType.STRING, "photo", photoColumnType), table.operations(), null,
            writableColumns, Map.of());

        return new ByteChefAppCurrentPlan(
            new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of()),
            new AppNeeds(Map.of(), Map.of("requests", tableNeed), Map.of(), Map.of()), Map.of(), Map.of(), Set.of(),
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
            key, dataTableId, null, null, columns, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE),
            null, writableColumns, null);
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
}
