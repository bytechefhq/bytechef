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

package com.bytechef.platform.ai.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Records the tool calls of an agent run, and the replies of the agents when a container runs several of them. A
 * recording starts on one thread. {@link #callWith(Recording, Supplier)} lets the agents that run on other threads add
 * to it.
 *
 * @author Ivica Cardic
 */
public final class ToolCallHolder {

    private static final ThreadLocal<String> AGENT_NAME = new ThreadLocal<>();
    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();
    private static final ThreadLocal<Recording> RECORDING = new ThreadLocal<>();

    private ToolCallHolder() {
    }

    public static void start() {
        RECORDING.set(new Recording());

        AGENT_NAME.remove();
        DEPTH.remove();
    }

    /**
     * Runs the supplier with the recording of another thread. A tool call that is being recorded has none, see
     * {@link #fetchCurrent()}.
     */
    public static <T> T callWith(@Nullable Recording recording, Supplier<T> supplier) {
        Recording previousRecording = RECORDING.get();

        restore(RECORDING, recording);

        try {
            return supplier.get();
        } finally {
            restore(RECORDING, previousRecording);
        }
    }

    /**
     * Returns {@code null} inside a tool call, because only the call itself is recorded and not what it does.
     */
    public static @Nullable Recording fetchCurrent() {
        return isInsideToolCall() ? null : RECORDING.get();
    }

    public static String record(String toolName, @Nullable String input, Supplier<String> toolCall) {
        Recording recording = RECORDING.get();

        if (recording == null) {
            return toolCall.get();
        }

        if (isInsideToolCall()) {
            return toolCall.get();
        }

        String agentName = AGENT_NAME.get();

        int toolCallIndex = recording.addToolCall(new ToolCall(agentName, toolName, input, null));

        DEPTH.set(1);

        try {
            String output = toolCall.get();

            recording.setToolCall(toolCallIndex, new ToolCall(agentName, toolName, input, output));

            return output;
        } catch (RuntimeException exception) {
            recording.setToolCall(
                toolCallIndex, new ToolCall(agentName, toolName, input, "Error: " + exception.getMessage()));

            throw exception;
        } finally {
            DEPTH.remove();
        }
    }

    /**
     * Runs one agent of a container, records its reply and puts its name on the tools it calls.
     */
    public static String recordAgent(String agentName, Supplier<String> agentRun) {
        Recording recording = fetchCurrent();

        if (recording == null) {
            return agentRun.get();
        }

        String previousAgentName = AGENT_NAME.get();

        AGENT_NAME.set(agentName);

        try {
            String reply = agentRun.get();

            recording.addAgentReply(new AgentReply(agentName, reply));

            return reply;
        } finally {
            restore(AGENT_NAME, previousAgentName);
        }
    }

    /**
     * Returns the replies in the order in which the agents finished, without ending the recording.
     */
    public static List<AgentReply> getAgentReplies() {
        Recording recording = RECORDING.get();

        return recording == null ? List.of() : recording.getAgentReplies();
    }

    public static List<ToolCall> getAndClear() {
        Recording recording = RECORDING.get();

        AGENT_NAME.remove();
        DEPTH.remove();
        RECORDING.remove();

        return recording == null ? List.of() : recording.getToolCalls();
    }

    private static boolean isInsideToolCall() {
        return DEPTH.get() != null;
    }

    private static <T> void restore(ThreadLocal<T> threadLocal, @Nullable T value) {
        if (value == null) {
            threadLocal.remove();
        } else {
            threadLocal.set(value);
        }
    }

    public record AgentReply(String agentName, String reply) {
    }

    /**
     * @param agentName the agent that called the tool, {@code null} when the run has one agent only
     */
    public record ToolCall(@Nullable String agentName, String name, @Nullable String input, @Nullable String output) {

        public ToolCall(String name, @Nullable String input, @Nullable String output) {
            this(null, name, input, output);
        }
    }

    public static final class Recording {

        private final List<AgentReply> agentReplies = new ArrayList<>();
        private final List<ToolCall> toolCalls = new ArrayList<>();

        private Recording() {
        }

        private synchronized void addAgentReply(AgentReply agentReply) {
            agentReplies.add(agentReply);
        }

        private synchronized int addToolCall(ToolCall toolCall) {
            toolCalls.add(toolCall);

            return toolCalls.size() - 1;
        }

        private synchronized List<AgentReply> getAgentReplies() {
            return List.copyOf(agentReplies);
        }

        private synchronized List<ToolCall> getToolCalls() {
            return List.copyOf(toolCalls);
        }

        private synchronized void setToolCall(int index, ToolCall toolCall) {
            toolCalls.set(index, toolCall);
        }
    }
}
