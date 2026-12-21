/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ReadAppliedSkillFileToolCallbackTest {

    private AiHubAppliedSkillResolver aiHubAppliedSkillResolver;
    private ReadAppliedSkillFileToolCallback readAppliedSkillFileToolCallback;

    @BeforeEach
    void beforeEach() {
        aiHubAppliedSkillResolver = mock(AiHubAppliedSkillResolver.class);
        readAppliedSkillFileToolCallback = new ReadAppliedSkillFileToolCallback(aiHubAppliedSkillResolver);
    }

    @Test
    void testDefinesTheTool() {
        assertThat(readAppliedSkillFileToolCallback.getToolDefinition()
            .name()).isEqualTo("readAppliedSkillFile");
    }

    @Test
    void testReadsFileOfAppliedSkill() {
        when(aiHubAppliedSkillResolver.readFile(1L, "references/a.md", 7L)).thenReturn("content");

        String result = readAppliedSkillFileToolCallback.call(
            "{\"skillId\": 1, \"path\": \"references/a.md\"}", toolContext(List.of(1L), 7L));

        assertThat(result).isEqualTo("content");
    }

    @Test
    void testRefusesSkillNotAppliedToTheTurn() {
        String result = readAppliedSkillFileToolCallback.call(
            "{\"skillId\": 2, \"path\": \"SKILL.md\"}", toolContext(List.of(1L, 3L), 7L));

        assertThat(result).contains("error")
            .contains("1")
            .contains("3");

        verifyNoInteractions(aiHubAppliedSkillResolver);
    }

    @Test
    void testRefusesWithoutUser() {
        String result = readAppliedSkillFileToolCallback.call(
            "{\"skillId\": 1, \"path\": \"SKILL.md\"}", toolContext(List.of(1L), null));

        assertThat(result).contains("error");

        verifyNoInteractions(aiHubAppliedSkillResolver);
    }

    @Test
    void testReturnsErrorTextWhenReadFails() {
        when(aiHubAppliedSkillResolver.readFile(1L, "missing.md", 7L))
            .thenThrow(new IllegalArgumentException("no such file"));

        String result = readAppliedSkillFileToolCallback.call(
            "{\"skillId\": 1, \"path\": \"missing.md\"}", toolContext(List.of(1L), 7L));

        assertThat(result).contains("error");
    }

    @Test
    void testReturnsErrorTextForMalformedInput() {
        String result = readAppliedSkillFileToolCallback.call("{\"skillId\": ", toolContext(List.of(1L), 7L));

        assertThat(result).contains("error");

        verifyNoInteractions(aiHubAppliedSkillResolver);
    }

    private static ToolContext toolContext(List<Long> appliedSkillIds, Long userId) {
        Map<String, Object> context = new HashMap<>();

        context.put(ReadAppliedSkillFileToolCallback.TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY, appliedSkillIds);

        if (userId != null) {
            context.put(AgentToolInvocationContext.TOOL_CONTEXT_USER_ID_KEY, userId);
        }

        return new ToolContext(context);
    }
}
