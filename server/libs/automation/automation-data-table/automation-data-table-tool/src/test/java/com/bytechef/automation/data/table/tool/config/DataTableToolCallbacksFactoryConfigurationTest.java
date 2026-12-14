/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.data.table.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorderAutoConfiguration;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DataTableToolCallbacksFactoryConfigurationTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            DataTableToolCallbacksFactoryConfiguration.class, ToolArtifactRecorderAutoConfiguration.class))
        .withUserConfiguration(DataTableAgentConfiguration.class, DataTableMcpContributorConfiguration.class)
        .withBean(WorkspaceFacade.class, () -> mock(WorkspaceFacade.class));

    @Test
    void testTheMcpServerGetsTheToolsWhenCopilotAndAiHubAreDisabled() {
        applicationContextRunner
            .withBean(WorkspaceDataTableFacade.class, () -> mock(WorkspaceDataTableFacade.class))
            .run(context -> {
                assertThat(context).hasSingleBean(DataTableToolCallbacksFactory.class);
                assertThat(context).doesNotHaveBean("dataTableAskSpringAIAgent");

                Map<String, McpServerToolCallbackContributor> contributors = context.getBeansOfType(
                    McpServerToolCallbackContributor.class);

                List<String> toolNames = new ArrayList<>();

                for (McpServerToolCallbackContributor contributor : contributors.values()) {
                    for (ToolCallback toolCallback : contributor.getToolCallbacks()) {
                        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                        toolNames.add(toolDefinition.name());
                    }
                }

                assertThat(toolNames).contains(
                    "listDataTables", "addDataTableRow", "createDataTable", "createDataTableFromCsv", "dropDataTable");
            });
    }

    @Test
    void testBacksOffWithoutTheDataTableFacade() {
        applicationContextRunner.run(
            context -> assertThat(context).doesNotHaveBean(DataTableToolCallbacksFactory.class));
    }
}
