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

package com.bytechef.component.ai.agent.spring.graph;

import com.bytechef.component.ai.agent.spring.graph.AgentRunState.GroupRun;
import com.bytechef.component.ai.agent.spring.graph.AgentRunState.MemberRun;
import com.bytechef.component.ai.agent.tool.ConversationState;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * @author Ivica Cardic
 */
public class AgentRunJournal {

    private static final String NO_ROUTE = "";

    private final @Nullable AgentRunCheckpoint checkpoint;
    private volatile @Nullable ConversationState conversation;
    private final Map<String, ConversationState> deferredConversations = new ConcurrentHashMap<>();
    private final AtomicReference<@Nullable RuntimeException> failureReference = new AtomicReference<>();
    private final Map<String, GroupRun> groupRuns = new ConcurrentHashMap<>();
    private final Map<String, MemberRun> memberRuns = new ConcurrentHashMap<>();
    private final @Nullable String resumedRun;
    private final Map<String, String> routes = new ConcurrentHashMap<>();
    private final AtomicReference<@Nullable String> suspendingRun = new AtomicReference<>();

    @SuppressFBWarnings("EI2")
    public AgentRunJournal(@Nullable AgentRunState agentRunState, @Nullable AgentRunCheckpoint checkpoint) {
        this.checkpoint = checkpoint;

        this.resumedRun = agentRunState == null ? null : agentRunState.pausedRun();

        if (agentRunState == null) {
            return;
        }

        this.conversation = agentRunState.conversation();
        this.deferredConversations.putAll(agentRunState.deferredConversations());
        this.groupRuns.putAll(agentRunState.groupRuns());
        this.memberRuns.putAll(agentRunState.memberRuns());
        this.routes.putAll(agentRunState.routes());

        this.suspendingRun.set(agentRunState.pausedRun());
    }

    public void deferRun(String runId, ConversationState conversationState) {
        deferredConversations.put(runId, conversationState);
    }

    public void saveDeferredRuns() {
        saveCheckpoint();
    }

    public @Nullable ConversationState fetchDeferredConversation(String runId) {
        return deferredConversations.get(runId);
    }

    boolean isPaused(String runId) {
        return runId.equals(resumedRun) || deferredConversations.containsKey(runId);
    }

    public boolean reserveSuspend(String runId) {
        return suspendingRun.compareAndSet(null, runId) || runId.equals(suspendingRun.get());
    }

    public AgentRunState toState(String pausedRun) {
        ConversationState conversationState = conversation;

        if (conversationState == null) {
            throw new IllegalStateException("The Spring Agent has not started");
        }

        return new AgentRunState(
            conversationState, Map.copyOf(deferredConversations), Map.copyOf(groupRuns), Map.copyOf(memberRuns),
            pausedRun, Map.copyOf(routes));
    }

    @Nullable
    GroupRun fetchGroupRun(String runId) {
        return groupRuns.get(runId);
    }

    @Nullable
    MemberRun fetchMemberRun(String runId) {
        return memberRuns.get(runId);
    }

    void setFailure(RuntimeException failure) {
        failureReference.compareAndSet(null, failure);
    }

    @Nullable
    RuntimeException getFailure() {
        return failureReference.get();
    }

    int getFinishedRunCount() {
        return groupRuns.size() + memberRuns.size();
    }

    void finishGroup(String runId, GroupRun groupRun) {
        groupRuns.put(runId, groupRun);

        saveCheckpoint();
    }

    void finishMember(String runId, MemberRun memberRun) {
        memberRuns.put(runId, memberRun);
        deferredConversations.remove(runId);
        suspendingRun.updateAndGet(currentRunId -> runId.equals(currentRunId) ? null : currentRunId);

        saveCheckpoint();
    }

    @Nullable
    String getRoute(String runId, Supplier<@Nullable String> routeSupplier) {
        String route = routes.get(runId);

        if (route == null) {
            route = routeSupplier.get();

            routes.put(runId, route == null ? NO_ROUTE : route);
        }

        return NO_ROUTE.equals(route) ? null : route;
    }

    @Nullable
    String getInput() {
        ConversationState conversationState = conversation;

        if (conversationState == null) {
            return null;
        }

        List<ConversationState.Entry> entries = conversationState.messages();

        return !entries.isEmpty() && entries.getLast() instanceof ConversationState.UserEntry userEntry
            ? userEntry.text() : null;
    }

    int getHistorySize() {
        ConversationState conversationState = conversation;

        return conversationState == null
            ? 0 : Math.max(
                conversationState.messages()
                    .size() - 1,
                0);
    }

    void start(List<Message> messages) {
        if (conversation == null) {
            conversation = ConversationState.from(
                messages.stream()
                    .map(message -> message instanceof UserMessage userMessage ? removeMedia(userMessage) : message)
                    .toList());
        }
    }

    private static Message removeMedia(UserMessage userMessage) {
        return userMessage.mutate()
            .media(List.of())
            .build();
    }

    private void saveCheckpoint() {
        ConversationState conversationState = conversation;

        if (checkpoint != null && conversationState != null) {
            checkpoint.save(conversationState, deferredConversations, groupRuns, memberRuns, routes);
        }
    }
}
