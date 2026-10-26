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
public class UpdateAiAgentToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "updateAiAgent";

    private static final String DESCRIPTION = """
        Update an AI Agent's title, description, instructions and/or settings. instructions is the agent's system
        prompt text: the persona and behaviour the model follows on every turn. Only the fields you
        supply are changed; omitted fields keep their current value (there is no way to clear a field to
        empty through this tool). Every mutating call regenerates the agent's draft workflow; the
        change is live in the test-chat panel immediately, but is only visible to deployed
        channels after the agent's project is published with publishProject.
        settings, when given, replaces the agent's whole settings object. Top level: streamResponse (default ON),
        where ON runs the agent's aiAgent/v1/streamChat action, sending the reply back token by token; OFF runs
        aiAgent/v1/chat, sending it once complete. Beside it, builtInTools, a set of on/off switches for the
        platform's built-in agent tools: askUserQuestion (default ON), autoMemory (default ON), skills (default
        ON, gates the SKILL elements aggregate), skillManagement (default ON, the five
        create/update/delete/append/removeFile skill-authoring tools), webSearch (default OFF). Web search picks
        its source with webSearchProvider: BRAVE (the default), FIRECRAWL (both of which need
        webSearchConnectionId set to publish), or NATIVE, the model provider's own search, which takes no
        connection and only works on a model provider that supports it (anthropic). This REPLACES the entire
        settings object, not a per-key merge, so always include every key you want to keep, not just the ones
        you're changing. Example: {"streamResponse": false, "builtInTools": {"webSearch": true,
        "webSearchProvider": "FIRECRAWL", "webSearchConnectionId": 42}}. Any key you omit resets to its
        documented default.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "id": {"type": "integer", "description": "AI Agent id"},
                    "title": {"type": "string", "description": "New display title"},
                    "description": {"type": "string", "description": "New human-readable description"},
                    "instructions": {"type": "string", "description": "New system prompt text"},
                    "settings": {
                        "type": "object",
                        "description": "The full settings object to save, e.g. {\\"streamResponse\\": true, \\"builtInTools\\": {...}}"
                    }
                },
                "required": ["id"]
            }""";

    private final AiAgentFacade aiAgentFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAiAgentToolCallback(AiAgentFacade aiAgentFacade) {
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
            UpdateAiAgentInput input = jsonMapper.readValue(toolInput, UpdateAiAgentInput.class);

            if (input.id() == null) {
                return toolError("id is required");
            }

            boolean agentFieldsGiven =
                input.title() != null || input.description() != null || input.instructions() != null;

            if (!agentFieldsGiven && input.settings() == null) {
                return toolError("Supply title, description, instructions or settings");
            }

            if (agentFieldsGiven) {
                aiAgentFacade.updateAgent(input.id(), input.title(), input.description(), input.instructions());
            }

            if (input.settings() != null) {
                aiAgentFacade.updateAgentSettings(input.id(), input.settings());
            }

            return writeResult(Map.of("updated", true, "id", input.id()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return toolError(ToolErrors.toUserFacingDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, UpdateAiAgentToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record UpdateAiAgentInput(
        Long id, @Nullable String title, @Nullable String description, @Nullable String instructions,
        @Nullable Map<String, Object> settings) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, UpdateAiAgentToolCallback.class, TOOL_NAME, exception);
        }
    }
}
