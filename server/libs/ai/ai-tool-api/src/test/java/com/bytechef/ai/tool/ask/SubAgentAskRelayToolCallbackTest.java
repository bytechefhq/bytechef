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

package com.bytechef.ai.tool.ask;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubAgentAskRelayToolCallbackTest {

    private static final String QUESTION_ENVELOPE =
        """
            {"kind":"ask-user-question","awaitingAnswer":true,"questions":[{"question":"Which project?",\
            "options":[{"label":"Alpha","description":"the first"},{"label":"Beta","description":"the second"}]}]}""";

    @Test
    void testToolDefinitionIsTheDelegatesVerbatim() {
        FakeDelegate delegate = new FakeDelegate("buildWorkflow", "summary");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(null), SubAgentQuestionRenderer.JSON);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("buildWorkflow");
        assertThat(toolDefinition.description()).isEqualTo("delegate description");
        assertThat(toolDefinition.inputSchema()).isEqualTo(FakeDelegate.INPUT_SCHEMA);
    }

    @Test
    void testResultPassesThroughUnchangedWhenNoQuestionWasRaised() {
        FakeDelegate delegate = new FakeDelegate("buildWorkflow", "the specialist's answer");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(null), SubAgentQuestionRenderer.JSON);

        assertThat(toolCallback.call("{\"request\":\"go\"}")).isEqualTo("the specialist's answer");
        assertThat(delegate.lastToolInput).isEqualTo("{\"request\":\"go\"}");
    }

    @Test
    void testJsonRendererKeepsTheEnvelopeAndAddsTheSpecialistSummaryAsDelegateContext() {
        FakeDelegate delegate = new FakeDelegate(
            "buildWorkflow", "Created the draft. [saved workflow id=wf-1 projectId=7]");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.JSON);

        JsonNode resultJsonNode = JsonUtils.readTree(toolCallback.call("{\"request\":\"go\"}"));
        JsonNode envelopeJsonNode = JsonUtils.readTree(QUESTION_ENVELOPE);

        assertThat(resultJsonNode.get("kind")).isEqualTo(envelopeJsonNode.get("kind"));
        assertThat(resultJsonNode.get("questions")).isEqualTo(envelopeJsonNode.get("questions"));
        assertThat(resultJsonNode.get(SubAgentAskRelayToolCallback.DELEGATE_CONTEXT_KEY)
            .asString()).isEqualTo("Created the draft. [saved workflow id=wf-1 projectId=7]");
    }

    @Test
    void testPlainTextRendererKeepsTheSpecialistSummaryForTheFollowUpCall() {
        FakeDelegate delegate = new FakeDelegate(
            "buildWorkflow", "Created the draft. [saved workflow id=wf-1 projectId=7]");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.PLAIN_TEXT);

        assertThat(toolCallback.call("{\"request\":\"go\"}"))
            .contains("Which project?")
            .contains("What buildWorkflow established before asking (pass it back on the follow-up call): "
                + "Created the draft. [saved workflow id=wf-1 projectId=7]");
    }

    @Test
    void testPlainTextRendererFormatsTheEnvelopeAsNumberedOptions() {
        FakeDelegate delegate = new FakeDelegate("configureMcpServer", "I asked the user something");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.PLAIN_TEXT);

        String result = toolCallback.call("{\"request\":\"go\"}");

        assertThat(result)
            .contains("The configureMcpServer agent needs a decision before continuing:")
            .contains("Which project?")
            .contains("1. Alpha: the first")
            .contains("2. Beta: the second")
            .contains("call configureMcpServer again, restating the original request together with the chosen"
                + " answer")
            .contains("this agent does not carry anything over from the call that asked");
    }

    @Test
    void testARaisedQuestionMarksThePendingQuestionSignal() {
        FakeDelegate delegate = new FakeDelegate("buildWorkflow", "I asked the user something");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.PLAIN_TEXT);

        Map<String, Object> context = SubAgentPendingQuestionSignal.withSignal(Map.of());

        toolCallback.call("{\"request\":\"go\"}", new ToolContext(context));

        assertThat(SubAgentPendingQuestionSignal.isPending(context)).isTrue();
    }

    @Test
    void testAnAnsweredCallLeavesThePendingQuestionSignalUnset() {
        FakeDelegate delegate = new FakeDelegate("buildWorkflow", "the specialist's answer");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(null), SubAgentQuestionRenderer.PLAIN_TEXT);

        Map<String, Object> context = SubAgentPendingQuestionSignal.withSignal(Map.of());

        toolCallback.call("{\"request\":\"go\"}", new ToolContext(context));

        assertThat(SubAgentPendingQuestionSignal.isPending(context)).isFalse();
    }

    @Test
    void testPlainTextRendererAppendsAnErrorShapedResultToTheQuestion() {
        FakeDelegate delegate = new FakeDelegate(
            "configureMcpServer", "{\"error\":\"configureMcpServer failed (AccessDeniedException)\"}");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.PLAIN_TEXT);

        String result = toolCallback.call("{\"request\":\"go\"}");

        assertThat(result)
            .contains("The configureMcpServer agent needs a decision before continuing:")
            .contains("also reported an error on the call that asked")
            .contains("AccessDeniedException");
    }

    @Test
    void testJsonRendererKeepsTheEnvelopeByteIdenticalDespiteAnErrorShapedResult() {
        FakeDelegate delegate = new FakeDelegate(
            "configureMcpServer", "{\"error\":\"configureMcpServer failed (AccessDeniedException)\"}");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.JSON);

        assertThat(toolCallback.call("{\"request\":\"go\"}")).isEqualTo(QUESTION_ENVELOPE);
    }

    @Test
    void testPlainTextRendererDoesNotTreatAnOrdinaryResultMentioningErrorAsAFailure() {
        FakeDelegate delegate = new FakeDelegate(
            "configureMcpServer", "I asked the user something after fixing an error in the mapping");

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(QUESTION_ENVELOPE), SubAgentQuestionRenderer.PLAIN_TEXT);

        assertThat(toolCallback.call("{\"request\":\"go\"}"))
            .doesNotContain("also reported an error on the call that asked");
    }

    @Test
    void testNullDelegateResultBecomesAToolError() {
        FakeDelegate delegate = new FakeDelegate("writeScript", null);

        SubAgentAskRelayToolCallback toolCallback = new SubAgentAskRelayToolCallback(
            delegate, new FakeRelay(null), SubAgentQuestionRenderer.JSON);

        assertThat(toolCallback.call("{\"request\":\"go\"}")).contains("writeScript subagent returned null");
    }

    private static final class FakeRelay implements SubAgentAskRelay {

        private final @Nullable String pendingQuestion;

        private FakeRelay(@Nullable String pendingQuestion) {
            this.pendingQuestion = pendingQuestion;
        }

        @Override
        public ToolCallback askUserQuestionToolCallback() {
            return new FakeDelegate("askUserQuestion", "unused");
        }

        @Override
        public <T> AskOutcome<T> runWithChannel(Supplier<T> supplier) {
            return new AskOutcome<>(supplier.get(), pendingQuestion);
        }
    }

    private static final class FakeDelegate implements ToolCallback {

        private static final String INPUT_SCHEMA = "{\"type\":\"object\"}";

        private final String name;
        private final @Nullable String result;

        private @Nullable String lastToolInput;

        private FakeDelegate(String name, @Nullable String result) {
            this.name = name;
            this.result = result;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name(name)
                .description("delegate description")
                .inputSchema(INPUT_SCHEMA)
                .build();
        }

        @Override
        @SuppressWarnings("NullAway")
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        @SuppressWarnings("NullAway")
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            lastToolInput = toolInput;

            return result;
        }
    }
}
