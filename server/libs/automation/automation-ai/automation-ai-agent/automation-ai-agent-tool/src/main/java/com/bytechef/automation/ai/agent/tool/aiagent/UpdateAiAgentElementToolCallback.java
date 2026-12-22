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
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.exception.AbstractException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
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
public class UpdateAiAgentElementToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "updateAiAgentElement";

    private static final String DESCRIPTION =
        """
            Update an AI Agent element's parameters and/or connectionId: pass the element id from the agent's
            getAiAgent elements list. Only the fields you supply are changed; an omitted field keeps its current
            value. To reconfigure a TOOL's requiresApproval flag, pass the full parameters object with the
            updated value; parameters is replaced wholesale, not merged. A TOOL's new parameters must decide
            every required input again, as in addAiAgentElement: a fixed value in parameters.parameters or the
            input's name in parameters.modelFilledInputs, never both. getAiAgent shows an input the agent's LLM
            fills as a fromAi(...) expression in parameters.parameters; pass it back unchanged to keep it, or
            replace it with a fixed value. For an MCP server ("mcpClient"/"mcpTools") never requiresApproval:
            change readOnlyToolsPermission, writeToolsPermission or toolPermissions ("allow", "ask" or "block") in
            parameters.parameters, with "toolFilterType": "permissions", and pass knownReadOnlyTools back
            unchanged, because without it every tool counts as a write tool. Changing a TOOL to a component without a connection removes its
            connection. Returns the inputs the agent's LLM will fill (inputsTheModelFills) for new TOOL
            parameters.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "elementId": {"type": "integer", "description": "Element id"},
                "parameters": {"type": "object", "description": "New element parameters (replaces the existing map)"},
                "connectionId": {"type": "integer", "description": "New connection id"}
            },
            "required": ["elementId"]
        }""";

    private final AiAgentFacade aiAgentFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAiAgentElementToolCallback(AiAgentFacade aiAgentFacade) {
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
            UpdateAiAgentElementInput input = jsonMapper.readValue(toolInput, UpdateAiAgentElementInput.class);

            if (input.elementId() == null) {
                return toolError("elementId is required");
            }

            if (input.parameters() != null) {
                AiAgentElement element = aiAgentFacade.getAgentElement(input.elementId());

                String parametersError = AiAgentElementChecks.parametersError(element.getKind(), input.parameters());

                if (parametersError != null) {
                    return toolError(parametersError);
                }
            }

            aiAgentFacade.updateAgentElement(input.elementId(), input.parameters(), input.connectionId());

            Map<String, Object> result = new LinkedHashMap<>();

            result.put("updated", true);
            result.put("elementId", input.elementId());

            if (input.parameters() != null) {
                List<String> modelFilledInputNames = AiAgentElementChecks.getModelFilledInputNames(
                    aiAgentFacade.getAgentElement(input.elementId()));

                if (!modelFilledInputNames.isEmpty()) {
                    result.put("inputsTheModelFills", modelFilledInputNames);
                }
            }

            return writeResult(result);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return toolError(AiAgentElementChecks.getErrorDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(
                jsonMapper, UpdateAiAgentElementToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record UpdateAiAgentElementInput(
        Long elementId, @Nullable Map<String, Object> parameters, @Nullable Long connectionId) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, UpdateAiAgentElementToolCallback.class, TOOL_NAME, exception);
        }
    }
}
