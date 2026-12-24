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

package com.bytechef.automation.search;

/**
 * @author Ivica Cardic
 */
public enum SearchAssetType {

    AI_AGENT("AGENT_VIEW", false),
    API_COLLECTION("API_PLATFORM_VIEW", true),
    API_ENDPOINT("API_PLATFORM_VIEW", true),
    CONNECTION("CONNECTION_VIEW", true),
    DATA_SYNC("DATA_SYNC_VIEW", false),
    DATA_TABLE("DATA_TABLE_VIEW", true),
    DEPLOYMENT("DEPLOYMENT_VIEW", true),
    KNOWLEDGE_BASE("KNOWLEDGE_BASE_VIEW", true),
    KNOWLEDGE_BASE_DOCUMENT("KNOWLEDGE_BASE_VIEW", true),
    A2A_SERVER("A2A_VIEW", true),
    MCP_SERVER("MCP_VIEW", true),
    PROJECT("WORKFLOW_VIEW", false),
    WORKFLOW("WORKFLOW_VIEW", false),
    ASSET_FILE("ASSET_FILE_VIEW", true);

    private final boolean environmentBound;
    private final String viewScope;

    SearchAssetType(String viewScope, boolean environmentBound) {
        this.viewScope = viewScope;
        this.environmentBound = environmentBound;
    }

    public String getViewScope() {
        return viewScope;
    }

    public boolean isEnvironmentBound() {
        return environmentBound;
    }
}
