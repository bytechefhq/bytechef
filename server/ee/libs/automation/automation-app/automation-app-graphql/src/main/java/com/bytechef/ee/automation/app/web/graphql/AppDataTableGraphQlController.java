/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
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

    static List<AppServerSetValueResponse> toServerSetValueResponses(Map<String, AppServerSetValue> serverSetValues) {
        List<AppServerSetValueResponse> responses = new ArrayList<>();

        for (Map.Entry<String, AppServerSetValue> entry : serverSetValues.entrySet()) {
            AppServerSetValue serverSetValue = entry.getValue();

            responses.add(
                new AppServerSetValueResponse(entry.getKey(), serverSetValue.type(), serverSetValue.value()));
        }

        return responses;
    }

    static Map<String, AppServerSetValue> toServerSetValues(List<AppServerSetValueInput> serverSetValueInputs) {
        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();

        for (AppServerSetValueInput serverSetValueInput : serverSetValueInputs) {
            AppServerSetValue previous = serverSetValues.put(
                serverSetValueInput.column(),
                new AppServerSetValue(serverSetValueInput.type(), serverSetValueInput.value()));

            if (previous != null) {
                throw new ConfigurationException(
                    "Column '%s' has more than one server-set value".formatted(serverSetValueInput.column()),
                    AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
            }
        }

        return serverSetValues;
    }

    private static AppDataTableBindingResponse toResponse(AppDataTableBindingDTO binding) {
        return new AppDataTableBindingResponse(
            binding.key(), binding.dataTableId(), List.copyOf(binding.operations()), binding.ownerColumn(),
            binding.writableColumns(), toServerSetValueResponses(binding.serverSetValues()));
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
