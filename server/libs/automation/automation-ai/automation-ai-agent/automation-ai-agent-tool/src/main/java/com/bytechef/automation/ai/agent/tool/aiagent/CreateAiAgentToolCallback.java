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

package com.bytechef.automation.ai.agent.tool.aiagent;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.exception.AbstractException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
public class CreateAiAgentToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "createAiAgent";

    private static final String DESCRIPTION = """
        Create a new AI Agent in the current workspace, inside an existing project (projectId) or a new project
        named after the agent. Only for a standalone AI Agent: when the user asks for a workflow, even a workflow
        that is an AI agent on chat with tools, memory or approvals, do not call this tool; create the workflow
        and build it (createProjectWorkflow, then buildWorkflow) instead. Supply a title (and optionally a
        description and a projectId). When the user names a project to put the agent in, create or find that
        project first and pass its id: never call createProject and createAiAgent in the same step, or the
        agent lands in a second project of its own.
        The agent starts with no MODEL, no tools, and only the two permanent channels (chat,
        workflowCall), so it cannot answer or be published until a MODEL element is added via
        addAiAgentElement. Add the MODEL right after this call, before you work on anything else.
        Returns the new agent's id, name (slugified from the title), title, projectId, and nextStep (what the
        agent still needs).""";

    private static final String NEXT_STEP =
        "This agent has no MODEL, so it cannot answer yet. Find a connection to the model provider and add a MODEL " +
            "element with addAiAgentElement before you work on anything else. If the user must choose or create the " +
            "connection first, ask for it now.";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "title": {"type": "string", "description": "Display title for the new agent"},
                    "description": {"type": "string", "description": "Optional human-readable description"},
                    "projectId": {"type": "integer", "description": "Optional id of an existing project to add the agent to. When omitted a new project named after the agent is created."}
                },
                "required": ["title"]
            }""";

    private final AiAgentFacade aiAgentFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateAiAgentToolCallback(AiAgentFacade aiAgentFacade) {
        this.aiAgentFacade = aiAgentFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            CreateAiAgentInput input = jsonMapper.readValue(toolInput, CreateAiAgentInput.class);

            if (StringUtils.isBlank(input.title())) {
                return toolError("title is required");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError("Workspace context unavailable - open this chat from the AI Hub of a workspace.");
            }

            AiAgentDTO agentDTO = aiAgentFacade.createAgent(
                input.title(), input.description(), workspaceId, input.projectId());

            return writeResult(
                new CreateAiAgentOutput(
                    agentDTO.agent()
                        .getId(),
                    agentDTO.agent()
                        .getName(),
                    agentDTO.agent()
                        .getTitle(),
                    agentDTO.projectId(), NEXT_STEP));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return toolError(ToolErrors.toUserFacingDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, CreateAiAgentToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record CreateAiAgentInput(String title, @Nullable String description, @Nullable Long projectId) {
    }

    public record CreateAiAgentOutput(Long id, String name, String title, long projectId, String nextStep) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, CreateAiAgentToolCallback.class, TOOL_NAME, exception);
        }
    }
}
