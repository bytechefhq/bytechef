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

package com.bytechef.ai.copilot.subagent;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.tool.ask.SubAgentAskRelayToolCallback;
import com.bytechef.ai.tool.ask.SubAgentQuestionRenderer;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubAgentAskRelayEndToEndTest {

    private static final String SPECIALIST_SUMMARY = "Asked which agent the user meant.";

    private static final String VALID_ASK_INPUT = """
        {
            "questions": [
                {
                    "question": "Which agent did you mean?",
                    "header": "Agent",
                    "multiSelect": false,
                    "options": [
                        {"label": "Support", "description": "the support agent"},
                        {"label": "Sales", "description": "the sales agent"}
                    ]
                }
            ]
        }""";

    @Test
    void testDelegateReturnsTheQuestionPayloadWhenTheSpecialistAsks() {
        ToolCallback toolCallback = newToolCallback(true, SubAgentQuestionRenderer.JSON);

        String result = toolCallback.call("{\"request\": \"create an agent\"}");

        assertThat(result).contains("\"kind\":\"ask-user-question\"");
        assertThat(result).contains("Which agent did you mean?");
        assertThat(result).contains("\"delegateContext\":\"" + SPECIALIST_SUMMARY + "\"");
    }

    @Test
    void testDelegateReturnsTheSummaryWhenTheSpecialistAsksNothing() {
        ToolCallback toolCallback = newToolCallback(false, SubAgentQuestionRenderer.JSON);

        String result = toolCallback.call("{\"request\": \"create an agent\"}");

        assertThat(result).isEqualTo(SPECIALIST_SUMMARY);
    }

    @Test
    void testMcpSurfaceRendersTheQuestionAsNumberedPlainText() {
        ToolCallback toolCallback = newToolCallback(true, SubAgentQuestionRenderer.PLAIN_TEXT);

        String result = toolCallback.call("{\"request\": \"create an agent\"}");

        assertThat(result)
            .contains("Which agent did you mean?")
            .contains("1. Support: the support agent")
            .contains("2. Sales: the sales agent")
            .contains("call configureMcpServer again, restating the original request together with the chosen"
                + " answer")
            .contains("this agent does not carry anything over from the call that asked")
            .doesNotContain("\"kind\":\"ask-user-question\"");
    }

    @Test
    void testTheAskToolReturnsAStopInstructionToTheSpecialistNotThePayload() {
        StubSpecialist specialist = new StubSpecialist(true);

        newToolCallback(specialist, SubAgentQuestionRenderer.JSON).call("{\"request\": \"create an agent\"}");

        assertThat(specialist.askToolResult)
            .isNotNull()
            .doesNotContain("ask-user-question")
            .contains("Stop now and return a one-line summary");
    }

    @Test
    void testChannelIsUnboundAfterTheDelegationSoTheNextTurnStartsClean() {
        ToolCallback toolCallback = newToolCallback(true, SubAgentQuestionRenderer.JSON);

        toolCallback.call("{\"request\": \"create an agent\"}");

        assertThat(SubAgentAskChannelRelay.pending()).isNull();
    }

    private static ToolCallback newToolCallback(boolean specialistAsks, SubAgentQuestionRenderer questionRenderer) {
        return newToolCallback(new StubSpecialist(specialistAsks), questionRenderer);
    }

    private static ToolCallback newToolCallback(
        StubSpecialist specialist, SubAgentQuestionRenderer questionRenderer) {

        return new SubAgentAskRelayToolCallback(specialist, new SubAgentAskChannelRelay(), questionRenderer);
    }

    private static final class StubSpecialist implements ToolCallback {

        private final boolean specialistAsks;

        private @Nullable String askToolResult;

        private StubSpecialist(boolean specialistAsks) {
            this.specialistAsks = specialistAsks;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("configureMcpServer")
                .description("Manages MCP servers.")
                .inputSchema("{\"type\":\"object\"}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            if (specialistAsks) {
                SubAgentAskUserQuestionToolCallback askToolCallback = new SubAgentAskUserQuestionToolCallback();

                askToolResult = askToolCallback.call(VALID_ASK_INPUT, null);
            }

            return SPECIALIST_SUMMARY;
        }
    }
}
