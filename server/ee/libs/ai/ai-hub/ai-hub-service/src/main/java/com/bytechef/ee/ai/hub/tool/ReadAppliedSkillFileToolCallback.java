/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ReadAppliedSkillFileToolCallback implements ToolCallback {

    public static final String TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY = "bytechef.aiHub.appliedSkillIds";

    private static final String TOOL_NAME = "readAppliedSkillFile";

    private static final String DESCRIPTION =
        "Read a file of a skill the user applied to this turn, such as SKILL.md or a file under references/ or " +
            "scripts/.";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "skillId": {
                    "type": "number",
                    "description": "Id of a skill applied to this turn"
                },
                "path": {
                    "type": "string",
                    "description": "Path of the file inside the skill, such as SKILL.md or references/guide.md"
                }
            },
            "required": ["skillId", "path"]
        }""";

    private static final String NO_USER = "No user to read the skill as. Open this chat as a signed-in user.";

    private final AiHubAppliedSkillResolver aiHubAppliedSkillResolver;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ReadAppliedSkillFileToolCallback(AiHubAppliedSkillResolver aiHubAppliedSkillResolver) {
        this.aiHubAppliedSkillResolver = aiHubAppliedSkillResolver;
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
            ReadAppliedSkillFileInput input = JsonUtils.read(toolInput, ReadAppliedSkillFileInput.class);

            Long skillId = input.skillId();
            String path = input.path();

            if (skillId == null || path == null || path.isBlank()) {
                return ToolErrors.toolError("skillId and path are required");
            }

            List<Long> appliedSkillIds = appliedSkillIds(toolContext);

            if (!appliedSkillIds.contains(skillId)) {
                return ToolErrors.toolError(
                    "Skill " + skillId + " is not applied to this turn. Applied skill ids: " + appliedSkillIds);
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            if (invocationContext == null || invocationContext.userId() == null) {
                return ToolErrors.toolError(NO_USER);
            }

            return aiHubAppliedSkillResolver.readFile(skillId, path, invocationContext.userId());
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(ReadAppliedSkillFileToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static List<Long> appliedSkillIds(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return List.of();
        }

        Map<String, Object> context = toolContext.getContext();

        if (!(context.get(TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY) instanceof List<?> values)) {
            return List.of();
        }

        return values.stream()
            .filter(Long.class::isInstance)
            .map(Long.class::cast)
            .toList();
    }

    public record ReadAppliedSkillFileInput(@Nullable Long skillId, @Nullable String path) {
    }
}
