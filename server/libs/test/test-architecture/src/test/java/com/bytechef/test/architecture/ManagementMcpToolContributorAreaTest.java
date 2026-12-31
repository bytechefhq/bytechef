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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every management MCP tool contributor puts its tools in an area that an admin can switch off, unless it is one of the
 * Projects and workflows contributors, which stay on.
 *
 * @author Ivica Cardic
 */
class ManagementMcpToolContributorAreaTest {

    private static final Pattern CONTRIBUTOR_PATTERN = Pattern.compile(
        "McpServerToolCallbackContributor\\s+\\w+\\s*\\(|implements\\s+McpServerToolCallbackContributor");
    private static final Set<String> CORE_CONTRIBUTORS = Set.of(
        "BuildingRuleMcpContributorConfiguration", "CodeWorkflowViewerMcpContributorConfiguration",
        "CodeWorkflowWriteMcpContributorConfiguration",
        "CopilotAgentMcpContributorConfiguration", "DeploymentMcpContributorConfiguration",
        "EmbeddedMcpContributorConfiguration", "EmbeddedMcpServerMcpContributorConfiguration",
        "EmbeddedWorkflowExecutionMcpContributorConfiguration", "ProjectMcpContributorConfiguration",
        "ReportProblemMcpContributorConfiguration",
        "SearchDocsMcpContributorConfiguration", "WorkflowAuthoringMcpContributorConfiguration",
        "WorkflowExecutionViewerMcpContributorConfiguration");
    private static final String GET_TOOL_AREA = "getToolArea()";

    @Test
    void testEveryContributorDeclaresItsArea() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (Path sourcePath : getContributorSourcePaths()) {
            if (CORE_CONTRIBUTORS.contains(getClassName(sourcePath))) {
                continue;
            }

            String source = Files.readString(sourcePath);

            if (count(source, GET_TOOL_AREA) < countContributors(source)) {
                violations.add(sourcePath.toString());
            }
        }

        assertThat(violations)
            .as("Each management MCP tool contributor declares its area with getToolArea(), or is listed as a " +
                "Projects and workflows contributor.")
            .isEmpty();
    }

    @Test
    void testCoreContributorsExist() throws IOException {
        Set<String> foundCoreContributors = new TreeSet<>();

        for (Path sourcePath : getContributorSourcePaths()) {
            String className = getClassName(sourcePath);

            if (CORE_CONTRIBUTORS.contains(className)) {
                assertThat(Files.readString(sourcePath))
                    .as(className + " is a Projects and workflows contributor and declares no area")
                    .doesNotContain(GET_TOOL_AREA);

                foundCoreContributors.add(className);
            }
        }

        assertThat(foundCoreContributors).containsExactlyInAnyOrderElementsOf(CORE_CONTRIBUTORS);
    }

    private static int count(String source, String text) {
        int count = 0;
        int index = source.indexOf(text);

        while (index >= 0) {
            count++;

            index = source.indexOf(text, index + text.length());
        }

        return count;
    }

    private static int countContributors(String source) {
        Matcher matcher = CONTRIBUTOR_PATTERN.matcher(source);
        int count = 0;

        while (matcher.find()) {
            count++;
        }

        return count;
    }

    private static String getClassName(Path sourcePath) {
        String fileName = String.valueOf(sourcePath.getFileName());

        return fileName.substring(0, fileName.length() - ".java".length());
    }

    private static List<Path> getContributorSourcePaths() throws IOException {
        Path serverPath = ServerModule.getRootPath()
            .resolve("server");

        try (Stream<Path> paths = Files.walk(serverPath)) {
            List<Path> sourcePaths = paths
                .filter(path -> {
                    String pathString = path.toString();

                    return pathString.endsWith(".java") && pathString.contains("/src/main/java/") &&
                        !pathString.contains("/build/") && !pathString.contains("/ai-mcp-server-api/");
                })
                .toList();

            List<Path> contributorSourcePaths = new ArrayList<>();

            for (Path sourcePath : sourcePaths) {
                if (CONTRIBUTOR_PATTERN.matcher(Files.readString(sourcePath))
                    .find()) {

                    contributorSourcePaths.add(sourcePath);
                }
            }

            return contributorSourcePaths;
        }
    }
}
