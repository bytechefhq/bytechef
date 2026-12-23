/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalResponsesTest {

    @Test
    void testTheReplyIsTakenOutOfTheEditorOutput() {
        assertThat(
            AiAgentEvalResponses.toText(
                Map.of("response", "It ships today.", "toolExecutions", List.of(Map.of("toolName", "search")))))
                    .isEqualTo("It ships today.");
    }

    @Test
    void testAStructuredReplyIsJson() {
        assertThat(AiAgentEvalResponses.toText(Map.of("category", "billing"))).isEqualTo("{\"category\":\"billing\"}");
        assertThat(AiAgentEvalResponses.toText(Map.of("response", "yes"))).isEqualTo("{\"response\":\"yes\"}");
    }

    @Test
    void testAPausedAgentFailsWithAReason() {
        assertThatThrownBy(() -> AiAgentEvalResponses.toText(new ActionContext.Suspend(Map.of(), null)))
            .hasMessageContaining("paused");
    }
}
