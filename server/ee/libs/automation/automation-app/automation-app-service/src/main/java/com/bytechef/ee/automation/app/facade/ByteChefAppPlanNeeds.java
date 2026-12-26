/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppPlanNeeds {

    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;

    ByteChefAppPlanNeeds(ProjectDeploymentService projectDeploymentService, ProjectService projectService) {
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
    }

    static ByteChefAppPlanDTO toBuiltPlan(ByteChefAppPlanDTO plan, Map<String, Long> dataTableIds) {
        List<PlannedTable> tables = plan.tables()
            .stream()
            .map(table -> toBuiltTable(table, dataTableIds.get(table.key())))
            .toList();

        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), tables, plan.workflows());
    }

    static TableNeed toTableNeed(PlannedTable table, DataTableInfo dataTableInfo) {
        Set<String> plannedColumnKeys = new HashSet<>();

        for (String column : table.columns()) {
            plannedColumnKeys.add(AppDataTableBindingRules.toColumnKey(column));
        }

        Map<String, ColumnType> columns = new LinkedHashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            String columnName = columnSpec.name();

            if (table.dataTableId() == null ||
                plannedColumnKeys.contains(AppDataTableBindingRules.toColumnKey(columnName))) {

                columns.put(columnName, columnSpec.type());
            }
        }

        return new TableNeed(
            dataTableInfo.name(), columns, table.operations(), table.ownerColumn(), table.writableColumns(),
            table.serverSetValues());
    }

    static TableNeed toTableNeed(PlannedTable table, DataTableInfo dataTableInfo, ByteChefAppCurrentPlan currentPlan) {
        TableNeed tableNeed = toTableNeed(table, dataTableInfo);

        Optional<PlannedTable> currentTable = currentPlan.fetchTable(table.key())
            .filter(plannedTable -> Objects.equals(plannedTable.dataTableId(), table.dataTableId()));

        if (currentTable.isEmpty()) {
            return tableNeed;
        }

        AppNeeds acceptedNeeds = currentPlan.acceptedNeeds();

        Map<String, TableNeed> acceptedTableNeeds = acceptedNeeds.tables();

        TableNeed acceptedTableNeed = acceptedTableNeeds.get(table.key());

        TableNeed changedTableNeed = new TableNeed(
            acceptedTableNeed.tableName(), tableNeed.columns(), tableNeed.operations(), tableNeed.ownerColumn(),
            tableNeed.writableColumns(), tableNeed.serverSetValues());

        String acceptedHash = AppNeedRules.hash(acceptedTableNeed);

        return Objects.equals(acceptedHash, AppNeedRules.hash(changedTableNeed)) ? acceptedTableNeed : changedTableNeed;
    }

    WorkflowNeed toWorkflowNeed(@Nullable Project appProject, PlannedWorkflow workflow) {
        Long projectDeploymentId = workflow.projectDeploymentId();

        Project project = projectDeploymentId == null ? appProject : fetchDeployedProject(projectDeploymentId);

        UUID projectUuid = project == null ? null : UUID.fromString(project.getUuid());

        return new WorkflowNeed(projectUuid, workflow.workflowUuid(), null, null);
    }

    @Nullable
    Project fetchDeployedProject(long projectDeploymentId) {
        Optional<Project> project = projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .map(ProjectDeployment::getProjectId)
            .flatMap(projectService::fetchProject);

        return project.orElse(null);
    }

    private static PlannedTable toBuiltTable(PlannedTable table, long dataTableId) {
        if (table.dataTableId() != null) {
            return table;
        }

        List<String> columns = table.newColumns()
            .stream()
            .map(PlannedColumn::name)
            .toList();

        return new PlannedTable(
            table.key(), dataTableId, null, null, columns, table.operations(), table.ownerColumn(),
            table.writableColumns(), table.serverSetValues());
    }
}
