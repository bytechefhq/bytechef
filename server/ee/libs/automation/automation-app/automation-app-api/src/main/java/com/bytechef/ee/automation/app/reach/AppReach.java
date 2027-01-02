/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.reach;

import com.bytechef.ee.automation.app.domain.AppOperationType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppReach {

    private final Map<String, List<AgentReach>> agents;
    private final Map<String, List<ApiCollectionReach>> apiCollections;
    private final Map<String, List<ConnectionReach>> connections;
    private final Map<String, List<TableReach>> tables;
    private final Map<String, List<WorkflowReach>> workflows;

    public AppReach(
        List<ApiCollectionReach> apiCollections, List<ConnectionReach> connections, List<TableReach> tables,
        List<WorkflowReach> workflows) {

        this(apiCollections, connections, tables, workflows, List.of());
    }

    public AppReach(
        List<ApiCollectionReach> apiCollections, List<ConnectionReach> connections, List<TableReach> tables,
        List<WorkflowReach> workflows, List<AgentReach> agents) {

        this.agents = groupByKey(agents, AgentReach::key);
        this.apiCollections = groupByKey(apiCollections, ApiCollectionReach::key);
        this.connections = groupByKey(connections, ConnectionReach::key);
        this.tables = groupByKey(tables, TableReach::key);
        this.workflows = groupByKey(workflows, WorkflowReach::key);
    }

    public static AppReach empty() {
        return new AppReach(List.of(), List.of(), List.of(), List.of());
    }

    public Optional<AgentReach> findAgent(String key) {
        return findFirst(agents, key);
    }

    public Optional<ApiCollectionReach> findApiCollection(String key) {
        return findFirst(apiCollections, key);
    }

    public Optional<ConnectionReach> findConnection(String key) {
        return findFirst(connections, key);
    }

    public Optional<TableReach> findTable(String key) {
        return findFirst(tables, key);
    }

    public Optional<WorkflowReach> findWorkflow(String key) {
        return findFirst(workflows, key);
    }

    public List<AgentReach> getAgents() {
        return flatten(agents);
    }

    public List<AgentReach> getAgents(String key) {
        return agents.getOrDefault(key, List.of());
    }

    public List<ApiCollectionReach> getApiCollections() {
        return flatten(apiCollections);
    }

    public List<ConnectionReach> getConnections() {
        return flatten(connections);
    }

    public List<ConnectionReach> getConnections(String key) {
        return connections.getOrDefault(key, List.of());
    }

    public List<TableReach> getTables() {
        return flatten(tables);
    }

    public List<TableReach> getTables(String key) {
        return tables.getOrDefault(key, List.of());
    }

    public List<WorkflowReach> getWorkflows() {
        return flatten(workflows);
    }

    public List<WorkflowReach> getWorkflows(String key) {
        return workflows.getOrDefault(key, List.of());
    }

    private static <T> Optional<T> findFirst(Map<String, List<T>> reaches, String key) {
        List<T> reachesOfKey = reaches.getOrDefault(key, List.of());

        return reachesOfKey.isEmpty() ? Optional.empty() : Optional.of(reachesOfKey.getFirst());
    }

    private static <T> List<T> flatten(Map<String, List<T>> reaches) {
        List<T> flattenedReaches = new ArrayList<>();

        for (List<T> reachesOfKey : reaches.values()) {
            flattenedReaches.addAll(reachesOfKey);
        }

        return List.copyOf(flattenedReaches);
    }

    private static <T> Map<String, List<T>> groupByKey(Collection<T> reaches, Function<T, String> keyFunction) {
        Map<String, List<T>> reachesByKey = new TreeMap<>();

        for (T reach : reaches) {
            List<T> reachesOfKey = reachesByKey.computeIfAbsent(keyFunction.apply(reach), key -> new ArrayList<>());

            if (!reachesOfKey.contains(reach)) {
                reachesOfKey.add(reach);
            }
        }

        reachesByKey.replaceAll((key, reachesOfKey) -> List.copyOf(reachesOfKey));

        return reachesByKey;
    }

    public record AgentReach(long id, String key, AgentNeed need, @Nullable Long projectDeploymentId) {
    }

    public record ApiCollectionReach(long id, String key, ApiCollectionNeed need, long apiCollectionId) {
    }

    public record ConnectionReach(long id, String key, ConnectionNeed need, long connectionId) {

        public boolean allows(AppOperationType type, String operationName) {
            List<String> operationNames = getOperationNames(type);

            return operationNames.contains(operationName);
        }

        public List<String> getOperationNames(AppOperationType type) {
            List<String> operationNames = type == AppOperationType.ACTION ? need.actionNames() : need.toolNames();

            return List.copyOf(new TreeSet<>(operationNames));
        }
    }

    @SuppressFBWarnings("EI")
    public record TableReach(
        long id, String key, TableNeed need, long dataTableId, Map<String, Long> linkedDataTableIds) {

        public TableReach(long id, String key, TableNeed need, long dataTableId) {
            this(id, key, need, dataTableId, Map.of());
        }

        public boolean allows(AppDataTableOperation operation) {
            return need.operations()
                .contains(operation);
        }
    }

    public record WorkflowReach(long id, String key, WorkflowNeed need, @Nullable Long projectDeploymentId) {
    }
}
