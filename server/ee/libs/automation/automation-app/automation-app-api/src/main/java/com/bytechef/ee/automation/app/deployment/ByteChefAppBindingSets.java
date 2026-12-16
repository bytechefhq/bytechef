/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppBindingSets {

    String DATA_TABLES = "dataTables";
    String DATA_TABLE_ID = "dataTableId";
    String INPUT_SCHEMA = "inputSchema";
    String OPERATIONS = "operations";
    String OWNER_COLUMN = "ownerColumn";
    String PROJECT_DEPLOYMENT = "projectDeployment";
    String SERVER_SET_VALUES = "serverSetValues";
    String TYPE = "type";
    String VALUE = "value";
    String WORKFLOWS = "workflows";
    String WRITABLE_COLUMNS = "writableColumns";

    Map<String, Object> of(AppInstance appInstance);

    Map<String, Object> ofWorkflows(AppInstance appInstance, List<AppWorkflow> appWorkflows);

    static List<String> differences(Map<String, ?> bindingSet, Map<String, ?> otherBindingSet) {
        Set<String> differences = new TreeSet<>(dataTableDifferences(bindingSet, otherBindingSet));

        differences.addAll(workflowDifferences(bindingSet, otherBindingSet));

        return List.copyOf(differences);
    }

    static List<String> dataTableDifferences(Map<String, ?> bindingSet, Map<String, ?> otherBindingSet) {
        return differences(bindingSet, otherBindingSet, DATA_TABLES);
    }

    static List<String> workflowDifferences(Map<String, ?> bindingSet, Map<String, ?> otherBindingSet) {
        Set<String> differences = new TreeSet<>(differences(bindingSet, otherBindingSet, WORKFLOWS));
        Map<?, ?> workflows = getMap(bindingSet, WORKFLOWS);
        Map<?, ?> otherWorkflows = getMap(otherBindingSet, WORKFLOWS);

        for (String workflowKey : getKeys(workflows, otherWorkflows)) {
            if (!workflows.containsKey(workflowKey) || !otherWorkflows.containsKey(workflowKey)) {
                continue;
            }

            Map<?, ?> workflow = getMap(workflows, workflowKey);
            Map<?, ?> otherWorkflow = getMap(otherWorkflows, workflowKey);

            if (!workflow.containsKey(PROJECT_DEPLOYMENT) || !otherWorkflow.containsKey(PROJECT_DEPLOYMENT)) {
                differences.add(workflowKey + "." + PROJECT_DEPLOYMENT);
            }
        }

        return List.copyOf(differences);
    }

    static Map<String, Object> getBindingSet(AppVersion appVersion) {
        Map<String, Object> bindingSet = appVersion.getBindingSet();

        if (bindingSet == null || !(bindingSet.get(DATA_TABLES) instanceof Map<?, ?>) ||
            !(bindingSet.get(WORKFLOWS) instanceof Map<?, ?>)) {

            throw new ConfigurationException(
                "Version '%s' has no recorded bindings. Publish a new version in Development".formatted(
                    appVersion.getName()),
                AppErrorType.APP_BINDINGS_CHANGED);
        }

        return bindingSet;
    }

    static List<AppDataTableBindingDTO> getDataTableBindings(Map<String, ?> bindingSet) {
        Map<?, ?> dataTables = getMap(bindingSet, DATA_TABLES);
        List<AppDataTableBindingDTO> dataTableBindings = new ArrayList<>();

        for (String key : getKeys(dataTables, Map.of())) {
            dataTableBindings.add(toDataTableBinding(key, getMap(dataTables, key)));
        }

        return dataTableBindings;
    }

    static List<String> getUnavailableWorkflowKeys(Map<String, ?> bindingSet) {
        Map<?, ?> workflows = getMap(bindingSet, WORKFLOWS);

        return getKeys(workflows, Map.of())
            .stream()
            .filter(workflowKey -> {
                Map<?, ?> workflow = getMap(workflows, workflowKey);

                return !workflow.containsKey(INPUT_SCHEMA) || !workflow.containsKey(PROJECT_DEPLOYMENT);
            })
            .toList();
    }

    static Map<String, Object> ofDataTables(List<AppDataTable> appDataTables) {
        Map<String, Object> dataTables = new TreeMap<>();

        for (AppDataTable appDataTable : appDataTables) {
            dataTables.put(appDataTable.getKey(), toDataTable(appDataTable));
        }

        return Map.of(DATA_TABLES, dataTables);
    }

    private static List<String> differences(
        Map<String, ?> bindingSet, Map<String, ?> otherBindingSet, String kind) {

        List<String> differences = new ArrayList<>();
        Map<?, ?> bindings = getMap(bindingSet, kind);
        Map<?, ?> otherBindings = getMap(otherBindingSet, kind);

        for (String key : getKeys(bindings, otherBindings)) {
            if (!bindings.containsKey(key) || !otherBindings.containsKey(key)) {
                differences.add(key);

                continue;
            }

            Map<?, ?> binding = getMap(bindings, key);
            Map<?, ?> otherBinding = getMap(otherBindings, key);

            for (String attribute : getKeys(binding, otherBinding)) {
                if (!isSameEntry(binding, otherBinding, attribute)) {
                    differences.add(key + "." + attribute);
                }
            }
        }

        return differences;
    }

    private static Set<String> getKeys(Map<?, ?> map, Map<?, ?> otherMap) {
        Set<String> keys = new TreeSet<>();

        for (Object key : map.keySet()) {
            keys.add(String.valueOf(key));
        }

        for (Object key : otherMap.keySet()) {
            keys.add(String.valueOf(key));
        }

        return keys;
    }

    private static Map<?, ?> getMap(Map<?, ?> map, String key) {
        return map.get(key) instanceof Map<?, ?> value ? value : Map.of();
    }

    private static List<String> getStrings(Map<?, ?> map, String key) {
        if (!(map.get(key) instanceof List<?> values)) {
            return List.of();
        }

        return values.stream()
            .map(String::valueOf)
            .toList();
    }

    private static boolean isSame(@Nullable Object value, @Nullable Object otherValue) {
        if (value instanceof Number number && otherValue instanceof Number otherNumber) {
            BigDecimal decimal = new BigDecimal(number.toString());

            return decimal.compareTo(new BigDecimal(otherNumber.toString())) == 0;
        }

        if (value instanceof Map<?, ?> map && otherValue instanceof Map<?, ?> otherMap) {
            return getKeys(map, otherMap)
                .stream()
                .allMatch(key -> isSameEntry(map, otherMap, key));
        }

        if (value instanceof List<?> list && otherValue instanceof List<?> otherList) {
            if (list.size() != otherList.size()) {
                return false;
            }

            for (int index = 0; index < list.size(); index++) {
                if (!isSame(list.get(index), otherList.get(index))) {
                    return false;
                }
            }

            return true;
        }

        return Objects.equals(value, otherValue);
    }

    private static boolean isSameEntry(Map<?, ?> map, Map<?, ?> otherMap, String key) {
        return map.containsKey(key) == otherMap.containsKey(key) && isSame(map.get(key), otherMap.get(key));
    }

    private static Map<String, Object> toDataTable(AppDataTable appDataTable) {
        Map<String, Object> dataTable = new TreeMap<>();

        dataTable.put(DATA_TABLE_ID, appDataTable.getDataTableId());
        dataTable.put(
            OPERATIONS,
            appDataTable.getOperations()
                .stream()
                .sorted()
                .map(Enum::name)
                .toList());

        String ownerColumn = appDataTable.getOwnerColumn();

        if (ownerColumn != null) {
            dataTable.put(OWNER_COLUMN, ownerColumn);
        }

        Map<String, Object> serverSetValues = new TreeMap<>();

        for (Map.Entry<String, AppServerSetValue> entry : appDataTable.getServerSetValues()
            .entrySet()) {

            serverSetValues.put(entry.getKey(), toServerSetValue(entry.getValue()));
        }

        dataTable.put(SERVER_SET_VALUES, serverSetValues);
        dataTable.put(
            WRITABLE_COLUMNS,
            appDataTable.getWritableColumns()
                .stream()
                .sorted()
                .toList());

        return dataTable;
    }

    private static AppDataTableBindingDTO toDataTableBinding(String key, Map<?, ?> dataTable) {
        Set<AppDataTableOperation> operations = EnumSet.noneOf(AppDataTableOperation.class);

        for (String operation : getStrings(dataTable, OPERATIONS)) {
            operations.add(AppDataTableOperation.valueOf(operation));
        }

        Map<?, ?> serverSetValues = getMap(dataTable, SERVER_SET_VALUES);
        Map<String, AppServerSetValue> appServerSetValues = new TreeMap<>();

        for (String columnName : getKeys(serverSetValues, Map.of())) {
            Map<?, ?> serverSetValue = getMap(serverSetValues, columnName);

            appServerSetValues.put(
                columnName,
                new AppServerSetValue(
                    AppServerSetValueType.valueOf(String.valueOf(serverSetValue.get(TYPE))),
                    serverSetValue.get(VALUE)));
        }

        Object dataTableId = Objects.requireNonNull(dataTable.get(DATA_TABLE_ID), DATA_TABLE_ID);

        return new AppDataTableBindingDTO(
            key, Long.parseLong(String.valueOf(dataTableId)), operations, (String) dataTable.get(OWNER_COLUMN),
            getStrings(dataTable, WRITABLE_COLUMNS), appServerSetValues);
    }

    private static Map<String, Object> toServerSetValue(AppServerSetValue appServerSetValue) {
        Map<String, Object> serverSetValue = new TreeMap<>();

        AppServerSetValueType type = appServerSetValue.type();
        Object value = appServerSetValue.value();

        serverSetValue.put(TYPE, type.name());

        if (value != null) {
            serverSetValue.put(VALUE, value);
        }

        return serverSetValue;
    }
}
