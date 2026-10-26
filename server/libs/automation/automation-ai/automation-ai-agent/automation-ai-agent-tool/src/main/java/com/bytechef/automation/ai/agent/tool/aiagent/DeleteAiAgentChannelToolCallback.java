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
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.exception.AbstractException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
public class DeleteAiAgentChannelToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "deleteAiAgentChannel";

    private static final String DESCRIPTION = """
        Delete a channel from an AI Agent: pass the agentId and the channel id from that agent's getAiAgent
        channels list; an id from another agent is rejected. The permanent
        chat and workflowCall channels cannot be deleted and this call is rejected for them. Always
        confirm with the user before calling, because the agent stops being reachable through this channel.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "agentId": {"type": "integer", "description": "Id of the agent the channel belongs to"},
                "channelId": {"type": "integer", "description": "Channel id to delete"}
            },
            "required": ["agentId", "channelId"]
        }""";

    private final AiAgentFacade aiAgentFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DeleteAiAgentChannelToolCallback(AiAgentFacade aiAgentFacade) {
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
            DeleteAiAgentChannelInput input = jsonMapper.readValue(toolInput, DeleteAiAgentChannelInput.class);

            if (input.channelId() == null) {
                return toolError("channelId is required");
            }

            if (input.agentId() == null) {
                return toolError("agentId is required");
            }

            String ownershipError =
                AiAgentOwnershipChecks.channelOwnershipError(aiAgentFacade, input.agentId(), input.channelId());

            if (ownershipError != null) {
                return toolError(ownershipError);
            }

            aiAgentFacade.deleteAgentChannel(input.channelId());

            return writeResult(Map.of("deleted", true, "channelId", input.channelId()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return toolError(ToolErrors.toUserFacingDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, DeleteAiAgentChannelToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record DeleteAiAgentChannelInput(Long agentId, Long channelId) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, DeleteAiAgentChannelToolCallback.class, TOOL_NAME, exception);
        }
    }
}
