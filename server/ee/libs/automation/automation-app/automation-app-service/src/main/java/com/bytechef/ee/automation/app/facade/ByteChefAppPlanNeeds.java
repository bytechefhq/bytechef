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
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLinkTarget;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.facade.ByteChefAppPlanLinks.ResolvedLink;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.HashMap;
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
            .map(table -> toBuiltTable(table, dataTableIds))
            .toList();

        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), tables, plan.workflows(),
            plan.agents());
    }

    static TableNeed toTableNeed(
        PlannedTable table, DataTableInfo dataTableInfo, Map<String, ResolvedLink> resolvedLinks) {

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

        Map<String, LinkNeed> links = new LinkedHashMap<>();

        for (Map.Entry<String, ResolvedLink> entry : resolvedLinks.entrySet()) {
            ResolvedLink resolvedLink = entry.getValue();

            links.put(entry.getKey(), resolvedLink.need());
        }

        return new TableNeed(
            dataTableInfo.name(), columns, table.operations(), table.ownerColumn(), table.writableColumns(),
            table.serverSetValues(), links);
    }

    static TableNeed toTableNeed(
        PlannedTable table, DataTableInfo dataTableInfo, Map<String, ResolvedLink> resolvedLinks,
        ByteChefAppCurrentPlan currentPlan) {

        TableNeed tableNeed = toTableNeed(table, dataTableInfo, resolvedLinks);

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
            tableNeed.writableColumns(), tableNeed.serverSetValues(), tableNeed.links());

        TableNeed tableNeedWithAcceptedNames = withAcceptedLinkNames(
            changedTableNeed, acceptedTableNeed, currentPlan.getLinkedDataTableIds(table.key()), resolvedLinks);

        String acceptedHash = AppNeedRules.hash(acceptedTableNeed);

        if (Objects.equals(acceptedHash, AppNeedRules.hash(tableNeedWithAcceptedNames))) {
            return acceptedTableNeed;
        }

        return AppNeedRules.isWithin(tableNeedWithAcceptedNames, acceptedTableNeed)
            ? tableNeedWithAcceptedNames : changedTableNeed;
    }

    AgentNeed toAgentNeed(@Nullable Project appProject, PlannedAgent agent) {
        return new AgentNeed(
            fetchProjectUuid(appProject, agent.projectDeploymentId()), agent.workflowUuid(), null);
    }

    WorkflowNeed toWorkflowNeed(@Nullable Project appProject, PlannedWorkflow workflow) {
        return new WorkflowNeed(
            fetchProjectUuid(appProject, workflow.projectDeploymentId()), workflow.workflowUuid(), null, null);
    }

    @Nullable
    Project fetchDeployedProject(long projectDeploymentId) {
        Optional<Project> project = projectDeploymentService.fetchProjectDeployment(projectDeploymentId)
            .map(ProjectDeployment::getProjectId)
            .flatMap(projectService::fetchProject);

        return project.orElse(null);
    }

    private @Nullable UUID fetchProjectUuid(@Nullable Project appProject, @Nullable Long projectDeploymentId) {
        Project project = projectDeploymentId == null ? appProject : fetchDeployedProject(projectDeploymentId);

        return project == null ? null : UUID.fromString(project.getUuid());
    }

    private static Map<String, PlannedLink> toBuiltLinks(PlannedTable table, Map<String, Long> dataTableIds) {
        Map<String, Long> linkedDataTableIds = new HashMap<>();

        for (PlannedColumn column : table.newColumns()) {
            PlannedLinkTarget linkTarget = column.linkTo();

            if (linkTarget != null) {
                linkedDataTableIds.put(
                    AppDataTableBindingRules.toColumnKey(column.name()),
                    linkTarget.tableKey() == null
                        ? linkTarget.dataTableId() : dataTableIds.get(linkTarget.tableKey()));
            }
        }

        Map<String, PlannedLink> links = table.links();
        Map<String, PlannedLink> builtLinks = new LinkedHashMap<>();

        for (Map.Entry<String, PlannedLink> entry : links.entrySet()) {
            PlannedLink link = entry.getValue();

            builtLinks.put(
                entry.getKey(),
                new PlannedLink(
                    linkedDataTableIds.get(AppDataTableBindingRules.toColumnKey(entry.getKey())), link.columns(),
                    link.labelColumn()));
        }

        return builtLinks;
    }

    private static PlannedTable toBuiltTable(PlannedTable table, Map<String, Long> dataTableIds) {
        if (table.dataTableId() != null) {
            return table;
        }

        List<String> columns = table.newColumns()
            .stream()
            .map(PlannedColumn::name)
            .toList();

        return new PlannedTable(
            table.key(), dataTableIds.get(table.key()), null, null, columns, table.operations(), table.ownerColumn(),
            table.writableColumns(), table.serverSetValues(), toBuiltLinks(table, dataTableIds));
    }

    private static TableNeed withAcceptedLinkNames(
        TableNeed tableNeed, TableNeed acceptedTableNeed, Map<String, Long> linkedDataTableIds,
        Map<String, ResolvedLink> resolvedLinks) {

        Map<String, LinkNeed> links = tableNeed.links();
        Map<String, LinkNeed> acceptedLinks = acceptedTableNeed.links();
        Map<String, LinkNeed> linksWithAcceptedNames = new LinkedHashMap<>();

        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            String linkColumn = entry.getKey();
            LinkNeed link = entry.getValue();
            LinkNeed acceptedLink = acceptedLinks.get(linkColumn);
            Long linkedDataTableId = linkedDataTableIds.get(linkColumn);
            ResolvedLink resolvedLink = resolvedLinks.get(linkColumn);

            boolean nameKept = acceptedLink != null && linkedDataTableId != null &&
                linkedDataTableId.equals(resolvedLink.dataTableId()) && !resolvedLink.acceptedNameTaken();

            linksWithAcceptedNames.put(
                linkColumn,
                nameKept ? new LinkNeed(acceptedLink.tableName(), link.columns(), link.labelColumn()) : link);
        }

        return new TableNeed(
            tableNeed.tableName(), tableNeed.columns(), tableNeed.operations(), tableNeed.ownerColumn(),
            tableNeed.writableColumns(), tableNeed.serverSetValues(), linksWithAcceptedNames);
    }
}
