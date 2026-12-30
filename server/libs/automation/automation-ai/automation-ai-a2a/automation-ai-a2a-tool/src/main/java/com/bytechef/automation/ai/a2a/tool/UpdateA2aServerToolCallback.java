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

import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aServerSummary;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class UpdateA2aServerToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "updateA2aServer";

    private static final String DESCRIPTION = """
        Update an A2A server's name, description, enabled state or authenticationRequired flag. Supply a2aServerId
        and at least one of the other fields; fields you omit stay unchanged. enabled=false takes the server
        offline for every calling agent. authenticationRequired=false lets any caller that knows the server URL
        call it without an API key, so confirm that with the user first. Returns the server as
        {id, name, description, environment, enabled, authenticationRequired} after the update.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"},
                "name": {"type": "string", "description": "New server name (optional)"},
                "description": {"type": "string", "description": "New server description (optional)"},
                "enabled": {"type": "boolean", "description": "Whether the server answers requests (optional)"},
                "authenticationRequired": {
                    "type": "boolean", "description": "Whether callers must send an API key (optional)"
                }
            },
            "required": ["a2aServerId"]
        }""";

    private final A2aServerFacade a2aServerFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateA2aServerToolCallback(
        A2aServerFacade a2aServerFacade, A2aServerToolSupport a2aServerToolSupport,
        ProjectDeploymentFacade projectDeploymentFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aServerFacade = a2aServerFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    protected A2aServerSummary execute(String toolInput, long workspaceId) {
        UpdateA2aServerInput input = JsonUtils.read(toolInput, UpdateA2aServerInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");
        String name = input.name();

        if (name != null && name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }

        if (name == null && input.description() == null && input.enabled() == null &&
            input.authenticationRequired() == null) {

            throw new IllegalArgumentException(
                "Supply at least one of name, description, enabled or authenticationRequired to update");
        }

        A2aServer a2aServer = a2aServerToolSupport.getWorkspaceA2aServer(workspaceId, a2aServerId);

        if (Boolean.TRUE.equals(input.enabled())) {
            for (A2aProject a2aProject : a2aServerToolSupport.getA2aProjects(a2aServerId)) {
                Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                    a2aProject.getProjectDeploymentId(), a2aServer.getEnvironment());

                if (approvalLockReasonOptional.isPresent()) {
                    throw new IllegalArgumentException(approvalLockReasonOptional.get());
                }
            }
        }

        a2aServer = a2aServerFacade.updateA2aServer(
            a2aServerId, name, input.description(), input.enabled(), input.authenticationRequired());

        return A2aServerToolSupport.toA2aServerSummary(a2aServer);
    }

    public record UpdateA2aServerInput(
        @Nullable Long a2aServerId, @Nullable String name, @Nullable String description, @Nullable Boolean enabled,
        @Nullable Boolean authenticationRequired) {
    }
}
