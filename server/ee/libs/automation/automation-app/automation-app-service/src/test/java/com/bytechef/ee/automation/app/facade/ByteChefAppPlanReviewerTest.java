/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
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
@ExtendWith(MockitoExtension.class)
class ByteChefAppPlanReviewerTest {

    private static final long DATA_TABLE_ID = 5L;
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

        assertThat(review.problems()).containsExactly(
            "Data table 'requests': Column 'photo' holds files, which an app that ByteChef runs cannot show yet. " +
                "Leave it out");
    }

    private static ByteChefAppPlanDTO newPlan() {
        PlannedTable table = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, List.of("item"), Set.of(AppDataTableOperation.CREATE), null,
            List.of("item"), null);

        return new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of());
    }
}
