/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSets;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableBindingRules;
import com.bytechef.ee.automation.app.facade.ByteChefAppDeployer;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedWorkflow;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppPromotionPreconditions {

    public static final String BINDINGS_RECOVERY =
        "Restore the bindings in Development or publish a new version there, and promote again";

    private final AppApiCollectionService appApiCollectionService;
    private final AppBindingReferenceTranslator appBindingReferenceTranslator;
    private final AppConnectionService appConnectionService;
    private final AppInstanceService appInstanceService;
    private final AppWorkflowService appWorkflowService;
    private final ByteChefAppBindingSets byteChefAppBindingSets;
    private final ByteChefAppDeployer byteChefAppDeployer;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;

    @SuppressFBWarnings("EI")
    public ByteChefAppPromotionPreconditions(
        AppApiCollectionService appApiCollectionService, AppBindingReferenceTranslator appBindingReferenceTranslator,
        AppConnectionService appConnectionService, AppInstanceService appInstanceService,
        AppWorkflowService appWorkflowService, ByteChefAppBindingSets byteChefAppBindingSets,
        ByteChefAppDeployer byteChefAppDeployer, ObjectProvider<DataTableService> dataTableServiceProvider) {

        this.appApiCollectionService = appApiCollectionService;
        this.appBindingReferenceTranslator = appBindingReferenceTranslator;
        this.appConnectionService = appConnectionService;
        this.appInstanceService = appInstanceService;
        this.appWorkflowService = appWorkflowService;
        this.byteChefAppBindingSets = byteChefAppBindingSets;
        this.byteChefAppDeployer = byteChefAppDeployer;
        this.dataTableServiceProvider = dataTableServiceProvider;
    }

    static boolean isRunByByteChef(AppInstance appInstance) {
        return appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF;
    }

    public void check(
        AppInstance source, @Nullable AppInstance target, Environment targetEnvironment, AppVersion appVersion) {

        if (target != null && isRunByByteChef(source) != isRunByByteChef(target)) {
            throw new ConfigurationException(
                "App instance %s is hosted on %s and cannot be promoted to app instance %s, which is hosted on %s"
                    .formatted(source.getId(), source.getHostingTarget(), target.getId(), target.getHostingTarget()),
                AppErrorType.APP_PROMOTION_TARGET_INVALID);
        }

        if (!isRunByByteChef(source)) {
            return;
        }

        checkTarget(source, target, targetEnvironment);

        byteChefAppDeployer.checkPublished(source, appVersion);

        checkNoForeignBindings(source);

        byteChefAppDeployer.checkBindingsUnchanged(
            source, appVersion, "app instance " + source.getId(), BINDINGS_RECOVERY);

        AppInstance plannedTarget = newPlannedTarget(source, targetEnvironment);

        checkDataTables(source, plannedTarget, appVersion);
        checkWorkflows(source, plannedTarget, appVersion);
    }

    private static void checkColumns(
        AppDataTableBindingDTO binding, DataTableInfo sourceDataTableInfo, DataTableInfo targetDataTableInfo,
        AppInstance source, AppInstance target) {

        Map<String, ColumnType> sourceColumnTypes = getColumnTypes(sourceDataTableInfo);
        Map<String, ColumnType> targetColumnTypes = getColumnTypes(targetDataTableInfo);

        for (String columnName : getBoundColumnNames(binding)) {
            ColumnType sourceColumnType = sourceColumnTypes.get(columnName);
            ColumnType targetColumnType = targetColumnTypes.get(columnName);

            if (sourceColumnType == null) {
                throw newMissingColumnException(binding, sourceDataTableInfo, columnName, source);
            }

            if (targetColumnType == null) {
                throw newMissingColumnException(binding, targetDataTableInfo, columnName, target);
            }

            if (sourceColumnType != targetColumnType) {
                throw new ConfigurationException(
                    "Column '%s' of data table '%s', used by the binding '%s', is %s in %s but %s in %s".formatted(
                        columnName, targetDataTableInfo.name(), binding.key(), sourceColumnType,
                        getEnvironmentName(source), targetColumnType, getEnvironmentName(target)),
                    AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
            }
        }
    }

    private void checkDataTables(AppInstance source, AppInstance target, AppVersion appVersion) {
        List<AppDataTableBindingDTO> bindings = ByteChefAppBindingSets.getDataTableBindings(
            ByteChefAppBindingSets.getBindingSet(appVersion));

        for (AppDataTableBindingDTO binding : bindings) {
            DataTableInfo sourceDataTableInfo = getDataTableInfo(
                binding, String.valueOf(binding.dataTableId()), source);
            DataTableInfo targetDataTableInfo = getDataTableInfo(binding, sourceDataTableInfo.name(), target);

            checkColumns(binding, sourceDataTableInfo, targetDataTableInfo, source, target);

            List<AppDataTableBindingDTO> otherBindingsOfTable = bindings.stream()
                .filter(otherBinding -> otherBinding.dataTableId() == binding.dataTableId())
                .filter(otherBinding -> !Objects.equals(otherBinding.key(), binding.key()))
                .toList();

            try {
                AppDataTableBindingRules.normalize(targetDataTableInfo, binding);
                AppDataTableBindingRules.checkOwnerColumnConflicts(binding, otherBindingsOfTable);
            } catch (ConfigurationException configurationException) {
                throw newBindingInvalidException(
                    binding, targetDataTableInfo.name(), target, configurationException);
            }
        }
    }

    private void checkNoForeignBindings(AppInstance source) {
        long sourceId = source.getId();

        List<?> connectionBindings = appConnectionService.getBindings(sourceId);

        if (!connectionBindings.isEmpty()) {
            throw newForeignBindingsException(sourceId, "connection bindings");
        }

        List<?> apiCollectionBindings = appApiCollectionService.getBindings(sourceId);

        if (!apiCollectionBindings.isEmpty()) {
            throw newForeignBindingsException(sourceId, "API collection bindings");
        }
    }

    private void checkTarget(AppInstance source, @Nullable AppInstance target, Environment targetEnvironment) {
        if (target != null) {
            if (target.getStatus() == AppInstanceStatus.TERMINATED) {
                throw new ConfigurationException(
                    "App instance %s is terminated".formatted(target.getId()), AppErrorType.APP_INSTANCE_TERMINATED);
            }

            return;
        }

        boolean nameTaken = appInstanceService.getAppInstances(source.getAppId())
            .stream()
            .filter(appInstance -> appInstance.getEnvironment() == targetEnvironment)
            .anyMatch(appInstance -> Objects.equals(appInstance.getName(), source.getName()));

        if (nameTaken) {
            throw new ConfigurationException(
                "An app instance named '%s' already exists in %s".formatted(source.getName(), targetEnvironment),
                EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT);
        }
    }

    private void checkWorkflows(AppInstance source, AppInstance target, AppVersion appVersion) {
        List<AppWorkflow> targetWorkflows = new ArrayList<>();

        for (AppWorkflow sourceWorkflow : appWorkflowService.getBindings(source.getId())) {
            TranslatedWorkflow translatedWorkflow = appBindingReferenceTranslator.translateWorkflow(
                sourceWorkflow, target);

            String skipWarning = translatedWorkflow.skipWarning();

            if (skipWarning != null) {
                throw new ConfigurationException(skipWarning, AppErrorType.APP_WORKFLOW_UNAVAILABLE);
            }

            AppWorkflow targetWorkflow = new AppWorkflow();

            targetWorkflow.setProjectDeploymentId(translatedWorkflow.projectDeploymentId());
            targetWorkflow.setWorkflowKey(sourceWorkflow.getWorkflowKey());
            targetWorkflow.setWorkflowUuid(translatedWorkflow.workflowUuid());

            targetWorkflows.add(targetWorkflow);
        }

        List<String> differences = ByteChefAppBindingSets.workflowDifferences(
            ByteChefAppBindingSets.getBindingSet(appVersion),
            byteChefAppBindingSets.ofWorkflows(target, targetWorkflows));

        if (!differences.isEmpty()) {
            throw new ConfigurationException(
                ("The workflows in %1$s differ from those of version '%2$s': %3$s. Promote their project deployments to "
                    + "%1$s or publish a new version in Development, and promote again").formatted(
                        getEnvironmentName(target), appVersion.getName(), String.join(", ", differences)),
                AppErrorType.APP_BINDINGS_CHANGED);
        }
    }

    private static Set<String> getBoundColumnNames(AppDataTableBindingDTO binding) {
        Set<String> columnNames = new TreeSet<>(binding.writableColumns());

        Map<String, ?> serverSetValues = binding.serverSetValues();

        columnNames.addAll(serverSetValues.keySet());

        String ownerColumn = binding.ownerColumn();

        if (ownerColumn != null) {
            columnNames.add(ownerColumn);
        }

        return columnNames;
    }

    private static Map<String, ColumnType> getColumnTypes(DataTableInfo dataTableInfo) {
        Map<String, ColumnType> columnTypes = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columnTypes.put(columnSpec.name(), columnSpec.type());
        }

        return columnTypes;
    }

    private DataTableInfo getDataTableInfo(
        AppDataTableBindingDTO binding, String dataTableName, AppInstance appInstance) {

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null) {
            throw newMissingDataTableException(binding, dataTableName, appInstance);
        }

        try {
            return AppDataTableBindingRules.getBindableDataTableInfo(
                appInstance, dataTableService, binding.dataTableId());
        } catch (ConfigurationException configurationException) {
            if (configurationException.getErrorKey() == AppErrorType.APP_DATA_TABLE_NOT_FOUND.getErrorKey()) {
                throw newMissingDataTableException(binding, dataTableName, appInstance);
            }

            throw newBindingInvalidException(binding, dataTableName, appInstance, configurationException);
        }
    }

    private static String getEnvironmentName(AppInstance appInstance) {
        return PromotionEnvironmentUtils.displayName(appInstance.getEnvironment());
    }

    private static ConfigurationException newBindingInvalidException(
        AppDataTableBindingDTO binding, String dataTableName, AppInstance appInstance,
        ConfigurationException configurationException) {

        return new ConfigurationException(
            "The binding '%s' does not fit data table '%s' in %s: %s".formatted(
                binding.key(), dataTableName, getEnvironmentName(appInstance), configurationException.getMessage()),
            configurationException, AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    private static ConfigurationException newForeignBindingsException(long sourceId, String bindings) {
        return new ConfigurationException(
            "App instance %s is run by ByteChef and cannot be promoted with %s".formatted(sourceId, bindings),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
    }

    private static ConfigurationException newMissingColumnException(
        AppDataTableBindingDTO binding, DataTableInfo dataTableInfo, String columnName, AppInstance appInstance) {

        return new ConfigurationException(
            "Column '%s' of data table '%s', used by the binding '%s', does not exist in %s".formatted(
                columnName, dataTableInfo.name(), binding.key(), getEnvironmentName(appInstance)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    private static ConfigurationException newMissingDataTableException(
        AppDataTableBindingDTO binding, String dataTableName, AppInstance appInstance) {

        return new ConfigurationException(
            "Data table '%s', used by the binding '%s', does not exist in %s".formatted(
                dataTableName, binding.key(), getEnvironmentName(appInstance)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    private static AppInstance newPlannedTarget(AppInstance source, Environment targetEnvironment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(source.getAppId());
        appInstance.setEnvironment(targetEnvironment);
        appInstance.setHostingTarget(source.getHostingTarget());
        appInstance.setWorkspaceId(source.getWorkspaceId());

        return appInstance;
    }
}
