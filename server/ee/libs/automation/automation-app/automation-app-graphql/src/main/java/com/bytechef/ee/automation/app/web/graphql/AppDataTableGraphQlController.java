/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppDataTableGraphQlController {

    private final AppDataTableFacade appDataTableFacade;

    @SuppressFBWarnings("EI")
    AppDataTableGraphQlController(AppDataTableFacade appDataTableFacade) {
        this.appDataTableFacade = appDataTableFacade;
    }

    @QueryMapping
    public List<AppDataTableBindingResponse> appDataTables(@Argument long appInstanceId) {
        return appDataTableFacade.getBindings(appInstanceId)
            .stream()
            .map(AppDataTableGraphQlController::toResponse)
            .toList();
    }

    @MutationMapping
    public AppDataTableBindingResponse bindAppDataTable(
        @Argument long appInstanceId, @Argument AppDataTableBindingInput input) {

        return toResponse(appDataTableFacade.bind(appInstanceId, toDTO(input)));
    }

    @MutationMapping
    public boolean unbindAppDataTable(@Argument long appInstanceId, @Argument String key) {
        appDataTableFacade.unbind(appInstanceId, key);

        return true;
    }

    private static AppDataTableBindingDTO toDTO(AppDataTableBindingInput input) {
        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();

        for (AppServerSetValueInput serverSetValueInput : input.serverSetValues()) {
            AppServerSetValue previous = serverSetValues.put(
                serverSetValueInput.column(),
                new AppServerSetValue(serverSetValueInput.type(), serverSetValueInput.value()));

            if (previous != null) {
                throw new ConfigurationException(
                    "Column '%s' has more than one server-set value".formatted(serverSetValueInput.column()),
                    AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
            }
        }

        Set<AppDataTableOperation> operations = EnumSet.noneOf(AppDataTableOperation.class);

        operations.addAll(input.operations());

        return new AppDataTableBindingDTO(
            input.key(), input.dataTableId(), operations, input.ownerColumn(), input.writableColumns(),
            serverSetValues);
    }

    private static AppDataTableBindingResponse toResponse(AppDataTableBindingDTO binding) {
        Map<String, AppServerSetValue> boundServerSetValues = binding.serverSetValues();
        List<AppServerSetValueResponse> serverSetValues = new ArrayList<>();

        for (Map.Entry<String, AppServerSetValue> entry : boundServerSetValues.entrySet()) {
            AppServerSetValue serverSetValue = entry.getValue();

            serverSetValues.add(
                new AppServerSetValueResponse(entry.getKey(), serverSetValue.type(), serverSetValue.value()));
        }

        return new AppDataTableBindingResponse(
            binding.key(), binding.dataTableId(), List.copyOf(binding.operations()), binding.ownerColumn(),
            binding.writableColumns(), serverSetValues);
    }

    @SuppressFBWarnings("EI")
    public record AppDataTableBindingInput(
        String key, long dataTableId, List<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> writableColumns, List<AppServerSetValueInput> serverSetValues) {
    }

    @SuppressFBWarnings("EI")
    public record AppDataTableBindingResponse(
        String key, long dataTableId, List<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> writableColumns, List<AppServerSetValueResponse> serverSetValues) {
    }

    public record AppServerSetValueInput(String column, AppServerSetValueType type, @Nullable Object value) {
    }

    public record AppServerSetValueResponse(String column, AppServerSetValueType type, @Nullable Object value) {
    }
}
