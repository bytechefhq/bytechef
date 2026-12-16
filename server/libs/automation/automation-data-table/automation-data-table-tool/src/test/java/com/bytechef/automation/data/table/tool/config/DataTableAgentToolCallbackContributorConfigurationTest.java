/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.automation.data.table.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.DataTableTools;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 * @author Ivica Cardic
 */
class DataTableAgentToolCallbackContributorConfigurationTest {

    private static final Set<String> EXPECTED_READ_NAMES =
        Set.of("listDataTables", "queryDataTable", "aggregateDataTable");

    private static final Set<String> EXPECTED_MUTATION_NAMES = Set.of(
        "addDataTableRow", "updateDataTableRow", "deleteDataTableRow", "addDataTableColumn", "renameDataTableColumn",
        "deleteDataTableColumn", "updateDataTable", "createDataTable", "createDataTableFromCsv", "cloneDataTable",
        "dropDataTable");

    @Test
    void testReadModeReturnsExactlyTheReadNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB_ASK);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(EXPECTED_READ_NAMES);
    }

    @Test
    void testWriteModeReturnsTheReadAndMutationNames() {
        List<ToolCallback> toolCallbacks = toolCallbacks(present(), AgentToolScope.AI_HUB);

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrderElementsOf(union(EXPECTED_READ_NAMES, EXPECTED_MUTATION_NAMES));
    }

    @Test
    void testAbsentFactoryReturnsEmptyListForBothModes() {
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB_ASK)).isEmpty();
        assertThat(toolCallbacks(absent(), AgentToolScope.AI_HUB)).isEmpty();
    }

    @Test
    void testHubScopesPinEveryToolExceptTheDestructiveOnes() {
        AgentToolCallbackContributor agentToolCallbackContributor = contributor(present(), absentDataTableTools());

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB))
            .filteredOn(ContributedToolCallback::pinned)
            .extracting(ContributedToolCallback::name)
            .doesNotContain("deleteDataTableRow", "deleteDataTableColumn", "dropDataTable")
            .contains("listDataTables", "createDataTable", "renameDataTableColumn", "updateDataTable");
    }

    @Test
    void testWorkflowBuilderScopeContributesTheDataTableTools() {
        DataTableTools dataTableTools =
            new DataTableTools(absentWorkspaceDataTableFacade(), mock(WorkspaceFacade.class));

        List<ContributedToolCallback> contributedToolCallbacks = contributor(absent(), presentDataTableTools(
            dataTableTools)).getToolCallbacks(AgentToolScope.WORKFLOW_BUILDER);

        assertThat(contributedToolCallbacks)
            .isNotEmpty()
            .extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrderElementsOf(
                Arrays.stream(ToolCallbacks.from(dataTableTools))
                    .map(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .toList());
    }

    @Test
    void testWorkflowBuilderScopeIsEmptyWithoutTheDataTableTools() {
        assertThat(contributor(present(), absentDataTableTools()).getToolCallbacks(
            AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
    }

    private static AgentToolCallbackContributor contributor(
        ObjectProvider<DataTableToolCallbacksFactory> factoryProvider,
        ObjectProvider<DataTableTools> dataTableToolsProvider) {

        return new DataTableAgentToolCallbackContributorConfiguration().dataTableAgentToolCallbackContributor(
            factoryProvider, dataTableToolsProvider);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableTools> presentDataTableTools(DataTableTools dataTableTools) {
        ObjectProvider<DataTableTools> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(dataTableTools);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableTools> absentDataTableTools() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<WorkspaceDataTableFacade> absentWorkspaceDataTableFacade() {
        return mock(ObjectProvider.class);
    }

    private static Set<String> union(Set<String> first, Set<String> second) {
        Set<String> union = new HashSet<>(first);

        union.addAll(second);

        return union;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableToolCallbacksFactory> present() {
        DataTableToolCallbacksFactory factory = new DataTableToolCallbacksFactory(mock(WorkspaceDataTableFacade.class));

        ObjectProvider<DataTableToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(factory);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataTableToolCallbacksFactory> absent() {
        return mock(ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private static List<ToolCallback>
        toolCallbacks(ObjectProvider<DataTableToolCallbacksFactory> provider, AgentToolScope scope) {
        AgentToolCallbackContributor agentToolCallbackContributor =
            new DataTableAgentToolCallbackContributorConfiguration().dataTableAgentToolCallbackContributor(provider,
                mock(ObjectProvider.class));

        return agentToolCallbackContributor.getToolCallbacks(scope)
            .stream()
            .map(ContributedToolCallback::toolCallback)
            .toList();
    }
}
