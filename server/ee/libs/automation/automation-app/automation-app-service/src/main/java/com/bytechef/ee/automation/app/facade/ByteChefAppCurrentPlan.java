/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedLink;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
record ByteChefAppCurrentPlan(
    ByteChefAppPlanDTO plan, AppNeeds acceptedNeeds, Map<String, TableNeed> hiddenTableNeeds,
    Map<String, WorkflowNeed> hiddenWorkflowNeeds, Map<String, AgentNeed> hiddenAgentNeeds,
    Set<String> pendingWorkflowKeys, Set<String> builtWorkflowKeys,
    Map<String, Map<String, Long>> linkedDataTableIds) {

    static ByteChefAppCurrentPlan empty() {
        return new ByteChefAppCurrentPlan(
            new ByteChefAppPlanDTO(null, null, null, null, null, null), AppNeeds.empty(), Map.of(), Map.of(),
            Map.of(), Set.of(), Set.of(), Map.of());
    }

    static ByteChefAppCurrentPlan of(
        App app, UUID projectUuid, ConfirmedNeeds confirmedNeeds, @Nullable AppBuilderPlan appBuilderPlan) {

        AppNeeds acceptedNeeds = getAcceptedNeeds(app);
        ByteChefAppPlanDTO storedPlan = appBuilderPlan == null
            ? new ByteChefAppPlanDTO(null, null, null, null, null, null) : readPlan(appBuilderPlan);

        Map<String, TableNeed> hiddenTableNeeds = new LinkedHashMap<>();
        Map<String, WorkflowNeed> hiddenWorkflowNeeds = new LinkedHashMap<>();
        Map<String, AgentNeed> hiddenAgentNeeds = new LinkedHashMap<>();
        Set<String> pendingWorkflowKeys = new LinkedHashSet<>(getPendingWorkflowKeys(app, appBuilderPlan));

        Map<String, Map<String, Long>> linkedDataTableIds = new LinkedHashMap<>();

        List<PlannedTable> tables = getTables(
            acceptedNeeds, confirmedNeeds, storedPlan, hiddenTableNeeds, linkedDataTableIds);
        List<PlannedWorkflow> workflows = getWorkflows(
            acceptedNeeds, projectUuid, confirmedNeeds, storedPlan, pendingWorkflowKeys, hiddenWorkflowNeeds);
        List<PlannedAgent> agents = getAgents(
            acceptedNeeds, projectUuid, confirmedNeeds, storedPlan, hiddenAgentNeeds);

        String description = app.getDescription();

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            app.getName(), StringUtils.isEmpty(description) ? null : description, app.getProjectId(),
            storedPlan.screens(), tables, workflows, agents);

        return new ByteChefAppCurrentPlan(
            plan, acceptedNeeds, hiddenTableNeeds, hiddenWorkflowNeeds, hiddenAgentNeeds,
            pendingWorkflowKeys, getBuiltWorkflowKeys(acceptedNeeds, projectUuid, appBuilderPlan, storedPlan),
            linkedDataTableIds);
    }

    static AppNeeds getAcceptedNeeds(App app) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        return acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds;
    }

    static List<String> getPendingWorkflowKeys(App app, @Nullable AppBuilderPlan appBuilderPlan) {
        if (appBuilderPlan == null) {
            return List.of();
        }

        AppNeeds acceptedNeeds = getAcceptedNeeds(app);
        ByteChefAppPlanDTO storedPlan = readPlan(appBuilderPlan);

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        return storedPlan.workflows()
            .stream()
            .filter(workflow -> workflow.workflowUuid() == null)
            .map(PlannedWorkflow::key)
            .filter(key -> !workflowNeeds.containsKey(key))
            .toList();
    }

    static ByteChefAppPlanDTO readPlan(AppBuilderPlan appBuilderPlan) {
        return JsonUtils.read(appBuilderPlan.getPlan(), ByteChefAppPlanDTO.class);
    }

    static ByteChefAppPlanDTO withWorkflowUuids(
        ByteChefAppPlanDTO plan, Collection<String> keys, AppNeeds acceptedNeeds) {

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();
        List<PlannedWorkflow> workflows = new ArrayList<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            if (isNewWithKeyOf(workflow, keys)) {
                WorkflowNeed workflowNeed = workflowNeeds.get(workflow.key());

                workflows.add(
                    new PlannedWorkflow(workflow.key(), workflow.purpose(), workflowNeed.workflowUuid(), null));
            } else {
                workflows.add(workflow);
            }
        }

        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), plan.tables(), workflows, plan.agents());
    }

    Optional<PlannedTable> fetchTable(@Nullable String key) {
        return plan.tables()
            .stream()
            .filter(table -> Objects.equals(table.key(), key))
            .findFirst();
    }

    @Nullable
    String getAcceptedLinkedTableName(@Nullable String key, String linkColumn) {
        Map<String, TableNeed> tableNeeds = acceptedNeeds.tables();

        TableNeed tableNeed = key == null ? null : tableNeeds.get(key);

        if (tableNeed == null) {
            return null;
        }

        Map<String, LinkNeed> links = tableNeed.links();

        LinkNeed link = links.get(linkColumn);

        return link == null ? null : link.tableName();
    }

    List<String> getKeptWorkflowKeys(ByteChefAppPlanDTO changedPlan) {
        return changedPlan.workflows()
            .stream()
            .filter(workflow -> isNewWithKeyOf(workflow, builtWorkflowKeys))
            .map(PlannedWorkflow::key)
            .distinct()
            .toList();
    }

    Map<String, Long> getLinkedDataTableIds(String key) {
        return linkedDataTableIds.getOrDefault(key, Map.of());
    }

    boolean hasNewWorkflows() {
        return !pendingWorkflowKeys.isEmpty() || !builtWorkflowKeys.isEmpty();
    }

    boolean isBuiltWorkflow(PlannedWorkflow workflow) {
        String key = workflow.key();

        if (key == null || !builtWorkflowKeys.contains(key)) {
            return false;
        }

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();

        WorkflowNeed workflowNeed = workflowNeeds.get(key);

        String workflowUuid = workflowNeed.workflowUuid();

        return workflowUuid.equalsIgnoreCase(workflow.workflowUuid());
    }

    boolean isUnchangedAgent(PlannedAgent agent) {
        return plan.agents()
            .stream()
            .anyMatch(
                currentAgent -> Objects.equals(currentAgent.key(), agent.key()) &&
                    Strings.CI.equals(currentAgent.workflowUuid(), agent.workflowUuid()) &&
                    Objects.equals(currentAgent.projectDeploymentId(), agent.projectDeploymentId()));
    }

    boolean isUnchangedWorkflow(PlannedWorkflow workflow) {
        return plan.workflows()
            .stream()
            .anyMatch(
                currentWorkflow -> Objects.equals(currentWorkflow.key(), workflow.key()) &&
                    Strings.CI.equals(currentWorkflow.workflowUuid(), workflow.workflowUuid()) &&
                    Objects.equals(currentWorkflow.projectDeploymentId(), workflow.projectDeploymentId()));
    }

    String sha256() {
        Map<String, Object> tables = new TreeMap<>();

        for (PlannedTable table : plan.tables()) {
            tables.put(
                table.key(),
                Arrays.asList(table.dataTableId(), AppNeedRules.hash(toTableNeed(table))));
        }

        Map<String, Object> workflows = new TreeMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            workflows.put(
                workflow.key(),
                Arrays.asList(workflow.purpose(), workflow.workflowUuid(), workflow.projectDeploymentId()));
        }

        Map<String, Object> agents = new TreeMap<>();

        for (PlannedAgent agent : plan.agents()) {
            agents.put(agent.key(), Arrays.asList(agent.workflowUuid(), agent.projectDeploymentId()));
        }

        Map<String, Object> canonicalPlan = new TreeMap<>();

        if (!agents.isEmpty()) {
            canonicalPlan.put("agents", agents);
        }

        canonicalPlan.put("description", plan.description());
        canonicalPlan.put("name", plan.name());
        canonicalPlan.put("projectId", plan.projectId());
        canonicalPlan.put("screens", plan.screens());
        canonicalPlan.put("tables", tables);
        canonicalPlan.put("workflows", workflows);

        String canonicalJson = JsonUtils.write(canonicalPlan);

        return AppHashes.toSha256(canonicalJson.getBytes(StandardCharsets.UTF_8));
    }

    ByteChefAppPlanDTO withBuiltWorkflows(ByteChefAppPlanDTO changedPlan) {
        return withWorkflowUuids(changedPlan, builtWorkflowKeys, acceptedNeeds);
    }

    private static List<PlannedAgent> getAgents(
        AppNeeds acceptedNeeds, UUID projectUuid, ConfirmedNeeds confirmedNeeds, ByteChefAppPlanDTO storedPlan,
        Map<String, AgentNeed> hiddenAgentNeeds) {

        Map<String, AgentNeed> agentNeeds = acceptedNeeds.agents();
        Map<String, List<Confirmed<AgentNeed>>> confirmedAgents = confirmedNeeds.agents();

        List<String> storedKeys = storedPlan.agents()
            .stream()
            .map(PlannedAgent::key)
            .toList();

        List<PlannedAgent> agents = new ArrayList<>();

        for (String key : getOrderedKeys(storedKeys, agentNeeds.keySet())) {
            AgentNeed agentNeed = agentNeeds.get(key);

            if (agentNeed == null) {
                continue;
            }

            Long projectDeploymentId = null;

            if (!Objects.equals(agentNeed.projectUuid(), projectUuid)) {
                Optional<Confirmed<AgentNeed>> confirmedAgent = AppNeedRules.match(
                    agentNeed, confirmedAgents.getOrDefault(key, List.of()), projectUuid);

                if (confirmedAgent.isEmpty()) {
                    hiddenAgentNeeds.put(key, agentNeed);

                    continue;
                }

                Confirmed<AgentNeed> confirmed = confirmedAgent.get();

                projectDeploymentId = confirmed.fillingId();
            }

            agents.add(new PlannedAgent(key, agentNeed.workflowUuid(), projectDeploymentId));
        }

        return agents;
    }

    private static Set<String> getBuiltWorkflowKeys(
        AppNeeds acceptedNeeds, UUID projectUuid, @Nullable AppBuilderPlan appBuilderPlan,
        ByteChefAppPlanDTO storedPlan) {

        if (appBuilderPlan == null) {
            return Set.of();
        }

        List<String> knownWorkflowUuids = appBuilderPlan.getKnownWorkflowUuids();
        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();
        Set<String> keys = new HashSet<>();

        for (PlannedWorkflow workflow : storedPlan.workflows()) {
            WorkflowNeed workflowNeed = workflowNeeds.get(workflow.key());

            if (workflowNeed == null || !Objects.equals(workflowNeed.projectUuid(), projectUuid)) {
                continue;
            }

            String workflowUuid = workflowNeed.workflowUuid();

            if (isNew(workflow) ||
                (workflowUuid.equalsIgnoreCase(workflow.workflowUuid()) &&
                    !knownWorkflowUuids.contains(workflowUuid))) {

                keys.add(workflow.key());
            }
        }

        return keys;
    }

    private static List<String> getColumns(Map<String, ColumnType> neededColumns, List<String> storedColumns) {
        Map<String, String> columns = new LinkedHashMap<>();

        for (String column : new TreeSet<>(neededColumns.keySet())) {
            columns.put(AppDataTableBindingRules.toColumnKey(column), column);
        }

        List<String> orderedColumns = new ArrayList<>();

        for (String storedColumn : storedColumns) {
            String column = columns.remove(AppDataTableBindingRules.toColumnKey(storedColumn));

            if (column != null) {
                orderedColumns.add(column);
            }
        }

        orderedColumns.addAll(columns.values());

        return orderedColumns;
    }

    private static Map<String, PlannedLink> getLinks(
        TableNeed tableNeed, @Nullable PlannedTable storedTable, Map<String, Long> linkedDataTableIds) {

        Map<String, LinkNeed> neededLinks = tableNeed.links();
        Map<String, PlannedLink> storedLinks = storedTable == null ? Map.of() : storedTable.links();
        Map<String, PlannedLink> links = new TreeMap<>();

        for (Map.Entry<String, LinkNeed> entry : neededLinks.entrySet()) {
            LinkNeed link = entry.getValue();
            PlannedLink storedLink = storedLinks.get(entry.getKey());

            Long storedDataTableId = storedLink == null ? null : storedLink.dataTableId();

            links.put(
                entry.getKey(),
                new PlannedLink(
                    linkedDataTableIds.getOrDefault(entry.getKey(), storedDataTableId),
                    getColumns(link.columns(), storedLink == null ? List.of() : storedLink.columns()),
                    link.labelColumn()));
        }

        return links;
    }

    private static Set<String> getOrderedKeys(Collection<String> storedKeys, Collection<String> neededKeys) {
        Set<String> keys = new LinkedHashSet<>(storedKeys);

        keys.addAll(new TreeSet<>(neededKeys));

        return keys;
    }

    private static List<PlannedTable> getTables(
        AppNeeds acceptedNeeds, ConfirmedNeeds confirmedNeeds, ByteChefAppPlanDTO storedPlan,
        Map<String, TableNeed> hiddenTableNeeds, Map<String, Map<String, Long>> linkedDataTableIds) {

        Map<String, TableNeed> tableNeeds = acceptedNeeds.tables();
        Map<String, List<Confirmed<TableNeed>>> confirmedTables = confirmedNeeds.tables();
        Map<String, PlannedTable> storedTables = new LinkedHashMap<>();

        for (PlannedTable storedTable : storedPlan.tables()) {
            storedTables.put(storedTable.key(), storedTable);
        }

        List<PlannedTable> tables = new ArrayList<>();

        for (String key : getOrderedKeys(storedTables.keySet(), tableNeeds.keySet())) {
            TableNeed tableNeed = tableNeeds.get(key);

            if (tableNeed == null) {
                continue;
            }

            Optional<Confirmed<TableNeed>> confirmedTable = AppNeedRules.match(
                tableNeed, confirmedTables.getOrDefault(key, List.of()));

            if (confirmedTable.isEmpty()) {
                hiddenTableNeeds.put(key, tableNeed);

                continue;
            }

            Confirmed<TableNeed> confirmed = confirmedTable.get();

            PlannedTable storedTable = storedTables.get(key);

            linkedDataTableIds.put(key, confirmed.linkedDataTableIds());
            tables.add(
                new PlannedTable(
                    key, confirmed.fillingId(), null, null,
                    getColumns(tableNeed.columns(), storedTable == null ? List.of() : storedTable.columns()),
                    tableNeed.operations(), tableNeed.ownerColumn(), tableNeed.writableColumns(),
                    tableNeed.serverSetValues(), getLinks(tableNeed, storedTable, confirmed.linkedDataTableIds())));
        }

        return tables;
    }

    private static List<PlannedWorkflow> getWorkflows(
        AppNeeds acceptedNeeds, UUID projectUuid, ConfirmedNeeds confirmedNeeds, ByteChefAppPlanDTO storedPlan,
        Set<String> pendingWorkflowKeys, Map<String, WorkflowNeed> hiddenWorkflowNeeds) {

        Map<String, WorkflowNeed> workflowNeeds = acceptedNeeds.workflows();
        Map<String, List<Confirmed<WorkflowNeed>>> confirmedWorkflows = confirmedNeeds.workflows();
        Map<String, PlannedWorkflow> storedWorkflows = new HashMap<>();
        List<String> storedKeys = new ArrayList<>();

        for (PlannedWorkflow storedWorkflow : storedPlan.workflows()) {
            storedWorkflows.put(storedWorkflow.key(), storedWorkflow);
            storedKeys.add(storedWorkflow.key());
        }

        List<PlannedWorkflow> workflows = new ArrayList<>();

        for (String key : getOrderedKeys(storedKeys, workflowNeeds.keySet())) {
            PlannedWorkflow storedWorkflow = storedWorkflows.get(key);

            if (pendingWorkflowKeys.contains(key)) {
                workflows.add(storedWorkflow);

                continue;
            }

            WorkflowNeed workflowNeed = workflowNeeds.get(key);

            if (workflowNeed == null) {
                continue;
            }

            Long projectDeploymentId = null;

            if (!Objects.equals(workflowNeed.projectUuid(), projectUuid)) {
                Optional<Confirmed<WorkflowNeed>> confirmedWorkflow = AppNeedRules.match(
                    workflowNeed, confirmedWorkflows.getOrDefault(key, List.of()), projectUuid);

                if (confirmedWorkflow.isEmpty()) {
                    hiddenWorkflowNeeds.put(key, workflowNeed);

                    continue;
                }

                Confirmed<WorkflowNeed> confirmed = confirmedWorkflow.get();

                projectDeploymentId = confirmed.fillingId();
            }

            workflows.add(
                new PlannedWorkflow(
                    key, getPurpose(storedWorkflow, workflowNeed), workflowNeed.workflowUuid(), projectDeploymentId));
        }

        return workflows;
    }

    private static @Nullable String getPurpose(@Nullable PlannedWorkflow storedWorkflow, WorkflowNeed workflowNeed) {
        if (storedWorkflow == null) {
            return null;
        }

        String workflowUuid = workflowNeed.workflowUuid();

        return isNew(storedWorkflow) || workflowUuid.equalsIgnoreCase(storedWorkflow.workflowUuid())
            ? storedWorkflow.purpose() : null;
    }

    private static TableNeed toTableNeed(PlannedTable table) {
        Map<String, ColumnType> columns = new HashMap<>();

        for (String column : table.columns()) {
            columns.put(column, ColumnType.STRING);
        }

        Map<String, LinkNeed> links = new HashMap<>();
        Map<String, PlannedLink> plannedLinks = table.links();

        for (Map.Entry<String, PlannedLink> entry : plannedLinks.entrySet()) {
            PlannedLink plannedLink = entry.getValue();
            Map<String, ColumnType> linkedColumns = new HashMap<>();

            for (String linkedColumn : plannedLink.columns()) {
                linkedColumns.put(linkedColumn, ColumnType.STRING);
            }

            links.put(entry.getKey(), new LinkNeed("", linkedColumns, plannedLink.labelColumn()));
        }

        return new TableNeed(
            table.key(), columns, table.operations(), table.ownerColumn(), table.writableColumns(),
            table.serverSetValues(), links);
    }

    private static boolean isNew(PlannedWorkflow workflow) {
        return workflow.workflowUuid() == null && workflow.projectDeploymentId() == null;
    }

    private static boolean isNewWithKeyOf(@Nullable PlannedWorkflow workflow, Collection<String> keys) {
        return workflow != null && isNew(workflow) && workflow.key() != null && keys.contains(workflow.key());
    }
}
