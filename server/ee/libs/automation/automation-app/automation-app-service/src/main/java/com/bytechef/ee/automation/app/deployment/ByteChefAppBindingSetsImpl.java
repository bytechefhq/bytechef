/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppBindingSetsImpl implements ByteChefAppBindingSets {

    private static final String OUTPUT_SCHEMA = "outputSchema";

    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final AppDataTableService appDataTableService;
    private final AppWorkflowService appWorkflowService;

    @SuppressFBWarnings("EI")
    public ByteChefAppBindingSetsImpl(
        AppCallableWorkflowResolver appCallableWorkflowResolver, AppDataTableService appDataTableService,
        AppWorkflowService appWorkflowService) {

        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.appDataTableService = appDataTableService;
        this.appWorkflowService = appWorkflowService;
    }

    @Override
    public Map<String, Object> of(AppInstance appInstance) {
        Map<String, Object> dataTables = new TreeMap<>();

        for (AppDataTable appDataTable : appDataTableService.getBindings(appInstance.getId())) {
            dataTables.put(appDataTable.getKey(), toDataTable(appDataTable));
        }

        Map<String, Object> workflows = new TreeMap<>();

        for (AppWorkflow appWorkflow : appWorkflowService.getBindings(appInstance.getId())) {
            workflows.put(appWorkflow.getWorkflowKey(), toWorkflow(appInstance, appWorkflow));
        }

        Map<String, Object> bindingSet = new TreeMap<>();

        bindingSet.put(DATA_TABLES, dataTables);
        bindingSet.put(WORKFLOWS, workflows);

        return bindingSet;
    }

    private static @Nullable Object parseSchemaOrNull(@Nullable String schema) {
        try {
            return sort(AppWorkflowSchemas.parse(schema));
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
    }

    private static @Nullable Object sort(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, @Nullable Object> sortedMap = new TreeMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                sortedMap.put(String.valueOf(entry.getKey()), sort(entry.getValue()));
            }

            return sortedMap;
        }

        if (value instanceof List<?> list) {
            List<@Nullable Object> sortedList = new ArrayList<>();

            for (Object element : list) {
                sortedList.add(sort(element));
            }

            return sortedList;
        }

        return value;
    }

    private static Map<String, Object> toDataTable(AppDataTable appDataTable) {
        Map<String, Object> dataTable = new TreeMap<>();

        dataTable.put("dataTableId", appDataTable.getDataTableId());
        dataTable.put(
            "operations",
            appDataTable.getOperations()
                .stream()
                .sorted()
                .map(Enum::name)
                .toList());

        String ownerColumn = appDataTable.getOwnerColumn();

        if (ownerColumn != null) {
            dataTable.put("ownerColumn", ownerColumn);
        }

        Map<String, Object> serverSetValues = new TreeMap<>();

        for (Map.Entry<String, AppServerSetValue> entry : appDataTable.getServerSetValues()
            .entrySet()) {

            serverSetValues.put(entry.getKey(), toServerSetValue(entry.getValue()));
        }

        dataTable.put("serverSetValues", serverSetValues);
        dataTable.put(
            "writableColumns",
            appDataTable.getWritableColumns()
                .stream()
                .sorted()
                .toList());

        return dataTable;
    }

    private static Map<String, Object> toServerSetValue(AppServerSetValue appServerSetValue) {
        Map<String, Object> serverSetValue = new TreeMap<>();

        AppServerSetValueType type = appServerSetValue.type();
        Object value = appServerSetValue.value();

        serverSetValue.put("type", type.name());

        if (value != null) {
            serverSetValue.put("value", value);
        }

        return serverSetValue;
    }

    private Map<String, Object> toWorkflow(AppInstance appInstance, AppWorkflow appWorkflow) {
        Map<String, Object> workflow = new TreeMap<>();

        workflow.put("workflowUuid", appWorkflow.getWorkflowUuid());

        Optional<CallableWorkflow> callableWorkflow = appCallableWorkflowResolver.resolve(
            appInstance.getWorkspaceId(), appInstance.getEnvironment(), appWorkflow.getProjectDeploymentId(),
            appWorkflow.getWorkflowUuid());

        callableWorkflow.ifPresent(currentCallableWorkflow -> {
            Object inputSchema = parseSchemaOrNull(currentCallableWorkflow.inputSchema());

            if (inputSchema != null) {
                workflow.put(INPUT_SCHEMA, inputSchema);
            }

            String outputSchemaText = currentCallableWorkflow.outputSchema();

            if (StringUtils.isNotBlank(outputSchemaText)) {
                Object outputSchema = parseSchemaOrNull(outputSchemaText);

                workflow.put(OUTPUT_SCHEMA, outputSchema == null ? outputSchemaText : outputSchema);
            }
        });

        return workflow;
    }
}
