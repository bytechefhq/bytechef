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

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ToolModuleDependencyTest {

    private static final Map<String, ToolReuse> TOOL_REUSES = Map.of(
        "automation-ai-tool",
        new ToolReuse(
            Set.of("platform-ai-skill-tool", "platform-ai-tool"),
            "Puts the skill, documentation search and problem report tools on the management MCP server."),
        "automation-configuration-tool",
        new ToolReuse(
            Set.of("platform-ai-skill-tool", "platform-component-tool", "platform-workflow-tool"),
            "Assembles the workflow, code, script, converter and skill Copilots from the shared skill, component, " +
                "task and workflow tools."),
        "automation-connection-tool",
        new ToolReuse(
            Set.of("platform-component-tool", "platform-workflow-tool"),
            "Puts the workflow authoring tools on the management MCP server and scopes the connection and property " +
                "pickers to a workspace."),
        "automation-data-sync-tool",
        new ToolReuse(
            Set.of("platform-component-tool"),
            "Assembles the Data Sync Copilot, which looks up components with the shared component tools."),
        "automation-workflow-execution-tool",
        new ToolReuse(
            Set.of("automation-configuration-tool", "platform-component-tool", "platform-workflow-tool"),
            "Assembles the execution Copilot, which repairs the workflow of a failed run with the project workflow, " +
                "component, task and workflow tools."),
        "embedded-configuration-tool",
        new ToolReuse(
            Set.of("automation-configuration-tool", "platform-component-tool", "platform-workflow-tool"),
            "Assembles the Embedded workflow Copilot on the Automation workflow editor agent and puts the connected " +
                "user workflow tools on the management MCP server."),
        "embedded-workflow-execution-tool",
        new ToolReuse(
            Set.of("embedded-configuration-tool", "platform-component-tool", "platform-workflow-tool"),
            "Assembles the Embedded execution Copilot, which repairs the workflow of a failed run with the " +
                "integration workflow, component, task and workflow tools."),
        "platform-component-tool",
        new ToolReuse(
            Set.of("platform-workflow-tool"),
            "TaskTools describes task dispatchers next to component actions and reads them from TaskDispatcherTools."));

    @Test
    void testOnlyAppsIncludeToolModules() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (ServerModule serverModule : ServerModule.readAll()) {
            if (serverModule.isApp()) {
                continue;
            }

            ToolReuse toolReuse = TOOL_REUSES.get(serverModule.name());

            for (String toolModuleName : getDependencyNames(serverModule, "-tool")) {
                if (toolReuse == null || !toolReuse.toolModuleNames.contains(toolModuleName)) {
                    violations.add(serverModule.projectPath() + " -> " + toolModuleName);
                }
            }
        }

        assertThat(violations)
            .as("Only apps include -tool modules. Move what is shared to an -api module.")
            .isEmpty();
    }

    @Test
    void testToolModulesDoNotDependOnServiceModules() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (ServerModule serverModule : ServerModule.readAll()) {
            String name = serverModule.name();

            if (name.endsWith("-tool")) {
                for (String serviceModuleName : getDependencyNames(serverModule, "-service")) {
                    violations.add(serverModule.projectPath() + " -> " + serviceModuleName);
                }
            }
        }

        assertThat(violations)
            .as("A -tool module uses a -service module only through its -api module.")
            .isEmpty();
    }

    @Test
    void testEveryToolReuseIsStillNeeded() throws IOException {
        List<ServerModule> serverModules = ServerModule.readAll();

        TOOL_REUSES.forEach((name, toolReuse) -> {
            Set<String> toolModuleNames = new TreeSet<>();

            for (ServerModule serverModule : serverModules) {
                if (name.equals(serverModule.name())) {
                    toolModuleNames.addAll(getDependencyNames(serverModule, "-tool"));
                }
            }

            assertThat(toolModuleNames)
                .as("%s no longer needs an exception it has. Its reason was: %s", name, toolReuse.reason)
                .containsAll(toolReuse.toolModuleNames);
        });
    }

    private static Set<String> getDependencyNames(ServerModule serverModule, String suffix) {
        Set<String> dependencyNames = new TreeSet<>();

        for (String dependency : serverModule.dependencies()) {
            String dependencyName = ServerModule.getName(dependency);

            if (dependencyName.endsWith(suffix)) {
                dependencyNames.add(dependencyName);
            }
        }

        return dependencyNames;
    }

    private record ToolReuse(Set<String> toolModuleNames, String reason) {
    }
}
