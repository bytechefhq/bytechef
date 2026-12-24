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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AgentStopSignalTest {

    @Test
    void testAnInterruptDuringTheTurnIsSeenByOtherThreads() throws Exception {
        try {
            AgentStopSignal.callAgentTurn(() -> {
                AgentStopSignal agentStopSignal = Objects.requireNonNull(AgentStopSignal.fetchCurrent());

                assertThat(isStoppedForAnotherThread(agentStopSignal)).isFalse();

                Thread thread = Thread.currentThread();

                thread.interrupt();

                assertThat(isStoppedForAnotherThread(agentStopSignal)).isTrue();

                return agentStopSignal;
            });
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }
    }

    @Test
    void testAStopSeenDuringTheTurnIsKeptWhenTheInterruptIsHiddenLater() throws Exception {
        AtomicInteger stopCount = new AtomicInteger();

        AgentStopSignal agentStopSignal = AgentStopSignal.callAgentTurn(() -> {
            AgentStopSignal currentAgentStopSignal = Objects.requireNonNull(AgentStopSignal.fetchCurrent());

            currentAgentStopSignal.addStopListener(stopCount::incrementAndGet);

            Thread thread = Thread.currentThread();

            thread.interrupt();

            assertThat(isStoppedForAnotherThread(currentAgentStopSignal)).isTrue();
            assertThat(Thread.interrupted()).isTrue();

            return currentAgentStopSignal;
        });

        assertThat(agentStopSignal.isStopped()).isTrue();
        assertThat(stopCount).hasValue(1);
    }

    @Test
    void testALaterInterruptOfTheThreadDoesNotStopAnEndedTurn() throws Exception {
        AgentStopSignal agentStopSignal = AgentStopSignal.callAgentTurn(
            () -> Objects.requireNonNull(AgentStopSignal.fetchCurrent()));

        Thread thread = Thread.currentThread();

        thread.interrupt();

        try {
            assertThat(agentStopSignal.isStopped()).isFalse();
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }
    }

    private static boolean isStoppedForAnotherThread(AgentStopSignal agentStopSignal) {
        CompletableFuture<Boolean> stoppedFuture = CompletableFuture.supplyAsync(agentStopSignal::isStopped);

        while (!stoppedFuture.isDone()) {
            Thread.onSpinWait();
        }

        return stoppedFuture.join();
    }
}
