/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Resolves the data tables and knowledge bases that workflows name to the resources promoted with them, listing each
 * environment's data tables and fetching each knowledge base once.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectDeploymentDependencyResolver {

    public static final String DATA_TABLE_RESOURCE_TYPE = "DATA_TABLE";
    public static final String KNOWLEDGE_BASE_RESOURCE_TYPE = "KNOWLEDGE_BASE";

    private final ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider;
    private final WorkspaceDataTableFacade workspaceDataTableFacade;

    @SuppressFBWarnings("EI")
    public ProjectDeploymentDependencyResolver(
        ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider,
        WorkspaceDataTableFacade workspaceDataTableFacade) {

        this.knowledgeBaseServiceProvider = knowledgeBaseServiceProvider;
        this.workspaceDataTableFacade = workspaceDataTableFacade;
    }

    public PromotionDependencies resolve(
        long workspaceId, WorkflowReferences workflowReferences, Environment sourceEnvironment,
        Environment targetEnvironment) {

        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        Map<String, PromotionDependency> dependencies = new LinkedHashMap<>();
        List<String> unresolvedWarnings = new ArrayList<>();

        resolveDataTables(
            workspaceId, workflowReferences.dataTableNames(), sourceEnvironment, targetEnvironment, environmentName,
            dependencies, unresolvedWarnings);
        resolveKnowledgeBases(
            workspaceId, workflowReferences, sourceEnvironment, targetEnvironment, environmentName, dependencies,
            unresolvedWarnings);

        return new PromotionDependencies(List.copyOf(dependencies.values()), unresolvedWarnings);
    }

    private void resolveDataTables(
        long workspaceId, List<String> dataTableNames, Environment sourceEnvironment, Environment targetEnvironment,
        String environmentName, Map<String, PromotionDependency> dependencies, List<String> unresolvedWarnings) {

        if (dataTableNames.isEmpty()) {
            return;
        }

        Map<String, DataTableInfo> sourceDataTables = dataTablesByLowerCaseName(workspaceId, sourceEnvironment);
        Map<String, DataTableInfo> targetDataTables = dataTablesByLowerCaseName(workspaceId, targetEnvironment);

        for (String dataTableName : dataTableNames) {
            String lowerCaseName = dataTableName.toLowerCase(Locale.ROOT);
            DataTableInfo sourceDataTable = sourceDataTables.get(lowerCaseName);
            boolean existsInTarget = targetDataTables.containsKey(lowerCaseName);

            if (sourceDataTable == null) {
                if (!existsInTarget) {
                    unresolvedWarnings.add(missingDataTableWarning(dataTableName, environmentName));
                }

                continue;
            }

            String missingInTargetWarning = existsInTarget
                ? null : missingDataTableWarning(sourceDataTable.name(), environmentName);

            dependencies.putIfAbsent(
                DATA_TABLE_RESOURCE_TYPE + ":" + sourceDataTable.id(),
                new PromotionDependency(
                    DATA_TABLE_RESOURCE_TYPE, sourceDataTable.id(), sourceDataTable.name(), missingInTargetWarning));
        }
    }

    private void resolveKnowledgeBases(
        long workspaceId, WorkflowReferences workflowReferences, Environment sourceEnvironment,
        Environment targetEnvironment, String environmentName, Map<String, PromotionDependency> dependencies,
        List<String> unresolvedWarnings) {

        KnowledgeBaseService knowledgeBaseService = knowledgeBaseServiceProvider.getIfAvailable();

        if (knowledgeBaseService == null) {
            return;
        }

        for (String knowledgeBaseName : knowledgeBaseNames(knowledgeBaseService, workflowReferences, workspaceId)) {
            Optional<KnowledgeBase> sourceKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, sourceEnvironment.ordinal());
            Optional<KnowledgeBase> targetKnowledgeBase = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId, knowledgeBaseName, targetEnvironment.ordinal());

            if (sourceKnowledgeBase.isEmpty()) {
                if (targetKnowledgeBase.isEmpty()) {
                    unresolvedWarnings.add(missingKnowledgeBaseWarning(knowledgeBaseName, environmentName));
                }

                continue;
            }

            KnowledgeBase knowledgeBase = sourceKnowledgeBase.get();
            long knowledgeBaseId = Objects.requireNonNull(knowledgeBase.getId(), "id");
            String missingInTargetWarning = targetKnowledgeBase.isPresent()
                ? null : missingKnowledgeBaseWarning(knowledgeBaseName, environmentName);

            dependencies.putIfAbsent(
                KNOWLEDGE_BASE_RESOURCE_TYPE + ":" + knowledgeBaseId,
                new PromotionDependency(
                    KNOWLEDGE_BASE_RESOURCE_TYPE, knowledgeBaseId, knowledgeBaseName, missingInTargetWarning));
        }
    }

    private Map<String, DataTableInfo> dataTablesByLowerCaseName(long workspaceId, Environment environment) {
        Map<String, DataTableInfo> dataTables = new HashMap<>();

        for (DataTableInfo dataTableInfo : workspaceDataTableFacade.listTables(workspaceId, environment.ordinal())) {
            String dataTableName = dataTableInfo.name();

            dataTables.putIfAbsent(dataTableName.toLowerCase(Locale.ROOT), dataTableInfo);
        }

        return dataTables;
    }

    private static Set<String> knowledgeBaseNames(
        KnowledgeBaseService knowledgeBaseService, WorkflowReferences workflowReferences, long workspaceId) {

        Set<String> knowledgeBaseNames = new LinkedHashSet<>(workflowReferences.knowledgeBaseNames());
        List<Long> knowledgeBaseIds = workflowReferences.knowledgeBaseIds();

        if (!knowledgeBaseIds.isEmpty()) {
            for (KnowledgeBase knowledgeBase : knowledgeBaseService.getKnowledgeBases(knowledgeBaseIds)) {
                if (Objects.equals(knowledgeBase.getWorkspaceId(), workspaceId)) {
                    knowledgeBaseNames.add(knowledgeBase.getName());
                }
            }
        }

        return knowledgeBaseNames;
    }

    private static String missingDataTableWarning(String dataTableName, String environmentName) {
        return "Data table \"%s\" does not exist in %s; promote it before enabling this deployment."
            .formatted(dataTableName, environmentName);
    }

    private static String missingKnowledgeBaseWarning(String knowledgeBaseName, String environmentName) {
        return "Knowledge base \"%s\" does not exist in %s; promote it before enabling this deployment."
            .formatted(knowledgeBaseName, environmentName);
    }
}
