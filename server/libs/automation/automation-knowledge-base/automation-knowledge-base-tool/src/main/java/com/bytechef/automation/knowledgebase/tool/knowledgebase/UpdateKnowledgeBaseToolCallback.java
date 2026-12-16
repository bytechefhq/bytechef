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

package com.bytechef.automation.knowledgebase.tool.knowledgebase;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class UpdateKnowledgeBaseToolCallback implements ToolCallback {

    static final String TOOL_NAME = "updateKnowledgeBase";

    private static final long DEFAULT_ENVIRONMENT_ORDINAL = 0L;

    private static final String DESCRIPTION = """
        Rename a knowledge base and/or change its description. Supply the knowledgeBaseId (from
        listKnowledgeBases) and at least one of name or description; a field you leave out keeps its current
        value, and documents and chunking settings are not changed. The knowledgeBaseId must belong to the current
        workspace.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "knowledgeBaseId": {"type": "integer", "description": "Knowledge base id obtained from listKnowledgeBases"},
                    "name": {"type": "string", "description": "Optional new name for the knowledge base"},
                    "description": {"type": "string", "description": "Optional new description; an empty string clears it"}
                },
                "required": ["knowledgeBaseId"]
            }""";

    private final WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateKnowledgeBaseToolCallback(WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade) {
        this.workspaceKnowledgeBaseFacade = workspaceKnowledgeBaseFacade;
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
            UpdateKnowledgeBaseInput input = JsonUtils.read(toolInput, UpdateKnowledgeBaseInput.class);

            if (StringUtils.isBlank(input.knowledgeBaseId())) {
                return toolError("knowledgeBaseId is required");
            }

            String name = input.name();
            String description = input.description();

            if (StringUtils.isBlank(name) && description == null) {
                return toolError("Supply at least one of name or description");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError("Workspace context unavailable - open this chat from the AI Hub of a workspace.");
            }

            long knowledgeBaseId;

            try {
                knowledgeBaseId = Long.parseLong(input.knowledgeBaseId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid knowledgeBaseId - must be a numeric id obtained from listKnowledgeBases");
            }

            long environmentId = resolveEnvironmentId(invocationContext);

            if (resolveKnowledgeBaseInWorkspace(knowledgeBaseId, workspaceId, environmentId) == null) {
                return toolError("Knowledge base " + input.knowledgeBaseId() + " not found in the current workspace.");
            }

            KnowledgeBase knowledgeBase = workspaceKnowledgeBaseFacade.getKnowledgeBase(knowledgeBaseId);

            if (StringUtils.isNotBlank(name)) {
                knowledgeBase.setName(name.trim());
            }

            if (description != null) {
                knowledgeBase.setDescription(StringUtils.trimToNull(description));
            }

            KnowledgeBase updatedKnowledgeBase = workspaceKnowledgeBaseFacade.updateKnowledgeBase(
                knowledgeBaseId, knowledgeBase);

            return writeResult(
                new UpdateKnowledgeBaseOutput(
                    true, String.valueOf(updatedKnowledgeBase.getId()), updatedKnowledgeBase.getName(),
                    updatedKnowledgeBase.getDescription()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(UpdateKnowledgeBaseToolCallback.class, TOOL_NAME, exception);
        }
    }

    private @Nullable KnowledgeBase resolveKnowledgeBaseInWorkspace(
        long knowledgeBaseId, long workspaceId, long environmentId) {

        List<KnowledgeBase> workspaceKnowledgeBases =
            workspaceKnowledgeBaseFacade.getWorkspaceKnowledgeBases(workspaceId, environmentId);

        return workspaceKnowledgeBases.stream()
            .filter(knowledgeBase -> knowledgeBase.getId() != null && knowledgeBase.getId() == knowledgeBaseId)
            .findFirst()
            .orElse(null);
    }

    private long resolveEnvironmentId(AgentToolInvocationContext invocationContext) {
        Long environmentId = invocationContext.environmentId();

        return environmentId != null ? environmentId : DEFAULT_ENVIRONMENT_ORDINAL;
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record UpdateKnowledgeBaseInput(
        String knowledgeBaseId, @Nullable String name, @Nullable String description) {
    }

    public record UpdateKnowledgeBaseOutput(
        boolean updated, String knowledgeBaseId, String name, @Nullable String description) {
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(UpdateKnowledgeBaseToolCallback.class, TOOL_NAME, exception);
        }
    }
}
