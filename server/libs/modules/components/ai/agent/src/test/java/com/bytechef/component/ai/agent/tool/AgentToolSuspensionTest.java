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

package com.bytechef.component.ai.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.guardrails.HumanToolResponses;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AgentToolSuspensionTest {

    private static final String HUMAN_ANSWER = "{\"approved\":true}";
    private static final String SUSPENDED_TOOL_RESULT = createSuspendedToolResult();

    @Test
    void testRequiresAConversationAndAPendingToolCallId() {
        ConversationState conversationState = ConversationState.from(List.of(new UserMessage("hi")));

        assertThatThrownBy(() -> new AgentToolSuspension(null,
            List.of(new PendingToolCall("call_1", SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("no conversation");
        assertThatThrownBy(() -> new AgentToolSuspension(conversationState,
            List.of(new PendingToolCall(null, SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("no pending tool call id");
        assertThatThrownBy(() -> new AgentToolSuspension(conversationState,
            List.of(new PendingToolCall("call_1", null, null, null, null))))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("no suspended tool result");
    }

    @Test
    void testReadsASuspensionStoredWithoutTheCall() {
        AgentToolSuspension stored = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_b", SUSPENDED_TOOL_RESULT, null, null, null)));

        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(stored), Object.class);

        json.remove("suspendedClusterElementCallId");
        json.remove("suspendedClusterElementWorkflowNodeName");

        AgentToolSuspension read = JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class);

        assertThat(read.single()
            .toolCallId()).isEqualTo("call_b");
        assertThat(read.single()
            .clusterElementCallId()).isNull();
        assertThat(read.single()
            .workflowNodeName()).isNull();
    }

    @Test
    void testKeepsTheNodesOfItsToolsAndReadsASuspensionStoredWithoutThem() {
        AgentToolSuspension stored = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_b", SUSPENDED_TOOL_RESULT, null, null, null)),
            Map.of("requestApproval", "tool_1"));

        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(stored), Object.class);

        AgentToolSuspension read = JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class);

        assertThat(read.toolWorkflowNodeNames()).containsExactly(Map.entry("requestApproval", "tool_1"));

        json.remove("toolWorkflowNodeNames");

        read = JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class);

        assertThat(read.toolWorkflowNodeNames()).isEmpty();
    }

    @Test
    void testResumeConversationReplacesOnlyTheSuspendedResponse() {
        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new SystemMessage("you are a helper"),
                    new UserMessage("please get approval"),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "otherTool", "kept"),
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_b", SUSPENDED_TOOL_RESULT, null, null, null)));

        List<Message> messages = agentToolSuspension.resumeConversation(HUMAN_ANSWER);

        assertThat(messages).hasSize(3);
        assertThat(messages.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(messages.get(1)).isInstanceOf(UserMessage.class);

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.get(2);

        assertThat(toolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("call_a", "otherTool", "kept"),
            new ToolResponseMessage.ToolResponse("call_b", "requestApproval", HUMAN_ANSWER));
    }

    @Test
    void testResumeConversationMarksTheHumanResponseForTheInputGuardrails() {
        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("please get approval"),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "otherTool", "kept"),
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_b", SUSPENDED_TOOL_RESULT, null, null, null)));

        List<Message> messages = agentToolSuspension.resumeConversation(HUMAN_ANSWER);

        assertThat(HumanToolResponses.getHumanResponseText(messages.get(0))).isNull();
        assertThat(HumanToolResponses.getHumanResponseText(messages.get(1))).isEqualTo(HUMAN_ANSWER);
    }

    @Test
    void testResumeConversationKeepsAnEarlierResponseWithTheSameIdThatIsNotSuspended() {
        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(new ToolResponseMessage.ToolResponse("call_a", "requestApproval", "earlier")),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, null, null)));

        List<Message> messages = agentToolSuspension.resumeConversation(HUMAN_ANSWER);

        assertThat(((ToolResponseMessage) messages.get(0)).getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("call_a", "requestApproval", "earlier"));
        assertThat(((ToolResponseMessage) messages.get(1)).getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("call_a", "requestApproval", HUMAN_ANSWER));
    }

    @Test
    void testResumeConversationPatchesTheSuspendedResponseWhenEveryToolCallHasAnEmptyId() {
        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    AssistantMessage.builder()
                        .content("")
                        .toolCalls(
                            List.of(
                                new AssistantMessage.ToolCall("", "function", "lookUpCustomer", "{}"),
                                new AssistantMessage.ToolCall("", "function", "requestApproval", "{}"),
                                new AssistantMessage.ToolCall("", "function", "sendEmail", "{}")))
                        .build(),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("", "lookUpCustomer", "{\"name\":\"Ann\"}"),
                        new ToolResponseMessage.ToolResponse("", "requestApproval", SUSPENDED_TOOL_RESULT),
                        new ToolResponseMessage.ToolResponse("", "sendEmail", "sent")))),
            List.of(new PendingToolCall("", SUSPENDED_TOOL_RESULT, null, null, null)));

        List<Message> messages = agentToolSuspension.resumeConversation(HUMAN_ANSWER);

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.get(1);

        assertThat(toolResponseMessage.getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("", "lookUpCustomer", "{\"name\":\"Ann\"}"),
            new ToolResponseMessage.ToolResponse("", "requestApproval", HUMAN_ANSWER),
            new ToolResponseMessage.ToolResponse("", "sendEmail", "sent"));
    }

    @Test
    void testConstructionThrowsWhenNoResponseMatches() {
        assertThatThrownBy(() -> new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new SystemMessage("you are a helper"),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "otherTool", "kept"),
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("missing_id", SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No suspended tool response with id 'missing_id'");
    }

    @Test
    void testConstructionThrowsWhenTheMatchingResponseIsNotSuspended() {
        assertThatThrownBy(() -> new AgentToolSuspension(
            ConversationState.from(
                List.of(toolResponseMessage(new ToolResponseMessage.ToolResponse("call_a", "otherTool", "kept")))),
            List.of(new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No suspended tool response with id 'call_a'");
    }

    @Test
    void testConstructionThrowsWhenMoreThanOneResponseMatches() {
        assertThatThrownBy(() -> new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("", "requestApproval", SUSPENDED_TOOL_RESULT),
                        new ToolResponseMessage.ToolResponse("", "askUserQuestion", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("", SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Found 2 suspended tool responses with id ''");
    }

    @Test
    void testConstructionThrowsWhenTheResponseCarriesAnotherSuspensionsResult() {
        assertThatThrownBy(() -> new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse(
                            "call_a", "requestApproval", createSuspendedToolResult())))),
            List.of(new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No suspended tool response with id 'call_a'");
    }

    @Test
    void testResumeConversationPutsEachResultUnderItsToolCallId() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();
        String suspendedToolResultC = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    new UserMessage("run three"),
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                        new ToolResponseMessage.ToolResponse("call_b", "flowB", suspendedToolResultB),
                        new ToolResponseMessage.ToolResponse("call_c", "flowC", suspendedToolResultC),
                        new ToolResponseMessage.ToolResponse("call_d", "other", "kept")))),
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, "marker_a", null, null),
                new PendingToolCall("call_b", suspendedToolResultB, "marker_b", null, null),
                new PendingToolCall("call_c", suspendedToolResultC, "marker_c", null, null)));

        List<Message> messages = agentToolSuspension.resumeConversation(
            Map.of("call_a", "result a", "call_b", "result b", "call_c", "result c"));

        assertThat(((ToolResponseMessage) messages.get(1)).getResponses()).containsExactly(
            new ToolResponseMessage.ToolResponse("call_a", "flowA", "result a"),
            new ToolResponseMessage.ToolResponse("call_b", "flowB", "result b"),
            new ToolResponseMessage.ToolResponse("call_c", "flowC", "result c"),
            new ToolResponseMessage.ToolResponse("call_d", "other", "kept"));
    }

    @Test
    void testResumeConversationFailsWhenAPendingCallHasNoResult() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                        new ToolResponseMessage.ToolResponse("call_b", "flowB", suspendedToolResultB)))),
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, "marker_a", null, null),
                new PendingToolCall("call_b", suspendedToolResultB, "marker_b", null, null)));

        assertThatThrownBy(() -> agentToolSuspension.resumeConversation(Map.of("call_a", "result a")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("call_b");
    }

    @Test
    void testRequiresAtLeastOnePendingCall() {
        ConversationState conversationState = ConversationState.from(List.of(new UserMessage("hi")));

        assertThatThrownBy(() -> new AgentToolSuspension(conversationState, List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no pending tool calls");
    }

    @Test
    void testSingleThrowsForSeveralCalls() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                        new ToolResponseMessage.ToolResponse("call_b", "flowB", suspendedToolResultB)))),
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, "marker_a", null, null),
                new PendingToolCall("call_b", suspendedToolResultB, "marker_b", null, null)));

        assertThatThrownBy(agentToolSuspension::single).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testReadsTheLegacySingleCallJson() {
        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(createSingleCallSuspension()), Object.class);

        json.remove("pending");

        AgentToolSuspension read = JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class);

        assertThat(read.pending()).hasSize(1);
        assertThat(read.single()
            .toolCallId()).isEqualTo("call_b");
        assertThat(read.single()
            .suspendedToolResult()).isEqualTo(SUSPENDED_TOOL_RESULT);
        assertThat(read.single()
            .clusterElementCallId()).isEqualTo("cluster_1");
        assertThat(read.single()
            .workflowNodeName()).isEqualTo("approval_1");
        assertThat(read.single()
            .requestId()).isNull();
    }

    @Test
    void testWritesTheLegacyFieldsForASingleCall() {
        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(createSingleCallSuspension()), Object.class);

        assertThat(json)
            .containsEntry("pendingToolCallId", "call_b")
            .containsEntry("suspendedToolResult", SUSPENDED_TOOL_RESULT)
            .containsEntry("suspendedClusterElementCallId", "cluster_1")
            .containsEntry("suspendedClusterElementWorkflowNodeName", "approval_1")
            .containsKey("pending");
    }

    @Test
    void testOmitsTheLegacyFieldsForSeveralCalls() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();

        AgentToolSuspension agentToolSuspension = new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                        new ToolResponseMessage.ToolResponse("call_b", "flowB", suspendedToolResultB)))),
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, "marker_a", null, null),
                new PendingToolCall("call_b", suspendedToolResultB, "marker_b", null, null)));

        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(agentToolSuspension), Object.class);

        assertThat(json)
            .containsKey("pending")
            .doesNotContainKeys(
                "pendingToolCallId", "suspendedToolResult", "suspendedClusterElementCallId",
                "suspendedClusterElementWorkflowNodeName");
        assertThat(JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class)).isEqualTo(agentToolSuspension);
    }

    @Test
    void testReadsLegacyJsonWithAHalfSetCallRefWithoutTheCallRef() {
        Map<String, Object> json = JsonUtils.readMap(JsonUtils.write(createSingleCallSuspension()), Object.class);

        json.remove("pending");
        json.remove("suspendedClusterElementWorkflowNodeName");

        AgentToolSuspension read = JsonUtils.read(JsonUtils.write(json), AgentToolSuspension.class);

        assertThat(read.single()
            .toolCallId()).isEqualTo("call_b");
        assertThat(read.single()
            .clusterElementCallId()).isNull();
        assertThat(read.single()
            .workflowNodeName()).isNull();
    }

    @Test
    void testRejectsTheSamePendingToolCallTwice() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();

        ConversationState conversationState = ConversationState.from(
            List.of(
                toolResponseMessage(
                    new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                    new ToolResponseMessage.ToolResponse("call_a", "flowB", suspendedToolResultB))));

        assertThatThrownBy(() -> new AgentToolSuspension(
            conversationState,
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, suspendedToolResultA, null, null),
                new PendingToolCall("call_a", suspendedToolResultB, suspendedToolResultB, null, null))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("more than once");
    }

    @Test
    void testRejectsSeveralPendingCallsWhenOneHasNoRequestId() {
        String suspendedToolResultA = createSuspendedToolResult();
        String suspendedToolResultB = createSuspendedToolResult();

        ConversationState conversationState = ConversationState.from(
            List.of(
                toolResponseMessage(
                    new ToolResponseMessage.ToolResponse("call_a", "flowA", suspendedToolResultA),
                    new ToolResponseMessage.ToolResponse("call_b", "requestApproval", suspendedToolResultB))));

        assertThatThrownBy(() -> new AgentToolSuspension(
            conversationState,
            List.of(
                new PendingToolCall("call_a", suspendedToolResultA, suspendedToolResultA, null, null),
                new PendingToolCall("call_b", suspendedToolResultB, null, null, null))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("call_b")
                    .hasMessageContaining("no sub-workflow request id");
    }

    @Test
    void testPendingToolCallRejectsABlankRequestId() {
        assertThatThrownBy(() -> new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, " ", null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("blank");
    }

    @Test
    void testPendingToolCallSetsTheCallRefTogether() {
        assertThatThrownBy(() -> new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, "cluster_1", null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, null, "approval_1"))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(new PendingToolCall("call_a", SUSPENDED_TOOL_RESULT, null, "cluster_1", "approval_1")
            .workflowNodeName()).isEqualTo("approval_1");
    }

    private static AgentToolSuspension createSingleCallSuspension() {
        return new AgentToolSuspension(
            ConversationState.from(
                List.of(
                    toolResponseMessage(
                        new ToolResponseMessage.ToolResponse("call_b", "requestApproval", SUSPENDED_TOOL_RESULT)))),
            List.of(new PendingToolCall("call_b", SUSPENDED_TOOL_RESULT, null, "cluster_1", "approval_1")));
    }

    private static ToolResponseMessage toolResponseMessage(ToolResponseMessage.ToolResponse... toolResponses) {
        return ToolResponseMessage.builder()
            .responses(List.of(toolResponses))
            .build();
    }

    private static String createSuspendedToolResult() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), Instant.now()));

        return ToolSuspension.suspendedToolResult(actionContext);
    }
}
