/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.util.AppBindingKeys;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppDataTableFacadeImpl implements AppDataTableFacade {

    private final AppAuditPublisher appAuditPublisher;
    private final AppDataTableService appDataTableService;
    private final AppInstanceService appInstanceService;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;

    @SuppressFBWarnings("EI")
    public AppDataTableFacadeImpl(
        AppAuditPublisher appAuditPublisher, AppDataTableService appDataTableService,
        AppInstanceService appInstanceService, ObjectProvider<DataTableService> dataTableServiceProvider) {

        this.appAuditPublisher = appAuditPublisher;
        this.appDataTableService = appDataTableService;
        this.appInstanceService = appInstanceService;
        this.dataTableServiceProvider = dataTableServiceProvider;
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')")
    public AppDataTableBindingDTO bind(long appInstanceId, AppDataTableBindingDTO binding) {
        appInstanceService.lockAppInstance(appInstanceId);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceStatusChecks.checkNotTerminated(appInstance);
        AppInstanceByteChefRules.checkByteChef(appInstance, "data table bindings");

        String key = binding.key();

        if (!AppBindingKeys.isValidKey(key)) {
            throw new ConfigurationException(
                "Data table key must match " + AppBindingKeys.keyPattern(), AppErrorType.APP_BINDING_KEY_INVALID);
        }

        checkFlatKeyUnique(appInstanceId, key);

        long dataTableId = binding.dataTableId();

        DataTableService dataTableService = getDataTableService(dataTableId);
        DataTableInfo dataTableInfo = getDataTableInfo(appInstance, dataTableService, dataTableId);

        AppDataTableBindingRules.checkNoLinkColumns(dataTableInfo);

        List<DataTableLinkColumn> linksToDataTable =
            dataTableService.getLinksTo(dataTableId, appInstance.getEnvironmentId());

        if (!linksToDataTable.isEmpty()) {
            throw AppDataTableBindingRules.newInvalidException(
                "Data table '%s' is the target of a link column and cannot be bound".formatted(dataTableInfo.name()));
        }

        AppDataTableBindingDTO normalizedBinding = AppDataTableBindingRules.normalize(dataTableInfo, binding);

        List<AppDataTableBindingDTO> otherBindingsOfTable = new ArrayList<>();

        for (AppDataTable otherBinding : appDataTableService.getBindings(appInstanceId)) {
            String otherKey = otherBinding.getKey();

            if (!otherKey.equals(key) && Objects.equals(otherBinding.getDataTableId(), dataTableId)) {
                otherBindingsOfTable.add(AppDataTableBindingDTO.of(otherBinding));
            }
        }

        AppDataTableBindingRules.checkOwnerColumnConflicts(normalizedBinding, otherBindingsOfTable);

        Optional<AppDataTable> existingBinding = appDataTableService.fetchBinding(appInstanceId, key);

        AppDataTable appDataTable = appDataTableService.bind(appInstanceId, normalizedBinding);

        Map<String, Object> data = new HashMap<>();

        data.put("appInstanceId", appInstanceId);
        data.put("dataTableId", dataTableId);
        data.put("key", key);

        existingBinding
            .filter(previous -> !Objects.equals(previous.getDataTableId(), dataTableId))
            .ifPresent(previous -> data.put("previousDataTableId", previous.getDataTableId()));

        appAuditPublisher.publish(AppAuditEvent.APP_DATA_TABLE_BOUND, appInstance.getAppId(), data);

        return AppDataTableBindingDTO.of(appDataTable);
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')")
    @Transactional(readOnly = true)
    public List<AppDataTableBindingDTO> getBindings(long appInstanceId) {
        return appDataTableService.getBindings(appInstanceId)
            .stream()
            .map(AppDataTableBindingDTO::of)
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_MANAGE')")
    public void unbind(long appInstanceId, String key) {
        appInstanceService.lockAppInstance(appInstanceId);

        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        if (appDataTableService.unbind(appInstanceId, key)) {
            appAuditPublisher.publish(
                AppAuditEvent.APP_DATA_TABLE_UNBOUND, appInstance.getAppId(),
                Map.of("appInstanceId", appInstanceId, "key", key));
        }
    }

    private void checkFlatKeyUnique(long appInstanceId, String key) {
        String flatKey = AppBindingKeys.toFlatKey(key);

        boolean collides = appDataTableService.getBindings(appInstanceId)
            .stream()
            .map(AppDataTable::getKey)
            .anyMatch(existingKey -> {
                String existingFlatKey = AppBindingKeys.toFlatKey(existingKey);

                return !existingKey.equals(key) && existingFlatKey.equals(flatKey);
            });

        if (collides) {
            throw new ConfigurationException(
                "Data table key '%s' collides with an existing data table key of the app instance: both normalize to '%s'"
                    .formatted(key, flatKey),
                AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
        }
    }

    private static DataTableInfo getDataTableInfo(
        AppInstance appInstance, DataTableService dataTableService, long dataTableId) {

        Optional<DataTableInfo> dataTableInfo =
            dataTableService.fetchDataTableInfo(dataTableId, appInstance.getEnvironmentId());

        return dataTableInfo
            .filter(info -> Objects.equals(info.workspaceId(), appInstance.getWorkspaceId()))
            .orElseThrow(() -> newNotFoundException(dataTableId));
    }

    private DataTableService getDataTableService(long dataTableId) {
        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            throw newNotFoundException(dataTableId);
        }

        return dataTableService;
    }

    private static ConfigurationException newNotFoundException(long dataTableId) {
        return new ConfigurationException(
            "Data table %s was not found in the workspace and environment of the app instance".formatted(dataTableId),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }
}
