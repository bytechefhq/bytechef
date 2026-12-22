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
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
    private static final long WORKSPACE_ID = 1L;

    private ByteChefAppPlanReviewer byteChefAppPlanReviewer;

    @Mock
    private DataTableService dataTableService;

    @Mock
    private ObjectProvider<DataTableService> dataTableServiceProvider;

    @Mock
    private ObjectProvider<DataTableWebhookService> dataTableWebhookServiceProvider;

    @Mock
    private ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider;

    @BeforeEach
    void beforeEach() {
        byteChefAppPlanReviewer = new ByteChefAppPlanReviewer(
            mock(AppCallableWorkflowResolver.class), mock(AppNeedFillings.class), mock(AppProjectAccess.class),
            mock(AppService.class), mock(CallableWorkflowChecker.class), dataTableServiceProvider,
            dataTableWebhookServiceProvider, projectCodeWorkflowInfoSupplierProvider,
            mock(ProjectDeploymentService.class), mock(ProjectOwnershipService.class), mock(ProjectService.class),
            mock(ProjectWorkflowService.class), mock(WorkflowService.class));
    }

    @Test
    void testReviewReportsThatDataTablesAreTurnedOff() {
        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(WORKSPACE_ID, null, newPlan());

        assertThat(review.problems())
            .containsExactly("Data table 'requests': data tables are turned off on this server");
    }

    @Test
    void testReviewListsNoTriggeredWorkflowsWithoutWebhooks() {
        when(dataTableServiceProvider.getIfAvailable()).thenReturn(dataTableService);
        when(dataTableService.fetchDataTableInfo(DATA_TABLE_ID, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(
                Optional.of(
                    new DataTableInfo(
                        DATA_TABLE_ID, "equipment", WORKSPACE_ID, null,
                        List.of(new ColumnSpec("item", ColumnType.STRING)), Instant.EPOCH)));

        ByteChefAppPlanReviewDTO review = byteChefAppPlanReviewer.review(WORKSPACE_ID, null, newPlan());

        assertThat(review.problems()).isEmpty();
        assertThat(review.tableNames()).isEqualTo(Map.of("requests", "equipment"));
        assertThat(review.triggeredWorkflowNames()).isEmpty();
    }

    private static ByteChefAppPlanDTO newPlan() {
        PlannedTable table = new PlannedTable(
            "requests", DATA_TABLE_ID, null, null, List.of("item"), Set.of(AppDataTableOperation.CREATE), null,
            List.of("item"), null);

        return new ByteChefAppPlanDTO("Requests", null, null, List.of(), List.of(table), List.of());
    }
}
