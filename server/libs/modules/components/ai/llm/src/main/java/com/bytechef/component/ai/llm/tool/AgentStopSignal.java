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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.component.ai.llm.util.InterruptUtils;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AgentStopSignal {

    private static final ThreadLocal<AgentStopSignal> CURRENT = new ThreadLocal<>();

    private final Set<Runnable> stopListeners = new LinkedHashSet<>();
    private boolean stopped;
    private @Nullable Thread turnThread;

    private AgentStopSignal(Thread turnThread) {
        this.turnThread = turnThread;
    }

    public static <T extends @Nullable Object> T callAgentTurn(Callable<T> agentTurn) throws Exception {
        if (CURRENT.get() != null) {
            return agentTurn.call();
        }

        AgentStopSignal agentStopSignal = new AgentStopSignal(Thread.currentThread());

        CURRENT.set(agentStopSignal);

        try {
            return agentTurn.call();
        } catch (Exception exception) {
            InterruptUtils.restoreInterrupt(exception);

            throw exception;
        } finally {
            CURRENT.remove();

            agentStopSignal.endTurn();
        }
    }

    public static <T> T callWith(@Nullable AgentStopSignal agentStopSignal, Supplier<T> supplier) {
        AgentStopSignal previousAgentStopSignal = CURRENT.get();

        restore(agentStopSignal);

        try {
            return supplier.get();
        } finally {
            restore(previousAgentStopSignal);
        }
    }

    public static @Nullable AgentStopSignal fetchCurrent() {
        return CURRENT.get();
    }

    public static void throwIfStopped(@Nullable AgentStopSignal agentStopSignal) {
        throwIfStopped(agentStopSignal, "The tool was not run, because the agent was stopped.", null);
    }

    static void throwIfStopped(
        @Nullable AgentStopSignal agentStopSignal, String message, @Nullable RuntimeException cause) {

        Thread thread = Thread.currentThread();

        if (!thread.isInterrupted() && (agentStopSignal == null || !agentStopSignal.isStopped())) {
            return;
        }

        thread.interrupt();

        CancellationException cancellationException = new CancellationException(message);

        if (cause != null) {
            cancellationException.initCause(cause);
        }

        throw cancellationException;
    }

    public void addStopListener(Runnable stopListener) {
        synchronized (stopListeners) {
            if (!isStopped()) {
                stopListeners.add(stopListener);

                return;
            }
        }

        stopListener.run();
    }

    public boolean isStopped() {
        synchronized (stopListeners) {
            if (turnThread != null && turnThread.isInterrupted()) {
                stopped = true;
            }

            return stopped;
        }
    }

    public void removeStopListener(Runnable stopListener) {
        synchronized (stopListeners) {
            stopListeners.remove(stopListener);
        }
    }

    public void stop() {
        List<Runnable> currentStopListeners;

        synchronized (stopListeners) {
            stopped = true;

            currentStopListeners = List.copyOf(stopListeners);

            stopListeners.clear();
        }

        currentStopListeners.forEach(Runnable::run);
    }

    private void endTurn() {
        boolean turnStopped;

        synchronized (stopListeners) {
            turnStopped = isStopped();

            turnThread = null;
        }

        if (turnStopped) {
            stop();
        }
    }

    private static void restore(@Nullable AgentStopSignal agentStopSignal) {
        if (agentStopSignal == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(agentStopSignal);
        }
    }
}
