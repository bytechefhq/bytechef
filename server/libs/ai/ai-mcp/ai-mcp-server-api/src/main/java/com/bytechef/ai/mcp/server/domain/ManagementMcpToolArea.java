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

package com.bytechef.ai.mcp.server.domain;

/**
 * @author Ivica Cardic
 */
public enum ManagementMcpToolArea {

    CORE("Projects and workflows", "Projects, workflows, runs, deployments, connections and components."),
    AI_AGENTS("AI agents", "Agents, their evaluations and Agent Rules."),
    API_PLATFORM("API Platform", "Apps, API collections and API connectors."),
    BYTECHEF_APPS("In-app apps", "Apps run by ByteChef: their source and their preview."),
    ASSET_FILES("Asset files", "Files you upload for workflows to use."),
    DATA_TABLES("Data tables", "Data tables and their records."),
    KNOWLEDGE_BASES("Knowledge bases", "Knowledge bases and their documents."),
    DATA_SYNCS("Data syncs", "Data syncs and their runs."),
    MCP_AND_A2A_SERVERS("MCP and A2A servers", "The workspace MCP servers and A2A servers."),
    CUSTOM_COMPONENTS("Custom components", "Components you build and upload.");

    private final String description;
    private final String title;

    ManagementMcpToolArea(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public String getTitle() {
        return title;
    }

    public boolean isAlwaysOn() {
        return this == CORE;
    }
}
