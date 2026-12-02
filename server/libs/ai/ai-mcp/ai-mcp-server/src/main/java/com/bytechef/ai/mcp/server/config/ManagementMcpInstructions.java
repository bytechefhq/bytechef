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
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class ManagementMcpInstructions {

    static final int MAX_INSTRUCTIONS_LENGTH = 8192;

    static final List<String> INTELLIGENT_TOOL_NAMES = List.of(
        "buildWorkflow", "importWorkflow", "authorSkill", "debugWorkflowExecution", "configureMcpServer",
        "buildAiAgent");

    static final List<String> AI_AGENT_TOOL_NAMES = List.of(
        "listAiAgents", "getAiAgent", "createAiAgent", "updateAiAgent", "addAiAgentElement", "updateAiAgentElement",
        "deleteAiAgentElement", "addAiAgentChannel", "deleteAiAgentChannel", "updateAiAgentSettings",
        "searchAiAgentTools", "searchAiAgentReferences");

    static final List<String> MCP_SERVER_TOOL_NAMES = List.of(
        "createMcpServer", "createMcpProject", "updateMcpServer", "listMcpServers");

    static final List<String> AUTHORING_TOOL_NAMES = List.of(
        "updateWorkflow", "createProjectWorkflow", "getWorkflowBuildInstructions");

    static final List<String> CODE_WORKFLOW_TOOL_NAMES = List.of(
        "createCodeWorkflow", "getCodeWorkflowSource", "updateCodeWorkflowSource");

    static final List<String> VIEWER_TOOL_NAMES = List.of(
        "getWorkflow", "queryDataTable", "getAssetFileContent", "getCodeWorkflowSource", "getCustomComponentSource");

    static final List<String> WORKFLOW_WRITE_TOOL_NAMES = List.of(
        "updateWorkflow", "createProjectWorkflow", "deleteWorkflow");

    static final List<String> OPTIONAL_TOOL_NAMES = List.of(
        "searchComponents", "getActionDefinition", "searchTriggers", "getTriggerDefinition", "lookupPropertyOptions",
        "listConnections", "saveWorkflowTestConnection", "publishProject", "deployProject", "listWorkflows",
        "searchWorkflows", "listCodeWorkflows", "listCustomComponents", "deleteWorkflow");

    private ManagementMcpInstructions() {
    }

    static String build(Collection<String> toolNames) {
        Set<String> names = Set.copyOf(toolNames);

        List<String> paragraphs = new ArrayList<>();

        paragraphs.add(overview());

        boolean authoringServed = names.containsAll(AUTHORING_TOOL_NAMES);
        boolean codeWorkflowsServed = names.containsAll(CODE_WORKFLOW_TOOL_NAMES);

        if (authoringServed) {
            paragraphs.add(workflowSaveRule());
        }

        if (codeWorkflowsServed) {
            paragraphs.add(codeProjectRule(names));
        }

        boolean aiAgentsServed = names.containsAll(AI_AGENT_TOOL_NAMES);

        List<String> intelligentNames = registered(names, INTELLIGENT_TOOL_NAMES.toArray(String[]::new));

        if (!intelligentNames.isEmpty()) {
            paragraphs.add(intelligent(names, intelligentNames, authoringServed, aiAgentsServed));
        }

        if (authoringServed) {
            paragraphs.add(authoring(names));
        }

        if (aiAgentsServed) {
            paragraphs.add(aiAgents(names));
        }

        if (codeWorkflowsServed) {
            paragraphs.add(codeWorkflows(names));
        }

        paragraphs.add(search());

        if (VIEWER_TOOL_NAMES.stream()
            .anyMatch(names::contains)) {

            paragraphs.add(viewers(names));
        }

        if (names.containsAll(MCP_SERVER_TOOL_NAMES)) {
            paragraphs.add(mcpServers(names));
        }

        return String.join("\n", paragraphs);
    }

    private static String overview() {
        return """
            ByteChef management server. Ordinary tools are deterministic CRUD; call them directly. Tools that work \
            within a workspace take a workspaceId: call listWorkspaces first, and ask which workspace to use when \
            there are several. Many also take an environment (DEVELOPMENT, STAGING or PRODUCTION, default \
            DEVELOPMENT); use one environment for a whole build. Tools that take a project or workflow id act on \
            that object directly. Take every id from a list, search or read tool, never from a guess, and ask the \
            user before deleting anything.""";
    }

    private static String workflowSaveRule() {
        return """
            updateWorkflow, with the version getWorkflow returns, is the authoritative save of a workflow: errors \
            block the save, so fix every one and save again with the same version. It also refuses, each with a \
            reason and the problems, a workflow that changed since that version (read it again with getWorkflow and \
            redo the edit), a workflow that is not the project's DRAFT, a kind problem and a disallowed component. \
            Warnings, such as a missing connection, come back after a save.""";
    }

    private static String codeProjectRule(Set<String> names) {
        List<String> workflowWriteNames = registered(names, WORKFLOW_WRITE_TOOL_NAMES.toArray(String[]::new));

        StringBuilder text = new StringBuilder(
            "A code project changes only through getCodeWorkflowSource and updateCodeWorkflowSource with its version, "
                + "never a workflow tool");

        if (!workflowWriteNames.isEmpty()) {
            text.append(" (")
                .append(String.join(", ", workflowWriteNames))
                .append(")");
        }

        if (names.contains("deployProject")) {
            text.append(", even when deployProject offers a draftWorkflowId");
        }

        return text.append(".")
            .toString();
    }

    private static String authoring(Set<String> names) {
        List<String> steps = new ArrayList<>();

        steps.add("getWorkflowBuildInstructions for the definition format");

        List<String> lookups = registered(
            names, "searchComponents", "getActionDefinition", "searchTriggers", "getTriggerDefinition");

        if (!lookups.isEmpty()) {
            steps.add(
                "look up every component, action and trigger with " + String.join(", ", lookups)
                    + ", never guessing a name");
        }

        if (names.contains("lookupPropertyOptions")) {
            steps.add(
                "lookupPropertyOptions for the real options of a property whose definition shows lookupRequired "
                    + "(pass the connectionId of a connection in the build's workspace and environment)");
        }

        steps.add("createProjectWorkflow, keeping the workflow_id of its result");

        steps.add("getWorkflow for the definition and its version");

        steps.add("updateWorkflow with the whole definition and that version");

        if (names.contains("listConnections") && names.contains("saveWorkflowTestConnection")) {
            steps.add(
                "listConnections and saveWorkflowTestConnection to bind each step's connection (the user creates "
                    + "connections in the ByteChef UI)");
        }

        if (names.contains("publishProject")) {
            steps.add("publishProject when the user agrees");
        }

        return "To author a workflow yourself: createProject (if needed) → " + String.join(" → ", steps) + ".";
    }

    private static String intelligent(
        Set<String> names, List<String> intelligentNames, boolean authoringServed, boolean aiAgentsServed) {

        StringBuilder text = new StringBuilder("Intelligent tools (")
            .append(String.join(", ", intelligentNames))
            .append(") run an AI agent on the server, need an AI provider there and may take minutes: call them for ")
            .append("judgment work or when the user asks, not for CRUD. Each call is independent and re-reads ")
            .append("current state, so restate the context it needs every time.");

        List<String> uses = new ArrayList<>();

        if (names.contains("buildWorkflow")) {
            uses.add("buildWorkflow writes a workflow from a plain-language instruction");
        }

        if (names.contains("importWorkflow")) {
            uses.add("importWorkflow converts an n8n, Make, Zapier or Workato definition");
        }

        if (!uses.isEmpty()) {
            uses.set(
                uses.size() - 1,
                uses.getLast() + (uses.size() > 1 ? ", each" : "")
                    + " with the projectId for a new workflow or the workflowId for an existing one");
        }

        if (names.contains("buildAiAgent")) {
            uses.add(
                "buildAiAgent configures an AI Agent, with the projectId for a new agent or the aiAgentId for an "
                    + "existing one");
        }

        if (names.contains("authorSkill")) {
            uses.add("authorSkill authors or changes a skill, which the ordinary tools only read");
        }

        if (!uses.isEmpty()) {
            text.append(" ")
                .append(String.join("; ", uses))
                .append(".");
        }

        List<String> fallbacks = new ArrayList<>();

        if (authoringServed && names.contains("buildWorkflow")) {
            fallbacks.add("author the workflow yourself");
        }

        if (aiAgentsServed && names.contains("buildAiAgent")) {
            fallbacks.add("build the agent yourself with the agent tools");
        }

        if (!fallbacks.isEmpty()) {
            text.append(" If one reports that no provider is available, do not retry it: ")
                .append(String.join(", or ", fallbacks))
                .append(".");
        }

        return text.toString();
    }

    private static String aiAgents(Set<String> names) {
        StringBuilder text = new StringBuilder(
            """
                To build an AI Agent (a chat-first automation that runs on a model instead of a hand-built \
                workflow) yourself, agree on its outline with the user, then change one element at a time. \
                listAiAgents and createAiAgent take a workspaceId; getAiAgent returns the configuration with the \
                element and channel ids the later calls take; addAiAgentElement, updateAiAgentElement, \
                deleteAiAgentElement, addAiAgentChannel, deleteAiAgentChannel, updateAiAgent and \
                updateAiAgentSettings change it. searchAiAgentTools finds a TOOL element's componentName, \
                componentVersion and actionName, and searchAiAgentReferences a skill's or knowledge base's \
                referenceId. The MODEL element needs a connectionId""");

        if (names.contains("listConnections")) {
            text.append("; find one with listConnections");
        }

        text.append(".");

        if (names.contains("publishProject")) {
            text.append(" An agent is published by publishing its project with publishProject.");
        }

        return text.toString();
    }

    private static String codeWorkflows(Set<String> names) {
        StringBuilder text = new StringBuilder(
            """
                To write a code workflow (a project whose workflows are JavaScript or Python source, held by \
                ByteChef, with no build step): createCodeWorkflow(workspaceId, name, language JAVASCRIPT or PYTHON)\
                """);

        if (names.contains("listCodeWorkflows")) {
            text.append(", or listCodeWorkflows to find an existing one");
        }

        text.append(
            """
                 → getCodeWorkflowSource(projectId), which returns {projectId, language, source, version} → \
                updateCodeWorkflowSource(projectId, content, version) with that version, which returns {projectId, \
                version}. Always send version: a save based on a stale version is refused (read the source again), \
                and a source that does not load is refused with the loader's message.""");

        List<String> next = registered(names, "publishProject", "deployProject");

        if (!next.isEmpty()) {
            text.append(" Then ")
                .append(String.join(" and ", next))
                .append(", as for a visual workflow.");
        }

        return text.toString();
    }

    private static String search() {
        return """
            To find something: listProjects and listWorkflows take an optional query matching names and \
            descriptions, searchWorkflows without a projectId searches every project of a workspace, and \
            getProject reports publication state, the last version and deployments.""";
    }

    private static String viewers(Set<String> names) {
        List<String> viewers = new ArrayList<>();

        if (names.contains("getWorkflow")) {
            viewers.add("getWorkflow shows a workflow's canvas" + findHint(names, "listWorkflows", "searchWorkflows"));
        }

        if (names.contains("queryDataTable")) {
            viewers.add("queryDataTable shows the rows of a data table by its dataTableId");
        }

        if (names.contains("getAssetFileContent")) {
            viewers.add("getAssetFileContent shows the content of a text file by its id");
        }

        if (names.contains("getCodeWorkflowSource")) {
            viewers.add(
                "getCodeWorkflowSource shows the source of a code workflow project" +
                    findHint(names, "listCodeWorkflows"));
        }

        if (names.contains("getCustomComponentSource")) {
            viewers.add(
                "getCustomComponentSource shows the source of a custom component" +
                    findHint(names, "listCustomComponents"));
        }

        StringBuilder text = new StringBuilder("In clients that support MCP Apps these read-only tools render as a ")
            .append("viewer: ")
            .append(String.join("; ", viewers))
            .append(". When the user asks to see, show, open or review one of these, call its tool rather than ")
            .append("describing it from memory; the client already displays the result, so reply with a short ")
            .append("summary instead of repeating the content (without MCP Apps, quote only what the user asked ")
            .append("about).");

        List<String> unlistedNames = registered(names, "queryDataTable", "getAssetFileContent");

        if (!unlistedNames.isEmpty()) {
            text.append(" ")
                .append(String.join(" and ", unlistedNames))
                .append(unlistedNames.size() > 1 ? " take" : " takes")
                .append(" a workspaceId and an environment and no list tool finds the id; ask the user for it, ")
                .append("which the ByteChef UI shows.");
        }

        return text.toString();
    }

    private static String findHint(Set<String> names, String... lookupNames) {
        List<String> lookups = registered(names, lookupNames);

        return lookups.isEmpty() ? "" : " (find its id by name with " + String.join(" or ", lookups) + ")";
    }

    private static List<String> registered(Set<String> names, String... candidateNames) {
        return Arrays.stream(candidateNames)
            .filter(names::contains)
            .toList();
    }

    private static String mcpServers(Set<String> names) {
        boolean configureServed = names.contains("configureMcpServer");

        String mapping = configureServed
            ? "configureMcpServer(mcpServerId) to map each attached workflow's tool name, description and fromAi(...) "
                + "inputs"
            : "map each attached workflow's tool name, description and fromAi(...) inputs in the ByteChef UI before "
                + "enabling";

        return "To expose workflows over MCP: createMcpServer(name, environment), leaving enabled unset, since a "
            + "server with an unmapped workflow cannot be enabled → createMcpProject(mcpServerId, projectId, "
            + "projectVersion, workflowIds) to attach a published version's workflows → " + mapping
            + " → updateMcpServer(mcpServerId, enabled=true). An enable that fails naming unmapped workflows is that "
            + "guard working, not a bug: " + (configureServed ? "call configureMcpServer again" : "map them")
            + " and retry. listMcpServers finds a server's numeric id by name.";
    }
}
