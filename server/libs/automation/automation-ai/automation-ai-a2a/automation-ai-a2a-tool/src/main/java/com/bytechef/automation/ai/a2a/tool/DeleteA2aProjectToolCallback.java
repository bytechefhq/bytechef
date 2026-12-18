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

import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class DeleteA2aProjectToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "deleteA2aProject";

    private static final String DESCRIPTION = """
        Detach a project from an A2A server, removing all of its skills and the deployment the server runs them
        from. The project itself and the A2A server are kept. Supply a2aServerId and a2aProjectId (from
        getA2aServer). Confirm with the user before calling. Returns {a2aProjectId, deleted}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"},
                "a2aProjectId": {"type": "integer", "description": "Numeric A2A project id from getA2aServer"}
            },
            "required": ["a2aServerId", "a2aProjectId"]
        }""";

    private final A2aProjectFacade a2aProjectFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DeleteA2aProjectToolCallback(A2aProjectFacade a2aProjectFacade, A2aServerToolSupport a2aServerToolSupport) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aProjectFacade = a2aProjectFacade;
    }

    @Override
    protected DeleteA2aProjectOutput execute(String toolInput, long workspaceId) {
        DeleteA2aProjectInput input = JsonUtils.read(toolInput, DeleteA2aProjectInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");
        long a2aProjectId = requireId(input.a2aProjectId(), "a2aProjectId");

        a2aServerToolSupport.getWorkspaceA2aProject(workspaceId, a2aServerId, a2aProjectId);

        a2aProjectFacade.deleteA2aProject(a2aProjectId);

        return new DeleteA2aProjectOutput(a2aProjectId, true);
    }

    public record DeleteA2aProjectInput(@Nullable Long a2aServerId, @Nullable Long a2aProjectId) {
    }

    public record DeleteA2aProjectOutput(long a2aProjectId, boolean deleted) {
    }
}
