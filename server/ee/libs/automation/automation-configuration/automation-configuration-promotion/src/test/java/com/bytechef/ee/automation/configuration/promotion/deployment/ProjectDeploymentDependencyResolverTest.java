/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ProjectDeploymentDependencyResolverTest {

    private static final long WORKSPACE_ID = 3L;

    private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);

    @Test
    void testResolveWithoutTheKnowledgeBaseFeatureSkipsKnowledgeBases() {
        PromotionDependencies dependencies = newResolver().resolve(
            WORKSPACE_ID, new WorkflowReferences(List.of(), List.of("Handbook"), List.of(7L)), Environment.DEVELOPMENT,
            Environment.STAGING);

        assertThat(dependencies.dependencies()).isEmpty();
        assertThat(dependencies.unresolvedWarnings()).isEmpty();
    }

    @Test
    void testResolveListsTheTablesOfEachEnvironmentOnce() {
        when(workspaceDataTableFacade.listTables(WORKSPACE_ID, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(List.of(dataTable(11L, "orders"), dataTable(12L, "customers")));
        when(workspaceDataTableFacade.listTables(WORKSPACE_ID, Environment.STAGING.ordinal()))
            .thenReturn(List.of(dataTable(12L, "customers")));

        PromotionDependencies dependencies = newResolver().resolve(
            WORKSPACE_ID, new WorkflowReferences(List.of("orders", "customers", "ghost"), List.of(), List.of()),
            Environment.DEVELOPMENT, Environment.STAGING);

        assertThat(dependencies.dependencies())
            .containsExactly(
                new PromotionDependency(
                    "DATA_TABLE", 11L, "orders",
                    "Data table \"orders\" does not exist in Staging; promote it before enabling this deployment."),
                new PromotionDependency("DATA_TABLE", 12L, "customers", null));
        assertThat(dependencies.unresolvedWarnings())
            .containsExactly(
                "Data table \"ghost\" does not exist in Staging; promote it before enabling this deployment.");

        verify(workspaceDataTableFacade).listTables(WORKSPACE_ID, Environment.DEVELOPMENT.ordinal());
        verify(workspaceDataTableFacade).listTables(WORKSPACE_ID, Environment.STAGING.ordinal());
    }

    private ProjectDeploymentDependencyResolver newResolver() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider = beanFactory.getBeanProvider(
            KnowledgeBaseService.class);

        return new ProjectDeploymentDependencyResolver(knowledgeBaseServiceProvider, workspaceDataTableFacade);
    }

    private static DataTableInfo dataTable(long id, String name) {
        return new DataTableInfo(id, name, WORKSPACE_ID, null, List.of(), Instant.EPOCH);
    }
}
