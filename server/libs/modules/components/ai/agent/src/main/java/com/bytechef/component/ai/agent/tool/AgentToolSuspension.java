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

import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ai.agent.guardrails.HumanToolResponses;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;

/**
 * The suspended agent conversation and the tool calls of one model round that are still waiting for a result.
 *
 * <p>
 * It is read from, and written in, the legacy single-call shape too, so a suspension stored before several calls could
 * be pending still resumes. One stored now resumes on an older server only when it has a single pending call; an older
 * server cannot read several.
 *
 * @author Ivica Cardic
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AgentToolSuspension(ConversationState conversation, List<PendingToolCall> pending) {

    public static final String CONTINUE_PARAMETER_KEY = "__BYTECHEF_AGENT_TOOL_SUSPENSION__";

    public AgentToolSuspension {
        Objects.requireNonNull(conversation, "The stored agent tool suspension has no conversation");
        Objects.requireNonNull(pending, "The stored agent tool suspension has no pending tool calls");

        if (pending.isEmpty()) {
            throw new IllegalArgumentException("The stored agent tool suspension has no pending tool calls");
        }

        pending = List.copyOf(pending);

        Set<String> toolCallIds = new HashSet<>();

        for (PendingToolCall pendingToolCall : pending) {
            if (!toolCallIds.add(pendingToolCall.toolCallId())) {
                throw new IllegalArgumentException(
                    "The stored agent tool suspension has the pending tool call '" + pendingToolCall.toolCallId() +
                        "' more than once");
            }

            // Only a sub-workflow batch suspends on several calls, and each of its results is matched by request id.
            if (pending.size() > 1 && pendingToolCall.requestId() == null) {
                throw new IllegalArgumentException(
                    "The pending tool call '" + pendingToolCall.toolCallId() + "' of a suspension with " +
                        pending.size() + " pending calls has no sub-workflow request id");
            }
        }

        for (PendingToolCall pendingToolCall : pending) {
            int suspendedResponseCount = countSuspendedResponses(
                conversation, pendingToolCall.toolCallId(), pendingToolCall.suspendedToolResult());

            if (suspendedResponseCount == 0) {
                throw new IllegalArgumentException(
                    "No suspended tool response with id '" + pendingToolCall.toolCallId() +
                        "' found in the stored conversation. Continuing would send the model the suspended tool " +
                        "result instead of the human's answer.");
            }

            if (suspendedResponseCount > 1) {
                throw new IllegalArgumentException(
                    "Found " + suspendedResponseCount + " suspended tool responses with id '" +
                        pendingToolCall.toolCallId() + "' in the stored conversation, so the human's answer cannot " +
                        "be matched to a single tool call.");
            }
        }
    }

    @JsonCreator
    static AgentToolSuspension fromJson(
        @JsonProperty("conversation") ConversationState conversation,
        @JsonProperty("pending") @Nullable List<PendingToolCall> pending,
        @JsonProperty("pendingToolCallId") @Nullable String pendingToolCallId,
        @JsonProperty("suspendedToolResult") @Nullable String suspendedToolResult,
        @JsonProperty("suspendedClusterElementCallId") @Nullable String suspendedClusterElementCallId,
        @JsonProperty("suspendedClusterElementWorkflowNodeName") @Nullable String suspendedClusterElementWorkflowNodeName) {

        if (pending != null) {
            return new AgentToolSuspension(conversation, pending);
        }

        // The legacy shape is read as leniently as before: a call ref with only one of its two parts set is dropped,
        // since it only names the recorded call of an approval, rather than failing the resume.
        boolean callRefComplete = suspendedClusterElementCallId != null &&
            suspendedClusterElementWorkflowNodeName != null;

        return new AgentToolSuspension(
            conversation,
            List.of(
                new PendingToolCall(
                    pendingToolCallId, suspendedToolResult, null,
                    callRefComplete ? suspendedClusterElementCallId : null,
                    callRefComplete ? suspendedClusterElementWorkflowNodeName : null)));
    }

    /**
     * Returns the only pending call, for the human and gated paths, which never suspend on several calls.
     */
    public PendingToolCall single() {
        if (pending.size() != 1) {
            throw new IllegalStateException(
                "Expected a single pending tool call but found " + pending.size() + " in the agent tool suspension");
        }

        return pending.getFirst();
    }

    /**
     * Returns the model's tool call of every pending call, in the order the model called them. Each call is taken from
     * the assistant entry of its own round: the one right before the tool entry that carries the call's suspended tool
     * result, since a provider may reuse a tool call id in another round. A pending call without such an assistant
     * entry is named after its suspended tool response and has no arguments.
     */
    public List<ConversationState.ToolCallEntry> findPendingToolCallEntries() {
        List<RoundToolCall> roundToolCalls = new ArrayList<>();

        for (PendingToolCall pendingToolCall : pending) {
            roundToolCalls.add(findRoundToolCall(pendingToolCall));
        }

        roundToolCalls.sort(
            Comparator.comparingInt(RoundToolCall::assistantEntryIndex)
                .thenComparingInt(RoundToolCall::toolCallIndex));

        List<ConversationState.ToolCallEntry> toolCallEntries = new ArrayList<>();

        for (RoundToolCall roundToolCall : roundToolCalls) {
            toolCallEntries.add(roundToolCall.toolCallEntry());
        }

        return toolCallEntries;
    }

    public List<Message> resumeConversation(String toolResult) {
        PendingToolCall pendingToolCall = single();

        return resumeConversation(Map.of(pendingToolCall.toolCallId(), toolResult));
    }

    public List<Message> resumeConversation(Map<String, String> toolResultsByToolCallId) {
        for (PendingToolCall pendingToolCall : pending) {
            if (!toolResultsByToolCallId.containsKey(pendingToolCall.toolCallId())) {
                throw new IllegalStateException(
                    "No result for the pending tool call '" + pendingToolCall.toolCallId() + "'");
            }
        }

        List<Message> messages = new ArrayList<>();

        for (Message message : conversation.toMessages()) {
            if (!(message instanceof ToolResponseMessage toolResponseMessage)) {
                messages.add(message);

                continue;
            }

            List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>();
            boolean carriesHumanResponse = false;

            for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                PendingToolCall matchingPendingToolCall = findPendingToolCall(toolResponse);

                if (matchingPendingToolCall == null) {
                    responses.add(toolResponse);

                    continue;
                }

                carriesHumanResponse = true;

                responses.add(
                    new ToolResponseMessage.ToolResponse(
                        toolResponse.id(), toolResponse.name(),
                        toolResultsByToolCallId.get(matchingPendingToolCall.toolCallId())));
            }

            ToolResponseMessage patchedToolResponseMessage = ToolResponseMessage.builder()
                .responses(responses)
                .metadata(toolResponseMessage.getMetadata())
                .build();

            // A single pending call is marked as the human's answer, as before batches; at a cap of 1 or in the legacy
            // shape that call may also be a sub-workflow. The results of several sub-workflows are never marked.
            if (carriesHumanResponse && pending.size() == 1) {
                patchedToolResponseMessage = HumanToolResponses.markHumanResponse(
                    patchedToolResponseMessage, single().toolCallId());
            }

            messages.add(patchedToolResponseMessage);
        }

        return messages;
    }

    // Legacy single-call shape, kept so older nodes can resume a single pending call; remove one release after #7891.
    @SuppressWarnings("PMD.UnusedPrivateMethod")
    @JsonProperty("pendingToolCallId")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private @Nullable String legacyPendingToolCallId() {
        return pending.size() == 1 ? pending.getFirst()
            .toolCallId() : null;
    }

    // Legacy single-call shape, kept so older nodes can resume a single pending call; remove one release after #7891.
    @SuppressWarnings("PMD.UnusedPrivateMethod")
    @JsonProperty("suspendedToolResult")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private @Nullable String legacySuspendedToolResult() {
        return pending.size() == 1 ? pending.getFirst()
            .suspendedToolResult() : null;
    }

    // Legacy single-call shape, kept so older nodes can resume a single pending call; remove one release after #7891.
    @SuppressWarnings("PMD.UnusedPrivateMethod")
    @JsonProperty("suspendedClusterElementCallId")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private @Nullable String legacySuspendedClusterElementCallId() {
        return pending.size() == 1 ? pending.getFirst()
            .clusterElementCallId() : null;
    }

    // Legacy single-call shape, kept so older nodes can resume a single pending call; remove one release after #7891.
    @SuppressWarnings("PMD.UnusedPrivateMethod")
    @JsonProperty("suspendedClusterElementWorkflowNodeName")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private @Nullable String legacySuspendedClusterElementWorkflowNodeName() {
        return pending.size() == 1 ? pending.getFirst()
            .workflowNodeName() : null;
    }

    private @Nullable PendingToolCall findPendingToolCall(ToolResponseMessage.ToolResponse toolResponse) {
        for (PendingToolCall pendingToolCall : pending) {
            if (pendingToolCall.toolCallId()
                .equals(toolResponse.id()) &&
                ToolSuspension.isSuspendedToolResult(
                    toolResponse.responseData(), pendingToolCall.suspendedToolResult())) {

                return pendingToolCall;
            }
        }

        return null;
    }

    private RoundToolCall findRoundToolCall(PendingToolCall pendingToolCall) {
        List<ConversationState.Entry> entries = conversation.messages();

        int toolEntryIndex = 0;
        ConversationState.ToolResponseEntry suspendedResponse = null;

        while (suspendedResponse == null && toolEntryIndex < entries.size()) {
            suspendedResponse = findSuspendedResponse(entries.get(toolEntryIndex), pendingToolCall);

            if (suspendedResponse == null) {
                toolEntryIndex++;
            }
        }

        if (suspendedResponse == null) {
            throw new IllegalStateException(
                "No suspended tool response with id '" + pendingToolCall.toolCallId() +
                    "' in the stored conversation");
        }

        if (toolEntryIndex > 0 &&
            entries.get(toolEntryIndex - 1) instanceof ConversationState.AssistantEntry assistantEntry) {

            List<ConversationState.ToolCallEntry> toolCalls = assistantEntry.toolCalls();

            for (int toolCallIndex = 0; toolCallIndex < toolCalls.size(); toolCallIndex++) {
                ConversationState.ToolCallEntry toolCallEntry = toolCalls.get(toolCallIndex);

                if (pendingToolCall.toolCallId()
                    .equals(toolCallEntry.id())) {

                    return new RoundToolCall(toolEntryIndex - 1, toolCallIndex, toolCallEntry);
                }
            }
        }

        return new RoundToolCall(
            Integer.MAX_VALUE, Integer.MAX_VALUE,
            new ConversationState.ToolCallEntry(
                pendingToolCall.toolCallId(), "function", suspendedResponse.name(), "{}"));
    }

    private static ConversationState.@Nullable ToolResponseEntry findSuspendedResponse(
        ConversationState.Entry entry, PendingToolCall pendingToolCall) {

        if (!(entry instanceof ConversationState.ToolEntry toolEntry)) {
            return null;
        }

        for (ConversationState.ToolResponseEntry toolResponseEntry : toolEntry.toolResponses()) {
            if (pendingToolCall.toolCallId()
                .equals(toolResponseEntry.id()) &&
                ToolSuspension.isSuspendedToolResult(
                    toolResponseEntry.responseData(), pendingToolCall.suspendedToolResult())) {

                return toolResponseEntry;
            }
        }

        return null;
    }

    private static int countSuspendedResponses(
        ConversationState conversation, String pendingToolCallId, String suspendedToolResult) {

        int suspendedResponseCount = 0;

        for (ConversationState.Entry entry : conversation.messages()) {
            if (!(entry instanceof ConversationState.ToolEntry toolEntry)) {
                continue;
            }

            for (ConversationState.ToolResponseEntry toolResponseEntry : toolEntry.toolResponses()) {
                if (pendingToolCallId.equals(toolResponseEntry.id()) &&
                    ToolSuspension.isSuspendedToolResult(toolResponseEntry.responseData(), suspendedToolResult)) {

                    suspendedResponseCount++;
                }
            }
        }

        return suspendedResponseCount;
    }

    private record RoundToolCall(
        int assistantEntryIndex, int toolCallIndex, ConversationState.ToolCallEntry toolCallEntry) {
    }
}
