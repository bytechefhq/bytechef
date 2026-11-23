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
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 * @author Ivica Cardic
 */
class DataTableAgentToolCallbackContributorConfigurationTest {

    @Test
    void testWorkflowBuilderScopeContributesTheDataTableTools() {
        DataTableTools dataTableTools =
            new DataTableTools(absentWorkspaceDataTableFacade(), mock(WorkspaceFacade.class));

        List<ContributedToolCallback> contributedToolCallbacks = contributor(presentDataTableTools(dataTableTools))
            .getToolCallbacks(AgentToolScope.WORKFLOW_BUILDER);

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
        assertThat(contributor(absentDataTableTools()).getToolCallbacks(AgentToolScope.WORKFLOW_BUILDER)).isEmpty();
    }

    @Test
    void testHubScopesContributeNothing() {
        DataTableTools dataTableTools =
            new DataTableTools(absentWorkspaceDataTableFacade(), mock(WorkspaceFacade.class));

        AgentToolCallbackContributor agentToolCallbackContributor = contributor(presentDataTableTools(dataTableTools));

        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB)).isEmpty();
        assertThat(agentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB_ASK)).isEmpty();
    }

    private static AgentToolCallbackContributor contributor(ObjectProvider<DataTableTools> dataTableToolsProvider) {
        return new DataTableAgentToolCallbackContributorConfiguration().dataTableAgentToolCallbackContributor(
            dataTableToolsProvider);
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
}
