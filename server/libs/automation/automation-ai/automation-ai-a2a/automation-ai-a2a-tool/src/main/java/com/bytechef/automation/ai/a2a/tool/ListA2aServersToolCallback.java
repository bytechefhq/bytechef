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

package com.bytechef.automation.ai.a2a.tool;

import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aServerSummary;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public class ListA2aServersToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "listA2aServers";

    private static final String DESCRIPTION = """
        List the A2A servers of the current workspace. An A2A server exposes selected project workflows as skills
        that external agents call over the Agent2Agent protocol. Returns a JSON array of {id, name, description,
        environment, enabled, authenticationRequired} entries. Use it to resolve a server the user names to its
        numeric id.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {}
        }""";

    public ListA2aServersToolCallback(A2aServerToolSupport a2aServerToolSupport) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);
    }

    @Override
    protected List<A2aServerSummary> execute(String toolInput, long workspaceId) {
        return a2aServerToolSupport.getWorkspaceA2aServers(workspaceId)
            .stream()
            .map(A2aServerToolSupport::toA2aServerSummary)
            .toList();
    }
}
