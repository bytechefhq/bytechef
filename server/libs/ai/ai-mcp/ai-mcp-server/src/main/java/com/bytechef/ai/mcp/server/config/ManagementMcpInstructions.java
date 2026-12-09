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

package com.bytechef.ai.mcp.server.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class ManagementMcpInstructions {

    private static final List<String> AGENT_TOOL_NAMES = List.of(
        "buildWorkflow", "importWorkflow", "authorSkill", "debugWorkflowExecution", "configureMcpServer");

    private static final List<String> AUTHORING_TOOL_NAMES = List.of(
        "updateWorkflow", "createProjectWorkflow", "getWorkflowBuildInstructions");

    private ManagementMcpInstructions() {
    }

    static String build(Collection<String> toolNames, List<String> contributedInstructions) {
        Set<String> names = Set.copyOf(toolNames);

        List<String> paragraphs = new ArrayList<>();

        paragraphs.add(overview());
        paragraphs.addAll(contributedInstructions);

        List<String> intelligentNames = new ArrayList<>();

        for (String agentToolName : AGENT_TOOL_NAMES) {
            if (names.contains(agentToolName)) {
                intelligentNames.add(agentToolName);
            }
        }

        if (!intelligentNames.isEmpty()) {
            paragraphs.add(intelligent(intelligentNames));
        }

        if (names.contains("buildWorkflow")) {
            paragraphs.add(buildWorkflow(names.containsAll(AUTHORING_TOOL_NAMES)));
        }

        if (names.contains("importWorkflow")) {
            paragraphs.add(importWorkflow());
        }

        if (names.contains("authorSkill")) {
            paragraphs.add(authorSkill());
        }

        paragraphs.add(search());

        return String.join("\n", paragraphs);
    }

    private static String overview() {
        return """
            ByteChef management server. Ordinary tools are deterministic CRUD; call them directly. \
            Tools that work within a workspace (listProjects, createProject, searchWorkflows without a \
            projectId, and the MCP server, deployment and knowledge-base tools) take a workspaceId, and several \
            also take an environment (DEVELOPMENT, STAGING or PRODUCTION). A workspace API key fixes the \
            environment; otherwise ask the user which one to use and pass it on every such call. Call \
            listWorkspaces first to find the workspace id. Tools that take a project or workflow id act on \
            that object directly.""";
    }

    private static String intelligent(List<String> intelligentNames) {
        return "Agent tools (" + String.join(", ", intelligentNames) + ") run an inner AI agent and may take "
            + "minutes; call them for judgment work, not for CRUD. Each call is independent and re-reads current "
            + "state (e.g. the workflow) rather than remembering earlier calls, so iterate by calling the tool "
            + "again with the next instruction and restate any context it still needs.";
    }

    private static String buildWorkflow(boolean authoringServed) {
        String text =
            """
                To have the server build a workflow: createProject (if needed) → buildWorkflow with a \
                plain-language instruction and the projectId for a new workflow or the workflowId for an \
                existing one. buildWorkflow runs a server-side AI model and needs an AI provider enabled""";

        if (authoringServed) {
            return text + "; if it reports none, author the workflow yourself.";
        }

        return text + ".";
    }

    private static String importWorkflow() {
        return """
            To import an external workflow (n8n, Make, Zapier, Workato): createProject (if needed) → \
            importWorkflow with the source definition and the projectId for a new workflow or the workflowId for \
            an existing one.""";
    }

    private static String authorSkill() {
        return """
            Skills are read-only through the ordinary tools; author or change a skill with authorSkill.""";
    }

    private static String search() {
        return """
            To find something, listProjects and listWorkflows take an optional query that matches names and \
            descriptions; searchWorkflows without a projectId searches the workflows of every project in a \
            workspace. getProject also reports publication state, the last version and deployments.""";
    }
}
