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

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aProjectSummary;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aServerSummary;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class GetA2aServerToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "getA2aServer";

    private static final String DESCRIPTION = """
        Read one A2A server of the current workspace: its settings and the projects attached to it, each with the
        workflows it exposes as skills. Returns {server: {id, name, description, environment, enabled,
        authenticationRequired}, projects: [{a2aProjectId, projectId, projectName, projectVersion, skills:
        [{a2aProjectWorkflowId, a2aProjectId, workflowId, workflowLabel, enabled, skillName, skillDescription}]}]}.
        A blank skillName or skillDescription means the skill falls back to the workflow's own label and
        description.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"}
            },
            "required": ["a2aServerId"]
        }""";

    public GetA2aServerToolCallback(A2aServerToolSupport a2aServerToolSupport) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);
    }

    @Override
    protected GetA2aServerOutput execute(String toolInput, long workspaceId) {
        GetA2aServerInput input = JsonUtils.read(toolInput, GetA2aServerInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");

        A2aServer a2aServer = a2aServerToolSupport.getWorkspaceA2aServer(workspaceId, a2aServerId);

        return new GetA2aServerOutput(
            A2aServerToolSupport.toA2aServerSummary(a2aServer),
            a2aServerToolSupport.getA2aProjectSummaries(a2aServerId));
    }

    public record GetA2aServerInput(@Nullable Long a2aServerId) {
    }

    @SuppressFBWarnings("EI")
    public record GetA2aServerOutput(A2aServerSummary server, List<A2aProjectSummary> projects) {
    }
}
