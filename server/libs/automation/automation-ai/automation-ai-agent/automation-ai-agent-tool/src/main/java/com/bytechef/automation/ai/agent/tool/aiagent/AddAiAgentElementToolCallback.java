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
import java.util.Set;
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
public class AddAiAgentElementToolCallback implements ToolCallback {

    private static final String TOOL_NAME = "addAiAgentElement";

    private static final Set<String> REFERENCE_KINDS = Set.of(
        AiAgentElement.KIND_KNOWLEDGE_BASE, AiAgentElement.KIND_SKILL, AiAgentElement.KIND_SUB_AGENT);

    private static final String DESCRIPTION =
        """
            Add a building-block element to an AI Agent. kind is one of:
            - MODEL: the LLM the agent runs on. Singleton, required before the agent can be published.
              parameters is {"provider": the model component's name such as "anthropic", "model": the model
              id, "parameters": optional model settings such as maxTokens}. When the provider publishes a
              list of its models, an id outside it is rejected and the error names the ids it has: pick one
              of those.
              connectionId is required: the id of a connection to the provider's component (find one with
              listConnections, or listConnectionsForComponent in the Copilot, or create it first); without it
              the agent cannot run.
            - TOOL: a tool the agent's LLM can call. Find it with searchAiAgentTools first, then pass
              parameters {"componentName", "componentVersion", "actionName"} exactly as it returned them,
              plus an optional "parameters" object of fixed tool inputs, an optional "modelFilledInputs" list
              of input names and an optional boolean "requiresApproval". Decide every input in the tool's
              requiredInputs from searchAiAgentTools: put the value the user gave in parameters.parameters;
              list its name in parameters.modelFilledInputs when the agent's LLM should choose it on every
              call, such as the message text; ask the user for any other value, such as the channel or
              recipient the tool sends to, instead of guessing it. Decide each input one way, never both, and
              use only the tool's own input names. An undecided required input is rejected; one that is not in
              requiredInputs uses its default or is filled by the LLM. referenceId is not used; connectionId
              is the tool component's connection when it needs one. A requiresApproval tool runs only after a human approves it, once the agent
              also has an APPROVAL_GATE element; approval requests go out over the agent's own channels, and for an
              agent with a schedule also to Approval Tasks, where an administrator decides them. Any other agent
              lists one there only when none of its channels can ask.
              For an MCP server (componentName "mcpClient", actionName "mcpTools") never requiresApproval: set
              the permission of each of its tools in parameters.parameters instead: {"toolFilterType":
              "permissions", "readOnlyToolsPermission": "allow", "writeToolsPermission": "ask",
              "toolPermissions": {"<tool name>": "allow", "ask" or "block"}}. These two group permissions are
              also what you get when you leave parameters.parameters out. "ask" needs no APPROVAL_GATE element:
              a person approves each call of those tools anyway, so do not add one for them. Leave
              knownReadOnlyTools out: it is filled from the server, and a tool that is not on it counts as a
              write tool.
            - SKILL: referenceId is the skill's id, found by name with searchAiAgentReferences. Multiple
              SKILL elements are aggregated into one skills tool (gated by settings.builtInTools.skills).
            - SUB_AGENT: referenceId is another AiAgent's id from listAiAgents, callable as a tool from this
              agent. Cycles (including self-reference) are rejected.
            - KNOWLEDGE_BASE: referenceId is the knowledge base id, found by name with
              searchAiAgentReferences, wired in as RAG. Repeatable, one per knowledge base.
            - CHAT_MEMORY: gives the agent persistent per-conversation memory. Singleton, no parameters.
            - APPROVAL_GATE: singleton; switches on approval for every requiresApproval TOOL (optional
              parameters approvalExpiresIn integer + approvalExpiresInUnit "HOURS"/"DAYS").
            - APPROVAL_TOOL: singleton, no parameters; gives the LLM its own "ask a human" tool, separate
              from the gate.
            Returns the new element's id and kind, and for a TOOL the inputs the agent's LLM will fill
            (inputsTheModelFills). To fix one of them instead, use updateAiAgentElement.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "agentId": {"type": "integer", "description": "AI Agent id"},
                    "kind": {
                        "type": "string",
                        "enum": ["MODEL", "TOOL", "SKILL", "SUB_AGENT", "KNOWLEDGE_BASE", "CHAT_MEMORY", "APPROVAL_GATE", "APPROVAL_TOOL"],
                        "description": "Element kind to add"
                    },
                    "referenceId": {"type": "integer", "description": "Referenced entity id (skill id for SKILL, agent id for SUB_AGENT, knowledge base id for KNOWLEDGE_BASE)"},
                    "parameters": {"type": "object", "description": "Element-specific configuration"},
                    "connectionId": {"type": "integer", "description": "Connection id, when the element needs one"}
                },
                "required": ["agentId", "kind"]
            }""";

    private final AiAgentFacade aiAgentFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AddAiAgentElementToolCallback(AiAgentFacade aiAgentFacade) {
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
            AddAiAgentElementInput input = jsonMapper.readValue(toolInput, AddAiAgentElementInput.class);

            if (input.agentId() == null) {
                return toolError("agentId is required");
            }

            if (StringUtils.isBlank(input.kind())) {
                return toolError("kind is required");
            }

            if (AiAgentElement.KIND_MODEL.equals(input.kind()) && input.connectionId() == null) {
                return toolError(
                    "A MODEL element requires connectionId, the id of a connection to the model provider's " +
                        "component; find one with listConnections (listConnectionsForComponent in the Copilot) " +
                        "or create it first");
            }

            String parametersError = AiAgentElementChecks.parametersError(input.kind(), input.parameters());

            if (parametersError != null) {
                return toolError(parametersError);
            }

            if (REFERENCE_KINDS.contains(input.kind()) && input.referenceId() == null) {
                return toolError(
                    "A " + input.kind() + " element requires referenceId; find it with " +
                        (AiAgentElement.KIND_SUB_AGENT.equals(input.kind())
                            ? "listAiAgents" : "searchAiAgentReferences"));
            }

            AiAgentElement element = aiAgentFacade.addAgentElement(
                input.agentId(), input.kind(), input.referenceId(), input.parameters(), input.connectionId());

            Map<String, Object> result = new LinkedHashMap<>();

            result.put("created", true);
            result.put("id", element.getId());
            result.put("kind", element.getKind());

            List<String> modelFilledInputNames = AiAgentElementChecks.getModelFilledInputNames(element);

            if (!modelFilledInputNames.isEmpty()) {
                result.put("inputsTheModelFills", modelFilledInputNames);
            }

            return writeResult(result);
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | AbstractException exception) {
            return toolError(AiAgentElementChecks.getErrorDetail(exception));
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, AddAiAgentElementToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record AddAiAgentElementInput(
        Long agentId, String kind, @Nullable Long referenceId, @Nullable Map<String, Object> parameters,
        @Nullable Long connectionId) {
    }

    private String writeResult(Object result) {
        try {
            return jsonMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, AddAiAgentElementToolCallback.class, TOOL_NAME, exception);
        }
    }
}
