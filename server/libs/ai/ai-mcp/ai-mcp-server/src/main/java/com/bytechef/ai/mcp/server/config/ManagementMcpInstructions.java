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
import java.util.List;

/**
 * @author Ivica Cardic
 */
final class ManagementMcpInstructions {

    static final String WORKFLOW_EDITOR_VIEWER_INSTRUCTION =
        "getWorkflow shows a workflow's canvas (find its id by name with listWorkflows or searchWorkflows)";

    private ManagementMcpInstructions() {
    }

    static String build(List<String> contributedInstructions, List<String> viewerInstructions) {
        List<String> paragraphs = new ArrayList<>();

        paragraphs.add(overview());
        paragraphs.addAll(contributedInstructions);
        paragraphs.add(search());

        if (!viewerInstructions.isEmpty()) {
            paragraphs.add(viewers(viewerInstructions));
        }

        return String.join("\n", paragraphs);
    }

    private static String overview() {
        return """
            ByteChef management server. Ordinary tools are deterministic CRUD; call them directly. \
            Tools that work within a workspace (listProjects, createProject, searchWorkflows without a \
            projectId, and the MCP server, deployment and knowledge-base tools) take a workspaceId, and several \
            also take an environment (DEVELOPMENT, STAGING or PRODUCTION). A workspace or Embedded API key \
            fixes the environment; otherwise ask the user which one to use and pass it on every such call. Call \
            listWorkspaces first to find the workspace id. Tools that take a project or workflow id act on \
            that object directly. An Embedded API key reaches only the Embedded integration and automation \
            tools and the component, task and documentation lookups, and has no workspace: start with \
            listIntegrations or listEmbeddedAutomations instead. A workspace API key reaches only the \
            automation tools and those lookups.""";
    }

    private static String search() {
        return """
            To find something, listProjects and listWorkflows take an optional query that matches names and \
            descriptions; searchWorkflows without a projectId searches the workflows of every project in a \
            workspace. getProject also reports publication state, the last version and deployments.""";
    }

    private static String viewers(List<String> viewerInstructions) {
        return "In clients that support MCP Apps these read-only tools render as a viewer: " +
            String.join("; ", viewerInstructions) +
            ". When the user asks to see, show, open or review one of these, call its tool rather than describing " +
            "it from memory; the client already displays the result, so reply with a short summary instead of " +
            "repeating the content.";
    }
}
